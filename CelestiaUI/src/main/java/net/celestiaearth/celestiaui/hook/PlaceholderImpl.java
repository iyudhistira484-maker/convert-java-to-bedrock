package net.celestiaearth.celestiaui.hook;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.OfflinePlayer;

import java.util.regex.Pattern;

/**
 * Isolated PlaceholderAPI bridge. Only instantiated when PlaceholderAPI is enabled.
 */
public final class PlaceholderImpl implements PlaceholderBridge {
    private static final Pattern UNRESOLVED = Pattern.compile("%[a-zA-Z0-9_]+%");

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public String resolve(OfflinePlayer target, String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            String parsed = PlaceholderAPI.setPlaceholders(target, raw);
            if (parsed == null || parsed.isBlank() || parsed.equals(raw) || UNRESOLVED.matcher(parsed.trim()).matches()) {
                return fallback;
            }
            return parsed;
        } catch (Throwable ignored) {
            return fallback;
        }
    }
}
