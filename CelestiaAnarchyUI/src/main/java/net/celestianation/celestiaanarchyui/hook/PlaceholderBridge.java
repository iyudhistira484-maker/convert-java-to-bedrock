package net.celestianation.celestiaanarchyui.hook;

import org.bukkit.entity.Player;

public interface PlaceholderBridge {
    String apply(Player player, String input);
}
