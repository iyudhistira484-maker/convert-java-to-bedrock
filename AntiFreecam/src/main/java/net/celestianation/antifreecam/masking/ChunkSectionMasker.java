package net.celestianation.antifreecam.masking;

import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.world.chunk.BaseChunk;
import com.github.retrooper.packetevents.protocol.world.chunk.Column;
import com.github.retrooper.packetevents.protocol.world.chunk.LightData;
import com.github.retrooper.packetevents.protocol.world.chunk.TileEntity;
import com.github.retrooper.packetevents.protocol.world.chunk.impl.v_1_18.Chunk_v1_18;
import com.github.retrooper.packetevents.protocol.world.chunk.palette.DataPalette;
import com.github.retrooper.packetevents.protocol.world.chunk.palette.GlobalPalette;
import com.github.retrooper.packetevents.protocol.world.chunk.palette.ListPalette;
import com.github.retrooper.packetevents.protocol.world.chunk.palette.SingletonPalette;
import com.github.retrooper.packetevents.protocol.world.chunk.storage.BitStorage;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChunkData;
import net.celestianation.antifreecam.config.MaskConfig;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.List;

/**
 * Rewrites a single outgoing WrapperPlayServerChunkData packet in place.
 * Never touches the actual World - only the packet object PacketEvents is about to send.
 *
 * MASK BAWAH (viewer SURFACE): semua blok di bawah hideBelowY diganti terrain "palsu" yang
 * meniru dunia vanilla: DEEPSLATE di bawah Y 0, campuran stone/deepslate di Y 0..7 (acak, seperti
 * vanilla), STONE di atasnya, plus gumpalan ANDESITE/DIORITE/GRANITE (dan TUFF di deepslate).
 *
 * MASK ATAS (viewer UNDERGROUND): mode NATURAL mengganti terrain di atas upperStartY dengan
 * permukaan yang tampak alami (rumput di atas, dirt, lalu stone) dan tinggi yang diperhalus,
 * jadi bentuk base/rumah tidak kelihatan dari freecam. Mode MIXED = perilaku lama (campuran blok).
 */
public final class ChunkSectionMasker {

    private final MaskConfig cfg;
    private final int minSectionY;
    private final int[] airIds = BlockStateUtil.airIds();

    /** Semua material yang dipakai masker + global id-nya (paralel). */
    private final Material[] mats;
    private final int[] ids;

    private final int maskIdx;
    private final int stoneIdx;
    private final int[] stoneVar;
    private final int deepIdx;
    private final int[] deepVar;
    private final int surfaceIdx;
    private final int[] patchIdx;
    private final int fillerIdx;
    private final int deepFillIdx;
    private final int[] mixedIdx;
    private final SingletonPalette maskSingleton;
    private final int maskSingletonBlockCount;

    public ChunkSectionMasker(MaskConfig cfg, int worldMinY) {
        this.cfg = cfg;
        // Section index 0 corresponds to worldMinY (e.g. -64 -> section -4 in vanilla overworld).
        this.minSectionY = worldMinY >> 4;

        List<Material> m = new ArrayList<>();
        this.maskIdx = reg(m, cfg.maskBlock);
        this.stoneIdx = reg(m, cfg.lowerStone);
        this.stoneVar = regAll(m, cfg.lowerStoneVariants);
        this.deepIdx = reg(m, cfg.lowerDeepslate);
        this.deepVar = regAll(m, cfg.lowerDeepslateVariants);
        this.surfaceIdx = reg(m, cfg.upperSurface);
        this.patchIdx = regAll(m, cfg.upperSurfacePatches);
        this.fillerIdx = reg(m, cfg.upperFiller);
        this.deepFillIdx = reg(m, cfg.upperDeep);
        this.mixedIdx = regAll(m, cfg.upperPalette);

        this.mats = m.toArray(new Material[0]);
        this.ids = new int[mats.length];
        for (int i = 0; i < mats.length; i++) ids[i] = BlockStateUtil.globalIdFor(mats[i]);
        this.maskSingleton = new SingletonPalette(ids[maskIdx]);
        this.maskSingletonBlockCount = isAir(ids[maskIdx]) ? 0 : 4096;

    }

    /**
     * Global id -> "storage/spawner?" cache. Satu Material punya banyak global id
     * (chest facing/waterlogged, shulker warna, furnace lit...), jadi tidak bisa
     * dicocokkan dengan default id saja. Resolusi lewat StateType hanya sekali per id;
     * setelah itu cuma array read. Miss dijaga lock (dipakai banyak packet thread).
     */
    private volatile byte[] espStateCache = new byte[1024]; // 0 belum, 1 target, 2 bukan
    private final Object espCacheLock = new Object();

    private boolean isAntiEspId(int globalId) {
        if (globalId < 0) return false;
        byte[] cache = espStateCache;
        if (globalId >= cache.length) {
            synchronized (espCacheLock) {
                cache = espStateCache;
                if (globalId >= cache.length) {
                    cache = java.util.Arrays.copyOf(cache, Math.max(globalId + 1, cache.length * 2));
                    espStateCache = cache;
                }
            }
        }
        byte v = cache[globalId];
        if (v == 0) {
            synchronized (espCacheLock) {
                v = espStateCache[globalId];
                if (v == 0) {
                    com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState bs =
                            com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState.getByGlobalId(globalId);
                    Material m = bs == null || bs.getType() == null
                            ? null : Material.matchMaterial(bs.getType().getName());
                    v = m != null && cfg.antiEspBlocks.contains(m) ? (byte) 1 : (byte) 2;
                    espStateCache[globalId] = v;
                }
            }
        }
        return v == 1;
    }

    /**
     * Global id -> "bisa ditembus flood-fill?" cache (untuk masking ketertutupan).
     * Air/cave air selalu passable; selain itu passable kalau materinya bukan occluding
     * (air, lava, tanaman, sign, pintu...). Dinding penuh = occluding = penghalang.
     */
    private volatile byte[] passableCache = new byte[1024]; // 0 belum, 1 passable, 2 padat
    private final Object passableCacheLock = new Object();

