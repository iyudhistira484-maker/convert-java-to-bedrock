package net.celestianation.celestiaanarchyui.command;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class TpaMenuCommand implements CommandExecutor {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final CelestiaAnarchyUIPlugin plugin;

    public TpaMenuCommand(CelestiaAnarchyUIPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Perintah ini hanya untuk pemain.");
            return true;
        }
        if (!player.hasPermission("celestiaanarchyui.use")) {
            player.sendMessage(MM.deserialize(plugin.anarchyConfig().prefix() + "<red>Kamu tidak memiliki izin."));
            return true;
        }
        plugin.uiService().openTpaMenu(player);
        return true;
    }
}
