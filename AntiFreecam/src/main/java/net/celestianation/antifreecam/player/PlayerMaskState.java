package net.celestianation.antifreecam.player;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player runtime state: are they currently "surface" (masked) or
 * "underground" (unmasked), and which chunk columns are currently sent
 * to them unmasked (so we know what to re-mask when they go back up).
 */
public final class PlayerMaskState {

    public enum Zone { SURFACE, UNDERGROUND }

    private volatile Zone zone = Zone.SURFACE;
    private volatile boolean manualBypass = false;
    /** Force masking ON for this player even if they have the bypass permission (for testing). */
    private volatile boolean forceMask = false;

    /** Cached "is exempt" flag; recomputed on the main thread, read from any thread. */
    /** True while exempt for ANY reason (disabled world OR player perm/gamemode/override). */
    private volatile boolean exempt = false;
    /** True while exempt for non-world reasons ONLY (perm/gamemode/override). Safe against spawn->world race. */
    private volatile boolean playerExempt = false;
    /** True if the entity sweep has hidden entities from this viewer. */
    private volatile boolean entitiesHidden = false;

    /** Chunk keys (World#getChunkKey style, packed x/z) currently unmasked for this player. */
    private final Set<Long> unmaskedChunks = ConcurrentHashMap.newKeySet();

    /** Chunk yang SUDAH dikirim ke player ini dengan mask atas (supaya bisa dikembalikan asli saat naik). */
    private final Set<Long> upperMasked = ConcurrentHashMap.newKeySet();

    /** Posisi storage/spawner (BlockPosKey) yang sedang ditampilkan asli karena player dekat. */
    private final Set<Long> revealedStorage = ConcurrentHashMap.newKeySet();



    /** Last section Y (world Y >> 4) the player's unmask "focus" was centered on. */
    private volatile int lastFocusSectionY = Integer.MIN_VALUE;
    private volatile int lastFocusChunkX = Integer.MIN_VALUE;
    private volatile int lastFocusChunkZ = Integer.MIN_VALUE;

    /** Waktu (ms) player ini join; dipakai anti relog (radius unmask dibatasi sesaat setelah join). */
    private volatile long joinTimeMs = 0L;
    /** Radius unmask yang dipakai pada unmaskAround terakhir (supaya pelebaran setelah lock jalan). */
    private volatile int lastRadius = -1;

    /**
     * Layer asli vertikal (index section dunia, inklusif). MIN..MAX = seluruh kolom asli.
     * Disimpan sebagai SATU record immutable supaya pembaca di thread paket tidak pernah
     * melihat min dari band baru dengan max dari band lama (dulu: bocor satu paket chunk).
     */
    public record Band(int minSec, int maxSec) {}

    private volatile Band band = new Band(Integer.MIN_VALUE, Integer.MAX_VALUE);

    public Band getBand() {
        return band;
    }

    public int getBandMinSec() {
        return band.minSec();
    }

    public int getBandMaxSec() {
        return band.maxSec();
    }

    public void setBand(int minSec, int maxSec) {
        this.band = new Band(minSec, maxSec);
    }

    /** True kalau Y (blok) ada di dalam layer asli. */
    public boolean isRealY(int y) {
        Band b = band;
        int sec = y >> 4;
        return sec >= b.minSec() && sec <= b.maxSec();
    }

    public long getJoinTimeMs() {
        return joinTimeMs;
    }

    public void setJoinTimeMs(long joinTimeMs) {
        this.joinTimeMs = joinTimeMs;
    }

    public int getLastRadius() {
        return lastRadius;
    }

    public void setLastRadius(int lastRadius) {
        this.lastRadius = lastRadius;
    }

    public Zone getZone() {
        return zone;
    }

    public void setZone(Zone zone) {
        this.zone = zone;
    }

    public boolean isExemptCached() {
        return exempt;
    }

    public void setExemptCached(boolean exempt) {
        this.exempt = exempt;
    }

