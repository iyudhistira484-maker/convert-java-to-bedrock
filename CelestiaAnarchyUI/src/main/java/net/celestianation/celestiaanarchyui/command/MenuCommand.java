package net.celestianation.celestiaanarchyui.command;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Locale;

public final class MenuCommand implements CommandExecutor {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final CelestiaAnarchyUIPlugin plugin;

    public MenuCommand(CelestiaAnarchyUIPlugin plugin) {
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
        if (args.length >= 1) {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "spawn", "lokasi" -> plugin.uiService().openSpawn(player);
                case "warp", "warps" -> plugin.uiService().openWarps(player);
                case "team", "teams", "clan" -> plugin.uiService().openTeam(player);
                case "profil", "profile", "stats", "pstats" -> plugin.uiService().openProfile(player);
                case "util", "utilitas", "utility", "lain", "lainnya", "more" -> plugin.uiService().openUtil(player);
                case "tpa", "tpamenu", "tpaccept", "tpacancel", "teleport" -> plugin.uiService().openTpaMenu(player);
                case "hub", "lobby" -> plugin.uiService().openHub(player);
                case "rules", "aturan", "info", "fitur" -> plugin.uiService().openInfo(player, true);
                default -> plugin.uiService().openMain(player);
            }
            return true;
        }
        plugin.uiService().openMain(player);
        return true;
    }
}