    private boolean isPassableId(int globalId) {
        if (globalId < 0) return false;
        byte[] cache = passableCache;
        if (globalId >= cache.length) {
            synchronized (passableCacheLock) {
                cache = passableCache;
                if (globalId >= cache.length) {
                    cache = java.util.Arrays.copyOf(cache, Math.max(globalId + 1, cache.length * 2));
                    passableCache = cache;
                }
            }
        }
        byte v = cache[globalId];
        if (v == 0) {
            synchronized (passableCacheLock) {
                v = passableCache[globalId];
                if (v == 0) {
                    Material m = BlockStateUtil.materialForGlobalId(globalId);
                    // SEBELUMNYA !isOccluding: pintu/kaca/slab dianggap tembus, jadi ruangan
                    // di balik pintu ketutup ikut kebuka. Sekarang yang tembus cuma yang
                    // tidak solid (udara, air, lava, tanaman) - pintu/kaca = tembok.
                    boolean passable = isAir(globalId) || (m != null && !m.isSolid())
                            // Kaca/panel/jeruji tembus pandang: ruangan di baliknya jangan di-fill deepslate.
                            || (cfg.glassSeeThrough && BlockStateUtil.isSeeThrough(m));
                    v = passable ? (byte) 1 : (byte) 2;
                    passableCache[globalId] = v;
                }
            }
        }
        return v == 1;
    }

    /**
     * Global id -> "ini sign?" cache. Sign (papan nama) DIKECUALIKAN dari fill
     * ketertutupan: teksnya harus tetap kelihatan seperti semula. Chest/minecart
     * tetap disamar/dihide seperti aturan anti ESP semula - pengecualian ini
     * khusus sign, dan hanya untuk masking ketertutupan di layer asli (di chunk
     * yang memang di-mask penuh, sign tetap ikut fake seperti perilaku lama).
     */
    private volatile byte[] signCache = new byte[1024]; // 0 belum, 1 sign, 2 bukan
    private final Object signCacheLock = new Object();

    private boolean isSignId(int globalId) {
        if (globalId < 0) return false;
        byte[] cache = signCache;
        if (globalId >= cache.length) {
            synchronized (signCacheLock) {
                cache = signCache;
                if (globalId >= cache.length) {
                    cache = java.util.Arrays.copyOf(cache, Math.max(globalId + 1, cache.length * 2));
                    signCache = cache;
                }
            }
        }
        byte v = cache[globalId];
        if (v == 0) {
            synchronized (signCacheLock) {
                v = signCache[globalId];
                if (v == 0) {
                    Material m = BlockStateUtil.materialForGlobalId(globalId);
                    v = m != null && m.name().endsWith("_SIGN") ? (byte) 1 : (byte) 2;
                    signCache[globalId] = v;
                }
            }
        }
        return v == 1;
    }

    /** Hasil maskColumn: posisi storage yang disamar + sel udara tertutup yang di-fill fake. */
    public static final class MaskResult {
        public java.util.Set<Long> espReplaced = java.util.Collections.emptySet();
        /** Key lokal paket: ((worldY+2048)<<8) | (localX<<4) | localZ. */
        public java.util.Set<Long> enclosedCells = java.util.Collections.emptySet();
    }

    /** Grid hasil flood-fill ketertutupan untuk satu kolom (hanya di dalam band+volume). */
    static final class Enclosed {
        int y0;
        int height;
        boolean[] passable; // per sel volume
        boolean[] open;     // per sel volume: terhubung ke seed (gua terbuka/player/permukaan)
        java.util.Set<Long> cells = java.util.Collections.emptySet(); // passable && !open

        int idx(int wx, int wy, int wz, int baseX, int baseZ) {
            int ly = wy - y0;
            if (ly < 0 || ly >= height) return -1;
            int lx = wx - baseX;
            int lz = wz - baseZ;
            if (lx < 0 || lx > 15 || lz < 0 || lz > 15) return -1;
            return (ly << 8) | (lz << 4) | lx;
        }

        boolean isEnclosed(int wx, int wy, int wz, int baseX, int baseZ) {
            int i = idx(wx, wy, wz, baseX, baseZ);
            return i >= 0 && passable[i] && !open[i];
        }

    }

