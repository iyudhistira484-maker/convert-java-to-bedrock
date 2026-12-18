package net.celestiaearth.celestiaui.util;

import java.math.BigDecimal;
import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;

public final class InputValidator {
    // Supports Java usernames and common Floodgate prefixes ('.', '_', '*') up to 24 chars
    private static final Pattern PLAYER_NAME = Pattern.compile("^[._*]?[A-Za-z0-9_ ]{2,20}$");
    private static final Pattern SAFE_COMMAND_TARGET = Pattern.compile("^[._*]?[A-Za-z0-9_]{2,20}$");
    private static final Pattern SAFE_WAYPOINT_NAME = Pattern.compile("^[\\p{L}\\p{N} _-]{1,32}$");
    private static final Pattern SAFE_MENU_ID = Pattern.compile("^[A-Za-z0-9_-]{1,48}$");
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}\u00A7]");
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");

    private InputValidator() {
    }

    public static boolean isValidPlayerLookup(String name) {
        return name != null && PLAYER_NAME.matcher(name.trim()).matches();
    }

    public static boolean isSafeCommandTarget(String name) {
        return name != null && SAFE_COMMAND_TARGET.matcher(name).matches();
    }

    public static boolean isSafeMenuId(String id) {
        return id != null && SAFE_MENU_ID.matcher(id.trim()).matches();
    }

    /**
     * Parses a strict positive decimal amount within [min, max] and at most maxDecimals digits.
     * Returns null when invalid.
     */
    public static BigDecimal parsePayAmount(String raw, BigDecimal min, BigDecimal max, int maxDecimals) {
        if (raw == null) {
            return null;
        }
        String cleaned = raw.trim().replace(",", ".");
        if (cleaned.isEmpty() || cleaned.startsWith("+") || cleaned.startsWith("-")) {
            return null;
        }
        if (!cleaned.matches("^\\d+(\\.\\d+)?$")) {
            return null;
        }
        try {
            BigDecimal value = new BigDecimal(cleaned);
            if (value.scale() > maxDecimals) {
                value = value.stripTrailingZeros();
                if (value.scale() > maxDecimals) {
                    return null;
                }
            }
            if (value.compareTo(min) < 0 || value.compareTo(max) > 0) {
                return null;
            }
            return value.stripTrailingZeros();
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static String formatPlainAmount(BigDecimal value) {
        BigDecimal normalized = value.stripTrailingZeros();
        if (normalized.scale() < 0) {
            return normalized.setScale(0).toPlainString();
        }
        return normalized.toPlainString();
    }

    /**
     * Strips control chars, newlines, and section signs from user chat message input.
     * Returns null if empty after sanitization or exceeding maxLen.
     */
    public static String sanitizeMessage(String raw, int maxLen) {
        if (raw == null) {
            return null;
        }
        String cleaned = CONTROL_CHARS.matcher(raw).replaceAll(" ");
        cleaned = MULTI_SPACE.matcher(cleaned).replaceAll(" ").trim();
        if (cleaned.isEmpty() || cleaned.length() > maxLen) {
            return null;
        }
        return cleaned;
    }

    /**
     * Sanitizes optional short text (e.g., report target). Returns empty string when blank,
     * truncated cleanly to maxLen if exceeded.
     */
    public static String sanitizeOptionalText(String raw, int maxLen) {
        if (raw == null) {
            return "";
        }
        String cleaned = CONTROL_CHARS.matcher(raw).replaceAll(" ");
        cleaned = MULTI_SPACE.matcher(cleaned).replaceAll(" ").trim();
        if (cleaned.length() > maxLen) {
            return cleaned.substring(0, maxLen).trim();
        }
        return cleaned;
    }

    /**
     * Strict SSRF-safe validation for official Discord webhook HTTPS URLs.
     */
    public static boolean isDiscordWebhookUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(raw.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            String path = uri.getPath();
            if (scheme == null || !scheme.equalsIgnoreCase("https") || host == null || path == null) {
                return false;
            }
            String h = host.toLowerCase(Locale.ROOT);
            boolean discordHost = h.equals("discord.com")
                    || h.equals("discordapp.com")
                    || h.equals("ptb.discord.com")
                    || h.equals("canary.discord.com");
            return discordHost && path.startsWith("/api/webhooks/") && path.length() > 20;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static String sanitizeWaypointName(String raw, int maxLen) {
        if (raw == null) {
            return null;
        }
        String cleaned = CONTROL_CHARS.matcher(raw).replaceAll("");
        cleaned = MULTI_SPACE.matcher(cleaned).replaceAll(" ").trim();
        if (cleaned.isEmpty() || cleaned.length() > maxLen) {
            return null;
        }
        if (!SAFE_WAYPOINT_NAME.matcher(cleaned).matches()) {
            return null;
        }
        return cleaned;
    }

    public static boolean isSafeHttpUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(raw.trim());
            String scheme = uri.getScheme();
            return scheme != null
                    && (scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))
                    && uri.getHost() != null
                    && !uri.getHost().isBlank();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Strips leading slash and newlines before dispatching a player command from config.
     */
    public static String sanitizeConfigCommand(String raw) {
        if (raw == null) {
            return "";
        }
        String cleaned = CONTROL_CHARS.matcher(raw).replaceAll("").trim();
        while (cleaned.startsWith("/")) {
            cleaned = cleaned.substring(1).trim();
        }
        return cleaned;
    }

    public static String sanitizeTeamToken(String raw) {
        if (raw == null) {
            return "";
        }
        String plain = TextUtil.plain(raw).trim();
        if (plain.isEmpty() || plain.equals("-") || plain.contains(" ")) {
            return "";
        }
        return plain.toLowerCase(Locale.ROOT).matches("^[a-z0-9_\\-]{1,24}$") ? plain : "";
    }
}
