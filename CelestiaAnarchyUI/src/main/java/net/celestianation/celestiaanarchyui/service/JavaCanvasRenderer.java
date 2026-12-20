package net.celestianation.celestiaanarchyui.service;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.celestianation.celestiaanarchyui.config.AnarchyConfig;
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
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.List;
import java.util.TreeMap;

/**
 * Full-screen dark obsidian /menu canvas renderer for Java 1.21.11 Paper Dialog API.
 * Completely isolated codepoints: U+EA00..EAFF (canvas) & U+EB00..EB1A (space).
 */
@SuppressWarnings("UnstableApiUsage")
public final class JavaCanvasRenderer {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private static final int BODY_W = 458;
    private static final int OFF_X = 5;
    private static final int LAST_ROW = 27;
    private static final int EXIT_WIDTH = 104;

    private static final Key FONT_SPACE = Key.key("celestiaanarchy", "space");
    private static final Key FONT_CANVAS = Key.key("celestiaanarchy", "canvas");

    private static final TextColor COL_GOLD = TextColor.color(0xF5C542);
    private static final TextColor COL_MUTED = TextColor.color(0xB0A8BE);
    private static final TextColor COL_SUBTLE = TextColor.color(0x786E8A);

    private static final ClickCallback.Options SINGLE_USE = ClickCallback.Options.builder()
            .uses(1)
            .lifetime(Duration.ofMinutes(15))
            .build();

    private static final char CP_MASK = '\uEA00';
    private static final char CP_WORDMARK_L = '\uEA01';
    private static final char CP_WORDMARK_R = '\uEA02';
    private static final char CP_BTN_INFO = '\uEA10';
    private static final char CP_BTN_HUB = '\uEA11';
    private static final char CP_BTN_CLOSE = '\uEA12';
    private static final int CP_CARD_BASE = 0xEA20; // 6 cards x 2 tiles (U+EA20..EA2B)
    private static final int CP_PILL_BASE = 0xEA30; // 4 pills (U+EA30..EA33)
    private static final char CP_HINT_BASE = '\uEA40'; // 4 tiles (U+EA40..EA43)

    private static final char CP_HIT_130 = '\uEA60';
    private static final char CP_HIT_95 = '\uEA61';
    private static final char CP_HIT_54 = '\uEA62';
    private static final char CP_HIT_46 = '\uEA63';
    private static final char CP_HIT_19 = '\uEA64';

    private record CardSpec(String id, String label, String sub) {}
    private static final List<CardSpec> CARDS = List.of(
            new CardSpec("auction", "LELANG", "Buka Auction House (/ah)"),
            new CardSpec("orders", "ORDERS", "Buka permintaan barang (/order)"),
            new CardSpec("bounty", "BOUNTY", "Pasang atau buru bounty (/bounty)"),
            new CardSpec("duels", "DUELS", "Masuk arena 1v1 PvP (/duel)"),
            new CardSpec("shards", "SHARDS", "Buka toko Shard (/shard shop)"),
            new CardSpec("rtp", "RTP", "Teleport acak ke alam liar (/rtp)")
    );

    private record PillSpec(String id, String label, String sub) {}
    private static final List<PillSpec> PILLS = List.of(
            new PillSpec("spawn", "SPAWN", "Kembali ke spawn Anarchy"),
            new PillSpec("team", "TEAM", "Kelola tim / klan kamu"),
            new PillSpec("stats", "STATS", "Lihat statistik kamu"),
            new PillSpec("rules", "ATURAN", "Baca aturan & perintah cepat")
    );

    private final CelestiaAnarchyUIPlugin plugin;
    private final ActionDispatcher actions;

    public JavaCanvasRenderer(CelestiaAnarchyUIPlugin plugin, ActionDispatcher actions) {
        this.plugin = plugin;
        this.actions = actions;
    }

    public void openMain(Player player, boolean useCustomPack) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        if (!useCustomPack) {
            openPlainFallback(player, cfg);
            return;
        }
        CanvasBuilder b = new CanvasBuilder();

        // Header left: Wordmark (150x18 at x=18, y=6 -> two 75px tiles)
        b.sprite(CP_WORDMARK_L, 76, OFF_X + 18, null, null);
        b.sprite(CP_WORDMARK_R, 76, OFF_X + 93, null, null);

        // Header right (flush right edge x=422): [INFO] [KE HUB] [x]
        ClickEvent infoClick = switchClick(() -> openInfo(player, false));
        ClickEvent hubClick = closeAndRunClick(() -> actions.connectHub(player));
        b.button(CP_BTN_INFO, 47, OFF_X + 295, 0, 2, CP_HIT_46, infoClick, tooltip("INFO & STATS", "Statistik & aturan Anarchy"));
        b.button(CP_BTN_HUB, 55, OFF_X + 345, 0, 2, CP_HIT_54, hubClick, tooltip("KE HUB", "Pindah ke server Hub"));
        b.button(CP_BTN_CLOSE, 20, OFF_X + 403, 0, 2, CP_HIT_19, closeClick(), tooltip("TUTUP", "Tekan ESC"));

