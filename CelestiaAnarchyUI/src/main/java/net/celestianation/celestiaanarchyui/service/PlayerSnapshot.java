package net.celestianation.celestiaanarchyui.service;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Resolves live player stats & placeholders safely for both Java MiniMessage and Bedrock Legacy text.
 * Uses PlaceholderAPI when available and falls back cleanly to Bukkit statistics so raw "%...%" tokens
 * never leak onto player screens.
 */
public final class PlayerSnapshot {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    /**
     * Exact SULTAN-FINAL rank badge bitmap glyph from assets/minecraft/font/default.json (U+E770..E77D,
     * height=12, ascent=9, advance = png_width + 1). glyph == 0 indicates plain ASCII fallback.
     */
    public record RankBadge(char glyph, int advance, String label, String fallbackText) {}

    private static final RankBadge BADGE_MEMBER      = new RankBadge('\uE77B', 55, "MEMBER",     "[MEMBER]");
    private static final RankBadge BADGE_CELLARC_P   = new RankBadge('\uE77A', 56, "CELLARC+",   "[CELLARC+]");
    private static final RankBadge BADGE_CELLARC_PP  = new RankBadge('\uE77C', 60, "CELLARC++",  "[CELLARC++]");
    private static final RankBadge BADGE_CELLARC_PPP = new RankBadge('\uE77D', 64, "CELLARC+++", "[CELLARC+++]");
    private static final List<Map.Entry<String, RankBadge>> RANK_BADGES = List.of(
            Map.entry("cellarcplusplusplus", BADGE_CELLARC_PPP),
            Map.entry("donutplusplusplus",   BADGE_CELLARC_PPP),
            Map.entry("celarcplusplusplus",  BADGE_CELLARC_PPP),
            Map.entry("cellarcplusplus",     BADGE_CELLARC_PP),
            Map.entry("donutplusplus",       BADGE_CELLARC_PP),
            Map.entry("celarcplusplus",      BADGE_CELLARC_PP),
            Map.entry("cellarcplus",         BADGE_CELLARC_P),
            Map.entry("donutplus",           BADGE_CELLARC_P),
            Map.entry("celarcplus",          BADGE_CELLARC_P),
            Map.entry("cellarc+++",          BADGE_CELLARC_PPP),
            Map.entry("donut+++",            BADGE_CELLARC_PPP),
            Map.entry("celarc+++",           BADGE_CELLARC_PPP),
            Map.entry("cellarc++",           BADGE_CELLARC_PP),
            Map.entry("donut++",             BADGE_CELLARC_PP),
            Map.entry("celarc++",            BADGE_CELLARC_PP),
            Map.entry("cellarc+",            BADGE_CELLARC_P),
            Map.entry("donut+",              BADGE_CELLARC_P),
            Map.entry("celarc+",             BADGE_CELLARC_P),
            Map.entry("srhelper",   new RankBadge('\uE777', 65, "SR.HELPER", "[SR.HELPER]")),
            Map.entry("sradmin",    new RankBadge('\uE773', 60, "SR.ADMIN",  "[SR.ADMIN]")),
            Map.entry("developer",  new RankBadge('\uE772', 64, "DEVELOPER", "[DEVELOPER]")),
            Map.entry("manager",    new RankBadge('\uE771', 59, "MANAGER",   "[MANAGER]")),
            Map.entry("srmod",      new RankBadge('\uE775', 51, "SR.MOD",    "[SR.MOD]")),
            Map.entry("helper",     new RankBadge('\uE778', 53, "HELPER",    "[HELPER]")),
            Map.entry("owner",      new RankBadge('\uE770', 49, "OWNER",     "[OWNER]")),
            Map.entry("admin",      new RankBadge('\uE774', 48, "ADMIN",     "[ADMIN]")),
            Map.entry("media",      new RankBadge('\uE779', 48, "MEDIA",     "[MEDIA]")),
            Map.entry("dev",        new RankBadge('\uE772', 64, "DEVELOPER", "[DEVELOPER]")),
            Map.entry("mod",        new RankBadge('\uE776', 39, "MOD",       "[MOD]")),
            Map.entry("member",     BADGE_MEMBER),
            Map.entry("default",    BADGE_MEMBER)
    );

