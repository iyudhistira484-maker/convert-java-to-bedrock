package net.celestiaearth.pets;

import org.bukkit.Particle;
import org.bukkit.Sound;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class PetCatalog {

    public enum Locomotion {
        GROUND_WALK,
        FLY_GLIDE,
        FLOAT_AQUA
    }

    public enum AppendageMotion {
        EAR_WIGGLE,
        WING_FLAP,
        FAST_WING_FLAP,
        GILL_SWAY,
        NONE
    }

    public enum TailMotion {
        WAG,
        HALO_SPIN,
        BOUNCE,
        ANTENNA_BOB,
        LILYPAD_FLOAT
    }

    public record PetSpec(
            String id,
            String displayName,
            String hexColor,
            int fullCmd,
            int boneBaseCmd,
            Locomotion locomotion,
            AppendageMotion appendMotion,
            TailMotion tailMotion,
            double hoverHeight,
            double baseScale,
            float legPivotY,
            float legPivotZ,
            float headPivotY,
            float headPivotZ,
            Particle particle,
            Sound sound,
            float soundPitch
    ) {
        public int bodyCmd()   { return boneBaseCmd; }
        public int headCmd()   { return boneBaseCmd + 1; }
        public int appendCmd() { return boneBaseCmd + 2; }
        public int tailCmd()   { return boneBaseCmd + 3; }
        public int legACmd()   { return boneBaseCmd + 4; }
        public int legBCmd()   { return boneBaseCmd + 5; }
    }

    private static final Map<String, PetSpec> PETS = new LinkedHashMap<>();

    static {
        add("piggy",       "Piggy",        "#F2A6BB", 50301, 50321, Locomotion.GROUND_WALK, AppendageMotion.EAR_WIGGLE,     TailMotion.WAG,           0.00, 0.90, -0.3187f, -0.0625f, -0.0812f, -0.1750f, Particle.HEART,          Sound.ENTITY_PIG_AMBIENT,                1.65f);
        add("easterbunny", "Easter Bunny", "#F5D4E2", 50302, 50327, Locomotion.GROUND_WALK, AppendageMotion.EAR_WIGGLE,     TailMotion.BOUNCE,        0.00, 0.92, -0.3250f, -0.0687f, -0.0812f, -0.1750f, Particle.CHERRY_LEAVES,  Sound.ENTITY_RABBIT_JUMP,                1.45f);
        add("cow",         "Cow",          "#EEDAC4", 50303, 50333, Locomotion.GROUND_WALK, AppendageMotion.EAR_WIGGLE,     TailMotion.WAG,           0.00, 0.96, -0.3063f, -0.0594f, -0.0750f, -0.1875f, Particle.HAPPY_VILLAGER, Sound.ENTITY_COW_AMBIENT,                1.45f);
        add("mooshroom",   "Mooshroom",    "#EB5C6C", 50304, 50339, Locomotion.GROUND_WALK, AppendageMotion.EAR_WIGGLE,     TailMotion.WAG,           0.00, 0.96, -0.3063f, -0.0594f, -0.0750f, -0.1875f, Particle.CRIMSON_SPORE,  Sound.ENTITY_MOOSHROOM_CONVERT,          1.50f);
        add("dog",         "Shiba Dog",    "#E8A860", 50305, 50345, Locomotion.GROUND_WALK, AppendageMotion.EAR_WIGGLE,     TailMotion.WAG,           0.00, 0.95, -0.3063f, -0.0500f, -0.0500f, -0.1875f, Particle.HEART,          Sound.ENTITY_WOLF_AMBIENT,               1.55f);
        add("chick",       "Chick",        "#FCD856", 50306, 50351, Locomotion.GROUND_WALK, AppendageMotion.WING_FLAP,      TailMotion.BOUNCE,        0.00, 0.85, -0.3750f,  0.0000f, -0.0938f, -0.0500f, Particle.END_ROD,        Sound.ENTITY_CHICKEN_AMBIENT,            1.80f);
        add("sheep",       "Cloud Sheep",  "#EEEEF4", 50307, 50357, Locomotion.GROUND_WALK, AppendageMotion.EAR_WIGGLE,     TailMotion.BOUNCE,        0.00, 0.96, -0.3187f, -0.0531f, -0.0687f, -0.1875f, Particle.CLOUD,          Sound.ENTITY_SHEEP_AMBIENT,              1.50f);
        add("frog",        "Frog",         "#7AD67A", 50308, 50363, Locomotion.GROUND_WALK, AppendageMotion.NONE,           TailMotion.LILYPAD_FLOAT, 0.00, 0.92, -0.3625f,  0.0000f, -0.1375f, -0.0875f, Particle.HAPPY_VILLAGER, Sound.ENTITY_FROG_AMBIENT,               1.35f);
        add("allay",       "Allay",        "#6CE0FA", 50309, 50369, Locomotion.FLY_GLIDE,   AppendageMotion.WING_FLAP,      TailMotion.HALO_SPIN,     0.95, 0.90, -0.2500f,  0.0000f,  0.0312f, -0.0375f, Particle.END_ROD,        Sound.ENTITY_ALLAY_AMBIENT_WITHOUT_ITEM, 1.30f);
        add("axolotl",     "Axolotl",      "#F8AACC", 50310, 50375, Locomotion.FLOAT_AQUA,  AppendageMotion.GILL_SWAY,      TailMotion.WAG,           0.35, 0.92, -0.3375f, -0.0500f, -0.1500f, -0.1750f, Particle.CHERRY_LEAVES,  Sound.ENTITY_AXOLOTL_IDLE_AIR,           1.40f);
        add("bee",         "Bee",          "#FCD44C", 50311, 50381, Locomotion.FLY_GLIDE,   AppendageMotion.FAST_WING_FLAP, TailMotion.ANTENNA_BOB,   0.90, 0.88, -0.2750f,  0.0000f, -0.0750f, -0.1625f, Particle.WAX_ON,         Sound.ENTITY_BEE_LOOP,                   1.35f);
        add("panda",       "Panda",        "#ECF0F8", 50312, 50387, Locomotion.GROUND_WALK, AppendageMotion.EAR_WIGGLE,     TailMotion.BOUNCE,        0.00, 0.98, -0.3000f, -0.0625f, -0.0500f, -0.1875f, Particle.HAPPY_VILLAGER, Sound.ENTITY_PANDA_AMBIENT,              1.40f);
        add("fox",         "Fox",          "#F08844", 50313, 50393, Locomotion.GROUND_WALK, AppendageMotion.EAR_WIGGLE,     TailMotion.WAG,           0.00, 0.94, -0.3063f, -0.0531f, -0.0625f, -0.1750f, Particle.FLAME,          Sound.ENTITY_FOX_AMBIENT,                1.45f);
        add("kitty",       "Kitty",        "#BCA2F0", 50314, 50399, Locomotion.GROUND_WALK, AppendageMotion.EAR_WIGGLE,     TailMotion.WAG,           0.00, 0.94, -0.3125f, -0.0531f, -0.0687f, -0.1625f, Particle.HEART,          Sound.ENTITY_CAT_PURREOW,                1.35f);
    }

    private static void add(String id, String name, String hex, int fullCmd, int boneBase,
                            Locomotion loco, AppendageMotion app, TailMotion tail,
                            double hover, double scale,
                            float legPy, float legPz, float headPy, float headPz,
                            Particle particle, Sound sound, float pitch) {
        PETS.put(id, new PetSpec(id, name, hex, fullCmd, boneBase, loco, app, tail, hover, scale,
                legPy, legPz, headPy, headPz, particle, sound, pitch));
    }

    public static PetSpec get(String raw) {
        if (raw == null) return null;
        return PETS.get(raw.toLowerCase(Locale.ROOT));
    }

    public static Collection<PetSpec> all() {
        return PETS.values();
    }

    private PetCatalog() {}
}
