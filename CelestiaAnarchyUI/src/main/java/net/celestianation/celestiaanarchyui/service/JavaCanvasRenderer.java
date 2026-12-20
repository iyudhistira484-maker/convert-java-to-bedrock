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
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * Handcrafted basalt Left-Rail + Split Board /menu canvas renderer for Java 1.21.11.
 * Isolated codepoints: U+EA00..EAFF (canvas) & U+EB00..EB1A (space).
 *
 * Frame origin alignment (0.00px exact):
 *   - Line 0 alone: CP_MASK (460x270 glyph, ascent=9, height=270), panel_bg placed at (+10, +11).
 *   - Line index 1 (row 0): sprite top = base1 - (7 - y_top) = base0 + 2 + y_top.
 *   - panel_bg top = base0 - 9 + 11 = base0 + 2; panel_bg left = 10 -> OFF_X = 10!
 */
@SuppressWarnings("UnstableApiUsage")
public final class JavaCanvasRenderer {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private static final int BODY_W = 458;
    private static final int OFF_X = 10;
    private static final int LAST_ROW = 27;
    private static final int EXIT_WIDTH = 104;

    private static final Key FONT_SPACE = Key.key("celestiaanarchy", "space");
    private static final Key FONT_CANVAS = Key.key("celestiaanarchy", "canvas");

    private static final TextColor COL_ICE = TextColor.color(0x94BCFC);
    private static final TextColor COL_ORCHID = TextColor.color(0xDC5CEB);
    private static final TextColor COL_MUTED = TextColor.color(0x9A9CBA);
    private static final TextColor COL_SUBTLE = TextColor.color(0x666888);

    private static final ClickCallback.Options SINGLE_USE = ClickCallback.Options.builder()
            .uses(1)
            .lifetime(Duration.ofMinutes(15))
            .build();

    private static final char CP_MASK = '\uEA00';
    private static final char CP_CREST = '\uEA01';
    private static final char CP_TITLE_L = '\uEA02';
    private static final char CP_TITLE_R = '\uEA03';
    private static final char CP_BTN_INFO = '\uEA10';
    private static final char CP_BTN_CLOSE = '\uEA11';
    private static final int CP_RAIL_BASE = 0xEA20;     // spawn, team, stats, rules, hub (5 glyphs)
    private static final int CP_PRIMARY_BASE = 0xEA30;  // 4 primary 2x2 cards x 2 tiles (EA30..EA37)
    private static final int CP_COMPACT_BASE = 0xEA40;  // 2 compact cards x 2 tiles (EA40..EA43)

    private static final char CP_HIT_144 = '\uEA60';
    private static final char CP_HIT_88 = '\uEA61';
    private static final char CP_HIT_44 = '\uEA62';
    private static final char CP_HIT_19 = '\uEA63';

    private record Entry(String id, String label, String sub) {}

