package net.celestiaearth.ui.bridge;
import org.bukkit.OfflinePlayer;
@FunctionalInterface public interface PlaceholderBridge { String resolve(OfflinePlayer player, String template); }
