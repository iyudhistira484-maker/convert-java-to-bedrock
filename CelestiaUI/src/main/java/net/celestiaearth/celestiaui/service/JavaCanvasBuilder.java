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
 * Pixel-exact Minecraft Ore UI Dark layout builder for Java 1.21.11 Paper Dialog {@code plain_message} bodies.
 *
 * Uses two isolated fonts shipped in CelestiaUI-Java-RP.zip (never touching minecraft:default):
 *   - {@code celestiaearth:space}: signed power-of-two pixel advances (+-1..+-1024)
 *   - {@code celestiaearth:canvas}: pre-baked 3D beveled Ore UI sheets, tactile horizontal tiles,
 *     tabs, buttons, opaque line-0 focus-outline masks, full-tile hitboxes, and 32 icons
 *     (28 referenced directly from Nautical v12 by path + 4 original bold-outlined icons).
 *
 * All visible labels use native {@code minecraft:default} (Mojangles) aligned to exact 9px line rows
 * so Java matches chat, tooltips, Nautical PUA badges, and Bedrock Edition seamlessly.
 */
public final class JavaCanvasBuilder {
    public static final int LINE_HEIGHT = 9;
    public static final int GRID_WIDTH = 576;
    public static final int GRID2_HEIGHT = 296;
    public static final int GRID1_HEIGHT = 188;
    public static final int SPLIT_WIDTH = 576;
    public static final int SPLIT_HEIGHT = 296;
    public static final int PROFILE_HEIGHT = 296;
    public static final int CONFIRM_WIDTH = 408;
    public static final int CONFIRM_HEIGHT = 148;

    public static final int ACC_GREEN = 0;
    public static final int ACC_BLUE = 1;
    public static final int ACC_AMBER = 2;
    public static final int ACC_SLATE = 3;
    public static final int ACC_EARTH = 4;

    // Hero viewport artwork modes for renderAsymmetricHub
    public static final int HERO_ART_EARTH_MAP = 0;
    public static final int HERO_ART_DIMENSIONS = 1;
    public static final int HERO_ART_LOGO = 2;

    // 32 icon indices matching JAVA_ICONS_16 in tools/celestia_ore_ui.py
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
    public static final int IC_SHOP = 24;
    public static final int IC_AUCTION = 25;
    public static final int IC_TOP = 26;
    public static final int IC_RULES = 27;
    public static final int IC_MINES = 28;
    public static final int IC_STORE = 29;
    public static final int IC_VOTE_REAL = 30;
    public static final int IC_NETHER = 31;
    public static final int IC_CONT_NA = 32;
    public static final int IC_CONT_SA = 33;
    public static final int IC_CONT_EU = 34;
    public static final int IC_CONT_AF = 35;
    public static final int IC_CONT_AS = 36;
    public static final int IC_CONT_AU = 37;

    private static final int ICON_STRIDE = 40;

    // Exact Minecraft bitmap glyph advances (rightmost alpha>0 + 1) & centering dx inside 16x16 slot
    private static final byte[] ICON16_ADV = {
            16, 16, 11, 16, 17, 17, 16, 16, 17, 16, 16, 17, 15, 16, 17, 16,
            17, 17, 17, 17, 16, 17, 17, 17, 17, 17, 17, 17, 18, 17, 16, 17,
            17, 17, 17, 17, 17, 17
    };
    private static final byte[] ICON16_DX = {
            0, 0, 3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, -1, 0, 0, 0,
            0, 0, 0, 0, 0, 0
    };
    private static final byte[] KPI_MICRO_ADV = {8, 8, 7, 8, 8, 8, 8, 8};
    private static final byte[] SPLIT_MICRO_ADV = {8, 8, 8, 7, 8, 8, 8, 8, 8, 8, 8, 7, 7, 8, 8, 9};

    // Official Minecraft Ore UI Dark text palette (Mojangles native font)
    public static final TextColor COL_BRIGHT = TextColor.color(0xFFFFFF);
    public static final TextColor COL_PRI = TextColor.color(0xE6E6E6);
    public static final TextColor COL_MUTED = TextColor.color(0xA6A8AB);
    public static final TextColor COL_DIM = TextColor.color(0x7A7C80);
    public static final TextColor COL_BAR_TXT = TextColor.color(0xFFFFFF);
    public static final TextColor COL_GREEN = TextColor.color(0x6CC349);
    public static final TextColor COL_BLUE = TextColor.color(0x68C7E8);
    public static final TextColor COL_AMBER = TextColor.color(0xFFD83D);
    public static final TextColor COL_SLATE = TextColor.color(0xE6E6E6);
    public static final TextColor COL_ROSE = TextColor.color(0xF26D63);

