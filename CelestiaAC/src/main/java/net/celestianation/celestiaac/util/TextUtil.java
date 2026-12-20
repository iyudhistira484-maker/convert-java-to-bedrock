package net.celestianation.celestiaac.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextUtil {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final Pattern DURATION_PATTERN = Pattern.compile("(\\d+)([smhdw])", Pattern.CASE_INSENSITIVE);

    private TextUtil() {}

    public static Component mm(String input) {
        return MM.deserialize(input == null ? "" : input);
    }

    public static Component mm(String input, TagResolver... resolvers) {
        return MM.deserialize(input == null ? "" : input, resolvers);
    }

    public static Component gui(String input) {
        return mm(input).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static String escape(String raw) {
        return raw == null ? "" : MM.escapeTags(raw);
    }

    public static String jsonEscape(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    /**
     * Parses durations like "30m", "2h", "7d", "1w", "1d12h", or "perm"/"permanent".
     * Returns -1 for permanent, 0 for invalid.
     */
    public static long parseDurationMillis(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0L;
        }
        String norm = raw.trim().toLowerCase(Locale.ROOT);
        if (norm.equals("perm") || norm.equals("permanent") || norm.equals("permanen") || norm.equals("-1")) {
            return -1L;
        }
        Matcher m = DURATION_PATTERN.matcher(norm);
        long total = 0L;
        int matchedLen = 0;
        while (m.find()) {
            long val;
            try {
                val = Long.parseLong(m.group(1));
            } catch (NumberFormatException ex) {
                return 0L;
            }
            if (val <= 0) {
                return 0L;
            }
            long mult = switch (m.group(2).toLowerCase(Locale.ROOT)) {
                case "s" -> 1000L;
                case "m" -> 60_000L;
                case "h" -> 3_600_000L;
                case "d" -> 86_400_000L;
                case "w" -> 604_800_000L;
                default -> 0L;
            };
            total += val * mult;
            matchedLen += m.group(0).length();
        }
        return matchedLen == norm.length() ? total : 0L;
    }

    public static String formatDuration(long millis) {
        if (millis < 0) {
            return "Permanen";
        }
        long secs = Math.max(0L, millis / 1000L);
        long days = secs / 86_400L;
        secs %= 86_400L;
        long hours = secs / 3_600L;
        secs %= 3_600L;
        long mins = secs / 60L;
        secs %= 60L;
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append("h ");
        if (hours > 0) sb.append(hours).append("j ");
        if (mins > 0) sb.append(mins).append("m ");
        if (secs > 0 || sb.isEmpty()) sb.append(secs).append("d");
        return sb.toString().trim();
    }
}
