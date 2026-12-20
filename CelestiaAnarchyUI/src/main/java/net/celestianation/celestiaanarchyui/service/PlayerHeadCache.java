package net.celestianation.celestiaanarchyui.service;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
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
 * Lightweight async-cached 8x8 player face (+ alpha-blended hat layer) extractor for Java /profil.
 * Never blocks the main thread, validates textures.minecraft.net URLs strictly, supports
 * PlayerProfile -> optional SkinsRestorer API -> Mojang lookup, and falls back to classic Steve.
 */
public final class PlayerHeadCache {
    public static final int HEAD_SIZE = 8;

    private static final long HIT_TTL_MS = 15L * 60L * 1000L;
    private static final long MISS_TTL_MS = 5L * 60L * 1000L;
    private static final int MAX_ENTRIES = 256;
    private static final int MAX_PNG_BYTES = 262_144;
    private static final int CONNECT_TIMEOUT_MS = 2_500;
    private static final int READ_TIMEOUT_MS = 2_500;

    private static final Pattern SKIN_URL_PATTERN =
            Pattern.compile("\"SKIN\"\\s*:\\s*\\{[^}]*?\"url\"\\s*:\\s*\"(https?://[^\"]+)\"");

    public record HeadSprite(int[][] pixels, boolean realSkin) {}

    private record CacheEntry(HeadSprite sprite, long expiresAtMs) {}

    private static final HeadSprite DEFAULT_STEVE = new HeadSprite(buildDefaultSteve(), false);

    private final Map<UUID, CacheEntry> cache = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastMissMs = new ConcurrentHashMap<>();
    private final Set<UUID> inFlight = ConcurrentHashMap.newKeySet();
    private final ExecutorService executor;