    private static final ShadowColor TEXT_SHADOW = ShadowColor.shadowColor(0xD80A0A0C);

    private static final Key FONT_DEFAULT = Key.key("minecraft", "default");
    private static final Key FONT_SPACE = Key.key("celestiaearth", "space");
    private static final Key FONT_CANVAS = Key.key("celestiaearth", "canvas");

    /**
     * Kept for source compatibility with JavaDialogRenderer; v3.0.0 always uses native
     * {@code minecraft:default} (Mojangles) so stale config.yml values cannot reference removed fonts.
     */
    public static void setCustomFontEnabled(boolean ignored) {
        // intentionally native Mojangles in v3.0.0 Ore UI Dark
    }

    public static boolean isCustomFontEnabled() {
        return false;
    }

    // Tiled sheets (<=256x256 PNGs)
    private static final char CP_HUB_MAP_BASE = '\uE100';   // 3x2 tiles (192x148)
    private static final char CP_HUB_LOGO_BASE = '\uE106';  // 3x2 tiles (192x148)
    private static final char CP_GRID2_BASE = '\uE10C';     // 3x2 tiles (192x148)
    private static final char CP_GRID1_BASE = '\uE112';     // 3x1 tiles (192x188)
    private static final char CP_SPLIT_BASE = '\uE115';     // 3x2 tiles (192x148)
    private static final char CP_PROFILE_BASE = '\uE11B';   // 3x2 tiles (192x148)
    private static final char CP_CONFIRM_BASE = '\uE121';   // 2x1 tiles (204x148)

    // Nautical v12 path-referenced artwork
    private static final char CP_ART_EARTH_MAP = '\uE130';   // 176x107, adv 177, x=16
    private static final char CP_ART_DIMENSIONS = '\uE131';  // 176x119, adv 177, x=16
    private static final char CP_ART_LOGO = '\uE132';        // 120x37, adv 121, x=44

    // Opaque #0F0F10 line-0 backdrop masks (ascent 11) hiding FocusableTextWidget's 1px white outline
    private static final char CP_MASK_594X315 = '\uE140'; // hub/grid2/split/profile (34 lines, widget_h 314)
    private static final char CP_MASK_594X207 = '\uE141'; // grid1                   (22 lines, widget_h 206)
    private static final char CP_MASK_426X170 = '\uE142'; // confirm                 (18 lines, widget_h 170)

    // Chrome controls
    private static final char CP_TAB_IDLE = '\uE150';
    private static final char CP_TAB_ACTIVE = '\uE151';
    private static final char CP_CLOSE = '\uE152';
    private static final char CP_PG296_BASE = '\uE154'; // l_on, l_off, r_on, r_off
    private static final char CP_PG188_BASE = '\uE158';
    private static final char CP_DOT_PROF_ON = '\uE15C';
    private static final char CP_DOT_PROF_OFF = '\uE15D';
    private static final char CP_DOT_HERO_ON = '\uE15E';
    private static final char CP_DOT_HERO_OFF = '\uE15F';
    private static final char CP_CTA_GREEN_160 = '\uE160';
    private static final char CP_CTA_SLATE_160 = '\uE161';
    private static final char CP_CTA_GREEN_188 = '\uE162';
    private static final char CP_CTA_SLATE_188 = '\uE163';

    // Invisible inline hitboxes (height 9, ascent 7)
    private static final char CP_HIT_174 = '\uE170';
    private static final char CP_HIT_256 = '\uE171';
    private static final char CP_HIT_192 = '\uE172';
    private static final char CP_HIT_160 = '\uE173';
    private static final char CP_HIT_188 = '\uE174';
    private static final char CP_HIT_50 = '\uE175';
    private static final char CP_HIT_20 = '\uE176';
    private static final char CP_HIT_18 = '\uE177';

    // Tiles & rows
    private static final int CP_TILE_HUB_BASE = 0xE180;   // + r*4 + variant (0:std, 1:feat, 2:ready, 3:dis)
    private static final int CP_TILE_WIDE_BASE = 0xE190;  // + r*4 + variant
    private static final int CP_SPLIT_ROW_BASE = 0xE1A0;  // + r*2 + active
    private static final int CP_PROF_BTN_BASE = 0xE1B0;   // + r
    private static final int CP_KPI_MICRO_BASE = 0xE1C0;  // + k (0..7)
    private static final int CP_ICON_TILE_BASE = 0xE200;  // + r*40 + icon (r=0..3)
    private static final int CP_ICON_PROF_BASE = 0xE2A0;  // + r*40 + icon (r=0..5)
    private static final int CP_ICON_SPLIT_BASE = 0xE3A0; // + r*16 + micro (r=0..7)

