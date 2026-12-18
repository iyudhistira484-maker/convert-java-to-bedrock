package net.celestiaearth.celestiaui.command;

import net.celestiaearth.celestiaui.CelestiaUIPlugin;
import net.celestiaearth.celestiaui.config.ConfigManager;
import net.celestiaearth.celestiaui.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public final class CelestiaUICommand implements CommandExecutor, TabCompleter {
    private final CelestiaUIPlugin plugin;
    private final ConfigManager config;

    public CelestiaUICommand(CelestiaUIPlugin plugin, ConfigManager config) {
        this.plugin = plugin;
        this.config = config;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("celestiaui.admin")) {
            sender.sendMessage(TextUtil.mm(config.chatPrefix())
                    .append(TextUtil.mm(config.message("no_permission", "<#E8929B>Tidak ada izin.</#E8929B>"))));
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            plugin.reloadSuite();
            sender.sendMessage(TextUtil.mm(config.chatPrefix())
                    .append(TextUtil.mm(config.message("reloaded", "<#48C76E>Konfigurasi dimuat ulang.</#48C76E>"))));
            return true;
        }
        sender.sendMessage(TextUtil.mm(config.chatPrefix()
                + "<#F3ECDC>CelestiaUI v" + plugin.getPluginMeta().getVersion()
                + "</#F3ECDC> <#90BFB1>— Gunakan /celestiaui reload</#90BFB1>"));
        return true;
    }

    @Override
    public @NotNull List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 1 && sender.hasPermission("celestiaui.admin")) {
            return List.of("reload", "version");
        }
        return List.of();
    }
}