    public boolean isPlayerExemptCached() {
        return playerExempt;
    }

    public void setPlayerExemptCached(boolean playerExempt) {
        this.playerExempt = playerExempt;
    }

    public boolean isEntitiesHidden() {
        return entitiesHidden;
    }

    public void setEntitiesHidden(boolean entitiesHidden) {
        this.entitiesHidden = entitiesHidden;
    }

    public boolean isForceMask() {
        return forceMask;
    }

    public void setForceMask(boolean forceMask) {
        this.forceMask = forceMask;
    }

    public boolean isManualBypass() {
        return manualBypass;
    }

    public void setManualBypass(boolean manualBypass) {
        this.manualBypass = manualBypass;
    }

    public Set<Long> getUnmaskedChunks() {
        return unmaskedChunks;
    }

    public boolean isChunkUnmasked(long key) {
        return unmaskedChunks.contains(key);
    }

    public void markUnmasked(long key) {
        unmaskedChunks.add(key);
    }

    public void markMasked(long key) {
        unmaskedChunks.remove(key);
    }

    public Set<Long> getUpperMasked() {
        return upperMasked;
    }

    public void markUpperMasked(long key) {
        upperMasked.add(key);
    }

    public void clearUpperMasked() {
        upperMasked.clear();
    }

    public void clearAllUnmasked() {
        unmaskedChunks.clear();
    }

    public Set<Long> getRevealedStorage() {
        return revealedStorage;
    }

    public void clearRevealedStorage() {
        revealedStorage.clear();
    }

