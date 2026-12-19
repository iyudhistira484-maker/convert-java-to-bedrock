package net.celestianation.celestiahubui.hook;

import org.bukkit.entity.Player;

public interface PlaceholderBridge {
    String apply(Player player, String input);

    static PlaceholderBridge none() {
        return (player, input) -> input == null ? "" : input;
    }
}