    private static final List<Entry> RAIL = List.of(
            new Entry("spawn", "SPAWN", "Kembali ke spawn Anarchy"),
            new Entry("team",  "TEAM",  "Kelola tim / klan kamu"),
            new Entry("stats", "STATS", "Lihat statistik kamu"),
            new Entry("rules", "ATURAN", "Baca aturan & perintah cepat")
    );
    private static final List<Entry> PRIMARY = List.of(
            new Entry("auction", "LELANG", "Buka Auction House (/ah)"),
            new Entry("orders",  "ORDERS", "Buka permintaan item (/order)"),
            new Entry("bounty",  "BOUNTY", "Pasang / buru bounty (/bounty)"),
            new Entry("duels",   "DUELS",  "Masuk arena 1v1 PvP (/duel)")
    );
    private static final List<Entry> COMPACT = List.of(
            new Entry("shards", "SHARDS", "Buka toko Shard (/shard shop)"),
            new Entry("rtp",    "RTP",    "Teleport acak (/rtp)")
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

        // Left rail crest (104x68 at x=14, y=14)
        b.sprite(CP_CREST, 105, OFF_X + 14, null, null);

        // Left rail navigation (88x24 at x=22; y=88, 116, 144, 172; KE HUB y=204)
        for (int i = 0; i < RAIL.size(); i++) {
            Entry e = RAIL.get(i);
            int y = 88 + i * 28;
            int rStart = Math.max(1, y / 9);
            int rEnd = (y + 23) / 9;
            ClickEvent click = switch (e.id()) {
                case "stats" -> switchClick(() -> openInfo(player, false));
                case "rules" -> switchClick(() -> openInfo(player, true));
                default -> closeAndRunClick(() -> actions.runCommand(player, e.id()));
            };
            b.button((char) (CP_RAIL_BASE + i), 89, OFF_X + 22, rStart, rEnd, CP_HIT_88, click, tooltip(e.label(), e.sub()));
        }
        ClickEvent hubClick = closeAndRunClick(() -> actions.connectHub(player));
        b.button((char) (CP_RAIL_BASE + 4), 89, OFF_X + 22, 204 / 9, 227 / 9, CP_HIT_88, hubClick,
                tooltip("KE HUB", "Pindah ke server Hub"));

        // Right header title (160x20 at x=130, y=14) + [INFO] (x=358) + [x] (x=407)
        b.sprite(CP_TITLE_L, 81, OFF_X + 130, null, null);
        b.sprite(CP_TITLE_R, 81, OFF_X + 210, null, null);
        b.button(CP_BTN_INFO, 45, OFF_X + 358, 1, 3, CP_HIT_44,
                switchClick(() -> openInfo(player, false)), tooltip("INFO & STATS", "Statistik & aturan Anarchy"));
        b.button(CP_BTN_CLOSE, 20, OFF_X + 407, 1, 3, CP_HIT_19, closeClick(), tooltip("TUTUP", "Tekan ESC"));

        // Right primary 2x2 cards (144x66 at x=130 / 282, y=42 / 116)
        for (int i = 0; i < PRIMARY.size(); i++) {
            Entry e = PRIMARY.get(i);
            int col = i % 2;
            int row = i / 2;
            int tx = OFF_X + 130 + col * (144 + 8);
            int y = row == 0 ? 42 : 116;
            int rStart = y / 9;
            int rEnd = (y + 65) / 9;
            int cp = CP_PRIMARY_BASE + i * 2;
            ClickEvent click = closeAndRunClick(() -> actions.runCommand(player, e.id()));
            HoverEvent<Component> tip = tooltip(e.label(), e.sub());
            b.sprite((char) cp, 73, tx, click, tip);
            b.sprite((char) (cp + 1), 73, tx + 72, click, tip);
            for (int r = rStart; r <= rEnd; r++) {
                b.hitRow(r, tx, CP_HIT_144, 145, click, tip);
            }
        }

        // Right compact bottom cards (144x44 at x=130 / 282, y=190)
        for (int i = 0; i < COMPACT.size(); i++) {
            Entry e = COMPACT.get(i);
            int tx = OFF_X + 130 + i * (144 + 8);
            int cp = CP_COMPACT_BASE + i * 2;
            ClickEvent click = closeAndRunClick(() -> actions.runCommand(player, e.id()));
            HoverEvent<Component> tip = tooltip(e.label(), e.sub());
            b.sprite((char) cp, 73, tx, click, tip);
            b.sprite((char) (cp + 1), 73, tx + 72, click, tip);
            for (int r = 190 / 9; r <= 233 / 9; r++) {
                b.hitRow(r, tx, CP_HIT_144, 145, click, tip);
            }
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
        ActionButton back = ActionButton.builder(Component.text("« Kembali ke /menu", COL_ICE))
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
        body.append(Component.text("Celestia ", COL_ICE, TextDecoration.BOLD))
                .append(Component.text("Anarchy", COL_ORCHID, TextDecoration.BOLD))
                .append(Component.text(" — Menu Cepat", COL_MUTED));
        body.append(Component.newline());
        body.append(Component.text("Pilih fitur di bawah ini (pasang Resource Pack untuk tampilan penuh).", COL_MUTED));

        List<ActionButton> buttons = new ArrayList<>();
        List<Entry> all = new ArrayList<>();
        all.addAll(PRIMARY);
        all.addAll(COMPACT);
        for (Entry e : all) {
            buttons.add(ActionButton.builder(Component.text(e.label(), NamedTextColor.WHITE))
                    .width(96)
                    .action(DialogAction.customClick((view, audience) -> {
                        if (audience instanceof Player p) {
                            audience.closeDialog();
                            actions.runCommand(p, e.id());
                        }
                    }, SINGLE_USE))
                    .build());
        }
        buttons.add(ActionButton.builder(Component.text("SPAWN", COL_ICE))
                .width(96)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        audience.closeDialog();
                        actions.runCommand(p, "spawn");
                    }
                }, SINGLE_USE))
                .build());
        buttons.add(ActionButton.builder(Component.text("KE HUB", COL_ORCHID))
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
        DialogType type = (extraButtons != null && !extraButtons.isEmpty())
                ? DialogType.multiAction(extraButtons).columns(2).exitAction(exit).build()
                : DialogType.notice(exit);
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
        return HoverEvent.showText(Component.text(title, COL_ICE, TextDecoration.BOLD)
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