    private static final int VAR_STD = 0;
    private static final int VAR_FEAT = 1;
    private static final int VAR_READY = 2;
    private static final int VAR_DIS = 3;

    private static final int[] TAB_X = {330, 384, 438, 492};
    private static final String[] TAB_KEYS = {"menu", "profile", "map", "settings"};
    private static final String[] TAB_LABELS = {"Menu", "Profil", "Peta", "Atur"};
    private static final String[] TAB_TIPS = {
            "Buka Menu Utama (/cmenu)",
            "Buka Profil Pemain (/profile)",
            "Buka Peta Dunia (/cmap)",
            "Buka Pengaturan UI (/csettings)"
    };

    public record Seg(String text, TextColor color, boolean bold) {
        public static Seg of(String text, TextColor color) {
            return new Seg(text, color, false);
        }

        public static Seg bold(String text, TextColor color) {
            return new Seg(text, color, true);
        }
    }

    public record HeroSpec(
            int artMode,
            String title,
            String descLine1,
            String descLine2,
            String statusText,
            boolean statusOnline,
            TextColor statusColor,
            String ctaLabel,
            boolean primaryGreenCta,
            ClickEvent click,
            HoverEvent<Component> hover
    ) {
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

    private void hitRow(int row, int x, char hitCp, int advance, ClickEvent click, HoverEvent<Component> hover) {
        if (click == null && hover == null) {
            return;
        }
        line(row).addSprite(hitCp, advance, x, click, hover);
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

    public void rightAligned(int rightX, int row, String s, TextColor color, boolean bold) {
        if (s == null || s.isEmpty()) {
            return;
        }
        int vis = visibleWidth(s, bold);
        text(Math.max(0, rightX - vis), row, s, color, bold, null, null);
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
            // Standalone opaque #0F0F10 backdrop glyph on line 0 (ascent 11, no click/hover)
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
    // High-level Minecraft Ore UI Dark layouts (v3.0.0)
    // -------------------------------------------------------------------------

    private void drawTiledSheet(char baseCp, int cols, int rows, int tileW) {
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                sprite((char) (baseCp + r * cols + c), tileW + 1, c * tileW, null, null);
            }
        }
    }

    private static int tileVariant(CardSpec c) {
        String tag = c.buttonLabel();
        if ("TUNGGU".equalsIgnoreCase(tag)) {
            return VAR_DIS;
        }
        if ("READY".equalsIgnoreCase(tag)) {
            return VAR_READY;
        }
        if ("FEAT".equalsIgnoreCase(tag)) {
            return VAR_FEAT;
        }
        return VAR_STD;
    }

    /**
     * Asymmetric Game Hub (576x296): left 184x224 featured hero card (real Nautical map or logo
     * + single emerald 3D CTA) paired with a right-hand 2x4 grid of tactile 174x48 clickable tiles.
     */
    public static Component renderAsymmetricHub(
            String title,
            String sectionLabel,
            String activeTab,
            HeroSpec hero,
            List<CardSpec> pageTiles,
            int page,
            int totalPages,
            OfflinePlayer footerHead,
            List<Seg> footerLeft,
            TabHooks tabs,
            IntFunction<ClickEvent> onPage
    ) {
        JavaCanvasBuilder b = new JavaCanvasBuilder();
        boolean useAperture = hero.artMode() == HERO_ART_EARTH_MAP || hero.artMode() == HERO_ART_DIMENSIONS;
        if (useAperture) {
            char artCp = hero.artMode() == HERO_ART_DIMENSIONS ? CP_ART_DIMENSIONS : CP_ART_EARTH_MAP;
            b.sprite(artCp, 177, 16, null, null);
            b.drawTiledSheet(CP_HUB_MAP_BASE, 3, 2, 192);
        } else {
            b.drawTiledSheet(CP_HUB_LOGO_BASE, 3, 2, 192);
            b.sprite(CP_ART_LOGO, 121, 44, null, null);
        }

        b.drawHeaderTabs(activeTab, tabs);
        b.text(14, 1, fit(title, 304, true), COL_BRIGHT, true);

        // Left Hero panel text & single primary 3D CTA
        b.text(24, 15, fit(hero.title(), 160, true), COL_BRIGHT, true);
        if (hero.descLine1() != null && !hero.descLine1().isBlank()) {
            b.text(24, 17, fit(hero.descLine1(), 160, false), COL_PRI, false);
        }
        if (hero.descLine2() != null && !hero.descLine2().isBlank()) {
            b.text(24, 18, fit(hero.descLine2(), 160, false), COL_MUTED, false);
        }
        if (hero.statusText() != null && !hero.statusText().isBlank()) {
            b.sprite(hero.statusOnline() ? CP_DOT_HERO_ON : CP_DOT_HERO_OFF, 5, 24, null, null);
            TextColor scol = hero.statusColor() != null ? hero.statusColor() : (hero.statusOnline() ? COL_GREEN : COL_MUTED);
            b.text(32, 20, fit(hero.statusText(), 152, false), scol, false);
        }
        char ctaCp = hero.primaryGreenCta() ? CP_CTA_GREEN_160 : CP_CTA_SLATE_160;
        b.sprite(ctaCp, 161, 24, hero.click(), hero.hover());
        for (int hr = 24; hr <= 26; hr++) {
            b.hitRow(hr, 24, CP_HIT_160, 161, hero.click(), hero.hover());
        }
        b.centered(24, 160, 25, fit(hero.ctaLabel(), 148, true), COL_BRIGHT, true, hero.click(), hero.hover());

        // Right 2x4 tile section header
        if (sectionLabel != null && !sectionLabel.isBlank()) {
            b.text(208, 4, fit(sectionLabel, 240, false), COL_MUTED, false);
        }
        if (totalPages > 1) {
            b.rightAligned(564, 4, "Hal. " + (page + 1) + " / " + totalPages, COL_DIM, false);
        }

        // Right 2x4 tactile 174x48 tiles
        int count = Math.min(8, pageTiles.size());
        for (int i = 0; i < count; i++) {
            CardSpec c = pageTiles.get(i);
            int col = i % 2;
            int row = i / 2;
            int tx = 208 + col * 182;
            int var = tileVariant(c);
            boolean dis = (var == VAR_DIS);
            int icon = clampIcon(c.icon());

            b.sprite((char) (CP_TILE_HUB_BASE + row * 4 + var), 175, tx, c.click(), c.hover());
            b.sprite((char) (CP_ICON_TILE_BASE + row * ICON_STRIDE + icon), ICON16_ADV[icon], tx + 14 + ICON16_DX[icon], c.click(), c.hover());

            int titleRow = 7 + row * 6;
            for (int hr = titleRow - 1; hr <= titleRow + 2; hr++) {
                b.hitRow(hr, tx, CP_HIT_174, 175, c.click(), c.hover());
            }
            b.text(tx + 43, titleRow, fit(c.title(), 112, true), dis ? COL_DIM : COL_BRIGHT, true, c.click(), c.hover());
            if (c.subtitle() != null && !c.subtitle().isBlank()) {
                TextColor subCol = c.subtitleColor() != null ? c.subtitleColor() : (dis ? COL_DIM : COL_MUTED);
                b.text(tx + 43, titleRow + 1, fit(c.subtitle(), 112, false), subCol, false, c.click(), c.hover());
            }
        }

        b.drawFooter(31, CP_PG296_BASE, footerHead, footerLeft, page, totalPages, onPage);
        return b.build(GRID_WIDTH, GRID2_HEIGHT, CP_MASK_594X315);
    }

    /**
     * Standalone tactile 2-column Ore UI tile grid (576x296 for 5-8 tiles, 576x188 for 1-4 tiles).
     * Each tile is 256x48 with left recessed icon slot, left-aligned text, and right chevron.
     */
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
        int pageSize = 8;
        int totalPages = Math.max(1, (allCards.size() + pageSize - 1) / pageSize);
        int curPage = Math.max(0, Math.min(page, totalPages - 1));
        int start = curPage * pageSize;
        int end = Math.min(allCards.size(), start + pageSize);
        List<CardSpec> slice = allCards.subList(start, end);

        boolean tall = slice.size() > 4 || totalPages > 1;
        int height = tall ? GRID2_HEIGHT : GRID1_HEIGHT;
        int footerRow = tall ? 31 : 19;
        char pgBase = tall ? CP_PG296_BASE : CP_PG188_BASE;
        char maskCp = tall ? CP_MASK_594X315 : CP_MASK_594X207;

        JavaCanvasBuilder b = new JavaCanvasBuilder();
        if (tall) {
            b.drawTiledSheet(CP_GRID2_BASE, 3, 2, 192);
        } else {
            b.drawTiledSheet(CP_GRID1_BASE, 3, 1, 192);
        }
        b.drawHeaderTabs(activeTab, tabs);
        b.text(14, 1, fit(title, 304, true), COL_BRIGHT, true);

        if (subtitle != null && !subtitle.isBlank()) {
            b.text(26, 4, fit(subtitle, 390, false), COL_MUTED, false);
        }
        if (totalPages > 1) {
            b.rightAligned(550, 4, "Hal. " + (curPage + 1) + " / " + totalPages, COL_DIM, false);
        }

        for (int i = 0; i < slice.size(); i++) {
            CardSpec c = slice.get(i);
            int col = i % 2;
            int row = i / 2;
            int tx = 26 + col * 268; // 26 + 256 + 12 + 256 + 26 = 576
            int var = tileVariant(c);
            boolean dis = (var == VAR_DIS);
            int icon = clampIcon(c.icon());

            b.sprite((char) (CP_TILE_WIDE_BASE + row * 4 + var), 257, tx, c.click(), c.hover());
            b.sprite((char) (CP_ICON_TILE_BASE + row * ICON_STRIDE + icon), ICON16_ADV[icon], tx + 14 + ICON16_DX[icon], c.click(), c.hover());

            int titleRow = 7 + row * 6;
            for (int hr = titleRow - 1; hr <= titleRow + 2; hr++) {
                b.hitRow(hr, tx, CP_HIT_256, 257, c.click(), c.hover());
            }
            b.text(tx + 43, titleRow, fit(c.title(), 194, true), dis ? COL_DIM : COL_BRIGHT, true, c.click(), c.hover());
            if (c.subtitle() != null && !c.subtitle().isBlank()) {
                TextColor subCol = c.subtitleColor() != null ? c.subtitleColor() : (dis ? COL_DIM : COL_MUTED);
                b.text(tx + 43, titleRow + 1, fit(c.subtitle(), 194, false), subCol, false, c.click(), c.hover());
            }
        }

        List<Seg> footer = (infoLine1 != null && !infoLine1.isEmpty()) ? infoLine1 : infoLine2;
        b.drawFooter(footerRow, pgBase, null, footer, curPage, totalPages, onPage);
        return b.build(GRID_WIDTH, height, maskCp);
    }

