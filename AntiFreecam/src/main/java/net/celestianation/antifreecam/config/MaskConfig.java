package net.celestianation.antifreecam.config;

import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Immutable snapshot of config.yml, rebuilt on every /antifreecam reload.
 */
public final class MaskConfig {

    public enum UpperMode { NATURAL, MIXED }

    public final boolean enabled;

    public final boolean maskingEnabled;
    public final int hideBelowY;
    public final int enterMargin;
    public final Material maskBlock;
    public final int radiusHorizontalChunks;
    /** Chunk tambahan di luar radius sebelum chunk di-mask lagi (hysteresis jendela unmask). */
    public final int radiusReleaseExtra;
    public final boolean maskEntities;
    public final boolean maskPlayers;
    public final boolean relistPlayersInTab;
    public final boolean bedrockSafeMode;
    public final boolean bedrockSkipHidingPlayers;
    public final boolean maskBlockEntities;
    /** Ikut menyaring light payload (sky/block) di CHUNK_DATA & UPDATE_LIGHT. */
    public final boolean maskLight;
    /** Anti ESP: blok storage/spawner (chest, shulker, spawner...) jadi fake deepslate di area mask. */
    public final boolean antiEspEnabled;
    /** Blok storage/spawner yang disamar di area mask (lookup O(1) di jalur paket). */
    public final Set<Material> antiEspBlocks;
    /**
     * Jarak (blok) blok storage/spawner tetap asli: kalau player dekat, jangan disamar.
     * Dipakai untuk blok DAN tile entity-nya, supaya tidak ada tile entity "hantu"
     * di posisi yang bloknya masih fake.
     */
    public final double antiEspRevealRadius;
    /** Reveal hanya kalau storage terlihat (tidak terhalang blok) dari mata player. */
    public final boolean antiEspLineOfSight;
    /**
     * Mode lineOfSight: jarak maksimum blok storage/spawner tetap ASLI kalau terlihat
     * dari mata player asli (penglihatan orang pertama, bukan kamera freecam client
     * yang memang tidak bisa dideteksi server). Chest yang kelihatan dari mata
     * player tidak lagi jadi deepslate fake hanya karena jauh dari badan.
     */
    public final double antiEspVisionRadius;
    /**
     * Kaca/panel kaca/jeruji dianggap TEMBUS PANDANG: ruangan di balik jendela kaca tidak
     * diisi fake deepslate (flood-fill ketertutupan) dan raycast anti ESP melewati kaca.
     */
    public final boolean glassSeeThrough;
    /** Anti ESP berlaku di semua blok di bawah Y ini (minimal hideBelowY), juga di zona stone di atas garis mask. */
    public final int antiEspMaxY;
    /**
     * Masking berbasis KETERTUTUPAN: di layer yang asli, rongga udara yang tidak
     * terhubung ke gua terbuka/permukaan/posisi player (alias ketutup tembok) tetap
     * di-fill fake block, jadi base di balik dinding tidak kebuka oleh freecam yang
     * menembus tembok. Gua terbuka (seperti screenshot revisi) tetap asli.
     */
    public final boolean enclosedEnabled;
    /** Batas sel flood-fill per paket chunk. Di atas ini enclosed dimatikan untuk paket itu (fallback perilaku lama). */
    public final int enclosedMaxCells;

    // ---- mask bawah natural (deepslate di bawah Y 0, stone di atasnya) ----
    public final boolean lowerNatural;
    public final int lowerDeepslateBelowY;
    public final int lowerDeepslateTransition;
    public final Material lowerStone;
    public final List<Material> lowerStoneVariants;
    public final Material lowerDeepslate;
    public final List<Material> lowerDeepslateVariants;
    public final float lowerVariantThreshold;

    // ---- mask atas ----
    public final boolean upperEnabled;
    public final UpperMode upperMode;
    public final int upperMargin;
    public final int upperStartYConfigured; // < 0 = otomatis
    public final List<Material> upperPalette; // dipakai mode MIXED
    public final Material upperSurface;
    public final List<Material> upperSurfacePatches;
    public final Material upperFiller;
    public final int upperFillerDepth;
    public final Material upperDeep;
    public final float upperHeightFactor;
    public final int upperNoise;

    public final boolean unmaskEnabled;
    public final int unmaskHysteresis;

