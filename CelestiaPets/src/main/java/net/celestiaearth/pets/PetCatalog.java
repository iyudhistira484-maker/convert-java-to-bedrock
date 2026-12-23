package net.celestiaearth.pets;

import org.bukkit.Particle;
import org.bukkit.Sound;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class PetCatalog {

    public enum Locomotion {
        GROUND_HOP,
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
            Particle particle,
            Sound sound,
            float soundPitch
    ) {
        public int bodyCmd() { return boneBaseCmd; }
        public int headCmd() { return boneBaseCmd + 1; }
        public int appendCmd() { return boneBaseCmd + 2; }
        public int tailCmd() { return boneBaseCmd + 3; }
    }

    private static final Map<String, PetSpec> PETS = new LinkedHashMap<>();

    static {
        add("piggy",       "Piggy",        "#FFB5CB", 50301, 50321, Locomotion.GROUND_HOP, AppendageMotion.EAR_WIGGLE,     TailMotion.WAG,           0.00, 0.90, Particle.HEART,            Sound.ENTITY_PIG_AMBIENT,                1.65f);
        add("easterbunny", "Easter Bunny", "#FFC2D6", 50302, 50325, Locomotion.GROUND_HOP, AppendageMotion.EAR_WIGGLE,     TailMotion.BOUNCE,        0.00, 0.92, Particle.CHERRY_LEAVES,    Sound.ENTITY_RABBIT_JUMP,                1.45f);
        add("cow",         "Cow",          "#FFE2C4", 50303, 50329, Locomotion.GROUND_HOP, AppendageMotion.EAR_WIGGLE,     TailMotion.WAG,           0.00, 0.96, Particle.HAPPY_VILLAGER,   Sound.ENTITY_COW_AMBIENT,                1.45f);
        add("mooshroom",   "Mooshroom",    "#FF758F", 50304, 50333, Locomotion.GROUND_HOP, AppendageMotion.EAR_WIGGLE,     TailMotion.WAG,           0.00, 0.96, Particle.CRIMSON_SPORE,    Sound.ENTITY_MOOSHROOM_CONVERT,          1.50f);
        add("dog",         "Shiba Dog",    "#FFC47A", 50305, 50337, Locomotion.GROUND_HOP, AppendageMotion.EAR_WIGGLE,     TailMotion.WAG,           0.00, 0.95, Particle.HEART,            Sound.ENTITY_WOLF_AMBIENT,               1.55f);
        add("chick",       "Chick",        "#FFE066", 50306, 50341, Locomotion.GROUND_HOP, AppendageMotion.WING_FLAP,      TailMotion.BOUNCE,        0.00, 0.85, Particle.END_ROD,          Sound.ENTITY_CHICKEN_AMBIENT,            1.80f);
        add("sheep",       "Cloud Sheep",  "#FFFFFF", 50307, 50345, Locomotion.GROUND_HOP, AppendageMotion.EAR_WIGGLE,     TailMotion.BOUNCE,        0.00, 0.96, Particle.CLOUD,            Sound.ENTITY_SHEEP_AMBIENT,              1.50f);
        add("frog",        "Frog",         "#8CE08A", 50308, 50349, Locomotion.GROUND_HOP, AppendageMotion.NONE,           TailMotion.LILYPAD_FLOAT, 0.00, 0.92, Particle.HAPPY_VILLAGER,   Sound.ENTITY_FROG_AMBIENT,               1.35f);
        add("allay",       "Allay",        "#7BE8FF", 50309, 50353, Locomotion.FLY_GLIDE,  AppendageMotion.WING_FLAP,      TailMotion.HALO_SPIN,     0.95, 0.90, Particle.END_ROD,          Sound.ENTITY_ALLAY_AMBIENT_WITHOUT_ITEM, 1.30f);
        add("axolotl",     "Axolotl",      "#FFC2D9", 50310, 50357, Locomotion.FLOAT_AQUA, AppendageMotion.GILL_SWAY,      TailMotion.WAG,           0.35, 0.92, Particle.CHERRY_LEAVES,    Sound.ENTITY_AXOLOTL_IDLE_AIR,           1.40f);
        add("bee",         "Bee",          "#FFD64F", 50311, 50361, Locomotion.FLY_GLIDE,  AppendageMotion.FAST_WING_FLAP, TailMotion.ANTENNA_BOB,   0.90, 0.88, Particle.WAX_ON,           Sound.ENTITY_BEE_LOOP,                   1.35f);
        add("panda",       "Panda",        "#F7F2E8", 50312, 50365, Locomotion.GROUND_HOP, AppendageMotion.EAR_WIGGLE,     TailMotion.BOUNCE,        0.00, 0.98, Particle.HAPPY_VILLAGER,   Sound.ENTITY_PANDA_AMBIENT,              1.40f);
        add("fox",         "Fox",          "#FF9B54", 50313, 50369, Locomotion.GROUND_HOP, AppendageMotion.EAR_WIGGLE,     TailMotion.WAG,           0.00, 0.94, Particle.FLAME,            Sound.ENTITY_FOX_AMBIENT,                1.45f);
        add("kitty",       "Kitty",        "#C9B6FF", 50314, 50373, Locomotion.GROUND_HOP, AppendageMotion.EAR_WIGGLE,     TailMotion.WAG,           0.00, 0.94, Particle.HEART,            Sound.ENTITY_CAT_PURREOW,                1.35f);
    }

    private static void add(String id, String name, String hex, int fullCmd, int boneBase,
                            Locomotion loco, AppendageMotion app, TailMotion tail,
                            double hover, double scale, Particle particle, Sound sound, float pitch) {
        PETS.put(id, new PetSpec(id, name, hex, fullCmd, boneBase, loco, app, tail, hover, scale, particle, sound, pitch));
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