    /**
     * Split view (576x296): left 348x224 recessed text well (up to 23 lines) + right up to 8 rows.
     */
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
        b.text(14, 1, fit(title, 304, true), COL_BRIGHT, true);

        int count = Math.min(8, rows.size());
        for (int r = 0; r < count; r++) {
            RowSpec row = rows.get(r);
            boolean active = row.accent() == ACC_AMBER;
            int micro = mapSplitMicro(row.icon());
            b.sprite((char) (CP_SPLIT_ROW_BASE + r * 2 + (active ? 1 : 0)), 193, 372, row.click(), row.hover());
            b.sprite((char) (CP_ICON_SPLIT_BASE + r * 16 + micro), SPLIT_MICRO_ADV[micro], 381, row.click(), row.hover());
        }

        int maxLines = Math.min(23, leftLines.size());
        if (headerHead != null) {
            b.playerHead(24, 5, headerHead);
        }
        for (int i = 0; i < maxLines; i++) {
            int lx = (i == 0 && headerHead != null) ? 36 : 24;
            int lw = (i == 0 && headerHead != null) ? 312 : 324;
            List<Seg> segs = leftLines.get(i);
            if (segs != null && !segs.isEmpty()) {
                b.segments(lx, 5 + i, segs, lw);
            }
        }