    /** Layer unmask vertikal: jumlah section di atas/bawah section player yang asli. 0 = mati (seluruh kolom asli). */
    public final int layerSections;
    /** Radius chunk (di luar 3x3) yang dikirim urgent saat unmask, supaya area sekitar langsung asli. */
    public final int urgentRadius;
    /** Anti relog: sesaat setelah join, radius unmask dibatasi dulu. */
    public final boolean relogEnabled;
    public final int relogLockSeconds;
    public final int relogInitialRadius;
    /** Block update di area mask yang lebih jauh dari ini (blok) dibuang, bukan ditulis ulang. 0 = mati. */
    public final int farBlockCancelDistance;
    /** Block light di area mask ATAS (viewer underground) ikut digelapkan. */
    public final boolean maskUpperLight;

    public final String bypassPermission;
    public final boolean bypassSpectator;
    public final boolean bypassCreative;

    public final boolean disableEnd;
    public final boolean disableNether;
    public final Set<String> disabledWorlds;

    public final int resyncChunksPerTick;
    public final int entitySweepIntervalTicks;
    public final int entitySweepRadius;

    public final boolean actionGuardEnabled;
    public final boolean actionGuardBlockInteract;
    public final boolean actionGuardBlockBreakPlace;
    public final boolean actionGuardBlockAttack;
    public final double actionGuardMaxReachSurvival;
    public final double actionGuardMaxReachCreative;
    public final double actionGuardBedrockMargin;
    public final boolean actionGuardAlertStaff;
    public final long actionGuardAlertCooldownMs;

    public final boolean debug;

    /** Margin minimum (blok) di atas hideBelowY supaya player sudah "underground" SEBELUM menyentuh blok fake. */
    public static final int MIN_ENTER_MARGIN = 3;

    /**
     * Y (feet) di mana player dianggap UNDERGROUND. Harus SELALU di atas hideBelowY:
     * kalau player baru di-unmask setelah turun di bawah hideBelowY, blok di bawah kakinya
     * sudah fake di client -> tidak bisa digali / tidak bisa jatuh (deadlock).
     */
    public int enterUndergroundY() {
        return hideBelowY + enterMargin;
    }

    /**
     * Y awal mask ATAS. Otomatis = titik balik ke SURFACE (enterUndergroundY + unmaskHysteresis)
     * ditambah margin, supaya player yang gali ke atas sudah jadi SURFACE sebelum nyentuh blok fake.
     */
    public int upperStartY() {
        if (upperStartYConfigured >= 0) return upperStartYConfigured;
        return enterUndergroundY() + unmaskHysteresis + upperMargin;
    }

