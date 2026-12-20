package net.celestianation.celestiaac.check;

import java.util.Locale;

/**
 * All 24 original checks supported by CelestiaAC across Java and Bedrock clients.
 */
public enum CheckType {
    // COMBAT (7)
    KILLAURA_ANGLE("killaura_angle", "KillAura (Angle)", CheckCategory.COMBAT, 10, true, false, "Menyerang target di luar sudut pandang"),
    KILLAURA_MULTI("killaura_multi", "KillAura (Multi)", CheckCategory.COMBAT, 6, true, true, "Menyerang >1 target pada tick yang sama"),
    KILLAURA_ROTATION("killaura_rotation", "KillAura (Rotation)", CheckCategory.COMBAT, 12, false, false, "Rotasi aim snap / terlalu konsisten"),
    REACH("reach", "Reach", CheckCategory.COMBAT, 10, true, false, "Jarak pukul melebihi jangkauan hitbox"),
    AUTOCLICKER("autoclicker", "AutoClicker", CheckCategory.COMBAT, 12, false, false, "CPS ekstrem atau interval klik terlalu rata"),
    CRITICALS("criticals", "Criticals", CheckCategory.COMBAT, 10, true, false, "Serangan critical palsu tanpa lompatan"),
    VELOCITY("velocity", "Velocity (Anti-KB)", CheckCategory.COMBAT, 14, false, false, "Tidak menerima knockback normal"),

    // MOVEMENT (8)
    FLIGHT("flight", "Flight", CheckCategory.MOVEMENT, 10, true, true, "Melayang atau naik di udara tanpa izin"),
    SPEED("speed", "Speed", CheckCategory.MOVEMENT, 12, true, true, "Kecepatan gerak melampaui batas vanilla/attribute"),
    JESUS("jesus", "Jesus (WaterWalk)", CheckCategory.MOVEMENT, 10, true, true, "Berjalan di permukaan air atau lava"),
    NOFALL("nofall", "NoFall", CheckCategory.MOVEMENT, 10, true, false, "Memalsukan status ground untuk hindari fall damage"),
    STEP("step", "Step", CheckCategory.MOVEMENT, 8, true, true, "Melompati ketinggian blok melebihi batas"),
    SPIDER("spider", "Spider (WallClimb)", CheckCategory.MOVEMENT, 10, true, true, "Memanjat dinding vertikal tanpa tangga/vine"),
    ELYTRA_FLIGHT("elytra_flight", "Elytra+", CheckCategory.MOVEMENT, 12, true, true, "Akselerasi atau hover elytra tidak wajar"),
    BOAT_FLY("boat_fly", "BoatFly", CheckCategory.MOVEMENT, 8, true, true, "Perahu terbang/melayang di udara"),

    // WORLD (4)
    FASTBREAK("fastbreak", "FastBreak", CheckCategory.WORLD, 12, true, false, "Menghancurkan blok terlalu cepat"),
    NUKER("nuker", "Nuker", CheckCategory.WORLD, 10, true, false, "Menghancurkan banyak blok berjauhan seketika"),
    SCAFFOLD("scaffold", "Scaffold", CheckCategory.WORLD, 12, true, false, "Menempatkan blok di bawah tanpa sudut pandang wajar"),
    PHASE("phase", "Phase (NoClip)", CheckCategory.WORLD, 8, true, true, "Menembus blok padat / dinding klaim"),

    // INVENTORY (2)
    AUTOTOTEM("autototem", "AutoTotem", CheckCategory.INVENTORY, 8, true, false, "Memasang Totem ke offhand terlalu cepat / otomatis"),
    INVENTORY_MOVE("inventory_move", "InvMove", CheckCategory.INVENTORY, 12, false, false, "Klik inventori sambil berlari/melompat konstan"),

    // EXPLOIT (2)
    TIMER("timer", "Timer", CheckCategory.EXPLOIT, 12, false, true, "Kecepatan pengiriman paket gerak melebihi 20/detik"),
    BAD_PACKETS("bad_packets", "BadPackets / Crash", CheckCategory.EXPLOIT, 6, true, true, "Paket cacat, pitch > 90°, NaN, flood, atau buku/NBT raksasa"),

    // VISUAL / FREECAM (1 active check; Anti-ESP runs as packet occlusion service)
    FREECAM("freecam", "Freecam / GhostHand", CheckCategory.VISUAL, 6, true, false, "Membuka container/blok menembus dinding atau jarak mustahil");

    private final String id;
    private final String displayName;
    private final CheckCategory category;
    private final int defaultMaxVl;
    private final boolean defaultCancel;
    private final boolean defaultSetback;
    private final String description;

    CheckType(String id, String displayName, CheckCategory category, int defaultMaxVl, boolean defaultCancel, boolean defaultSetback, String description) {
        this.id = id;
        this.displayName = displayName;
        this.category = category;
        this.defaultMaxVl = defaultMaxVl;
        this.defaultCancel = defaultCancel;
        this.defaultSetback = defaultSetback;
        this.description = description;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public CheckCategory category() {
        return category;
    }

    public int defaultMaxVl() {
        return defaultMaxVl;
    }

    public boolean defaultCancel() {
        return defaultCancel;
    }

    public boolean defaultSetback() {
        return defaultSetback;
    }

    public String description() {
        return description;
    }

    public static CheckType byId(String raw) {
        if (raw == null) {
            return null;
        }
        String norm = raw.trim().toLowerCase(Locale.ROOT);
        for (CheckType type : values()) {
            if (type.id.equals(norm) || type.name().toLowerCase(Locale.ROOT).equals(norm)) {
                return type;
            }
        }
        return null;
    }
}
