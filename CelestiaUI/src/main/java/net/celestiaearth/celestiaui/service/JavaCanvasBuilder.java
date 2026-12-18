package net.celestiaearth.celestiaui.service;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.ObjectContents;
import org.bukkit.OfflinePlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.function.IntFunction;

/**
 * Pixel-exact layout builder for Java 1.21.11 Paper Dialog {@code plain_message} bodies.
 *
 * Uses two isolated fonts shipped in CelestiaUI-Java-RP.zip (never touching minecraft:default):
 *   - {@code celestiaearth:space}: signed power-of-two pixel advances (+-1..+-512)
 *   - {@code celestiaearth:canvas}: pre-baked obsidian sheets, banner cards, pill tabs,
 *     split rows, confirm buttons, and 24 original 9x9/18x18 pixel-art icons at fixed ascents.
 *
 * All sprites are emitted on line 0 in paint order; all labels use native {@code minecraft:default}
 * aligned to exact 9px line rows (so zero ascii.png texture duplication is needed and every
 * language/player name renders crisply). Every used line ends at the same x cursor so
 * FocusableTextWidget's per-line centering keeps every element pixel-locked.
 *
 * In Java 1.21.11+, ActiveTextCollector hit-tests drawn bitmap glyphs by their rendered bounds
 * and displays the pointing-hand cursor over clickable glyphs.
 */
public final class JavaCanvasBuilder {
    public static final int LINE_HEIGHT = 9;
    public static final int GRID_WIDTH = 576;
    public static final int GRID2_HEIGHT = 302;
    public static final int GRID1_HEIGHT = 194;
    public static final int SPLIT_WIDTH = 576;
    public static final int SPLIT_HEIGHT = 300;
    public static final int PROFILE_HEIGHT = 288;
    public static final int CONFIRM_WIDTH = 408;
    public static final int CONFIRM_HEIGHT = 148;

    public static final int ACC_GREEN = 0;
    public static final int ACC_BLUE = 1;
    public static final int ACC_AMBER = 2;
    public static final int ACC_SLATE = 3;
    public static final int ACC_EARTH = 4;

    // 24 icon indices matching assets/celestiaearth/textures/font/canvas/ic_*.png
    public static final int IC_STAR = 0;
    public static final int IC_COIN = 1;
    public static final int IC_GEM = 2;
    public static final int IC_SHIELD = 3;
    public static final int IC_FLAG = 4;
    public static final int IC_SWORD = 5;
    public static final int IC_PICK = 6;
    public static final int IC_VOTE = 7;
    public static final int IC_KD = 8;
    public static final int IC_COMPASS = 9;
    public static final int IC_GLOBE = 10;
    public static final int IC_LEAF = 11;
    public static final int IC_PIN = 12;
    public static final int IC_BOOK = 13;
    public static final int IC_USER = 14;
    public static final int IC_BAG = 15;
    public static final int IC_PEARL = 16;
    public static final int IC_GEAR = 17;
    public static final int IC_CHEST = 18;
    public static final int IC_HOME = 19;
    public static final int IC_HEART = 20;
    public static final int IC_MAIL = 21;
    public static final int IC_PAPER = 22;
    public static final int IC_CROWN = 23;

    public static final TextColor COL_BRIGHT = TextColor.color(0xF3EFE8);
    public static final TextColor COL_PRI = TextColor.color(0xDDD6C9);
    public static final TextColor COL_MUTED = TextColor.color(0x9A9184);
    public static final TextColor COL_DIM = TextColor.color(0x635C52);
    public static final TextColor COL_BAR_TXT = TextColor.color(0xDDD6C9);
    public static final TextColor COL_GREEN = TextColor.color(0x82B088);
    public static final TextColor COL_BLUE = TextColor.color(0x89A8C2);
    public static final TextColor COL_AMBER = TextColor.color(0xDDA654);
    public static final TextColor COL_SLATE = TextColor.color(0xF3EFE8);
    public static final TextColor COL_ROSE = TextColor.color(0xC98270);

    private static final ShadowColor TEXT_SHADOW = ShadowColor.shadowColor(0xC4080706);

    private static final Key FONT_DEFAULT = Key.key("minecraft", "default");
    private static final Key FONT_SPACE = Key.key("celestiaearth", "space");
    private static final Key FONT_CANVAS = Key.key("celestiaearth", "canvas");
    private static final Key FONT_TEXT = Key.key("celestiaearth", "text");
    private static final Key FONT_TEXT_BOLD = Key.key("celestiaearth", "text_bold");

    private static volatile boolean customFontEnabled = true;

    public static void setCustomFontEnabled(boolean enabled) {
        customFontEnabled = enabled;
    }

    public static boolean isCustomFontEnabled() {
        return customFontEnabled;
    }

