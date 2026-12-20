package net.celestianation.celestiaanarchyui.service;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.body.PlainMessageDialogBody;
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
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * CelestiaAnarchyUI v1.4.0 Java 1.21.11 Canvas Renderer:
 *   - Main /menu (U+EA00..EA63) : Left-Rail real logo + 2-column Split Board + live status footer
 *   - UTILITAS   (U+EA70..EA91) : 2x4 DonutCore utility grid + [KEMBALI] + [x]
 *   - PROFIL                    : Native 3D player skin head (DialogBody.item) + stats + 2x2 buttons
 *   - ATURAN / INFO             : Scrollable rules & quick commands
 *
 * Frame origin alignment (0.00px exact):
 *   - Line 0 alone: mask (460x270, ascent=9, height=270), frame placed at (+10, +11).
 *   - Line index 1 (row 0): sprite top = base1 - (7 - y_top) = base0 + 2 + y_top -> OFF_X = 10.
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

    // Main /menu codepoints (U+EA00..EA63)
    private static final char CP_MASK = '\uEA00';
    private static final char CP_CREST = '\uEA01';
    private static final char CP_TITLE_L = '\uEA02';
    private static final char CP_TITLE_R = '\uEA03';
    private static final char CP_BTN_INFO = '\uEA10';
    private static final char CP_BTN_CLOSE = '\uEA11';
    private static final int CP_RAIL_BASE = 0xEA20;
    private static final int CP_PRIMARY_BASE = 0xEA30;
    private static final int CP_COMPACT_BASE = 0xEA40;
    private static final char CP_HIT_144 = '\uEA60';
    private static final char CP_HIT_88 = '\uEA61';
    private static final char CP_HIT_44 = '\uEA62';
    private static final char CP_HIT_19 = '\uEA63';

    // UTILITAS sub-screen codepoints (U+EA70..EA91)
    private static final char CP_UTIL_MASK = '\uEA70';
    private static final char CP_UTIL_TITLE_L = '\uEA71';
    private static final char CP_UTIL_TITLE_R = '\uEA72';
    private static final char CP_BTN_BACK = '\uEA73';
    private static final int CP_UTIL_BASE = 0xEA80;
    private static final char CP_HIT_198 = '\uEA90';
    private static final char CP_HIT_70 = '\uEA91';

    private record Entry(String id, String label, String sub) {}

    private static final List<Entry> RAIL = List.of(
            new Entry("spawn",  "SPAWN",    "Kembali ke spawn Anarchy"),
            new Entry("team",   "TEAM",     "Kelola tim / klan kamu"),
            new Entry("profil", "PROFIL",   "Profil, rank, KDR & koneksi kamu"),
            new Entry("util",   "UTILITAS", "Shop, Sell, Crates, Homes, Warps, EC & Settings")
    );
    private static final List<Entry> PRIMARY = List.of(
            new Entry("auction", "AUCTION", "Buka Auction House (/ah)"),
            new Entry("orders",  "ORDERS",  "Buka permintaan item (/order)"),
            new Entry("bounty",  "BOUNTY",  "Pasang / buru bounty (/bounty)"),
            new Entry("duels",   "DUELS",   "Masuk arena 1v1 PvP (/duel)")
    );
    private static final List<Entry> COMPACT = List.of(
            new Entry("shards", "SHARDS", "Buka toko Shard (/shard shop)"),
            new Entry("rtp",    "RTP",    "Teleport acak (/rtp)")
    );
    private static final List<Entry> UTILS = List.of(
            new Entry("shop",     "SHOP",        "Toko server (/shop)"),
            new Entry("sell",     "SELL",        "Jual item cepat (/sell)"),
            new Entry("crates",   "CRATES",      "Teleport ke crates (/warp crates)"),
            new Entry("home",     "HOMES",       "Daftar rumah kamu (/home)"),
            new Entry("warp",     "WARPS",       "Daftar warp server (/warp)"),
            new Entry("ec",       "ENDERCHEST",  "EnderChest pribadi (/ec)"),
            new Entry("lb",       "LEADERBOARD", "Peringkat top server (/leaderboard)"),
            new Entry("settings", "SETTINGS",    "Preferensi akun (/settings)")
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
        b.sprite(CP_CREST, 105, OFF_X + 14, null, null);

        for (int i = 0; i < RAIL.size(); i++) {
            Entry e = RAIL.get(i);
            int y = 88 + i * 28;
            ClickEvent click = switch (e.id()) {
                case "profil" -> switchClick(() -> plugin.uiService().openProfile(player));
                case "util" -> switchClick(() -> plugin.uiService().openUtil(player));
                default -> closeAndRunClick(() -> actions.runCommand(player, e.id()));
            };
            b.button((char) (CP_RAIL_BASE + i), 89, OFF_X + 22, Math.max(1, y / 9), (y + 23) / 9,
                    CP_HIT_88, click, tooltip(e.label(), e.sub()));
        }
        b.button((char) (CP_RAIL_BASE + 4), 89, OFF_X + 22, 204 / 9, 227 / 9, CP_HIT_88,
                closeAndRunClick(() -> actions.connectHub(player)), tooltip("KE HUB", "Pindah ke server Hub"));

        // Header title is 360x40 -> two 90x20 logical tiles (advance=91)
        b.sprite(CP_TITLE_L, 91, OFF_X + 130, null, null);
        b.sprite(CP_TITLE_R, 91, OFF_X + 220, null, null);
        b.button(CP_BTN_INFO, 45, OFF_X + 358, 1, 3, CP_HIT_44,
                switchClick(() -> plugin.uiService().openInfo(player, true)), tooltip("ATURAN & INFO", "Lihat aturan & daftar command"));
        b.button(CP_BTN_CLOSE, 20, OFF_X + 407, 1, 3, CP_HIT_19, closeClick(), tooltip("TUTUP", "Tekan ESC"));

        for (int i = 0; i < PRIMARY.size(); i++) {
            Entry e = PRIMARY.get(i);
            int tx = OFF_X + 130 + (i % 2) * (144 + 8);
            int y = (i / 2 == 0) ? 42 : 116;
            int cp = CP_PRIMARY_BASE + i * 2;
            ClickEvent click = closeAndRunClick(() -> actions.runCommand(player, e.id()));
            HoverEvent<Component> tip = tooltip(e.label(), e.sub());
            b.sprite((char) cp, 73, tx, click, tip);
            b.sprite((char) (cp + 1), 73, tx + 72, click, tip);
            for (int r = y / 9; r <= (y + 65) / 9; r++) {
                b.hitRow(r, tx, CP_HIT_144, 145, click, tip);
            }
        }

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
        Component liveFooter = MM.deserialize(PlayerSnapshot.apply(plugin, player, cfg.liveStatusFormat()));
        showDialog(player, cfg.title(), List.of(
                DialogBody.plainMessage(canvas, BODY_W),
                DialogBody.plainMessage(liveFooter, BODY_W)
        ), null);
    }

    public void openUtil(Player player, boolean useCustomPack) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        if (!useCustomPack) {
            openUtilFallback(player);
            return;
        }
        CanvasBuilder b = new CanvasBuilder();
        b.sprite(CP_UTIL_TITLE_L, 91, OFF_X + 16, null, null);
        b.sprite(CP_UTIL_TITLE_R, 91, OFF_X + 106, null, null);
        b.button(CP_BTN_BACK, 71, OFF_X + 328, 1, 3, CP_HIT_70,
                switchClick(() -> plugin.uiService().openMain(player)), tooltip("KEMBALI", "Kembali ke /menu utama"));
        b.button(CP_BTN_CLOSE, 20, OFF_X + 405, 1, 3, CP_HIT_19, closeClick(), tooltip("TUTUP", "Tekan ESC"));

        for (int i = 0; i < UTILS.size(); i++) {
            Entry e = UTILS.get(i);
            int col = i % 2;
            int row = i / 2;
            int tx = OFF_X + 16 + col * (198 + 12);
            int y = 48 + row * 48;
            int cp = CP_UTIL_BASE + i * 2;
            ClickEvent click = closeAndRunClick(() -> actions.runCommand(player, e.id()));
            HoverEvent<Component> tip = tooltip(e.label(), e.sub());
            b.sprite((char) cp, 100, tx, click, tip);
            b.sprite((char) (cp + 1), 100, tx + 99, click, tip);
            for (int r = y / 9; r <= (y + 41) / 9; r++) {
                b.hitRow(r, tx, CP_HIT_198, 199, click, tip);
            }
        }

        Component canvas = b.build(BODY_W - 8, LAST_ROW, CP_UTIL_MASK);
        Component liveFooter = MM.deserialize(PlayerSnapshot.apply(plugin, player, cfg.liveStatusFormat()));
        showDialog(player, "Utilitas — " + cfg.title(), List.of(
                DialogBody.plainMessage(canvas, BODY_W),
                DialogBody.plainMessage(liveFooter, BODY_W)
        ), null);
    }

    public void openProfile(Player player) {
        // Native 3D player skin head (offline-safe, works for Java + Floodgate/SkinsRestorer!)
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        head.editMeta(SkullMeta.class, meta -> {
            meta.setPlayerProfile(player.getPlayerProfile());
            meta.displayName(Component.text(player.getName(), COL_ICE, TextDecoration.BOLD)
                    .decoration(TextDecoration.ITALIC, false));
        });

        PlainMessageDialogBody identityHeader = DialogBody.plainMessage(
                MM.deserialize(PlayerSnapshot.apply(plugin, player,
                        "<#94BCFC><bold>{name}</bold>  {rank}\n<#9A9CBA>Team: <#C6DEFF>{team}   <dark_gray>•   <#9A9CBA>Status: {combat}")),
                260
        );

        TextComponent.Builder stats = Component.text();
        stats.append(MM.deserialize(PlayerSnapshot.apply(plugin, player,
                "<dark_gray>──────────────────────────────\n"
                        + "<#9A9CBA>Saldo: <#8FB8FA>${balance}   <dark_gray>•   <#9A9CBA>Shards: <#DC5CEB>{shards}\n"
                        + "<#9A9CBA>PvP: <white>{kills} Kills <dark_gray>/ <white>{deaths} Deaths <dark_gray>(<#F4B8FF>KDR {kdr}<dark_gray>)\n"
                        + "<#9A9CBA>Koneksi: <#94BCFC>{ping}ms <dark_gray>• <#9A9CBA>{online} Online <dark_gray>• <#C6DEFF>{playtime} jam\n"
                        + "<dark_gray>──────────────────────────────")));

        List<ActionButton> buttons = List.of(
                actionBtn("SETTINGS", COL_ICE, () -> actions.runCommand(player, "settings")),
                actionBtn("STATS ASLI", COL_ICE, () -> actions.runCommand(player, "stats")),
                actionBtn("LEADERBOARD", COL_ORCHID, () -> actions.runCommand(player, "lb")),
                actionBtn("TEAM", COL_ICE, () -> actions.runCommand(player, "team")),
                ActionButton.builder(Component.text("« Kembali ke /menu", COL_ORCHID))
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
                        .build()
        );
        showDialog(player, "Profil Pemain — " + player.getName(), List.of(
                DialogBody.item(head, identityHeader, false, true, 48, 48),
                DialogBody.plainMessage(stats.build(), 340)
        ), buttons);
    }

    public void openRules(Player player) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        TextComponent.Builder body = Component.text();
        List<String> lines = cfg.rulesLines();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                body.append(Component.newline());
            }
            body.append(MM.deserialize(PlayerSnapshot.apply(plugin, player, lines.get(i))));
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
        showDialog(player, "Aturan & Perintah Anarchy", List.of(DialogBody.plainMessage(body.build(), 340)), List.of(back));
    }

    private ActionButton actionBtn(String label, TextColor color, Runnable task) {
        return ActionButton.builder(Component.text(label, color))
                .width(120)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        audience.closeDialog();
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (p.isOnline()) {
                                task.run();
                            }
                        }, 1L);
                    }
                }, SINGLE_USE))
                .build();
    }

    private void openUtilFallback(Player player) {
        TextComponent.Builder body = Component.text();
        body.append(Component.text("Utilitas Celestia Anarchy", COL_ICE, TextDecoration.BOLD));
        List<ActionButton> buttons = new ArrayList<>();
        for (Entry e : UTILS) {
            buttons.add(actionBtn(e.label(), NamedTextColor.WHITE, () -> actions.runCommand(player, e.id())));
        }
        showDialog(player, "Utilitas", List.of(DialogBody.plainMessage(body.build(), 320)), buttons);
    }

    private void openPlainFallback(Player player, AnarchyConfig cfg) {
        TextComponent.Builder body = Component.text();
        body.append(Component.text("Celestia ", COL_ICE, TextDecoration.BOLD))
                .append(Component.text("Anarchy", COL_ORCHID, TextDecoration.BOLD))
                .append(Component.text(" — Menu Cepat", COL_MUTED));
        body.append(Component.newline());
        body.append(MM.deserialize(PlayerSnapshot.apply(plugin, player, cfg.liveStatusFormat())));

        List<ActionButton> buttons = new ArrayList<>();
        for (Entry e : PRIMARY) {
            buttons.add(actionBtn(e.label(), NamedTextColor.WHITE, () -> actions.runCommand(player, e.id())));
        }
        for (Entry e : COMPACT) {
            buttons.add(actionBtn(e.label(), NamedTextColor.WHITE, () -> actions.runCommand(player, e.id())));
        }
        buttons.add(ActionButton.builder(Component.text("PROFIL", COL_ICE))
                .width(120)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (p.isOnline()) {
                                plugin.uiService().openProfile(p);
                            }
                        }, 1L);
                    }
                }, SINGLE_USE))
                .build());
        buttons.add(ActionButton.builder(Component.text("UTILITAS", COL_ICE))
                .width(120)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (p.isOnline()) {
                                plugin.uiService().openUtil(p);
                            }
                        }, 1L);
                    }
                }, SINGLE_USE))
                .build());
        buttons.add(actionBtn("SPAWN", COL_ICE, () -> actions.runCommand(player, "spawn")));
        buttons.add(actionBtn("KE HUB", COL_ORCHID, () -> actions.connectHub(player)));
        showDialog(player, cfg.title(), List.of(DialogBody.plainMessage(body.build(), 320)), buttons);
    }

    private void showDialog(Player viewer, String titleText, List<DialogBody> bodies, List<ActionButton> extraButtons) {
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
                        .body(bodies)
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