    /**
     * Flood-fill (6 arah) di dalam volume band pada SATU kolom paket.
     *
     * Seed (dianggap terbuka):
     *  - sel passable di tepi kolom (x/z 0 atau 15): gua sejati selalu menyeberang chunk;
     *    data chunk tetangga memang tidak ada di paket ini, jadi ini batas yang disadari.
     *  - sel di tepi atas/bawah volume yang sel di luar volumenya juga passable:
     *    poros gua vertikal yang keluar dari layer unmask.
     *  - sel berisi badan player asli (bukan kamera client): ruangan tempat player
     *    berdiri selalu terbuka untuk dia.
     *
     * Sel passable yang tidak terjangkau seed = rongga ketutup tembok.
     * Fungsi ini murni membaca sections (tidak mengubah apa pun) dan bisa dites terpisah.
     */
    static Enclosed computeEnclosed(BaseChunk[] sections, int minSectionY,
                                    int bandMin, int bandMax, int hideBelowY,
                                    int baseX, int baseZ,
                                    double viewerX, double viewerY, double viewerZ,
                                    int maxCells,
                                    java.util.function.IntPredicate passable) {
        Enclosed out = new Enclosed();
        if (sections == null || sections.length == 0) return out;
        if (bandMin == Integer.MIN_VALUE) return out; // layer mati: jangan flood seluruh kolom
        // Tidak ada layer asli (player di permukaan / chunk di luar radius): hasilnya tidak akan
        // pernah dipakai, jadi jangan buang 16 ribu sel flood + ~100 KB alokasi per paket chunk.
        if (bandMin > bandMax) return out;

        // Volume diperluas 2 section ke atas/bawah band supaya rongga yang memanjang
        // keluar band tidak ke-seed dari tepi volume (dulu: ruangan yang menyentuh
        // tepi band langsung dianggap terbuka). Yang di-fill tetap hanya sel di band.
        int hideSec = (hideBelowY - 1) >> 4;
        int secLo = Math.max(bandMin - 2, minSectionY);
        int secHi = Math.min(Math.min(bandMax + 2, hideSec), minSectionY + sections.length - 1);
        if (secHi < secLo) return out;

        int y0 = secLo * 16;
        int y1 = Math.min(secHi * 16 + 15, hideBelowY - 1);
        if (y1 < y0) return out;
        int height = y1 - y0 + 1;
        int volume = height << 8;
        if (volume > maxCells) return out; // pengaman lag: fallback ke perilaku lama

        out.y0 = y0;
        out.height = height;
        out.passable = new boolean[volume];
        out.open = new boolean[volume];

        for (int ly = 0; ly < height; ly++) {
            int wy = y0 + ly;
            BaseChunk sec = sections[(wy >> 4) - minSectionY];
            if (sec == null) continue;
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    out.passable[(ly << 8) | (lz << 4) | lx] = passable.test(sec.getBlockId(lx, wy & 15, lz));
                }
            }
        }

        int[] stack = new int[volume];
        int sp = 0;
        // seed tepi kolom + tepi volume (dengan cek sel tetangga di level paket)
        for (int ly = 0; ly < height; ly++) {
            int wy = y0 + ly;
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    boolean border = lx == 0 || lx == 15 || lz == 0 || lz == 15;
                    boolean edgeY = ly == 0 || ly == height - 1;
                    if (!border && !edgeY) continue;
                    int i = (ly << 8) | (lz << 4) | lx;
                    if (!out.passable[i]) continue;
                    if (edgeY && !border) {
                        int ny = ly == 0 ? wy - 1 : wy + 1;
                        int nsecIdx = (ny >> 4) - minSectionY;
                        if (nsecIdx < 0 || nsecIdx >= sections.length || sections[nsecIdx] == null) continue;
                        if (!passable.test(sections[nsecIdx].getBlockId(lx, ny & 15, lz))) continue;
                    }
                    if (!out.open[i]) {
                        out.open[i] = true;
                        stack[sp++] = i;
                    }
                }
            }
        }
        // seed badan player asli
        if (!Double.isNaN(viewerX)) {
            int px = (int) Math.floor(viewerX) - baseX;
            int pz = (int) Math.floor(viewerZ) - baseZ;
            // Kaki DAN kepala: player yang berdiri di bawah langit-langit rendah / pintu tidak boleh
            // kehilangan seed hanya karena sel kakinya padat.
            for (int dy = 0; dy <= 1; dy++) {
                int py = (int) Math.floor(viewerY) - y0 + dy;
                if (px >= 0 && px < 16 && pz >= 0 && pz < 16 && py >= 0 && py < height) {
                    int i = (py << 8) | (pz << 4) | px;
                    out.passable[i] = true;
                    if (!out.open[i]) {
                        out.open[i] = true;
                        stack[sp++] = i;
                    }
                }
            }
        }

        while (sp > 0) {
            int i = stack[--sp];
            int lx = i & 15;
            int lz = (i >> 4) & 15;
            int ly = i >> 8;
            if (lx > 0 && out.passable[i - 1] && !out.open[i - 1]) { out.open[i - 1] = true; stack[sp++] = i - 1; }
            if (lx < 15 && out.passable[i + 1] && !out.open[i + 1]) { out.open[i + 1] = true; stack[sp++] = i + 1; }
            if (lz > 0 && out.passable[i - 16] && !out.open[i - 16]) { out.open[i - 16] = true; stack[sp++] = i - 16; }
            if (lz < 15 && out.passable[i + 16] && !out.open[i + 16]) { out.open[i + 16] = true; stack[sp++] = i + 16; }
            if (ly > 0 && out.passable[i - 256] && !out.open[i - 256]) { out.open[i - 256] = true; stack[sp++] = i - 256; }
            if (ly < height - 1 && out.passable[i + 256] && !out.open[i + 256]) { out.open[i + 256] = true; stack[sp++] = i + 256; }
        }

        java.util.Set<Long> cells = new java.util.HashSet<>();
        for (int ly = 0; ly < height; ly++) {
            int wy = y0 + ly;
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    int i = (ly << 8) | (lz << 4) | lx;
                    if (out.passable[i] && !out.open[i]) {
                        cells.add(((long) (wy + 2048) << 8) | (lx << 4) | lz);
                    }
                }
            }
        }
        out.cells = cells;
        return out;
    }

    private static int reg(List<Material> list, Material mat) {
        int i = list.indexOf(mat);
        if (i < 0) {
            list.add(mat);
            i = list.size() - 1;
        }
        return i;
    }

    private static int[] regAll(List<Material> list, List<Material> src) {
        int[] out = new int[src.size()];
        for (int i = 0; i < out.length; i++) out[i] = reg(list, src.get(i));
        return out;
    }

    // ------------------------------------------------------------------ noise helpers

    private static int hash(int x, int y, int z, int salt) {
        int h = x * 0x1F1F1F1F ^ y * 0x7A6C3D2B ^ z * 0x3C6EF372 ^ salt * 0x9E3779B1;
        h ^= h >>> 15; h *= 0x2C1B3C6D;
        h ^= h >>> 12; h *= 0x297A2D39;
        h ^= h >>> 15;
        return h;
    }

    private static float lat(int x, int y, int z, int salt) {
        return (hash(x, y, z, salt) & 0xFFFF) / 65535f;
    }

    private static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /** Value noise 3D yang mulus (0..1), skala 2^shift blok. Deterministik dari koordinat dunia. */
    private static float noise(int wx, int wy, int wz, int shift, int salt) {
        int s = 1 << shift;
        int m = s - 1;
        int x0 = wx >> shift, y0 = wy >> shift, z0 = wz >> shift;
        float fx = smooth((wx & m) / (float) s);
        float fy = smooth((wy & m) / (float) s);
        float fz = smooth((wz & m) / (float) s);
        float x00 = lerp(lat(x0, y0, z0, salt), lat(x0 + 1, y0, z0, salt), fx);
        float x10 = lerp(lat(x0, y0 + 1, z0, salt), lat(x0 + 1, y0 + 1, z0, salt), fx);
        float x01 = lerp(lat(x0, y0, z0 + 1, salt), lat(x0 + 1, y0, z0 + 1, salt), fx);
        float x11 = lerp(lat(x0, y0 + 1, z0 + 1, salt), lat(x0 + 1, y0 + 1, z0 + 1, salt), fx);
        return lerp(lerp(x00, x10, fy), lerp(x01, x11, fy), fz);
    }

    // ------------------------------------------------------------------ MASK BAWAH

    /** Index material (di tabel mats/ids) untuk blok fake di koordinat dunia ini (mask bawah). */
    private int lowerIndex(int wx, int wy, int wz) {
        if (!cfg.lowerNatural) return maskIdx;

        int dsY = cfg.lowerDeepslateBelowY;
        int span = cfg.lowerDeepslateTransition;
        boolean deep;
        if (wy < dsY) {
            deep = true;
        } else if (span > 0 && wy < dsY + span) {
            // Mirip vanilla: makin naik dari batas, makin kecil peluang deepslate.
            int rem = dsY + span - wy; // span..1
            deep = Math.floorMod(hash(wx, wy, wz, 7), span + 1) < rem;
        } else {
            deep = false;
        }

        int base = deep ? deepIdx : stoneIdx;
        int[] vars = deep ? deepVar : stoneVar;
        if (vars.length == 0) return base;

        // Gumpalan varian (andesite/diorite/granite/tuff), resolusi 2x2x2 supaya murah.
        int qx = wx & ~1, qy = wy & ~1, qz = wz & ~1;
        if (noise(qx, qy, qz, 3, deep ? 53 : 11) > cfg.lowerVariantThreshold) {
            float n2 = noise(qx, qy, qz, 4, deep ? 59 : 23);
            int i = (int) (n2 * vars.length);
            if (i >= vars.length) i = vars.length - 1;
            return vars[i];
        }
        return base;
    }

    /** Material fake mask bawah di koordinat dunia (untuk BLOCK_CHANGE yang ditulis ulang). */
    public Material lowerMaterialAt(int wx, int wy, int wz) {
        return mats[lowerIndex(wx, wy, wz)];
    }

    /** Material fake untuk blok storage/spawner (dipakai juga oleh BLOCK_CHANGE). */
    public Material antiEspFakeAt(int wx, int wy, int wz) {
        // HARUS sama persis dengan blok yang dikirim di paket chunk (lowerIndex, termasuk
        // gumpalan variant). Sebelumnya memakai deepslate/stone polos, jadi di ~1/3 posisi
        // client menerima BLOCK_CHANGE yang BEDA dari blok yang sudah dia punya - itu sinyal
        // yang dibaca Player Bypass 2 dan juga terlihat sebagai blok janggal.
        return lowerMaterialAt(wx, wy, wz);
    }

    /**
     * Masks every section of the packet's column that lies (even partially)
     * below cfg.hideBelowY. Sections fully >= hideBelowY are left untouched.
     *
     * Setelah blok ditimpa, palette section dipadatkan. PalettedContainer tidak pernah
     * membuang entry lama, jadi tanpa langkah ini palette tetap menyimpan amethyst/geode
     * asli walaupun tidak ada satu blok pun yang memakainya - mod seperti Amethyst Bypass
     * dan Sus Chunk Finder memindai palette, bukan blok.
     *
     * ANTI ESP: blok storage/spawner yang dekat viewer (revealRadius) dilewati, jadi
     * chest/spawner terdekat tetap asli dan bisa dipakai. Yang jauh tetap jadi fake
     * terrain. viewer NaN (player belum ter-resolve) = semuanya disamar (fail-closed).
     *
     * KETERTUTUPAN: di dalam layer asli, sel udara yang tidak terhubung ke seed
     * terbuka (tepi kolom / poros vertikal / badan player) di-fill fake juga.
     * Gua terbuka tetap asli; ruangan ketutup tembok tetap fake walau layer-nya asli.
     */
    public MaskResult maskColumn(WrapperPlayServerChunkData packet,
                                 double viewerX, double viewerY, double viewerZ,
                                 int bandMin, int bandMax) {
        MaskResult result = new MaskResult();
        ClientVersion version = BlockStateUtil.serverVersion();
        BaseChunk[] sections = packet.getColumn().getChunks();
        if (sections == null) return result;

        int baseX = packet.getColumn().getX() << 4;
        int baseZ = packet.getColumn().getZ() << 4;

        boolean espOn = cfg.antiEspEnabled && !cfg.antiEspBlocks.isEmpty();
        // Mode lineOfSight: reveal ditentukan thread utama (raycast) setelah chunk terkirim, jadi di
        // paket chunk semua storage/spawner disamar dulu (tidak ada pengecualian jarak).
        boolean useReveal = espOn && !Double.isNaN(viewerX) && !cfg.antiEspLineOfSight;
        double reveal2 = cfg.antiEspRevealRadius * cfg.antiEspRevealRadius;

        Enclosed enclosed = cfg.enclosedEnabled
                ? computeEnclosed(sections, minSectionY, bandMin, bandMax, cfg.hideBelowY,
                        baseX, baseZ, viewerX, viewerY, viewerZ, cfg.enclosedMaxCells, this::isPassableId)
                : new Enclosed();
        if (!enclosed.cells.isEmpty()) result.enclosedCells = enclosed.cells;
        boolean[] secHasEnclosed = enclosed.cells.isEmpty() ? null : new boolean[sections.length];
        if (secHasEnclosed != null) {
            for (long k : enclosed.cells) {
                int wy = (int) (k >> 8) - 2048;
                int si = (wy >> 4) - minSectionY;
                if (si >= 0 && si < secHasEnclosed.length) secHasEnclosed[si] = true;
            }
        }

        for (int i = 0; i < sections.length; i++) {
            BaseChunk section = sections[i];
            if (section == null) continue;

            int secIdx = minSectionY + i;
            int sectionBaseY = secIdx * 16;
            // limitAll: layer blok yang di-mask penuh (di bawah hideBelowY); limitEsp: sampai mana
            // anti ESP berlaku (antiEspMaxY >= hideBelowY, jadi zona stone di atas garis ikut).
            int limitAll = Math.min(16, cfg.hideBelowY - sectionBaseY);
            int limitEsp = espOn ? Math.min(16, cfg.antiEspMaxY - sectionBaseY) : 0;
            int localLimit = Math.max(limitAll, limitEsp);
            if (localLimit <= 0) continue; // seluruh section di atas garis mask dan di atas batas anti ESP

            // LAYER UNMASK: section di dalam layer asli tidak di-mask, TAPI anti ESP tetap jalan
            // (storage/spawner yang jauh dari viewer tetap jadi fake walau chunk-nya asli).
            boolean real = secIdx >= bandMin && secIdx <= bandMax;
            boolean onlyEsp = real || limitAll <= 0;
            boolean secEnclosed = real && secHasEnclosed != null && secHasEnclosed[i];
            if (onlyEsp && !espOn && !secEnclosed) continue;
            if (onlyEsp && !secEnclosed && !paletteMayHaveEsp(section)) continue;

            boolean changed = false;
            // O(1) fast-path: fully masked section with Anti-ESP off and flat mask block.
            // Replaces the entire section with a cached SingletonPalette (0 loops, 0 compactPalette,
            // ~2-byte wire encoding instead of ~2 KB per section).
            if (!real && !espOn && limitAll >= 16 && !cfg.lowerNatural) {
                if (section instanceof Chunk_v1_18 s) {
                    DataPalette dp = s.getChunkData();
                    if (dp != null) {
                        dp.palette = maskSingleton;
                        dp.storage = null;
                        s.setBlockCount(maskSingletonBlockCount);
                        continue;
                    }
                }
                int fillId = ids[maskIdx];
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        for (int y = 0; y < 16; y++) {
                            section.set(version, x, y, z, fillId);
                        }
                    }
                }
                compactPalette(section);
                continue;
            }
            // Fast-path for lower.natural: true (keeps natural deepslate/stone look without
            // 4,096 section.set() calls or compactPalette() — 8x fewer noise calls outside transition).
            if (!real && !espOn && limitAll >= 16 && section instanceof Chunk_v1_18 s) {
                if (fillNaturalFullSection(s, baseX, sectionBaseY, baseZ)) continue;
            }
            if (!real && !espOn) {
                int fillFlat = cfg.lowerNatural ? -1 : ids[maskIdx];
                if (fillFlat >= 0 && section instanceof Chunk_v1_18 s) {
                    DataPalette dp = s.getChunkData();
                    if (dp != null && dp.palette instanceof SingletonPalette sp && sp.idToState(0) == fillFlat) {
                        continue;
                    }
                }
                for (int x = 0; x < 16; x++) {
                    int wx = baseX + x;
                    for (int z = 0; z < 16; z++) {
                        int wz = baseZ + z;
                        for (int y = 0; y < limitAll; y++) {
                            int id = fillFlat >= 0 ? fillFlat : ids[lowerIndex(wx, sectionBaseY + y, wz)];
                            section.set(version, x, y, z, id);
                            changed = true;
                        }
                    }
                }
                if (changed) compactPalette(section);
                continue;
            }
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    int wx = baseX + x;
                    int wz = baseZ + z;
                    for (int y = 0; y < localLimit; y++) {
                        int wy = sectionBaseY + y;
                        boolean masked = !real && y < limitAll; // blok yang di-mask penuh
                        int rawId = section.getBlockId(x, y, z);
                        // Sign (papan nama) dikecualikan dari fill ketertutupan: teksnya
                        // harus tetap ada seperti semula. Di chunk yang di-mask penuh
                        // sign tetap ikut fake (masked=true di bawah), sama seperti dulu.
                        boolean enclosedCell = real && y < limitAll && !isSignId(rawId)
                                && enclosed.isEnclosed(wx, wy, wz, baseX, baseZ);
                        if (!masked && !enclosedCell && !espOn) continue;
                        boolean esp = espOn && isAntiEspId(rawId);
                        if (!masked && !enclosedCell && !esp) continue; // di luar mask: anti ESP / ketertutupan saja
                        if (esp && useReveal && reveal2 > 0
                                && !touchesEnclosedOnly(enclosed, wx, wy, wz, baseX, baseZ)) {
                            double dx = wx + 0.5 - viewerX;
                            double dy = wy + 0.5 - viewerY;
                            double dz = wz + 0.5 - viewerZ;
                            if (dx * dx + dy * dy + dz * dz <= reveal2) continue; // dekat & terbuka: asli
                        }
                        int idx = lowerIndex(wx, wy, wz);
                        section.set(version, x, y, z, ids[idx]);
                        changed = true;
                        if (esp) {
                            if (result.espReplaced.isEmpty()) result.espReplaced = new java.util.HashSet<>();
                            result.espReplaced.add(((long) (wy + 2048) << 8) | (x << 4) | z);
                        }
                    }
                }
            }
            if (changed) compactPalette(section);
        }
        return result;
    }

    /**
     * Direct 4-bit palette+storage writer for fully masked natural sections (stone/deepslate/variants).
     * Avoids 4,096 section.set() calls and compactPalette(); outside the deepslate transition band,
     * evaluates noise only once per 2x2x2 cube (8x fewer noise/hash calls).
     */
    private boolean fillNaturalFullSection(Chunk_v1_18 section, int baseX, int sectionBaseY, int baseZ) {
        if (mats.length > 16) return false;
        DataPalette dp = section.getChunkData();
        if (dp == null) return false;

        int[] localMap = new int[mats.length];
        java.util.Arrays.fill(localMap, -1);
        int[] used = new int[mats.length];
        int usedCount = 0;
        long[] data = new long[256];

        int dsY = cfg.lowerDeepslateBelowY;
        int span = cfg.lowerDeepslateTransition;
        boolean inTransition = span > 0 && sectionBaseY < dsY + span && sectionBaseY + 15 >= dsY;

        if (!inTransition) {
            for (int qy = 0; qy < 16; qy += 2) {
                int wy = sectionBaseY + qy;
                int yRow = qy << 4;
                for (int qz = 0; qz < 16; qz += 2) {
                    int wz = baseZ + qz;
                    long row = 0L;
                    for (int qx = 0; qx < 16; qx += 2) {
                        int matIdx = lowerIndex(baseX + qx, wy, wz);
                        int lid = localMap[matIdx];
                        if (lid < 0) {
                            lid = usedCount++;
                            localMap[matIdx] = lid;
                            used[lid] = ids[matIdx];
                        }
                        long pair = ((long) lid) | (((long) lid) << 4);
                        row |= pair << (qx << 2);
                    }
                    int r0 = yRow | qz;
                    data[r0] = row;
                    data[r0 + 1] = row;
                    data[r0 + 16] = row;
                    data[r0 + 17] = row;
                }
            }
        } else {
            for (int y = 0; y < 16; y++) {
                int wy = sectionBaseY + y;
                int yRow = y << 4;
                for (int z = 0; z < 16; z++) {
                    int wz = baseZ + z;
                    long row = 0L;
                    for (int x = 0; x < 16; x++) {
                        int matIdx = lowerIndex(baseX + x, wy, wz);
                        int lid = localMap[matIdx];
                        if (lid < 0) {
                            lid = usedCount++;
                            localMap[matIdx] = lid;
                            used[lid] = ids[matIdx];
                        }
                        row |= ((long) lid) << (x << 2);
                    }
                    data[yRow | z] = row;
                }
            }
        }

        if (usedCount == 0) return false;
        if (usedCount == 1) {
            dp.palette = new SingletonPalette(used[0]);
            dp.storage = null;
            section.setBlockCount(isAir(used[0]) ? 0 : 4096);
        } else {
            dp.palette = new ListPalette(4, java.util.Arrays.copyOf(used, usedCount));
            dp.storage = new BitStorage(4, 4096, data);
            section.setBlockCount(4096);
        }
        return true;
    }

    /** True kalau sel ini menyentuh rongga tertutup dan tidak menyentuh udara terbuka sama sekali. */
    private static boolean touchesEnclosedOnly(Enclosed e, int wx, int wy, int wz, int baseX, int baseZ) {
        if (e.passable == null || e.cells.isEmpty()) return false;
        boolean enclosedTouch = false;
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int[] d : dirs) {
            int nx = wx + d[0];
            int ny = wy + d[1];
            int nz = wz + d[2];
            int ni = e.idx(nx, ny, nz, baseX, baseZ);
            if (ni < 0 || !e.passable[ni]) continue;
            if (e.open[ni]) return false; // menyentuh udara terbuka: boleh reveal
            enclosedTouch = true;
        }
        return enclosedTouch;
    }

    /** Gelapkan light tepat pada sel tertutup yang sudah di-fill fake (hanya layer asli). */
    public void maskEnclosedLight(WrapperPlayServerChunkData packet, java.util.Set<Long> enclosedCells) {
        if (!cfg.maskLight || enclosedCells == null || enclosedCells.isEmpty()) return;
        LightData light = packet.getLightData();
        if (light == null) return;
        BaseChunk[] sections = packet.getColumn().getChunks();
        int sectionCount = sections != null ? sections.length : inferredSectionCount(light);
        LightMasker.maskCells(light, sectionCount, minSectionY, enclosedCells);
    }

    /** Cek cepat lewat palette: section ini mungkin berisi storage/spawner anti ESP? */
    private boolean paletteMayHaveEsp(BaseChunk section) {
        if (!(section instanceof Chunk_v1_18 s)) return true;
        DataPalette dp = s.getChunkData();
        if (dp == null || dp.palette == null || dp.palette instanceof GlobalPalette) return true;
        int n = dp.palette.size();
        for (int i = 0; i < n; i++) {
            if (isAntiEspId(dp.palette.idToState(i))) return true;
        }
        return false;
    }

    /**
     * Buang entry palette yang tidak dipakai storage lagi (state asli yang sudah ditimpa).
     * Storage tidak dialokasi ulang: id lama dipetakan ke id baru di tempat.
     */
    static void compactPalette(BaseChunk section) {
        if (!(section instanceof Chunk_v1_18 s)) return;
        DataPalette dp = s.getChunkData();
        if (dp == null || dp.storage == null || dp.palette == null) return;
        if (dp.palette instanceof GlobalPalette) return; // tidak ada palette yang bocor

        int paletteSize = dp.palette.size();
        if (paletteSize <= 0) return;

        int[] oldToState = new int[paletteSize];
        for (int i = 0; i < paletteSize; i++) oldToState[i] = dp.palette.idToState(i);

        int[] oldToNew = new int[paletteSize];
        java.util.Arrays.fill(oldToNew, -1);
        int[] usedStates = new int[paletteSize];
        int usedCount = 0;
        for (int idx = 0; idx < 4096; idx++) {
            int oldId = dp.storage.get(idx);
            if (oldId < 0 || oldId >= paletteSize) return; // data aneh, jangan disentuh
            if (oldToNew[oldId] == -1) {
                oldToNew[oldId] = usedCount;
                usedStates[usedCount++] = oldToState[oldId];
            }
        }
        if (usedCount == paletteSize) return; // sudah padat

        int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(Math.max(1, usedCount - 1)));
        ListPalette fresh = new ListPalette(bits);
        for (int i = 0; i < usedCount; i++) fresh.stateToId(usedStates[i]);

        for (int idx = 0; idx < 4096; idx++) {
            dp.storage.set(idx, oldToNew[dp.storage.get(idx)]);
        }
        dp.palette = fresh;
    }

    /**
     * Mask light payload untuk section yang bloknya di-mask bawah. Dipanggil bersama
     * maskColumn: tanpa ini, Light Debug / Player Bypass tetap bisa membaca cahaya asli
     * (torch, lava, base) walau bloknya sudah fake stone.
     */
    /** Light ikut layer unmask: section di [bandMin, bandMax] tidak digelapkan. */
    public void maskLight(WrapperPlayServerChunkData packet, int bandMin, int bandMax) {
        if (!cfg.maskLight) return;
        LightData light = packet.getLightData();
        if (light == null) return;

        BaseChunk[] sections = packet.getColumn().getChunks();
        int sectionCount = sections != null ? sections.length : inferredSectionCount(light);
        LightMasker.maskSections(light, sectionCount, minSectionY, cfg.hideBelowY, bandMin, bandMax);
    }

    /** Mask ATAS untuk light: block light di atas upperStartY digelapkan (viewer underground). */
    public void maskUpperLight(WrapperPlayServerChunkData packet) {
        if (!cfg.maskLight || !cfg.maskUpperLight) return;
        LightData light = packet.getLightData();
        if (light == null) return;

        BaseChunk[] sections = packet.getColumn().getChunks();
        int sectionCount = sections != null ? sections.length : inferredSectionCount(light);
        LightMasker.maskBlockLightAbove(light, sectionCount, minSectionY, cfg.upperStartY());
    }

    /**
     * Buang block entity (chest, spawner, sign, furnace...) dari paket chunk untuk area yang
     * di-mask. BLOCK_ENTITY_DATA terpisah sudah di-cancel BlockLeakGuardListener, tapi daftar
     * block entity ikut menempel di CHUNK_DATA - tanpa ini mod seperti Block Entity Debug
     * tetap bisa melihat isi base walaupun bloknya sudah fake.
     *
     * Yang dekat viewer tidak disentuh: chest dekat tetap asli (bisa dibuka), yang jauh tetap
     * samar. Jarak diukur ke blok tile entity, bukan ke chunk, dan memakai radius yang sama
     * dengan bloknya - kalau tile entity dikirim lebih jauh dari radius blok, client akan
     * punya chest "hantu" di posisi yang bloknya masih deepslate.
     */
    public void maskBlockEntities(WrapperPlayServerChunkData packet, boolean maskLower, boolean maskUpper,
                                    double viewerX, double viewerY, double viewerZ,
                                    int bandMin, int bandMax, java.util.Set<Long> espReplaced,
                                    java.util.Set<Long> enclosedCells) {
        if (!cfg.maskBlockEntities) return;
        Column column = packet.getColumn();
        TileEntity[] tes = column.getTileEntities();
        if (tes == null || tes.length == 0) return;

        double reveal2 = cfg.antiEspRevealRadius * cfg.antiEspRevealRadius;
        boolean useReveal = cfg.antiEspEnabled && !Double.isNaN(viewerX) && reveal2 > 0
                && !cfg.antiEspLineOfSight;

        List<TileEntity> keep = new ArrayList<>(tes.length);
        for (TileEntity te : tes) {
            if (te == null) continue;
            // 1.18+ mengirim Y absolut di paket chunk.
            int y = te.getY();
            boolean hide = false;
            boolean enclosedHit = false;
            if (maskLower && y < cfg.hideBelowY) {
                int sec = y >> 4;
                boolean real = sec >= bandMin && sec <= bandMax;
                if (!real) {
                    hide = true; // di luar layer asli: semua block entity disamar
                } else {
                    // di dalam layer asli: yang bloknya diganti fake (storage/spawner jauh)
                    // atau yang posisinya di rongga tertutup (sign/banner di balik tembok)
                    long k = ((long) (y + 2048) << 8) | ((te.getX() & 15) << 4) | (te.getZ() & 15);
                    enclosedHit = enclosedCells != null && (enclosedCells.contains(k)
                            || touchesEnclosedSet(enclosedCells, te.getX() & 15, y, te.getZ() & 15));
                    hide = enclosedHit || (espReplaced != null && espReplaced.contains(k));
                }
            } else if (maskLower && y < cfg.antiEspMaxY && espReplaced != null && !espReplaced.isEmpty()) {
                // zona stone di atas garis mask: hanya block entity yang bloknya diganti fake
                long k = ((long) (y + 2048) << 8) | ((te.getX() & 15) << 4) | (te.getZ() & 15);
                hide = espReplaced.contains(k);
            }
            if (maskUpper && y >= cfg.upperStartY()) hide = true;
            // Sign (papan nama) dikecualikan dari hide ketertutupan: bloknya tidak
            // di-fill (cek section asli di posisi ini) dan teksnya tetap terkirim
            // seperti semula. Chest/minecart/storage tetap hide seperti aturan semula.
            if (hide && isSignAt(column, te, y)) hide = false;
            if (hide && useReveal && !enclosedHit) {
                double dx = column.getX() * 16 + te.getX() + 0.5 - viewerX;
                double dy = y + 0.5 - viewerY;
                double dz = column.getZ() * 16 + te.getZ() + 0.5 - viewerZ;
                if (dx * dx + dy * dy + dz * dz <= reveal2) hide = false; // dekat: asli
            }
            if (!hide) keep.add(te);
        }
        if (keep.size() == tes.length) return;

        packet.setColumn(copyWithTileEntities(column, keep.toArray(new TileEntity[0])));
    }

    /** True kalau blok di posisi tile entity ini (di paket yang sedang diproses) adalah sign. */
    private boolean isSignAt(Column column, TileEntity te, int y) {
        BaseChunk[] secs = column.getChunks();
        if (secs == null) return false;
        int si = (y >> 4) - minSectionY;
        if (si < 0 || si >= secs.length || secs[si] == null) return false;
        return isSignId(secs[si].getBlockId(te.getX() & 15, y & 15, te.getZ() & 15));
    }

    /** True kalau ada sel tertutup di 6 tetangga sel lokal ini (x/z lokal 0..15, y dunia). */
    private static boolean touchesEnclosedSet(java.util.Set<Long> enclosedCells, int lx, int y, int lz) {
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int[] d : dirs) {
            long nk = ((long) (y + d[1] + 2048) << 8) | ((lx + d[0]) << 4) | (lz + d[2]);
            if (enclosedCells.contains(nk)) return true;
        }
        return false;
    }

    /** Column tidak punya setter tile entity, jadi field lain disalin persis seperti aslinya. */
    private static Column copyWithTileEntities(Column old, TileEntity[] tes) {
        int x = old.getX();
        int z = old.getZ();
        boolean full = old.isFullChunk();
        BaseChunk[] chunks = old.getChunks();

        if (old.hasHeightMaps()) {
            if (old.getHeightMaps() != null) {
                if (old.hasBiomeData()) {
                    if (old.getBiomeDataBytes() != null) {
                        return new Column(x, z, full, chunks, tes, old.getHeightMaps(), old.getBiomeDataBytes());
                    }
                    if (old.getBiomeDataInts() != null) {
                        return new Column(x, z, full, chunks, tes, old.getHeightMaps(), old.getBiomeDataInts());
                    }
                }
                return new Column(x, z, full, chunks, tes, old.getHeightMaps());
            }
            if (old.getHeightmaps() != null) {
                return new Column(x, z, full, chunks, tes, old.getHeightmaps());
            }
        }
        if (old.hasBiomeData()) {
            if (old.getBiomeDataBytes() != null) return new Column(x, z, full, chunks, tes, old.getBiomeDataBytes());
            if (old.getBiomeDataInts() != null) return new Column(x, z, full, chunks, tes, old.getBiomeDataInts());
        }
        return new Column(x, z, full, chunks, tes);
    }

    private static int inferredSectionCount(LightData light) {
        int bits = 0;
        if (light.getSkyLightMask() != null) bits = Math.max(bits, light.getSkyLightMask().length());
        if (light.getBlockLightMask() != null) bits = Math.max(bits, light.getBlockLightMask().length());
        if (light.getEmptySkyLightMask() != null) bits = Math.max(bits, light.getEmptySkyLightMask().length());
        if (light.getEmptyBlockLightMask() != null) bits = Math.max(bits, light.getEmptyBlockLightMask().length());
        return Math.max(0, bits - 2); // bit 0 = section di bawah dunia, bit terakhir = di atas dunia
    }

    // ------------------------------------------------------------------ MASK ATAS

    /** MASK ATAS: dipakai saat viewer UNDERGROUND. */
    public void maskUpper(WrapperPlayServerChunkData packet) {
        ClientVersion version = BlockStateUtil.serverVersion();
        BaseChunk[] sections = packet.getColumn().getChunks();
        if (sections == null) return;

        int baseX = packet.getColumn().getX() << 4;
        int baseZ = packet.getColumn().getZ() << 4;
        int start = cfg.upperStartY();

        if (cfg.upperMode == MaskConfig.UpperMode.NATURAL) {
            maskUpperNatural(sections, version, baseX, baseZ, start);
        } else {
            maskUpperMixed(sections, version, baseX, baseZ, start);
        }
    }

    /**
     * NATURAL: tiap kolom yang punya blok non-air di atas `start` diganti jadi kolom padat dari
     * `start` sampai tinggi palsu (rumput di puncak, dirt, lalu stone). Tinggi palsu =
     * (tinggi asli - start) * heightFactor + noise mulus, jadi atap/menara/rumah melebur jadi
     * bukit landai. Rongga (ruangan, gua di bukit) ikut terisi padat. Kolom yang cuma udara di
     * atas `start` tidak disentuh (jadi tidak ada "langit-langit" palsu di atas jurang/lembah).
     */
    private void maskUpperNatural(BaseChunk[] sections, ClientVersion version, int baseX, int baseZ, int start) {
        int maxY = (minSectionY + sections.length) * 16 - 1;
        int airId = airIds[0];

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int realTop = findTop(sections, x, z, start);
                if (realTop < start) continue; // tidak ada yang perlu disembunyikan di kolom ini

                int wx = baseX + x;
                int wz = baseZ + z;

                int rel = realTop - start;
                float n = noise(wx, 0, wz, 3, 71);
                int off = Math.round((n - 0.5f) * 2f * cfg.upperNoise);
                int fakeRel = Math.max(0, Math.round(rel * cfg.upperHeightFactor) + off);
                int fakeTop = Math.min(maxY, start + fakeRel);

                for (int y = start; y <= fakeTop; y++) {
                    int depth = fakeTop - y;
                    int idx;
                    if (depth == 0) {
                        idx = surfaceIdx;
                        if (patchIdx.length > 0 && noise(wx, 0, wz, 3, 83) > 0.72f) {
                            idx = patchIdx[Math.floorMod(hash(wx >> 1, 0, wz >> 1, 5), patchIdx.length)];
                        }
                    } else if (depth <= cfg.upperFillerDepth) {
                        idx = fillerIdx;
                    } else {
                        idx = deepFillIdx;
                    }
                    setAt(sections, version, x, y, z, ids[idx]);
                }

                // Bagian asli yang lebih tinggi dari bukit palsu dihapus (jadi udara).
                for (int y = fakeTop + 1; y <= realTop; y++) {
                    BaseChunk sec = sectionAt(sections, y);
                    if (sec == null) continue;
                    if (!isAir(BlockStateUtil.rawId(sec, x, y & 15, z))) {
                        sec.set(version, x, y & 15, z, airId);
                    }
                }
            }
        }
    }

    /** MIXED (lama): blok non-air di atas `start` diganti campuran palette; udara dibiarkan. */
    private void maskUpperMixed(BaseChunk[] sections, ClientVersion version, int baseX, int baseZ, int start) {
        for (int i = 0; i < sections.length; i++) {
            BaseChunk section = sections[i];
            if (section == null) continue;

            int sectionBaseY = (minSectionY + i) * 16;
            if (sectionBaseY + 15 < start) continue;

            int localStart = Math.max(0, start - sectionBaseY);
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    for (int y = localStart; y < 16; y++) {
                        int id = BlockStateUtil.rawId(section, x, y, z);
                        if (isAir(id)) continue;
                        int h = hash((baseX + x) >> 1, (sectionBaseY + y) >> 1, (baseZ + z) >> 1, 3);
                        section.set(version, x, y, z, ids[mixedIdx[Math.floorMod(h, mixedIdx.length)]]);
                    }
                }
            }
        }
    }

    /** Y blok non-air tertinggi di kolom (x,z) yang >= start, atau Integer.MIN_VALUE. */
    private int findTop(BaseChunk[] sections, int x, int z, int start) {
        for (int si = sections.length - 1; si >= 0; si--) {
            int baseY = (minSectionY + si) * 16;
            if (baseY + 15 < start) return Integer.MIN_VALUE;
            BaseChunk sec = sections[si];
            if (sec == null) continue;
            for (int ly = 15; ly >= 0; ly--) {
                int y = baseY + ly;
                if (y < start) return Integer.MIN_VALUE;
                if (!isAir(BlockStateUtil.rawId(sec, x, ly, z))) return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    private BaseChunk sectionAt(BaseChunk[] sections, int y) {
        int si = (y >> 4) - minSectionY;
        return (si >= 0 && si < sections.length) ? sections[si] : null;
    }

    private void setAt(BaseChunk[] sections, ClientVersion version, int x, int y, int z, int id) {
        BaseChunk sec = sectionAt(sections, y);
        if (sec != null) sec.set(version, x, y & 15, z, id);
    }

    private boolean isAir(int id) {
        for (int a : airIds) if (a == id) return true;
        return false;
    }
}
