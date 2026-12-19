package net.celestianation.celestiahubui.service;

import net.celestianation.celestiahubui.CelestiaHubUIPlugin;
import net.celestianation.celestiahubui.config.GameCard;
import net.celestianation.celestiahubui.config.HubConfig;
import net.celestianation.celestiahubui.config.TabConfig;
import net.celestianation.celestiahubui.hook.BedrockBridge;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Bedrock SimpleForm renderer matching the CelestiaHubUI JSON UI contract.
 *
 * Button index contract for games screen (title prefixed with cfg.bedrockGamesTitleTag()):
 *   0..2 : Up to 3 enabled game cards (Survival, Skyblock, KitPvP)
 *   3    : Games tab (if enabled)
 *   4    : Info tab (if enabled)
 *   5    : Links tab (if enabled)
 *
 * Sub-screens (Info / Links) use cfg.bedrockSubTitleTag() so they render inside
 * the matching Celestia Nation Hub atlas panel with dynamic scrolling buttons.
 * When the optional .mcpack is not installed, all forms still render cleanly as
 * standard vanilla Bedrock SimpleForms with verified Mojang texture paths.
 */
public final class BedrockFormRenderer {
    private final CelestiaHubUIPlugin plugin;
    private final BedrockBridge bridge;
    private final ActionDispatcher actions;

    public BedrockFormRenderer(CelestiaHubUIPlugin plugin, BedrockBridge bridge, ActionDispatcher actions) {
        this.plugin = plugin;
        this.bridge = bridge;
        this.actions = actions;
    }

    public boolean openGames(Player player) {
        HubConfig cfg = plugin.hubConfig();
        List<GameCard> cards = cfg.enabledGames();
        List<BedrockBridge.FormButtonSpec> buttons = new ArrayList<>();
        List<Runnable> handlers = new ArrayList<>();

        // Game cards (indices 0, 1, 2 in custom 3-column JSON UI)
        for (GameCard card : cards) {
            StringBuilder label = new StringBuilder();
            label.append("§l").append(card.name());
            if (!card.description().isBlank()) {
                label.append("\n§7").append(card.description());
            }
            if (!card.features().isBlank()) {
                label.append("\n§8").append(card.features());
            }
            buttons.add(new BedrockBridge.FormButtonSpec(label.toString(), card.bedrockIcon()));
            handlers.add(() -> actions.executeGameAction(player, card, true));
        }

        // Top-right nav tabs (indices 3, 4, 5 in custom JSON UI)
        if (cfg.gamesTab().enabled()) {
            buttons.add(new BedrockBridge.FormButtonSpec(cfg.gamesTab().label(), cfg.gamesTab().bedrockIcon()));
            handlers.add(() -> openGames(player));
        }
        if (cfg.infoTab().enabled()) {
            buttons.add(new BedrockBridge.FormButtonSpec(cfg.infoTab().label(), cfg.infoTab().bedrockIcon()));
            handlers.add(() -> {
                if (!cfg.infoTab().command().isBlank()) {
                    actions.executePlayerCommand(player, cfg.infoTab().command());
                } else {
                    openInfo(player);
                }
            });
        }
        if (cfg.linksTab().enabled()) {
            buttons.add(new BedrockBridge.FormButtonSpec(cfg.linksTab().label(), cfg.linksTab().bedrockIcon()));
            handlers.add(() -> {
                if (!cfg.linksTab().command().isBlank()) {
                    actions.executePlayerCommand(player, cfg.linksTab().command());
                } else {
                    openLinks(player);
                }
            });
        }

        String title = cfg.bedrockGamesTitleTag() + cfg.title();
        int online = org.bukkit.Bukkit.getOnlinePlayers().size();
        String content = (cfg.subtitle() == null ? "" : cfg.subtitle().replace("{online}", String.valueOf(online)));

        return bridge.sendSimpleForm(player, title, content, buttons, idx -> {
            if (idx >= 0 && idx < handlers.size()) {
                handlers.get(idx).run();
            }
        });
    }

    public boolean openInfo(Player player) {
        HubConfig cfg = plugin.hubConfig();
        TabConfig.InfoTab info = cfg.infoTab();

        StringBuilder content = new StringBuilder();
        for (int i = 0; i < info.lines().size(); i++) {
            if (i > 0) {
                content.append('\n');
            }
            content.append(plugin.placeholders().apply(player, info.lines().get(i)));
        }

        List<BedrockBridge.FormButtonSpec> buttons = new ArrayList<>();
        List<Runnable> handlers = new ArrayList<>();

        if (cfg.gamesTab().enabled()) {
            buttons.add(new BedrockBridge.FormButtonSpec("§l" + cfg.gamesTab().label(), cfg.gamesTab().bedrockIcon()));
            handlers.add(() -> openGames(player));
        }
        if (cfg.linksTab().enabled()) {
            buttons.add(new BedrockBridge.FormButtonSpec(cfg.linksTab().label(), cfg.linksTab().bedrockIcon()));
            handlers.add(() -> openLinks(player));
        }

        String title = cfg.bedrockSubTitleTag() + info.title();
        return bridge.sendSimpleForm(player, title, content.toString(), buttons, idx -> {
            if (idx >= 0 && idx < handlers.size()) {
                handlers.get(idx).run();
            }
        });
    }

    public boolean openLinks(Player player) {
        HubConfig cfg = plugin.hubConfig();
        TabConfig.LinksTab links = cfg.linksTab();

        List<BedrockBridge.FormButtonSpec> buttons = new ArrayList<>();
        List<Runnable> handlers = new ArrayList<>();

        for (TabConfig.LinkItem item : links.items()) {
            boolean configured = HubConfig.isSafeHttpUrl(item.url());
            String text = "§l" + item.label() + (item.description().isBlank() ? "" : "\n§7" + item.description())
                    + (configured ? "" : "\n§8(Not configured)");
            buttons.add(new BedrockBridge.FormButtonSpec(text, links.bedrockIcon()));
            handlers.add(() -> actions.sendLinkToChat(player, item, true));
        }

        if (cfg.gamesTab().enabled()) {
            buttons.add(new BedrockBridge.FormButtonSpec("§l" + cfg.gamesTab().label(), cfg.gamesTab().bedrockIcon()));
            handlers.add(() -> openGames(player));
        }
        if (cfg.infoTab().enabled()) {
            buttons.add(new BedrockBridge.FormButtonSpec(cfg.infoTab().label(), cfg.infoTab().bedrockIcon()));
            handlers.add(() -> openInfo(player));
        }

        String title = cfg.bedrockSubTitleTag() + links.title();
        String content = "Select a link to copy it from chat.";
        return bridge.sendSimpleForm(player, title, content, buttons, idx -> {
            if (idx >= 0 && idx < handlers.size()) {
                handlers.get(idx).run();
            }
        });
    }
}
