package net.celestianation.celestiaanarchyui.service;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Async cached 16x32 front-view player skin extractor for Java 1.21.11 /profil.
 * Zero main-thread blocking, zero hard dependency on SkinsRestorer, strict textures.minecraft.net
 * URL validation, and a crisp built-in Steve/Alex full-body fallback when no skin texture is available.
 */
public final class PlayerSkinCache {
    public static final int SKIN_W = 16;
    public static final int SKIN_H = 32;

    private static final long HIT_TTL_MS = 15L * 60L * 1000L;
    private static final long MISS_TTL_MS = 5L * 60L * 1000L;
    private static final int MAX_ENTRIES = 256;
    private static final int MAX_PNG_BYTES = 262_144;
    private static final int CONNECT_TIMEOUT_MS = 2_500;
    private static final int READ_TIMEOUT_MS = 2_500;

    private static final Pattern SKIN_URL_PATTERN = Pattern.compile("\"SKIN\"\\s*:\\s*\\{[^}]*?\"url\"\\s*:\\s*\"(https?://[^\"]+)\"");
    private static final Pattern SLIM_MODEL_PATTERN = Pattern.compile("\"model\"\\s*:\\s*\"slim\"");

    public record SkinSprite(int[][] pixels, boolean realSkin, boolean slim) {}

    private record CacheEntry(SkinSprite sprite, long expiresAtMs) {}

    private record SkinMeta(String url, boolean slim) {}

    private final Map<UUID, CacheEntry> cache = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastMissMs = new ConcurrentHashMap<>();
    private final Set<UUID> inFlight = ConcurrentHashMap.newKeySet();
    private final ExecutorService executor;

    private static final SkinSprite DEFAULT_STEVE = new SkinSprite(buildDefaultSteve(), false, false);
    private static final SkinSprite DEFAULT_ALEX = new SkinSprite(buildDefaultAlex(), false, true);