    public PlayerHeadCache() {
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "celestiaanarchy-head-cache");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
    }

    public HeadSprite getOrWarm(Player player) {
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
        return DEFAULT_STEVE;
    }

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

        final String name = player.getName();
        final String profileUrl = extractSkinUrlFromProfile(player.getPlayerProfile());

        executor.submit(() -> {
            try {
                String url = profileUrl;
                if (url == null) {
                    url = extractSkinUrlFromSkinsRestorer(uuid);
                }
                if (url == null && name != null && !name.isBlank()) {
                    url = lookupMojangSkinUrl(name);
                }
                if (url == null) {
                    lastMissMs.put(uuid, System.currentTimeMillis());
                    return;
                }
                BufferedImage img = downloadSkinPng(url);
                if (img == null) {
                    lastMissMs.put(uuid, System.currentTimeMillis());
                    return;
                }
                int[][] grid = extractHead8x8(img);
                evictIfNeeded();
                cache.put(uuid, new CacheEntry(new HeadSprite(grid, true),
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

    private static String extractSkinUrlFromProfile(PlayerProfile profile) {
        if (profile == null) {
            return null;
        }
        try {
            for (ProfileProperty prop : profile.getProperties()) {
                if ("textures".equals(prop.getName()) && prop.getValue() != null && !prop.getValue().isBlank()) {
                    String decoded = decodeTexturesUrl(prop.getValue());
                    if (decoded != null) {
                        return decoded;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            URL skinUrl = profile.getTextures().getSkin();
            if (skinUrl != null) {
                return sanitizeTextureUrl(skinUrl.toString());
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String extractSkinUrlFromSkinsRestorer(UUID uuid) {
        try {
            Class<?> provider = Class.forName("net.skinsrestorer.api.SkinsRestorerProvider");
            Object api = provider.getMethod("get").invoke(null);
            Object storage = api.getClass().getMethod("getPlayerStorage").invoke(api);
            Method getSkin = storage.getClass().getMethod("getSkinOfPlayer", UUID.class);
            Object optObj = getSkin.invoke(storage, uuid);
            if (optObj instanceof Optional<?> opt && opt.isPresent()) {
                Object prop = opt.get();
                Object val = prop.getClass().getMethod("getValue").invoke(prop);
                if (val instanceof String b64 && !b64.isBlank()) {
                    return decodeTexturesUrl(b64);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String lookupMojangSkinUrl(String name) {
        try {
            PlayerProfile fresh = Bukkit.createProfile(null, name);
            if (fresh.complete(true) && fresh.hasTextures()) {
                return extractSkinUrlFromProfile(fresh);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String decodeTexturesUrl(String b64) {
        try {
            String json = new String(Base64.getDecoder().decode(b64.trim()), StandardCharsets.UTF_8);
            Matcher m = SKIN_URL_PATTERN.matcher(json);
            return m.find() ? sanitizeTextureUrl(m.group(1)) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String sanitizeTextureUrl(String raw) {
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
            if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) {
                return null;
            }
            if (!"textures.minecraft.net".equalsIgnoreCase(host)) {
                return null;
            }
            return "https://" + host.toLowerCase(Locale.ROOT) + uri.getRawPath();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static BufferedImage downloadSkinPng(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) URI.create(urlStr).toURL().openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "CelestiaAnarchyUI/1.9.8");
            if (conn.getResponseCode() != 200) {
                return null;
            }
            try (InputStream in = conn.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int total = 0;
                int n;
                while ((n = in.read(buf)) >= 0) {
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

    private static int[][] extractHead8x8(BufferedImage raw) {
        BufferedImage src = raw;
        if (raw.getWidth() != 64 || (raw.getHeight() != 64 && raw.getHeight() != 32)) {
            int targetH = raw.getWidth() == raw.getHeight() ? 64 : 32;
            BufferedImage scaled = new BufferedImage(64, targetH, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = scaled.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(raw, 0, 0, 64, targetH, null);
            g.dispose();
            src = scaled;
        }
        int[][] out = new int[HEAD_SIZE][HEAD_SIZE];
        for (int y = 0; y < HEAD_SIZE; y++) {
            for (int x = 0; x < HEAD_SIZE; x++) {
                int base = src.getRGB(8 + x, 8 + y) | 0xFF000000;
                int hat = src.getRGB(40 + x, 8 + y);
                int ha = (hat >>> 24) & 0xFF;
                if (ha == 0) {
                    out[y][x] = base & 0x00FFFFFF;
                } else if (ha >= 250) {
                    out[y][x] = hat & 0x00FFFFFF;
                } else {
                    float a = ha / 255f;
                    int br = (base >>> 16) & 0xFF, bg = (base >>> 8) & 0xFF, bb = base & 0xFF;
                    int hr = (hat >>> 16) & 0xFF, hg = (hat >>> 8) & 0xFF, hb = hat & 0xFF;
                    int r = Math.round(hr * a + br * (1f - a));
                    int g = Math.round(hg * a + bg * (1f - a));
                    int b = Math.round(hb * a + bb * (1f - a));
                    out[y][x] = (r << 16) | (g << 8) | b;
                }
            }
        }
        return out;
    }

    private static int[][] buildDefaultSteve() {
        int H0 = 0x2F2110, H1 = 0x3D2A15, H2 = 0x4B3419;
        int S0 = 0xA87458, S1 = 0xB88565, S2 = 0xC69574, S3 = 0x99654A;
        int WH = 0xFFFFFF, EY = 0x49459F;
        int NS = 0x7A4F38, BD = 0x4A2E1A, BD2 = 0x5B3A21;
        return new int[][]{
                {H0, H1, H1, H2, H1, H0, H1, H0},
                {H1, H2, H1, H1, H2, H1, H2, H1},
                {H1, S1, S2, S2, S2, S2, S1, H0},
                {S1, S2, S2, S2, S2, S2, S2, S1},
                {S0, WH, EY, S2, S2, EY, WH, S0},
                {S0, S1, S1, NS, NS, S1, S1, S3},
                {S3, S0, BD, BD2, BD2, BD, S0, S3},
                {S3, S3, BD, BD, BD, BD, S3, S3}
        };
    }
}