    private MaskConfig(FileConfiguration f) {
        this.enabled = f.getBoolean("enabled", true);
        this.maskingEnabled = f.getBoolean("masking.enabled", true);
        this.hideBelowY = f.getInt("masking.hideBelowY", 50);
        this.enterMargin = Math.max(MIN_ENTER_MARGIN, f.getInt("masking.enterMargin", 6));
        this.maskBlock = block(f, "masking.maskBlock", Material.STONE);
        this.radiusHorizontalChunks = Math.max(1, f.getInt("masking.radius.horizontal", 4));
        this.radiusReleaseExtra = Math.max(0, f.getInt("masking.radius.releaseExtra", 2));
        this.maskEntities = f.getBoolean("masking.maskEntities", true);
        this.maskPlayers = f.getBoolean("masking.maskPlayers", true);
        this.relistPlayersInTab = f.getBoolean("masking.relistPlayersInTab", true);
        this.bedrockSafeMode = f.getBoolean("masking.bedrock.safeMode", true);
        this.bedrockSkipHidingPlayers = f.getBoolean("masking.bedrock.skipHidingPlayers", false);
        this.maskBlockEntities = f.getBoolean("masking.maskBlockEntities", true);
        this.maskLight = f.getBoolean("masking.maskLight", true);
        this.antiEspEnabled = f.getBoolean("masking.antiEsp.enabled", false);
        // Daftar lengkap tipe yang dibaca Storage ESP Anubis (chest family, semua warna
        // shulker, spawner, furnace family, barrel, enchanting table, hopper).
        this.antiEspBlocks = Set.copyOf(blocksAny(f, "masking.antiEsp.blocks", List.of(
                Material.CHEST, Material.TRAPPED_CHEST, Material.ENDER_CHEST,
                Material.SHULKER_BOX, Material.WHITE_SHULKER_BOX, Material.ORANGE_SHULKER_BOX,
                Material.MAGENTA_SHULKER_BOX, Material.LIGHT_BLUE_SHULKER_BOX, Material.YELLOW_SHULKER_BOX,
                Material.LIME_SHULKER_BOX, Material.PINK_SHULKER_BOX, Material.GRAY_SHULKER_BOX,
                Material.LIGHT_GRAY_SHULKER_BOX, Material.CYAN_SHULKER_BOX, Material.PURPLE_SHULKER_BOX,
                Material.BLUE_SHULKER_BOX, Material.BROWN_SHULKER_BOX, Material.GREEN_SHULKER_BOX,
                Material.RED_SHULKER_BOX, Material.BLACK_SHULKER_BOX,
                Material.SPAWNER,
                Material.FURNACE, Material.BLAST_FURNACE, Material.SMOKER,
                Material.BARREL, Material.ENCHANTING_TABLE, Material.HOPPER)));
        this.antiEspRevealRadius = Math.max(0, f.getDouble("masking.antiEsp.revealRadius", 4.0));
        this.antiEspLineOfSight = f.getBoolean("masking.antiEsp.lineOfSight", true);
        this.antiEspVisionRadius = Math.max(0, f.getDouble("masking.antiEsp.visionRadius", 32.0));
        this.glassSeeThrough = f.getBoolean("masking.glassSeeThrough", true);
        this.antiEspMaxY = Math.max(this.hideBelowY, f.getInt("masking.antiEsp.maxY", 64));
        this.enclosedEnabled = f.getBoolean("masking.enclosed.enabled", true);
        this.enclosedMaxCells = Math.max(1024, f.getInt("masking.enclosed.maxCells", 32768));

        this.lowerNatural = f.getBoolean("masking.lower.natural", false);
        this.lowerDeepslateBelowY = f.getInt("masking.lower.deepslateBelowY", 0);
        this.lowerDeepslateTransition = Math.max(0, f.getInt("masking.lower.deepslateTransition", 8));
        this.lowerStone = block(f, "masking.lower.stone", Material.STONE);
        this.lowerStoneVariants = blocks(f, "masking.lower.stoneVariants",
                List.of(Material.ANDESITE, Material.DIORITE, Material.GRANITE));
        this.lowerDeepslate = block(f, "masking.lower.deepslate", Material.DEEPSLATE);
        this.lowerDeepslateVariants = blocks(f, "masking.lower.deepslateVariants", List.of(Material.TUFF));
        this.lowerVariantThreshold = (float) Math.min(0.95, Math.max(0.3, f.getDouble("masking.lower.variantThreshold", 0.66)));

        this.upperEnabled = f.getBoolean("masking.upper.enabled", true);
        UpperMode mode;
        try {
            mode = UpperMode.valueOf(f.getString("masking.upper.mode", "NATURAL").trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            mode = UpperMode.NATURAL;
        }
        this.upperMode = mode;
        this.upperMargin = Math.max(2, f.getInt("masking.upper.margin", 8));
        this.upperStartYConfigured = f.getInt("masking.upper.startY", -1);
        List<Material> palette = blocks(f, "masking.upper.palette",
                List.of(Material.STONE, Material.DIRT, Material.ANDESITE, Material.GRAVEL, Material.COARSE_DIRT));
        if (palette.isEmpty()) palette = List.of(Material.STONE, Material.DIRT);
        this.upperPalette = palette;
        this.upperSurface = block(f, "masking.upper.surface", Material.GRASS_BLOCK);
        this.upperSurfacePatches = blocks(f, "masking.upper.surfacePatches",
                List.of(Material.COARSE_DIRT, Material.DIRT));
        this.upperFiller = block(f, "masking.upper.filler", Material.DIRT);
        this.upperFillerDepth = Math.max(0, f.getInt("masking.upper.fillerDepth", 3));
        this.upperDeep = block(f, "masking.upper.deep", Material.STONE);
        this.upperHeightFactor = (float) Math.min(1.5, Math.max(0.1, f.getDouble("masking.upper.heightFactor", 0.6)));
        this.upperNoise = Math.max(0, f.getInt("masking.upper.noise", 3));

        this.unmaskEnabled = f.getBoolean("unmask.enabled", true);
        this.unmaskHysteresis = f.getInt("unmask.distance", 8);

        int vertical = f.getInt("masking.radius.vertical", 32);
        this.layerSections = vertical <= 0 ? 0 : Math.max(1, (vertical + 15) / 16);
        this.urgentRadius = Math.max(1, Math.min(4, f.getInt("masking.radius.urgent", 2)));
        this.relogEnabled = f.getBoolean("relog.enabled", true);
        this.relogLockSeconds = Math.max(0, f.getInt("relog.lockSeconds", 20));
        this.relogInitialRadius = Math.max(1, f.getInt("relog.initialRadius", 1));
        this.farBlockCancelDistance = Math.max(0, f.getInt("masking.farBlockCancelDistance", 48));
        this.maskUpperLight = f.getBoolean("masking.upper.maskLight", true);

        this.bypassPermission = f.getString("bypass.permission", "antifreecam.bypass");
        this.bypassSpectator = f.getBoolean("bypass.spectator", true);
        this.bypassCreative = f.getBoolean("bypass.creative", false);

        this.disableEnd = f.getBoolean("disable.end", true);
        this.disableNether = f.getBoolean("disable.nether", true);
        Set<String> disabled = new HashSet<>();
        for (String w : f.getStringList("disable.worlds")) disabled.add(w.toLowerCase(Locale.ROOT));
        this.disabledWorlds = disabled;

        this.resyncChunksPerTick = Math.max(1, f.getInt("performance.resyncChunksPerTick", 24));
        this.entitySweepIntervalTicks = Math.max(5, f.getInt("performance.entitySweepIntervalTicks", 20));
        this.entitySweepRadius = Math.max(16, f.getInt("performance.entitySweepRadius", 96));

        this.actionGuardEnabled = f.getBoolean("actionGuard.enabled", true);
        this.actionGuardBlockInteract = f.getBoolean("actionGuard.blockInteract", true);
        this.actionGuardBlockBreakPlace = f.getBoolean("actionGuard.blockBreakPlace", true);
        this.actionGuardBlockAttack = f.getBoolean("actionGuard.blockAttack", true);
        this.actionGuardMaxReachSurvival = Math.max(4.0, f.getDouble("actionGuard.maxReachSurvival", 5.5));
        this.actionGuardMaxReachCreative = Math.max(5.0, f.getDouble("actionGuard.maxReachCreative", 6.5));
        this.actionGuardBedrockMargin = Math.max(0.0, f.getDouble("actionGuard.bedrockReachMargin", 0.8));
        this.actionGuardAlertStaff = f.getBoolean("actionGuard.alertStaff", true);
        this.actionGuardAlertCooldownMs = Math.max(250L, f.getLong("actionGuard.alertCooldownMs", 2000L));

        this.debug = f.getBoolean("debug.enabled", false);
    }

    public static MaskConfig fromFile(FileConfiguration f) {
        return new MaskConfig(f);
    }

    private static Material block(FileConfiguration f, String path, Material def) {
        String raw = f.getString(path, def.name());
        Material m = Material.matchMaterial(raw == null ? "" : raw.trim());
        return (m != null && m.isBlock() && m.isSolid()) ? m : def;
    }

    /**
     * List blok apa pun (tidak wajib solid) - dipakai anti ESP karena hopper/enchanting
     * table bukan blok solid penuh tapi tetap punya block entity.
     */
    private static List<Material> blocksAny(FileConfiguration f, String path, List<Material> def) {
        if (!f.isList(path)) return def;
        List<Material> out = new ArrayList<>();
        for (String name : f.getStringList(path)) {
            Material m = Material.matchMaterial(name == null ? "" : name.trim());
            if (m != null && m.isBlock() && !out.contains(m)) out.add(m);
        }
        return List.copyOf(out);
    }

    /** List blok valid. Kalau key tidak ada -> default; kalau ada tapi kosong -> kosong (fitur varian mati). */
    private static List<Material> blocks(FileConfiguration f, String path, List<Material> def) {
        if (!f.isList(path)) return def;
        List<Material> out = new ArrayList<>();
        for (String name : f.getStringList(path)) {
            Material m = Material.matchMaterial(name == null ? "" : name.trim());
            if (m != null && m.isBlock() && m.isSolid() && !out.contains(m)) out.add(m);
        }
        return List.copyOf(out);
    }
}