        for (int r = 0; r < count; r++) {
            RowSpec row = rows.get(r);
            boolean active = row.accent() == ACC_AMBER;
            int textRow = 5 + r * 3;
            b.hitRow(textRow - 1, 372, CP_HIT_192, 193, row.click(), row.hover());
            b.hitRow(textRow, 372, CP_HIT_192, 193, row.click(), row.hover());
            b.text(394, textRow, fit(row.label(), 162, active), active ? COL_BRIGHT : COL_PRI, active, row.click(), row.hover());
        }

        List<Seg> footer = List.of(Seg.of(
                (subtitle != null && !subtitle.isBlank()) ? subtitle : "Tekan ESC untuk menutup",
                COL_MUTED
        ));
        b.drawFooter(31, CP_PG296_BASE, null, footer, 0, 1, null);
        return b.build(SPLIT_WIDTH, SPLIT_HEIGHT, CP_MASK_594X315);
    }

    /**
     * Dedicated /profile Passport (576x296): identity card + live 8x8 player head + 2x4 recessed
     * KPI slots (with real Nautical 7x7 micro-icons) + 6 compact 192x32 horizontal action buttons.
     */
    public static Component renderProfile(
            String title,
            OfflinePlayer subject,
            String playerName,
            boolean online,
            List<Seg> rankAndTag,
            List<Seg> statusLine,
            List<KpiSpec> kpis,
            List<CardSpec> actionCards,
            TabHooks tabs
    ) {
        JavaCanvasBuilder b = new JavaCanvasBuilder();
        b.drawTiledSheet(CP_PROFILE_BASE, 3, 2, 192);
        b.drawHeaderTabs("profile", tabs);
        b.text(14, 1, fit(title, 304, true), COL_BRIGHT, true);

        // Online square dot at bottom-right of 18x18 avatar well
        b.sprite(online ? CP_DOT_PROF_ON : CP_DOT_PROF_OFF, 5, 37, null, null);

        // 8 KPI Nautical 7x7 micro-icons
        int kpiCount = Math.min(8, kpis.size());
        for (int i = 0; i < kpiCount; i++) {
            int col = i % 2;
            int tx = 12 + col * 178;
            b.sprite((char) (CP_KPI_MICRO_BASE + i), KPI_MICRO_ADV[i], tx + 12, null, null);
        }

        // Right 6 horizontal 192x32 action buttons
        int actCount = Math.min(6, actionCards.size());
        for (int i = 0; i < actCount; i++) {
            CardSpec c = actionCards.get(i);
            int icon = clampIcon(c.icon());
            b.sprite((char) (CP_PROF_BTN_BASE + i), 193, 372, c.click(), c.hover());
            b.sprite((char) (CP_ICON_PROF_BASE + i * ICON_STRIDE + icon), ICON16_ADV[icon], 381 + ICON16_DX[icon], c.click(), c.hover());
        }

        // Identity text
        b.text(48, 5, fit(playerName, 300, true), COL_BRIGHT, true);
        if (subject != null) {
            b.playerHead(27, 6, subject);
        }
        if (rankAndTag != null && !rankAndTag.isEmpty()) {
            b.segments(48, 7, rankAndTag, 300);
        }
        if (statusLine != null && !statusLine.isEmpty()) {
            b.segments(22, 9, statusLine, 326);
        }

        // Right section heading
        b.text(372, 4, "AKSI CEPAT", COL_MUTED, false);

        // KPI values (row 12/13, 16/17, 20/21, 24/25)
        for (int i = 0; i < kpiCount; i++) {
            KpiSpec k = kpis.get(i);
            int col = i % 2;
            int row = i / 2;
            int textX = 12 + col * 178 + 31;
            int lblRow = 12 + row * 4;
            HoverEvent<Component> kh = tooltip(k.label(), k.valueColor(), k.value());
            b.text(textX, lblRow, fit(k.label(), 132, false), COL_MUTED, false, null, kh);
            b.text(textX, lblRow + 1, fit(k.value(), 132, true), k.valueColor(), true, null, kh);
        }

        // Right action labels & full-button hitboxes
        for (int i = 0; i < actCount; i++) {
            CardSpec c = actionCards.get(i);
            int tRow = 6 + i * 4;
            b.hitRow(tRow, 372, CP_HIT_192, 193, c.click(), c.hover());
            b.hitRow(tRow + 1, 372, CP_HIT_192, 193, c.click(), c.hover());
            b.text(406, tRow, fit(c.title(), 142, true), COL_BRIGHT, true, c.click(), c.hover());
            if (c.subtitle() != null && !c.subtitle().isBlank()) {
                b.text(406, tRow + 1, fit(c.subtitle(), 142, false), COL_MUTED, false, c.click(), c.hover());
            }
        }

        List<Seg> footer = List.of(Seg.of("Pilih tombol di kanan untuk membuka menu terkait", COL_MUTED));
        b.drawFooter(31, CP_PG296_BASE, subject, footer, 0, 1, null);
        return b.build(SPLIT_WIDTH, PROFILE_HEIGHT, CP_MASK_594X315);
    }

    /**
     * Confirmation modal (408x148): header + recessed message well + emerald/slate 3D buttons.
     */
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
        b.sprite(CP_CLOSE, 19, 378, onNo, closeHover);
        b.hitRow(1, 378, CP_HIT_18, 19, onNo, closeHover);

        HoverEvent<Component> yesHover = tooltip("Konfirmasi tindakan");
        HoverEvent<Component> noHover = tooltip("Batalkan");
        b.sprite(CP_CTA_GREEN_188, 189, 12, onYes, yesHover);
        b.sprite(CP_CTA_SLATE_188, 189, 208, onNo, noHover);

        b.text(14, 1, fit(title, 354, true), COL_BRIGHT, true);

        if (bodyLine1 != null && !bodyLine1.isEmpty()) {
            b.segments(24, 6, bodyLine1, 360);
        }
        if (bodyLine2 != null && !bodyLine2.isEmpty()) {
            b.segments(24, 7, bodyLine2, 360);
        }

        for (int hr = 12; hr <= 14; hr++) {
            b.hitRow(hr, 12, CP_HIT_188, 189, onYes, yesHover);
            b.hitRow(hr, 208, CP_HIT_188, 189, onNo, noHover);
        }
        b.centered(12, 188, 13, fit(yesLabel, 174, true), COL_BRIGHT, true, onYes, yesHover);
        b.centered(208, 188, 13, fit(noLabel, 174, false), COL_PRI, false, onNo, noHover);
        return b.build(CONFIRM_WIDTH, CONFIRM_HEIGHT, CP_MASK_426X170);
    }

    private void drawHeaderTabs(String activeTab, TabHooks tabs) {
        for (int i = 0; i < 4; i++) {
            boolean active = TAB_KEYS[i].equals(activeTab);
            ClickEvent click = active ? null : tabs.forIndex(i);
            HoverEvent<Component> hover = active ? null : tooltip(TAB_TIPS[i]);
            sprite(active ? CP_TAB_ACTIVE : CP_TAB_IDLE, 51, TAB_X[i], click, hover);
            hitRow(1, TAB_X[i], CP_HIT_50, 51, click, hover);
            centered(TAB_X[i], 50, 1, TAB_LABELS[i], active ? COL_BRIGHT : COL_MUTED, active, click, hover);
        }
        HoverEvent<Component> closeHover = tooltip("Tutup menu (ESC)");
        sprite(CP_CLOSE, 19, 546, tabs.close(), closeHover);
        hitRow(1, 546, CP_HIT_18, 19, tabs.close(), closeHover);
    }

    private void drawFooter(
            int footerRow,
            char pgBase,
            OfflinePlayer head,
            List<Seg> leftSegs,
            int page,
            int totalPages,
            IntFunction<ClickEvent> onPage
    ) {
        int lx = 14;
        int maxW = totalPages > 1 ? 454 : 548;
        if (head != null) {
            playerHead(lx, footerRow, head);
            lx += 12;
            maxW -= 12;
        }
        if (leftSegs != null && !leftSegs.isEmpty()) {
            segments(lx, footerRow, leftSegs, maxW);
        }
        if (totalPages > 1 && onPage != null) {
            boolean hasPrev = page > 0;
            boolean hasNext = page + 1 < totalPages;
            ClickEvent prevClick = hasPrev ? onPage.apply(page - 1) : null;
            ClickEvent nextClick = hasNext ? onPage.apply(page + 1) : null;
            HoverEvent<Component> prevHover = hasPrev ? tooltip("Halaman sebelumnya") : null;
            HoverEvent<Component> nextHover = hasNext ? tooltip("Halaman berikutnya") : null;

            sprite(hasPrev ? pgBase : (char) (pgBase + 1), 21, 480, prevClick, prevHover);
            sprite(hasNext ? (char) (pgBase + 2) : (char) (pgBase + 3), 21, 544, nextClick, nextHover);
            hitRow(footerRow, 480, CP_HIT_20, 21, prevClick, prevHover);
            hitRow(footerRow, 544, CP_HIT_20, 21, nextClick, nextHover);
            centered(502, 40, footerRow, (page + 1) + " / " + totalPages, COL_PRI, false, null, null);
        }
    }

    private static int mapSplitMicro(int icon) {
        return switch (icon) {
            case IC_TOP -> 0;
            case IC_COIN, IC_SHOP, IC_STORE -> 1;
            case IC_GEM -> 2;
            case IC_SHIELD -> 3;
            case IC_FLAG -> 4;
            case IC_SWORD, IC_KD -> 5;
            case IC_PICK, IC_MINES -> 6;
            case IC_VOTE, IC_VOTE_REAL -> 7;
            case IC_PIN -> 8;
            case IC_RULES, IC_BOOK, IC_PAPER -> 9;
            case IC_GLOBE, IC_COMPASS, IC_PEARL -> 10;
            case IC_HOME -> 11;
            case IC_LEAF -> 12;
            case IC_STAR, IC_CROWN -> 13;
            case IC_CHEST, IC_BAG, IC_AUCTION -> 14;
            default -> 15;
        };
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
     * Builds a styled native {@code minecraft:default} text component while keeping PUA glyphs
     * WHITE, unbolded, and unshadowed (so Nautical v12 badges & icons never tint or blur).
     */
    public static Component styledText(String text, TextColor color, boolean bold) {
        if (text == null || text.isEmpty()) {
            return Component.empty();
        }
        TextComponent.Builder out = Component.text();
        int i = 0;
        while (i < text.length()) {
            int cp = text.codePointAt(i);
            int kind = charKind(cp);
            int j = i + Character.charCount(cp);
            while (j < text.length() && charKind(text.codePointAt(j)) == kind) {
                j += Character.charCount(text.codePointAt(j));
            }
            out.append(buildRun(text.substring(i, j), kind, color, bold, null, null));
            i = j;
        }
        return out.build();
    }

    public static TextColor accentColor(int accent) {
        return switch (accent) {
            case ACC_AMBER -> COL_AMBER;
            case ACC_GREEN -> COL_GREEN;
            case ACC_BLUE, ACC_EARTH -> COL_BLUE;
            default -> COL_BRIGHT;
        };
    }

    private static int clampIcon(int icon) {
        return (icon >= 0 && icon < 38) ? icon : IC_STAR;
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
                    if (!cur.isEmpty() && curW + tw <= maxWidth) {
                        cur.add(new Seg(tok, seg.color(), seg.bold()));
                        curW += tw;
                    }
                } else {
                    if (!cur.isEmpty() && curW + tw > maxWidth) {
                        result.add(cur);
                        cur = new ArrayList<>();
                        curW = 0;
                    }
                    if (tw > maxWidth) {
                        String fitted = fit(tok, maxWidth, seg.bold());
                        if (!fitted.isEmpty()) {
                            cur.add(new Seg(fitted, seg.color(), seg.bold()));
                            curW += advanceWidth(fitted, seg.bold());
                        }
                    } else {
                        cur.add(new Seg(tok, seg.color(), seg.bold()));
                        curW += tw;
                    }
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
    private static final int KIND_PUA = 1;
    private static final int KIND_DEFAULT = 2;

    // Exact Nautical v12 minecraft:default advances (last-wins in default.json)
    private static final byte[] NAUTICAL_E2_ADV = {
            17, 11, 7, 8, 8, 8, 16, 17, 16, 16, 15, 17, 16, 17, 7, 16,
            17, 9, 17, 7, 16, 16, 17, 16, 21, 8, 18, 8, 17, 17, 17, 17,
            16, 17, 16, 17, 17, 8, 8, 17, 8, 17, 16, 8, 8, 9, 8, 16,
            17, 16, 8
    };
    private static final byte[] NAUTICAL_PREFIX_ADV = {
            59, 57, 47, 63, 47, 45, 71, 71, 59, 63, 41, 53, 51, 41, 65, 53
    };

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

    private static int charKind(int cp) {
        if (cp == ' ' || cp == '\u00A0') return KIND_SPACE;
        if (isPuaGlyph(cp)) return KIND_PUA;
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
            case KIND_SPACE -> c.font(FONT_DEFAULT)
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

    /** Exact Mojangles advance matching minecraft:default ascii.png and Nautical PUA glyphs. */
    public static int charAdvance(int cp, boolean bold) {
        if (cp == ' ' || cp == '\u00A0') {
            return 4;
        }
        if (isPuaGlyph(cp)) {
            return nauticalPuaAdvance(cp);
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
            int i = 0;
            while (i < s.length()) {
                int cp = s.codePointAt(i);
                int kind = charKind(cp);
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
                    moveTo(cursor + count * 4);
                } else {
                    int j = i + Character.charCount(cp);
                    while (j < s.length() && charKind(s.codePointAt(j)) == kind) {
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
