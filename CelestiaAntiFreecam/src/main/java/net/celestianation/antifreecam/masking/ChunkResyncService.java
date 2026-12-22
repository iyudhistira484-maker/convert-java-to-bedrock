package net.celestianation.antifreecam.masking;

import net.celestianation.antifreecam.CelestiaAntiFreecamPlugin;
import net.celestianation.antifreecam.config.MaskConfig;
import net.celestianation.antifreecam.player.PlayerMaskState;
import net.celestianation.antifreecam.util.ChunkKeys;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Drives which chunk columns get resent as real terrain (underground) vs
 * re-sent masked (back on the surface).
 *
 * Resending uses the plain Bukkit/Paper API {@code World#refreshChunk(x, z)}
 * (no NMS). It resends the chunk to everyone watching it, and the resent
 * packet passes back through ChunkDataListener, which decides mask/unmask
 * per viewer.
 *
 * PERFORMANCE: resends are NOT done all at once. They go into a de-duplicated
 * queue that is drained a few chunks per tick (performance.resyncChunksPerTick),
 * so a zone change never causes a single-tick spike of hundreds of chunk
 * packets. All methods here must be called from the main thread.
 */
public final class ChunkResyncService {

    private record Key(UUID world, int x, int z) {}

    private final CelestiaAntiFreecamPlugin plugin;
    private final LinkedHashSet<Key> queue = new LinkedHashSet<>();
    /** Chunk di sekitar player yang baru di-unmask: dikirim duluan & tanpa batas budget. */
    private final LinkedHashSet<Key> urgent = new LinkedHashSet<>();
    private BukkitTask task;

    public ChunkResyncService(CelestiaAntiFreecamPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::drain, 1L, 1L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        queue.clear();
        urgent.clear();
    }

    private void drain() {
        if (queue.isEmpty() && urgent.isEmpty()) return;

        // Urgent (3x3 chunk di sekitar player): kirim semua sekaligus supaya blok di
        // bawah kaki langsung asli, nggak antre di belakang ratusan chunk jauh.
        Iterator<Key> uit = urgent.iterator();
        while (uit.hasNext()) {
            Key k = uit.next();
            uit.remove();
            World w = Bukkit.getWorld(k.world());
            if (w != null && w.isChunkLoaded(k.x(), k.z())) {
                w.refreshChunk(k.x(), k.z());
            }
        }
        if (queue.isEmpty()) return;
        int budget = plugin.configManager().get().resyncChunksPerTick;
        Iterator<Key> it = queue.iterator();
        while (budget > 0 && it.hasNext()) {
            Key k = it.next();
            it.remove();
            World w = Bukkit.getWorld(k.world());
            if (w != null && w.isChunkLoaded(k.x(), k.z())) {
                w.refreshChunk(k.x(), k.z());
                budget--;
            }
        }
    }

    private void enqueue(World world, int cx, int cz) {
        queue.add(new Key(world.getUID(), cx, cz));
    }

    private void enqueueUrgent(World world, int cx, int cz) {
        Key k = new Key(world.getUID(), cx, cz);
        queue.remove(k); // jangan dikirim dua kali
        urgent.add(k);
    }

    /** Kirim ulang satu chunk secepatnya (jalur urgent, tanpa antre di belakang chunk jauh). */
    public void queueUrgent(World world, int cx, int cz) {
        if (world.isChunkLoaded(cx, cz)) enqueueUrgent(world, cx, cz);
    }

    /** Queue a resend of all chunks within `radius` chunks of the player. */
    public void queueAround(Player player, int radius) {
        World world = player.getWorld();
        int centerX = player.getLocation().getBlockX() >> 4;
        int centerZ = player.getLocation().getBlockZ() >> 4;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (world.isChunkLoaded(centerX + dx, centerZ + dz)) {
                    enqueue(world, centerX + dx, centerZ + dz);
                }
            }
        }
    }

    /**
     * Player is underground: mark every chunk within masking.radius.horizontal
     * as "unmasked" for them and queue only the ones that weren't already.
     */
    public void unmaskAround(Player player, PlayerMaskState state) {
        MaskConfig cfg = plugin.configManager().get();
        World world = player.getWorld();
        int centerX = player.getLocation().getBlockX() >> 4;
        int centerZ = player.getLocation().getBlockZ() >> 4;
        int radius = Math.max(0, cfg.radiusHorizontalChunks);

        // ANTI RELOG: sesaat setelah join radius dibatasi (initialRadius), baru melebar setelah
        // lockSeconds. Tanpa ini relog di dekat base langsung membuka radius penuh.
        if (cfg.relogEnabled && cfg.relogLockSeconds > 0 && state.getJoinTimeMs() > 0L
                && System.currentTimeMillis() - state.getJoinTimeMs() < cfg.relogLockSeconds * 1000L) {
            radius = Math.min(radius, cfg.relogInitialRadius);
        }

        // LAYER UNMASK vertikal: layer asli = section player +/- N. Layer baru dihitung ulang hanya
        // kalau player keluar dari inti layer (histeresis), supaya loncat di batas section tidak
        // memicu kirim ulang puluhan chunk berulang-ulang.
        int py = player.getLocation().getBlockY();
        boolean bandChanged = false;
        if (cfg.layerSections > 0) {
            int curMin = state.getBandMinSec();
            int curMax = state.getBandMaxSec();
            boolean hasBand = curMin != Integer.MIN_VALUE;
            // Histeresis dalam blok: layer baru dihitung ulang hanya kalau player sudah mendekati tepi
            // layer. guard = N*16-8 -> saat dihitung ulang masih ada >= guard blok asli di bawah/atas.
            int guard = cfg.layerSections * 16 - 8;
            boolean inCore = hasBand && py - curMin * 16 >= guard && (curMax + 1) * 16 - py > guard;
            if (!inCore) {
                int sy = py >> 4;
                int newMin = sy - cfg.layerSections;
                int newMax = sy + cfg.layerSections;
                if (newMin != curMin || newMax != curMax) {
                    state.setBand(newMin, newMax);
                    bandChanged = true;
                }
            }
        } else if (state.getBandMinSec() != Integer.MIN_VALUE) {
            state.setBand(Integer.MIN_VALUE, Integer.MAX_VALUE);
            bandChanged = true;
        }

        // Already focused on this chunk (dengan radius & layer yang sama) - nothing new to unmask.
        if (!bandChanged && state.getLastFocusChunkX() == centerX && state.getLastFocusChunkZ() == centerZ
                && state.getLastRadius() == radius
                && !state.getUnmaskedChunks().isEmpty()) {
            return;
        }
        state.setLastRadius(radius);
        state.setFocus(centerX, centerZ, player.getLocation().getBlockY() >> 4);

        // JENDELA GESER: chunk yang sudah jauh dari player (di luar radius + releaseExtra) di-mask
        // lagi. Tanpa ini, area yang pernah didekati tetap "asli" selamanya selama player masih
        // underground, dan relog di tempat yang sama langsung membuka seluruh radius.
        int release = radius + cfg.radiusReleaseExtra;
        for (Iterator<Long> rit = state.getUnmaskedChunks().iterator(); rit.hasNext(); ) {
            long rk = rit.next();
            int rcx = ChunkKeys.x(rk);
            int rcz = ChunkKeys.z(rk);
            if (!inWindow(rcx - centerX, rcz - centerZ, release)) {
                rit.remove();
                if (world.isChunkLoaded(rcx, rcz)) enqueue(world, rcx, rcz);
            }
        }

        // Urutan dari yang terdekat ke terjauh (spiral), bukan pojok kiri-atas dulu.
        java.util.List<int[]> offsets = new java.util.ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (!inWindow(dx, dz, radius)) continue; // jendela bulat, bukan kotak
                offsets.add(new int[]{dx, dz});
            }
        }
        offsets.sort(java.util.Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1]));

        for (int[] o : offsets) {
            int cx = centerX + o[0];
            int cz = centerZ + o[1];
            long key = ChunkKeys.key(cx, cz);
            int urgentR = Math.max(1, cfg.urgentRadius);
            boolean near = Math.abs(o[0]) <= urgentR && Math.abs(o[1]) <= urgentR;
            boolean already = state.isChunkUnmasked(key);
            if (!already) state.markUnmasked(key);
            // Chunk 3x3 di sekitar player jalur urgent; sisanya antre per tick, terdekat dulu.
            // Layer berubah: chunk yang sudah asli juga dikirim ulang (layer aslinya bergeser).
            if ((!already || bandChanged) && world.isChunkLoaded(cx, cz)) {
                // Jendela kecil + layer bergeser: semua langsung (jangan sempat lihat fake di bawah kaki).
                if (near || (bandChanged && radius <= 3)) enqueueUrgent(world, cx, cz);
                else enqueue(world, cx, cz);
            }
        }
    }

    /**
     * Apakah chunk (dx, dz) dari chunk player masuk jendela radius r. Bulat (dx^2+dz^2 <= r^2),
     * tapi 3x3 di sekitar player SELALU masuk supaya tidak ada fake di sebelah player.
     */
    private static boolean inWindow(int dx, int dz, int r) {
        if (Math.max(Math.abs(dx), Math.abs(dz)) <= 1) return true;
        return dx * dx + dz * dz <= r * r;
    }

    /**
     * Player is back on the surface: re-send every column that was
     * previously unmasked for them (now masked again), and clear the set.
     */
    public void remaskAll(Player player, PlayerMaskState state) {
        World world = player.getWorld();
        Set<Long> previouslyUnmasked = new HashSet<>(state.getUnmaskedChunks());
        // Chunk yang tadinya kena mask atas juga harus dikirim ulang (jadi asli lagi di atas).
        previouslyUnmasked.addAll(state.getUpperMasked());
        state.clearAllUnmasked();
        state.clearUpperMasked();
        state.clearRevealedStorage();
        state.clearEnclosedCells();
        state.setFocus(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);
        state.setLastRadius(-1);
        state.setBand(Integer.MIN_VALUE, Integer.MAX_VALUE);

        int centerX = player.getLocation().getBlockX() >> 4;
        int centerZ = player.getLocation().getBlockZ() >> 4;
        for (long key : previouslyUnmasked) {
            int cx = ChunkKeys.x(key);
            int cz = ChunkKeys.z(key);
            if (!world.isChunkLoaded(cx, cz)) continue;
            // 3x3 di sekitar player langsung (urgent) supaya blok di atas kepala cepat jadi asli.
            if (Math.abs(cx - centerX) <= 1 && Math.abs(cz - centerZ) <= 1) enqueueUrgent(world, cx, cz);
            else enqueue(world, cx, cz);
        }
    }

    /**
     * Player baru masuk zona UNDERGROUND: chunk yang SUDAH terkirim (asli di atas) dan ada di
     * luar radius unmask juga perlu dikirim ulang supaya kena mask atas. Antre per tick.
     */
    public void queueUpperRing(Player player, PlayerMaskState state) {
        World world = player.getWorld();
        int centerX = player.getLocation().getBlockX() >> 4;
        int centerZ = player.getLocation().getBlockZ() >> 4;
        int radius = Math.max(2, Math.min(player.getViewDistance(), 32));
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int cx = centerX + dx;
                int cz = centerZ + dz;
                if (state.isChunkUnmasked(ChunkKeys.key(cx, cz))) continue; // sudah dikirim ulang oleh unmaskAround
                if (world.isChunkLoaded(cx, cz)) enqueue(world, cx, cz);
            }
        }
    }

    /** Mask atas harus dicabut (misal player jadi exempt/bypass): kirim ulang chunk yang kena mask atas. */
    public void restoreUpper(Player player, PlayerMaskState state) {
        World world = player.getWorld();
        Set<Long> keys = new HashSet<>(state.getUpperMasked());
        state.clearUpperMasked();
        for (long key : keys) {
            int cx = ChunkKeys.x(key);
            int cz = ChunkKeys.z(key);
            if (world.isChunkLoaded(cx, cz)) enqueue(world, cx, cz);
        }
    }

    /**
     * REKONSILIASI: bandingkan chunk yang BENAR-BENAR terakhir dikirim ke client (dicatat di
     * ChunkDataListener) dengan yang seharusnya sekarang (unmasked/band/mask atas). Yang beda
     * dikirim ulang. Menangkap semua kasus chunk nyangkut fake: resend telat/terlewat, band
     * vertikal bergeser untuk chunk di ring release, race antara thread paket dan thread utama.
     */
    public void reconcile(Player player, PlayerMaskState st) {
        MaskConfig cfg = plugin.configManager().get();
        World world = player.getWorld();
        int cx = player.getLocation().getBlockX() >> 4;
        int cz = player.getLocation().getBlockZ() >> 4;
        int maxDist = Math.max(2, player.getViewDistance()) + 2;
        boolean upper = cfg.upperEnabled && st.getZone() == PlayerMaskState.Zone.UNDERGROUND;
        PlayerMaskState.Band band = st.getBand();
        long now = System.currentTimeMillis();
        int urgentR = Math.max(1, cfg.urgentRadius);

        for (Iterator<java.util.Map.Entry<Long, PlayerMaskState.Sig>> it = st.sentEntries().entrySet().iterator();
             it.hasNext(); ) {
            java.util.Map.Entry<Long, PlayerMaskState.Sig> e = it.next();
            long key = e.getKey();
            int kx = ChunkKeys.x(key);
            int kz = ChunkKeys.z(key);
            int dx = kx - cx;
            int dz = kz - cz;
            if (Math.max(Math.abs(dx), Math.abs(dz)) > maxDist) {
                it.remove(); // client sudah membuang chunk ini
                continue;
            }
            boolean unmasked = st.isChunkUnmasked(key);
            PlayerMaskState.Sig want = unmasked
                    ? new PlayerMaskState.Sig(true, upper, band.minSec(), band.maxSec())
                    : new PlayerMaskState.Sig(false, upper, 1, 0);
            if (want.equals(e.getValue())) continue;
            if (!world.isChunkLoaded(kx, kz)) continue;
            if (!st.tryMarkReconcile(key, now, 1500L)) continue;
            if (Math.abs(dx) <= urgentR && Math.abs(dz) <= urgentR) enqueueUrgent(world, kx, kz);
            else enqueue(world, kx, kz);
        }
    }
}