    private static final char CP_GRID2_BASE = '\uE100';   // 3x2 tiles (192x151)
    private static final char CP_GRID1_BASE = '\uE106';   // 3x1 tiles (192x194)
    private static final char CP_SPLIT_BASE = '\uE109';   // 3x2 tiles (192x150)
    private static final char CP_PROFILE_BASE = '\uE400'; // 3x2 tiles (192x144)
    private static final char CP_CONFIRM_BASE = '\uE406'; // 2x1 tiles (204x148)
    // Opaque #11100E line-0 backdrop masks (ascent 11) hiding FocusableTextWidget's 1px white outline
    private static final char CP_MASK_594X324 = '\uE410'; // grid2 & split (35 lines, widget_h 323)
    private static final char CP_MASK_594X216 = '\uE411'; // grid1         (23 lines, widget_h 215)
    private static final char CP_MASK_594X315 = '\uE412'; // profile       (34 lines, widget_h 314)
    private static final char CP_MASK_426X170 = '\uE413'; // confirm       (18 lines, widget_h 170)
    private static final char CP_DOT_ONLINE = '\uE113';
    private static final char CP_DOT_OFFLINE = '\uE114';
    private static final char CP_TAB_IDLE = '\uE110';
    private static final char CP_TAB_ACTIVE = '\uE111';
    private static final char CP_CLOSE = '\uE112';
    private static final char CP_PG_BTN = '\uE130';
    private static final char CP_PG_DIM = '\uE131';
    private static final char CP_CONFIRM_GREEN = '\uE170';
    private static final char CP_CONFIRM_SLATE = '\uE171';

    private static final int[] TAB_X = {322, 375, 428, 481};
    private static final String[] TAB_KEYS = {"menu", "profile", "map", "settings"};
    private static final String[] TAB_LABELS = {"Menu", "Profil", "Peta", "Atur"};
    private static final String[] TAB_TIPS = {
            "Buka Menu Cepat (/cmenu)",
            "Buka Paspor Pemain (/profile)",
            "Buka Peta Dunia (/cmap)",
            "Buka Pengaturan UI (/csettings)"
    };
    private static final int[] CARD_X = {20, 203, 386};

    public record Seg(String text, TextColor color, boolean bold) {
        public static Seg of(String text, TextColor color) {
            return new Seg(text, color, false);
        }

        public static Seg bold(String text, TextColor color) {
            return new Seg(text, color, true);
        }
    }

    public record CardSpec(
            int accent,
            int icon,
            String title,
            String subtitle,
            TextColor subtitleColor,
            String buttonLabel,
            ClickEvent click,
            HoverEvent<Component> hover
    ) {
        public CardSpec(
                int accent,
                int icon,
                String title,
                String subtitle,
                String buttonLabel,
                ClickEvent click,
                HoverEvent<Component> hover
        ) {
            this(accent, icon, title, subtitle, null, buttonLabel, click, hover);
        }
    }

    public record KpiSpec(String label, String value, TextColor valueColor) {
    }

    public record RowSpec(
            int accent,
            int icon,
            String label,
            ClickEvent click,
            HoverEvent<Component> hover
    ) {
    }

    public record TabHooks(
            ClickEvent menu,
            ClickEvent profile,
            ClickEvent map,
            ClickEvent settings,
            ClickEvent close
    ) {
        ClickEvent forIndex(int idx) {
            return switch (idx) {
                case 0 -> menu;
                case 1 -> profile;
                case 2 -> map;
                case 3 -> settings;
                default -> null;
            };
        }
    }

    private final TreeMap<Integer, Line> lines = new TreeMap<>();

    public JavaCanvasBuilder() {
        lines.put(0, new Line());
    }

    private Line line(int row) {
        return lines.computeIfAbsent(row, ignored -> new Line());
    }

    public void sprite(char cp, int advance, int x, ClickEvent click, HoverEvent<Component> hover) {
        line(0).addSprite(cp, advance, x, click, hover);
    }

    public void text(int x, int row, String s, TextColor color, boolean bold, ClickEvent click, HoverEvent<Component> hover) {
        if (s == null || s.isEmpty()) {
            return;
        }
        line(row).addText(x, s, color, bold, click, hover);
    }

    public void text(int x, int row, String s, TextColor color, boolean bold) {
        text(x, row, s, color, bold, null, null);
    }

    public void centered(int x, int w, int row, String s, TextColor color, boolean bold, ClickEvent click, HoverEvent<Component> hover) {
        if (s == null || s.isEmpty()) {
            return;
        }
        int vis = visibleWidth(s, bold);
        text(x + Math.max(0, (w - vis) / 2), row, s, color, bold, click, hover);
    }

    public void segments(int x, int row, List<Seg> segs, int maxWidth) {
        int cx = x;
        int remain = maxWidth;
        Line ln = line(row);
        for (Seg seg : segs) {
            if (remain <= 0) {
                break;
            }
            if (seg.text() == null || seg.text().isEmpty()) {
                continue;
            }
            String part = fit(seg.text(), remain, seg.bold());
            if (part.isEmpty()) {
                continue;
            }
            ln.addText(cx, part, seg.color(), seg.bold(), null, null);
            int adv = advanceWidth(part, seg.bold());
            cx += adv;
            remain -= adv;
        }
    }

    public void playerHead(int x, int row, OfflinePlayer target) {
        if (target == null) {
            return;
        }
        Component head = Component.object(ObjectContents.playerHead().skin(target).build())
                .color(NamedTextColor.WHITE)
                .shadowColor(ShadowColor.none());
        line(row).addRaw(x, head, 8);
    }

    public Component build(int targetWidth, int totalHeight) {
        return build(targetWidth, totalHeight, '\0');
    }

