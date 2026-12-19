package net.celestianation.celestiahubui.command;

import net.celestianation.celestiahubui.CelestiaHubUIPlugin;
import net.celestianation.celestiahubui.config.GameCard;
import net.celestianation.celestiahubui.config.HubConfig;
import net.celestianation.celestiahubui.service.ActionDispatcher;
import net.celestianation.celestiahubui.service.HubTab;
import net.celestianation.celestiahubui.service.HubUiService;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ChubCommand implements CommandExecutor, TabCompleter {
    private final CelestiaHubUIPlugin plugin;
    private final HubUiService uiService;
    private final ActionDispatcher actions;

    public ChubCommand(CelestiaHubUIPlugin plugin, HubUiService uiService, ActionDispatcher actions) {
        this.plugin = plugin;
        this.uiService = uiService;
        this.actions = actions;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        HubConfig cfg = plugin.hubConfig();
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ActionDispatcher.parse(cfg.messages().playerOnly()));
            return true;
        }
        if (!player.hasPermission("celestiahub.use")) {
            player.sendMessage(ActionDispatcher.parse(cfg.messages().noPermission()));
            return true;
        }

        if (args.length == 0) {
            uiService.open(player, HubTab.GAMES);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "welcome" -> uiService.open(player, HubTab.WELCOME);
            case "games", "realms" -> uiService.open(player, HubTab.GAMES);
            case "close" -> uiService.closeJavaScreen(player.getUniqueId());
            case "info", "wardrobe" -> {
                if (!cfg.infoTab().command().isBlank()) {
                    uiService.closeJavaScreen(player.getUniqueId());
                    actions.executePlayerCommand(player, cfg.infoTab().command());
                } else {
                    uiService.open(player, HubTab.INFO);
                }
            }
            case "parkour" -> {
                if (!cfg.parkourTab().command().isBlank()) {
                    uiService.closeJavaScreen(player.getUniqueId());
                    actions.executePlayerCommand(player, cfg.parkourTab().command());
                } else {
                    uiService.open(player, HubTab.GAMES);
                }
            }
            case "store", "discord" -> {
                uiService.closeJavaScreen(player.getUniqueId());
                boolean bedrock = cfg.bedrockEnabled() && plugin.bedrockBridge().isBedrockPlayer(player);
                actions.sendLinkToChat(player, cfg.findLink(sub), bedrock);
            }
            case "links" -> {
                if (!cfg.linksTab().command().isBlank()) {
                    uiService.closeJavaScreen(player.getUniqueId());
                    actions.executePlayerCommand(player, cfg.linksTab().command());
                } else {
                    uiService.open(player, HubTab.LINKS);
                }
            }
            case "play" -> {
                if (args.length < 2) {
                    uiService.open(player, HubTab.GAMES);
                    return true;
                }
                String gameId = args[1].toLowerCase(Locale.ROOT);
                GameCard card = cfg.findGame(gameId);
                if (card == null) {
                    player.sendMessage(ActionDispatcher.parse(cfg.messages().unknownGame().replace("{id}", gameId)));
                    return true;
                }
                uiService.closeJavaScreen(player.getUniqueId());
                boolean bedrock = cfg.bedrockEnabled() && plugin.bedrockBridge().isBedrockPlayer(player);
                actions.executeGameAction(player, card, bedrock);
            }
            default -> uiService.open(player, HubTab.GAMES);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("celestiahub.use")) {
            return List.of();
        }
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String candidate : List.of("welcome", "realms", "games", "wardrobe", "parkour", "store", "discord", "info", "links", "play", "close")) {
                if (candidate.startsWith(prefix)) {
                    out.add(candidate);
                }
            }
            return out;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("play")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (GameCard card : plugin.hubConfig().enabledGames()) {
                if (card.id().startsWith(prefix)) {
                    out.add(card.id());
                }
            }
            return out;
        }
        return List.of();
    }
}
