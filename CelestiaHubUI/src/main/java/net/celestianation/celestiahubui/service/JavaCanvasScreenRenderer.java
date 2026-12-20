package net.celestianation.celestiahubui.service;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.celestianation.celestiahubui.CelestiaHubUIPlugin;
import net.celestianation.celestiahubui.config.GameCard;
import net.celestianation.celestiahubui.config.HubConfig;
import net.celestianation.celestiahubui.config.StatusBadge;
import net.celestianation.celestiahubui.config.TabConfig;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

/**
 * Full-screen 2D on-screen Showcase renderer for Java Edition (1.21.7 - 1.21.11).
 *
 * Uses the exact same Paper Dialog plainMessage bitmap-canvas technique proven in CelestiaUI:
 *   - Appears FLAT on the player's screen (blurred world background + mouse cursor,
 *     NOT floating 3D in the world!).
 *   - Zero gray vanilla menu/card buttons: renders the exact baked 2x PNG Showcase sprites
 *     via isolated celestiahub:canvas + celestiahub:space fonts (zero assets/minecraft/ overrides
 *     and zero codepoint overlap with celestiaearth:*).
 *   - Invisible hitbox glyphs handle clicks on all 9 buttons (WARDROBE, PARKOUR, STORE, DISCORD,
 *     X, PLAY CTA, SURVIVAL, SKYBLOCK, KITPVP) with native hover tooltips.
 */
@SuppressWarnings("UnstableApiUsage")
public final class JavaCanvasScreenRenderer {
    public static final int CANVAS_W = 440;
    public static final int CANVAS_H = 248;
    private static final int BODY_W = 458; // FocusableTextWidget width (inner wrap width 450, padding 4)
    private static final int OFF_X = 5;    // centers 440px inner layout cleanly inside 450px line width
    private static final int LAST_ROW = 27; // 1 mask line + 28 rows = 29 lines -> widget_h = 269px
    private static final int EXIT_WIDTH = 104;

    private static final Key FONT_SPACE = Key.key("celestiahub", "space");
    private static final Key FONT_CANVAS = Key.key("celestiahub", "canvas");
    private static final Key FONT_UI = Key.key("celestiahub", "ui");

    private static final TextColor COL_GOLD_HI = TextColor.color(0xFFE280);
    private static final TextColor COL_TEXT = TextColor.color(0xF5F7FB);
    private static final TextColor COL_MUTED = TextColor.color(0xB0BACC);
    private static final TextColor COL_SUBTLE = TextColor.color(0x768298);
    private static final TextColor COL_EM = TextColor.color(0x66BD4B);
    private static final TextColor COL_PERI = TextColor.color(0x7AA7FF);

    private static final ClickCallback.Options SINGLE_USE = ClickCallback.Options.builder()
            .uses(1)
            .lifetime(Duration.ofMinutes(15))
            .build();

    // Isolated PUA glyph map (U+E800..E8FF — completely outside celestiaearth U+E000..E3FF)
    private static final char CP_MASK = '\uE800';             // 460x270 single-glyph flush frame + outline mask (line 0 alone!)
    private static final char CP_WORDMARK = '\uE870';         // 104x17 logical @ 2x

    private static final char CP_BTN_WARDROBE = '\uE820';     // 68x19
    private static final char CP_BTN_PARKOUR = '\uE821';      // 60x19
    private static final char CP_BTN_STORE = '\uE822';        // 46x19
    private static final char CP_BTN_DISCORD = '\uE823';      // 58x19
    private static final char CP_BTN_CLOSE = '\uE824';        // 19x19
    private static final char CP_BTN_CTA = '\uE825';          // 112x24 gold PLAY
    private static final char CP_BTN_CTA_SOON = '\uE826';     // 112x24 violet COMING SOON