    public Component build(int targetWidth, int totalHeight, char maskCp) {
        int maxW = targetWidth;
        for (Line ln : lines.values()) {
            if (ln.used && ln.maxCursor > maxW) {
                maxW = ln.maxCursor;
            }
        }
        int lastRow = Math.max(lines.lastKey(), Math.max(1, (totalHeight + LINE_HEIGHT - 1) / LINE_HEIGHT) - 1);
        TextComponent.Builder root = Component.text()
                .color(NamedTextColor.WHITE)
                .shadowColor(ShadowColor.none())
                .decoration(TextDecoration.BOLD, false)
                .decoration(TextDecoration.ITALIC, false);
        if (maskCp != '\0') {
            // Standalone opaque #11100E backdrop glyph on line 0 (ascent 11, no click/hover)
            // matching exact plain_message width so FocusableTextWidget's white outline sits behind it.
            root.append(Component.text(String.valueOf(maskCp))
                    .font(FONT_CANVAS)
                    .color(NamedTextColor.WHITE)
                    .shadowColor(ShadowColor.none())
                    .decoration(TextDecoration.BOLD, false)
                    .decoration(TextDecoration.ITALIC, false));
            root.append(Component.newline());
        }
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

    // -------------------------------------------------------------------------
    // High-level Warm Charcoal & Brass layouts (v2.0.0, 576px tiled sheets)
    // -------------------------------------------------------------------------

    private void drawTiledSheet(char baseCp, int cols, int rows, int tileW) {
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                sprite((char) (baseCp + r * cols + c), tileW + 1, c * tileW, null, null);
            }
        }
    }

    public static Component renderCardGrid(
            String title,
            String subtitle,
            String activeTab,
            List<CardSpec> allCards,
            int page,
            List<Seg> infoLine1,
            List<Seg> infoLine2,
            TabHooks tabs,
            IntFunction<ClickEvent> onPage
    ) {
        int pageSize = 6;
        int totalPages = Math.max(1, (allCards.size() + pageSize - 1) / pageSize);
        int safePage = Math.max(0, Math.min(page, totalPages - 1));
        int from = safePage * pageSize;
        int to = Math.min(allCards.size(), from + pageSize);
        List<CardSpec> slice = allCards.subList(from, to);
        boolean twoRow = allCards.size() > 3;
        int height = twoRow ? GRID2_HEIGHT : GRID1_HEIGHT;

        JavaCanvasBuilder b = new JavaCanvasBuilder();
        if (twoRow) {
            b.drawTiledSheet(CP_GRID2_BASE, 3, 2, 192);
        } else {
            b.drawTiledSheet(CP_GRID1_BASE, 3, 1, 192);
        }
        b.drawHeaderTabs(activeTab, tabs);

        // Card sprites (170x96, advance 171) on line 0
        for (int i = 0; i < slice.size(); i++) {
            CardSpec c = slice.get(i);
            int col = i % 3;
            int row = i / 3;
            int cx = CARD_X[col];
            int acc = clampAccent(c.accent());
            char cardCp = (char) (0xE120 + row * 8 + acc);
            b.sprite(cardCp, 171, cx, c.click(), c.hover());
        }
        // 16x16 native icons centered inside 24x24 basalt medallion (cx + 77)
        for (int i = 0; i < slice.size(); i++) {
            CardSpec c = slice.get(i);
            int col = i % 3;
            int row = i / 3;
            int cx = CARD_X[col];
            int icon = clampIcon(c.icon());
            char icCp = (char) ((row == 0 ? 0xE200 : 0xE220) + icon);
            b.sprite(icCp, 17, cx + 77, c.click(), c.hover());
        }

        // Pagination sprites (22x16 at y=265, text on row 30) on two-row sheets with > 1 page
        if (twoRow && totalPages > 1) {
            boolean hasPrev = safePage > 0;
            boolean hasNext = safePage + 1 < totalPages;
            ClickEvent prevClick = hasPrev ? onPage.apply(safePage - 1) : null;
            ClickEvent nextClick = hasNext ? onPage.apply(safePage + 1) : null;
            HoverEvent<Component> prevHover = hasPrev ? tooltip("Halaman sebelumnya") : null;
            HoverEvent<Component> nextHover = hasNext ? tooltip("Halaman berikutnya") : null;
            b.sprite(hasPrev ? CP_PG_BTN : CP_PG_DIM, 23, 452, prevClick, prevHover);
            b.sprite(hasNext ? CP_PG_BTN : CP_PG_DIM, 23, 522, nextClick, nextHover);
            b.centered(452, 22, 30, "\u2039", hasPrev ? COL_BRIGHT : COL_DIM, true, prevClick, prevHover);
            b.centered(474, 48, 30, (safePage + 1) + " / " + totalPages, COL_MUTED, true, null, null);
            b.centered(522, 22, 30, "\u203A", hasNext ? COL_BRIGHT : COL_DIM, true, nextClick, nextHover);
        }

        // Clean single-line executive header title (row 1, tabs at x=322..529)
        b.text(20, 1, fit(title, 290, true), COL_BRIGHT, true);

        // Card text (row 0 -> 10/11/13, row 1 -> 22/23/25)
        for (int i = 0; i < slice.size(); i++) {
            CardSpec c = slice.get(i);
            int col = i % 3;
            int row = i / 3;
            int cx = CARD_X[col];
            int baseRow = row == 0 ? 10 : 22;
            boolean featured = c.accent() == ACC_AMBER;
            b.centered(cx + 8, 154, baseRow, fit(c.title(), 152, true), COL_BRIGHT, true, c.click(), c.hover());
            if (c.subtitle() != null && !c.subtitle().isBlank()) {
                TextColor subCol = c.subtitleColor() != null ? c.subtitleColor() : COL_MUTED;
                b.centered(cx + 8, 154, baseRow + 1, fit(c.subtitle(), 152, false), subCol, false, c.click(), c.hover());
            }
            String btnLbl = (c.buttonLabel() == null || c.buttonLabel().isBlank()) ? "BUKA" : c.buttonLabel();
            boolean disabledCta = "TUNGGU".equalsIgnoreCase(btnLbl);
            TextColor btnCol = disabledCta ? COL_DIM : (featured ? COL_AMBER : COL_BAR_TXT);
            b.centered(cx + 8, 154, baseRow + 3, btnLbl, btnCol, featured, c.click(), c.hover());
        }

        // Bottom info strip text
        int infoRow = twoRow ? 29 : 17;
        int infoMaxW = (twoRow && totalPages > 1) ? 406 : 512;
        if (infoLine1 != null && !infoLine1.isEmpty()) {
            b.segments(32, infoRow, infoLine1, infoMaxW);
        }
        if (infoLine2 != null && !infoLine2.isEmpty()) {
            b.segments(32, infoRow + 1, infoLine2, infoMaxW);
        }

        return b.build(GRID_WIDTH, height, twoRow ? CP_MASK_594X324 : CP_MASK_594X216);
    }

    public static Component renderSplit(
            String title,
            String subtitle,
            String activeTab,
            OfflinePlayer headerHead,
            List<List<Seg>> leftLines,
            List<RowSpec> rows,
            TabHooks tabs
    ) {
        JavaCanvasBuilder b = new JavaCanvasBuilder();
        b.drawTiledSheet(CP_SPLIT_BASE, 3, 2, 192);
        b.drawHeaderTabs(activeTab, tabs);

        int count = Math.min(9, rows.size());
        for (int r = 0; r < count; r++) {
            RowSpec row = rows.get(r);
            int acc = clampRowAccent(row.accent());
            char rowCp = (char) (0xE140 + r * 4 + acc);
            b.sprite(rowCp, 189, 368, row.click(), row.hover());
        }
        for (int r = 0; r < count; r++) {
            RowSpec row = rows.get(r);
            int icon = clampIcon(row.icon());
            char icCp = (char) (0xE240 + r * 32 + icon);
            b.sprite(icCp, 10, 376, row.click(), row.hover());
        }

        b.text(20, 1, fit(title, 290, true), COL_BRIGHT, true);

        // Left scrollable-safe fixed panel (x=20..355, y=44..283 -> 24 lines on rows 6..29)
        int maxLines = Math.min(24, leftLines.size());
        if (headerHead != null) {
            b.playerHead(32, 6, headerHead);
        }
        for (int i = 0; i < maxLines; i++) {
            int lx = (i == 0 && headerHead != null) ? 43 : 32;
            int lw = (i == 0 && headerHead != null) ? 301 : 312;
            List<Seg> segs = leftLines.get(i);
            if (segs != null && !segs.isEmpty()) {
                b.segments(lx, 6 + i, segs, lw);
            }
        }

        // Right action row labels (row 6 + r * 3)
        for (int r = 0; r < count; r++) {
            RowSpec row = rows.get(r);
            boolean active = row.accent() == ACC_AMBER;
            TextColor col = active ? COL_BRIGHT : COL_PRI;
            b.text(391, 6 + r * 3, fit(row.label(), 156, active), col, active, row.click(), row.hover());
        }

        b.centered(0, SPLIT_WIDTH, 32, "Klik aksi di kanan  ·  Tab kanan atas pindah menu  ·  ESC tutup", COL_DIM, false, null, null);
        return b.build(SPLIT_WIDTH, SPLIT_HEIGHT, CP_MASK_594X324);
    }

    /**
     * Dedicated /profile Passport layout (576x288): panoramic hero banner + 8x8 live player head
     * brass crest + status dot + 8 uniform recessed KPI wells + 2x3 pixel-flush mini action cards.
     */
    public static Component renderProfile(
            String title,
            String subtitle,
            String activeTab,
            OfflinePlayer target,
            boolean online,
            String playerName,
            List<Seg> rankAndTag,
            List<Seg> statusLine,
            List<KpiSpec> kpis,
            List<CardSpec> allCards,
            int page,
            TabHooks tabs,
            IntFunction<ClickEvent> onPage
    ) {
        int pageSize = 6;
        int totalPages = Math.max(1, (allCards.size() + pageSize - 1) / pageSize);
        int safePage = Math.max(0, Math.min(page, totalPages - 1));
        int from = safePage * pageSize;
        int to = Math.min(allCards.size(), from + pageSize);
        List<CardSpec> slice = allCards.subList(from, to);

        JavaCanvasBuilder b = new JavaCanvasBuilder();
        b.drawTiledSheet(CP_PROFILE_BASE, 3, 2, 192);
        b.drawHeaderTabs(activeTab, tabs);

        // Online/offline 4x4 indicator dot at bottom-right of 18x18 brass avatar frame (47, 73)
        b.sprite(online ? CP_DOT_ONLINE : CP_DOT_OFFLINE, 5, 47, null, null);

        // 2x3 mini banner action cards (93x65, advance 94) on line 0
        for (int i = 0; i < slice.size(); i++) {
            CardSpec c = slice.get(i);
            int col = i % 2;
            int row = i / 2;
            int px = 362 + col * 101;
            int acc = clampAccent(c.accent());
            char cardCp = (char) (0xE180 + row * 8 + acc);
            b.sprite(cardCp, 94, px, c.click(), c.hover());
        }
        // 16x16 native card icons centered inside 22x22 medallion (px + 38)
        for (int i = 0; i < slice.size(); i++) {
            CardSpec c = slice.get(i);
            int col = i % 2;
            int row = i / 2;
            int px = 362 + col * 101;
            int icon = clampIcon(c.icon());
            char icCp = (char) (0xE360 + row * 32 + icon);
            b.sprite(icCp, 17, px + 38, c.click(), c.hover());
        }

        // Clean single-line header title
        b.text(20, 1, fit(title, 290, true), COL_BRIGHT, true);

        // Hero banner: live 8x8 player head (row 7, x=37 -> centered in 18x18 frame at (32, 58))
        b.playerHead(37, 7, target);
        // Player name on row 6 (y=54..60) & rank badge on row 8 (y=72..82, 13px badge draws 69..81 -> 8px gap!)
        String fitName = fit(playerName, 274, true);
        HoverEvent<Component> nameHover = fitName.equals(playerName) ? null : tooltip(playerName);
        b.text(58, 6, fitName, COL_BRIGHT, true, null, nameHover);
        if (rankAndTag != null && !rankAndTag.isEmpty()) {
            b.segments(58, 8, rankAndTag, 274);
        }
        if (statusLine != null && !statusLine.isEmpty()) {
            b.segments(32, 11, statusLine, 302);
        }

        // 8 uniform recessed KPI wells (158x32, 2 cols x 4 rows; text starts at tx + 31)
        int kpiCount = Math.min(8, kpis.size());
        for (int i = 0; i < kpiCount; i++) {
            KpiSpec k = kpis.get(i);
            int col = i % 2;
            int row = i / 2;
            int textX = 20 + col * 168 + 31;
            int lblRow = 15 + row * 4;
            int valRow = 16 + row * 4;
            String rawVal = k.value() == null ? "-" : k.value();
            String fitVal = fit(rawVal, 120, true);
            HoverEvent<Component> kh = fitVal.equals(rawVal)
                    ? null
                    : tooltip(k.label(), k.valueColor(), rawVal);
            b.text(textX, lblRow, fit(k.label(), 120, false), COL_MUTED, false, null, kh);
            b.text(textX, valRow, fitVal, k.valueColor(), true, null, kh);
        }

        // Right column label & optional inline pagination (row 5)
        b.text(362, 5, "AKSI CEPAT", COL_MUTED, true);
        if (totalPages > 1) {
            boolean hasPrev = safePage > 0;
            boolean hasNext = safePage + 1 < totalPages;
            b.text(516, 5, "\u2039", hasPrev ? COL_BRIGHT : COL_DIM, true,
                    hasPrev ? onPage.apply(safePage - 1) : null,
                    hasPrev ? tooltip("Aksi sebelumnya") : null);
            b.centered(523, 24, 5, (safePage + 1) + "/" + totalPages, COL_MUTED, false, null, null);
            b.text(548, 5, "\u203A", hasNext ? COL_BRIGHT : COL_DIM, true,
                    hasNext ? onPage.apply(safePage + 1) : null,
                    hasNext ? tooltip("Aksi berikutnya") : null);
        }

        // 2x3 mini banner card text (row 0 -> 11/12, row 1 -> 19/20, row 2 -> 27/28)
        for (int i = 0; i < slice.size(); i++) {
            CardSpec c = slice.get(i);
            int col = i % 2;
            int row = i / 2;
            int px = 362 + col * 101;
            int titleRow = 11 + row * 8;
            b.centered(px + 4, 85, titleRow, fit(c.title(), 85, true), COL_BRIGHT, true, c.click(), c.hover());
            if (c.subtitle() != null && !c.subtitle().isBlank()) {
                b.centered(px + 4, 85, titleRow + 1, fit(c.subtitle(), 85, false), COL_MUTED, false, c.click(), c.hover());
            }
        }

        b.centered(0, SPLIT_WIDTH, 30, "Klik kartu aksi di kanan  ·  Tab kanan atas pindah menu  ·  ESC tutup", COL_DIM, false, null, null);
        return b.build(SPLIT_WIDTH, PROFILE_HEIGHT + LINE_HEIGHT, CP_MASK_594X315);
    }

    public static Component renderConfirm(
            String title,
            String subtitle,
            List<Seg> bodyLine1,
            List<Seg> bodyLine2,
            String yesLabel,
            String noLabel,
            ClickEvent onYes,
            ClickEvent onNo
    ) {
        JavaCanvasBuilder b = new JavaCanvasBuilder();
        b.drawTiledSheet(CP_CONFIRM_BASE, 2, 1, 204);

        HoverEvent<Component> closeHover = tooltip("Tutup (ESC)");
        b.sprite(CP_CLOSE, 19, 370, onNo, closeHover);

        HoverEvent<Component> yesHover = tooltip("Konfirmasi tindakan");
        HoverEvent<Component> noHover = tooltip("Batalkan");
        b.sprite(CP_CONFIRM_GREEN, 179, 20, onYes, yesHover);
        b.sprite(CP_CONFIRM_SLATE, 179, 210, onNo, noHover);

        b.text(20, 1, fit(title, 342, true), COL_BRIGHT, true);

        if (bodyLine1 != null && !bodyLine1.isEmpty()) {
            b.segments(32, 6, bodyLine1, 344);
        }
        if (bodyLine2 != null && !bodyLine2.isEmpty()) {
            b.segments(32, 7, bodyLine2, 344);
        }

        b.centered(20, 178, 13, fit(yesLabel, 166, true), COL_AMBER, true, onYes, yesHover);
        b.centered(210, 178, 13, fit(noLabel, 166, false), COL_PRI, false, onNo, noHover);
        return b.build(CONFIRM_WIDTH, CONFIRM_HEIGHT, CP_MASK_426X170);
    }

    private void drawHeaderTabs(String activeTab, TabHooks tabs) {
        for (int i = 0; i < 4; i++) {
            boolean active = TAB_KEYS[i].equals(activeTab);
            ClickEvent click = active ? null : tabs.forIndex(i);
            HoverEvent<Component> hover = active ? null : tooltip(TAB_TIPS[i]);
            sprite(active ? CP_TAB_ACTIVE : CP_TAB_IDLE, 49, TAB_X[i], click, hover);
            centered(TAB_X[i], 48, 1, TAB_LABELS[i], active ? COL_BRIGHT : COL_MUTED, active, click, hover);
        }
        HoverEvent<Component> closeHover = tooltip("Tutup menu (ESC)");
        sprite(CP_CLOSE, 19, 538, tabs.close(), closeHover);
    }

    // -------------------------------------------------------------------------
    // Tooltip, color, width & wrapping helpers (minecraft:default metrics)
    // -------------------------------------------------------------------------

    public static HoverEvent<Component> tooltip(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return HoverEvent.showText(styledText(text, COL_PRI, false));
    }

    public static HoverEvent<Component> tooltip(String title, TextColor titleColor, String detail) {
        TextComponent.Builder tb = Component.text();
        tb.append(styledText(title, titleColor, true));
        if (detail != null && !detail.isBlank()) {
            tb.append(Component.newline()).append(styledText(detail, COL_MUTED, false));
        }
        return HoverEvent.showText(tb.build());
    }

    /**
     * Builds a cohesive UI text component using the isolated celestiaearth:text / text_bold
     * bitmap font (when enabled) while routing PUA glyphs & non-ASCII characters outside our
     * bitmap charset to minecraft:default (PUA glyphs are kept WHITE + unbolded + unshadowed).
     */
    public static Component styledText(String text, TextColor color, boolean bold) {
        if (text == null || text.isEmpty()) {
            return Component.empty();
        }
        boolean useCustom = customFontEnabled;
        TextComponent.Builder out = Component.text();
        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            int kind = charKind(cp, useCustom);
            int j = i + Character.charCount(cp);
            while (j < text.length() && charKind(text.codePointAt(j), useCustom) == kind) {
                j += Character.charCount(text.codePointAt(j));
            }
            String run = text.substring(i, j);
            out.append(buildRun(run, kind, color, bold, null, null));
            i = j;
        }
        return out.build();
    }

    public static TextColor accentColor(int accent) {
        return switch (accent) {
            case ACC_AMBER -> COL_AMBER;
            case ACC_GREEN -> COL_GREEN;
            case ACC_BLUE, ACC_EARTH -> COL_BLUE;
            default -> COL_SLATE;
        };
    }

    private static int clampAccent(int acc) {
        return (acc >= 0 && acc <= 4) ? acc : ACC_SLATE;
    }

    private static int clampRowAccent(int acc) {
        return acc == ACC_AMBER ? ACC_AMBER : ACC_SLATE;
    }

    private static int clampIcon(int icon) {
        return (icon >= 0 && icon < 24) ? icon : IC_STAR;
    }

    /** Flatten an Adventure Component into flat (text, color, bold) runs, respecting inherited style. */
    public static List<Seg> flatten(Component comp, TextColor fallbackColor) {
        List<Seg> out = new ArrayList<>();
        flattenRec(comp, fallbackColor, false, out);
        return out;
    }

    private static void flattenRec(Component comp, TextColor inheritedColor, boolean inheritedBold, List<Seg> out) {
        TextColor col = comp.color() != null ? comp.color() : inheritedColor;
        TextDecoration.State boldState = comp.decoration(TextDecoration.BOLD);
        boolean bold = boldState == TextDecoration.State.NOT_SET ? inheritedBold : boldState == TextDecoration.State.TRUE;
        if (comp instanceof TextComponent tc) {
            String content = tc.content();
            if (!content.isEmpty()) {
                out.add(new Seg(sanitize(content), col, bold));
            }
        }
        for (Component child : comp.children()) {
            flattenRec(child, col, bold, out);
        }
    }

    /** Wrap styled segments cleanly to {@code maxWidth} pixels in minecraft:default. */
    public static List<List<Seg>> wrapSegments(List<Seg> segs, int maxWidth) {
        List<List<Seg>> result = new ArrayList<>();
        List<Seg> cur = new ArrayList<>();
        int curW = 0;

        for (Seg seg : segs) {
            String s = seg.text();
            if (s.isEmpty()) {
                continue;
            }
            int i = 0;
            while (i < s.length()) {
                boolean isSpace = s.charAt(i) == ' ';
                int j = i + 1;
                while (j < s.length() && (s.charAt(j) == ' ') == isSpace) {
                    j++;
                }
                String tok = s.substring(i, j);
                int tw = advanceWidth(tok, seg.bold());
                if (isSpace) {
                    if (curW > 0 && curW + tw <= maxWidth) {
                        cur.add(new Seg(tok, seg.color(), seg.bold()));
                        curW += tw;
                    }
                } else if (curW == 0 || curW + tw <= maxWidth) {
                    if (tw > maxWidth) {
                        // Break overly long token character by character
                        String part = fit(tok, maxWidth - curW, seg.bold());
                        cur.add(new Seg(part, seg.color(), seg.bold()));
                        curW += advanceWidth(part, seg.bold());
                    } else {
                        cur.add(new Seg(tok, seg.color(), seg.bold()));
                        curW += tw;
                    }
                } else {
                    result.add(cur);
                    cur = new ArrayList<>();
                    cur.add(new Seg(tok, seg.color(), seg.bold()));
                    curW = tw;
                }
                i = j;
            }
        }
        if (!cur.isEmpty()) {
            result.add(cur);
        }
        if (result.isEmpty()) {
            result.add(List.of());
        }
        return result;
    }

    public static String fit(String raw, int maxWidth, boolean bold) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String s = sanitize(raw);
        if (visibleWidth(s, bold) <= maxWidth) {
            return s;
        }
        String dots = "...";
        int budget = maxWidth - advanceWidth(dots, bold);
        if (budget <= 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int w = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            int cw = charAdvance(cp, bold);
            if (w + cw > budget) {
                break;
            }
            sb.appendCodePoint(cp);
            w += cw;
            i += Character.charCount(cp);
        }
        return sb.toString().stripTrailing() + dots;
    }

    public static int visibleWidth(String s, boolean bold) {
        return Math.max(0, advanceWidth(s, bold) - 1);
    }

    public static int advanceWidth(String s, boolean bold) {
        int w = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            w += charAdvance(cp, bold);
            i += Character.charCount(cp);
        }
        return w;
    }

    private static final int KIND_SPACE = 0;
    private static final int KIND_CUSTOM = 1;
    private static final int KIND_PUA = 2;
    private static final int KIND_DEFAULT = 3;

    // Exact celestiaearth:text (regular) & celestiaearth:text_bold (bold) advances for ASCII 0x21..0x7E
    // Synced with tools/celestia_pixel_font.py (verified against rendered PNG opaque rightmost pixel + 2).
    private static final byte[] REG_ASCII_ADV = {
            2,4,6,6,6,6,2,3,3,4,4,3,4,2,5,5,4,5,5,5,5,5,5,5,5,2,3,4,4,4,5,6,
            6,6,6,6,5,5,6,6,4,6,6,5,6,6,6,6,6,6,6,6,6,6,6,6,6,6,3,5,3,4,5,3,
            5,5,5,5,5,4,5,5,2,3,5,3,6,5,5,5,5,4,5,4,5,6,6,5,5,5,4,2,4,5
    };
    private static final byte[] BOLD_ASCII_ADV = {
            3,5,7,6,6,6,3,4,4,5,5,4,5,3,6,6,5,6,6,6,6,6,6,6,6,3,4,5,5,5,6,7,
            7,7,7,7,6,6,7,7,5,7,7,6,8,7,7,7,7,7,7,7,7,7,8,7,7,7,4,6,4,5,6,4,
            6,6,6,6,6,5,6,6,3,4,6,4,8,6,6,6,6,5,6,5,6,7,8,6,6,6,5,3,5,6
    };

    // Exact Nautical v12 minecraft:default advances (last-wins in default.json, round(actualW*h/pngH)+1)
    private static final byte[] NAUTICAL_E2_ADV = {
            17,11,7,8,8,8,16,17,16,16,15,17,16,17,7,16,
            17,9,17,7,16,16,17,16,21,8,18,8,17,17,17,17,
            16,17,16,17,17,8,8,17,8,17,16,8,8,9,8,16,
            17,16,8
    };
    private static final byte[] NAUTICAL_PREFIX_ADV = {
            59,57,47,63,47,45,71,71,59,63,41,53,51,41,65,53
    };

    private static int spaceAdvance(boolean bold) {
        return customFontEnabled ? (bold ? 4 : 3) : 4;
    }

    private static int customExtraAdvance(int cp, boolean bold) {
        return switch (cp) {
            case 0x00B7 -> bold ? 3 : 2;
            case 0x00D7, 0x25B8 -> bold ? 5 : 4;
            case 0x00E1, 0x00E8, 0x00E9, 0x00EA, 0x00F3, 0x00FA, 0x2013, 0x25CB, 0x25CF -> bold ? 6 : 5;
            case 0x00ED, 0x2039, 0x203A -> bold ? 4 : 3;
            case 0x2014, 0x2500, 0x2713 -> bold ? 7 : 6;
            case 0x2022, 0x25AA -> 3;
            case 0x2026 -> 6;
            default -> -1;
        };
    }

    private static int customAdvance(int cp, boolean bold) {
        if (cp >= 0x21 && cp <= 0x7E) {
            return bold ? BOLD_ASCII_ADV[cp - 0x21] : REG_ASCII_ADV[cp - 0x21];
        }
        return customExtraAdvance(cp, bold);
    }

    private static boolean isPuaGlyph(int cp) {
        return cp >= 0xE000 && cp <= 0xF8FF;
    }

    private static int nauticalPuaAdvance(int cp) {
        if (cp == 0xE710) return 0; // Nautical zero-width space glyph
        if (cp == 0xE440) return 69; // coowner.png
        if (cp >= 0xE400 && cp <= 0xE40F) return NAUTICAL_PREFIX_ADV[cp - 0xE400];
        if (cp >= 0xE410 && cp <= 0xE418) return 9;
        if (cp >= 0xE419 && cp <= 0xE422) return 11;
        if (cp >= 0xE423 && cp <= 0xE427) return 12;
        if (cp >= 0xE300 && cp <= 0xE396) return 10; // 151 nation flags
        if (cp >= 0xE200 && cp <= 0xE232) return NAUTICAL_E2_ADV[cp - 0xE200];
        if (cp >= 0xE100 && cp <= 0xE116) return cp == 0xE104 ? 8 : 9; // emotes
        if (cp >= 0xE500 && cp <= 0xE564) {
            return switch (cp) {
                case 0xE536, 0xE560 -> 7;
                case 0xE503, 0xE509, 0xE513, 0xE514, 0xE51E, 0xE525, 0xE52A, 0xE52D,
                        0xE53D, 0xE544, 0xE549, 0xE54F, 0xE55C -> 8;
                default -> 9;
            };
        }
        if (cp >= 0xE600 && cp <= 0xE60B) return (cp & 1) == 0 ? 120 : 110;
        if (cp >= 0xE620 && cp <= 0xE62D) return 47;
        if (cp >= 0xE660 && cp <= 0xE663) return 17;
        if (cp == 0xE664 || cp == 0xE666) return 8;
        if (cp == 0xE700 || cp == 0xE701) return 121;
        if (cp == 0xE711 || cp == 0xE713) return 10;
        if (cp == 0xE712) return 11;
        if (cp == 0xE714) return 8;
        return 9;
    }

    private static int charKind(int cp, boolean useCustom) {
        if (cp == ' ' || cp == '\u00A0') return KIND_SPACE;
        if (isPuaGlyph(cp)) return KIND_PUA;
        if (useCustom && customAdvance(cp, false) > 0) return KIND_CUSTOM;
        return KIND_DEFAULT;
    }

    private static Component buildRun(
            String text,
            int kind,
            TextColor color,
            boolean bold,
            ClickEvent click,
            HoverEvent<Component> hover
    ) {
        TextComponent.Builder c = Component.text()
                .content(text)
                .decoration(TextDecoration.ITALIC, false);
        switch (kind) {
            case KIND_PUA -> c.font(FONT_DEFAULT)
                    .color(NamedTextColor.WHITE)
                    .shadowColor(ShadowColor.none())
                    .decoration(TextDecoration.BOLD, false);
            case KIND_CUSTOM -> c.font(bold ? FONT_TEXT_BOLD : FONT_TEXT)
                    .color(color)
                    .shadowColor(TEXT_SHADOW)
                    .decoration(TextDecoration.BOLD, false);
            case KIND_SPACE -> c.font(customFontEnabled ? (bold ? FONT_TEXT_BOLD : FONT_TEXT) : FONT_DEFAULT)
                    .color(color)
                    .shadowColor(ShadowColor.none())
                    .decoration(TextDecoration.BOLD, false);
            default -> c.font(FONT_DEFAULT)
                    .color(color)
                    .shadowColor(TEXT_SHADOW)
                    .decoration(TextDecoration.BOLD, bold);
        }
        if (click != null) {
            c.clickEvent(click);
        }
        if (hover != null) {
            c.hoverEvent(hover);
        }
        return c.build();
    }

    /** Exact advance matching addText (celestiaearth:text/text_bold, Nautical PUA, or minecraft:default). */
    public static int charAdvance(int cp, boolean bold) {
        if (cp == ' ' || cp == '\u00A0') {
            return spaceAdvance(bold);
        }
        if (isPuaGlyph(cp)) {
            return nauticalPuaAdvance(cp);
        }
        if (customFontEnabled) {
            int ca = customAdvance(cp, bold);
            if (ca > 0) {
                return ca;
            }
        }
        int base = switch (cp) {
            case '!', '\'', ',', '.', ':', ';', 'i', '|', '\u00B7' -> 2;
            case '`', 'l', '\u2039', '\u203A' -> 3;
            case '"', '(', ')', '*', 'I', '[', ']', 't', '{', '}', '\u2022' -> 4;
            case '<', '>', 'f', 'k', '\u00D7', '\u25B8' -> 5;
            case '@', '~' -> 7;
            default -> 6;
        };
        return bold ? base + 1 : base;
    }

    private static String sanitize(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            sb.append((c == '\n' || c == '\r' || c == '\t' || Character.isISOControl(c)) ? ' ' : c);
        }
        return sb.toString();
    }

    private static String encodeSpace(int dx) {
        if (dx == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int rem = Math.abs(dx);
        char base = dx > 0 ? '\uE000' : '\uE010';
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
            // Emit space as a standalone unstyled component (never bold, never clickable)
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

        void addText(int x, String s, TextColor color, boolean bold, ClickEvent click, HoverEvent<Component> hover) {
            used = true;
            moveTo(x);
            boolean useCustom = customFontEnabled;
            int spAdv = spaceAdvance(bold);
            int i = 0;
            while (i < s.length()) {
                int cp = s.codePointAt(i);
                int kind = charKind(cp, useCustom);
                if (kind == KIND_SPACE) {
                    int count = 0;
                    while (i < s.length()) {
                        int ncp = s.codePointAt(i);
                        if (ncp != ' ' && ncp != '\u00A0') {
                            break;
                        }
                        count++;
                        i += Character.charCount(ncp);
                    }
                    // Emit spaces via FONT_SPACE (unbolded, non-clickable) so StringSplitter never wraps
                    moveTo(cursor + count * spAdv);
                } else {
                    int j = i + Character.charCount(cp);
                    while (j < s.length() && charKind(s.codePointAt(j), useCustom) == kind) {
                        j += Character.charCount(s.codePointAt(j));
                    }
                    String run = s.substring(i, j);
                    buf.append(buildRun(run, kind, color, bold, click, hover));
                    cursor += advanceWidth(run, bold);
                    if (cursor > maxCursor) {
                        maxCursor = cursor;
                    }
                    i = j;
                }
            }
        }

        void addRaw(int x, Component comp, int advance) {
            used = true;
            moveTo(x);
            buf.append(comp);
            cursor += advance;
            if (cursor > maxCursor) {
                maxCursor = cursor;
            }
        }
    }
}