    /** True kalau posisi blok ini tercatat sebagai rongga tertutup yang di-fill fake. */
    public boolean isEnclosedCell(int x, int y, int z) {
        java.util.Set<Long> cells = enclosedByChunk.get(
                net.celestianation.antifreecam.util.ChunkKeys.key(x >> 4, z >> 4));
        if (cells == null || cells.isEmpty()) return false;
        long k = ((long) (y + 2048) << 8) | ((x & 15) << 4) | (z & 15);
        if (cells.contains(k)) return true;
        // Entity/blok bisa berada di sel yang bukan passable (rail, pintu, chest) tapi diapit rongga.
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int[] d : dirs) {
            int nx = x + d[0];
            int ny = y + d[1];
            int nz = z + d[2];
            java.util.Set<Long> nCells = enclosedByChunk.get(
                    net.celestianation.antifreecam.util.ChunkKeys.key(nx >> 4, nz >> 4));
            if (nCells == null) continue;
            long nk = ((long) (ny + 2048) << 8) | ((nx & 15) << 4) | (nz & 15);
            if (nCells.contains(nk)) return true;
        }
        return false;
    }

    /** Buang catatan rongga untuk chunk yang sudah tidak dimuat (memori tidak tumbuh terus). */
    public void pruneEnclosedCells(java.util.function.LongPredicate chunkLoaded) {
        enclosedByChunk.keySet().removeIf(k -> !chunkLoaded.test(k));
        enclosedReleaseAt.keySet().removeIf(k -> !chunkLoaded.test(k));
    }

    /**
     * Sel rongga TERTUTUP (yang di-fill fake) per chunk, sesuai paket chunk terakhir yang dikirim ke
     * player ini. Key sel: ((worldY+2048)<<8) | (localX<<4) | localZ. Dipakai PlayerStateManager untuk
     * tahu kapan player sudah tersambung ke rongga itu (masuk lewat pintu / gali tembok), supaya
     * chunk-nya dikirim ulang dan fake-nya hilang sendiri (bukan harus diklik satu-satu).
     */
    private final java.util.Map<Long, java.util.Set<Long>> enclosedByChunk = new ConcurrentHashMap<>();
    private final java.util.Map<Long, Long> enclosedReleaseAt = new ConcurrentHashMap<>();
    private volatile long lastEnclosedCheckMs = 0L;

    public void setEnclosedCells(long chunkKey, java.util.Set<Long> cells) {
        if (cells == null || cells.isEmpty()) {
            enclosedByChunk.remove(chunkKey);
        } else {
            enclosedByChunk.put(chunkKey, cells);
        }
    }

    public java.util.Set<Long> getEnclosedCells(long chunkKey) {
        return enclosedByChunk.get(chunkKey);
    }

    public boolean hasEnclosedCells() {
        return !enclosedByChunk.isEmpty();
    }

    public void clearEnclosedCells() {
        enclosedByChunk.clear();
        enclosedReleaseAt.clear();
    }

    /** True kalau chunk ini boleh dikirim ulang sekarang (cooldown per chunk supaya tidak spam). */
    public boolean tryMarkEnclosedRelease(long chunkKey, long nowMs, long cooldownMs) {
        Long last = enclosedReleaseAt.get(chunkKey);
        if (last != null && nowMs - last < cooldownMs) return false;
        enclosedReleaseAt.put(chunkKey, nowMs);
        return true;
    }

    public long getLastEnclosedCheckMs() {
        return lastEnclosedCheckMs;
    }

    public void setLastEnclosedCheckMs(long ms) {
        this.lastEnclosedCheckMs = ms;
    }

    /** Chunk dikirim ulang ke client (storage di dalamnya kembali fake): lupakan reveal di chunk itu. */
    public void clearRevealedInChunk(int chunkX, int chunkZ) {
        revealedStorage.removeIf(k ->
                (net.celestianation.antifreecam.util.BlockPosKey.x(k) >> 4) == chunkX
                        && (net.celestianation.antifreecam.util.BlockPosKey.z(k) >> 4) == chunkZ);
    }

    private final java.util.concurrent.atomic.AtomicBoolean revealQueued = new java.util.concurrent.atomic.AtomicBoolean(false);

    /** True kalau pemanggil yang berhasil menandai antrean reveal (supaya tidak dobel). */
    public boolean tryQueueReveal() {
        return revealQueued.compareAndSet(false, true);
    }

    public void clearRevealQueued() {
        revealQueued.set(false);
    }

    public int getLastFocusSectionY() {
        return lastFocusSectionY;
    }

    public int getLastFocusChunkX() {
        return lastFocusChunkX;
    }

    public int getLastFocusChunkZ() {
        return lastFocusChunkZ;
    }

    public void setFocus(int chunkX, int chunkZ, int sectionY) {
        this.lastFocusChunkX = chunkX;
        this.lastFocusChunkZ = chunkZ;
        this.lastFocusSectionY = sectionY;
    }

    // ---- REKONSILIASI: apa yang SEBENARNYA terakhir dikirim ke client per chunk ----
    /** Tanda tangan paket chunk terakhir: unmasked?, mask atas?, layer asli (band). */
    public record Sig(boolean unmasked, boolean upper, int bandMin, int bandMax) {}

    private final java.util.Map<Long, Sig> sentSig = new ConcurrentHashMap<>();
    private final java.util.Map<Long, Long> reconcileAt = new ConcurrentHashMap<>();

    public void recordSent(long chunkKey, Sig sig) {
        sentSig.put(chunkKey, sig);
    }

    public java.util.Map<Long, Sig> sentEntries() {
        return sentSig;
    }

    public void forgetSent(long chunkKey) {
        sentSig.remove(chunkKey);
        reconcileAt.remove(chunkKey);
    }

    public void clearSent() {
        sentSig.clear();
        reconcileAt.clear();
    }

    /** Cooldown per chunk supaya rekonsiliasi tidak spam kalau satu chunk tak kunjung cocok. */
    public boolean tryMarkReconcile(long chunkKey, long nowMs, long cooldownMs) {
        Long last = reconcileAt.get(chunkKey);
        if (last != null && nowMs - last < cooldownMs) return false;
        reconcileAt.put(chunkKey, nowMs);
        return true;
    }
}
