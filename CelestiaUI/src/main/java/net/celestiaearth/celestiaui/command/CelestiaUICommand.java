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
                    .append(TextUtil.mm(config.message("no_permission", "<#F87171>Tidak ada izin.</#F87171>"))));
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            plugin.reloadSuite();
            sender.sendMessage(TextUtil.mm(config.chatPrefix())
                    .append(TextUtil.mm(config.message("reloaded", "<#4ADE80>Konfigurasi dimuat ulang.</#4ADE80>"))));
            return true;
        }
        sender.sendMessage(TextUtil.mm(config.chatPrefix()
                + "<#F1F5F9>CelestiaUI v" + plugin.getPluginMeta().getVersion()
                + "</#F1F5F9> <#94A3B8>— Gunakan /celestiaui reload</#94A3B8>"));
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
