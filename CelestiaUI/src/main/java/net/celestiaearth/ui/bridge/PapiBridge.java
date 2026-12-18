package net.celestiaearth.ui.bridge;
import org.bukkit.OfflinePlayer;
import me.clip.placeholderapi.PlaceholderAPI;
public final class PapiBridge implements PlaceholderBridge {
    public String resolve(OfflinePlayer player, String template) { return PlaceholderAPI.setPlaceholders(player, template); }
}
