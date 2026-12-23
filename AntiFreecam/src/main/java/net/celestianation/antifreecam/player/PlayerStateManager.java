package net.celestianation.antifreecam.player;

import net.celestianation.antifreecam.AntiFreecamPlugin;
import net.celestianation.antifreecam.config.MaskConfig;
import net.celestianation.antifreecam.masking.ChunkResyncService;
import net.celestianation.antifreecam.masking.BlockStateUtil;
import net.celestianation.antifreecam.masking.ChunkSectionMasker;
import net.celestianation.antifreecam.util.BlockPosKey;
import net.celestianation.antifreecam.util.ChunkKeys;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.block.TileState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.Collection;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Owns the SURFACE / UNDERGROUND zone for every online player and triggers
 * chunk resync when the zone changes. This is intentionally NOT based on
 * detecting freecam movement - only on the player's real, server-authoritative
 * position (Bukkit Player#getLocation(), never anything client-reported).
 */
public final class PlayerStateManager implements Listener {

    private final AntiFreecamPlugin plugin;
    private final ChunkResyncService resyncService;
    private final OverrideStore overrides;
    private final Map<UUID, PlayerMaskState> states = new ConcurrentHashMap<>();
    /** Player yang chunk pertamanya sempat dikirim sebelum Player-nya ter-resolve (lihat ChunkDataListener). */
    private final Set<UUID> earlyPackets = ConcurrentHashMap.newKeySet();

    public PlayerStateManager(AntiFreecamPlugin plugin, ChunkResyncService resyncService, OverrideStore overrides) {
        this.plugin = plugin;
        this.resyncService = resyncService;
        this.overrides = overrides;
    }


    public PlayerMaskState state(Player player) {
        return states.computeIfAbsent(player.getUniqueId(), id -> {
            PlayerMaskState st = new PlayerMaskState();
            overrides.apply(id, st);
            return st;
        });
    }

    /** State yang sudah ada (tanpa membuat baru) - aman dipanggil dari thread packet. */
    public PlayerMaskState peekState(UUID id) {
        return states.get(id);
    }

    public void noteEarlyPacket(UUID id) {
        earlyPackets.add(id);
    }

    public void remove(Player player) {
        states.remove(player.getUniqueId());
        earlyPackets.remove(player.getUniqueId());
    }

    /**
     * True if this player should NEVER be masked. This only reads a cached
     * flag, so it is cheap and safe to call from any thread (packet threads
     * included). The flag is recomputed on the main thread by
     * {@link #refreshExempt(Player)}.
     */
    public boolean isExempt(Player player) {
        return state(player).isExemptCached();
    }

    /** True only when exempt due to player-level reasons (never stale from previous disabled world). */
    public boolean isPlayerExempt(Player player) {
        return state(player).isPlayerExemptCached();
    }

    /** MAIN THREAD ONLY. Non-world exempt reason (manualBypass / permission / gamemode). */
    public String playerExemptReason(Player player) {
        MaskConfig cfg = plugin.configManager().get();
        PlayerMaskState st = state(player);
        if (st.isManualBypass()) return "manual bypass (/antifreecam bypass)";
        if (st.isForceMask()) return null; // testing override: ignores permission/gamemode
        if (player.hasPermission(cfg.bypassPermission)) return "punya permission " + cfg.bypassPermission;
        if (cfg.bypassSpectator && player.getGameMode() == GameMode.SPECTATOR) return "gamemode spectator";
        if (cfg.bypassCreative && player.getGameMode() == GameMode.CREATIVE) return "gamemode creative";
        return null;
    }

    /**
     * MAIN THREAD ONLY. Returns why this player is exempt from masking, or
     * null if they are masked normally.
     */
    public String exemptReason(Player player) {
        MaskConfig cfg = plugin.configManager().get();
        if (isDisabledWorld(player.getWorld(), cfg)) return "world nonaktif (End / Nether / disable.worlds)";
        return playerExemptReason(player);
    }

    /** MAIN THREAD ONLY. Recomputes both exempt flags; returns true if combined exempt changed. */
    public boolean refreshExempt(Player player) {
        PlayerMaskState st = state(player);
        boolean pExempt = playerExemptReason(player) != null;
        boolean now = isDisabledWorld(player.getWorld(), plugin.configManager().get()) || pExempt;
        st.setPlayerExemptCached(pExempt);
        boolean changed = st.isExemptCached() != now;
        st.setExemptCached(now);
        return changed;
    }

    /**
     * Re-checks everyone once a second: permission/gamemode changes, plus a SAFETY NET untuk zona
     * (naik kendaraan/minecart/boat, respawn, atau teleport plugin lain tidak selalu memicu
     * PlayerMoveEvent, jadi zone bisa nyangkut kalau hanya mengandalkan event gerak).
     */
    public void startExemptRefresher() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                boolean wasPlayerExempt = state(p).isPlayerExemptCached();
                if (refreshExempt(p)) {
                    if (isExempt(p)) {
                        // Just became exempt: give them the real terrain and show hidden players immediately.
                        state(p).clearAllUnmasked();
                        resyncService.restoreUpper(p, state(p));
                        if (!isDisabledWorld(p.getWorld(), plugin.configManager().get())) {
                            resyncService.queueAround(p, 8);
                        }
                    } else {
                        recomputeZone(p, true);
                        // Only resend surrounding chunks when player-level exempt (spectator/creative/bypass)
                        // turned off. Leaving a disabled world (e.g. /rtp spawn -> world) is already masked
                        // live on packet #1 by ChunkDataListener's isDisabledWorld() check.
                        if (wasPlayerExempt) {
                            resyncService.queueAround(p, Math.max(2, Math.min(p.getViewDistance(), 10)));
                        }
                    }
                } else if (!isExempt(p)) {
                    recomputeZone(p, false);
                    resyncService.reconcile(p, state(p)); // tangkap chunk yang nyangkut fake
                    revealNearbyStorage(p); // garis pandang bisa berubah tanpa player bergerak
                    releaseEnclosedPeriodic(p); // pintu dibuka / tembok digali tanpa player pindah blok
                }
            }
        }, 20L, 20L);
    }

    /** True for The End / Nether (kalau disable.end / disable.nether) dan world di disable.worlds. */
    public boolean isDisabledWorld(World world, MaskConfig cfg) {
        if (cfg.disableEnd && world.getEnvironment() == World.Environment.THE_END) return true;
        if (cfg.disableNether && world.getEnvironment() == World.Environment.NETHER) return true;
        return cfg.disabledWorlds.contains(world.getName().toLowerCase(java.util.Locale.ROOT));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        PlayerMaskState fresh = new PlayerMaskState();
        overrides.apply(p.getUniqueId(), fresh); // /afc mask & /afc bypass TIDAK hilang saat relog
        fresh.setJoinTimeMs(System.currentTimeMillis()); // anti relog: radius unmask dibatasi sesaat
        states.put(p.getUniqueId(), fresh);
        refreshExempt(p);
        recomputeZone(p, true);

        // Kalau ada chunk yang sempat terkirim sebelum state ini siap (fail-closed, di-mask sebagai
        // SURFACE), kirim ulang sekarang supaya cocok dengan zona/exempt player yang sebenarnya.
        boolean early = earlyPackets.remove(p.getUniqueId());
        if (early || (isExempt(p) && !isDisabledWorld(p.getWorld(), plugin.configManager().get()))) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline()) return;
                resyncService.queueAround(p, Math.max(2, Math.min(p.getViewDistance(), 10)));
            }, 10L);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastMoveReveal.remove(e.getPlayer().getUniqueId());
        hiddenCache.remove(e.getPlayer().getUniqueId());
        lastEnclosedPeriodic.remove(e.getPlayer().getUniqueId());
        remove(e.getPlayer());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        PlayerMaskState st = state(p);
        st.clearAllUnmasked();
        st.clearUpperMasked();
        st.clearRevealedStorage();
        st.clearEnclosedCells();
        st.clearSent();
        // Reset zona: di dunia baru status SURFACE/UNDERGROUND dihitung dari nol, sehingga
        // perpindahan ke zona UNDERGROUND memicu mask atas + resync chunk ring.
        st.setZone(PlayerMaskState.Zone.SURFACE);
        st.setFocus(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);
        boolean wasPlayerExempt = st.isPlayerExemptCached();
        refreshExempt(p);
        if (isExempt(p)) {
            // Entering a disabled world (spawn/lobby/hub/End/Nether): packets are already sent unmasked
            // live by ChunkDataListener, so skip a needless 289-chunk refresh storm on /spawn.
            return;
        }
        recomputeZone(p, true);
        // Only resend when player-level exempt (bypass/spectator/creative) actually turned off.
        // Do NOT blast 625x2 refreshChunk calls on /rtp spawn -> world: ChunkDataListener,
        // BlockLeakGuardListener, and LightLeakGuardListener all check live isDisabledWorld() FIRST.
        if (wasPlayerExempt && !isPlayerExempt(p)) {
            resyncService.queueAround(p, Math.max(2, Math.min(p.getViewDistance(), 10)));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTeleport(PlayerTeleportEvent e) {
        // Teleports can jump the player far away; force a full resync check
        // rather than relying on incremental chunk-radius updates.
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            PlayerMaskState st = state(p);
            boolean wasPlayerExempt = st.isPlayerExemptCached();
            refreshExempt(p);
            recomputeZone(p, true);
            if (wasPlayerExempt && !isPlayerExempt(p)) {
                resyncService.queueAround(p, Math.max(2, Math.min(p.getViewDistance(), 10)));
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent e) {
        // Mati di bawah tanah lalu respawn di permukaan (atau sebaliknya) tidak selalu
        // memicu PlayerTeleportEvent.
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            refreshExempt(p);
            recomputeZone(p, true);
            requestReveal(p);
        }, 2L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (e.getTo() == null) return;
        // Anti ESP proximity: hanya saat posisi BLOK berubah (bukan tiap tick rotasi).
        if (e.getFrom().getBlockX() != e.getTo().getBlockX()
                || e.getFrom().getBlockY() != e.getTo().getBlockY()
                || e.getFrom().getBlockZ() != e.getTo().getBlockZ()) {
            revealThrottled(e.getPlayer());
            releaseEnclosedNearby(e.getPlayer(), false);
        }
        // Cheap check first: only bother if Y actually changed blocks, or
        // the player moved into a new chunk (for the lazy-unmask radius).
        if (e.getFrom().getBlockY() == e.getTo().getBlockY()
                && e.getFrom().getBlockX() >> 4 == e.getTo().getBlockX() >> 4
                && e.getFrom().getBlockZ() >> 4 == e.getTo().getBlockZ() >> 4) {
            return;
        }
        recomputeZone(e.getPlayer(), false);
    }

    /**
     * ANTI ESP (dekat jadi asli): begitu player pindah blok, cari tile entity
     * storage/spawner dalam revealRadius dan kirim sebagai blok asli. Yang sudah keluar
     * radius dikembalikan jadi fake deepslate/stone.
     *
     * Murah: cuma jalan saat posisi blok berubah, cuma chunk yang di-mask, dan
     * Chunk#getTileEntities(predicate) menyaring jarak di server dulu - tidak ada
     * scan 4096 blok dan tidak ada alokasi per blok.
     */
    /**
     * Cache "chest ini terhalang tembok" per player. Selama mata player masih di blok yang sama
     * (dan belum lewat 2 detik, buat jaga-jaga dunia berubah), chest yang sudah terbukti
     * terhalang tidak di-raycast ulang. Player yang diam = hampir nol raycast, dan budget
     * raycast tidak habis dipakai chest yang itu-itu saja.
     */
    private static final class HiddenCache {
        World world;
        long eyeKey = Long.MIN_VALUE;
        long stamp;
        final Set<Long> hidden = new java.util.HashSet<>();
    }

    private final Map<UUID, HiddenCache> hiddenCache = new ConcurrentHashMap<>();

    /** Posisi blok + waktu BFS ruangan-tertutup terakhir dari timer 1 detik (per player). */
    private final Map<UUID, long[]> lastEnclosedPeriodic = new ConcurrentHashMap<>();

    /** Dipanggil timer tiap detik: lewati BFS kalau player belum pindah blok dan belum 2 detik. */
    private void releaseEnclosedPeriodic(Player p) {
        Location l = p.getLocation();
        long k = BlockPosKey.key(l.getBlockX(), l.getBlockY(), l.getBlockZ());
        long now = System.currentTimeMillis();
        long[] last = lastEnclosedPeriodic.get(p.getUniqueId());
        if (last != null && last[0] == k && now - last[1] < 2000L) return;
        lastEnclosedPeriodic.put(p.getUniqueId(), new long[]{k, now});
        releaseEnclosedNearby(p, true);
    }

    /** Reveal saat pindah blok, maksimal 1x per 250 ms per player (jalan kaki cepat = banyak event). */
    private final Map<UUID, Long> lastMoveReveal = new ConcurrentHashMap<>();

    private void revealThrottled(Player p) {
        long now = System.currentTimeMillis();
        Long last = lastMoveReveal.get(p.getUniqueId());
        if (last != null && now - last < 250L) return;
        lastMoveReveal.put(p.getUniqueId(), now);
        revealNearbyStorage(p);
    }

    /** Minta hitung ulang reveal di thread utama (dipanggil dari listener paket setelah chunk dikirim). */
    public void requestReveal(Player player) {
        PlayerMaskState st = peekState(player.getUniqueId());
        if (st == null || !st.tryQueueReveal()) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            st.clearRevealQueued();
            if (player.isOnline()) revealNearbyStorage(player);
        }, 2L);
    }

    /** Titik bidik di dalam blok: tengah, atas, dan 4 sisi (supaya chest yang kelihatan sebagian tetap kehitung). */
    private static final double[][] LOS_POINTS = {
            {0.5, 0.5, 0.5}, {0.5, 0.9, 0.5},
            {0.08, 0.5, 0.5}, {0.92, 0.5, 0.5}, {0.5, 0.5, 0.08}, {0.5, 0.5, 0.92}
    };

    /** Batas raycast per satu putaran revealNearbyStorage (pelindung lag kalau banyak chest tersembunyi). */
    private static final int LOS_RAY_BUDGET = 64;

    /**
     * Garis pandang dari mata player ke blok (x,y,z): true kalau tidak ada blok lain yang menghalangi.
     * Dicoba ke beberapa titik di blok (bukan cuma tengah) dan MELEWATI kaca/panel kaca/jeruji,
     * jadi chest di balik jendela kaca atau yang cuma kelihatan sebagian tetap dianggap kelihatan.
     * budget (boleh null = tanpa batas): sisa raycast; habis -> dianggap tidak kelihatan.
     */
    private static boolean hasLineOfSight(Player player, World world, MaskConfig cfg, int[] budget,
                                          int x, int y, int z) {
        Location eye = player.getEyeLocation();
        for (double[] p : LOS_POINTS) {
            double miss = rayReaches(world, cfg, budget, eye.getX(), eye.getY(), eye.getZ(),
                    x + p[0], y + p[1], z + p[2], x, y, z);
            if (miss < 0) return true;
            // Penghalang jauh dari chest (tembok di tengah jalan): titik bidik lain pasti ikut
            // terhalang, jadi berhenti di 1 raycast. Titik tambahan cuma dicoba kalau penghalangnya
            // menempel di chest (kelihatan sebagian / ngintip dari sudut).
            if (miss > 2.25) return false;
        }
        return false;
    }

    /**
     * Satu garis dari (ox,oy,oz) ke titik target; kaca di tengah jalan dilewati lalu raycast dilanjutkan.
     * Return -1 kalau sampai ke blok target; selain itu jarak KUADRAT dari titik penghalang ke target.
     */
    private static double rayReaches(World world, MaskConfig cfg, int[] budget,
                                     double ox, double oy, double oz,
                                     double tx, double ty, double tz,
                                     int bx, int by, int bz) {
        for (int hops = 0; hops < 4; hops++) {
            if (budget != null && budget[0] <= 0) return Double.MAX_VALUE;
            double dx = tx - ox;
            double dy = ty - oy;
            double dz = tz - oz;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist < 0.01) return -1;
            double ix = dx / dist;
            double iy = dy / dist;
            double iz = dz / dist;
            if (budget != null) budget[0]--;
            org.bukkit.util.RayTraceResult hit = world.rayTraceBlocks(
                    new Location(world, ox, oy, oz), new org.bukkit.util.Vector(ix, iy, iz),
                    dist + 0.6, org.bukkit.FluidCollisionMode.NEVER, true);
            if (hit == null || hit.getHitBlock() == null) return -1;
            org.bukkit.block.Block hb = hit.getHitBlock();
            int hx = hb.getX();
            int hy = hb.getY();
            int hz = hb.getZ();
            if (hx == bx && hy == by && hz == bz) return -1;
            org.bukkit.util.Vector hp = hit.getHitPosition();
            if (!cfg.glassSeeThrough || !BlockStateUtil.isSeeThrough(hb.getType())) {
                double ex = tx - hp.getX();
                double ey = ty - hp.getY();
                double ez = tz - hp.getZ();
                return ex * ex + ey * ey + ez * ez;
            }

            // Kaca: maju dari titik kena sampai keluar dari blok kaca itu, lalu tembak lagi.
            ox = hp.getX();
            oy = hp.getY();
            oz = hp.getZ();
            for (int i = 0; i < 120
                    && (int) Math.floor(ox) == hx && (int) Math.floor(oy) == hy && (int) Math.floor(oz) == hz; i++) {
                ox += ix * 0.02;
                oy += iy * 0.02;
                oz += iz * 0.02;
            }
            if ((int) Math.floor(ox) == bx && (int) Math.floor(oy) == by && (int) Math.floor(oz) == bz) return -1;
        }
        return Double.MAX_VALUE;
    }

    private void revealNearbyStorage(Player player) {
        MaskConfig cfg = plugin.configManager().get();
        if (!cfg.enabled || !cfg.maskingEnabled || !cfg.antiEspEnabled) return;
        // Mode LOS: yang kelihatan dari mata player asli tetap asli sampai visionRadius
        // (chest yang terlihat dari kepala player jangan jadi deepslate hanya karena
        // jauh dari badan). Mode jarak: pakai revealRadius seperti semula.
        double radius = cfg.antiEspLineOfSight ? cfg.antiEspVisionRadius : cfg.antiEspRevealRadius;
        if (radius <= 0) return;
        if (isExempt(player)) return;
        World world = player.getWorld();
        if (isDisabledWorld(world, cfg)) return;

        PlayerMaskState st = state(player);
        Location loc = player.getLocation();
        double r2 = radius * radius;
        int reach = (int) Math.ceil(radius);
        int minCx = (loc.getBlockX() - reach) >> 4;
        int maxCx = (loc.getBlockX() + reach) >> 4;
        int minCz = (loc.getBlockZ() - reach) >> 4;
        int maxCz = (loc.getBlockZ() + reach) >> 4;
        Set<Long> revealed = st.getRevealedStorage();
        ChunkSectionMasker masker = plugin.masker(world.getMinHeight());
        int[] rayBudget = {LOS_RAY_BUDGET};

        Location eyeLoc = player.getEyeLocation();
        long eyeKey = BlockPosKey.key(eyeLoc.getBlockX(), eyeLoc.getBlockY(), eyeLoc.getBlockZ());
        long nowMs = System.currentTimeMillis();
        HiddenCache hc = hiddenCache.computeIfAbsent(player.getUniqueId(), k -> new HiddenCache());
        if (hc.world != world || hc.eyeKey != eyeKey || nowMs - hc.stamp > 2000L) {
            hc.hidden.clear();
            hc.world = world;
            hc.eyeKey = eyeKey;
            hc.stamp = nowMs;
        }

        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                if (!world.isChunkLoaded(cx, cz)) continue;
                Chunk chunk = world.getChunkAt(cx, cz);
                Collection<BlockState> near = chunk.getTileEntities(block -> {
                    if (block.getY() >= cfg.antiEspMaxY) return false; // di atas batas anti ESP
                    if (!cfg.antiEspBlocks.contains(block.getType())) return false;
                    double dx = block.getX() + 0.5 - loc.getX();
                    double dy = block.getY() + 0.5 - loc.getY();
                    double dz = block.getZ() + 0.5 - loc.getZ();
                    return dx * dx + dy * dy + dz * dz <= r2;
                }, false);
                for (BlockState bs : near) {
                    if (!(bs instanceof TileState ts)) continue;
                    long key = BlockPosKey.key(ts.getX(), ts.getY(), ts.getZ());
                    // Sudah asli di client: jangan raycast ulang tiap pindah blok / tiap detik.
                    if (revealed.contains(key)) continue;
                    if (cfg.antiEspLineOfSight) {
                        if (hc.hidden.contains(key)) continue; // sudah terbukti terhalang dari blok mata ini
                        if (!hasLineOfSight(player, world, cfg, rayBudget, ts.getX(), ts.getY(), ts.getZ())) {
                            // Budget habis = belum tentu terhalang, jangan di-cache.
                            if (rayBudget[0] > 0) hc.hidden.add(key);
                            continue; // dekat tapi terhalang (di balik tembok): tetap fake
                        }
                    }
                    if (revealed.add(key)) {
                        // Daftar reveal diisi DULU supaya listener paket meloloskan blok aslinya.
                        // sendBlockUpdate(TileState) hanya mengirim data block entity, BUKAN blok-nya,
                        // jadi blok asli harus dikirim sendiri (dulu: tetap deepslate sampai diklik).
                        player.sendBlockChange(ts.getLocation(), ts.getBlockData());
                        player.sendBlockUpdate(ts.getLocation(), ts);
                    }
                }
            }
        }

        // Yang sudah jauh, atau sekarang terhalang, dikembalikan ke fake.
        for (Iterator<Long> it = revealed.iterator(); it.hasNext(); ) {
            long key = it.next();
            int x = BlockPosKey.x(key);
            int y = BlockPosKey.y(key);
            int z = BlockPosKey.z(key);
            double dx = x + 0.5 - loc.getX();
            double dy = y + 0.5 - loc.getY();
            double dz = z + 0.5 - loc.getZ();
            boolean near = dx * dx + dy * dy + dz * dz <= r2;
            if (near && (!cfg.antiEspLineOfSight || !world.isChunkLoaded(x >> 4, z >> 4)
                    || hasLineOfSight(player, world, cfg, null, x, y, z))) {
                continue;
            }
            it.remove();
            // Anti ESP juga jalan di chunk/layer asli, jadi yang sudah jauh selalu dikembalikan ke fake.
            if (y >= cfg.antiEspMaxY || !world.isChunkLoaded(x >> 4, z >> 4)) continue;
            // Kalau storage-nya sudah hilang (dihancurkan), jangan menimpa dengan deepslate palsu.
            if (!cfg.antiEspBlocks.contains(world.getBlockAt(x, y, z).getType())) continue;
            player.sendBlockChange(new Location(world, x, y, z),
                    masker.antiEspFakeAt(x, y, z).createBlockData());
        }
    }

    /** Player menggali blok: tembok ke rongga tertutup bisa baru saja terbuka. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            hiddenCache.remove(p.getUniqueId()); // tembok baru digali: LOS bisa berubah
            if (p.isOnline()) releaseEnclosedNearby(p, true);
        }, 2L);
    }

    /**
     * RONGGA TERTUTUP (fake) dinilai saat paket chunk dikirim. Kalau SESUDAH itu player tersambung
     * ke rongga tersebut (masuk lewat pintu, atau menggali tembok), chunk tidak dikirim ulang
     * sendiri, jadi fake-nya menempel dan baru hilang kalau diklik satu-satu.
     *
     * Di sini: BFS kecil dari badan player (kaki + kepala) di dunia ASLI lewat sel tembus.
     * Kalau menyentuh sel yang tercatat sebagai rongga tertutup, chunk itu dikirim ulang
     * (urgent). Paket baru memakai badan player sebagai seed, jadi rongganya terbuka bersama
     * light & block entity-nya. Rongga yang tetap terpisah tembok tidak tersentuh BFS.
     *
     * Murah: langsung berhenti kalau tidak ada catatan rongga tertutup, BFS dibatasi
     * jarak dan jumlah sel, tidak pernah memuat chunk, dan dibatasi waktu per player.
     */
    private void releaseEnclosedNearby(Player player, boolean force) {
        MaskConfig cfg = plugin.configManager().get();
        if (!cfg.enabled || !cfg.maskingEnabled || !cfg.enclosedEnabled) return;
        if (isExempt(player)) return;
        PlayerMaskState st = state(player);
        if (st.getZone() != PlayerMaskState.Zone.UNDERGROUND || !st.hasEnclosedCells()) return;
        World world = player.getWorld();
        if (isDisabledWorld(world, cfg)) return;

        long now = System.currentTimeMillis();
        if (!force && now - st.getLastEnclosedCheckMs() < 250L) return;
        st.setLastEnclosedCheckMs(now);
        if (force) {
            // Buang catatan chunk yang sudah tidak dimuat: memori tidak tumbuh terus.
            st.pruneEnclosedCells(k -> world.isChunkLoaded(ChunkKeys.x(k), ChunkKeys.z(k)));
        }

        Location loc = player.getLocation();
        final int sx = loc.getBlockX();
        final int sy = loc.getBlockY();
        final int sz = loc.getBlockZ();
        final int pcx = sx >> 4;
        final int pcz = sz >> 4;

        final int rh = 14;   // jarak horizontal BFS (blok)
        final int rv = 12;   // jarak vertikal BFS (blok)
        final int cap = 4000; // batas sel yang dikunjungi
        final int w = rh * 2 + 1;
        final int h = rv * 2 + 1;
        // Batas Y SAMA dengan volume flood-fill di masker (di bawah hideBelowY, band +/- 2 section).
        // Kalau BFS keluar dari volume itu, rongga yang dianggap tertutup oleh masker bisa terlihat
        // "tersambung" di sini dan chunk-nya dikirim ulang terus-menerus tanpa hasil.
        PlayerMaskState.Band band = st.getBand(); // satu snapshot, bukan dua volatile terpisah
        int yLo = world.getMinHeight();
        int yHi = Math.min(world.getMaxHeight() - 1, cfg.hideBelowY - 1);
        if (band.minSec() != Integer.MIN_VALUE) {
            yLo = Math.max(yLo, (band.minSec() - 2) * 16);
            yHi = Math.min(yHi, (band.maxSec() + 2) * 16 + 15);
        }
        final int minY = yLo;
        final int maxY = yHi;

        // Kandidat: chunk yang punya catatan sel tertutup di dalam jangkauan BFS. Kalau tidak ada,
        // BFS 4000 sel tidak mungkin menemukan apa pun, jadi tidak dijalankan sama sekali.
        boolean[] loaded = new boolean[9];
        java.util.Set<Long> candidates = new java.util.HashSet<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int ci = (dx + 1) * 3 + (dz + 1);
                loaded[ci] = world.isChunkLoaded(pcx + dx, pcz + dz);
                if (!loaded[ci]) continue;
                java.util.Set<Long> cells = st.getEnclosedCells(ChunkKeys.key(pcx + dx, pcz + dz));
                if (cells == null || cells.isEmpty()) continue;
                for (long cell : cells) {
                    int wy = (int) (cell >> 8) - 2048;
                    int wx = ((pcx + dx) << 4) + (int) ((cell >> 4) & 15);
                    int wz = ((pcz + dz) << 4) + (int) (cell & 15);
                    if (Math.abs(wx - sx) <= rh && Math.abs(wy - sy) <= rv && Math.abs(wz - sz) <= rh) {
                        candidates.add(ChunkKeys.key(pcx + dx, pcz + dz));
                        break;
                    }
                }
            }
        }
        if (candidates.isEmpty()) return;

        boolean[] seen = new boolean[w * w * h];
        int[] queue = new int[Math.min(cap, w * w * h) + 8];
        int head = 0;
        int tail = 0;
        java.util.Set<Long> hits = new java.util.HashSet<>();

        // seed: kaki dan kepala (selalu dianggap tembus, sama seperti seed di masker)
        for (int dy = 0; dy <= 1; dy++) {
            int y = sy + dy;
            if (y < minY || y > maxY) continue;
            int si = ((y - sy + rv) * w + rh) * w + rh;
            if (seen[si]) continue;
            seen[si] = true;
            queue[tail++] = packRel(0, dy, 0);
        }

        int visited = 0;
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (head < tail && visited < cap) {
            int cur = queue[head++];
            visited++;
            int rx = relX(cur);
            int ry = relY(cur);
            int rz = relZ(cur);
            int x = sx + rx;
            int y = sy + ry;
            int z = sz + rz;

            long ck = ChunkKeys.key(x >> 4, z >> 4);
            java.util.Set<Long> cells = st.getEnclosedCells(ck);
            if (cells != null && cells.contains(((long) (y + 2048) << 8) | ((x & 15) << 4) | (z & 15))) {
                hits.add(ck);
                // Semua chunk kandidat sudah dapat kirim ulang: berhenti, jangan buang 4000 sel.
                if (hits.size() >= candidates.size()) break;
            }

            for (int[] d : dirs) {
                int nrx = rx + d[0];
                int nry = ry + d[1];
                int nrz = rz + d[2];
                if (nrx < -rh || nrx > rh || nrz < -rh || nrz > rh || nry < -rv || nry > rv) continue;
                int ny = sy + nry;
                if (ny < minY || ny > maxY) continue;
                int ni = ((nry + rv) * w + (nrz + rh)) * w + (nrx + rh);
                if (seen[ni]) continue;
                int nx = sx + nrx;
                int nz = sz + nrz;
                int cdx = (nx >> 4) - pcx;
                int cdz = (nz >> 4) - pcz;
                if (cdx < -1 || cdx > 1 || cdz < -1 || cdz > 1) continue;
                if (!loaded[(cdx + 1) * 3 + (cdz + 1)]) continue; // jangan pernah memuat chunk
                org.bukkit.Material m = world.getBlockAt(nx, ny, nz).getType();
                if (!(m.isAir() || !m.isSolid()
                        || (cfg.glassSeeThrough && BlockStateUtil.isSeeThrough(m)))) continue; // tembok (pintu/blok padat) menghalangi; kaca tembus
                seen[ni] = true;
                if (tail < queue.length) queue[tail++] = packRel(nrx, nry, nrz);
            }
        }

        if (hits.isEmpty()) return;
        for (long ck : hits) {
            if (!st.tryMarkEnclosedRelease(ck, now, 3000L)) continue;
            resyncService.queueUrgent(world, ChunkKeys.x(ck), ChunkKeys.z(ck));
        }
    }

    // Koordinat relatif BFS (-16..15 per sumbu) dipak ke satu int.
    private static int packRel(int rx, int ry, int rz) {
        return ((rx + 16) & 0x3F) | (((ry + 16) & 0x3F) << 6) | (((rz + 16) & 0x3F) << 12);
    }

    private static int relX(int p) {
        return (p & 0x3F) - 16;
    }

    private static int relY(int p) {
        return ((p >> 6) & 0x3F) - 16;
    }

    private static int relZ(int p) {
        return ((p >> 12) & 0x3F) - 16;
    }

    /**
     * Decides SURFACE vs UNDERGROUND from the player's real Y and, on a
     * change (or forceFull), asks the resync service to push the right
     * chunks. Cheap to call often - most calls are no-ops.
     */
    public void recomputeZone(Player player, boolean forceFull) {
        MaskConfig cfg = plugin.configManager().get();
        if (!cfg.enabled || !cfg.maskingEnabled) return;
        if (isExempt(player)) return;

        PlayerMaskState st = state(player);
        int y = player.getLocation().getBlockY();

        PlayerMaskState.Zone previous = st.getZone();
        PlayerMaskState.Zone next;

        if (previous == PlayerMaskState.Zone.SURFACE) {
            // PENTING: UNDERGROUND harus aktif SEBELUM player mencapai hideBelowY
            // (enterUndergroundY = hideBelowY + enterMargin). Kalau baru aktif setelah
            // di bawah hideBelowY, blok di bawah kaki sudah fake -> gak bisa gali.
            next = (y <= cfg.enterUndergroundY()) ? PlayerMaskState.Zone.UNDERGROUND : PlayerMaskState.Zone.SURFACE;
        } else {
            next = (y > cfg.enterUndergroundY() + cfg.unmaskHysteresis)
                    ? PlayerMaskState.Zone.SURFACE : PlayerMaskState.Zone.UNDERGROUND;
        }

        boolean zoneChanged = next != previous;
        st.setZone(next);

        if (zoneChanged || forceFull) {
            if (next == PlayerMaskState.Zone.UNDERGROUND) {
                resyncService.unmaskAround(player, st);
                if (zoneChanged && cfg.upperEnabled) resyncService.queueUpperRing(player, st);
            } else {
                resyncService.remaskAll(player, st);
            }
        } else if (next == PlayerMaskState.Zone.UNDERGROUND) {
            // Still underground but may have walked into new chunks - slide the
            // unmask window (unmask yang baru, mask lagi yang sudah jauh).
            resyncService.unmaskAround(player, st);
        }
    }
}
