package id.celestia.balloons;

import org.joml.Vector3f;

public enum BalloonType {
    PURPLE_BALLOON(
            "purple_balloon", "§d§lPurple Balloon",
            50901, 50911, 50921,
            new Vector3f(0.0f, 1.85f / 16.0f, 0.0f),
            AnimKind.KNOT_WOBBLE, false, -0.12f
    ),
    HOT_AIR_BALLOON(
            "hot_air_balloon", "§c§lHot Air Balloon",
            50902, 50912, 50922,
            new Vector3f(0.0f, 6.8f / 16.0f, 0.0f),
            AnimKind.PENDULUM, true, -0.42f
    ),
    PARACHUTE_BALLOON(
            "parachute_balloon", "§6§lParachute Crate",
            50903, 50913, 50923,
            new Vector3f(0.0f, 11.2f / 16.0f, 0.0f),
            AnimKind.PENDULUM, false, -0.70f
    ),
    PILOT_GHAST_BALLOON(
            "pilot_ghast_balloon", "§b§lPilot Ghast",
            50904, 50914, 50924,
            new Vector3f(0.0f, 3.5f / 16.0f, 0.0f),
            AnimKind.TENTACLE_SWAY, false, -0.22f
    ),
    PAPER_AIRPLANE_BALLOON(
            "paper_airplane_balloon", "§e§lPaper Airplane",
            50905, 50915, 50925,
            new Vector3f(0.0f, 2.9f / 16.0f, 4.6f / 16.0f),
            AnimKind.WIND_GLINT, false, -0.01f
    ),
    BLUE_BIPLANE_BALLOON(
            "blue_biplane_balloon", "§9§lBlue Biplane",
            50906, 50916, 50926,
            new Vector3f(0.0f, 4.1f / 16.0f, -5.65f / 16.0f),
            AnimKind.PROPELLER_SPIN, false, -0.22f
    ),
    EARTH_GLOBE_BALLOON(
            "earth_globe_balloon", "§a§lMini Earth Globe",
            50907, 50917, 50927,
            new Vector3f(0.0f, 5.6f / 16.0f, 0.0f),
            AnimKind.ATMO_DRIFT, false, -0.34f
    ),
    UFO_BALLOON(
            "ufo_balloon", "§2§lUFO Abduction",
            50908, 50918, 50928,
            new Vector3f(0.0f, 7.6f / 16.0f, 0.0f),
            AnimKind.BEAM_SPIN, true, -0.41f
    );

    public enum AnimKind {
        KNOT_WOBBLE, PENDULUM, TENTACLE_SWAY, WIND_GLINT, PROPELLER_SPIN, ATMO_DRIFT, BEAM_SPIN
    }

    private final String id;
    private final String displayName;
    private final int iconCmd;
    private final int bodyCmd;
    private final int fxCmd;
    private final Vector3f fxPivot;
    private final AnimKind animKind;
    private final boolean emissive;
    private final float minYBlocks;

    BalloonType(String id, String displayName, int iconCmd, int bodyCmd, int fxCmd,
                Vector3f fxPivot, AnimKind animKind, boolean emissive, float minYBlocks) {
        this.id = id;
        this.displayName = displayName;
        this.iconCmd = iconCmd;
        this.bodyCmd = bodyCmd;
        this.fxCmd = fxCmd;
        this.fxPivot = fxPivot;
        this.animKind = animKind;
        this.emissive = emissive;
        this.minYBlocks = minYBlocks;
    }

    public String id() { return id; }
    public String displayName() { return displayName; }
    public String permission() { return "celestia.balloons." + id; }
    public int iconCmd() { return iconCmd; }
    public int bodyCmd() { return bodyCmd; }
    public int fxCmd() { return fxCmd; }
    public Vector3f fxPivot() { return new Vector3f(fxPivot); }
    public AnimKind animKind() { return animKind; }
    public boolean emissive() { return emissive; }
    public float minYBlocks() { return minYBlocks; }

    public static BalloonType byId(String raw) {
        if (raw == null) return null;
        String key = raw.trim().toLowerCase();
        for (BalloonType t : values()) {
            if (t.id.equals(key)) return t;
        }
        return null;
    }
}
