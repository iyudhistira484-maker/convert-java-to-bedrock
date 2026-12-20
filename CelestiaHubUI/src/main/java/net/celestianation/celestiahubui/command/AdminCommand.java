package net.celestianation.celestiahubui.command;

import net.celestianation.celestiahubui.CelestiaHubUIPlugin;
import net.celestianation.celestiahubui.config.GameCard;
import net.celestianation.celestiahubui.config.HubConfig;
import net.celestianation.celestiahubui.config.StatusBadge;
import net.celestianation.celestiahubui.service.ActionDispatcher;
import net.celestianation.celestiahubui.service.HubTab;
import net.celestianation.celestiahubui.service.HubUiService;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class AdminCommand implements CommandExecutor, TabCompleter {
    private final CelestiaHubUIPlugin plugin;
    private final HubUiService uiService;

    public AdminCommand(CelestiaHubUIPlugin plugin, HubUiService uiService) {
        this.plugin = plugin;
        this.uiService = uiService;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        HubConfig cfg = plugin.hubConfig();
        if (!sender.hasPermission("celestiahub.admin")) {
            sender.sendMessage(ActionDispatcher.parse(cfg.messages().noPermission()));
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage(Component.text("Usage: /celestiahub <reload|status|packinfo|open [player] [tab]|setstatus <realm> <status>>", NamedTextColor.GRAY));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                plugin.reloadHubConfig();
                sender.sendMessage(ActionDispatcher.parse(plugin.hubConfig().messages().reloaded()));
            }
            case "status" -> {
                sender.sendMessage(Component.text("=== CelestiaHubUI v" + plugin.getPluginMeta().getVersion() + " ===", NamedTextColor.AQUA));
                sender.sendMessage(Component.text("Floodgate bridge: " + (plugin.bedrockBridge().isAvailable() ? "ENABLED" : "NOT FOUND (backend needs Floodgate + proxy key.pem)"), NamedTextColor.GRAY));
                sender.sendMessage(Component.text("PlaceholderAPI: " + (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI") ? "ENABLED" : "absent"), NamedTextColor.GRAY));
                sender.sendMessage(Component.text("ViaVersion: " + (Bukkit.getPluginManager().isPluginEnabled("ViaVersion") ? "ENABLED" : "absent"), NamedTextColor.GRAY));
                sender.sendMessage(Component.text("Java banner-mode: " + cfg.bannerMode().name(), NamedTextColor.GRAY));
                sender.sendMessage(Component.text("Players with Hub pack loaded: " + uiService.countPackLoadedPlayers(), NamedTextColor.GRAY));
                sender.sendMessage(Component.text("Enabled games: " + cfg.enabledGames().size(), NamedTextColor.GRAY));
            }
            case "packinfo" -> {
                sender.sendMessage(Component.text("send-on-join: " + cfg.packSendOnJoin(), NamedTextColor.GRAY));
                sender.sendMessage(Component.text("required: " + cfg.packRequired(), NamedTextColor.GRAY));
                sender.sendMessage(Component.text("valid url+sha1: " + cfg.hasValidPackConfig(), NamedTextColor.GRAY));
                sender.sendMessage(Component.text("font-key: " + cfg.fontKey(), NamedTextColor.GRAY));
                sender.sendMessage(Component.text("pack-uuid: " + HubUiService.HUB_PACK_UUID, NamedTextColor.GRAY));
            }
            case "open" -> {
                Player target;
                HubTab tab = HubTab.GAMES;
                if (args.length >= 2) {
                    target = Bukkit.getPlayerExact(args[1]);
                    if (target == null) {
                        sender.sendMessage(Component.text("Player not online: " + args[1], NamedTextColor.RED));
                        return true;
                    }
                    if (args.length >= 3) {
                        tab = parseTab(args[2]);
                    }
                } else if (sender instanceof Player self) {
                    target = self;
                } else {
                    sender.sendMessage(Component.text("Console usage: /celestiahub open <player> [games|info|links]", NamedTextColor.YELLOW));
                    return true;
                }
                uiService.open(target, tab);
            }
            case "setstatus" -> {
                if (args.length < 3) {
                    sender.sendMessage(Component.text("Usage: /celestiahub setstatus <survival|skyblock|kitpvp|earth|anarchy> <" + String.join("|", StatusBadge.CONFIG_VALUES) + ">", NamedTextColor.YELLOW));
                    return true;
                }
                StatusBadge badge = StatusBadge.parseStrict(args[2]);
                if (badge == null) {
                    sender.sendMessage(Component.text("Status tidak dikenal: " + args[2] + ". Pilihan: " + String.join(", ", StatusBadge.CONFIG_VALUES), NamedTextColor.RED));
                    return true;
                }
                String updatedId = plugin.setGameStatusBadge(args[1], badge);
                if (updatedId == null) {
                    sender.sendMessage(Component.text("Realm tidak ditemukan: " + args[1] + " (gunakan survival/earth, skyblock/unknown, kitpvp/anarchy)", NamedTextColor.RED));
                    return true;
                }
                sender.sendMessage(Component.text("[CelestiaHubUI] ", NamedTextColor.GOLD)
                        .append(Component.text("Badge '" + updatedId + "' diubah ke ", NamedTextColor.GRAY))
                        .append(Component.text(badge.configKey(), NamedTextColor.GREEN))
                        .append(Component.text(" (tersimpan di config.yml).", NamedTextColor.GRAY)));
            }
            default -> sender.sendMessage(Component.text("Usage: /celestiahub <reload|status|packinfo|open [player] [tab]|setstatus <realm> <status>>", NamedTextColor.GRAY));
        }
        return true;
    }

    private HubTab parseTab(String raw) {
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "welcome" -> HubTab.WELCOME;
            case "info", "wardrobe" -> HubTab.INFO;
            case "links", "skills" -> HubTab.LINKS;
            default -> HubTab.GAMES;
        };
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("celestiahub.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String s : List.of("reload", "status", "packinfo", "open", "setstatus")) {
                if (s.startsWith(prefix)) {
                    out.add(s);
                }
            }
            return out;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("setstatus")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (GameCard g : plugin.hubConfig().games()) {
                if (g.id().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    out.add(g.id());
                }
            }
            for (String realmAlias : List.of("earth", "unknown", "anarchy")) {
                if (realmAlias.startsWith(prefix) && !out.contains(realmAlias)) {
                    out.add(realmAlias);
                }
            }
            return out;
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("setstatus")) {
            String prefix = args[2].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String s : StatusBadge.CONFIG_VALUES) {
                if (s.startsWith(prefix)) {
                    out.add(s);
                }
            }
            return out;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("open")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    out.add(p.getName());
                }
            }
            return out;
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("open")) {
            String prefix = args[2].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String s : List.of("welcome", "games", "info", "links")) {
                if (s.startsWith(prefix)) {
                    out.add(s);
                }
            }
            return out;
        }
        return List.of();
    }
}