    private static final int CP_HERO_BASE = 0xE830;           // + modeIdx*4 + col (4x1 tiles of 101x116)
    private static final int CP_CARD_DEF_BASE = 0xE840;       // + modeIdx*2 + col (2x1 tiles of 65x64)
    private static final int CP_CARD_ACT_BASE = 0xE846;       // + modeIdx*2 + col (2x1 tiles of 65x64)
    private static final char CP_HINT_BASE = '\uE850';        // 4x1 tiles of 101x12
    private static final int CP_BADGE_HERO_BASE = 0xE8A0;     // + StatusBadge.spriteIndex() (56x9 logical @ 2x)
    private static final int CP_BADGE_CARD_BASE = 0xE8B0;     // + StatusBadge.spriteIndex() (34x9 logical @ 2x)

    // Dedicated Welcome Join screen PUA glyphs (U+E884..E897)
    private static final int CP_WELCOME_HERO_BASE = 0xE890;   // 4x2 tiles of 101x74 (202x148 @ 2x <= 256!)
    private static final char CP_WELCOME_CTA = '\uE884';      // 112x24 CHOOSE REALM
    private static final char CP_WELCOME_EXPLORE = '\uE885';  // 98x24 EXPLORE HUB
    private static final int CP_WELCOME_CHIP_BASE = 0xE886;   // 3 chips x 2 tiles (65x30 each)
    private static final int CP_WELCOME_HINT_BASE = 0xE88C;   // 4x1 tiles of 101x12

    // Invisible hitbox glyphs (height 9, ascent 7)
    private static final char CP_HIT_130 = '\uE860';
    private static final char CP_HIT_112 = '\uE861';
    private static final char CP_HIT_68 = '\uE862';
    private static final char CP_HIT_60 = '\uE863';
    private static final char CP_HIT_58 = '\uE864';
    private static final char CP_HIT_46 = '\uE865';
    private static final char CP_HIT_19 = '\uE866';
    private static final char CP_HIT_98 = '\uE867';

    private final CelestiaHubUIPlugin plugin;
    private final ActionDispatcher actions;

    public JavaCanvasScreenRenderer(CelestiaHubUIPlugin plugin, ActionDispatcher actions) {
        this.plugin = plugin;
        this.actions = actions;
    }

    public void open(Player player, HubTab tab, boolean useCustomPack) {
        open(player, tab, 0, useCustomPack);
    }

    public void open(Player player, HubTab tab, int selectedIndex, boolean useCustomPack) {
        HubConfig cfg = plugin.hubConfig();
        if (!useCustomPack) {
            openPlainDialogFallback(player, tab, selectedIndex, cfg);
            return;
        }
        switch (tab) {
            case WELCOME -> openWelcomeDialog(player, cfg);
            case INFO -> openInfoDialog(player, cfg);
            case LINKS -> openLinksDialog(player, cfg);
            case GAMES -> openShowcaseDialog(player, selectedIndex, cfg);
        }
    }

    private void openWelcomeDialog(Player player, HubConfig cfg) {
        List<GameCard> cards = modeCards(cfg);
        CanvasBuilder b = new CanvasBuilder();

        // 1. Wordmark (104x17 at x=18, y=6)
        b.sprite(CP_WORDMARK, 105, OFF_X + 18, null, null);

        // 2. Top-right DISCORD pill + close [x] (y=6..25 -> hit rows 1..2)
        TabConfig.LinkItem discordLink = cfg.findLink("discord");
        ClickEvent discClick = linkClick(player, discordLink);
        HoverEvent<Component> discTip = tooltip("DISCORD",
                discordLink != null && HubConfig.isSafeHttpUrl(discordLink.url()) ? "Join Celestia Discord" : "Link URL not configured yet");
        b.button(CP_BTN_DISCORD, 59, OFF_X + 341, 0, 2, CP_HIT_58, discClick, discTip);
        b.button(CP_BTN_CLOSE, 20, OFF_X + 403, 0, 2, CP_HIT_19, closeClick(), tooltip("CLOSE", "ESC"));

        // 3. Welcome Hero Stage banner (404x148 at x=18, y=30 -> 4x2 tiles of 101x74, <=256x256 PNG!)
        for (int r = 0; r < 2; r++) {
            for (int c = 0; c < 4; c++) {
                b.sprite((char) (CP_WELCOME_HERO_BASE + r * 4 + c), 102, OFF_X + 18 + c * 101, null, null);
            }
        }

        // 4. CHOOSE REALM (112x24 at x=38, y=132 -> hit rows 15..17) + EXPLORE HUB (98x24 at x=157, y=132)
        ClickEvent chooseRealm = switchClick(() -> {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.45f, 1.18f);
            openShowcaseDialog(player, 0, cfg);
        });
        b.button(CP_WELCOME_CTA, 113, OFF_X + 38, 15, 17, CP_HIT_112, chooseRealm,
                tooltip("CHOOSE REALM", "Open the 3-realm selector"));
        b.button(CP_WELCOME_EXPLORE, 99, OFF_X + 157, 15, 17, CP_HIT_98, closeClick(),
                tooltip("EXPLORE HUB", "Close and roam the Hub"));

