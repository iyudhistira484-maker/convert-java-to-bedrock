package net.celestiaearth.celestiaui.hook;

import org.bukkit.OfflinePlayer;

public interface PlaceholderBridge {
    boolean isAvailable();

    String resolve(OfflinePlayer target, String raw, String fallback);

    static PlaceholderBridge none() {
        return new PlaceholderBridge() {
            @Override
            public boolean isAvailable() {
                return false;
            }

            @Override
            public String resolve(OfflinePlayer target, String raw, String fallback) {
                return fallback;
            }
        };
    }
}
