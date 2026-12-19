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
 * Bedrock SimpleForm renderer matching the v6 Celestia Console Showcase JSON UI contract.
 *
 * Button index contract for showcase screen (title prefixed with cfg.bedrockGamesTitleTag()):
 *   0..2 : Survival, Skyblock, KitPvP thumbnail cards (active card uses thumb_<id>_active)
 *   3    : Wardrobe thumbnail card
 *   4    : Skills thumbnail card
 *   5    : Active Hero Stage button carrying hero_<activeId> artwork + eyebrow/title/desc
 *
 * Tapping an inactive card reopens the showcase with THAT hero stage active.
 * Tapping the active card OR tapping the Hero Stage CTA launches immediately.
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
        return openGames(player, 0);
    }

    public boolean openGames(Player player, int activeIndex) {
        HubConfig cfg = plugin.hubConfig();
        List<ShowcaseItem> items = buildItems(cfg);
        if (items.isEmpty()) {
            return false;
        }
        int safeIdx = Math.max(0, Math.min(activeIndex, items.size() - 1));

        List<BedrockBridge.FormButtonSpec> buttons = new ArrayList<>();
        List<Runnable> handlers = new ArrayList<>();

        // 0..4 carousel thumbnail cards
        for (int i = 0; i < items.size(); i++) {
            final int idx = i;
            ShowcaseItem it = items.get(i);
            String tex = "textures/ui/celestiahub/thumb_" + it.artKey + (i == safeIdx ? "_active" : "");
            buttons.add(new BedrockBridge.FormButtonSpec(it.title, tex));
            handlers.add(() -> {
                if (idx == safeIdx) {
                    activate(player, it);
                } else {
                    openGames(player, idx);
                }
            });
        }

        // 5 active Hero Stage CTA
        ShowcaseItem active = items.get(safeIdx);
        String heroCopy = "§e§l" + active.eyebrow + "\n§6§l" + active.title + "\n§f" + active.description;
        String heroTex = "textures/ui/celestiahub/hero_" + active.artKey;
        buttons.add(new BedrockBridge.FormButtonSpec(heroCopy, heroTex));
        handlers.add(() -> activate(player, active));

        String title = cfg.bedrockGamesTitleTag() + cfg.title();
        int online = org.bukkit.Bukkit.getOnlinePlayers().size();
        String content = cfg.subtitle() == null ? "" : cfg.subtitle().replace("{online}", String.valueOf(online));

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
        buttons.add(new BedrockBridge.FormButtonSpec("§lBack to Showcase", "textures/ui/celestiahub/thumb_survival"));
        handlers.add(() -> openGames(player, 3));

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
        buttons.add(new BedrockBridge.FormButtonSpec("§lBack to Showcase", "textures/ui/celestiahub/thumb_survival"));
        handlers.add(() -> openGames(player, 4));

        String title = cfg.bedrockSubTitleTag() + links.title();
        return bridge.sendSimpleForm(player, title, "Select a link to copy from chat.", buttons, idx -> {
            if (idx >= 0 && idx < handlers.size()) {
                handlers.get(idx).run();
            }
        });
    }

    private void activate(Player player, ShowcaseItem item) {
        HubConfig cfg = plugin.hubConfig();
        switch (item.kind) {
            case GAME -> actions.executeGameAction(player, item.game, true);
            case WARDROBE -> {
                if (!cfg.infoTab().command().isBlank()) {
                    actions.executePlayerCommand(player, cfg.infoTab().command());
                } else {
                    openInfo(player);
                }
            }
            case SKILLS -> {
                if (!cfg.linksTab().command().isBlank()) {
                    actions.executePlayerCommand(player, cfg.linksTab().command());
                } else {
                    openLinks(player);
                }
            }
        }
    }

    private List<ShowcaseItem> buildItems(HubConfig cfg) {
        List<ShowcaseItem> list = new ArrayList<>();
        for (GameCard g : cfg.enabledGames()) {
            if (list.size() >= 3) {
                break;
            }
            String eye = g.features().isBlank() ? "REALM" : g.features();
            String key = switch (g.id().toLowerCase()) {
                case "survival", "skyblock", "kitpvp" -> g.id().toLowerCase();
                default -> "survival";
            };
            list.add(new ShowcaseItem(ItemKind.GAME, key, g.name(), eye, g.description(), g));
        }
        list.add(new ShowcaseItem(
                ItemKind.WARDROBE, "wardrobe", cfg.infoTab().label(), "COSMETICS",
                "Equip royal armor sets, glowing elytra\nwings, crowns, and hub cosmetics.", null
        ));
        list.add(new ShowcaseItem(
                ItemKind.SKILLS, "skills", cfg.linksTab().label(), "PROGRESSION",
                "Level up abilities, unlock arcane buffs,\nand track seasonal milestones.", null
        ));
        return list;
    }

    private enum ItemKind {
        GAME,
        WARDROBE,
        SKILLS
    }

    private record ShowcaseItem(
            ItemKind kind,
            String artKey,
            String title,
            String eyebrow,
            String description,
            GameCard game
    ) {
    }
}
