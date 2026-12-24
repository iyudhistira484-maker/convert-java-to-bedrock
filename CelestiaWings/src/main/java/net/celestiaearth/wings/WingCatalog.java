package net.celestiaearth.wings;

import org.bukkit.Color;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * All 24 Artisan 9-Bone Multi-Part Articulated Pixel-Art Wings (Magic, Heaven, Christmas, Asian).
 * CMD layout (zero overlap with Hats 50101-50216 or Pets 50301-50404):
 *   50501..50524 -> Full assembled icon model (DeluxeMenus GUI + Bedrock attachable)
 *   50601..50696 -> 4 base bones (left, right, charm_l, halo)
 *   50701..50748 -> 2 articulated outer wingtip flex bones (left_tip, right_tip)
 *   50801..50872 -> 3 independent multi-part bones (charm_r, fx_l, fx_r)
 */
public final class WingCatalog {

    public enum Pack {
        MAGIC, HEAVEN, CHRISTMAS, ASIAN
    }

    public record WingSpec(
            String id,
            String displayName,
            Pack pack,
            int fullCmd,
            int leftCmd,
            int rightCmd,
            int charmLCmd,
            int haloCmd,
            int leftTipCmd,
            int rightTipCmd,
            int charmRCmd,
            int fxLCmd,
            int fxRCmd,
            Color particleColor,
            float baseScale
    ) {}

    private static final Map<String, WingSpec> BY_ID = new LinkedHashMap<>();

    static {
        // MAGIC PACK (6)
        reg(0,  "magic_sakura_twig",     "Sakura Twig",     Pack.MAGIC,     Color.fromRGB(255, 178, 206), 1.00f);
        reg(1,  "magic_void_flame",      "Void Flame",      Pack.MAGIC,     Color.fromRGB(168,  85, 247), 1.02f);
        reg(2,  "magic_arcane_bat",      "Arcane Bat",      Pack.MAGIC,     Color.fromRGB(140,  70, 230), 1.02f);
        reg(3,  "magic_solar_seraph",    "Solar Seraph",    Pack.MAGIC,     Color.fromRGB(255, 214, 102), 1.02f);
        reg(4,  "magic_pearl_butterfly", "Pearl Butterfly", Pack.MAGIC,     Color.fromRGB(255, 232, 236), 1.00f);
        reg(5,  "magic_nature_vine",     "Nature Vine",     Pack.MAGIC,     Color.fromRGB(130, 224, 120), 1.00f);

        // HEAVEN PACK (6)
        reg(6,  "heaven_blossom_angel",  "Blossom Angel",   Pack.HEAVEN,    Color.fromRGB(255, 212, 226), 1.02f);
        reg(7,  "heaven_obsidian_gold",  "Fallen Royal",    Pack.HEAVEN,    Color.fromRGB(245, 184,  46), 1.04f);
        reg(8,  "heaven_crimson_seraph", "Crimson Seraph",  Pack.HEAVEN,    Color.fromRGB(224,  68,  82), 1.04f);
        reg(9,  "heaven_sky_halo",       "Sky Halo",        Pack.HEAVEN,    Color.fromRGB(170, 208, 255), 1.04f);
        reg(10, "heaven_cathedral_rose", "Cathedral Rose",  Pack.HEAVEN,    Color.fromRGB(240, 196, 218), 1.04f);
        reg(11, "heaven_mint_celestial", "Mint Celestial",  Pack.HEAVEN,    Color.fromRGB(152, 240, 224), 1.04f);

        // CHRISTMAS PACK (6)
        reg(12, "xmas_reindeer_santa",   "Reindeer Santa",  Pack.CHRISTMAS, Color.fromRGB(255, 224, 102), 1.02f);
        reg(13, "xmas_frost_crystal",    "Frost Crystal",   Pack.CHRISTMAS, Color.fromRGB(205, 224, 255), 1.02f);
        reg(14, "xmas_snowy_pine",       "Snowy Ice Angel", Pack.CHRISTMAS, Color.fromRGB(220, 236, 255), 1.02f);
        reg(15, "xmas_candy_gift",       "Candy Gift Bell", Pack.CHRISTMAS, Color.fromRGB(255, 100, 118), 1.02f);
        reg(16, "xmas_mistletoe_wreath", "Mistletoe Bell",  Pack.CHRISTMAS, Color.fromRGB(120, 204, 132), 1.00f);
        reg(17, "xmas_golden_noel",      "Golden Noel",     Pack.CHRISTMAS, Color.fromRGB(255, 218, 128), 1.02f);

        // ASIAN PACK (6)
        reg(18, "asian_sakura_night",    "Sakura Night",    Pack.ASIAN,     Color.fromRGB(245, 145, 186), 1.02f);
        reg(19, "asian_jade_cloud",      "Jade Lotus",      Pack.ASIAN,     Color.fromRGB(184, 236, 220), 1.02f);
        reg(20, "asian_crimson_lantern", "Crimson Lantern", Pack.ASIAN,     Color.fromRGB(240,  72,  82), 1.04f);
        reg(21, "asian_dragon_oni",      "Crimson Dragon",  Pack.ASIAN,     Color.fromRGB(255, 104, 124), 1.05f);
        reg(22, "asian_gilded_shadow",   "Gilded Shadow",   Pack.ASIAN,     Color.fromRGB(245, 196,  72), 1.02f);
        reg(23, "asian_phoenix_sunset",  "Phoenix Sunset",  Pack.ASIAN,     Color.fromRGB(255, 146,  92), 1.04f);
    }

    private static void reg(int idx, String id, String name, Pack pack, Color col, float scale) {
        int full = 50501 + idx;
        int bone = 50601 + idx * 4;
        int tip  = 50701 + idx * 2;
        int ext  = 50801 + idx * 3;
        BY_ID.put(id, new WingSpec(id, name, pack, full, bone, bone + 1, bone + 2, bone + 3, tip, tip + 1, ext, ext + 1, ext + 2, col, scale));
    }

    public static WingSpec get(String id) {
        if (id == null) return null;
        return BY_ID.get(id.toLowerCase());
    }

    public static Collection<WingSpec> all() {
        return BY_ID.values();
    }

    private WingCatalog() {}
}
