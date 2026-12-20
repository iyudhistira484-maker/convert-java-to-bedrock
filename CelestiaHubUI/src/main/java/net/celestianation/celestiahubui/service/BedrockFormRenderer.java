package net.celestianation.celestiahubui.service;

import net.celestianation.celestiahubui.CelestiaHubUIPlugin;
import net.celestianation.celestiahubui.config.GameCard;
import net.celestianation.celestiahubui.config.HubConfig;
import net.celestianation.celestiahubui.config.StatusBadge;
import net.celestianation.celestiahubui.config.TabConfig;
import net.celestianation.celestiahubui.hook.BedrockBridge;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Bedrock SimpleForm renderer matching the v7 Celestia Console Showcase JSON UI contract.
 *
 * Button index contract for showcase screen (title prefixed with cfg.bedrockGamesTitleTag()):
 *   0..2 : Survival, Skyblock, KitPvP wide landscape cards (active card uses card_<id>_active)
 *   3    : Top-right WARDROBE nav pill (/uc menu)
 *   4    : Top-right PARKOUR nav pill (/ajparkour start)
 *   5    : Top-right STORE nav pill (chat link from tabs.links.items[id=store])
 *   6    : Top-right DISCORD nav pill (chat link from tabs.links.items[id=discord])
 *   7    : Active Hero Stage button carrying hero_<activeId> artwork + PLAY pill
 *
 * All visual copy (eyebrow, 5x gold hero title, 2-line desc, card titles + sub-labels,
 * header pills, close X, PLAY CTA, bottom hint) is baked directly into the 2x PNG sprites
 * so Bedrock renders 100% identical pixels to Java RP and celestiahub-preview.png
 * (zero Mojangles font mismatch or missing sub-labels!).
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

    public boolean openWelcome(Player player) {
        HubConfig cfg = plugin.hubConfig();
        List<GameCard> cards = cfg.enabledGames();
        List<GameCard> top3 = cards.size() > 3 ? cards.subList(0, 3) : cards;

        List<BedrockBridge.FormButtonSpec> buttons = new ArrayList<>();
        List<Runnable> handlers = new ArrayList<>();

        // 0: CHOOSE REALM -> open showcase at index 0
        buttons.add(new BedrockBridge.FormButtonSpec("CHOOSE REALM", "textures/ui/celestiahub/btn_welcome_cta"));
        handlers.add(() -> openGames(player, 0));

        // 1: EXPLORE HUB -> dismiss form
        buttons.add(new BedrockBridge.FormButtonSpec("EXPLORE HUB", "textures/ui/celestiahub/btn_welcome_explore"));
        handlers.add(() -> {});

        // 2: DISCORD -> send discord link to chat
        TabConfig.LinkItem discordLink = cfg.findLink("discord");
        String discLabel = (discordLink != null && !discordLink.label().isBlank() ? discordLink.label() : "Discord").toUpperCase(Locale.ROOT);
        buttons.add(new BedrockBridge.FormButtonSpec(discLabel, "textures/ui/celestiahub/btn_nav_sm"));
        handlers.add(() -> actions.sendLinkToChat(player, discordLink, true));

        // 3..5: 3 realm highlight chips -> open showcase pre-selected on that realm
        for (int i = 0; i < 3; i++) {
            final int idx = Math.min(i, Math.max(0, top3.size() - 1));
            String lbl = i < top3.size() ? top3.get(i).name().toUpperCase(Locale.ROOT) : "REALM";
            buttons.add(new BedrockBridge.FormButtonSpec(lbl, "textures/ui/celestiahub/chip_welcome_" + i));
            handlers.add(() -> openGames(player, idx));
        }

        String title = cfg.bedrockWelcomeTitleTag() + cfg.title();
        return bridge.sendSimpleForm(player, title, "WELCOME TO CELESTIA NATION HUB", buttons, idx -> {
            if (idx >= 0 && idx < handlers.size()) {
                handlers.get(idx).run();
            }
        });
    }

    public boolean openGames(Player player) {
        return openGames(player, 0);
    }

    public boolean openGames(Player player, int activeIndex) {
        HubConfig cfg = plugin.hubConfig();
        List<GameCard> cards = cfg.enabledGames();
        if (cards.isEmpty()) {
            return false;
        }
        List<GameCard> top3 = cards.size() > 3 ? cards.subList(0, 3) : cards;
        int safeIdx = Math.max(0, Math.min(activeIndex, top3.size() - 1));

        List<BedrockBridge.FormButtonSpec> buttons = new ArrayList<>();
        List<Runnable> handlers = new ArrayList<>();

        // 0..2 wide landscape mode cards
        for (int i = 0; i < top3.size(); i++) {
            final int idx = i;
            GameCard card = top3.get(i);
            String key = artKey(card.id());
            String tex = "textures/ui/celestiahub/card_" + key + (i == safeIdx ? "_active" : "");
            StatusBadge cardBadge = plugin.statusTracker().resolveBadge(card);
            buttons.add(new BedrockBridge.FormButtonSpec(cardBadge.bedrockTag() + card.name().toUpperCase(Locale.ROOT), tex));
            handlers.add(() -> {
                if (idx == safeIdx) {
                    actions.executeGameAction(player, card, true);
                } else {
                    openGames(player, idx);
                }
            });
        }
        while (buttons.size() < 3) {
            buttons.add(new BedrockBridge.FormButtonSpec("", "textures/ui/celestiahub/card_survival"));
            handlers.add(() -> openGames(player, 0));
        }

        // 3 top-right WARDROBE nav pill (wired to UltraCosmetics /uc menu)
        buttons.add(new BedrockBridge.FormButtonSpec(
                cfg.infoTab().label().toUpperCase(Locale.ROOT),
                "textures/ui/celestiahub/btn_nav_pill"));
        handlers.add(() -> {
            if (!cfg.infoTab().command().isBlank()) {
                actions.executePlayerCommand(player, cfg.infoTab().command());
            } else {
                openInfo(player);
            }
        });

        // 4 top-right PARKOUR nav pill (wired to ajParkour /ajparkour start)
        buttons.add(new BedrockBridge.FormButtonSpec(
                cfg.parkourTab().label().toUpperCase(Locale.ROOT),
                "textures/ui/celestiahub/btn_nav_md"));
        handlers.add(() -> {
            if (!cfg.parkourTab().command().isBlank()) {
                actions.executePlayerCommand(player, cfg.parkourTab().command());
            } else {
                openGames(player, safeIdx);
            }
        });

        // 5 top-right STORE nav pill (sends store link to chat)
        TabConfig.LinkItem storeLink = cfg.findLink("store");
        String storeLabel = (storeLink != null && !storeLink.label().isBlank() ? storeLink.label() : "Store").toUpperCase(Locale.ROOT);
        buttons.add(new BedrockBridge.FormButtonSpec(storeLabel, "textures/ui/celestiahub/btn_nav_xs"));
        handlers.add(() -> actions.sendLinkToChat(player, storeLink, true));

        // 6 top-right DISCORD nav pill (sends discord link to chat)
        TabConfig.LinkItem discordLink = cfg.findLink("discord");
        String discordLabel = (discordLink != null && !discordLink.label().isBlank() ? discordLink.label() : "Discord").toUpperCase(Locale.ROOT);
        buttons.add(new BedrockBridge.FormButtonSpec(discordLabel, "textures/ui/celestiahub/btn_nav_sm"));
        handlers.add(() -> actions.sendLinkToChat(player, discordLink, true));

        // 7 active Hero Stage CTA — §s§o§o§n switches gold PLAY -> muted violet COMING SOON pill;
        //   §z§* tags toggle the dynamic top-right hero badge image in server_form.json
        GameCard active = top3.get(safeIdx);
        StatusBadge activeBadge = plugin.statusTracker().resolveBadge(active);
        boolean showPlayCta = plugin.statusTracker().shouldShowPlayCta(active);
        String eye = (active.features().isBlank() ? "REALM" : active.features()).toUpperCase(Locale.ROOT);
        String heroCopy = (showPlayCta ? "" : "§s§o§o§n")
                + activeBadge.bedrockTag()
                + "§e" + eye + "\n§6§l" + active.name().toUpperCase(Locale.ROOT)
                + "\n§f" + active.description().toUpperCase(Locale.ROOT);
        String heroTex = "textures/ui/celestiahub/hero_" + artKey(active.id());
        buttons.add(new BedrockBridge.FormButtonSpec(heroCopy, heroTex));
        handlers.add(() -> actions.executeGameAction(player, active, true));

        String title = cfg.bedrockGamesTitleTag() + cfg.title();
        // #form_text shows a bottom-right live count pill ONLY when Velocity reports a player count
        String content = plugin.statusTracker().formatBedrockLivePill(active);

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
            content.append(plugin.placeholders().apply(player, info.lines().get(i)).toUpperCase(Locale.ROOT));
        }

        List<BedrockBridge.FormButtonSpec> buttons = new ArrayList<>();
        List<Runnable> handlers = new ArrayList<>();
        buttons.add(new BedrockBridge.FormButtonSpec("§lBACK TO SHOWCASE", "textures/ui/celestiahub/btn_cta_gold"));
        handlers.add(() -> openGames(player, 0));

        String title = cfg.bedrockSubTitleTag() + info.title().toUpperCase(Locale.ROOT);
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
            String text = "§l" + item.label().toUpperCase(Locale.ROOT)
                    + (item.description().isBlank() ? "" : "\n§7" + item.description().toUpperCase(Locale.ROOT))
                    + (configured ? "" : "\n§8(NOT CONFIGURED)");
            buttons.add(new BedrockBridge.FormButtonSpec(text, links.bedrockIcon()));
            handlers.add(() -> actions.sendLinkToChat(player, item, true));
        }
        buttons.add(new BedrockBridge.FormButtonSpec("§lBACK TO SHOWCASE", "textures/ui/celestiahub/btn_cta_gold"));
        handlers.add(() -> openGames(player, 0));

        String title = cfg.bedrockSubTitleTag() + links.title().toUpperCase(Locale.ROOT);
        return bridge.sendSimpleForm(player, title, "SELECT A LINK TO COPY FROM CHAT.", buttons, idx -> {
            if (idx >= 0 && idx < handlers.size()) {
                handlers.get(idx).run();
            }
        });
    }

    private static String artKey(String id) {
        return switch (id.toLowerCase(Locale.ROOT)) {
            case "survival", "skyblock", "kitpvp" -> id.toLowerCase(Locale.ROOT);
            default -> "survival";
        };
    }
}
