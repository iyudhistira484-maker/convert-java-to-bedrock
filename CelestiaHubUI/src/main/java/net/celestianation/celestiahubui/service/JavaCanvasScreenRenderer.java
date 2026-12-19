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
    private static final int BODY_W = 458; // CANVAS_W + 18 -> exact width of mask_458x264
    private static final int OFF_X = 9;    // centers 440px frame symmetrically inside 458px mask
    private static final int LINE_HEIGHT = 9;
    private static final int LAST_ROW = 27; // 28 rows * 9px = 252px (+ mask line 0 = 261px inside 264px mask)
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
    private static final char CP_MASK = '\uE800';             // 458x264 opaque #0A0D14 backdrop
    private static final char CP_PANEL_BASE = '\uE810';       // 4x2 tiles (110x124 logical @ 2x)
    private static final char CP_WORDMARK = '\uE818';         // 104x17 logical @ 2x

    private static final char CP_BTN_WARDROBE = '\uE820';     // 68x19
    private static final char CP_BTN_PARKOUR = '\uE821';      // 60x19
    private static final char CP_BTN_STORE = '\uE822';        // 46x19
    private static final char CP_BTN_DISCORD = '\uE823';      // 58x19
    private static final char CP_BTN_CLOSE = '\uE824';        // 19x19
    private static final char CP_BTN_CTA = '\uE825';          // 112x24

    private static final int CP_HERO_BASE = 0xE830;           // + modeIdx*4 + col (4x1 tiles of 101x116)
    private static final int CP_CARD_DEF_BASE = 0xE840;       // + modeIdx*2 + col (2x1 tiles of 65x64)
    private static final int CP_CARD_ACT_BASE = 0xE846;       // + modeIdx*2 + col (2x1 tiles of 65x64)
    private static final char CP_HINT_BASE = '\uE850';        // 4x1 tiles of 101x12

    // Invisible hitbox glyphs (height 9, ascent 7)
    private static final char CP_HIT_130 = '\uE860';
    private static final char CP_HIT_112 = '\uE861';
    private static final char CP_HIT_68 = '\uE862';
    private static final char CP_HIT_60 = '\uE863';
    private static final char CP_HIT_58 = '\uE864';
    private static final char CP_HIT_46 = '\uE865';
    private static final char CP_HIT_19 = '\uE866';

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
            case INFO -> openInfoDialog(player, cfg);
            case LINKS -> openLinksDialog(player, cfg);
            case GAMES -> openShowcaseDialog(player, selectedIndex, cfg);
        }
    }

    private void openShowcaseDialog(Player player, int selectedIndex, HubConfig cfg) {
        List<GameCard> cards = modeCards(cfg);
        if (cards.isEmpty()) {
            return;
        }
        int safeIdx = Math.max(0, Math.min(selectedIndex, cards.size() - 1));
        GameCard active = cards.get(safeIdx);

        CanvasBuilder b = new CanvasBuilder();

        // 1. Matte obsidian frame (4x2 tiles of 110x124 logical @ 2x)
        for (int r = 0; r < 2; r++) {
            for (int c = 0; c < 4; c++) {
                b.sprite((char) (CP_PANEL_BASE + r * 4 + c), 111, OFF_X + c * 110, null, null);
            }
        }

        // 2. Golden CELESTIA wordmark (104x17 at x=18, y=12)
        b.sprite(CP_WORDMARK, 105, OFF_X + 18, null, null);

        // 3. Top-right header pills + close [x] (y=12..31 -> hit rows 1..3)
        ClickEvent wardClick = cfg.infoTab().command().isBlank()
                ? switchClick(() -> open(player, HubTab.INFO, safeIdx, true))
                : closeAndRunClick(() -> actions.executePlayerCommand(player, cfg.infoTab().command()));
        HoverEvent<Component> wardTip = tooltip(cfg.infoTab().label().toUpperCase(Locale.ROOT),
                cfg.infoTab().command().isBlank() ? "Open info menu" : "/" + cfg.infoTab().command());
        b.button(CP_BTN_WARDROBE, 69, OFF_X + 155, 1, 3, CP_HIT_68, wardClick, wardTip);

        ClickEvent parkClick = cfg.parkourTab().command().isBlank()
                ? switchClick(() -> open(player, HubTab.GAMES, safeIdx, true))
                : closeAndRunClick(() -> actions.executePlayerCommand(player, cfg.parkourTab().command()));
        HoverEvent<Component> parkTip = tooltip(cfg.parkourTab().label().toUpperCase(Locale.ROOT),
                cfg.parkourTab().command().isBlank() ? "Parkour" : "/" + cfg.parkourTab().command());
        b.button(CP_BTN_PARKOUR, 61, OFF_X + 227, 1, 3, CP_HIT_60, parkClick, parkTip);

        TabConfig.LinkItem storeLink = cfg.findLink("store");
        ClickEvent storeClick = linkClick(player, storeLink);
        HoverEvent<Component> storeTip = tooltip("STORE",
                storeLink != null && HubConfig.isSafeHttpUrl(storeLink.url()) ? "Open server store" : "Link URL not configured yet");
        b.button(CP_BTN_STORE, 47, OFF_X + 291, 1, 3, CP_HIT_46, storeClick, storeTip);

        TabConfig.LinkItem discordLink = cfg.findLink("discord");
        ClickEvent discClick = linkClick(player, discordLink);
        HoverEvent<Component> discTip = tooltip("DISCORD",
                discordLink != null && HubConfig.isSafeHttpUrl(discordLink.url()) ? "Join Celestia Discord" : "Link URL not configured yet");
        b.button(CP_BTN_DISCORD, 59, OFF_X + 341, 1, 3, CP_HIT_58, discClick, discTip);

        b.button(CP_BTN_CLOSE, 20, OFF_X + 403, 1, 3, CP_HIT_19,
                closeClick(), tooltip("CLOSE", "ESC"));

        // 4. Active Hero Stage banner (404x116 at x=18, y=42 -> 4x1 tiles of 101x116)
        int activeArtIdx = modeIndex(active.id());
        for (int c = 0; c < 4; c++) {
            b.sprite((char) (CP_HERO_BASE + activeArtIdx * 4 + c), 102, OFF_X + 18 + c * 101, null, null);
        }

        // 5. Golden PLAY CTA button (112x24 at x=35, y=121 -> hit rows 13..16)
        ClickEvent launchActive = closeAndRunClick(() -> {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.45f, 1.18f);
            actions.executeGameAction(player, active, false);
        });
        HoverEvent<Component> playTip = tooltip(active.name().toUpperCase(Locale.ROOT), "Click to enter realm");
        b.button(CP_BTN_CTA, 113, OFF_X + 35, 13, 16, CP_HIT_112, launchActive, playTip);

        // 6. 3 wide mode cards (130x64 each, 7px gap at y=166..230 -> hit rows 18..25)
        for (int i = 0; i < cards.size(); i++) {
            final int idx = i;
            GameCard card = cards.get(i);
            int artIdx = modeIndex(card.id());
            boolean isAct = (i == safeIdx);
            int tx = OFF_X + 18 + i * (130 + 7);
            int base = (isAct ? CP_CARD_ACT_BASE : CP_CARD_DEF_BASE) + artIdx * 2;
            ClickEvent cardClick = isAct
                    ? closeAndRunClick(() -> {
                        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.45f, 1.18f);
                        actions.executeGameAction(player, card, false);
                    })
                    : switchClick(() -> {
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.25f, 1.45f);
                        openShowcaseDialog(player, idx, cfg);
                    });
            HoverEvent<Component> cardTip = tooltip(
                    card.name().toUpperCase(Locale.ROOT),
                    isAct ? "Click to enter realm" : "Click to preview"
            );
            b.sprite((char) base, 66, tx, cardClick, cardTip);
            b.sprite((char) (base + 1), 66, tx + 65, cardClick, cardTip);
            for (int hr = 18; hr <= 25; hr++) {
                b.hitRow(hr, tx, CP_HIT_130, 131, cardClick, cardTip);
            }
        }

        // 7. Bottom control hint strip (404x12 at x=18, y=232 -> 4x1 tiles of 101x12)
        for (int c = 0; c < 4; c++) {
            b.sprite((char) (CP_HINT_BASE + c), 102, OFF_X + 18 + c * 101, null, null);
        }

        showDialog(player, cfg.title(), b.build(OFF_X + CANVAS_W, LAST_ROW, CP_MASK), BODY_W);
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
                .map(card -> ActionButton.builder(Component.text(card.name(), COL_TEXT))
                        .tooltip(Component.text(card.description().replace("\n", " "), COL_MUTED))
                        .width(160)
                        .action(DialogAction.customClick((view, audience) -> {
                            audience.closeDialog();
                            if (audience instanceof Player p) {
                                Bukkit.getScheduler().runTaskLater(plugin,
                                        () -> actions.executeGameAction(p, card, false), 1L);
                            }
                        }, SINGLE_USE))
                        .build())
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
            for (int r = rowStart; r <= rowEnd; r++) {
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
