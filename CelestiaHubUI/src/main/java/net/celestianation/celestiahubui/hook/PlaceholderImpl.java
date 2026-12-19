package net.celestianation.celestiahubui.hook;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.entity.Player;

/**
 * Isolated PlaceholderAPI hook.
 * Only loaded when PlaceholderAPI is enabled on the server.
 */
public final class PlaceholderImpl implements PlaceholderBridge {
    @Override
    public String apply(Player player, String input) {
        if (input == null || input.isEmpty() || player == null) {
            return input == null ? "" : input;
        }
        String resolved = PlaceholderAPI.setPlaceholders(player, input);
        return (resolved == null || resolved.isBlank()) ? input : resolved;
    }
}
