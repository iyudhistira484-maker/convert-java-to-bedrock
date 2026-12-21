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
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

/**
 * CelestiaAnarchyUI v1.9.0 Java 1.21.11 Canvas Renderer (Seamless 440x248 Frames + Clean /profil):
 *   - Main /menu (U+EA00..EA63) : Left-Rail real logo + 2-column Split Board + [INFO] + [x] + live status footer
 *   - UTILITAS   (U+EA70..EA91) : 2x4 DonutCore utility grid (WARPS -> openWarps(UTIL)) + [KEMBALI] + [x]
 *   - SPAWN      (U+EAA0..EAAB) : 2x2 fast destinations (Spawn, AFK Zone, Daftar Warps -> openWarps(SPAWN), RTP) + [KEMBALI] + [x]
 *   - TEAM       (U+EAB0..EABF) : Baked team_strip + 2x2 DonutCore Team actions + [KEMBALI] + [x]
 *   - KE HUB     (U+EAC0..EACB) : Baked hub_banner + [PINDAH KE HUB] / [BATAL] + [KEMBALI] + [x]
 *   - WARPS      (U+EAD0..EAF4) : 4x2 warps + full-width OVERWORLD (9/9) + context-aware [KEMBALI] + [x]
 *   - INFO/FITUR (U+EC00..EC1B) : Baked info_strip + 2x3 quick actions (nv, discord, media, rules, worth, billford) + [KEMBALI] + [x]
 *   - PROFIL     (U+EC30..EC3C) : Single seamless 460x270 frame + framed live playerHead socket + left-aligned stats + 2x2 custom buttons
 *
 * Frame origin alignment (0.00px exact):
 *   - Line 0 alone: mask (460x270, ascent=9, height=270), frame placed at (+10, +11).
 *   - Line index 1 (row 0): sprite top = base1 - (7 - y_top) = base0 + 2 + y_top -> OFF_X = 10.
 */
@SuppressWarnings("UnstableApiUsage")
public final class JavaCanvasRenderer {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    // Tight wrap width matching DialogBody.plainMessage padding (4px left + 4px right = 8px):
    // 468 - 8 = 460 >= CANVAS_W (457) -> zero wrapping/scrollbar AND focus outline hugs the 460px frame
    // tightly instead of floating 31.5px outside the canvas like v1.9.4 BODY_W=520!
    private static final int BODY_W = 468;
    // Exact MC BitmapProvider advance of panel/util/prof_frame_460x270.png (230x135, last_x=227 -> 457).
    // Every used line ends with an inert invisible bitmap anchor (CP_HIT_19, alpha=1, adv=20) at x=437..457
    // so StringSplitter cannot trim trailing FONT_SPACE glyphs -> 0.00px horizontal drift on all 8 screens!
    private static final int CANVAS_W = 457;
    private static final int ANCHOR_ADV = 20;
    private static final int OFF_X = 10;
    private static final int LAST_ROW = 27;
    private static final int EXIT_WIDTH = 56;

    private static final Key FONT_SPACE = Key.key("celestiaanarchy", "space");
    private static final Key FONT_CANVAS = Key.key("celestiaanarchy", "canvas");
    private static final Key FONT_DEFAULT = Key.key("minecraft", "default");

    private static final TextColor COL_ICE = TextColor.color(0x94BCFC);
    private static final TextColor COL_ICE_HI = TextColor.color(0xC6DEFF);
    private static final TextColor COL_BAL = TextColor.color(0x8FB8FA);
    private static final TextColor COL_ORCHID = TextColor.color(0xDC5CEB);
    private static final TextColor COL_ORCHID_HI = TextColor.color(0xF4B8FF);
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

    // SPAWN sub-screen codepoints (U+EAA0..EAAB)
    private static final char CP_SPAWN_TITLE_L = '\uEAA0';
    private static final char CP_SPAWN_TITLE_R = '\uEAA1';
    private static final int CP_SPAWN_BASE = 0xEAA4;

    // TEAM sub-screen codepoints (U+EAB0..EABF)
    private static final char CP_TEAM_TITLE_L = '\uEAB0';
    private static final char CP_TEAM_TITLE_R = '\uEAB1';
    private static final int CP_TEAM_STRIP_BASE = 0xEAB4;
    private static final int CP_TEAM_BASE = 0xEAB8;

    // KE HUB confirmation sub-screen codepoints (U+EAC0..EACB)
    private static final char CP_HUB_TITLE_L = '\uEAC0';
    private static final char CP_HUB_TITLE_R = '\uEAC1';
    private static final char CP_HUB_CONFIRM_L = '\uEAC4';
    private static final char CP_HUB_CONFIRM_R = '\uEAC5';
    private static final char CP_HUB_CANCEL_L = '\uEAC6';
    private static final char CP_HUB_CANCEL_R = '\uEAC7';
    private static final int CP_HUB_BANNER_BASE = 0xEAC8;

    // WARPS sub-screen codepoints (U+EAD0..EAF4)
    private static final char CP_WARPS_TITLE_L = '\uEAD0';
    private static final char CP_WARPS_TITLE_R = '\uEAD1';
    private static final int CP_WARPS_BASE = 0xEAE0;
    private static final int CP_WARP_OVERWORLD_BASE = 0xEAF0;
    private static final char CP_HIT_204 = '\uEAF4';

    // INFO & FITUR sub-screen codepoints (U+EC00..EC1B) + seamless Java /profil frame (U+EC30..EC3C)
    private static final char CP_INFO_TITLE_L = '\uEC00';
    private static final char CP_INFO_TITLE_R = '\uEC01';
    private static final int CP_INFO_STRIP_BASE = 0xEC04;
    private static final int CP_INFO_BASE = 0xEC10;
    private static final char CP_PROF_MASK = '\uEC30';
    private static final char CP_PROF_TITLE_L = '\uEC32';
    private static final char CP_PROF_TITLE_R = '\uEC33';
    private static final int CP_PROF_SETTINGS_BASE = 0xEC34;
    private static final int CP_PROF_STATS_BASE = 0xEC36;
    private static final int CP_PROF_LB_BASE = 0xEC38;
    private static final int CP_PROF_TEAM_BASE = 0xEC3A;
    private static final char CP_HIT_136 = '\uEC3C';
    // Pure-white 4x9 vertical-slice glyphs (U+EC50..EC59, height=9, ascent=7) for enlarged 32x32 /profil face
    private static final char CP_HD_R3_6 = '\uEC50';
    private static final char CP_HD_R7_8 = '\uEC51';
    private static final char CP_HD_R0_1 = '\uEC52';
    private static final char CP_HD_R2_5 = '\uEC53';
    private static final char CP_HD_R6_8 = '\uEC54';
    private static final char CP_HD_R0_0 = '\uEC55';
    private static final char CP_HD_R1_4 = '\uEC56';
    private static final char CP_HD_R5_8 = '\uEC57';
    private static final char CP_HD_R0_3 = '\uEC58';
    private static final char CP_HD_R4_7 = '\uEC59';

    // UTILITAS full-width TPA bar & TPA Menu canvas codepoints (U+ED00..ED33, Java RP v1.9.4)
    private static final int CP_UTIL_TPA_BASE = 0xED00;
    private static final char CP_TPA_TITLE_L = '\uED10';
    private static final char CP_TPA_TITLE_R = '\uED11';
    private static final int CP_TPA_STRIP_BASE = 0xED14;
    private static final int CP_TPA_ACCEPT_BASE = 0xED20;
    private static final int CP_TPA_DENY_BASE = 0xED22;
    private static final int CP_TPA_CANCEL_BASE = 0xED24;
    private static final int CP_TPA_SEND_BASE = 0xED28;
    private static final int CP_TPA_SENDHERE_BASE = 0xED2A;
    private static final int CP_TPA_TOGGLE_BASE = 0xED2C;
    private static final int CP_TPA_HERETOGGLE_BASE = 0xED2E;
    private static final int CP_TPA_AUTO_BASE = 0xED30;
    private static final int CP_TPA_GUITOGGLE_BASE = 0xED32;

