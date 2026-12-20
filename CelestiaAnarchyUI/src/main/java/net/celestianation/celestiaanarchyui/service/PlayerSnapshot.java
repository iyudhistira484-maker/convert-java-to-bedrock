package net.celestianation.celestiaanarchyui.service;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;

import java.util.Locale;

/**
 * Resolves live player stats & placeholders safely for both Java MiniMessage and Bedrock Legacy text.
 * Uses PlaceholderAPI when available and falls back cleanly to Bukkit statistics so raw "%...%" tokens
 * never leak onto player screens.
 */
public final class PlayerSnapshot {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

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