    public PlayerSkinCache() {
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "celestiaanarchy-skin-cache");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
    }

    /**
     * Returns cached real skin immediately if ready; otherwise triggers an async refresh
     * and returns the crisp built-in full-body Steve/Alex model for zero-delay rendering.
     */
    public SkinSprite getOrWarm(Player player) {
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        CacheEntry hit = cache.get(uuid);
        if (hit != null) {
            if (hit.expiresAtMs() > now) {
                return hit.sprite();
            }
            cache.remove(uuid, hit);
        }
        warmAsync(player);
        return (uuid.hashCode() & 1) == 0 ? DEFAULT_STEVE : DEFAULT_ALEX;
    }

    /**
     * Pre-warms player skin asynchronously (called on join and when /profil cache misses).
     * Never performs network I/O on the calling thread.
     */
    public void warmAsync(Player player) {
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        CacheEntry existing = cache.get(uuid);
        if (existing != null && existing.expiresAtMs() > now) {
            return;
        }
        Long missAt = lastMissMs.get(uuid);
        if (missAt != null && now - missAt < MISS_TTL_MS) {
            return;
        }
        if (!inFlight.add(uuid)) {
            return;
        }

        // Snapshot safe in-memory profile data on caller thread
        final String name = player.getName();
        final SkinMeta profileMeta = extractFromProfile(player.getPlayerProfile());

        executor.submit(() -> {
            try {
                SkinMeta meta = profileMeta;
                if (meta == null) {
                    meta = extractFromSkinsRestorer(uuid);
                }
                if (meta == null && name != null && !name.isBlank()) {
                    meta = lookupMojangByName(name);
                }
                if (meta == null) {
                    lastMissMs.put(uuid, System.currentTimeMillis());
                    return;
                }
                BufferedImage img = downloadSkinPng(meta.url());
                if (img == null) {
                    lastMissMs.put(uuid, System.currentTimeMillis());
                    return;
                }
                int[][] grid = extractFrontView(img, meta.slim());
                if (grid == null) {
                    lastMissMs.put(uuid, System.currentTimeMillis());
                    return;
                }
                evictIfNeeded();
                cache.put(uuid, new CacheEntry(new SkinSprite(grid, true, meta.slim()),
                        System.currentTimeMillis() + HIT_TTL_MS));
                lastMissMs.remove(uuid);
            } catch (Throwable ignored) {
                lastMissMs.put(uuid, System.currentTimeMillis());
            } finally {
                inFlight.remove(uuid);
            }
        });
    }

    public void shutdown() {
        executor.shutdownNow();
        cache.clear();
        lastMissMs.clear();
        inFlight.clear();
    }

    private void evictIfNeeded() {
        if (cache.size() < MAX_ENTRIES) {
            return;
        }
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, CacheEntry>> it = cache.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, CacheEntry> e = it.next();
            if (e.getValue().expiresAtMs() <= now || cache.size() >= MAX_ENTRIES) {
                it.remove();
            }
        }
    }

    private static SkinMeta extractFromProfile(PlayerProfile profile) {
        if (profile == null) {
            return null;
        }
        try {
            for (ProfileProperty prop : profile.getProperties()) {
                if ("textures".equals(prop.getName()) && prop.getValue() != null && !prop.getValue().isBlank()) {
                    SkinMeta decoded = decodeTexturesBase64(prop.getValue());
                    if (decoded != null) {
                        return decoded;
                    }
                }
            }
        } catch (Throwable ignored) {
            // Fall through to getTextures()
        }
        try {
            URL skinUrl = profile.getTextures().getSkin();
            if (skinUrl != null) {
                String safe = sanitizeMinecraftTextureUrl(skinUrl.toString());
                if (safe != null) {
                    boolean slim = "SLIM".equalsIgnoreCase(String.valueOf(profile.getTextures().getSkinModel()));
                    return new SkinMeta(safe, slim);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static SkinMeta extractFromSkinsRestorer(UUID uuid) {
        try {
            Class<?> provider = Class.forName("net.skinsrestorer.api.SkinsRestorerProvider");
            Object api = provider.getMethod("get").invoke(null);
            Object storage = api.getClass().getMethod("getPlayerStorage").invoke(api);
            Method getSkin = storage.getClass().getMethod("getSkinOfPlayer", UUID.class);
            Object optObj = getSkin.invoke(storage, uuid);
            if (optObj instanceof Optional<?> opt && opt.isPresent()) {
                Object skinProp = opt.get();
                Object val = skinProp.getClass().getMethod("getValue").invoke(skinProp);
                if (val instanceof String b64 && !b64.isBlank()) {
                    return decodeTexturesBase64(b64);
                }
            }
        } catch (Throwable ignored) {
            // SkinsRestorer absent or different API version
        }
        return null;
    }

    private static SkinMeta lookupMojangByName(String name) {
        try {
            PlayerProfile fresh = Bukkit.createProfile(null, name);
            if (fresh.complete(true) && fresh.hasTextures()) {
                return extractFromProfile(fresh);
            }
        } catch (Throwable ignored) {
            // Offline server / rate limit / unreachable Mojang API
        }
        return null;
    }

    private static SkinMeta decodeTexturesBase64(String b64) {
        try {
            String json = new String(Base64.getDecoder().decode(b64.trim()), StandardCharsets.UTF_8);
            Matcher m = SKIN_URL_PATTERN.matcher(json);
            if (!m.find()) {
                return null;
            }
            String safeUrl = sanitizeMinecraftTextureUrl(m.group(1));
            if (safeUrl == null) {
                return null;
            }
            boolean slim = SLIM_MODEL_PATTERN.matcher(json).find();
            return new SkinMeta(safeUrl, slim);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String sanitizeMinecraftTextureUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(raw.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) {
                return null;
            }
            String hl = host.toLowerCase(Locale.ROOT);
            if (!hl.equals("textures.minecraft.net")) {
                return null;
            }
            if (!scheme.equalsIgnoreCase("https") && !scheme.equalsIgnoreCase("http")) {
                return null;
            }
            return "https://" + host + uri.getRawPath();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static BufferedImage downloadSkinPng(String httpsUrl) {
        HttpURLConnection conn = null;
        try {
            URL url = URI.create(httpsUrl).toURL();
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "CelestiaAnarchyUI/1.9.5");
            if (conn.getResponseCode() != 200) {
                return null;
            }
            try (InputStream in = conn.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int total = 0;
                int n;
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    if (total > MAX_PNG_BYTES) {
                        return null;
                    }
                    out.write(buf, 0, n);
                }
                return ImageIO.read(new ByteArrayInputStream(out.toByteArray()));
            }
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static int[][] extractFrontView(BufferedImage src, boolean slim) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (w != 64 || (h != 64 && h != 32)) {
            return null;
        }
        boolean modern = h == 64;
        int armW = slim ? 3 : 4;
        int[][] out = new int[SKIN_H][SKIN_W];

        // Head (8x8) + Hat overlay
        blit(out, src, 8, 8, 8, 8, 4, 0, false, false);
        blit(out, src, 40, 8, 8, 8, 4, 0, false, true);

        // Torso (8x12) + Jacket overlay
        blit(out, src, 20, 20, 8, 12, 4, 8, false, false);
        if (modern) {
            blit(out, src, 20, 36, 8, 12, 4, 8, false, true);
        }

        // Right arm (viewer's LEFT)
        int rArmDstX = slim ? 1 : 0;
        blit(out, src, 44, 20, armW, 12, rArmDstX, 8, false, false);
        if (modern) {
            blit(out, src, 44, 36, armW, 12, rArmDstX, 8, false, true);
        }

        // Left arm (viewer's RIGHT)
        if (modern) {
            blit(out, src, 36, 52, armW, 12, 12, 8, false, false);
            blit(out, src, 52, 52, armW, 12, 12, 8, false, true);
        } else {
            blit(out, src, 44, 20, armW, 12, 12, 8, true, false);
        }

        // Right leg (viewer's LEFT)
        blit(out, src, 4, 20, 4, 12, 4, 20, false, false);
        if (modern) {
            blit(out, src, 4, 36, 4, 12, 4, 20, false, true);
        }

        // Left leg (viewer's RIGHT)
        if (modern) {
            blit(out, src, 20, 52, 4, 12, 8, 20, false, false);
            blit(out, src, 4, 52, 4, 12, 8, 20, false, true);
        } else {
            blit(out, src, 4, 20, 4, 12, 8, 20, true, false);
        }

        return out;
    }

    private static void blit(int[][] dst, BufferedImage src,
                             int sx, int sy, int sw, int sh,
                             int dx, int dy, boolean flipX, boolean overlay) {
        for (int y = 0; y < sh; y++) {
            for (int x = 0; x < sw; x++) {
                int srcX = sx + (flipX ? (sw - 1 - x) : x);
                int argb = src.getRGB(srcX, sy + y);
                int a = (argb >>> 24) & 0xFF;
                if (overlay && a < 32) {
                    continue;
                }
                if (!overlay && a < 16) {
                    continue;
                }
                int dstY = dy + y;
                int dstX = dx + x;
                int under = dst[dstY][dstX];
                if (a >= 248 || (under >>> 24) == 0) {
                    dst[dstY][dstX] = 0xFF000000 | (argb & 0x00FFFFFF);
                } else {
                    int inv = 255 - a;
                    int r = (((argb >> 16) & 0xFF) * a + ((under >> 16) & 0xFF) * inv) / 255;
                    int g = (((argb >> 8) & 0xFF) * a + ((under >> 8) & 0xFF) * inv) / 255;
                    int b = ((argb & 0xFF) * a + (under & 0xFF) * inv) / 255;
                    dst[dstY][dstX] = 0xFF000000 | (r << 16) | (g << 8) | b;
                }
            }
        }
    }

    private static void fill(int[][] dst, int x0, int y0, int x1, int y1, int rgb) {
        int c = 0xFF000000 | (rgb & 0x00FFFFFF);
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                dst[y][x] = c;
            }
        }
    }

    private static int[][] buildDefaultSteve() {
        int[][] p = new int[SKIN_H][SKIN_W];
        int hair = 0x3B2616, hairD = 0x2F1D10;
        int skin = 0xB6896C, skinD = 0x9C7258, nose = 0x8F5E46, beard = 0x4A2E1B;
        int shirt = 0x00A8A8, shirtD = 0x008A8A, shirtL = 0x00BCBC;
        int pants = 0x494696, pantsD = 0x3A377A;
        int shoe = 0x626262, shoeD = 0x4A4A4A;

        // Head (4..11, 0..7)
        fill(p, 4, 0, 11, 1, hair);
        fill(p, 4, 2, 4, 3, hairD);
        fill(p, 11, 2, 11, 3, hairD);
        fill(p, 5, 2, 10, 7, skin);
        fill(p, 4, 4, 4, 7, skinD);
        fill(p, 11, 4, 11, 7, skinD);
        // Eyes
        p[4][5] = 0xFFFFFFFF; p[4][6] = 0xFF4F46A5;
        p[4][9] = 0xFF4F46A5; p[4][10] = 0xFFFFFFFF;
        // Nose & beard/mouth
        fill(p, 7, 5, 8, 5, nose);
        fill(p, 6, 6, 9, 6, beard);
        p[7][6] = 0xFF000000 | beard; p[7][9] = 0xFF000000 | beard;
        fill(p, 7, 7, 8, 7, skinD);

        // Torso (4..11, 8..19)
        fill(p, 4, 8, 11, 19, shirt);
        fill(p, 4, 8, 11, 8, shirtL);
        fill(p, 6, 8, 9, 9, skin); // neckline
        fill(p, 4, 18, 11, 19, shirtD);
        p[19][4] = 0xFF000000 | pants; p[19][5] = 0xFF000000 | pants;
        p[19][10] = 0xFF000000 | pants; p[19][11] = 0xFF000000 | pants;

        // Arms (0..3 & 12..15, 8..19)
        fill(p, 0, 8, 3, 11, shirt);
        fill(p, 0, 8, 3, 8, shirtL);
        fill(p, 0, 11, 3, 11, shirtD);
        fill(p, 0, 12, 3, 19, skin);
        fill(p, 0, 18, 3, 19, skinD);

        fill(p, 12, 8, 15, 11, shirt);
        fill(p, 12, 8, 15, 8, shirtL);
        fill(p, 12, 11, 15, 11, shirtD);
        fill(p, 12, 12, 15, 19, skin);
        fill(p, 12, 18, 15, 19, skinD);

        // Legs (4..11, 20..31)
        fill(p, 4, 20, 11, 29, pants);
        fill(p, 7, 20, 8, 29, pantsD);
        fill(p, 4, 30, 11, 31, shoe);
        fill(p, 7, 30, 8, 31, shoeD);
        return p;
    }

    private static int[][] buildDefaultAlex() {
        int[][] p = new int[SKIN_H][SKIN_W];
        int hair = 0xD47228, hairD = 0xB85A1B, hairL = 0xE68A3E;
        int skin = 0xEBC2A2, skinD = 0xD4A685, mouth = 0xC98972;
        int shirt = 0x628E36, shirtD = 0x4D7329, shirtL = 0x79A84A;
        int belt = 0x664930;
        int pants = 0x594E48, pantsD = 0x453C37;
        int boot = 0x7A7A7A, bootD = 0x5C5C5C;

        // Head
        fill(p, 4, 0, 11, 2, hair);
        fill(p, 5, 0, 9, 1, hairL);
        fill(p, 4, 3, 5, 3, hairD);
        fill(p, 10, 3, 11, 3, hair);
        fill(p, 4, 4, 11, 7, skin);
        fill(p, 4, 3, 4, 7, hairD); // side lock
        p[4][5] = 0xFFFFFFFF; p[4][6] = 0xFF3E8C44;
        p[4][9] = 0xFF3E8C44; p[4][10] = 0xFFFFFFFF;
        fill(p, 7, 6, 8, 6, mouth);
        fill(p, 4, 7, 11, 7, skinD);

        // Torso
        fill(p, 4, 8, 11, 17, shirt);
        fill(p, 4, 8, 11, 8, shirtL);
        fill(p, 6, 8, 9, 8, skin);
        fill(p, 4, 18, 11, 19, belt);
        fill(p, 7, 18, 8, 19, shirtD);

        // Slim arms (1..3 & 12..14, 8..19)
        fill(p, 1, 8, 3, 11, shirt);
        fill(p, 1, 11, 3, 11, shirtD);
        fill(p, 1, 12, 3, 19, skin);
        fill(p, 1, 18, 3, 19, skinD);

        fill(p, 12, 8, 14, 11, shirt);
        fill(p, 12, 11, 14, 11, shirtD);
        fill(p, 12, 12, 14, 19, skin);
        fill(p, 12, 18, 14, 19, skinD);

        // Legs
        fill(p, 4, 20, 11, 29, pants);
        fill(p, 7, 20, 8, 29, pantsD);
        fill(p, 4, 30, 11, 31, boot);
        fill(p, 7, 30, 8, 31, bootD);
        return p;
    }
}