        // 5. 3 compact realm highlight chips (130x30 each, 7px gap at y=186..216 -> hit rows 21..23)
        for (int i = 0; i < Math.min(3, cards.size()); i++) {
            final int idx = i;
            GameCard card = cards.get(i);
            int tx = OFF_X + 18 + i * (130 + 7);
            int base = CP_WELCOME_CHIP_BASE + i * 2;
            ClickEvent openRealm = switchClick(() -> {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.30f, 1.35f);
                openShowcaseDialog(player, idx, cfg);
            });
            HoverEvent<Component> tip = statusTooltip(card, "Click to preview realm");
            b.sprite((char) base, 66, tx, openRealm, tip);
            b.sprite((char) (base + 1), 66, tx + 65, openRealm, tip);
            for (int hr = 21; hr <= 23; hr++) {
                b.hitRow(hr, tx, CP_HIT_130, 131, openRealm, tip);
            }
        }

        // 6. Bottom hint strip (404x12 at x=18, y=224 -> 4x1 tiles of 101x12)
        for (int c = 0; c < 4; c++) {
            b.sprite((char) (CP_WELCOME_HINT_BASE + c), 102, OFF_X + 18 + c * 101, null, null);
        }

        showDialog(player, cfg.title(), b.build(449, LAST_ROW, CP_MASK), BODY_W);
    }

    private void openShowcaseDialog(Player player, int selectedIndex, HubConfig cfg) {
        List<GameCard> cards = modeCards(cfg);
        if (cards.isEmpty()) {
            return;
        }
        int safeIdx = Math.max(0, Math.min(selectedIndex, cards.size() - 1));
        GameCard active = cards.get(safeIdx);

        CanvasBuilder b = new CanvasBuilder();

        // 1. Frame backdrop (panel_frame_460x270) is drawn ALONE on line 0 via CP_MASK —
        //    ZERO negative X, ZERO wrapping, ALL r=0 content stays strictly inside [23..428] (< 450)!

        // 2. Golden CELESTIA wordmark (104x17 at x=18, y=6)
        b.sprite(CP_WORDMARK, 105, OFF_X + 18, null, null);

        // 3. Top-right header pills + close [x] (y=6..25 -> hit rows 0..2)
        ClickEvent wardClick = cfg.infoTab().command().isBlank()
                ? switchClick(() -> open(player, HubTab.INFO, safeIdx, true))
                : closeAndRunClick(() -> actions.executePlayerCommand(player, cfg.infoTab().command()));
        HoverEvent<Component> wardTip = tooltip(cfg.infoTab().label().toUpperCase(Locale.ROOT),
                cfg.infoTab().command().isBlank() ? "Open info menu" : "/" + cfg.infoTab().command());
        b.button(CP_BTN_WARDROBE, 69, OFF_X + 155, 0, 2, CP_HIT_68, wardClick, wardTip);

        ClickEvent parkClick = cfg.parkourTab().command().isBlank()
                ? switchClick(() -> open(player, HubTab.GAMES, safeIdx, true))
                : closeAndRunClick(() -> actions.executePlayerCommand(player, cfg.parkourTab().command()));
        HoverEvent<Component> parkTip = tooltip(cfg.parkourTab().label().toUpperCase(Locale.ROOT),
                cfg.parkourTab().command().isBlank() ? "Parkour" : "/" + cfg.parkourTab().command());
        b.button(CP_BTN_PARKOUR, 61, OFF_X + 227, 0, 2, CP_HIT_60, parkClick, parkTip);

        TabConfig.LinkItem storeLink = cfg.findLink("store");
        ClickEvent storeClick = linkClick(player, storeLink);
        HoverEvent<Component> storeTip = tooltip("STORE",
                storeLink != null && HubConfig.isSafeHttpUrl(storeLink.url()) ? "Open server store" : "Link URL not configured yet");
        b.button(CP_BTN_STORE, 47, OFF_X + 291, 0, 2, CP_HIT_46, storeClick, storeTip);

        TabConfig.LinkItem discordLink = cfg.findLink("discord");
        ClickEvent discClick = linkClick(player, discordLink);
        HoverEvent<Component> discTip = tooltip("DISCORD",
                discordLink != null && HubConfig.isSafeHttpUrl(discordLink.url()) ? "Join Celestia Discord" : "Link URL not configured yet");
        b.button(CP_BTN_DISCORD, 59, OFF_X + 341, 0, 2, CP_HIT_58, discClick, discTip);

        b.button(CP_BTN_CLOSE, 20, OFF_X + 403, 0, 2, CP_HIT_19,
                closeClick(), tooltip("CLOSE", "ESC"));

        // 4. Active Hero Stage banner (404x116 at x=18, y=36 -> 4x1 tiles of 101x116)
        int activeArtIdx = modeIndex(active.id());
        for (int c = 0; c < 4; c++) {
            b.sprite((char) (CP_HERO_BASE + activeArtIdx * 4 + c), 102, OFF_X + 18 + c * 101, null, null);
        }
        // 4b. Dynamic Hero status badge overlay (right-aligned 56x9 at top-right of hero)
        StatusBadge activeBadge = plugin.statusTracker().resolveBadge(active);
        if (activeBadge.spriteIndex() >= 0) {
            b.sprite((char) (CP_BADGE_HERO_BASE + activeBadge.spriteIndex()), 57, OFF_X + 354, null, null);
        }

        // 5. CTA button (112x24 at x=35, y=115 -> hit rows 12..15): gold PLAY or muted violet COMING SOON
        boolean activeLive = plugin.statusTracker().isLiveRealm(active);
        boolean showPlayCta = plugin.statusTracker().shouldShowPlayCta(active);
        ClickEvent launchActive = closeAndRunClick(() -> {
            if (showPlayCta) {
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.45f, 1.18f);
            } else {
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.35f, 0.72f);
            }
            actions.executeGameAction(player, active, false);
        });
        HoverEvent<Component> playTip = statusTooltip(active, actionHint(active, activeBadge, showPlayCta, activeLive, true));
        b.button(showPlayCta ? CP_BTN_CTA : CP_BTN_CTA_SOON, 113, OFF_X + 35, 12, 15, CP_HIT_112, launchActive, playTip);

        // 6. 3 wide mode cards (130x64 each, 7px gap at y=160..224 -> hit rows 17..24)
        for (int i = 0; i < cards.size(); i++) {
            final int idx = i;
            GameCard card = cards.get(i);
            boolean cardLive = plugin.statusTracker().isLiveRealm(card);
            StatusBadge cardBadge = plugin.statusTracker().resolveBadge(card);
            boolean cardPlayCta = plugin.statusTracker().shouldShowPlayCta(card);
            int artIdx = modeIndex(card.id());
            boolean isAct = (i == safeIdx);
            int tx = OFF_X + 18 + i * (130 + 7);
            int base = (isAct ? CP_CARD_ACT_BASE : CP_CARD_DEF_BASE) + artIdx * 2;
            ClickEvent cardClick = isAct
                    ? closeAndRunClick(() -> {
                        if (cardPlayCta) {
                            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.45f, 1.18f);
                        } else {
                            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.35f, 0.72f);
                        }
                        actions.executeGameAction(player, card, false);
                    })
                    : switchClick(() -> {
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.25f, 1.45f);
                        openShowcaseDialog(player, idx, cfg);
                    });
            HoverEvent<Component> cardTip = statusTooltip(
                    card,
                    actionHint(card, cardBadge, cardPlayCta, cardLive, isAct)
            );
            b.sprite((char) base, 66, tx, cardClick, cardTip);
            b.sprite((char) (base + 1), 66, tx + 65, cardClick, cardTip);
            if (cardBadge.spriteIndex() >= 0) {
                b.sprite((char) (CP_BADGE_CARD_BASE + cardBadge.spriteIndex()), 35, tx + 89, cardClick, cardTip);
            }
            for (int hr = 17; hr <= 24; hr++) {
                b.hitRow(hr, tx, CP_HIT_130, 131, cardClick, cardTip);
            }
        }

        // 7. Bottom control hint strip (404x12 at x=18, y=226 -> 4x1 tiles of 101x12)
        for (int c = 0; c < 4; c++) {
            b.sprite((char) (CP_HINT_BASE + c), 102, OFF_X + 18 + c * 101, null, null);
        }

        showDialog(player, cfg.title() + plugin.statusTracker().formatHeaderSuffix(active), b.build(449, LAST_ROW, CP_MASK), BODY_W);
    }

    private void openInfoDialog(Player player, HubConfig cfg) {
        TabConfig.InfoTab info = cfg.infoTab();
        Component body = Component.text(info.title().toUpperCase(Locale.ROOT), COL_GOLD_HI)
                .font(FONT_UI).append(Component.newline()).append(Component.newline());
        for (String line : info.lines()) {
            body = body.append(Component.text(plugin.placeholders().apply(player, line), COL_TEXT))
                    .append(Component.newline());
        }
        ActionButton back = ActionButton.builder(Component.text("Back", COL_TEXT))
                .width(120)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTaskLater(plugin, () -> openShowcaseDialog(p, 0, cfg), 1L);
                    }
                }, SINGLE_USE))
                .build();
        final Component infoBody = body;
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(info.title(), COL_GOLD_HI))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(infoBody, 340)))
                        .build())
                .type(DialogType.notice(back))));
    }

    private void openLinksDialog(Player player, HubConfig cfg) {
        TabConfig.LinksTab links = cfg.linksTab();
        Component body = Component.text(links.title().toUpperCase(Locale.ROOT), COL_GOLD_HI)
                .font(FONT_UI).append(Component.newline()).append(Component.newline());
        for (TabConfig.LinkItem item : links.items()) {
            if (HubConfig.isSafeHttpUrl(item.url())) {
                body = body.append(Component.text("• " + item.label() + ": ", COL_TEXT))
                        .append(Component.text(item.url(), COL_PERI, TextDecoration.UNDERLINED)
                                .clickEvent(ClickEvent.openUrl(item.url().trim())))
                        .append(Component.newline());
            } else {
                body = body.append(Component.text("• " + item.label() + " (not configured)", COL_SUBTLE))
                        .append(Component.newline());
            }
        }
        ActionButton back = ActionButton.builder(Component.text("Back", COL_TEXT))
                .width(120)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTaskLater(plugin, () -> openShowcaseDialog(p, 0, cfg), 1L);
                    }
                }, SINGLE_USE))
                .build();
        final Component linksBody = body;
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(links.title(), COL_GOLD_HI))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(linksBody, 340)))
                        .build())
                .type(DialogType.notice(back))));
    }

    private void openPlainDialogFallback(Player player, HubTab tab, int selectedIndex, HubConfig cfg) {
        if (tab == HubTab.WELCOME) {
            Component welcomeBody = Component.text("WELCOME TO " + cfg.title(), COL_GOLD_HI, TextDecoration.BOLD)
                    .append(Component.newline())
                    .append(Component.text("Your next adventure starts here. Pick a realm or explore the Hub.", COL_MUTED));
            ActionButton chooseBtn = ActionButton.builder(Component.text("Choose Realm", COL_GOLD_HI))
                    .width(140)
                    .action(DialogAction.customClick((view, audience) -> {
                        if (audience instanceof Player p) {
                            Bukkit.getScheduler().runTaskLater(plugin,
                                    () -> openPlainDialogFallback(p, HubTab.GAMES, 0, cfg), 1L);
                        }
                    }, SINGLE_USE))
                    .build();
            ActionButton exploreBtn = ActionButton.builder(Component.text("Explore Hub", COL_TEXT))
                    .width(120)
                    .action(DialogAction.customClick((view, audience) -> audience.closeDialog(), SINGLE_USE))
                    .build();
            player.showDialog(Dialog.create(factory -> factory.empty()
                    .base(DialogBase.builder(Component.text(cfg.title(), COL_GOLD_HI))
                            .canCloseWithEscape(true)
                            .pause(false)
                            .afterAction(DialogBase.DialogAfterAction.NONE)
                            .body(List.of(DialogBody.plainMessage(welcomeBody, 360)))
                            .build())
                    .type(DialogType.multiAction(List.of(chooseBtn)).columns(1).exitAction(exploreBtn).build())));
            return;
        }
        if (tab == HubTab.INFO) {
            openInfoDialog(player, cfg);
            return;
        }
        if (tab == HubTab.LINKS) {
            openLinksDialog(player, cfg);
            return;
        }
        List<GameCard> cards = modeCards(cfg);
        if (cards.isEmpty()) {
            return;
        }
        int online = Bukkit.getOnlinePlayers().size();
        Component header = Component.text(cfg.title(), COL_GOLD_HI, TextDecoration.BOLD)
                .append(Component.text(" · " + online + " online (resource pack not loaded)", COL_SUBTLE));
        List<ActionButton> buttons = cards.stream()
                .map(card -> {
                    StatusBadge badge = plugin.statusTracker().resolveBadge(card);
                    String statusPlain = plugin.statusTracker().formatStatusPlain(card);
                    Component label = Component.text(card.name(), COL_TEXT);
                    if (!statusPlain.isEmpty()) {
                        label = label.append(Component.text(" · " + statusPlain, badge.color()));
                    }
                    return ActionButton.builder(label)
                            .tooltip(Component.text(card.description().replace("\n", " "), COL_MUTED))
                            .width(160)
                            .action(DialogAction.customClick((view, audience) -> {
                                audience.closeDialog();
                                if (audience instanceof Player p) {
                                    Bukkit.getScheduler().runTaskLater(plugin,
                                            () -> actions.executeGameAction(p, card, false), 1L);
                                }
                            }, SINGLE_USE))
                            .build();
                })
                .toList();
        ActionButton exit = ActionButton.builder(Component.text(cfg.closeButtonLabel(), COL_MUTED))
                .width(EXIT_WIDTH)
                .action(DialogAction.customClick((view, audience) -> audience.closeDialog(), SINGLE_USE))
                .build();
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(cfg.title(), COL_GOLD_HI))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(header, 360)))
                        .build())
                .type(DialogType.multiAction(buttons).columns(3).exitAction(exit).build())));
    }

    public void openLegacyChatFallback(Player player, HubTab activeTab) {
        HubConfig cfg = plugin.hubConfig();
        int online = Bukkit.getOnlinePlayers().size();
        player.sendMessage(Component.empty()
                .append(Component.text(cfg.title(), COL_GOLD_HI, TextDecoration.BOLD))
                .append(Component.text(" · " + online + " online", COL_SUBTLE)));

        if (activeTab == HubTab.INFO && cfg.infoTab().enabled()) {
            for (String line : cfg.infoTab().lines()) {
                player.sendMessage(Component.text(" - " + plugin.placeholders().apply(player, line), COL_TEXT));
            }
        } else if (activeTab == HubTab.LINKS && cfg.linksTab().enabled()) {
            for (TabConfig.LinkItem item : cfg.linksTab().items()) {
                if (HubConfig.isSafeHttpUrl(item.url())) {
                    player.sendMessage(Component.empty()
                            .append(Component.text(item.label(), COL_PERI, TextDecoration.UNDERLINED)
                                    .clickEvent(ClickEvent.openUrl(item.url().trim()))
                                    .hoverEvent(HoverEvent.showText(Component.text(item.url().trim(), COL_SUBTLE))))
                            .append(Component.text(" · " + item.description(), COL_SUBTLE)));
                } else {
                    player.sendMessage(Component.text(item.label() + " (not configured)", COL_SUBTLE));
                }
            }
        } else {
            for (GameCard card : modeCards(cfg)) {
                player.sendMessage(Component.empty()
                        .append(Component.text("[PLAY]", COL_EM, TextDecoration.BOLD)
                                .clickEvent(ClickEvent.runCommand("/chub play " + card.id()))
                                .hoverEvent(HoverEvent.showText(Component.text(card.description().replace("\n", " "), COL_SUBTLE))))
                        .append(Component.text(" " + card.name() + " · ", COL_TEXT))
                        .append(Component.text(card.description().replace("\n", " "), COL_SUBTLE)));
            }
        }
    }

    public void close(Player player) {
        if (player != null && player.isOnline()) {
            player.closeDialog();
        }
    }

    private void showDialog(Player viewer, String titleText, Component canvas, int bodyWidth) {
        ActionButton exit = ActionButton.builder(Component.text("Tutup", COL_MUTED))
                .width(EXIT_WIDTH)
                .action(DialogAction.customClick((view, audience) -> audience.closeDialog(), SINGLE_USE))
                .build();
        Component titleComp = Component.text(titleText, COL_SUBTLE);
        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(titleComp)
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(canvas, bodyWidth)))
                        .build())
                .type(DialogType.notice(exit)));
        viewer.showDialog(dialog);
    }

    private ClickEvent linkClick(Player player, TabConfig.LinkItem item) {
        if (item != null && HubConfig.isSafeHttpUrl(item.url())) {
            return ClickEvent.openUrl(item.url().trim());
        }
        return closeAndRunClick(() -> actions.sendLinkToChat(player, item, false));
    }

    private ClickEvent switchClick(Runnable task) {
        return ClickEvent.callback(audience -> {
            if (audience instanceof Player p) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (p.isOnline()) {
                        task.run();
                    }
                }, 1L);
            }
        }, SINGLE_USE);
    }

    private ClickEvent closeClick() {
        return ClickEvent.callback(audience -> audience.closeDialog(), SINGLE_USE);
    }

    private ClickEvent closeAndRunClick(Runnable task) {
        return ClickEvent.callback(audience -> {
            audience.closeDialog();
            if (audience instanceof Player p) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (p.isOnline()) {
                        task.run();
                    }
                }, 2L);
            }
        }, SINGLE_USE);
    }

    private static HoverEvent<Component> tooltip(String title, String sub) {
        return HoverEvent.showText(Component.text(title, COL_GOLD_HI, TextDecoration.BOLD)
                .append(Component.newline())
                .append(Component.text(sub, COL_MUTED)));
    }

    private static String actionHint(GameCard card, StatusBadge badge, boolean showPlayCta, boolean isLive, boolean isSelected) {
        if (!isSelected) {
            return "Click to preview";
        }
        if (badge == StatusBadge.MAINTENANCE) {
            return "Under maintenance (admin can bypass)";
        }
        if (badge == StatusBadge.OFFLINE) {
            return "Currently offline (admin can bypass)";
        }
        if (showPlayCta) {
            return "Click to enter realm";
        }
        return isLive ? "Status: " + badge.heroLabel() : "Not released yet";
    }

    private HoverEvent<Component> statusTooltip(GameCard card, String actionHint) {
        Component statusComp = plugin.statusTracker().formatStatusJava(card);
        Component body = Component.text(card.name().toUpperCase(Locale.ROOT), COL_GOLD_HI, TextDecoration.BOLD);
        if (!statusComp.equals(Component.empty())) {
            body = body.append(Component.newline()).append(statusComp);
        }
        return HoverEvent.showText(body.append(Component.newline()).append(Component.text(actionHint, COL_MUTED)));
    }

    private static List<GameCard> modeCards(HubConfig cfg) {
        List<GameCard> all = cfg.enabledGames();
        return all.size() > 3 ? all.subList(0, 3) : all;
    }

    private static int modeIndex(String id) {
        return switch (id.toLowerCase(Locale.ROOT)) {
            case "skyblock" -> 1;
            case "kitpvp" -> 2;
            default -> 0;
        };
    }

    // -------------------------------------------------------------------------
    // Minimal negative-space + layered bitmap-font canvas builder
    // -------------------------------------------------------------------------

    private static final class CanvasBuilder {
        private final TreeMap<Integer, Line> lines = new TreeMap<>();

        CanvasBuilder() {
            lines.put(0, new Line());
        }

        private Line line(int row) {
            return lines.computeIfAbsent(row, ignored -> new Line());
        }

        void sprite(char cp, int advance, int x, ClickEvent click, HoverEvent<Component> hover) {
            line(0).addSprite(cp, advance, x, click, hover);
        }

        void hitRow(int row, int x, char hitCp, int advance, ClickEvent click, HoverEvent<Component> hover) {
            if (click != null || hover != null) {
                line(row).addSprite(hitCp, advance, x, click, hover);
            }
        }

        void button(char cp, int advance, int x, int rowStart, int rowEnd,
                    char hitCp, ClickEvent click, HoverEvent<Component> hover) {
            sprite(cp, advance, x, click, hover);
            // Row 0 sprite already carries click + hover; skip duplicate hitbox on line 0
            for (int r = Math.max(1, rowStart); r <= rowEnd; r++) {
                hitRow(r, x, hitCp, advance, click, hover);
            }
        }

        Component build(int targetWidth, int lastRow, char maskCp) {
            int maxW = targetWidth;
            for (Line ln : lines.values()) {
                if (ln.used && ln.maxCursor > maxW) {
                    maxW = ln.maxCursor;
                }
            }
            TextComponent.Builder root = Component.text()
                    .color(NamedTextColor.WHITE)
                    .shadowColor(ShadowColor.none())
                    .decoration(TextDecoration.BOLD, false)
                    .decoration(TextDecoration.ITALIC, false);

            // Line 0 opaque #0A0D14 backdrop mask hides FocusableTextWidget's faint white outline
            root.append(Component.text(String.valueOf(maskCp))
                    .font(FONT_CANVAS)
                    .color(NamedTextColor.WHITE)
                    .shadowColor(ShadowColor.none())
                    .decoration(TextDecoration.BOLD, false)
                    .decoration(TextDecoration.ITALIC, false));
            root.append(Component.newline());

            for (int r = 0; r <= lastRow; r++) {
                if (r > 0) {
                    root.append(Component.newline());
                }
                Line ln = lines.get(r);
                if (ln != null && ln.used) {
                    ln.moveTo(maxW);
                    root.append(ln.buf.build());
                }
            }
            return root.build();
        }
    }

    private static String encodeSpace(int dx) {
        if (dx == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int rem = Math.abs(dx);
        char base = dx > 0 ? '\uE900' : '\uE910';
        for (int bit = 10; bit >= 0; bit--) {
            int step = 1 << bit;
            while (rem >= step) {
                sb.append((char) (base + bit));
                rem -= step;
            }
        }
        return sb.toString();
    }

    private static final class Line {
        final TextComponent.Builder buf = Component.text();
        boolean used;
        int cursor;
        int maxCursor;

        void moveTo(int x) {
            int dx = x - cursor;
            if (dx == 0) {
                return;
            }
            buf.append(Component.text(encodeSpace(dx))
                    .font(FONT_SPACE)
                    .decoration(TextDecoration.BOLD, false)
                    .decoration(TextDecoration.ITALIC, false));
            cursor = x;
            if (cursor > maxCursor) {
                maxCursor = cursor;
            }
        }

        void addSprite(char cp, int advance, int x, ClickEvent click, HoverEvent<Component> hover) {
            used = true;
            moveTo(x);
            TextComponent.Builder c = Component.text()
                    .content(String.valueOf(cp))
                    .font(FONT_CANVAS)
                    .color(NamedTextColor.WHITE)
                    .shadowColor(ShadowColor.none())
                    .decoration(TextDecoration.BOLD, false)
                    .decoration(TextDecoration.ITALIC, false);
            if (click != null) {
                c.clickEvent(click);
            }
            if (hover != null) {
                c.hoverEvent(hover);
            }
            buf.append(c.build());
            cursor += advance;
            if (cursor > maxCursor) {
                maxCursor = cursor;
            }
        }
    }
}