    private static final Map<Character, RankBadge> BADGE_BY_GLYPH = Map.ofEntries(
            Map.entry('\uE770', new RankBadge('\uE770', 49, "OWNER",     "[OWNER]")),
            Map.entry('\uE771', new RankBadge('\uE771', 59, "MANAGER",   "[MANAGER]")),
            Map.entry('\uE772', new RankBadge('\uE772', 64, "DEVELOPER", "[DEVELOPER]")),
            Map.entry('\uE773', new RankBadge('\uE773', 60, "SR.ADMIN",  "[SR.ADMIN]")),
            Map.entry('\uE774', new RankBadge('\uE774', 48, "ADMIN",     "[ADMIN]")),
            Map.entry('\uE775', new RankBadge('\uE775', 51, "SR.MOD",    "[SR.MOD]")),
            Map.entry('\uE776', new RankBadge('\uE776', 39, "MOD",       "[MOD]")),
            Map.entry('\uE777', new RankBadge('\uE777', 65, "SR.HELPER", "[SR.HELPER]")),
            Map.entry('\uE778', new RankBadge('\uE778', 53, "HELPER",    "[HELPER]")),
            Map.entry('\uE779', new RankBadge('\uE779', 48, "MEDIA",     "[MEDIA]")),
            Map.entry('\uE77A', BADGE_CELLARC_P),
            Map.entry('\uE77B', BADGE_MEMBER),
            Map.entry('\uE77C', BADGE_CELLARC_PP),
            Map.entry('\uE77D', BADGE_CELLARC_PPP)
    );

    private PlayerSnapshot() {}

    public static String apply(CelestiaAnarchyUIPlugin plugin, Player player, String template) {
        if (template == null || template.isEmpty()) {
            return "";
        }
        String name = player.getName();
        String rank = resolveRank(plugin, player);
        String team = resolveTeam(plugin, player);
        String balance = resolveBalance(plugin, player);
        String shards = resolveShards(plugin, player);

        int kills = parseIntFallback(resolvePapi(plugin, player, "%statistic_player_kills%", ""),
                player.getStatistic(Statistic.PLAYER_KILLS));
        int deaths = parseIntFallback(resolvePapi(plugin, player, "%statistic_deaths%", ""),
                player.getStatistic(Statistic.DEATHS));
        String kdr = deaths <= 0 ? String.format(Locale.US, "%.2f", (double) kills)
                : String.format(Locale.US, "%.2f", (double) kills / deaths);

        int playHours = Math.max(0, player.getStatistic(Statistic.PLAY_ONE_MINUTE) / (20 * 3600));
        String ping = String.valueOf(Math.max(0, player.getPing()));
        String online = String.valueOf(Bukkit.getOnlinePlayers().size());

        int combatSecs = plugin.combatTracker().remainingSeconds(player.getUniqueId());
        String combatText = combatSecs > 0
                ? "<#DC5CEB>COMBAT (" + combatSecs + "s)"
                : "<#94BCFC>AMAN";

        String replaced = template
                .replace("{name}", MM.escapeTags(name))
                .replace("{rank}", rank)
                .replace("{team}", MM.escapeTags(team))
                .replace("{balance}", MM.escapeTags(balance))
                .replace("{shards}", MM.escapeTags(shards))
                .replace("{kills}", String.valueOf(kills))
                .replace("{deaths}", String.valueOf(deaths))
                .replace("{kdr}", kdr)
                .replace("{playtime}", String.valueOf(playHours))
                .replace("{ping}", ping)
                .replace("{online}", online)
                .replace("{combat}", combatText);

        // Allow any extra custom PAPI tokens written by admins in config.yml
        return plugin.placeholders().apply(player, replaced);
    }

    public static String applyLegacy(CelestiaAnarchyUIPlugin plugin, Player player, String template) {
        // Map Celestia hex palette explicitly to matching legacy codes so Bedrock never gets nearest-color surprises
        String resolved = apply(plugin, player, template)
                .replaceAll("(?i)<#94BCFC>", "<aqua>")
                .replaceAll("(?i)<#8FB8FA>", "<aqua>")
                .replaceAll("(?i)<#9A9CBA>", "<gray>")
                .replaceAll("(?i)<#B5B8D8>", "<gray>")
                .replaceAll("(?i)<#C6DEFF>", "<white>")
                .replaceAll("(?i)<#DC5CEB>", "<light_purple>")
                .replaceAll("(?i)<#F4B8FF>", "<light_purple>");
        return LEGACY.serialize(MM.deserialize(resolved));
    }

    public static String resolveTeam(CelestiaAnarchyUIPlugin plugin, Player player) {
        String raw = resolvePapi(plugin, player, "%donutcore_team_name%", "");
        String clean = sanitizePlain(raw);
        if (clean.isBlank()
                || clean.equalsIgnoreCase("none")
                || clean.equalsIgnoreCase("n/a")
                || clean.equalsIgnoreCase("null")
                || clean.equals("-")) {
            return "Belum Ada";
        }
        return clean;
    }

    public static String resolveBalance(CelestiaAnarchyUIPlugin plugin, Player player) {
        String clean = sanitizePlain(resolvePapi(plugin, player, "%vault_eco_balance_formatted%", "0"));
        return clean.isBlank() ? "0" : clean;
    }