    // Textured /tpa & /tpahere player picker codepoints (U+ED40..ED5B, Java RP v1.9.6)
    private static final char CP_PICK_TITLE_TPA_L = '\uED40';
    private static final char CP_PICK_TITLE_TPA_R = '\uED41';
    private static final char CP_PICK_TITLE_HERE_L = '\uED42';
    private static final char CP_PICK_TITLE_HERE_R = '\uED43';
    private static final int CP_PICK_STRIP_BASE = 0xED44;
    private static final int CP_PICK_SLOT_TPA_BASE = 0xED48;
    private static final int CP_PICK_SLOT_HERE_BASE = 0xED50;
    private static final int CP_PICK_PREV_BASE = 0xED58;
    private static final int CP_PICK_NEXT_BASE = 0xED5A;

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
    private static final List<Entry> SPAWN_ENTRIES = List.of(
            new Entry("spawn", "SPAWN UTAMA",  "Teleport ke spawn (/spawn)"),
            new Entry("afk",   "AFK ZONE",     "Kumpul Shards di area AFK (/afk)"),
            new Entry("warps", "DAFTAR WARPS", "Buka 9 lokasi lengkap (/warp)"),
            new Entry("rtp",   "RTP ACAK",     "Random teleport aman (/rtp)")
    );
    private static final List<Entry> WARP_ENTRIES = List.of(
            new Entry("spawn",         "SPAWN",     "Area aman awal (/spawn)"),
            new Entry("crates",        "CRATES",    "Buka crate & keyall (/warp crates)"),
            new Entry("warpshop",      "SHOP",      "Pasar & toko spawn (/warp shop)"),
            new Entry("afk",           "AFK ZONE",  "Farm Shards otomatis (/afk)"),
            new Entry("warpbillford",  "BILLFORD",  "NPC Billford & trade (/warp billford)"),
            new Entry("warprtpzone",   "RTP ZONE",  "Zona RTP & PvP (/warp rtpzone)"),
            new Entry("warpnether",    "NETHER",    "Portal Nether spawn (/warp nether)"),
            new Entry("warpend",       "END",       "Portal End spawn (/warp end)")
    );
    private static final List<Entry> WARP_ALL_FALLBACK = List.of(
            new Entry("spawn",         "SPAWN",     "Area aman awal (/spawn)"),
            new Entry("crates",        "CRATES",    "Buka crate & keyall (/warp crates)"),
            new Entry("warpshop",      "SHOP",      "Pasar & toko spawn (/warp shop)"),
            new Entry("afk",           "AFK ZONE",  "Farm Shards otomatis (/afk)"),
            new Entry("warpbillford",  "BILLFORD",  "NPC Billford & trade (/warp billford)"),
            new Entry("warprtpzone",   "RTP ZONE",  "Zona RTP & PvP (/warp rtpzone)"),
            new Entry("warpnether",    "NETHER",    "Portal Nether spawn (/warp nether)"),
            new Entry("warpend",       "END",       "Portal End spawn (/warp end)"),
            new Entry("warpoverworld", "OVERWORLD", "Portal Dunia Utama (/warp overworld)")
    );
    private static final List<Entry> INFO_ENTRIES = List.of(
            new Entry("nv",       "NIGHT VISION", "Toggle terang / normal (/nv)"),
            new Entry("discord",  "DISCORD",      "Link komunitas Discord (/discord)"),
            new Entry("media",    "MEDIA",        "Info rank creator (/media)"),
            new Entry("rules",    "RULES",        "Aturan lengkap server (/rules)"),
            new Entry("worth",    "WORTH",        "Cek harga jual item (/worth)"),
            new Entry("billford", "BILLFORD",     "Buka GUI trade Billford (/billford)")
    );
    private static final List<Entry> TEAM_ENTRIES = List.of(
            new Entry("team",        "TEAM GUI",  "Buka panel anggota & izin (/team)"),
            new Entry("teamhome",    "TEAM HOME", "Teleport ke markas team (/team home)"),
            new Entry("teamsethome", "SET HOME",  "Simpan lokasi markas (/team sethome)"),
            new Entry("teamchat",    "TEAM CHAT", "Toggle chat khusus team (/team chat)")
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
                case "spawn" -> switchClick(() -> plugin.uiService().openSpawn(player));
                case "team" -> switchClick(() -> plugin.uiService().openTeam(player));
                case "profil" -> switchClick(() -> plugin.uiService().openProfile(player));
                case "util" -> switchClick(() -> plugin.uiService().openUtil(player));
                default -> switchClick(() -> plugin.uiService().openMain(player));
            };
            int startRow = Math.max(1, (y + 2) / 9);
            b.button((char) (CP_RAIL_BASE + i), 89, OFF_X + 22, startRow, startRow + 2,
                    CP_HIT_88, click, tooltip(e.label(), e.sub()));
        }
        b.button((char) (CP_RAIL_BASE + 4), 89, OFF_X + 22, 204 / 9, 227 / 9, CP_HIT_88,
                switchClick(() -> plugin.uiService().openHub(player)), tooltip("KE HUB", "Buka konfirmasi pindah ke server Hub"));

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

        Component canvas = b.build(CANVAS_W, LAST_ROW, CP_MASK);
        Component liveFooter = MM.deserialize(PlayerSnapshot.apply(plugin, player, cfg.liveStatusFormat()));
        showDialog(player, "", List.of(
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
            int y = 46 + row * 39;
            int cp = CP_UTIL_BASE + i * 2;
            ClickEvent click = "warp".equals(e.id())
                    ? switchClick(() -> plugin.uiService().openWarps(player, AnarchyUiService.WarpReturn.UTIL))
                    : closeAndRunClick(() -> actions.runCommand(player, e.id()));
            HoverEvent<Component> tip = tooltip(e.label(), e.sub());
            b.sprite((char) cp, 100, tx, click, tip);
            b.sprite((char) (cp + 1), 100, tx + 99, click, tip);
            for (int r = Math.max(1, (y + 2) / 9); r <= (y + 31) / 9; r++) {
                b.hitRow(r, tx, CP_HIT_198, 199, click, tip);
            }
        }

        // Full-width TPA & TELEPORT REQUEST card (4x102px tiles at y=202..234, Java RP v1.9.4)
        ClickEvent tpaClick = switchClick(() -> plugin.uiService().openTpaMenu(player));
        HoverEvent<Component> tpaTip = tooltip("TPA & TELEPORT REQUEST", "Kirim /tpa, /tpahere, terima, tolak, batalkan & toggle");
        for (int k = 0; k < 4; k++) {
            b.sprite((char) (CP_UTIL_TPA_BASE + k), 103, OFF_X + 16 + k * 102, tpaClick, tpaTip);
        }
        for (int r = 202 / 9; r <= 233 / 9; r++) {
            b.hitRow(r, OFF_X + 16, CP_HIT_204, 205, tpaClick, tpaTip);
            b.hitRow(r, OFF_X + 220, CP_HIT_204, 205, tpaClick, tpaTip);
        }

        Component canvas = b.build(CANVAS_W, LAST_ROW, CP_UTIL_MASK);
        Component liveFooter = MM.deserialize(PlayerSnapshot.apply(plugin, player, cfg.liveStatusFormat()));
        showDialog(player, "", List.of(
                DialogBody.plainMessage(canvas, BODY_W),
                DialogBody.plainMessage(liveFooter, BODY_W)
        ), null);
    }

    public void openTpaMenu(Player player, boolean useCustomPack) {
        if (!useCustomPack) {
            openTpaMenuFallback(player);
            return;
        }
        TpaTracker tracker = plugin.tpaTracker();
        TpaTracker.PendingRequest in = tracker.latestIncoming(player.getUniqueId());
        TpaTracker.PendingRequest out = tracker.latestOutgoing(player.getUniqueId());

        CanvasBuilder b = new CanvasBuilder();
        b.sprite(CP_TPA_TITLE_L, 91, OFF_X + 16, null, null);
        b.sprite(CP_TPA_TITLE_R, 91, OFF_X + 106, null, null);
        b.button(CP_BTN_BACK, 71, OFF_X + 328, 1, 3, CP_HIT_70,
                switchClick(() -> plugin.uiService().openUtil(player)), tooltip("KEMBALI", "Kembali ke UTILITAS"));
        b.button(CP_BTN_CLOSE, 20, OFF_X + 405, 1, 3, CP_HIT_19, closeClick(), tooltip("TUTUP", "Tekan ESC"));

        for (int k = 0; k < 4; k++) {
            b.sprite((char) (CP_TPA_STRIP_BASE + k), 103, OFF_X + 16 + k * 102, null, null);
        }

        // Row 0: TERIMA TPA / TOLAK TPA (y=70..104 -> hit rows 8..11)
        ClickEvent acceptClick = closeAndRunClick(() -> tracker.acceptLatest(player));
        HoverEvent<Component> acceptTip = tooltip("TERIMA TPA", in != null
                ? "Terima dari " + in.senderName() + " (" + tracker.remainingSeconds(in) + "s)"
                : "Jalankan /tpaccept");
        b.sprite((char) CP_TPA_ACCEPT_BASE, 100, OFF_X + 16, acceptClick, acceptTip);
        b.sprite((char) (CP_TPA_ACCEPT_BASE + 1), 100, OFF_X + 115, acceptClick, acceptTip);
        for (int r = 8; r <= 11; r++) b.hitRow(r, OFF_X + 16, CP_HIT_198, 199, acceptClick, acceptTip);

        ClickEvent denyClick = closeAndRunClick(() -> tracker.denyLatest(player));
        HoverEvent<Component> denyTip = tooltip("TOLAK TPA", in != null
                ? "Tolak dari " + in.senderName()
                : "Jalankan /tpadeny");
        b.sprite((char) CP_TPA_DENY_BASE, 100, OFF_X + 226, denyClick, denyTip);
        b.sprite((char) (CP_TPA_DENY_BASE + 1), 100, OFF_X + 325, denyClick, denyTip);
        for (int r = 8; r <= 11; r++) b.hitRow(r, OFF_X + 226, CP_HIT_198, 199, denyClick, denyTip);

        // Row 1: BATALKAN TPA TERKIRIM full-width (y=109..135 -> hit rows 12..14)
        ClickEvent cancelClick = closeAndRunClick(() -> tracker.cancelOutgoing(player));
        HoverEvent<Component> cancelTip = tooltip("BATALKAN TPA", out != null
                ? "Batalkan permintaan ke " + out.targetName()
                : "Jalankan /tpacancel");
        for (int k = 0; k < 4; k++) {
            b.sprite((char) (CP_TPA_CANCEL_BASE + k), 103, OFF_X + 16 + k * 102, cancelClick, cancelTip);
        }
        for (int r = 12; r <= 14; r++) {
            b.hitRow(r, OFF_X + 16, CP_HIT_204, 205, cancelClick, cancelTip);
            b.hitRow(r, OFF_X + 220, CP_HIT_204, 205, cancelClick, cancelTip);
        }

        // Row 2: KIRIM /TPA / KIRIM /TPAHERE (y=140..170 -> hit rows 16..18)
        ClickEvent sendClick = switchClick(() -> plugin.uiService().openTpaPlayerPicker(player, false));
        HoverEvent<Component> sendTip = tooltip("KIRIM /TPA", "Pilih pemain online untuk /tpa");
        b.sprite((char) CP_TPA_SEND_BASE, 100, OFF_X + 16, sendClick, sendTip);
        b.sprite((char) (CP_TPA_SEND_BASE + 1), 100, OFF_X + 115, sendClick, sendTip);
        for (int r = 16; r <= 18; r++) b.hitRow(r, OFF_X + 16, CP_HIT_198, 199, sendClick, sendTip);

        ClickEvent sendHereClick = switchClick(() -> plugin.uiService().openTpaPlayerPicker(player, true));
        HoverEvent<Component> sendHereTip = tooltip("KIRIM /TPAHERE", "Ajak pemain online teleport ke lokasimu");
        b.sprite((char) CP_TPA_SENDHERE_BASE, 100, OFF_X + 226, sendHereClick, sendHereTip);
        b.sprite((char) (CP_TPA_SENDHERE_BASE + 1), 100, OFF_X + 325, sendHereClick, sendHereTip);
        for (int r = 16; r <= 18; r++) b.hitRow(r, OFF_X + 226, CP_HIT_198, 199, sendHereClick, sendHereTip);

        // Row 3: TOGGLE /TPA / TOGGLE HERE (y=175..199 -> hit rows 19..21)
        ClickEvent togClick = closeAndRunClick(() -> tracker.runToggle(player, "tpatoggle"));
        HoverEvent<Component> togTip = tooltip("TOGGLE /TPA", "Aktif/nonaktif terima /tpa");
        b.sprite((char) CP_TPA_TOGGLE_BASE, 100, OFF_X + 16, togClick, togTip);
        b.sprite((char) (CP_TPA_TOGGLE_BASE + 1), 100, OFF_X + 115, togClick, togTip);
        for (int r = 19; r <= 21; r++) b.hitRow(r, OFF_X + 16, CP_HIT_198, 199, togClick, togTip);

        ClickEvent hTogClick = closeAndRunClick(() -> tracker.runToggle(player, "tpaheretoggle"));
        HoverEvent<Component> hTogTip = tooltip("TOGGLE /TPAHERE", "Aktif/nonaktif terima /tpahere");
        b.sprite((char) CP_TPA_HERETOGGLE_BASE, 100, OFF_X + 226, hTogClick, hTogTip);
        b.sprite((char) (CP_TPA_HERETOGGLE_BASE + 1), 100, OFF_X + 325, hTogClick, hTogTip);
        for (int r = 19; r <= 21; r++) b.hitRow(r, OFF_X + 226, CP_HIT_198, 199, hTogClick, hTogTip);

        // Row 4: AUTO-ACCEPT / GUI KONFIRM (y=204..228 -> hit rows 23..25)
        ClickEvent autoClick = closeAndRunClick(() -> tracker.runToggle(player, "tpaauto"));
        HoverEvent<Component> autoTip = tooltip("AUTO-ACCEPT", "Terima TPA otomatis (/tpaauto)");
        b.sprite((char) CP_TPA_AUTO_BASE, 100, OFF_X + 16, autoClick, autoTip);
        b.sprite((char) (CP_TPA_AUTO_BASE + 1), 100, OFF_X + 115, autoClick, autoTip);
        for (int r = 23; r <= 25; r++) b.hitRow(r, OFF_X + 16, CP_HIT_198, 199, autoClick, autoTip);

        ClickEvent refreshClick = switchClick(() -> plugin.uiService().openTpaMenu(player));
        HoverEvent<Component> refreshTip = tooltip("REFRESH TPA", "Muat ulang status TPA & sisa detik");
        b.sprite((char) CP_TPA_GUITOGGLE_BASE, 100, OFF_X + 226, refreshClick, refreshTip);
        b.sprite((char) (CP_TPA_GUITOGGLE_BASE + 1), 100, OFF_X + 325, refreshClick, refreshTip);
        for (int r = 23; r <= 25; r++) b.hitRow(r, OFF_X + 226, CP_HIT_198, 199, refreshClick, refreshTip);

        TextComponent.Builder live = Component.text();
        if (in != null) {
            live.append(Component.text("Masuk: ", COL_MUTED))
                    .append(Component.text(in.senderName(), NamedTextColor.GREEN, TextDecoration.BOLD))
                    .append(Component.text(in.type() == TpaTracker.RequestType.TPAHERE ? " (HERE) " : " (TPA) ", COL_SUBTLE))
                    .append(Component.text(tracker.remainingSeconds(in) + "s", NamedTextColor.YELLOW));
        } else {
            live.append(Component.text("Masuk: ", COL_MUTED)).append(Component.text("Tidak ada", COL_SUBTLE));
        }
        live.append(Component.text("   •   ", NamedTextColor.DARK_GRAY));
        if (out != null) {
            live.append(Component.text("Kirim: ", COL_MUTED))
                    .append(Component.text(out.targetName(), COL_ICE_HI, TextDecoration.BOLD))
                    .append(Component.text(" " + tracker.remainingSeconds(out) + "s", NamedTextColor.YELLOW));
        } else {
            live.append(Component.text("Kirim: ", COL_MUTED)).append(Component.text("Tidak ada", COL_SUBTLE));
        }

        Component canvas = b.build(CANVAS_W, LAST_ROW, CP_UTIL_MASK);
        showDialog(player, "", List.of(
                DialogBody.plainMessage(canvas, BODY_W),
                DialogBody.plainMessage(live.build(), BODY_W)
        ), null);
    }

    private void openTpaMenuFallback(Player player) {
        TpaTracker tracker = plugin.tpaTracker();
        TpaTracker.PendingRequest in = tracker.latestIncoming(player.getUniqueId());
        TpaTracker.PendingRequest out = tracker.latestOutgoing(player.getUniqueId());

        TextComponent.Builder body = Component.text();
        body.append(Component.text("MENU TPA & TELEPORT", COL_ICE, TextDecoration.BOLD))
                .append(Component.newline());
        if (in != null) {
            body.append(Component.text("Masuk: ", COL_MUTED))
                    .append(Component.text(in.senderName(), NamedTextColor.GREEN, TextDecoration.BOLD))
                    .append(Component.text(in.type() == TpaTracker.RequestType.TPAHERE ? " (TPAHERE) " : " (TPA) ", COL_SUBTLE))
                    .append(Component.text("• " + tracker.remainingSeconds(in) + "s", NamedTextColor.YELLOW));
        } else {
            body.append(Component.text("Masuk: Tidak ada permintaan aktif", COL_MUTED));
        }
        body.append(Component.newline());
        if (out != null) {
            body.append(Component.text("Terkirim: ke ", COL_MUTED))
                    .append(Component.text(out.targetName(), COL_ICE_HI, TextDecoration.BOLD))
                    .append(Component.text(" • " + tracker.remainingSeconds(out) + "s", NamedTextColor.YELLOW));
        } else {
            body.append(Component.text("Terkirim: Tidak ada", COL_MUTED));
        }

        List<ActionButton> buttons = List.of(
                actionBtn(in != null ? "✓ TERIMA (" + in.senderName() + ")" : "✓ TERIMA TPA",
                        NamedTextColor.GREEN, () -> tracker.acceptLatest(player)),
                actionBtn(in != null ? "✗ TOLAK (" + in.senderName() + ")" : "✗ TOLAK TPA",
                        NamedTextColor.RED, () -> tracker.denyLatest(player)),
                actionBtn(out != null ? "⊘ BATAL (ke " + out.targetName() + ")" : "⊘ BATALKAN TPA",
                        NamedTextColor.YELLOW, () -> tracker.cancelOutgoing(player)),
                switchBtn("⇄ KIRIM /TPA", COL_ICE, () -> plugin.uiService().openTpaPlayerPicker(player, false)),
                switchBtn("⇄ KIRIM /TPAHERE", COL_ORCHID, () -> plugin.uiService().openTpaPlayerPicker(player, true)),
                actionBtn("⚙ TOGGLE /TPA", NamedTextColor.WHITE, () -> tracker.runToggle(player, "tpatoggle")),
                actionBtn("⚙ TOGGLE /TPAHERE", NamedTextColor.WHITE, () -> tracker.runToggle(player, "tpaheretoggle")),
                actionBtn("⚙ AUTO-ACCEPT", NamedTextColor.WHITE, () -> tracker.runToggle(player, "tpaauto")),
                switchBtn("↻ REFRESH STATUS", COL_ICE_HI, () -> plugin.uiService().openTpaMenu(player)),
                switchBtn("« Kembali ke /menu", COL_ORCHID, () -> plugin.uiService().openMain(player))
        );
        showDialog(player, "TPA & Teleport", List.of(DialogBody.plainMessage(body.build(), 340)), buttons);
    }

    public void openTpaPlayerPicker(Player player, boolean here) {
        openTpaPlayerPicker(player, here, 0, plugin.hasLoadedPack(player.getUniqueId()));
    }

    public void openTpaPlayerPicker(Player player, boolean here, int page, boolean useCustomPack) {
        if (!useCustomPack) {
            openTpaPlayerPickerFallback(player, here);
            return;
        }
        TpaTracker tracker = plugin.tpaTracker();
        List<String> allNames = new ArrayList<>();
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (!other.getUniqueId().equals(player.getUniqueId())) {
                allNames.add(other.getName());
            }
        }
        allNames.sort(String.CASE_INSENSITIVE_ORDER);

        int perPage = 8;
        int totalPages = Math.max(1, (allNames.size() + perPage - 1) / perPage);
        int safePage = Math.max(0, Math.min(page, totalPages - 1));
        int start = safePage * perPage;

        CanvasBuilder b = new CanvasBuilder();
        b.sprite(here ? CP_PICK_TITLE_HERE_L : CP_PICK_TITLE_TPA_L, 91, OFF_X + 16, null, null);
        b.sprite(here ? CP_PICK_TITLE_HERE_R : CP_PICK_TITLE_TPA_R, 91, OFF_X + 106, null, null);
        b.button(CP_BTN_BACK, 71, OFF_X + 328, 1, 3, CP_HIT_70,
                switchClick(() -> plugin.uiService().openTpaMenu(player)), tooltip("KEMBALI", "Kembali ke TPA & TELEPORT"));
        b.button(CP_BTN_CLOSE, 20, OFF_X + 405, 1, 3, CP_HIT_19, closeClick(), tooltip("TUTUP", "Tekan ESC"));

        for (int k = 0; k < 4; k++) {
            b.sprite((char) (CP_PICK_STRIP_BASE + k), 103, OFF_X + 16 + k * 102, null, null);
        }

        int slotBase = here ? CP_PICK_SLOT_HERE_BASE : CP_PICK_SLOT_TPA_BASE;
        int[] textRows = {9, 13, 17, 21};
        int[][] hitBounds = {{8, 10}, {12, 14}, {16, 18}, {20, 22}};
        TextColor nameCol = here ? COL_ORCHID_HI : COL_ICE_HI;

        for (int i = 0; i < perPage; i++) {
            int col = i % 2;
            int rowIdx = i / 2;
            int tx = OFF_X + 16 + col * (198 + 12);
            int cp = slotBase + rowIdx * 2;
            int listIdx = start + i;
            String targetName = listIdx < allNames.size() ? allNames.get(listIdx) : null;

            ClickEvent click = targetName != null
                    ? closeAndRunClick(() -> tracker.sendTpa(player, targetName, here))
                    : null;
            HoverEvent<Component> tip = targetName != null
                    ? tooltip(targetName, "Klik untuk kirim " + (here ? "/tpahere " : "/tpa ") + targetName)
                    : null;

            b.sprite((char) cp, 100, tx, click, tip);
            b.sprite((char) (cp + 1), 100, tx + 99, click, tip);

            if (click != null) {
                for (int r = hitBounds[rowIdx][0]; r <= hitBounds[rowIdx][1]; r++) {
                    b.hitRow(r, tx, CP_HIT_198, 199, click, tip);
                }
                Component nameComp = Component.text(targetName)
                        .font(FONT_DEFAULT)
                        .color(nameCol)
                        .decoration(TextDecoration.BOLD, true)
                        .decoration(TextDecoration.ITALIC, false)
                        .clickEvent(click)
                        .hoverEvent(tip);
                b.inlineAt(textRows[rowIdx], tx + 36, nameComp, mcTextWidth(targetName, true));
            } else {
                Component emptyComp = Component.text("—")
                        .font(FONT_DEFAULT)
                        .color(COL_SUBTLE)
                        .decoration(TextDecoration.BOLD, false)
                        .decoration(TextDecoration.ITALIC, false);
                b.inlineAt(textRows[rowIdx], tx + 36, emptyComp, mcTextWidth("—", false));
            }
        }

        boolean hasPrev = safePage > 0;
        boolean hasNext = safePage + 1 < totalPages;
        ClickEvent prevClick = hasPrev ? switchClick(() -> plugin.uiService().openTpaPlayerPicker(player, here, safePage - 1)) : null;
        HoverEvent<Component> prevTip = tooltip("SEBELUMNYA", hasPrev ? "Buka halaman " + safePage : "Sudah di halaman pertama");
        b.sprite((char) CP_PICK_PREV_BASE, 100, OFF_X + 16, prevClick, prevTip);
        b.sprite((char) (CP_PICK_PREV_BASE + 1), 100, OFF_X + 115, prevClick, prevTip);
        for (int r = 24; r <= 25; r++) {
            b.hitRow(r, OFF_X + 16, CP_HIT_198, 199, prevClick, prevTip);
        }

        ClickEvent nextClick = hasNext ? switchClick(() -> plugin.uiService().openTpaPlayerPicker(player, here, safePage + 1)) : null;
        HoverEvent<Component> nextTip = tooltip("BERIKUTNYA", hasNext ? "Buka halaman " + (safePage + 2) : "Sudah di halaman terakhir");
        b.sprite((char) CP_PICK_NEXT_BASE, 100, OFF_X + 226, nextClick, nextTip);
        b.sprite((char) (CP_PICK_NEXT_BASE + 1), 100, OFF_X + 325, nextClick, nextTip);
        for (int r = 24; r <= 25; r++) {
            b.hitRow(r, OFF_X + 226, CP_HIT_198, 199, nextClick, nextTip);
        }

        TextComponent.Builder live = Component.text();
        if (allNames.isEmpty()) {
            live.append(Component.text("Belum ada pemain lain yang online.", COL_MUTED));
        } else {
            live.append(Component.text(here ? "/TPAHERE" : "/TPA", here ? COL_ORCHID : COL_ICE, TextDecoration.BOLD))
                    .append(Component.text("   •   ", NamedTextColor.DARK_GRAY))
                    .append(Component.text("Halaman " + (safePage + 1) + "/" + totalPages, COL_ICE_HI))
                    .append(Component.text("   •   ", NamedTextColor.DARK_GRAY))
                    .append(Component.text(allNames.size() + " pemain online", COL_MUTED));
        }

        Component canvas = b.build(CANVAS_W, LAST_ROW, CP_UTIL_MASK);
        showDialog(player, "", List.of(
                DialogBody.plainMessage(canvas, BODY_W),
                DialogBody.plainMessage(live.build(), BODY_W)
        ), null);
    }

    private void openTpaPlayerPickerFallback(Player player, boolean here) {
        TpaTracker tracker = plugin.tpaTracker();
        List<ActionButton> buttons = new ArrayList<>();
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (!other.getUniqueId().equals(player.getUniqueId())) {
                final String targetName = other.getName();
                buttons.add(actionBtn(targetName, NamedTextColor.WHITE, () -> tracker.sendTpa(player, targetName, here)));
            }
        }
        String desc = buttons.isEmpty()
                ? "Belum ada pemain lain yang online."
                : "Pilih pemain tujuan " + (here ? "/tpahere:" : "/tpa:");
        buttons.add(switchBtn("« Kembali ke TPA", COL_ORCHID, () -> plugin.uiService().openTpaMenu(player)));
        showDialog(player, here ? "Kirim /tpahere" : "Kirim /tpa",
                List.of(DialogBody.plainMessage(Component.text(desc, COL_ICE), 320)), buttons);
    }

    public void openProfile(Player player) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        boolean useCustomPack = plugin.hasLoadedPack(player.getUniqueId());

        if (!useCustomPack) {
            List<String> lines = cfg.profileLines();
            TextComponent.Builder stats = Component.text();
            for (int i = 0; i < lines.size(); i++) {
                if (i > 0) {
                    stats.append(Component.newline());
                }
                stats.append(MM.deserialize(PlayerSnapshot.apply(plugin, player, lines.get(i))));
            }
            List<ActionButton> buttons = List.of(
                    actionBtn("SETTINGS", COL_ICE, () -> actions.runCommand(player, "settings")),
                    actionBtn("STATS ASLI", COL_ICE, () -> actions.runCommand(player, "stats")),
                    actionBtn("LEADERBOARD", COL_ORCHID, () -> actions.runCommand(player, "lb")),
                    switchBtn("TEAM", COL_ICE, () -> plugin.uiService().openTeam(player)),
                    switchBtn("« Kembali ke /menu", COL_ORCHID, () -> plugin.uiService().openMain(player))
            );
            showDialog(player, "Profil Pemain — " + player.getName(),
                    List.of(DialogBody.plainMessage(stats.build(), 340)), buttons);
            return;
        }

        // Single seamless 460x270 midnight-indigo frame matching /menu & Bedrock Panel 3!
        CanvasBuilder b = new CanvasBuilder();
        b.sprite(CP_PROF_TITLE_L, 91, OFF_X + 16, null, null);
        b.sprite(CP_PROF_TITLE_R, 91, OFF_X + 106, null, null);
        b.button(CP_BTN_BACK, 71, OFF_X + 328, 1, 3, CP_HIT_70,
                switchClick(() -> plugin.uiService().openMain(player)), tooltip("KEMBALI", "Kembali ke /menu utama"));
        b.button(CP_BTN_CLOSE, 20, OFF_X + 405, 1, 3, CP_HIT_19, closeClick(), tooltip("TUTUP", "Tekan ESC"));

        // Gather clean sanitized live stats + real SULTAN-FINAL rank badge + cached enlarged 32x32 player face
        String pName = truncate(player.getName(), 16);
        PlayerSnapshot.RankBadge badge = PlayerSnapshot.resolveRankBadge(plugin, player);
        PlayerHeadCache.HeadSprite head = plugin.headCache().getOrWarm(player);
        String pTeam = truncate(PlayerSnapshot.resolveTeam(plugin, player), 22);
        String pBal = truncate(PlayerSnapshot.resolveBalance(plugin, player), 14);
        String pShards = truncate(PlayerSnapshot.resolveShards(plugin, player), 12);
        int kills = player.getStatistic(Statistic.PLAYER_KILLS);
        int deaths = player.getStatistic(Statistic.DEATHS);
        String kdr = deaths <= 0 ? String.format(Locale.US, "%.2f", (double) kills)
                : String.format(Locale.US, "%.2f", (double) kills / deaths);
        int playHours = Math.max(0, player.getStatistic(Statistic.PLAY_ONE_MINUTE) / (20 * 3600));
        int ping = Math.max(0, player.getPing());
        int online = Bukkit.getOnlinePlayers().size();
        int combatSecs = plugin.combatTracker().remainingSeconds(player.getUniqueId());
        String combatStr = combatSecs > 0 ? "COMBAT (" + combatSecs + "s)" : "AMAN";
        TextColor combatCol = combatSecs > 0 ? COL_ORCHID : COL_ICE;

        // Left portrait socket (sub_bg x=55..93, y=54..92; 38x38 glowing bezel framing crisp 32x32 face at x=58..90, y=57..89)
        final int pCenterX = OFF_X + 74;
        final int headX = pCenterX - 16;
        final int sx = OFF_X + 158;
        int[][] headPx = head.pixels();

        // Row 6: draw top slices of enlarged face FIRST (x=68..100), then right header name + badge (x=168)
        b.headSlice(6, headX, headPx[0], CP_HD_R3_6);
        b.headSlice(6, headX, headPx[1], CP_HD_R7_8);
        int nameW = mcTextWidth(pName, true);
        b.textSegments(6, sx, seg(pName, COL_ICE, true));
        if (badge.glyph() != 0) {
            b.inlineAt(6, sx + nameW + 6, rankBadgeComp(badge), badge.advance());
        } else {
            b.textSegments(6, sx + nameW + 6, seg(badge.fallbackText(), COL_ICE_HI, false));
        }

        // Row 7: face slices only (right side open)
        b.headSlice(7, headX, headPx[1], CP_HD_R0_1);
        b.headSlice(7, headX, headPx[2], CP_HD_R2_5);
        b.headSlice(7, headX, headPx[3], CP_HD_R6_8);

        // Row 8: face slices FIRST (x=68..100), then right Team line (x=168)
        b.headSlice(8, headX, headPx[3], CP_HD_R0_0);
        b.headSlice(8, headX, headPx[4], CP_HD_R1_4);
        b.headSlice(8, headX, headPx[5], CP_HD_R5_8);
        b.textSegments(8, sx,
                seg("Team: ", COL_MUTED, false),
                seg(pTeam, COL_ICE_HI, false));

        // Row 9: bottom slices of enlarged face (y=81..88, 3px bezel above socket rim y=92)
        b.headSlice(9, headX, headPx[6], CP_HD_R0_3);
        b.headSlice(9, headX, headPx[7], CP_HD_R4_7);
        // (Horizontal seam baked cleanly into prof_frame_460x270 between row 8 and row 10!)
        b.textSegments(10, sx,
                seg("Saldo: ", COL_MUTED, false),
                seg("$" + pBal, COL_BAL, false),
                seg("   •   Shards: ", COL_MUTED, false),
                seg(pShards, COL_ORCHID, false));
        b.textSegments(12, sx,
                seg("Kills: ", COL_MUTED, false),
                seg(String.valueOf(kills), NamedTextColor.WHITE, false),
                seg("   •   Deaths: ", COL_MUTED, false),
                seg(String.valueOf(deaths), NamedTextColor.WHITE, false),
                seg("  (KDR " + kdr + ")", COL_ORCHID_HI, false));
        b.textSegments(14, sx,
                seg("Ping: ", COL_MUTED, false),
                seg(ping + "ms", COL_ICE, false),
                seg("   •   Online: ", COL_MUTED, false),
                seg(String.valueOf(online), NamedTextColor.WHITE, false),
                seg("   •   " + playHours + " jam", COL_ICE_HI, false));
        // Subtle 80px horizontal hairline on left portrait card (placed strictly before row 16 right Status text!)
        Component leftHairline = Component.text("                    ")
                .font(FONT_DEFAULT)
                .color(TextColor.color(0x3A426B))
                .shadowColor(ShadowColor.none())
                .decoration(TextDecoration.STRIKETHROUGH, true)
                .decoration(TextDecoration.BOLD, false)
                .decoration(TextDecoration.ITALIC, false);
        b.inlineAt(16, pCenterX - 40, leftHairline, 80);
        b.textSegments(16, sx,
                seg("Status: ", COL_MUTED, false),
                seg(combatStr, combatCol, false));

        // Left portrait identity lines (placed strictly on rows 11, 13, 15 where right stat_box is open space!)
        b.textSegments(11, pCenterX - mcTextWidth(pName, true) / 2,
                seg(pName, NamedTextColor.WHITE, true));
        if (badge.glyph() != 0) {
            b.inlineAt(13, pCenterX - badge.advance() / 2, rankBadgeComp(badge), badge.advance());
        } else {
            b.textSegments(13, pCenterX - mcTextWidth(badge.fallbackText(), false) / 2,
                    seg(badge.fallbackText(), COL_ORCHID_HI, false));
        }
        b.textSegments(15, pCenterX - mcTextWidth(combatStr, false) / 2,
                seg(combatStr, combatCol, false));

        // Live survival & dimension mini-stats filling the lower portrait card cleanly (rows 17, 19, 21; all x <= 130 << button x=154)
        int hp = (int) Math.round(Math.max(0.0, player.getHealth()));
        AttributeInstance maxHpAttr = player.getAttribute(Attribute.MAX_HEALTH);
        int maxHp = maxHpAttr != null ? (int) Math.round(Math.max(1.0, maxHpAttr.getValue())) : 20;
        String hpStr = hp + "/" + maxHp;
        String lvlStr = compactInt(Math.max(0, player.getLevel()));
        String foodStr = String.valueOf(Math.max(0, player.getFoodLevel()));
        String mobStr = compactInt(Math.max(0, player.getStatistic(Statistic.MOB_KILLS)));
        World world = player.getWorld();
        String worldName = switch (world.getEnvironment()) {
            case NORMAL -> "Overworld";
            case NETHER -> "Nether";
            case THE_END -> "The End";
            default -> truncate(world.getName(), 10);
        };
        TextColor worldCol = switch (world.getEnvironment()) {
            case NORMAL -> TextColor.color(0x7EE8BA);
            case NETHER -> TextColor.color(0xFF80A0);
            case THE_END -> COL_ORCHID_HI;
            default -> COL_ICE_HI;
        };
        TextColor sepCol = TextColor.color(0x586080);

        String r17Plain = "HP " + hpStr + " • LVL " + lvlStr;
        b.textSegments(17, pCenterX - mcTextWidth(r17Plain, false) / 2,
                seg("HP ", COL_MUTED, false),
                seg(hpStr, TextColor.color(0xFF80A0), false),
                seg(" • ", sepCol, false),
                seg("LVL ", COL_MUTED, false),
                seg(lvlStr, TextColor.color(0xFFE082), false));

        String r19Plain = "Food " + foodStr + " • Mob " + mobStr;
        b.textSegments(19, pCenterX - mcTextWidth(r19Plain, false) / 2,
                seg("Food ", COL_MUTED, false),
                seg(foodStr, TextColor.color(0xF5BE78), false),
                seg(" • ", sepCol, false),
                seg("Mob ", COL_MUTED, false),
                seg(mobStr, COL_ICE_HI, false));

        String r21Plain = "Dunia: " + worldName;
        b.textSegments(21, pCenterX - mcTextWidth(r21Plain, false) / 2,
                seg("Dunia: ", COL_MUTED, false),
                seg(worldName, worldCol, false));

        // Emit honest skin source label on row 23 (left x~55 << right button hitbox x=154)
        String skinLbl = head.realSkin() ? "SKIN ASLI" : "SKIN DEFAULT";
        b.textSegments(23, pCenterX - mcTextWidth(skinLbl, false) / 2,
                seg(skinLbl, COL_MUTED, false));

        // Bottom-right 2x2 graphic tiles (exact Bedrock/Preview coords: x=144/288, y=170/204!)
        addProfTile(b, CP_PROF_SETTINGS_BASE, OFF_X + 144, 170,
                closeAndRunClick(() -> actions.runCommand(player, "settings")),
                tooltip("SETTINGS", "Pengaturan akun & preferensi"));
        addProfTile(b, CP_PROF_STATS_BASE, OFF_X + 288, 170,
                closeAndRunClick(() -> actions.runCommand(player, "stats")),
                tooltip("STATS ASLI", "Lihat statistik detail server"));
        addProfTile(b, CP_PROF_LB_BASE, OFF_X + 144, 204,
                closeAndRunClick(() -> actions.runCommand(player, "lb")),
                tooltip("LEADERBOARD", "Peringkat pemain teratas"));
        addProfTile(b, CP_PROF_TEAM_BASE, OFF_X + 288, 204,
                switchClick(() -> plugin.uiService().openTeam(player)),
                tooltip("TEAM", "Buka Menu Team & markas"));

        // Match CANVAS_W (457) to prof_frame_460x270 advance (457) so head/text/buttons align 0px inside socket & stat_box!
        Component canvas = b.build(CANVAS_W, LAST_ROW, CP_PROF_MASK);
        Component liveFooter = MM.deserialize(PlayerSnapshot.apply(plugin, player, cfg.liveStatusFormat()));
        showDialog(player, "", List.of(
                DialogBody.plainMessage(canvas, BODY_W),
                DialogBody.plainMessage(liveFooter, BODY_W)
        ), null);
    }

    private record TextSeg(String text, TextColor color, boolean bold) {}

    private static Component rankBadgeComp(PlayerSnapshot.RankBadge badge) {
        return Component.text(String.valueOf(badge.glyph()))
                .font(FONT_DEFAULT)
                .color(NamedTextColor.WHITE)
                .shadowColor(ShadowColor.none())
                .decoration(TextDecoration.BOLD, false)
                .decoration(TextDecoration.ITALIC, false);
    }

    private static TextSeg seg(String text, TextColor color, boolean bold) {
        return new TextSeg(text == null ? "" : text, color, bold);
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private static String compactInt(int v) {
        if (v >= 10000) {
            return String.format(Locale.US, "%.1fk", v / 1000.0);
        }
        return String.valueOf(v);
    }

    private static int mcCharWidth(char c) {
        return switch (c) {
            case 'i', '!', '.', ',', ':', ';', '|', '\'' -> 2;
            case 'l', '`' -> 3;
            case 'I', 't', '[', ']', ' ', '"' -> 4;
            case 'f', 'k', '(', ')', '<', '>', '{', '}' -> 5;
            case '•' -> 4;
            default -> 6;
        };
    }

    private static int mcTextWidth(String s, boolean bold) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            w += mcCharWidth(s.charAt(i)) + (bold ? 1 : 0);
        }
        return w;
    }

    private static void addProfTile(CanvasBuilder cb, int baseCp, int x, int y,
                                    ClickEvent click, HoverEvent<Component> tip) {
        cb.sprite((char) baseCp, 69, x, click, tip);
        cb.sprite((char) (baseCp + 1), 69, x + 68, click, tip);
        int startRow = y == 170 ? 19 : 23;
        int endRow = y == 170 ? 21 : 25;
        for (int r = startRow; r <= endRow; r++) {
            cb.hitRow(r, x, CP_HIT_136, 137, click, tip);
        }
    }

    public void openSpawn(Player player, boolean useCustomPack) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        if (!useCustomPack) {
            openEntriesFallback(player, "Spawn & Lokasi", "Pilih destinasi cepat Celestia Anarchy", SPAWN_ENTRIES);
            return;
        }
        CanvasBuilder b = new CanvasBuilder();
        b.sprite(CP_SPAWN_TITLE_L, 91, OFF_X + 16, null, null);
        b.sprite(CP_SPAWN_TITLE_R, 91, OFF_X + 106, null, null);
        b.button(CP_BTN_BACK, 71, OFF_X + 328, 1, 3, CP_HIT_70,
                switchClick(() -> plugin.uiService().openMain(player)), tooltip("KEMBALI", "Kembali ke /menu utama"));
        b.button(CP_BTN_CLOSE, 20, OFF_X + 405, 1, 3, CP_HIT_19, closeClick(), tooltip("TUTUP", "Tekan ESC"));

        for (int i = 0; i < SPAWN_ENTRIES.size(); i++) {
            Entry e = SPAWN_ENTRIES.get(i);
            int tx = OFF_X + 16 + (i % 2) * (198 + 12);
            int y = 52 + (i / 2) * 92;
            int cp = CP_SPAWN_BASE + i * 2;
            ClickEvent click = "warps".equals(e.id())
                    ? switchClick(() -> plugin.uiService().openWarps(player, AnarchyUiService.WarpReturn.SPAWN))
                    : closeAndRunClick(() -> actions.runCommand(player, e.id()));
            HoverEvent<Component> tip = tooltip(e.label(), e.sub());
            b.sprite((char) cp, 100, tx, click, tip);
            b.sprite((char) (cp + 1), 100, tx + 99, click, tip);
            for (int r = y / 9; r <= (y + 79) / 9; r++) {
                b.hitRow(r, tx, CP_HIT_198, 199, click, tip);
            }
        }

        Component canvas = b.build(CANVAS_W, LAST_ROW, CP_UTIL_MASK);
        Component liveFooter = MM.deserialize(PlayerSnapshot.apply(plugin, player, cfg.liveStatusFormat()));
        showDialog(player, "", List.of(
                DialogBody.plainMessage(canvas, BODY_W),
                DialogBody.plainMessage(liveFooter, BODY_W)
        ), null);
    }

    public void openWarps(Player player, boolean useCustomPack) {
        openWarps(player, useCustomPack, AnarchyUiService.WarpReturn.MAIN);
    }

    public void openWarps(Player player, boolean useCustomPack, AnarchyUiService.WarpReturn backTo) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        if (!useCustomPack) {
            openEntriesFallback(player, "Daftar Warps", "9 lokasi lengkap Celestia Anarchy", WARP_ALL_FALLBACK);
            return;
        }
        Runnable backTask = switch (backTo) {
            case SPAWN -> () -> plugin.uiService().openSpawn(player);
            case UTIL -> () -> plugin.uiService().openUtil(player);
            default -> () -> plugin.uiService().openMain(player);
        };
        String backTip = switch (backTo) {
            case SPAWN -> "Kembali ke SPAWN & LOKASI";
            case UTIL -> "Kembali ke UTILITAS";
            default -> "Kembali ke /menu utama";
        };
        CanvasBuilder b = new CanvasBuilder();
        b.sprite(CP_WARPS_TITLE_L, 91, OFF_X + 16, null, null);
        b.sprite(CP_WARPS_TITLE_R, 91, OFF_X + 106, null, null);
        b.button(CP_BTN_BACK, 71, OFF_X + 328, 1, 3, CP_HIT_70, switchClick(backTask), tooltip("KEMBALI", backTip));
        b.button(CP_BTN_CLOSE, 20, OFF_X + 405, 1, 3, CP_HIT_19, closeClick(), tooltip("TUTUP", "Tekan ESC"));

        for (int i = 0; i < WARP_ENTRIES.size(); i++) {
            Entry e = WARP_ENTRIES.get(i);
            int col = i % 2;
            int row = i / 2;
            int tx = OFF_X + 16 + col * (198 + 12);
            int y = 46 + row * 39;
            int cp = CP_WARPS_BASE + i * 2;
            ClickEvent click = closeAndRunClick(() -> actions.runCommand(player, e.id()));
            HoverEvent<Component> tip = tooltip(e.label(), e.sub());
            b.sprite((char) cp, 100, tx, click, tip);
            b.sprite((char) (cp + 1), 100, tx + 99, click, tip);
            for (int r = Math.max(1, (y + 2) / 9); r <= (y + 31) / 9; r++) {
                b.hitRow(r, tx, CP_HIT_198, 199, click, tip);
            }
        }

        // Full-width OVERWORLD bar (4x102px tiles at y=202..234, hit rows via 2x hit_204)
        ClickEvent owClick = closeAndRunClick(() -> actions.runCommand(player, "warpoverworld"));
        HoverEvent<Component> owTip = tooltip("OVERWORLD", "Portal Dunia Utama (/warp overworld)");
        for (int k = 0; k < 4; k++) {
            b.sprite((char) (CP_WARP_OVERWORLD_BASE + k), 103, OFF_X + 16 + k * 102, owClick, owTip);
        }
        for (int r = 202 / 9; r <= 233 / 9; r++) {
            b.hitRow(r, OFF_X + 16, CP_HIT_204, 205, owClick, owTip);
            b.hitRow(r, OFF_X + 220, CP_HIT_204, 205, owClick, owTip);
        }

        Component canvas = b.build(CANVAS_W, LAST_ROW, CP_UTIL_MASK);
        Component liveFooter = MM.deserialize(PlayerSnapshot.apply(plugin, player, cfg.liveStatusFormat()));
        showDialog(player, "", List.of(
                DialogBody.plainMessage(canvas, BODY_W),
                DialogBody.plainMessage(liveFooter, BODY_W)
        ), null);
    }

    public void openTeam(Player player, boolean useCustomPack) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        if (!useCustomPack) {
            openEntriesFallback(player, "Menu Team", "Kelola squad & markas DonutCore Team", TEAM_ENTRIES);
            return;
        }
        CanvasBuilder b = new CanvasBuilder();
        b.sprite(CP_TEAM_TITLE_L, 91, OFF_X + 16, null, null);
        b.sprite(CP_TEAM_TITLE_R, 91, OFF_X + 106, null, null);
        b.button(CP_BTN_BACK, 71, OFF_X + 328, 1, 3, CP_HIT_70,
                switchClick(() -> plugin.uiService().openMain(player)), tooltip("KEMBALI", "Kembali ke /menu utama"));
        b.button(CP_BTN_CLOSE, 20, OFF_X + 405, 1, 3, CP_HIT_19, closeClick(), tooltip("TUTUP", "Tekan ESC"));

        for (int k = 0; k < 4; k++) {
            b.sprite((char) (CP_TEAM_STRIP_BASE + k), 103, OFF_X + 16 + k * 102, null, null);
        }

        for (int i = 0; i < TEAM_ENTRIES.size(); i++) {
            Entry e = TEAM_ENTRIES.get(i);
            int tx = OFF_X + 16 + (i % 2) * (198 + 12);
            int y = 86 + (i / 2) * 78;
            int cp = CP_TEAM_BASE + i * 2;
            ClickEvent click = closeAndRunClick(() -> actions.runCommand(player, e.id()));
            HoverEvent<Component> tip = tooltip(e.label(), e.sub());
            b.sprite((char) cp, 100, tx, click, tip);
            b.sprite((char) (cp + 1), 100, tx + 99, click, tip);
            for (int r = y / 9; r <= (y + 67) / 9; r++) {
                b.hitRow(r, tx, CP_HIT_198, 199, click, tip);
            }
        }

        Component canvas = b.build(CANVAS_W, LAST_ROW, CP_UTIL_MASK);
        Component liveFooter = MM.deserialize(PlayerSnapshot.apply(plugin, player,
                "<#94BCFC>Team: <#C6DEFF>{team}   <dark_gray>•   <#9A9CBA>{online} Online   <dark_gray>•   {combat}"));
        showDialog(player, "", List.of(
                DialogBody.plainMessage(canvas, BODY_W),
                DialogBody.plainMessage(liveFooter, BODY_W)
        ), null);
    }

    public void openHub(Player player, boolean useCustomPack) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        if (!useCustomPack) {
            Component msg = MM.deserialize(PlayerSnapshot.apply(plugin, player,
                    "<#DC5CEB><bold>Pindah ke Server " + cfg.hubServer() + "?</bold>\n"
                            + "<#9A9CBA>Saldo, Shards & progres tersimpan otomatis.\n"
                            + "<#9A9CBA>Ping: <#94BCFC>{ping}ms <dark_gray>• <#9A9CBA>Status: {combat}"));
            List<ActionButton> btns = List.of(
                    actionBtn("PINDAH KE HUB", COL_ORCHID, () -> actions.connectHub(player)),
                    switchBtn("BATAL", COL_ICE, () -> plugin.uiService().openMain(player))
            );
            showDialog(player, "Pindah ke Hub", List.of(DialogBody.plainMessage(msg, 320)), btns);
            return;
        }
        CanvasBuilder b = new CanvasBuilder();
        b.sprite(CP_HUB_TITLE_L, 91, OFF_X + 16, null, null);
        b.sprite(CP_HUB_TITLE_R, 91, OFF_X + 106, null, null);
        b.button(CP_BTN_BACK, 71, OFF_X + 328, 1, 3, CP_HIT_70,
                switchClick(() -> plugin.uiService().openMain(player)), tooltip("KEMBALI", "Kembali ke /menu utama"));
        b.button(CP_BTN_CLOSE, 20, OFF_X + 405, 1, 3, CP_HIT_19, closeClick(), tooltip("TUTUP", "Tekan ESC"));

        for (int k = 0; k < 4; k++) {
            b.sprite((char) (CP_HUB_BANNER_BASE + k), 103, OFF_X + 16 + k * 102, null, null);
        }

        ClickEvent confirmClick = closeAndRunClick(() -> actions.connectHub(player));
        HoverEvent<Component> confirmTip = tooltip("PINDAH KE HUB", "Sambungkan ke server " + cfg.hubServer());
        b.sprite(CP_HUB_CONFIRM_L, 100, OFF_X + 16, confirmClick, confirmTip);
        b.sprite(CP_HUB_CONFIRM_R, 100, OFF_X + 115, confirmClick, confirmTip);
        for (int r = 164 / 9; r <= 209 / 9; r++) {
            b.hitRow(r, OFF_X + 16, CP_HIT_198, 199, confirmClick, confirmTip);
        }

        ClickEvent cancelClick = switchClick(() -> plugin.uiService().openMain(player));
        HoverEvent<Component> cancelTip = tooltip("BATAL", "Tetap di server Anarchy");
        b.sprite(CP_HUB_CANCEL_L, 100, OFF_X + 226, cancelClick, cancelTip);
        b.sprite(CP_HUB_CANCEL_R, 100, OFF_X + 325, cancelClick, cancelTip);
        for (int r = 164 / 9; r <= 209 / 9; r++) {
            b.hitRow(r, OFF_X + 226, CP_HIT_198, 199, cancelClick, cancelTip);
        }

        Component canvas = b.build(CANVAS_W, LAST_ROW, CP_UTIL_MASK);
        Component liveFooter = MM.deserialize(PlayerSnapshot.apply(plugin, player,
                "<#9A9CBA>Tujuan: <#DC5CEB>" + cfg.hubServer() + "   <dark_gray>•   <#94BCFC>{ping}ms   <dark_gray>•   {combat}"));
        showDialog(player, "", List.of(
                DialogBody.plainMessage(canvas, BODY_W),
                DialogBody.plainMessage(liveFooter, BODY_W)
        ), null);
    }

    public void openRules(Player player) {
        openRules(player, plugin.hasLoadedPack(player.getUniqueId()));
    }

    public void openRules(Player player, boolean useCustomPack) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        if (!useCustomPack) {
            TextComponent.Builder body = Component.text();
            List<String> lines = cfg.rulesLines();
            for (int i = 0; i < lines.size(); i++) {
                if (i > 0) {
                    body.append(Component.newline());
                }
                body.append(MM.deserialize(PlayerSnapshot.apply(plugin, player, lines.get(i))));
            }
            ActionButton back = switchBtn("« Kembali ke /menu", COL_ICE, () -> plugin.uiService().openMain(player));
            showDialog(player, "Info & Fitur — " + cfg.title(), List.of(DialogBody.plainMessage(body.build(), 340)), List.of(back));
            return;
        }

        CanvasBuilder b = new CanvasBuilder();
        b.sprite(CP_INFO_TITLE_L, 91, OFF_X + 16, null, null);
        b.sprite(CP_INFO_TITLE_R, 91, OFF_X + 106, null, null);
        b.button(CP_BTN_BACK, 71, OFF_X + 328, 1, 3, CP_HIT_70,
                switchClick(() -> plugin.uiService().openMain(player)), tooltip("KEMBALI", "Kembali ke /menu utama"));
        b.button(CP_BTN_CLOSE, 20, OFF_X + 405, 1, 3, CP_HIT_19, closeClick(), tooltip("TUTUP", "Tekan ESC"));

        for (int k = 0; k < 4; k++) {
            b.sprite((char) (CP_INFO_STRIP_BASE + k), 103, OFF_X + 16 + k * 102, null, null);
        }

        for (int i = 0; i < INFO_ENTRIES.size(); i++) {
            Entry e = INFO_ENTRIES.get(i);
            int col = i % 2;
            int row = i / 2;
            int tx = OFF_X + 16 + col * (198 + 12);
            int y = 98 + row * 48;
            int cp = CP_INFO_BASE + i * 2;
            ClickEvent click = closeAndRunClick(() -> actions.runCommand(player, e.id()));
            HoverEvent<Component> tip = tooltip(e.label(), e.sub());
            b.sprite((char) cp, 100, tx, click, tip);
            b.sprite((char) (cp + 1), 100, tx + 99, click, tip);
            for (int r = y / 9; r <= (y + 41) / 9; r++) {
                b.hitRow(r, tx, CP_HIT_198, 199, click, tip);
            }
        }

        Component canvas = b.build(CANVAS_W, LAST_ROW, CP_UTIL_MASK);
        Component liveFooter = MM.deserialize(PlayerSnapshot.apply(plugin, player, cfg.liveStatusFormat()));
        showDialog(player, "", List.of(
                DialogBody.plainMessage(canvas, BODY_W),
                DialogBody.plainMessage(liveFooter, BODY_W)
        ), null);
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

    private ActionButton switchBtn(String label, TextColor color, Runnable task) {
        return ActionButton.builder(Component.text(label, color))
                .width(120)
                .action(DialogAction.customClick((view, audience) -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (p.isOnline()) {
                                task.run();
                            }
                        }, 1L);
                    }
                }, SINGLE_USE))
                .build();
    }

    private void openEntriesFallback(Player player, String title, String desc, List<Entry> entries) {
        TextComponent.Builder body = Component.text();
        body.append(Component.text(desc, COL_ICE, TextDecoration.BOLD));
        List<ActionButton> buttons = new ArrayList<>();
        for (Entry e : entries) {
            buttons.add(actionBtn(e.label(), NamedTextColor.WHITE, () -> actions.runCommand(player, e.id())));
        }
        buttons.add(switchBtn("« Kembali ke /menu", COL_ORCHID, () -> plugin.uiService().openMain(player)));
        showDialog(player, title, List.of(DialogBody.plainMessage(body.build(), 320)), buttons);
    }

    private void openUtilFallback(Player player) {
        TextComponent.Builder body = Component.text();
        body.append(Component.text("Utilitas Celestia Anarchy", COL_ICE, TextDecoration.BOLD));
        List<ActionButton> buttons = new ArrayList<>();
        for (Entry e : UTILS) {
            buttons.add(actionBtn(e.label(), NamedTextColor.WHITE, () -> actions.runCommand(player, e.id())));
        }
        if (plugin.anarchyConfig().tpaEnabled()) {
            buttons.add(switchBtn("⇄ TPA & REQUEST", COL_ICE_HI, () -> plugin.uiService().openTpaMenu(player)));
        }
        buttons.add(switchBtn("« Kembali ke /menu", COL_ORCHID, () -> plugin.uiService().openMain(player)));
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
        buttons.add(switchBtn("SPAWN", COL_ICE, () -> plugin.uiService().openSpawn(player)));
        buttons.add(switchBtn("TEAM", COL_ICE, () -> plugin.uiService().openTeam(player)));
        buttons.add(switchBtn("PROFIL", COL_ICE, () -> plugin.uiService().openProfile(player)));
        buttons.add(switchBtn("UTILITAS", COL_ICE, () -> plugin.uiService().openUtil(player)));
        buttons.add(switchBtn("KE HUB", COL_ORCHID, () -> plugin.uiService().openHub(player)));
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
        Component headerTitle = (titleText == null || titleText.isEmpty())
                ? Component.empty()
                : Component.text(titleText, COL_SUBTLE);
        Dialog dialog = Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(headerTitle)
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

        void inlineAt(int row, int x, Component comp, int advance) {
            line(row).addComponent(comp, advance, x);
        }

        void headSlice(int row, int headX, int[] rgbRow, char sliceCp) {
            Line ln = line(row);
            for (int c = 0; c < PlayerHeadCache.HEAD_SIZE; c++) {
                ln.addHeadPixel(sliceCp, headX + c * 4, TextColor.color(rgbRow[c] & 0x00FFFFFF));
            }
        }

        void textSegments(int row, int x, TextSeg... segments) {
            Line ln = line(row);
            int curX = x;
            for (TextSeg s : segments) {
                if (s.text.isEmpty()) {
                    continue;
                }
                int w = mcTextWidth(s.text, s.bold);
                Component comp = Component.text(s.text)
                        .font(FONT_DEFAULT)
                        .color(s.color)
                        .decoration(TextDecoration.BOLD, s.bold)
                        .decoration(TextDecoration.ITALIC, false);
                ln.addComponent(comp, w, curX);
                curX += w;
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
                if (ln.used && ln.maxCursor + ANCHOR_ADV > maxW) {
                    maxW = ln.maxCursor + ANCHOR_ADV;
                }
            }
            int anchorX = maxW - ANCHOR_ADV;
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
                    ln.addAnchor(anchorX);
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

        void addComponent(Component comp, int advance, int x) {
            used = true;
            moveTo(x);
            buf.append(comp);
            cursor += advance;
            if (cursor > maxCursor) {
                maxCursor = cursor;
            }
        }

        // Draws one 4px-wide vertical-slice glyph tinted to exact RGB, canceling MC's +1 gap via \uEB10 (-1).
        void addHeadPixel(char cp, int x, TextColor color) {
            used = true;
            moveTo(x);
            buf.append(Component.text(String.valueOf(cp))
                    .font(FONT_CANVAS)
                    .color(color)
                    .shadowColor(ShadowColor.none())
                    .decoration(TextDecoration.BOLD, false)
                    .decoration(TextDecoration.ITALIC, false));
            buf.append(Component.text("\uEB10")
                    .font(FONT_SPACE)
                    .decoration(TextDecoration.BOLD, false)
                    .decoration(TextDecoration.ITALIC, false));
            cursor += 4;
            if (cursor > maxCursor) {
                maxCursor = cursor;
            }
        }

        // Inert invisible FONT_CANVAS glyph (hit_19.png, alpha=1/255, height=9, ascent=7, adv=20)
        // pinned at x=maxW-20 so every line has exact rendered width=457 without trailing FONT_SPACE.
        void addAnchor(int x) {
            used = true;
            moveTo(x);
            buf.append(Component.text(String.valueOf(CP_HIT_19))
                    .font(FONT_CANVAS)
                    .color(NamedTextColor.WHITE)
                    .shadowColor(ShadowColor.none())
                    .decoration(TextDecoration.BOLD, false)
                    .decoration(TextDecoration.ITALIC, false));
            cursor += ANCHOR_ADV;
            if (cursor > maxCursor) {
                maxCursor = cursor;
            }
        }
    }
}