        // 3x2 Feature Cards (130x78 logical each, 7px gap -> x = 18, 155, 292)
        for (int i = 0; i < CARDS.size(); i++) {
            CardSpec card = CARDS.get(i);
            int col = i % 3;
            int row = i / 3;
            int tx = OFF_X + 18 + col * (130 + 7);
            int rStart = row == 0 ? 4 : 13;
            int rEnd = row == 0 ? 12 : 21;
            int cp = CP_CARD_BASE + i * 2;
            ClickEvent click = closeAndRunClick(() -> actions.runCommand(player, card.id()));
            HoverEvent<Component> tip = tooltip(card.label(), card.sub());
            b.sprite((char) cp, 66, tx, click, tip);
            b.sprite((char) (cp + 1), 66, tx + 65, click, tip);
            for (int r = rStart; r <= rEnd; r++) {
                b.hitRow(r, tx, CP_HIT_130, 131, click, tip);
            }
        }

        // Bottom Utility Pills (95x24 logical each, 8px gap -> x = 18, 121, 224, 327)
        for (int i = 0; i < PILLS.size(); i++) {
            PillSpec pill = PILLS.get(i);
            int tx = OFF_X + 18 + i * (95 + 8);
            ClickEvent click = switch (pill.id()) {
                case "stats" -> switchClick(() -> openInfo(player, false));
                case "rules" -> switchClick(() -> openInfo(player, true));
                default -> closeAndRunClick(() -> actions.runCommand(player, pill.id()));
            };
            b.button((char) (CP_PILL_BASE + i), 96, tx, 23, 25, CP_HIT_95, click, tooltip(pill.label(), pill.sub()));
        }

        // Bottom hint strip (4x1 tiles of 101x11 at y=236)
        for (int c = 0; c < 4; c++) {
            b.sprite((char) (CP_HINT_BASE + c), 102, OFF_X + 18 + c * 101, null, null);
        }

        Component canvas = b.build(BODY_W - 8, LAST_ROW, CP_MASK);
        showDialog(player, cfg.title(), canvas, BODY_W, null);
    }

    public void openInfo(Player player, boolean showRules) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        List<String> lines = showRules ? cfg.rulesLines() : cfg.statsLines();
        TextComponent.Builder body = Component.text();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                body.append(Component.newline());
            }
            String resolved = plugin.placeholders().apply(player, lines.get(i));
            body.append(MM.deserialize(resolved));
        }
        ActionButton back = ActionButton.builder(Component.text("« Kembali ke /menu", COL_GOLD))
                .width(140)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (p.isOnline()) {
                                plugin.uiService().openMain(p);
                            }
                        }, 1L);
                    }
                }, SINGLE_USE))
                .build();
        String title = showRules ? "Aturan & Perintah Anarchy" : "Statistik Kamu";
        showDialog(player, title, body.build(), 320, List.of(back));
    }

    private void openPlainFallback(Player player, AnarchyConfig cfg) {
        TextComponent.Builder body = Component.text();
        body.append(Component.text("Celestia Anarchy — Menu Cepat", COL_GOLD, TextDecoration.BOLD));
        body.append(Component.newline());
        body.append(Component.text("Pilih fitur di bawah ini (pasang Resource Pack untuk tampilan penuh).", COL_MUTED));

        List<ActionButton> buttons = new java.util.ArrayList<>();
        for (CardSpec card : CARDS) {
            buttons.add(ActionButton.builder(Component.text(card.label(), NamedTextColor.WHITE))
                    .width(96)
                    .action(DialogAction.customClick((view, audience) -> {
                        if (audience instanceof Player p) {
                            audience.closeDialog();
                            actions.runCommand(p, card.id());
                        }
                    }, SINGLE_USE))
                    .build());
        }
        buttons.add(ActionButton.builder(Component.text("SPAWN", COL_GOLD))
                .width(96)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        audience.closeDialog();
                        actions.runCommand(p, "spawn");
                    }
                }, SINGLE_USE))
                .build());
        buttons.add(ActionButton.builder(Component.text("KE HUB", COL_GOLD))
                .width(96)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        audience.closeDialog();
                        actions.connectHub(p);
                    }
                }, SINGLE_USE))
                .build());
        showDialog(player, cfg.title(), body.build(), 320, buttons);
    }

    private void showDialog(Player viewer, String titleText, Component body, int bodyWidth, List<ActionButton> extraButtons) {
        ActionButton exit = ActionButton.builder(Component.text("Tutup", COL_MUTED))
                .width(EXIT_WIDTH)
                .action(DialogAction.customClick((view, audience) -> audience.closeDialog(), SINGLE_USE))
                .build();
        DialogType type;
        if (extraButtons != null && !extraButtons.isEmpty()) {
            type = DialogType.multiAction(extraButtons).columns(2).exitAction(exit).build();
        } else {
            type = DialogType.notice(exit);
        }
        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(Component.text(titleText, COL_SUBTLE))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(body, bodyWidth)))
                        .build())
                .type(type));
        viewer.showDialog(dialog);
        viewer.playSound(viewer.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.25f, 1.3f);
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
        return HoverEvent.showText(Component.text(title, COL_GOLD, TextDecoration.BOLD)
                .append(Component.newline())
                .append(Component.text(sub, COL_MUTED)));
    }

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
        char base = dx > 0 ? '\uEB00' : '\uEB10';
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