    public static String resolveShards(CelestiaAnarchyUIPlugin plugin, Player player) {
        String clean = sanitizePlain(resolvePapi(plugin, player, "%shards_value%", "0"));
        return clean.isBlank() ? "0" : clean;
    }

    public static RankBadge resolveRankBadge(CelestiaAnarchyUIPlugin plugin, Player player) {
        // 1) If Vault prefix already contains a SULTAN-FINAL glyph (U+E770..U+E77D), reuse it directly
        //    (works immediately even before Expansion-LuckPerms.jar is installed!)
        String prefix = resolvePapi(plugin, player, "%vault_prefix%", "");
        for (int i = 0; i < prefix.length(); i++) {
            RankBadge direct = BADGE_BY_GLYPH.get(prefix.charAt(i));
            if (direct != null) {
                return direct;
            }
        }
        // 2) Match LuckPerms primary group name
        String group = resolvePapi(plugin, player, "%luckperms_primary_group_name%", "");
        RankBadge byGroup = matchRankBadge(group, false);
        if (byGroup != null) {
            return byGroup;
        }
        // 3) Match sanitized Vault prefix text (longest-key first so sradmin beats admin, etc.)
        RankBadge byPrefix = matchRankBadge(prefix, true);
        if (byPrefix != null) {
            return byPrefix;
        }
        // 4) If neither returned an unrecognized custom rank, show default MEMBER badge texture
        String custom = sanitizeAsciiRank(group.isBlank() ? prefix : group);
        if (custom.isEmpty()) {
            return BADGE_MEMBER;
        }
        String up = custom.toUpperCase(Locale.ROOT);
        return new RankBadge((char) 0, 0, up, "[" + up + "]");
    }

    private static RankBadge matchRankBadge(String raw, boolean allowSubstring) {
        String norm = sanitizeAsciiRank(raw).toLowerCase(Locale.ROOT).replaceAll("[.\\-_ ]+", "");
        if (norm.isEmpty()) {
            return null;
        }
        for (Map.Entry<String, RankBadge> e : RANK_BADGES) {
            if (norm.equals(e.getKey())) {
                return e.getValue();
            }
        }
        if (allowSubstring) {
            for (Map.Entry<String, RankBadge> e : RANK_BADGES) {
                if (norm.contains(e.getKey())) {
                    return e.getValue();
                }
            }
        }
        return null;
    }

    public static String resolveRankPlain(CelestiaAnarchyUIPlugin plugin, Player player) {
        // 1) Prefer LuckPerms group name (plain ASCII, never corrupted by custom badge glyphs)
        String group = resolvePapi(plugin, player, "%luckperms_primary_group_name%", "");
        if (!group.isBlank()) {
            String cleanGroup = sanitizeAsciiRank(group);
            if (!cleanGroup.isEmpty()) {
                return "[" + cleanGroup.toUpperCase(Locale.ROOT) + "]";
            }
        }
        // 2) Fallback to Vault prefix, stripping legacy colors, hex codes & PUA Unicode badge glyphs
        String prefix = resolvePapi(plugin, player, "%vault_prefix%", "");
        String cleanPrefix = sanitizeAsciiRank(prefix);
        if (!cleanPrefix.isEmpty()) {
            return "[" + cleanPrefix.toUpperCase(Locale.ROOT) + "]";
        }
        return "[MEMBER]";
    }

    private static String resolvePapi(CelestiaAnarchyUIPlugin plugin, Player player, String token, String fallback) {
        String val = plugin.placeholders().apply(player, token);
        if (val == null || val.isBlank() || val.equals(token) || (val.startsWith("%") && val.endsWith("%"))) {
            return fallback;
        }
        return val.trim();
    }

    private static String resolveRank(CelestiaAnarchyUIPlugin plugin, Player player) {
        return "<#C6DEFF>" + MM.escapeTags(resolveRankPlain(plugin, player));
    }

    private static String sanitizePlain(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return raw
                .replaceAll("(?i)&#[0-9a-f]{6}", "")
                .replaceAll("(?i)[§&][0-9a-fk-orx]", "")
                .replaceAll("[\\uE000-\\uF8FF]", "")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static String sanitizeAsciiRank(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return raw
                .replaceAll("(?i)[§&][0-9a-fk-orx]", "")
                .replaceAll("&#[0-9a-fA-F]{6}", "")
                .replaceAll("[\\uE000-\\uF8FF]", "")
                .replaceAll("[^A-Za-z0-9_+\\- ]", "")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static int parseIntFallback(String s, int fallback) {
        if (s == null || s.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(s.replace(",", "").trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }
}
