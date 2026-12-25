package id.celestia.weapons;

public enum WeaponType {
    FROSTFLAME_KATANA("frostflame_katana", "&b&lꜰʀᴏꜱᴛꜰʟᴀᴍᴇ ᴋᴀᴛᴀɴᴀ", 60001);

    private final String id;
    private final String defaultDisplayName;
    private final int defaultCustomModelData;

    WeaponType(String id, String defaultDisplayName, int defaultCustomModelData) {
        this.id = id;
        this.defaultDisplayName = defaultDisplayName;
        this.defaultCustomModelData = defaultCustomModelData;
    }

    public String id() {
        return id;
    }

    public String defaultDisplayName() {
        return defaultDisplayName;
    }

    public int defaultCustomModelData() {
        return defaultCustomModelData;
    }

    public static WeaponType byId(String raw) {
        if (raw == null) return null;
        String clean = raw.trim().toLowerCase();
        for (WeaponType t : values()) {
            if (t.id.equals(clean)) return t;
        }
        return null;
    }
}
