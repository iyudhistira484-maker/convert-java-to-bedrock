package net.celestianation.celestiaanarchyui.hook;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.entity.Player;

public final class PlaceholderImpl implements PlaceholderBridge {
    @Override
    public String apply(Player player, String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        return PlaceholderAPI.setPlaceholders(player, input);
    }
}
