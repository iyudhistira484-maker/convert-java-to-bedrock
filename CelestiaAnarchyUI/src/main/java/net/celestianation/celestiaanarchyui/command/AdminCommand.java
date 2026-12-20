package net.celestianation.celestiaanarchyui.command;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

public final class AdminCommand implements CommandExecutor, TabCompleter {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final CelestiaAnarchyUIPlugin plugin;

    public AdminCommand(CelestiaAnarchyUIPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("celestiaanarchyui.admin")) {
            sender.sendMessage(MM.deserialize(plugin.anarchyConfig().prefix() + "<red>Kamu tidak memiliki izin."));
            return true;
        }
        if (args.length == 0) {
            sender.sendMessage(MM.deserialize(plugin.anarchyConfig().prefix() + "<gray>Gunakan: /anarchyui <reload|open [player]>"));
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                plugin.reloadPluginConfig();
                sender.sendMessage(MM.deserialize(plugin.anarchyConfig().prefix() + "<green>Config CelestiaAnarchyUI dimuat ulang!"));
            }
            case "open" -> {
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : (sender instanceof Player p ? p : null);
                if (target == null) {
                    sender.sendMessage(MM.deserialize(plugin.anarchyConfig().prefix() + "<red>Pemain tidak ditemukan."));
                    return true;
                }
                plugin.uiService().openMain(target);
            }
            default -> sender.sendMessage(MM.deserialize(plugin.anarchyConfig().prefix() + "<gray>Gunakan: /anarchyui <reload|open [player]>"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("celestiaanarchyui.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            return List.of("reload", "open");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("open")) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        }
        return List.of();
    }
}
