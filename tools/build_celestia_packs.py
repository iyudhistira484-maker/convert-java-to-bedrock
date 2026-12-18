#!/usr/bin/env python3
"""
Deterministic generator for CelestiaUI v2.0.0 (Warm Charcoal & Brass — Editorial Pixel Art):
  - dist/CelestiaUI-Bedrock.mcpack  (ui/server_form.json + original 9-slice & scenic banners)
  - dist/CelestiaUI-Java-RP.zip     (MC 1.21.11 format 75, flat obsidian widgets + custom bitmap font + canvas)
  - dist/CelestiaUI-Java-QuickActions-DP.zip (MC 1.21.9-1.21.11 format 88-94, G key & Pause menu)
  - celestiaui-preview.png          (1920x1080 illustrative showcase; skipped with --packs-only)

100% original CelestiaEarth pixel-art artwork, isolated celestiaearth:text/text_bold bitmap fonts
(never overriding minecraft:default, so server pack PUA badges/icons stay intact), and strict
zero-collision compatibility with existing server packs.
"""
import io
import json
import math
import os
import sys
import zipfile
from PIL import Image, ImageDraw, ImageFilter, ImageFont
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import celestia_pixel_art as _pa
import celestia_pixel_font as _pf
import celestia_warm_banners as _wb

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIST = os.path.join(REPO, "dist")
os.makedirs(DIST, exist_ok=True)


def rgba(hex_str, a=255):
    h = hex_str.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


CLEAR = (0, 0, 0, 0)

# ---------------------------------------------------------------------------
# Warm Charcoal & Brass Palette (v2.0.0 — uniform quiet stone + single brass accent)
# ---------------------------------------------------------------------------
INK          = rgba("#090807")
OBS_BASE     = rgba("#11100E", 246)
OBS_SOLID    = rgba("#11100E")
OBS_HEADER   = rgba("#151311", 252)
OBS_SURFACE  = rgba("#100F0D", 248)
OBS_CARD     = rgba("#181613", 250)
OBS_CARD_HI  = rgba("#201D18", 252)
OBS_BTN      = rgba("#1F1C18")
OBS_BTN_HI   = rgba("#2A2318")
OBS_BTN_DN   = rgba("#13110E")
OBS_BTN_DIS  = rgba("#131210")
OBS_BORDER   = rgba("#2E2923")
OBS_BORDER_S = rgba("#24201B")
OBS_BORDER_H = rgba("#6E5228")
OBS_SHEEN    = rgba("#3A332A")

TEXT_PRI     = rgba("#DDD6C9")
TEXT_BRIGHT  = rgba("#F3EFE8")
TEXT_MUTED   = rgba("#9A9184")
TEXT_DIM     = rgba("#635C52")

# Single restrained brass accent
BRASS_DK     = rgba("#523C1E")
BRASS_BD     = rgba("#78582A")
BRASS_MID    = rgba("#B8863B")
BRASS_HI     = rgba("#DDA654")
BRASS_SOFT   = rgba("#D49B4B")
BRASS_BG     = rgba("#1C1812", 250)
BRASS_BAR    = rgba("#292114")
BRASS_BAR_BD = rgba("#78582A")

# Harmonized muted semantic tokens (card frames stay uniform Warm Charcoal #2E2923!)
GRN_BG       = rgba("#181613", 250)
GRN_BORDER   = rgba("#2E2923")
GRN_MID      = rgba("#5C8563")
GRN_HI       = rgba("#82B088")
GRN_BAR      = rgba("#1F1C18")
GRN_BAR_BD   = rgba("#312B24")
GRN_BAR_HI   = rgba("#26221C")
GRN_CTA      = rgba("#2B2214")
GRN_CTA_HI   = rgba("#382C19")
GRN_DK       = rgba("#151B16")

BLU_BG       = rgba("#181613", 250)
BLU_BORDER   = rgba("#2E2923")
BLU_MID      = rgba("#617D96")
BLU_HI       = rgba("#89A8C2")
BLU_BAR      = rgba("#1F1C18")
BLU_BAR_BD   = rgba("#312B24")
BLU_BAR_HI   = rgba("#26221C")

# Featured (amber slot) gets the ONLY subtle burnished-brass card frame & CTA tint
AMB_BG       = rgba("#1A1712", 250)
AMB_BORDER   = rgba("#6E5228")
AMB_MID      = rgba("#B8863B")
AMB_HI       = rgba("#DDA654")
AMB_BAR      = rgba("#282014")
AMB_BAR_BD   = rgba("#78582A")
AMB_BAR_HI   = rgba("#332818")

SLT_BORDER   = rgba("#2E2923")
SLT_HI       = rgba("#DDD6C9")
SLT_BAR      = rgba("#1F1C18")
SLT_BAR_BD   = rgba("#312B24")

ROSE_HI      = rgba("#C98270")
ROSE         = rgba("#A65E4E")
ROSE_DK      = rgba("#261714")
ROSE_BD      = rgba("#6E3B30")
GOLD_ICON    = rgba("#DDA654")
GOLD_SHAD    = rgba("#855F29")


# ---------------------------------------------------------------------------
# Crisp pixel-art primitives (zero blur/anti-aliasing, 1px chamfer corners)
# ---------------------------------------------------------------------------
def make_flat_box(w, h, fill, border, top_sheen=None, corner_cut=1, top_accent=None):
    """Sleek modern pixel-crisp 1px-bordered box with optional 1px corner chamfer."""
    im = Image.new("RGBA", (w, h), CLEAR)
    px = im.load()
    for y in range(h):
        for x in range(w):
            is_corner = corner_cut >= 1 and (x in (0, w - 1)) and (y in (0, h - 1))
            if is_corner:
                continue
            on_edge = x == 0 or y == 0 or x == w - 1 or y == h - 1
            on_chamfer = corner_cut >= 1 and (
                (x == 1 and y in (1, h - 2)) or (x == w - 2 and y in (1, h - 2))
            )
            if on_edge or on_chamfer:
                if top_accent is not None and y == 0 and 1 <= x <= w - 2:
                    px[x, y] = top_accent
                else:
                    px[x, y] = border
            else:
                if top_sheen is not None and y == 1:
                    px[x, y] = top_sheen
                else:
                    px[x, y] = fill
    return im


def make_hover_rim(w, h, rim_col, inner_tint=None, corner_cut=1):
    """Transparent-center bright 1px border frame rendered above cards on hover."""
    im = Image.new("RGBA", (w, h), CLEAR)
    px = im.load()
    for y in range(h):
        for x in range(w):
            if corner_cut >= 1 and (x in (0, w - 1)) and (y in (0, h - 1)):
                continue
            on_edge = x == 0 or y == 0 or x == w - 1 or y == h - 1
            on_chamfer = corner_cut >= 1 and (
                (x == 1 and y in (1, h - 2)) or (x == w - 2 and y in (1, h - 2))
            )
            if on_edge or on_chamfer:
                px[x, y] = rim_col
            elif inner_tint is not None and (x == 1 or y == 1 or x == w - 2 or y == h - 2):
                px[x, y] = inner_tint
    return im


def make_pressed_rim(w, h, rim_col, wash):
    im = make_hover_rim(w, h, rim_col, inner_tint=None, corner_cut=1)
    px = im.load()
    for y in range(1, h - 1):
        for x in range(1, w - 1):
            if px[x, y][3] == 0:
                px[x, y] = wash
    return im


def make_close_button(state="default"):
    w = h = 16
    if state == "hover":
        im = make_flat_box(w, h, ROSE_DK, ROSE, top_sheen=rgba("#3E1E26"), corner_cut=1)
        xcol = TEXT_BRIGHT
    elif state == "pressed":
        im = make_flat_box(w, h, rgba("#1D0E12"), ROSE_BD, corner_cut=1)
        xcol = rgba("#FCA5A5")
    else:
        im = make_flat_box(w, h, rgba("#151311"), OBS_BORDER_S, top_sheen=rgba("#26221D"), corner_cut=1)
        xcol = TEXT_MUTED
    px = im.load()
    # Crisp 6x6 symmetric X centered in 16x16 (5..10)
    for i in range(6):
        px[5 + i, 5 + i] = xcol
        px[10 - i, 5 + i] = xcol
    return im


def make_icon_disc(size=28, featured=False):
    """Refined chamfered warm-basalt medallion behind card icons."""
    return _wb.make_icon_medallion(size, featured=featured)


def make_divider_h(w=160, h=5):
    """Ultra-slim modern 1px horizontal hairline divider with subtle center diamond."""
    im = Image.new("RGBA", (w, h), CLEAR)
    px = im.load()
    cy = h // 2
    cx = w // 2
    for x in range(w):
        dist = abs(x - cx) / max(1, cx)
        if dist < 0.72:
            px[x, cy] = rgba("#2E2923", 220)
        elif dist < 0.90:
            px[x, cy] = rgba("#24201B", 160)
        else:
            px[x, cy] = rgba("#1A1714", 90)
    # Crisp 3x3 antique-brass diamond in center
    px[cx, cy] = BRASS_MID
    for ox, oy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
        if 0 <= cx + ox < w and 0 <= cy + oy < h:
            px[cx + ox, cy + oy] = BRASS_DK
    return im


def make_scroll_track():
    return make_flat_box(4, 12, rgba("#0C0B0A", 220), rgba("#1E1B17", 200), corner_cut=0)


def make_scroll_box():
    return make_flat_box(4, 12, rgba("#3D352C", 240), rgba("#594D3F", 250), corner_cut=0)


# ---------------------------------------------------------------------------
# 100% Original CelestiaEarth Miniature Pixel-Art Card Banners (108x48)
# No copied art, no baked text, crisp 1px nearest-neighbor voxel landscapes.
# ---------------------------------------------------------------------------
def _step_grad(stops, y, steps=5):
    for i in range(len(stops) - 1):
        y0, c0 = stops[i]
        y1, c1 = stops[i + 1]
        if y0 <= y <= y1:
            t = round(((y - y0) / max(1, y1 - y0)) * steps) / steps
            return tuple(int(c0[k] + (c1[k] - c0[k]) * t) for k in range(3)) + (255,)
    return stops[-1][1]


def _frame_banner(im, border_col, inner_hi):
    w, h = im.size
    px = im.load()
    for y in range(h):
        for x in range(w):
            if (x in (0, w - 1)) and (y in (0, h - 1)):
                px[x, y] = CLEAR
            elif x == 0 or y == 0 or x == w - 1 or y == h - 1:
                px[x, y] = border_col
            elif (x == 1 and y in (1, h - 2)) or (x == w - 2 and y in (1, h - 2)):
                px[x, y] = border_col
            elif y == 1:
                c = px[x, y]
                px[x, y] = (
                    min(255, (c[0] * 2 + inner_hi[0]) // 3),
                    min(255, (c[1] * 2 + inner_hi[1]) // 3),
                    min(255, (c[2] * 2 + inner_hi[2]) // 3),
                    255,
                )
    return im


def make_banner_green(w=150, h=46):
    return _wb.make_banner_green(w, h)


def make_banner_blue(w=150, h=46):
    return _wb.make_banner_blue(w, h)


def make_banner_amber(w=150, h=46):
    return _wb.make_banner_amber(w, h)


def make_banner_slate(w=150, h=46):
    return _wb.make_banner_slate(w, h)


def make_banner_earth(w=166, h=42):
    return _wb.make_banner_earth(w, h)


def make_pack_icon(size=64):
    return _wb.make_pack_icon_warm(size)


# ---------------------------------------------------------------------------
# Handcrafted 9x9 bitmap sprite icons for Java assets/celestiaearth/font/ui.json
# Strictly icons (U+E801..U+E80F), NEVER letters/text!
# ---------------------------------------------------------------------------
def draw_glyph(pattern, palette):
    h = len(pattern)
    w = len(pattern[0])
    im = Image.new("RGBA", (w, h), CLEAR)
    px = im.load()
    for y, row in enumerate(pattern):
        for x, ch in enumerate(row):
            if ch in palette:
                px[x, y] = palette[ch]
    return im


def make_java_ui_icons():
    P = {
        "k": INK, "c": TEXT_BRIGHT, "b": TEXT_MUTED, "d": TEXT_DIM,
        "m": BLU_MID, "M": BLU_HI, "e": GRN_MID, "E": GRN_HI, "s": GRN_BORDER,
        "w": AMB_BORDER, "W": AMB_MID, "g": GOLD_ICON, "G": GOLD_SHAD,
        "t": rgba("#1D4E9E"), "r": ROSE_HI, "R": ROSE,
    }
    return {
        "e801_star": draw_glyph([
            "....k....", "...kMk...", "..kMcmk..", ".kMcccmk.", "kMccMccmk",
            ".kmcccmk.", "..kmcmk..", "...kmk...", "....k....",
        ], P),
        "e802_coin": draw_glyph([
            "..kkkkk..", ".kggcggk.", "kgcgggGgk", "kgggcgGgk", "kgggcgGgk",
            "kgggcgGgk", "kgggGGGgk", ".kGGGGGk.", "..kkkkk..",
        ], P),
        "e803_gem": draw_glyph([
            "..kkkkk..", ".kMMcMMk.", "kMmmmmmmk", "kMmcmmmmk", ".kmttmmk.",
            "..ktttk..", "...ktk...", "....k....", ".........",
        ], P),
        "e804_shield": draw_glyph([
            ".kkkkkkk.", "kEEeeeeek", "kEeccceek", "kEecMceek", "kEeccceek",
            ".keeeesk.", "..keesk..", "...ksk...", "....k....",
        ], P),
        "e805_flag": draw_glyph([
            ".kk......", ".kWkkkkk.", ".kWccbbbk", ".kWcbmbbk", ".kWbbdddk",
            ".kWkkkkk.", ".kw......", ".kw......", "kwwk.....",
        ], P),
        "e806_sword": draw_glyph([
            "......kkk", ".....kMMk", "....kMcmk", "...kMcmk.", ".kkMcmk..",
            ".kbbmk...", "..kWk....", ".kWkk....", ".kk......",
        ], P),
        "e807_pick": draw_glyph([
            "..kkkkk..", ".kMccMMk.", "kMkkWkkMk", "kk..W..kk", "....w....",
            "...kwk...", "...kwk...", "...kwk...", "....k....",
        ], P),
        "e808_vote": draw_glyph([
            "....k....", "...kck...", "kkkcgckkk", "kcgggggGk", ".kggggGk.",
            "..kggGk..", ".kgk.kGk.", ".kk...kk.", ".........",
        ], P),
        "e809_kd": draw_glyph([
            "..kkkkk..", ".kccccck.", "kcckckcck", "kcckckcck", "kccccccbk",
            ".kcbkbck.", "..kckck..", "..kkkkk..", ".........",
        ], P),
        "e80a_compass": draw_glyph([
            "..kkkkk..", ".kbbMbbk.", "kbmMRmmbk", "kbmRRmmbk", "kbmmccmbk",
            "kbmmccmbk", "kbmmmmbbk", ".kdddddk.", "..kkkkk..",
        ], P),
        "e80b_globe": draw_glyph([
            "..kkkkk..", ".kttEEtk.", "ktEEEtttk", "ktEEtteek", "ktttteesk",
            "ktteeessk", "ktttesstk", ".ktttttk.", "..kkkkk..",
        ], P),
        "e80c_leaf": draw_glyph([
            "....kkkk.", "...kEEEek", "..kEEceek", ".kEEceesk", ".kEceessk",
            ".kceessk.", "kWssssk..", "kk.kkk...", ".........",
        ], P),
        "e80d_pin": draw_glyph([
            "..kkkkk..", ".krRRRrk.", "krRccRRrk", "krRccRRrk", ".krRRRrk.",
            "..krRrk..", "...krk...", "....k....", ".........",
        ], P),
        "e80e_book": draw_glyph([
            ".kkkkkkk.", "kWWWWWcwk", "kWcccccwk", "kWbbbbbwk", "kWcccccwk",
            "kWbbbbbwk", "kWcccccwk", "kwwwwwwwk", ".kkkkkkk.",
        ], P),
        "e80f_divider": make_divider_h(160, 5),
    }


# ---------------------------------------------------------------------------
# Strict nearest-neighbor 9-slice compositor
# ---------------------------------------------------------------------------
def render_nineslice(src, dst_w, dst_h, border, tile_inner=False):
    if isinstance(border, int):
        bl = bt = br = bb = border
    else:
        bl, bt, br, bb = border
    sw, sh = src.size
    dst_w = max(dst_w, bl + br + 1)
    dst_h = max(dst_h, bt + bb + 1)
    out = Image.new("RGBA", (dst_w, dst_h), CLEAR)
    mw_d = dst_w - bl - br
    mh_d = dst_h - bt - bb

    def paste_part(sx0, sy0, sx1, sy1, dx0, dy0, dw, dh, tile=False):
        if sx1 <= sx0 or sy1 <= sy0 or dw <= 0 or dh <= 0:
            return
        crop = src.crop((sx0, sy0, sx1, sy1))
        cw, ch = crop.size
        if tile:
            for ty in range(0, dh, ch):
                for tx in range(0, dw, cw):
                    sub = crop.crop((0, 0, min(cw, dw - tx), min(ch, dh - ty)))
                    out.paste(sub, (dx0 + tx, dy0 + ty))
        else:
            if crop.size != (dw, dh):
                crop = crop.resize((dw, dh), Image.Resampling.NEAREST)
            out.paste(crop, (dx0, dy0))

    paste_part(0, 0, bl, bt, 0, 0, bl, bt)
    paste_part(sw - br, 0, sw, bt, dst_w - br, 0, br, bt)
    paste_part(0, sh - bb, bl, sh, 0, dst_h - bb, bl, bb)
    paste_part(sw - br, sh - bb, sw, sh, dst_w - br, dst_h - bb, br, bb)
    paste_part(bl, 0, sw - br, bt, bl, 0, mw_d, bt, tile=True)
    paste_part(bl, sh - bb, sw - br, sh, bl, dst_h - bb, mw_d, bb, tile=True)
    paste_part(0, bt, bl, sh - bb, 0, bt, bl, mh_d, tile=True)
    paste_part(sw - br, bt, sw, sh - bb, dst_w - br, bt, br, mh_d, tile=True)
    paste_part(bl, bt, sw - br, sh - bb, bl, bt, mw_d, mh_d, tile=tile_inner)
    return out


def png_bytes(img):
    buf = io.BytesIO()
    img.save(buf, format="PNG", optimize=True)
    return buf.getvalue()


def json_bytes(obj):
    return (json.dumps(obj, indent=2, ensure_ascii=False) + "\n").encode("utf-8")


# ---------------------------------------------------------------------------
# Generate all original sprites
# ---------------------------------------------------------------------------

def make_banner_profile(w=324, h=52):
    return _wb.make_banner_profile(w, h)


def make_profile_crest():
    """Original 16x16 native sel-out Earth globe crest for Bedrock /profile hero banner."""
    return dict(_pa.make_icons_16())["globe"].copy()


sprites = {
    "sheet_obsidian":        make_flat_box(24, 24, OBS_BASE, OBS_BORDER, top_sheen=OBS_SHEEN, corner_cut=1),
    "surface_dark":          make_flat_box(16, 16, OBS_SURFACE, OBS_BORDER_S, corner_cut=1),
    "card_slate":            make_flat_box(16, 16, OBS_CARD, OBS_BORDER, top_sheen=rgba("#38322A"), corner_cut=1),
    "card_green":            make_flat_box(16, 16, OBS_CARD, OBS_BORDER, top_sheen=rgba("#38322A"), corner_cut=1),
    "card_blue":             make_flat_box(16, 16, OBS_CARD, OBS_BORDER, top_sheen=rgba("#38322A"), corner_cut=1),
    "card_amber":            make_flat_box(16, 16, AMB_BG, AMB_BORDER, top_sheen=rgba("#8F6A34"), corner_cut=1),
    # Single cohesive antique-brass hover/press rim (zero rainbow neon!)
    "card_hover_rim_slate":  make_hover_rim(16, 16, BRASS_MID, inner_tint=rgba("#DDA654", 36)),
    "card_hover_rim_green":  make_hover_rim(16, 16, BRASS_MID, inner_tint=rgba("#DDA654", 36)),
    "card_hover_rim_blue":   make_hover_rim(16, 16, BRASS_MID, inner_tint=rgba("#DDA654", 36)),
    "card_hover_rim_amber":  make_hover_rim(16, 16, BRASS_HI,  inner_tint=rgba("#DDA654", 54)),
    "card_press_rim_slate":  make_pressed_rim(16, 16, BRASS_SOFT, rgba("#DDA654", 16)),
    "card_press_rim_green":  make_pressed_rim(16, 16, BRASS_SOFT, rgba("#DDA654", 16)),
    "card_press_rim_blue":   make_pressed_rim(16, 16, BRASS_SOFT, rgba("#DDA654", 16)),
    "card_press_rim_amber":  make_pressed_rim(16, 16, BRASS_HI,   rgba("#DDA654", 24)),
    "bar_slate":             make_flat_box(16, 12, SLT_BAR, SLT_BAR_BD, corner_cut=1),
    "bar_green":             make_flat_box(16, 12, GRN_BAR, GRN_BAR_BD, corner_cut=1),
    "bar_blue":              make_flat_box(16, 12, BLU_BAR, BLU_BAR_BD, corner_cut=1),
    "bar_amber":             make_flat_box(16, 12, AMB_BAR, AMB_BAR_BD, corner_cut=1),
    "tab_idle":              make_flat_box(16, 12, rgba("#151311"), OBS_BORDER_S, corner_cut=1),
    "tab_hover":             make_flat_box(16, 12, rgba("#211C16"), BRASS_BD, corner_cut=1),
    "tab_active":            make_flat_box(16, 12, rgba("#261F15"), BRASS_MID, top_accent=BRASS_HI, corner_cut=1),
    "banner_green":          make_banner_green(150, 46),
    "banner_blue":           make_banner_blue(150, 46),
    "banner_amber":          make_banner_amber(150, 46),
    "banner_slate":          make_banner_slate(150, 46),
    "banner_profile":        make_banner_profile(280, 44),
    "profile_crest":         Image.new("RGBA", (18, 18), CLEAR),
    "pbanner_green":         make_banner_green(92, 26),
    "pbanner_blue":          make_banner_blue(92, 26),
    "pbanner_amber":         make_banner_amber(92, 26),
    "pbanner_slate":         make_banner_slate(92, 26),
    "icon_disc":             make_icon_disc(26),
    # Warm Charcoal & Brass buttons & inputs (shared with Java RP widget/* overrides)
    "btn_default":           make_flat_box(24, 24, OBS_BTN, OBS_BORDER, top_sheen=OBS_SHEEN, corner_cut=1),
    "btn_hover":             make_flat_box(24, 24, OBS_BTN_HI, BRASS_MID, top_sheen=rgba("#4A3A22"), corner_cut=1),
    "btn_pressed":           make_flat_box(24, 24, OBS_BTN_DN, BRASS_DK, corner_cut=1),
    "btn_disabled":          make_flat_box(24, 24, OBS_BTN_DIS, rgba("#1D1A16"), corner_cut=1),
    "btn_cta":               make_flat_box(24, 24, GRN_CTA, BRASS_MID, top_sheen=rgba("#4D3B20"), corner_cut=1),
    "btn_cta_hover":         make_flat_box(24, 24, GRN_CTA_HI, BRASS_HI, top_sheen=rgba("#634C28"), corner_cut=1),
    "text_field":            make_flat_box(24, 24, rgba("#0C0B0A"), OBS_BORDER, corner_cut=1),
    "text_field_hi":         make_flat_box(24, 24, rgba("#14120F"), BRASS_MID, corner_cut=1),
    "icon_frame":            make_flat_box(20, 20, rgba("#100F0D"), OBS_BORDER_S, corner_cut=1),
    "btn_close_default":     make_close_button("default"),
    "btn_close_hover":       make_close_button("hover"),
    "btn_close_pressed":     make_close_button("pressed"),
    "accent_line_amber":     Image.new("RGBA", (4, 1), AMB_HI),
    "divider_line":          make_divider_h(160, 5),
    "scroll_track":          make_scroll_track(),
    "scroll_box":            make_scroll_box(),
    "dim_backdrop":          Image.new("RGBA", (2, 2), INK),
    "pack_icon":             make_pack_icon(64),
}
java_icons = make_java_ui_icons()


# ---------------------------------------------------------------------------
# Bedrock JSON UI helpers (100% isolated ui/server_form.json)
# ---------------------------------------------------------------------------
def _accent_vis(accent):
    """Returns bindings matching invisible 4-char valid MC color prefix tags."""
    if accent == "green":
        expr = "(not ((#form_button_text - '\u00A71\u00A7a') = #form_button_text))"
    elif accent == "blue":
        expr = "(not ((#form_button_text - '\u00A71\u00A7b') = #form_button_text))"
    elif accent == "amber":
        expr = "(not ((#form_button_text - '\u00A71\u00A76') = #form_button_text))"
    else:
        expr = "((#form_button_text - '\u00A71\u00A7a' - '\u00A71\u00A7b' - '\u00A71\u00A76') = #form_button_text)"
    return [
        {
            "binding_type": "collection",
            "binding_collection_name": "form_buttons",
            "binding_name": "#form_button_text",
        },
        {
            "binding_type": "view",
            "source_property_name": expr,
            "target_property_name": "#visible",
        },
    ]


def _stacked_accent_images(prefix, size, layer=1, offset=None, anchor="center", bilinear=None):
    out = []
    for acc in ("slate", "green", "blue", "amber"):
        node = {
            "type": "image",
            "texture": f"textures/celestiaui/{prefix}_{acc}",
            "size": size,
            "anchor_from": anchor,
            "anchor_to": anchor,
            "layer": layer,
            "bindings": _accent_vis(acc),
        }
        if offset is not None:
            node["offset"] = offset
        if bilinear is not None:
            node["bilinear"] = bilinear
        out.append({f"{prefix}_{acc}": node})
    return out


def _header_bar(subtitle_text, show_tabs=True):
    right_controls = []
    if show_tabs:
        right_controls.append({
            "tab_row": {
                "type": "stack_panel",
                "orientation": "horizontal",
                "size": ["100%c", 16],
                "anchor_from": "top_left",
                "anchor_to": "top_left",
                "collection_name": "form_buttons",
                "factory": {
                    "name": "buttons",
                    "control_ids": {
                        "button": "server_form.celestia_tab_pill_wrap",
                        "label": "server_form.celestia_empty",
                        "header": "server_form.celestia_empty",
                        "divider": "server_form.celestia_empty",
                    },
                },
                "bindings": [
                    {
                        "binding_name": "#form_button_contents",
                        "binding_name_override": "#collection_length",
                    }
                ],
            }
        })
        right_controls.append({"tab_close_gap": {"type": "panel", "size": [3, 16]}})
    right_controls.append({"close_btn@server_form.celestia_close_button": {}})

    title_width = "100% - 178px" if show_tabs else "100% - 24px"
    return {
        "header": {
            "type": "panel",
            "size": ["100% - 20px", 24],
            "offset": [0, 9],
            "anchor_from": "top_middle",
            "anchor_to": "top_middle",
            "layer": 2,
            "controls": [
                {
                    "title_col": {
                        "type": "panel",
                        "size": [title_width, 24],
                        "anchor_from": "top_left",
                        "anchor_to": "top_left",
                        "clip_children": True,
                        "controls": [
                            {
                                "title_lbl": {
                                    "type": "label",
                                    "text": "#celestia_title",
                                    "color": [0.95, 0.94, 0.91],
                                    "font_scale_factor": 1.0,
                                    "shadow": False,
                                    "text_alignment": "left",
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "size": ["100%", 13],
                                    "offset": [0, 0],
                                    "enable_profanity_filter": False,
                                    "bindings": [
                                        {"binding_name": "#title_text"},
                                        {
                                            "binding_type": "view",
                                            "source_property_name": (
                                                "(#title_text - '\u00A7b\u00A7c\u00A7e\u00A7p\u00A71'"
                                                " - '\u00A7b\u00A7c\u00A7e\u00A7p'"
                                                " - '\u00A7b\u00A7c\u00A7e\u00A7m'"
                                                " - '\u00A7b\u00A7c\u00A7e\u00A7w'"
                                                " - '\u00A7b\u00A7c\u00A7e\u00A7k'"
                                                " - '\u00A7b\u00A7c\u00A7e\u00A7f')"
                                            ),
                                            "target_property_name": "#celestia_title",
                                        },
                                    ],
                                }
                            },
                            {
                                "sub_lbl": {
                                    "type": "label",
                                    "text": subtitle_text,
                                    "color": [0.60, 0.57, 0.52],
                                    "font_scale_factor": 0.68,
                                    "shadow": False,
                                    "text_alignment": "left",
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "size": ["100%", 10],
                                    "offset": [0, 14],
                                }
                            },
                        ],
                    }
                },
                {
                    "right_tools": {
                        "type": "stack_panel",
                        "orientation": "horizontal",
                        "size": ["100%c", 16],
                        "anchor_from": "top_right",
                        "anchor_to": "top_right",
                        "offset": [0, 2],
                        "controls": right_controls,
                    }
                },
            ],
        }
    }


def _scroll_panel(name, content_ref, size, offset=None, anchor="top_left", scroll_w=3):
    node = {
        "size": size,
        "anchor_from": anchor,
        "anchor_to": anchor,
        "$show_background": False,
        "$scrolling_content": content_ref,
        "$scroll_size": [scroll_w, "100% - 2px"],
        "$scrolling_pane_size": [f"100% - {scroll_w + 4}px", "100%"],
        "$scrolling_pane_offset": [0, 0],
        "$scroll_bar_left_padding_size": [2, 0],
        "$scroll_bar_right_padding_size": [0, 0],
        "$scroll_track_image_control": "server_form.celestia_scroll_track",
        "$scroll_box_mouse_image_control": "server_form.celestia_scroll_box",
        "$scroll_box_touch_image_control": "server_form.celestia_scroll_box",
    }
    if offset is not None:
        node["offset"] = offset
    return {f"{name}@common.scrolling_panel": node}


def _tag_root_bindings(tag):
    return [
        {"binding_name": "#title_text"},
        {
            "binding_type": "view",
            "source_property_name": f"(not ((#title_text - '{tag}') = #title_text))",
            "target_property_name": "#visible",
        },
    ]


def _backdrop():
    return {
        "dim": {
            "type": "image",
            "texture": "textures/celestiaui/dim_backdrop",
            "size": ["100%", "100%"],
            "alpha": 0.58,
            "layer": 1,
        }
    }


def _make_grid_screen(tag, subtitle):
    return {
        "type": "panel",
        "size": ["100%", "100%"],
        "bindings": _tag_root_bindings(tag),
        "controls": [
            _backdrop(),
            {
                "sheet": {
                    "type": "image",
                    "texture": "textures/celestiaui/sheet_obsidian",
                    "size": ["94%", "92%"],
                    "max_size": [540, 316],
                    "min_size": [284, 172],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "layer": 2,
                    "controls": [
                        _header_bar(subtitle, show_tabs=True),
                        {
                            "grid_viewport": {
                                "type": "panel",
                                "size": ["100% - 20px", "100% - 92px"],
                                "offset": [0, 39],
                                "anchor_from": "top_middle",
                                "anchor_to": "top_middle",
                                "layer": 2,
                                "controls": [
                                    _scroll_panel(
                                        "card_scroll",
                                        "server_form.celestia_card_grid_wrap",
                                        ["100%", "100%"],
                                        scroll_w=3,
                                    )
                                ],
                            }
                        },
                        {
                            "info_strip": {
                                "type": "image",
                                "texture": "textures/celestiaui/surface_dark",
                                "size": ["100% - 20px", 28],
                                "offset": [0, -19],
                                "anchor_from": "bottom_middle",
                                "anchor_to": "bottom_middle",
                                "layer": 2,
                                "controls": [
                                    _scroll_panel(
                                        "info_scroll",
                                        "server_form.celestia_info_strip_content",
                                        ["100% - 12px", "100% - 6px"],
                                        anchor="center",
                                        scroll_w=2,
                                    )
                                ],
                            }
                        },
                        {
                            "footer_hint": {
                                "type": "label",
                                "text": "Ketuk kartu untuk membuka   |   Tab kanan atas pindah menu   |   ESC tutup",
                                "color": [0.42, 0.39, 0.35],
                                "font_scale_factor": 0.62,
                                "shadow": False,
                                "text_alignment": "center",
                                "anchor_from": "bottom_middle",
                                "anchor_to": "bottom_middle",
                                "offset": [0, -6],
                                "size": ["100% - 20px", 9],
                                "layer": 2,
                            }
                        },
                    ],
                }
            },
        ],
    }


def _make_split_screen(tag, subtitle, exclude_tag=None):
    if exclude_tag:
        bindings = [
            {"binding_name": "#title_text"},
            {
                "binding_type": "view",
                "source_property_name": (
                    f"((not ((#title_text - '{tag}') = #title_text))"
                    f" and ((#title_text - '{exclude_tag}') = #title_text))"
                ),
                "target_property_name": "#visible",
            },
        ]
    else:
        bindings = _tag_root_bindings(tag)
    return {
        "type": "panel",
        "size": ["100%", "100%"],
        "bindings": bindings,
        "controls": [
            _backdrop(),
            {
                "sheet": {
                    "type": "image",
                    "texture": "textures/celestiaui/sheet_obsidian",
                    "size": ["94%", "92%"],
                    "max_size": [540, 316],
                    "min_size": [284, 172],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "layer": 2,
                    "controls": [
                        _header_bar(subtitle, show_tabs=True),
                        {
                            "split_body": {
                                "type": "stack_panel",
                                "orientation": "horizontal",
                                "size": ["100% - 20px", "100% - 60px"],
                                "offset": [0, 39],
                                "anchor_from": "top_middle",
                                "anchor_to": "top_middle",
                                "layer": 2,
                                "controls": [
                                    {
                                        "left_card": {
                                            "type": "image",
                                            "texture": "textures/celestiaui/surface_dark",
                                            "size": ["56%", "100%"],
                                            "controls": [
                                                _scroll_panel(
                                                    "left_scroll",
                                                    "server_form.celestia_left_text_content",
                                                    ["100% - 14px", "100% - 12px"],
                                                    anchor="center",
                                                    scroll_w=3,
                                                )
                                            ],
                                        }
                                    },
                                    {"col_gap": {"type": "panel", "size": [8, "100%"]}},
                                    {
                                        "right_col": {
                                            "type": "panel",
                                            "size": ["fill", "100%"],
                                            "controls": [
                                                _scroll_panel(
                                                    "right_scroll",
                                                    "server_form.celestia_right_rows_content",
                                                    ["100%", "100%"],
                                                    scroll_w=3,
                                                )
                                            ],
                                        }
                                    },
                                ],
                            }
                        },
                        {
                            "footer_hint": {
                                "type": "label",
                                "text": "Ketuk aksi di kanan   |   Tab kanan atas pindah menu   |   ESC tutup",
                                "color": [0.42, 0.39, 0.35],
                                "font_scale_factor": 0.62,
                                "shadow": False,
                                "text_alignment": "center",
                                "anchor_from": "bottom_middle",
                                "anchor_to": "bottom_middle",
                                "offset": [0, -6],
                                "size": ["100% - 20px", 9],
                                "layer": 2,
                            }
                        },
                    ],
                }
            },
        ],
    }



def _make_profile_passport_screen(tag, subtitle):
    """Dedicated Bedrock /profile Passport screen: scenic hero banner + structured stats + 2-col mini banner cards."""
    return {
        "type": "panel",
        "size": ["100%", "100%"],
        "bindings": _tag_root_bindings(tag),
        "controls": [
            _backdrop(),
            {
                "sheet": {
                    "type": "image",
                    "texture": "textures/celestiaui/sheet_obsidian",
                    "size": ["94%", "92%"],
                    "max_size": [540, 316],
                    "min_size": [284, 172],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "layer": 2,
                    "controls": [
                        _header_bar(subtitle, show_tabs=True),
                        {
                            "passport_body": {
                                "type": "stack_panel",
                                "orientation": "horizontal",
                                "size": ["100% - 20px", "100% - 60px"],
                                "offset": [0, 39],
                                "anchor_from": "top_middle",
                                "anchor_to": "top_middle",
                                "layer": 2,
                                "controls": [
                                    {
                                        "left_passport": {
                                            "type": "image",
                                            "texture": "textures/celestiaui/card_blue",
                                            "size": ["52%", "100%"],
                                            "controls": [
                                                {
                                                    "hero_banner": {
                                                        "type": "image",
                                                        "texture": "textures/celestiaui/banner_profile",
                                                        "size": ["100% - 2px", 40],
                                                        "anchor_from": "top_middle",
                                                        "anchor_to": "top_middle",
                                                        "offset": [0, 1],
                                                        "bilinear": False,
                                                        "layer": 1,
                                                    }
                                                },
                                                {
                                                    "hero_crest_wrap": {
                                                        "type": "panel",
                                                        "size": [24, 24],
                                                        "anchor_from": "top_right",
                                                        "anchor_to": "top_right",
                                                        "offset": [-7, 9],
                                                        "layer": 2,
                                                        "controls": [
                                                            {
                                                                "disc": {
                                                                    "type": "image",
                                                                    "texture": "textures/celestiaui/icon_disc",
                                                                    "size": [24, 24],
                                                                    "bilinear": False,
                                                                    "layer": 1,
                                                                }
                                                            },
                                                            {
                                                                "crest": {
                                                                    "type": "image",
                                                                    "texture": "textures/celestiaui/profile_crest",
                                                                    "size": [16, 16],
                                                                    "anchor_from": "center",
                                                                    "anchor_to": "center",
                                                                    "bilinear": False,
                                                                    "layer": 2,
                                                                }
                                                            },
                                                        ],
                                                    }
                                                },
                                                _scroll_panel(
                                                    "passport_scroll",
                                                    "server_form.celestia_profile_text_content",
                                                    ["100% - 14px", "100% - 10px"],
                                                    anchor="center",
                                                    scroll_w=3,
                                                ),
                                            ],
                                        }
                                    },
                                    {"col_gap": {"type": "panel", "size": [8, "100%"]}},
                                    {
                                        "right_cards": {
                                            "type": "panel",
                                            "size": ["fill", "100%"],
                                            "controls": [
                                                _scroll_panel(
                                                    "pcard_scroll",
                                                    "server_form.celestia_profile_grid_wrap",
                                                    ["100%", "100%"],
                                                    scroll_w=3,
                                                )
                                            ],
                                        }
                                    },
                                ],
                            }
                        },
                        {
                            "footer_hint": {
                                "type": "label",
                                "text": "Ketuk kartu aksi di kanan   |   Tab kanan atas pindah menu   |   ESC tutup",
                                "color": [0.42, 0.39, 0.35],
                                "font_scale_factor": 0.62,
                                "shadow": False,
                                "text_alignment": "center",
                                "anchor_from": "bottom_middle",
                                "anchor_to": "bottom_middle",
                                "offset": [0, -6],
                                "size": ["100% - 20px", 9],
                                "layer": 2,
                            }
                        },
                    ],
                }
            },
        ],
    }


def _make_confirm_screen(tag):
    return {
        "type": "panel",
        "size": ["100%", "100%"],
        "bindings": _tag_root_bindings(tag),
        "controls": [
            _backdrop(),
            {
                "sheet": {
                    "type": "image",
                    "texture": "textures/celestiaui/sheet_obsidian",
                    "size": ["76%", "58%"],
                    "max_size": [360, 172],
                    "min_size": [220, 118],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "layer": 2,
                    "controls": [
                        {
                            "top_accent": {
                                "type": "image",
                                "texture": "textures/celestiaui/accent_line_amber",
                                "size": ["100% - 2px", 1],
                                "anchor_from": "top_middle",
                                "anchor_to": "top_middle",
                                "layer": 3,
                            }
                        },
                        _header_bar("Pastikan tindakan sebelum melanjutkan", show_tabs=False),
                        {
                            "msg_box": {
                                "type": "image",
                                "texture": "textures/celestiaui/surface_dark",
                                "size": ["100% - 20px", 42],
                                "offset": [0, 38],
                                "anchor_from": "top_middle",
                                "anchor_to": "top_middle",
                                "layer": 2,
                                "controls": [
                                    _scroll_panel(
                                        "confirm_scroll",
                                        "server_form.celestia_info_strip_content",
                                        ["100% - 12px", "100% - 8px"],
                                        anchor="center",
                                        scroll_w=2,
                                    )
                                ],
                            }
                        },
                        {
                            "confirm_btns": {
                                "type": "stack_panel",
                                "orientation": "horizontal",
                                "size": ["100% - 20px", 24],
                                "offset": [0, -14],
                                "anchor_from": "bottom_middle",
                                "anchor_to": "bottom_middle",
                                "layer": 2,
                                "collection_name": "form_buttons",
                                "factory": {
                                    "name": "buttons",
                                    "control_ids": {
                                        "button": "server_form.celestia_confirm_btn_wrap",
                                        "label": "server_form.celestia_empty",
                                        "header": "server_form.celestia_empty",
                                        "divider": "server_form.celestia_empty",
                                    },
                                },
                                "bindings": [
                                    {
                                        "binding_name": "#form_button_contents",
                                        "binding_name_override": "#collection_length",
                                    }
                                ],
                            }
                        },
                    ],
                }
            },
        ],
    }


def _form_click_mappings():
    return [
        {
            "from_button_id": "button.menu_select",
            "to_button_id": "button.form_button_click",
            "mapping_type": "pressed",
        },
        {
            "from_button_id": "button.menu_ok",
            "to_button_id": "button.form_button_click",
            "mapping_type": "pressed",
        },
    ]


# ---------------------------------------------------------------------------
# 1. Build dist/CelestiaUI-Bedrock.mcpack
# ---------------------------------------------------------------------------
def build_bedrock_mcpack():
    out_path = os.path.join(DIST, "CelestiaUI-Bedrock.mcpack")
    manifest = {
        "format_version": 2,
        "header": {
            "name": "CelestiaUI - Warm Charcoal & Brass",
            "description": "Skin UI modern gelap terisolasi (server_form.json) untuk CelestiaEarth. Font asli Mojangles.",
            "uuid": "9c4b2e81-6a1f-4d73-8b52-3e90a1f7c412",
            "version": [2, 2, 0],
            "min_engine_version": [1, 21, 70],
        },
        "modules": [
            {
                "type": "resources",
                "uuid": "5f18d402-3c7b-49e5-a164-7d23b8e9053a",
                "version": [2, 2, 0],
            }
        ],
    }

    strip_btn_tags = (
        "(#form_button_text - '\u00A71\u00A7a' - '\u00A71\u00A7b'"
        " - '\u00A71\u00A76' - '\u00A71\u00A79' - '\u00A71\u00A7f')"
    )
    strip_tab_tags = "(#form_button_text - '\u00A71\u00A79' - '\u00A71\u00A7f')"

    server_form = {
        "namespace": "server_form",
        "main_screen_content": {
            "modifications": [
                {
                    "array_name": "controls",
                    "operation": "insert_back",
                    "value": [
                        {
                            "celestia_server_form_factory": {
                                "type": "panel",
                                "factory": {
                                    "name": "server_form_factory",
                                    "control_ids": {
                                        "long_form": "@server_form.celestia_long_form_root",
                                        "custom_form": "@server_form.celestia_custom_form_root",
                                    },
                                },
                            }
                        }
                    ],
                }
            ]
        },
        "long_form": {
            "modifications": [
                {
                    "array_name": "bindings",
                    "operation": "insert_back",
                    "value": [
                        {"binding_name": "#title_text"},
                        {
                            "binding_type": "view",
                            "source_property_name": (
                                "((#title_text - '\u00A7b\u00A7c\u00A7e\u00A7p\u00A71'"
                                " - '\u00A7b\u00A7c\u00A7e\u00A7p'"
                                " - '\u00A7b\u00A7c\u00A7e\u00A7m'"
                                " - '\u00A7b\u00A7c\u00A7e\u00A7w'"
                                " - '\u00A7b\u00A7c\u00A7e\u00A7k') = #title_text)"
                            ),
                            "target_property_name": "#visible",
                        },
                    ],
                }
            ]
        },
        "custom_form": {
            "modifications": [
                {
                    "array_name": "bindings",
                    "operation": "insert_back",
                    "value": [
                        {"binding_name": "#title_text"},
                        {
                            "binding_type": "view",
                            "source_property_name": "((#title_text - '\u00A7b\u00A7c\u00A7e\u00A7f') = #title_text)",
                            "target_property_name": "#visible",
                        },
                    ],
                }
            ]
        },
        "celestia_empty": {
            "type": "panel",
            "size": [0, 0],
            "visible": False,
        },
        "celestia_scroll_track": {
            "type": "image",
            "texture": "textures/celestiaui/scroll_track",
            "size": ["100%", "100%"],
            "layer": 2,
        },
        "celestia_scroll_box": {
            "type": "image",
            "texture": "textures/celestiaui/scroll_box",
            "size": ["100%", "100%"],
            "layer": 4,
        },
        "celestia_close_button@common.button": {
            "size": [16, 16],
            "default_control": "default",
            "hover_control": "hover",
            "pressed_control": "pressed",
            "button_mappings": [
                {
                    "from_button_id": "button.menu_select",
                    "to_button_id": "button.menu_exit",
                    "mapping_type": "pressed",
                },
                {
                    "from_button_id": "button.menu_ok",
                    "to_button_id": "button.menu_exit",
                    "mapping_type": "pressed",
                },
            ],
            "controls": [
                {"default": {"type": "image", "texture": "textures/celestiaui/btn_close_default", "size": [16, 16], "bilinear": False}},
                {"hover": {"type": "image", "texture": "textures/celestiaui/btn_close_hover", "size": [16, 16], "bilinear": False}},
                {"pressed": {"type": "image", "texture": "textures/celestiaui/btn_close_pressed", "size": [16, 16], "bilinear": False}},
            ],
        },
        # Top-right clickable pill tab (filtered to buttons containing §1§9; §1§f = active)
        "celestia_tab_pill_wrap": {
            "type": "panel",
            "size": [39, 16],
            "bindings": [
                {
                    "binding_type": "collection",
                    "binding_collection_name": "form_buttons",
                    "binding_name": "#form_button_text",
                },
                {
                    "binding_type": "view",
                    "source_property_name": "(not ((#form_button_text - '\u00A71\u00A79') = #form_button_text))",
                    "target_property_name": "#visible",
                },
            ],
            "controls": [
                {
                    "pill@common.button": {
                        "size": [36, 16],
                        "anchor_from": "top_left",
                        "anchor_to": "top_left",
                        "default_control": "default",
                        "hover_control": "hover",
                        "pressed_control": "pressed",
                        "button_mappings": _form_click_mappings(),
                        "bindings": [
                            {"binding_type": "collection_details", "binding_collection_name": "form_buttons"}
                        ],
                        "controls": [
                            {
                                "default": {
                                    "type": "panel",
                                    "size": ["100%", "100%"],
                                    "controls": [
                                        {
                                            "bg_idle": {
                                                "type": "image",
                                                "texture": "textures/celestiaui/tab_idle",
                                                "size": ["100%", "100%"],
                                                "bindings": [
                                                    {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": "#form_button_text"},
                                                    {"binding_type": "view", "source_property_name": "((#form_button_text - '\u00A71\u00A7f') = #form_button_text)", "target_property_name": "#visible"},
                                                ],
                                            }
                                        },
                                        {
                                            "bg_active": {
                                                "type": "image",
                                                "texture": "textures/celestiaui/tab_active",
                                                "size": ["100%", "100%"],
                                                "bindings": [
                                                    {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": "#form_button_text"},
                                                    {"binding_type": "view", "source_property_name": "(not ((#form_button_text - '\u00A71\u00A7f') = #form_button_text))", "target_property_name": "#visible"},
                                                ],
                                            }
                                        },
                                    ],
                                }
                            },
                            {"hover": {"type": "image", "texture": "textures/celestiaui/tab_hover", "size": ["100%", "100%"]}},
                            {"pressed": {"type": "image", "texture": "textures/celestiaui/tab_active", "size": ["100%", "100%"]}},
                            {
                                "tab_lbl": {
                                    "type": "label",
                                    "text": "#celestia_tab_text",
                                    "color": [0.89, 0.86, 0.81],
                                    "font_scale_factor": 0.68,
                                    "shadow": False,
                                    "text_alignment": "center",
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "size": ["100% - 4px", "default"],
                                    "layer": 3,
                                    "enable_profanity_filter": False,
                                    "bindings": [
                                        {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": "#form_button_text"},
                                        {"binding_type": "view", "source_property_name": strip_tab_tags, "target_property_name": "#celestia_tab_text"},
                                    ],
                                }
                            },
                        ],
                    }
                }
            ],
        },
        # Multi-column tall card grid (3 cols on 720p GUI 3 / 1080p GUI 4; 2 cols on compact screens)
        "celestia_card_grid_wrap": {
            "type": "stack_panel",
            "orientation": "vertical",
            "size": ["100%", "100%c"],
            "controls": [
                {
                    "grid_holder": {
                        "type": "panel",
                        "size": ["100%", "100%c"],
                        "controls": [
                            {
                                "card_grid": {
                                    "type": "grid",
                                    "grid_rescaling_type": "horizontal",
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "size": ["100%", "default"],
                                    "collection_name": "form_buttons",
                                    "grid_item_template": "server_form.celestia_card_slot",
                                    "bindings": [
                                        {"binding_name": "#form_button_length"},
                                        {
                                            "binding_type": "view",
                                            "source_property_name": "(#form_button_length - 4)",
                                            "target_property_name": "#maximum_grid_items",
                                        },
                                    ],
                                }
                            }
                        ],
                    }
                },
                {"pad_bottom": {"type": "panel", "size": ["100%", 4]}},
            ],
        },
        "celestia_card_slot": {
            "type": "panel",
            "size": [166, 114],
            "controls": [
                {
                    "card_body": {
                        "type": "panel",
                        "size": [158, 106],
                        "anchor_from": "top_left",
                        "anchor_to": "top_left",
                        "offset": [3, 2],
                        "bindings": [
                            {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": "#form_button_text"},
                            {"binding_type": "view", "source_property_name": "((#form_button_text - '\u00A71\u00A79') = #form_button_text)", "target_property_name": "#visible"},
                        ],
                        "controls": (
                            _stacked_accent_images("card", ["100%", "100%"], layer=1)
                            + _stacked_accent_images("banner", [150, 46], layer=2, offset=[0, 3], anchor="top_middle", bilinear=False)
                            + [
                                {
                                    "icon_wrap": {
                                        "type": "panel",
                                        "size": [28, 28],
                                        "anchor_from": "top_middle",
                                        "anchor_to": "top_middle",
                                        "offset": [0, 14],
                                        "layer": 3,
                                        "bindings": [
                                            {
                                                "binding_type": "collection",
                                                "binding_collection_name": "form_buttons",
                                                "binding_name": "#form_button_texture",
                                            },
                                            {
                                                "binding_type": "view",
                                                "source_property_name": "(not ((#form_button_texture = '') or (#form_button_texture = 'loading')))",
                                                "target_property_name": "#visible",
                                            },
                                        ],
                                        "controls": [
                                            {
                                                "disc": {
                                                    "type": "image",
                                                    "texture": "textures/celestiaui/icon_disc",
                                                    "size": [28, 28],
                                                    "bilinear": False,
                                                    "layer": 1,
                                                }
                                            },
                                            {
                                                "item_icon": {
                                                    "type": "image",
                                                    "size": [20, 20],
                                                    "anchor_from": "center",
                                                    "anchor_to": "center",
                                                    "bilinear": False,
                                                    "layer": 2,
                                                    "bindings": [
                                                        {
                                                            "binding_name": "#form_button_texture",
                                                            "binding_name_override": "#texture",
                                                            "binding_type": "collection",
                                                            "binding_collection_name": "form_buttons",
                                                        },
                                                        {
                                                            "binding_name": "#form_button_texture_file_system",
                                                            "binding_name_override": "#texture_file_system",
                                                            "binding_type": "collection",
                                                            "binding_collection_name": "form_buttons",
                                                        },
                                                        {
                                                            "binding_type": "view",
                                                            "source_property_name": "(not ((#texture = '') or (#texture = 'loading')))",
                                                            "target_property_name": "#visible",
                                                        },
                                                    ],
                                                }
                                            },
                                        ],
                                    }
                                },
                                {
                                    "card_text_clip": {
                                        "type": "panel",
                                        "size": ["100% - 12px", 24],
                                        "anchor_from": "top_left",
                                        "anchor_to": "top_left",
                                        "offset": [6, 55],
                                        "clip_children": True,
                                        "layer": 4,
                                        "controls": [
                                            {
                                                "card_lbl": {
                                                    "type": "label",
                                                    "text": "#celestia_card_text",
                                                    "color": [0.93, 0.91, 0.87],
                                                    "font_scale_factor": 0.72,
                                                    "line_padding": 1,
                                                    "shadow": False,
                                                    "text_alignment": "left",
                                                    "anchor_from": "top_left",
                                                    "anchor_to": "top_left",
                                                    "size": ["100%", "default"],
                                                    "enable_profanity_filter": False,
                                                    "bindings": [
                                                        {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": "#form_button_text"},
                                                        {"binding_type": "view", "source_property_name": strip_btn_tags, "target_property_name": "#celestia_card_text"},
                                                    ],
                                                }
                                            }
                                        ],
                                    }
                                },
                            ]
                            + _stacked_accent_images("bar", [104, 15], layer=3, offset=[0, -5], anchor="bottom_middle")
                            + [
                                {
                                    "bar_lbl": {
                                        "type": "label",
                                        "text": "BUKA",
                                        "color": [0.87, 0.84, 0.79],
                                        "font_scale_factor": 0.64,
                                        "shadow": False,
                                        "text_alignment": "center",
                                        "anchor_from": "bottom_middle",
                                        "anchor_to": "center",
                                        "offset": [0, -12],
                                        "size": [104, "default"],
                                        "layer": 4,
                                    }
                                },
                                {
                                    "card_click@common.button": {
                                        "size": ["100%", "100%"],
                                        "layer": 6,
                                        "default_control": "default",
                                        "hover_control": "hover",
                                        "pressed_control": "pressed",
                                        "button_mappings": _form_click_mappings(),
                                        "bindings": [
                                            {"binding_type": "collection_details", "binding_collection_name": "form_buttons"}
                                        ],
                                        "controls": [
                                            {"default": {"type": "panel"}},
                                            {
                                                "hover": {
                                                    "type": "panel",
                                                    "size": ["100%", "100%"],
                                                    "controls": _stacked_accent_images("card_hover_rim", ["100%", "100%"], layer=1),
                                                }
                                            },
                                            {
                                                "pressed": {
                                                    "type": "panel",
                                                    "size": ["100%", "100%"],
                                                    "controls": _stacked_accent_images("card_press_rim", ["100%", "100%"], layer=1),
                                                }
                                            },
                                        ],
                                    }
                                },
                            ]
                        ),
                    }
                }
            ],
        },
        # Bottom strip & confirm message content
        "celestia_info_strip_content": {
            "type": "panel",
            "size": ["100%", "100%c"],
            "controls": [
                {
                    "info_lbl": {
                        "type": "label",
                        "text": "#form_text",
                        "color": [0.87, 0.84, 0.79],
                        "font_scale_factor": 0.72,
                        "line_padding": 1,
                        "shadow": False,
                        "text_alignment": "left",
                        "anchor_from": "top_left",
                        "anchor_to": "top_left",
                        "size": ["100%", "default"],
                        "enable_profanity_filter": False,
                        "bindings": [{"binding_name": "#form_text"}],
                    }
                }
            ],
        },
        # Split dashboard left text & right flat accent rows
        "celestia_left_text_content": {
            "type": "panel",
            "size": ["100%", "100%c"],
            "controls": [
                {
                    "body_lbl": {
                        "type": "label",
                        "text": "#form_text",
                        "color": [0.91, 0.88, 0.84],
                        "font_scale_factor": 0.78,
                        "line_padding": 2,
                        "shadow": False,
                        "text_alignment": "left",
                        "anchor_from": "top_left",
                        "anchor_to": "top_left",
                        "size": ["100%", "default"],
                        "enable_profanity_filter": False,
                        "bindings": [{"binding_name": "#form_text"}],
                    }
                }
            ],
        },
        "celestia_right_rows_content": {
            "type": "stack_panel",
            "orientation": "vertical",
            "size": ["100%", "100%c"],
            "collection_name": "form_buttons",
            "factory": {
                "name": "buttons",
                "control_ids": {
                    "button": "server_form.celestia_row_btn_wrap",
                    "label": "server_form.celestia_empty",
                    "header": "server_form.celestia_empty",
                    "divider": "server_form.celestia_empty",
                },
            },
            "bindings": [
                {
                    "binding_name": "#form_button_contents",
                    "binding_name_override": "#collection_length",
                }
            ],
        },
        "celestia_row_btn_wrap": {
            "type": "panel",
            "size": ["100%", 25],
            "bindings": [
                {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": "#form_button_text"},
                {"binding_type": "view", "source_property_name": "((#form_button_text - '\u00A71\u00A79') = #form_button_text)", "target_property_name": "#visible"},
            ],
            "controls": [
                {
                    "row_card": {
                        "type": "panel",
                        "size": ["100%", 22],
                        "anchor_from": "top_left",
                        "anchor_to": "top_left",
                        "controls": (
                            _stacked_accent_images("card", ["100%", "100%"], layer=1)
                            + [
                                {
                                    "row_inner": {
                                        "type": "stack_panel",
                                        "orientation": "horizontal",
                                        "size": ["100% - 10px", 16],
                                        "anchor_from": "center",
                                        "anchor_to": "center",
                                        "layer": 2,
                                        "controls": [
                                            {
                                                "row_icon_slot": {
                                                    "type": "panel",
                                                    "size": [19, 16],
                                                    "bindings": [
                                                        {
                                                            "binding_type": "collection",
                                                            "binding_collection_name": "form_buttons",
                                                            "binding_name": "#form_button_texture",
                                                        },
                                                        {
                                                            "binding_type": "view",
                                                            "source_property_name": "(not ((#form_button_texture = '') or (#form_button_texture = 'loading')))",
                                                            "target_property_name": "#visible",
                                                        },
                                                    ],
                                                    "controls": [
                                                        {
                                                            "row_icon": {
                                                                "type": "image",
                                                                "size": [14, 14],
                                                                "anchor_from": "left_middle",
                                                                "anchor_to": "left_middle",
                                                                "bilinear": False,
                                                                "bindings": [
                                                                    {"binding_name": "#form_button_texture", "binding_name_override": "#texture", "binding_type": "collection", "binding_collection_name": "form_buttons"},
                                                                    {"binding_name": "#form_button_texture_file_system", "binding_name_override": "#texture_file_system", "binding_type": "collection", "binding_collection_name": "form_buttons"},
                                                                    {"binding_type": "view", "source_property_name": "(not ((#texture = '') or (#texture = 'loading')))", "target_property_name": "#visible"},
                                                                ],
                                                            }
                                                        }
                                                    ],
                                                }
                                            },
                                            {
                                                "row_lbl_wrap": {
                                                    "type": "panel",
                                                    "size": ["fill", "100%"],
                                                    "clip_children": True,
                                                    "controls": [
                                                        {
                                                            "row_lbl": {
                                                                "type": "label",
                                                                "text": "#celestia_row_text",
                                                                "color": [0.92, 0.90, 0.86],
                                                                "font_scale_factor": 0.76,
                                                                "shadow": False,
                                                                "text_alignment": "left",
                                                                "anchor_from": "left_middle",
                                                                "anchor_to": "left_middle",
                                                                "size": ["100%", "default"],
                                                                "enable_profanity_filter": False,
                                                                "bindings": [
                                                                    {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": "#form_button_text"},
                                                                    {"binding_type": "view", "source_property_name": strip_btn_tags, "target_property_name": "#celestia_row_text"},
                                                                ],
                                                            }
                                                        }
                                                    ],
                                                }
                                            },
                                        ],
                                    }
                                },
                                {
                                    "row_click@common.button": {
                                        "size": ["100%", "100%"],
                                        "layer": 5,
                                        "default_control": "default",
                                        "hover_control": "hover",
                                        "pressed_control": "pressed",
                                        "button_mappings": _form_click_mappings(),
                                        "bindings": [
                                            {"binding_type": "collection_details", "binding_collection_name": "form_buttons"}
                                        ],
                                        "controls": [
                                            {"default": {"type": "panel"}},
                                            {"hover": {"type": "panel", "size": ["100%", "100%"], "controls": _stacked_accent_images("card_hover_rim", ["100%", "100%"], layer=1)}},
                                            {"pressed": {"type": "panel", "size": ["100%", "100%"], "controls": _stacked_accent_images("card_press_rim", ["100%", "100%"], layer=1)}},
                                        ],
                                    }
                                },
                            ]
                        ),
                    }
                }
            ],
        },
        # Side-by-side buttons inside compact Confirm modal
        "celestia_confirm_btn_wrap": {
            "type": "panel",
            "size": ["fill", 24],
            "controls": [
                {
                    "c_card": {
                        "type": "panel",
                        "size": ["100% - 6px", 24],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "controls": (
                            _stacked_accent_images("bar", ["100%", "100%"], layer=1)
                            + [
                                {
                                    "c_lbl": {
                                        "type": "label",
                                        "text": "#celestia_confirm_text",
                                        "color": [0.95, 0.94, 0.91],
                                        "font_scale_factor": 0.78,
                                        "shadow": False,
                                        "text_alignment": "center",
                                        "anchor_from": "center",
                                        "anchor_to": "center",
                                        "size": ["100% - 8px", "default"],
                                        "layer": 2,
                                        "enable_profanity_filter": False,
                                        "bindings": [
                                            {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": "#form_button_text"},
                                            {"binding_type": "view", "source_property_name": strip_btn_tags, "target_property_name": "#celestia_confirm_text"},
                                        ],
                                    }
                                },
                                {
                                    "c_click@common.button": {
                                        "size": ["100%", "100%"],
                                        "layer": 5,
                                        "default_control": "default",
                                        "hover_control": "hover",
                                        "pressed_control": "pressed",
                                        "button_mappings": _form_click_mappings(),
                                        "bindings": [
                                            {"binding_type": "collection_details", "binding_collection_name": "form_buttons"}
                                        ],
                                        "controls": [
                                            {"default": {"type": "panel"}},
                                            {"hover": {"type": "panel", "size": ["100%", "100%"], "controls": _stacked_accent_images("card_hover_rim", ["100%", "100%"], layer=1)}},
                                            {"pressed": {"type": "panel", "size": ["100%", "100%"], "controls": _stacked_accent_images("card_press_rim", ["100%", "100%"], layer=1)}},
                                        ],
                                    }
                                },
                            ]
                        ),
                    }
                }
            ],
        },

        # Dedicated Passport /profile text + 2-col mini banner-card grid
        "celestia_profile_text_content": {
            "type": "panel",
            "size": ["100%", "100%c"],
            "layer": 4,
            "controls": [
                {
                    "pbody_lbl": {
                        "type": "label",
                        "text": "#form_text",
                        "color": [0.92, 0.90, 0.86],
                        "font_scale_factor": 0.74,
                        "line_padding": 1.6,
                        "shadow": True,
                        "text_alignment": "left",
                        "anchor_from": "top_left",
                        "anchor_to": "top_left",
                        "offset": [1, 2],
                        "size": ["100% - 2px", "default"],
                        "enable_profanity_filter": False,
                        "bindings": [{"binding_name": "#form_text"}],
                    }
                }
            ],
        },
        "celestia_profile_grid_wrap": {
            "type": "stack_panel",
            "orientation": "vertical",
            "size": ["100%", "100%c"],
            "controls": [
                {
                    "pgrid_holder": {
                        "type": "panel",
                        "size": ["100%", "100%c"],
                        "controls": [
                            {
                                "pcard_grid": {
                                    "type": "grid",
                                    "grid_rescaling_type": "horizontal",
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "size": ["100%", "default"],
                                    "collection_name": "form_buttons",
                                    "grid_item_template": "server_form.celestia_pcard_slot",
                                    "bindings": [
                                        {"binding_name": "#form_button_length"},
                                        {
                                            "binding_type": "view",
                                            "source_property_name": "(#form_button_length - 4)",
                                            "target_property_name": "#maximum_grid_items",
                                        },
                                    ],
                                }
                            }
                        ],
                    }
                },
                {"ppad_bottom": {"type": "panel", "size": ["100%", 2]}},
            ],
        },
        "celestia_pcard_slot": {
            "type": "panel",
            "size": [108, 66],
            "controls": [
                {
                    "pcard_body": {
                        "type": "panel",
                        "size": [100, 60],
                        "anchor_from": "top_left",
                        "anchor_to": "top_left",
                        "offset": [3, 2],
                        "bindings": [
                            {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": "#form_button_text"},
                            {"binding_type": "view", "source_property_name": "((#form_button_text - '\u00A71\u00A79') = #form_button_text)", "target_property_name": "#visible"},
                        ],
                        "controls": (
                            _stacked_accent_images("card", ["100%", "100%"], layer=1)
                            + _stacked_accent_images("pbanner", [92, 26], layer=2, offset=[0, 3], anchor="top_middle", bilinear=False)
                            + [
                                {
                                    "picon_wrap": {
                                        "type": "panel",
                                        "size": [20, 20],
                                        "anchor_from": "top_middle",
                                        "anchor_to": "top_middle",
                                        "offset": [0, 4],
                                        "layer": 3,
                                        "bindings": [
                                            {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": "#form_button_texture"},
                                            {"binding_type": "view", "source_property_name": "(not ((#form_button_texture = '') or (#form_button_texture = 'loading')))", "target_property_name": "#visible"},
                                        ],
                                        "controls": [
                                            {"disc": {"type": "image", "texture": "textures/celestiaui/icon_disc", "size": [20, 20], "bilinear": False, "layer": 1}},
                                            {
                                                "item_icon": {
                                                    "type": "image",
                                                    "size": [14, 14],
                                                    "anchor_from": "center",
                                                    "anchor_to": "center",
                                                    "bilinear": False,
                                                    "layer": 2,
                                                    "bindings": [
                                                        {"binding_name": "#form_button_texture", "binding_name_override": "#texture", "binding_type": "collection", "binding_collection_name": "form_buttons"},
                                                        {"binding_name": "#form_button_texture_file_system", "binding_name_override": "#texture_file_system", "binding_type": "collection", "binding_collection_name": "form_buttons"},
                                                        {"binding_type": "view", "source_property_name": "(not ((#texture = '') or (#texture = 'loading')))", "target_property_name": "#visible"},
                                                    ],
                                                }
                                            },
                                        ],
                                    }
                                },
                                {
                                    "ptext_clip": {
                                        "type": "panel",
                                        "size": ["100% - 8px", 20],
                                        "anchor_from": "bottom_middle",
                                        "anchor_to": "bottom_middle",
                                        "offset": [0, -3],
                                        "clip_children": True,
                                        "layer": 4,
                                        "controls": [
                                            {
                                                "pcard_lbl": {
                                                    "type": "label",
                                                    "text": "#celestia_pcard_text",
                                                    "color": [0.93, 0.91, 0.87],
                                                    "font_scale_factor": 0.68,
                                                    "line_padding": 0.5,
                                                    "shadow": False,
                                                    "text_alignment": "center",
                                                    "anchor_from": "center",
                                                    "anchor_to": "center",
                                                    "size": ["100%", "default"],
                                                    "enable_profanity_filter": False,
                                                    "bindings": [
                                                        {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": "#form_button_text"},
                                                        {"binding_type": "view", "source_property_name": strip_btn_tags, "target_property_name": "#celestia_pcard_text"},
                                                    ],
                                                }
                                            }
                                        ],
                                    }
                                },
                                {
                                    "pcard_click@common.button": {
                                        "size": ["100%", "100%"],
                                        "layer": 5,
                                        "default_control": "default",
                                        "hover_control": "hover",
                                        "pressed_control": "pressed",
                                        "button_mappings": _form_click_mappings(),
                                        "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}],
                                        "controls": [
                                            {"default": {"type": "panel"}},
                                            {"hover": {"type": "panel", "size": ["100%", "100%"], "controls": _stacked_accent_images("card_hover_rim", ["100%", "100%"], layer=1)}},
                                            {"pressed": {"type": "panel", "size": ["100%", "100%"], "controls": _stacked_accent_images("card_press_rim", ["100%", "100%"], layer=1)}},
                                        ],
                                    }
                                },
                            ]
                        ),
                    }
                }
            ],
        },
        # 5 isolated long_form layouts
        "celestia_long_form_root": {
            "type": "panel",
            "size": ["100%", "100%"],
            "controls": [
                {"grid_menu": _make_grid_screen("\u00A7b\u00A7c\u00A7e\u00A7m", "Pilih kartu untuk membuka fitur CelestiaEarth")},
                {"grid_map": _make_grid_screen("\u00A7b\u00A7c\u00A7e\u00A7w", "Peta web Squaremap, waypoint server, dan titik pribadi")},
                {"profile_passport": _make_profile_passport_screen("\u00A7b\u00A7c\u00A7e\u00A7p\u00A71", "Statistik, ekonomi, dan pintasan aksi CelestiaEarth")},
                {"split_profile": _make_split_screen("\u00A7b\u00A7c\u00A7e\u00A7p", "Ringkasan informasi dan pintasan aksi CelestiaEarth", exclude_tag="\u00A7b\u00A7c\u00A7e\u00A7p\u00A71")},
                {"confirm_modal": _make_confirm_screen("\u00A7b\u00A7c\u00A7e\u00A7k")},
            ],
        },
        # Isolated custom_form layout (§b§c§e§f)
        "celestia_custom_form_root": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": _tag_root_bindings("\u00A7b\u00A7c\u00A7e\u00A7f"),
            "controls": [
                _backdrop(),
                {
                    "sheet": {
                        "type": "image",
                        "texture": "textures/celestiaui/sheet_obsidian",
                        "size": ["86%", "86%"],
                        "max_size": [440, 276],
                        "min_size": [256, 168],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [
                            _header_bar("Isi formulir atau sesuaikan preferensi CelestiaUI", show_tabs=False),
                            {
                                "form_box": {
                                    "type": "image",
                                    "texture": "textures/celestiaui/surface_dark",
                                    "size": ["100% - 20px", "100% - 52px"],
                                    "offset": [0, 39],
                                    "anchor_from": "top_middle",
                                    "anchor_to": "top_middle",
                                    "layer": 2,
                                    "controls": [
                                        _scroll_panel(
                                            "form_scroll",
                                            "server_form.celestia_custom_form_content",
                                            ["100% - 14px", "100% - 12px"],
                                            anchor="center",
                                            scroll_w=3,
                                        )
                                    ],
                                }
                            },
                        ],
                    }
                },
            ],
        },
        "celestia_custom_form_content": {
            "type": "stack_panel",
            "orientation": "vertical",
            "size": ["100% - 4px", "100%c"],
            "offset": [2, 2],
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "controls": [
                {"generated_form@server_form.generated_contents": {}},
                {"submit_gap": {"type": "panel", "size": ["100%", 6]}},
                {
                    "submit_button@common_buttons.light_text_button": {
                        "$pressed_button_name": "button.submit_custom_form",
                        "anchor_from": "top_left",
                        "anchor_to": "top_left",
                        "size": ["100%", 24],
                        "$button_text": "#submit_text",
                        "$button_text_binding_type": "global",
                        "$button_binding_condition": "once",
                        "$border_visible": False,
                        "$default_button_texture": "textures/celestiaui/btn_cta",
                        "$hover_button_texture": "textures/celestiaui/btn_cta_hover",
                        "$pressed_button_texture": "textures/celestiaui/btn_pressed",
                        "$default_text_color": [0.96, 0.94, 0.91],
                        "$hover_text_color": [1.0, 1.0, 1.0],
                        "$pressed_text_color": [0.84, 0.80, 0.74],
                        "bindings": [
                            {
                                "binding_name": "#submit_button_visible",
                                "binding_name_override": "#visible",
                            }
                        ],
                    }
                },
                {"bottom_pad": {"type": "panel", "size": ["100%", 4]}},
            ],
        },
    }

    nineslices = {
        "sheet_obsidian":       {"nineslice_size": 4, "base_size": [24, 24]},
        "surface_dark":         {"nineslice_size": 3, "base_size": [16, 16]},
        "card_slate":           {"nineslice_size": 3, "base_size": [16, 16]},
        "card_green":           {"nineslice_size": 3, "base_size": [16, 16]},
        "card_blue":            {"nineslice_size": 3, "base_size": [16, 16]},
        "card_amber":           {"nineslice_size": 3, "base_size": [16, 16]},
        "card_hover_rim_slate": {"nineslice_size": 3, "base_size": [16, 16]},
        "card_hover_rim_green": {"nineslice_size": 3, "base_size": [16, 16]},
        "card_hover_rim_blue":  {"nineslice_size": 3, "base_size": [16, 16]},
        "card_hover_rim_amber": {"nineslice_size": 3, "base_size": [16, 16]},
        "card_press_rim_slate": {"nineslice_size": 3, "base_size": [16, 16]},
        "card_press_rim_green": {"nineslice_size": 3, "base_size": [16, 16]},
        "card_press_rim_blue":  {"nineslice_size": 3, "base_size": [16, 16]},
        "card_press_rim_amber": {"nineslice_size": 3, "base_size": [16, 16]},
        "bar_slate":            {"nineslice_size": 3, "base_size": [16, 12]},
        "bar_green":            {"nineslice_size": 3, "base_size": [16, 12]},
        "bar_blue":             {"nineslice_size": 3, "base_size": [16, 12]},
        "bar_amber":            {"nineslice_size": 3, "base_size": [16, 12]},
        "tab_idle":             {"nineslice_size": 3, "base_size": [16, 12]},
        "tab_hover":            {"nineslice_size": 3, "base_size": [16, 12]},
        "tab_active":           {"nineslice_size": 3, "base_size": [16, 12]},
        "btn_cta":              {"nineslice_size": 4, "base_size": [24, 24]},
        "btn_cta_hover":        {"nineslice_size": 4, "base_size": [24, 24]},
        "btn_pressed":          {"nineslice_size": 4, "base_size": [24, 24]},
        "scroll_track":         {"nineslice_size": 1, "base_size": [4, 12]},
        "scroll_box":           {"nineslice_size": 1, "base_size": [4, 12]},
    }
    sprites["profile_crest"] = make_profile_crest()
    plain_tex = [
        "banner_green", "banner_blue", "banner_amber", "banner_slate",
        "banner_profile", "profile_crest",
        "pbanner_green", "pbanner_blue", "pbanner_amber", "pbanner_slate",
        "icon_disc", "btn_close_default", "btn_close_hover", "btn_close_pressed",
        "accent_line_amber", "dim_backdrop",
    ]

    entries = {
        "manifest.json": json_bytes(manifest),
        "pack_icon.png": png_bytes(sprites["pack_icon"]),
        "ui/server_form.json": json_bytes(server_form),
    }
    for name, meta in nineslices.items():
        entries[f"textures/celestiaui/{name}.png"] = png_bytes(sprites[name])
        entries[f"textures/celestiaui/{name}.json"] = json_bytes(meta)
    for name in plain_tex:
        entries[f"textures/celestiaui/{name}.png"] = png_bytes(sprites[name])

    with zipfile.ZipFile(out_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        for arc in sorted(entries.keys()):
            zi = zipfile.ZipInfo(arc, date_time=(2026, 12, 18, 0, 0, 0))
            zi.compress_type = zipfile.ZIP_DEFLATED
            zf.writestr(zi, entries[arc])
    png_count = sum(1 for k in entries if k.endswith(".png"))
    print(f"Wrote {out_path} ({os.path.getsize(out_path)} bytes, {len(entries)} entries, {png_count} PNG)")


# ---------------------------------------------------------------------------
# 2. Build dist/CelestiaUI-Java-RP.zip (MC 1.21.11, format 75)
# ---------------------------------------------------------------------------
def java_ns(w, h, border, stretch_inner=True):
    return {
        "gui": {
            "scaling": {
                "type": "nine_slice",
                "width": w,
                "height": h,
                "border": border,
                "stretch_inner": stretch_inner,
            }
        }
    }


def _pin_right(img):
    """Ensure rightmost column has alpha >= 1 so MC BitmapProvider advance == width + 1."""
    out = img.copy()
    w, h = out.size
    px = out.load()
    if not any(px[w - 1, y][3] > 0 for y in range(h)):
        px[w - 1, h - 1] = (0, 0, 0, 1)
    return out


def make_warning_button(state="default"):
    """20x20 obsidian-styled dialog info/warning button (preserves Mojang disclosure icon)."""
    if state == "highlighted":
        im = make_flat_box(20, 20, OBS_BTN_HI, BRASS_MID, top_sheen=rgba("#4A3A22"), corner_cut=1)
        col = AMB_HI
    elif state == "disabled":
        im = make_flat_box(20, 20, OBS_BTN_DIS, rgba("#1D1A16"), corner_cut=1)
        col = TEXT_DIM
    else:
        im = make_flat_box(20, 20, OBS_BTN, OBS_BORDER, top_sheen=OBS_SHEEN, corner_cut=1)
        col = GOLD_ICON
    d = ImageDraw.Draw(im)
    d.rectangle([9, 4, 10, 11], fill=col)
    d.rectangle([9, 14, 10, 15], fill=col)
    return im


def make_java_canvas_icons():
    """24 original 9x9 pixel-art icons (indices 0..23) pinned to exact advance = 10 / 19."""
    P = {
        "k": INK, "c": TEXT_BRIGHT, "b": TEXT_MUTED, "d": TEXT_DIM,
        "m": BLU_MID, "M": BLU_HI, "e": GRN_MID, "E": GRN_HI, "s": GRN_BORDER,
        "w": AMB_BORDER, "W": AMB_MID, "g": GOLD_ICON, "G": GOLD_SHAD,
        "t": rgba("#465D73"), "r": ROSE_HI, "R": ROSE, "p": rgba("#7E9EB8"),
        "u": rgba("#8E72A6"), "U": rgba("#C0A7D4"), "o": rgba("#6E4B23"), "O": rgba("#9E7034"),
    }
    base_keys = [
        "e801_star", "e802_coin", "e803_gem", "e804_shield", "e805_flag",
        "e806_sword", "e807_pick", "e808_vote", "e809_kd", "e80a_compass",
        "e80b_globe", "e80c_leaf", "e80d_pin", "e80e_book",
    ]
    ordered = [(k.split("_", 1)[1], java_icons[k]) for k in base_keys]
    extras = [
        ("user", draw_glyph([
            "..kkkkk..", ".kMcccMk.", ".kMcccMk.", "..kMMMk..", ".kkkkkkk.",
            "kmmmmmMMk", "kmmcccmmk", "ktttttttk", ".kkkkkkk.",
        ], P)),
        ("bag", draw_glyph([
            "..kkWkk..", ".kWgggWk.", "..kOOOk..", ".kOoooOk.", "kOogggoOk",
            "kOoooooOk", "kOoooooOk", ".kOOOOOk.", "..kkkkk..",
        ], P)),
        ("pearl", draw_glyph([
            "..kkkkk..", ".ktMMptk.", "ktMccMptk", "ktMcmMttk", "ktmmttttk",
            "ktttEEttk", ".ktEEEtk.", "..kkkkk..", ".........",
        ], P)),
        ("gear", draw_glyph([
            "...kkk...", ".k.kck.k.", "kckbbbkck", ".kbkkkbk.", "kcbk.kbck",
            ".kbkkkbk.", "kdkbbbkdk", ".k.kdk.k.", "...kkk...",
        ], P)),
        ("chest", draw_glyph([
            ".kkkkkkk.", "kOOOOOOOk", "kOgggggOk", "kOOkkkOOk", "kOkgggkOk",
            "kOOkckOOk", "kOoooooOk", "kOOOOOOOk", ".kkkkkkk.",
        ], P)),
        ("home", draw_glyph([
            "....k....", "...krk...", "..krrrk..", ".krrrrrk.", "krkkkkkrk",
            ".kccccc k".replace(" ", "c"), ".kcOkOck.", ".kcOkOck.", ".kkkkkkk.",
        ], P)),
        ("heart", draw_glyph([
            ".........", ".kkk.kkk.", "krRrkrrRk", "krcrrrrRk", "krrrrrrRk",
            ".krrrrRk.", "..krrRk..", "...krk...", "....k....",
        ], P)),
        ("mail", draw_glyph([
            ".........", ".kkkkkkk.", "kccbbbcck", "kcbkckbck", "kcbbkbbck",
            "kcbcccbck", "kccccccck", ".kkkkkkk.", ".........",
        ], P)),
        ("paper", draw_glyph([
            ".kkkkkk..", "kccccckk.", "kcbbbccck", "kccccccck", "kcbbbbbck",
            "kccccccck", "kcbbbccck", "kccccccck", ".kkkkkkk.",
        ], P)),
        ("crown", draw_glyph([
            ".........", "k...k...k", "kg.kgk.gk", "kggcgcggk", "kggggggGk",
            "kgrgMgGgK".replace("K", "k"), "kggggGGGk", "kGGGGGGGk", ".kkkkkkk.",
        ], P)),
    ]
    ordered.extend(extras)
    return [(name, _pin_right(img)) for name, img in ordered]


def _make_java_card(accent):
    """Pre-baked 170x96 Warm Charcoal & Brass card: banner + medallion + 154x16 CTA bar."""
    w, h = 170, 96
    featured = (accent == "amber")
    bg = AMB_BG if featured else OBS_CARD
    bd = AMB_BORDER if featured else OBS_BORDER
    sheen = rgba("#8F6A34") if featured else rgba("#38322A")
    bfill, bbd = (AMB_BAR, AMB_BAR_BD) if featured else (SLT_BAR, SLT_BAR_BD)
    fn_map = {
        "green": make_banner_green,
        "blue":  make_banner_blue,
        "amber": make_banner_amber,
        "slate": make_banner_slate,
        "earth": make_banner_earth,
    }
    im = make_flat_box(w, h, bg, bd, top_sheen=sheen, corner_cut=1)
    # 1:1 166x42 pixel-art banner fading smoothly into #181613
    banner = fn_map[accent](166, 42)
    im.alpha_composite(banner, (2, 2))
    # Centered 24x24 chamfered basalt medallion (icon 16x16 sits at x=77, y=19..34)
    med = make_icon_disc(24, featured=featured)
    im.alpha_composite(med, ((w - 24) // 2, 15))
    # 154x16 bottom CTA bar centered on row 13 text (card-local y=75..81)
    bar = make_flat_box(154, 16, bfill, bbd, top_sheen=(rgba("#47361E") if featured else rgba("#2A2620")), corner_cut=1)
    im.alpha_composite(bar, (8, 71))
    return _pin_right(im)


def _make_java_pcard(accent):
    """Pre-baked 93x65 Warm Charcoal mini banner card for Java /profile 2x3 action grid."""
    w, h = 93, 65
    featured = (accent == "amber")
    bg = AMB_BG if featured else OBS_CARD
    bd = AMB_BORDER if featured else OBS_BORDER
    sheen = rgba("#8F6A34") if featured else rgba("#38322A")
    fn_map = {
        "green": make_banner_green,
        "blue":  make_banner_blue,
        "amber": make_banner_amber,
        "slate": make_banner_slate,
        "earth": make_banner_earth,
    }
    im = make_flat_box(w, h, bg, bd, top_sheen=sheen, corner_cut=1)
    im.alpha_composite(fn_map[accent](89, 26), (2, 2))
    med = make_icon_disc(22, featured=featured)
    im.alpha_composite(med, ((w - 22) // 2, 10))
    return _pin_right(im)


def _make_java_status_dot(online):
    """4x4 muted sage/stone status dot at bottom-right of /profile avatar frame."""
    im = Image.new("RGBA", (4, 4), rgba("#11100E"))
    d = ImageDraw.Draw(im)
    core = GRN_HI if online else TEXT_DIM
    rim = rgba("#35523A") if online else rgba("#2E2A24")
    d.rectangle([1, 1, 2, 2], fill=core)
    for pt in ((1, 0), (2, 0), (0, 1), (3, 1), (0, 2), (3, 2), (1, 3), (2, 3)):
        im.putpixel(pt, rim)
    return _pin_right(im)


def _make_base_sheet(w, h, top_brass=False):
    """Warm Charcoal outer frame with elevated #151311 header band (y=1..27) and hairline y=28."""
    im = make_flat_box(w, h, rgba("#11100E", 248), rgba("#2B2620"), top_sheen=(BRASS_MID if top_brass else OBS_SHEEN), corner_cut=1)
    d = ImageDraw.Draw(im)
    d.rectangle([2, 2, w - 3, 27], fill=rgba("#151311", 252))
    d.rectangle([1, 3, w - 2, 27], fill=rgba("#151311", 252))
    d.rectangle([1, 28, w - 2, 28], fill=OBS_BORDER_S)
    if top_brass:
        d.rectangle([2, 0, w - 3, 0], fill=BRASS_MID)
    return im


def _make_java_profile_sheet(canvas_icons_dict):
    """576x288 Warm Charcoal & Brass Passport sheet: hero + 8 uniform KPI wells + AKSI CEPAT rail."""
    pf = _make_base_sheet(576, 288)
    d = ImageDraw.Draw(pf)

    # Left Hero Passport Card (326x80 at x=20, y=42..121)
    hero = make_flat_box(326, 80, rgba("#141210", 252), rgba("#5E4826"), top_sheen=BRASS_BD, corner_cut=1)
    hero.alpha_composite(make_banner_profile(324, 52), (1, 1))
    hd = ImageDraw.Draw(hero)
    hd.rectangle([1, 53, 324, 53], fill=rgba("#26211C"))
    hd.rectangle([1, 54, 324, 78], fill=rgba("#141210", 250))
    # Ornate 18x18 brass avatar frame at hero (12, 16) -> canvas (32, 58), surrounding 8x8 playerHead at (37, 63)
    frame = make_flat_box(18, 18, rgba("#0E0D0B"), BRASS_MID, top_sheen=BRASS_HI, corner_cut=0)
    hero.alpha_composite(frame, (12, 16))
    pf.alpha_composite(hero, (20, 42))

    # 8 uniform recessed KPI Stat Tiles (158x32 each, 2 cols x=20/188, 4 rows y=127/163/199/235)
    # Zero rainbow neon left bars — crisp quiet recessed stone wells + tiny icon frame
    kpis = [
        (0, 0, "coin"),
        (1, 0, "gem"),
        (0, 1, "shield"),
        (1, 1, "flag"),
        (0, 2, "sword"),
        (1, 2, "pick"),
        (0, 3, "vote"),
        (1, 3, "kd"),
    ]
    for col, row, ic_name in kpis:
        tx = 20 + col * 168
        ty = 127 + row * 36
        tile = make_flat_box(158, 32, rgba("#141210", 248), OBS_BORDER_S, top_sheen=rgba("#1E1B17"), corner_cut=1)
        well = make_flat_box(17, 17, rgba("#0D0C0A", 230), OBS_BORDER_S, corner_cut=0)
        well.alpha_composite(canvas_icons_dict[ic_name], (4, 4))
        tile.alpha_composite(well, (7, 7))
        pf.alpha_composite(tile, (tx, ty))

    # Subtle hairline between economy/social (rows 0-1) and combat/progress (rows 2-3)
    d.rectangle([28, 196, 174, 196], fill=rgba("#211D18"))
    d.rectangle([190, 196, 336, 196], fill=rgba("#211D18"))
    d.rectangle([181, 195, 183, 197], fill=BRASS_DK)

    # Right column subtle header hairline next to "AKSI CEPAT" (row 5, y=45..51)
    d.rectangle([428, 48, 555, 48], fill=OBS_BORDER_S)
    return pf


def _add_java_canvas_pack(entries):
    """Generate celestiaearth:space, text, & 576px tiled canvas bitmap fonts for Java 1.21.11 Dialog UI."""
    # 1. Power-of-two space font (U+E000..E00A = +1..+1024, U+E010..E01A = -1..-1024)
    advances = {}
    for bit in range(11):
        advances[chr(0xE000 + bit)] = 1 << bit
        advances[chr(0xE010 + bit)] = -(1 << bit)
    entries["assets/celestiaearth/font/space.json"] = json_bytes({
        "providers": [{"type": "space", "advances": advances}]
    })

    # 1b. Isolated original proportional pixel UI fonts (regular + hand-tuned bold, zero collision)
    reg_atlas, reg_json, bold_atlas, bold_json = _pf.build_fonts()
    entries["assets/celestiaearth/textures/font/celestia_ascii.png"] = png_bytes(reg_atlas)
    entries["assets/celestiaearth/textures/font/celestia_ascii_bold.png"] = png_bytes(bold_atlas)
    entries["assets/celestiaearth/font/text.json"] = json_bytes(reg_json)
    entries["assets/celestiaearth/font/text_bold.json"] = json_bytes(bold_json)

    # 2. Pre-baked sheet backgrounds tiled cleanly to <= 256x256 PNGs
    def put_tiled(name, img, cols, rows):
        w, h = img.size
        assert w % cols == 0 and h % rows == 0, f"{name} {w}x{h} not divisible by {cols}x{rows}"
        tw, th = w // cols, h // rows
        assert tw <= 256 and th <= 256, f"{name} tile {tw}x{th} exceeds 256"
        for r in range(rows):
            for c in range(cols):
                tile = _pin_right(img.crop((c * tw, r * th, (c + 1) * tw, (r + 1) * th)))
                entries[f"assets/celestiaearth/textures/font/canvas/{name}_c{c}r{r}.png"] = png_bytes(tile)

    # Grid 2-row (576x302, 3x2 tiles of 192x151): info strip 536x31 at (20, 256)
    g2 = _make_base_sheet(576, 302)
    g2.alpha_composite(make_flat_box(536, 31, rgba("#141210", 248), OBS_BORDER_S, corner_cut=1), (20, 256))
    put_tiled("sheet_grid2", g2, 3, 2)

    # Grid 1-row (576x194, 3x1 tiles of 192x194): info strip 536x31 at (20, 148)
    g1 = _make_base_sheet(576, 194)
    g1.alpha_composite(make_flat_box(536, 31, rgba("#141210", 248), OBS_BORDER_S, corner_cut=1), (20, 148))
    put_tiled("sheet_grid1", g1, 3, 1)

    # Split dashboard (576x300, 3x2 tiles of 192x150): left surface 336x240 at (20, 44)
    sp = _make_base_sheet(576, 300)
    sp.alpha_composite(make_flat_box(336, 240, rgba("#141210", 248), OBS_BORDER_S, top_sheen=rgba("#1E1B17"), corner_cut=1), (20, 44))
    put_tiled("sheet_split", sp, 3, 2)

    # Confirm modal (408x148, 2x1 tiles of 204x148): brass top hairline, inner surface 368x54 at (20, 42)
    cf = _make_base_sheet(408, 148, top_brass=True)
    cf.alpha_composite(make_flat_box(368, 54, rgba("#141210", 248), OBS_BORDER_S, corner_cut=1), (20, 42))
    put_tiled("sheet_confirm", cf, 2, 1)

    # 2b. Opaque #11100E backdrop masks (<=256x256 PNGs, exact integer scale, square corners).
    # Placed alone on line 0 (ascent 11) before the canvas sheet to cover Minecraft 1.21.11's
    # FocusableTextWidget 1px white focus outline when plain_message width = sheet_w + 18.
    mask_specs = [
        (0xE410, "mask_594x324", 198, 108, 324),  # grid2 & split: 35 lines -> widget_h 323 (3x)
        (0xE411, "mask_594x216", 198, 72,  216),  # grid1:         23 lines -> widget_h 215 (3x)
        (0xE412, "mask_594x315", 198, 105, 315),  # profile:       34 lines -> widget_h 314 (3x)
        (0xE413, "mask_426x170", 213, 85,  170),  # confirm:       18 lines -> widget_h 170 (2x)
    ]
    for _cp, mname, mpw, mph, _mh in mask_specs:
        entries[f"assets/celestiaearth/textures/font/canvas/{mname}.png"] = png_bytes(
            Image.new("RGBA", (mpw, mph), rgba("#11100E", 255))
        )

    # 3. Interactive pill/card/row/button sprites
    tab_idle = _pin_right(make_flat_box(48, 16, rgba("#151311"), OBS_BORDER_S, corner_cut=1))
    tab_active = _pin_right(make_flat_box(48, 16, rgba("#261F15"), BRASS_MID, top_accent=BRASS_HI, corner_cut=1))
    # 18x16 quiet close button
    btn_close = make_flat_box(18, 16, rgba("#151311"), OBS_BORDER_S, top_sheen=rgba("#26221D"), corner_cut=1)
    cpx = btn_close.load()
    for i in range(6):
        cpx[6 + i, 5 + i] = TEXT_MUTED
        cpx[11 - i, 5 + i] = TEXT_MUTED
    btn_close = _pin_right(btn_close)
    pg_btn = _pin_right(make_flat_box(22, 16, OBS_BTN, OBS_BORDER, top_sheen=OBS_SHEEN, corner_cut=1))
    pg_btn_dim = _pin_right(make_flat_box(22, 16, rgba("#12110F"), rgba("#1E1B17"), corner_cut=1))
    entries["assets/celestiaearth/textures/font/canvas/tab_idle.png"] = png_bytes(tab_idle)
    entries["assets/celestiaearth/textures/font/canvas/tab_active.png"] = png_bytes(tab_active)
    entries["assets/celestiaearth/textures/font/canvas/btn_close.png"] = png_bytes(btn_close)
    entries["assets/celestiaearth/textures/font/canvas/pg_btn.png"] = png_bytes(pg_btn)
    entries["assets/celestiaearth/textures/font/canvas/pg_btn_dim.png"] = png_bytes(pg_btn_dim)

    accents = ("green", "blue", "amber", "slate", "earth")
    for acc in accents:
        entries[f"assets/celestiaearth/textures/font/canvas/card_{acc}.png"] = png_bytes(_make_java_card(acc))

    # Split rows (188x21): quiet charcoal for standard, brass-trimmed for amber/active
    for acc in ("green", "blue", "amber", "slate"):
        if acc == "amber":
            row_im = make_flat_box(188, 21, rgba("#241D13"), BRASS_MID, top_sheen=rgba("#47361E"), corner_cut=1)
            ImageDraw.Draw(row_im).rectangle([0, 2, 1, 18], fill=BRASS_HI)
        else:
            row_im = make_flat_box(188, 21, OBS_CARD, OBS_BORDER, top_sheen=rgba("#2A2620"), corner_cut=1)
        entries[f"assets/celestiaearth/textures/font/canvas/row_{acc}.png"] = png_bytes(_pin_right(row_im))

    c_pri = _pin_right(make_flat_box(178, 21, GRN_CTA, BRASS_MID, top_sheen=rgba("#4D3B20"), corner_cut=1))
    c_sec = _pin_right(make_flat_box(178, 21, OBS_BTN, OBS_BORDER, top_sheen=OBS_SHEEN, corner_cut=1))
    entries["assets/celestiaearth/textures/font/canvas/confirm_green.png"] = png_bytes(c_pri)
    entries["assets/celestiaearth/textures/font/canvas/confirm_slate.png"] = png_bytes(c_sec)

    # 4. 24 crisp 9x9 micro icons (split rows + KPI wells) + 24 native 16x16 icons (card medallions)
    canvas_icons = make_java_canvas_icons()
    canvas_icons_dict = dict(canvas_icons)
    for name, img in canvas_icons:
        entries[f"assets/celestiaearth/textures/font/canvas/ic_{name}.png"] = png_bytes(img)
    canvas_icons_16 = [(name, _pin_right(img)) for name, img in _pa.make_icons_16()]
    for name, img in canvas_icons_16:
        entries[f"assets/celestiaearth/textures/font/canvas/ic16_{name}.png"] = png_bytes(img)

    # 4b. Dedicated /profile Passport sheet (576x288, 3x2 tiles of 192x144), status dots, and mini cards
    put_tiled("sheet_profile", _make_java_profile_sheet(canvas_icons_dict), 3, 2)
    entries["assets/celestiaearth/textures/font/canvas/dot_online.png"] = png_bytes(_make_java_status_dot(True))
    entries["assets/celestiaearth/textures/font/canvas/dot_offline.png"] = png_bytes(_make_java_status_dot(False))
    for acc in accents:
        entries[f"assets/celestiaearth/textures/font/canvas/pcard_{acc}.png"] = png_bytes(_make_java_pcard(acc))

    # 5. Build celestiaearth:canvas font providers (exact ascent = 7 - y_top on line 0)
    c_prov = []
    def add_glyph(cp, rel, height, y_top):
        ascent = 7 - y_top
        assert ascent <= height, f"ascent {ascent} > height {height} for {rel}"
        c_prov.append({
            "type": "bitmap",
            "file": f"celestiaearth:font/canvas/{rel}.png",
            "ascent": ascent,
            "height": height,
            "chars": [chr(cp)],
        })

    # Tiled sheets (all PNGs <= 256x256)
    for r in range(2):
        for c in range(3):
            add_glyph(0xE100 + r * 3 + c, f"sheet_grid2_c{c}r{r}", 151, r * 151)
    for c in range(3):
        add_glyph(0xE106 + c, f"sheet_grid1_c{c}r0", 194, 0)
    for r in range(2):
        for c in range(3):
            add_glyph(0xE109 + r * 3 + c, f"sheet_split_c{c}r{r}", 150, r * 150)
    for r in range(2):
        for c in range(3):
            add_glyph(0xE400 + r * 3 + c, f"sheet_profile_c{c}r{r}", 144, r * 144)
    for c in range(2):
        add_glyph(0xE406 + c, f"sheet_confirm_c{c}r0", 148, 0)

    # Opaque backdrop masks on line 0 (y_top = -4 -> ascent = 11, starts flush with widget top)
    for mcp, mname, _mpw, _mph, mh in mask_specs:
        add_glyph(mcp, mname, mh, -4)

    # Profile status dot at canvas (47, 73)
    add_glyph(0xE113, "dot_online", 4, 73)
    add_glyph(0xE114, "dot_offline", 4, 73)

    # Header tabs (48x16) & close (18x16) at y = 5 (label centered at row 1, y = 9 -> 4px top, 7px text, 5px bot)
    add_glyph(0xE110, "tab_idle", 16, 5)
    add_glyph(0xE111, "tab_active", 16, 5)
    add_glyph(0xE112, "btn_close", 16, 5)

    # Cards 170x96 (5 variants) at row 0 (y = 42) and row 1 (y = 150)
    for ai, acc in enumerate(accents):
        add_glyph(0xE120 + ai, f"card_{acc}", 96, 42)
        add_glyph(0xE128 + ai, f"card_{acc}", 96, 150)

    # Pagination 22x16 at y = 264 (centered in strip y=256..286; text at row 29 y=261? use y=265 -> row 30 y=270)
    add_glyph(0xE130, "pg_btn", 16, 265)
    add_glyph(0xE131, "pg_btn_dim", 16, 265)

    # Split rows 188x21 for r = 0..8 at y = 47 + r * 27 (text centered at row 6 + r*3 -> y = 54 + r*27)
    for r in range(9):
        y_top = 47 + r * 27
        for ai, acc in enumerate(("green", "blue", "amber", "slate")):
            add_glyph(0xE140 + r * 4 + ai, f"row_{acc}", 21, y_top)

    # Confirm buttons 178x21 at y = 110 (text centered at row 13, y = 117)
    add_glyph(0xE170, "confirm_green", 21, 110)
    add_glyph(0xE171, "confirm_slate", 21, 110)

    # Profile mini banner cards 93x65 for rows 0..2 (y = 58, 130, 202; stride = 72 = 8 text rows)
    for pr, py in enumerate((58, 130, 202)):
        for ai, acc in enumerate(accents):
            add_glyph(0xE180 + pr * 8 + ai, f"pcard_{acc}", 65, py)

    # 24 native 16x16 card icons at 1:1, centered inside 24x24 medallion (row 0 y=61, row 1 y=169)
    for idx, (name, _) in enumerate(canvas_icons_16):
        add_glyph(0xE200 + idx, f"ic16_{name}", 16, 61)
        add_glyph(0xE220 + idx, f"ic16_{name}", 16, 169)

    # 24 split-row icons at 9x9, centered inside 188x21 row (y = 53 + r * 27)
    for r in range(9):
        y_top = 53 + r * 27
        for idx, (name, _) in enumerate(canvas_icons):
            add_glyph(0xE240 + r * 32 + idx, f"ic_{name}", 9, y_top)

    # 24 native 16x16 profile-card icons at 1:1, centered inside 22x22 medallion (y = 71, 143, 215)
    for pr, iy in enumerate((71, 143, 215)):
        for idx, (name, _) in enumerate(canvas_icons_16):
            add_glyph(0xE360 + pr * 32 + idx, f"ic16_{name}", 16, iy)

    entries["assets/celestiaearth/font/canvas.json"] = json_bytes({"providers": c_prov})
    return len(c_prov)

def build_java_rp():
    out_path = os.path.join(DIST, "CelestiaUI-Java-RP.zip")
    pack_mcmeta = {
        "pack": {
            "pack_format": 75,
            "min_format": 75,
            "max_format": 75,
            "description": "CelestiaUI v2.0.1 - Warm Charcoal & Brass + Custom Pixel Font",
        }
    }

    providers = []
    entries = {
        "pack.mcmeta": json_bytes(pack_mcmeta),
        "pack.png": png_bytes(sprites["pack_icon"]),
        # 5 verified collision-free widget overrides (absent from CelestiaEarth-Java-Nautical-v12-CoOwner.zip)
        "assets/minecraft/textures/gui/sprites/widget/button.png": png_bytes(sprites["btn_default"]),
        "assets/minecraft/textures/gui/sprites/widget/button.png.mcmeta": json_bytes(java_ns(24, 24, 4)),
        "assets/minecraft/textures/gui/sprites/widget/button_highlighted.png": png_bytes(sprites["btn_hover"]),
        "assets/minecraft/textures/gui/sprites/widget/button_highlighted.png.mcmeta": json_bytes(java_ns(24, 24, 4)),
        "assets/minecraft/textures/gui/sprites/widget/button_disabled.png": png_bytes(sprites["btn_disabled"]),
        "assets/minecraft/textures/gui/sprites/widget/button_disabled.png.mcmeta": json_bytes(java_ns(24, 24, 4)),
        "assets/minecraft/textures/gui/sprites/widget/text_field.png": png_bytes(sprites["text_field"]),
        "assets/minecraft/textures/gui/sprites/widget/text_field.png.mcmeta": json_bytes(java_ns(24, 24, 4)),
        "assets/minecraft/textures/gui/sprites/widget/text_field_highlighted.png": png_bytes(sprites["text_field_hi"]),
        "assets/minecraft/textures/gui/sprites/widget/text_field_highlighted.png.mcmeta": json_bytes(java_ns(24, 24, 4)),
        # Obsidian-styled dialog disclosure badge (MC 1.21.6+, absent from 1.21.4 packs)
        "assets/minecraft/textures/gui/sprites/dialog/warning_button.png": png_bytes(make_warning_button("default")),
        "assets/minecraft/textures/gui/sprites/dialog/warning_button_highlighted.png": png_bytes(make_warning_button("highlighted")),
        "assets/minecraft/textures/gui/sprites/dialog/warning_button_disabled.png": png_bytes(make_warning_button("disabled")),
        # Custom namespace sprites (zero collision)
        "assets/celestiaearth/textures/gui/sprites/sheet_obsidian.png": png_bytes(sprites["sheet_obsidian"]),
        "assets/celestiaearth/textures/gui/sprites/sheet_obsidian.png.mcmeta": json_bytes(java_ns(24, 24, 4)),
        "assets/celestiaearth/textures/gui/sprites/surface_dark.png": png_bytes(sprites["surface_dark"]),
        "assets/celestiaearth/textures/gui/sprites/surface_dark.png.mcmeta": json_bytes(java_ns(16, 16, 3)),
        "assets/celestiaearth/textures/gui/sprites/button_cta.png": png_bytes(sprites["btn_cta"]),
        "assets/celestiaearth/textures/gui/sprites/button_cta.png.mcmeta": json_bytes(java_ns(24, 24, 4)),
        "assets/celestiaearth/textures/gui/sprites/button_cta_highlighted.png": png_bytes(sprites["btn_cta_hover"]),
        "assets/celestiaearth/textures/gui/sprites/button_cta_highlighted.png.mcmeta": json_bytes(java_ns(24, 24, 4)),
        "assets/celestiaearth/textures/gui/sprites/divider_line.png": png_bytes(sprites["divider_line"]),
    }
    for key in sorted(java_icons.keys()):
        cp = chr(int(key.split("_")[0], 16))
        entries[f"assets/celestiaearth/textures/font/icons/{key}.png"] = png_bytes(java_icons[key])
        if key == "e80f_divider":
            providers.append({
                "type": "bitmap",
                "file": f"celestiaearth:font/icons/{key}.png",
                "ascent": 4,
                "height": 5,
                "chars": [cp],
            })
        else:
            providers.append({
                "type": "bitmap",
                "file": f"celestiaearth:font/icons/{key}.png",
                "ascent": 7,
                "height": 9,
                "chars": [cp],
            })
    entries["assets/celestiaearth/font/ui.json"] = json_bytes({"providers": providers})
    canvas_count = _add_java_canvas_pack(entries)

    with zipfile.ZipFile(out_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        for arc in sorted(entries.keys()):
            zi = zipfile.ZipInfo(arc, date_time=(2026, 12, 18, 0, 0, 0))
            zi.compress_type = zipfile.ZIP_DEFLATED
            zf.writestr(zi, entries[arc])
    print(f"Wrote {out_path} ({os.path.getsize(out_path)} bytes, {len(entries)} entries, {len(providers)} UI + {canvas_count} canvas glyphs)")


# ---------------------------------------------------------------------------
# 2b. Build dist/CelestiaUI-Java-QuickActions-DP.zip (Java 1.21.9-1.21.11)
# ---------------------------------------------------------------------------
def build_java_quick_actions_dp():
    out_path = os.path.join(DIST, "CelestiaUI-Java-QuickActions-DP.zip")
    pack_mcmeta = {
        "pack": {
            "pack_format": 94,
            "min_format": 88,
            "max_format": 94,
            "description": "CelestiaUI - Pintasan Tombol G & Pause Screen (Java 1.21.11)",
        }
    }
    quick_hub = {
        "type": "minecraft:multi_action",
        "external_title": {"text": "CelestiaEarth", "color": "#DDA654", "bold": True},
        "title": {"text": "MENU CEPAT CELESTIA", "color": "#F3EFE8", "bold": True},
        "can_close_with_escape": True,
        "after_action": "close",
        "pause": False,
        "columns": 3,
        "body": [
            {
                "type": "minecraft:plain_message",
                "contents": {
                    "text": "Pilih menu CelestiaUI (bisa dibuka kapan saja dengan tombol G atau Pause Screen).",
                    "color": "#9A9184",
                },
                "width": 456,
            }
        ],
        "inputs": [],
        "actions": [
            {"label": {"text": "Menu Cepat", "color": "#DDA654", "bold": True}, "tooltip": {"text": "Buka /cmenu"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "cmenu"}},
            {"label": {"text": "Earth RTP", "color": "#DDA654", "bold": True}, "tooltip": {"text": "Buka /cearthrtp (6 benua & dimensi)"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "cearthrtp"}},
            {"label": {"text": "Peta Dunia", "color": "#F3EFE8"}, "tooltip": {"text": "Buka /cmap (Squaremap & titik lokasi)"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "cmap"}},
            {"label": {"text": "Paspor Pemain", "color": "#DDD6C9"}, "tooltip": {"text": "Buka /profile"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "profile"}},
            {"label": {"text": "Teleport & TPA", "color": "#DDD6C9"}, "tooltip": {"text": "Buka /ctpa (hub teleportasi & TPA)"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "ctpa"}},
            {"label": {"text": "Peringkat", "color": "#DDD6C9"}, "tooltip": {"text": "Buka /ctop (papan peringkat)"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "ctop"}},
            {"label": {"text": "Daftar Rank", "color": "#DDD6C9"}, "tooltip": {"text": "Buka /crank (rank & keuntungan)"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "crank"}},
            {"label": {"text": "Panduan", "color": "#DDD6C9"}, "tooltip": {"text": "Buka /cguide (panduan bermain)"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "cguide"}},
            {"label": {"text": "Pengaturan", "color": "#9A9184"}, "tooltip": {"text": "Buka /csettings (koordinat, suara, privasi)"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "csettings"}},
        ],
        "exit_action": {"label": {"text": "Tutup", "color": "#9A9184"}, "width": 148},
    }
    tag_payload = {"replace": False, "values": ["celestiaui:quick_hub"]}
    entries = {
        "pack.mcmeta": json_bytes(pack_mcmeta),
        "pack.png": png_bytes(sprites["pack_icon"]),
        "data/celestiaui/dialog/quick_hub.json": json_bytes(quick_hub),
        "data/minecraft/tags/dialog/quick_actions.json": json_bytes(tag_payload),
        "data/minecraft/tags/dialog/pause_screen_additions.json": json_bytes(tag_payload),
    }
    with zipfile.ZipFile(out_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        for arc in sorted(entries.keys()):
            zi = zipfile.ZipInfo(arc, date_time=(2026, 12, 18, 0, 0, 0))
            zi.compress_type = zipfile.ZIP_DEFLATED
            zf.writestr(zi, entries[arc])
    print(f"Wrote {out_path} ({os.path.getsize(out_path)} bytes, {len(entries)} entries)")


# ---------------------------------------------------------------------------
# 3. Preview helpers & 1920x1080 illustrative showcase PNG
# ---------------------------------------------------------------------------
def load_font(size, bold=False):
    for p in (
        "/tmp/pydeps/Silkscreen-Bold.ttf" if bold else "/tmp/pydeps/Silkscreen-Regular.ttf",
        "/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf" if bold else "/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf",
    ):
        if os.path.exists(p):
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()


def load_preview_icon(name, px_size=28):
    p = f"/tmp/pydeps/icons/{name}.png"
    if not os.path.exists(p):
        return None
    return Image.open(p).convert("RGBA").resize((px_size, px_size), Image.Resampling.NEAREST)


def make_player_head_art(px_size=48):
    g = Image.new("RGBA", (8, 8), CLEAR)
    p = g.load()
    skin, skin_s = rgba("#E2B18C"), rgba("#C99672")
    hair, hair_h = rgba("#2B1F1B"), rgba("#423029")
    band, band_g = rgba("#1E3A8A"), rgba("#60A5FA")
    for y in range(8):
        for x in range(8):
            p[x, y] = skin
    for x in range(8):
        p[x, 0] = hair_h if x in (2, 3, 5) else hair
        p[x, 1] = band if x not in (3, 4) else band_g
    p[0, 2] = p[1, 2] = p[6, 2] = p[7, 2] = hair
    p[0, 3] = p[7, 3] = hair
    p[1, 4] = p[6, 4] = rgba("#F8FAFC")
    p[2, 4] = p[5, 4] = rgba("#1D4ED8")
    p[3, 5] = p[4, 5] = skin_s
    p[3, 6] = p[4, 6] = rgba("#9E6B52")
    p[0, 7] = p[7, 7] = skin_s
    return g.resize((px_size, px_size), Image.Resampling.NEAREST)


def draw_pixel_backdrop(w=1920, h=1080):
    """Pixel-art twilight obsidian-blue Minecraft sea & pine islands (480x270 -> 4x NEAREST)."""
    sw, sh = 480, 270
    bg = Image.new("RGBA", (sw, sh), INK)
    px = bg.load()
    horizon = 166
    sky = [
        (0, rgba("#060A12")),
        (55, rgba("#0B1424")),
        (110, rgba("#12223D")),
        (145, rgba("#1B3359")),
        (166, rgba("#264878")),
    ]
    for y in range(horizon):
        c = _step_grad(sky, y, steps=6)
        for x in range(sw):
            px[x, y] = c
    for sx, sy, st in [
        (22, 20, 2), (62, 34, 1), (98, 16, 1), (144, 40, 2), (188, 22, 1), (226, 36, 1),
        (268, 18, 2), (312, 32, 1), (358, 20, 1), (394, 34, 2), (442, 18, 1), (464, 42, 1),
        (52, 70, 1), (128, 72, 1), (248, 60, 1), (332, 66, 1), (420, 62, 1), (168, 56, 1),
    ]:
        px[sx, sy] = TEXT_BRIGHT if st == 2 else rgba("#93C5FD")
    # Warm village lantern glow on distant pine islands
    def island(cx, base_w, peak_h):
        for layer in range(peak_h):
            lw = max(10, base_w - layer * 5)
            y = horizon - 1 - layer
            x0 = cx - lw // 2
            for x in range(x0, x0 + lw):
                if 0 <= x < sw:
                    px[x, y] = rgba("#1E4D3B") if layer == peak_h - 1 else rgba("#132030")
        top_y = horizon - 1 - peak_h
        for tx in (cx - 12, cx - 1, cx + 10):
            if 2 <= tx < sw - 2 and top_y > 8:
                px[tx, top_y] = rgba("#1E1510")
                for row, span in ((1, 2), (2, 1), (3, 1), (4, 0)):
                    for dx in range(-span, span + 1):
                        if 0 <= tx + dx < sw:
                            px[tx + dx, top_y - row] = rgba("#0F2D22")
        px[cx + 4, top_y] = rgba("#FBBF24")
        px[cx - 6, top_y + 1] = rgba("#F59E0B")
    island(74, 136, 20)
    island(404, 148, 22)
    island(242, 88, 11)
    sea = [(166, rgba("#163254")), (196, rgba("#0F243D")), (232, rgba("#0A1729")), (270, rgba("#060D17"))]
    for y in range(horizon, sh):
        c = _step_grad(sea, y, steps=5)
        for x in range(sw):
            px[x, y] = c
        if (y - horizon) % 6 == 2:
            for x in range((y * 7) % 20, sw, 20):
                for ox in range(4):
                    if x + ox < sw:
                        px[x + ox, y] = rgba("#264C7D") if y < 198 else rgba("#132A47")
    return bg.resize((w, h), Image.Resampling.NEAREST)


def scaled_ns(key, w, h, border, scale=2):
    lw = max(1, round(w / scale))
    lh = max(1, round(h / scale))
    ns = render_nineslice(sprites[key], lw, lh, border)
    return ns.resize((w, h), Image.Resampling.NEAREST)


def stext(draw, xy, text, font, fill, shadow=None, off=1, anchor="lm"):
    x, y = xy
    if shadow is not None:
        draw.text((x + off, y + off), text, font=font, fill=shadow, anchor=anchor)
    draw.text((x, y), text, font=font, fill=fill, anchor=anchor)


def draw_obsidian_card(canvas, draw, x, y, w, h, accent, icon_name, title, subtitle, f_title, f_sub, f_bar, hovered=False):
    canvas.alpha_composite(scaled_ns(f"card_{accent}", w, h, 3, scale=2), (x, y))
    pad = 10
    bw = w - pad * 2
    bh = int(h * 0.47)
    banner = sprites[f"banner_{accent}"].resize((bw, bh), Image.Resampling.NEAREST)
    canvas.alpha_composite(banner, (x + pad, y + pad))
    if icon_name:
        disc = sprites["icon_disc"].resize((56, 56), Image.Resampling.NEAREST)
        canvas.alpha_composite(disc, (x + (w - 56) // 2, y + pad + (bh - 56) // 2))
        ic = load_preview_icon(icon_name, 40)
        if ic:
            canvas.alpha_composite(ic, (x + (w - 40) // 2, y + pad + (bh - 40) // 2))
    tcol = {"green": GRN_HI, "blue": BLU_HI, "amber": AMB_HI, "slate": TEXT_BRIGHT}[accent]
    stext(draw, (x + 14, y + pad + bh + 20), title, f_title, tcol)
    stext(draw, (x + 14, y + pad + bh + 44), subtitle, f_sub, TEXT_MUTED)
    bar_h = 32
    bar_y = y + h - pad - bar_h
    canvas.alpha_composite(scaled_ns(f"bar_{accent}", bw, bar_h, 3, scale=2), (x + pad, bar_y))
    stext(draw, (x + w // 2, bar_y + bar_h // 2), "BUKA", f_bar, TEXT_BRIGHT if hovered else TEXT_PRI, anchor="mm")
    if hovered:
        canvas.alpha_composite(scaled_ns(f"card_hover_rim_{accent}", w, h, 3, scale=2), (x, y))


def draw_pill_tabs(canvas, draw, right_x, y, active, f_tab):
    tabs = [("menu", "Menu"), ("profile", "Profil"), ("map", "Peta"), ("settings", "Atur")]
    cb = sprites["btn_close_default"].resize((34, 34), Image.Resampling.NEAREST)
    canvas.alpha_composite(cb, (right_x - 34, y))
    cx = right_x - 34 - 10
    for key, lbl in reversed(tabs):
        tw = 82
        cx -= tw
        tex = "tab_active" if key == active else "tab_idle"
        canvas.alpha_composite(scaled_ns(tex, tw, 34, 3, scale=2), (cx, y))
        stext(draw, (cx + tw // 2, y + 17), lbl, f_tab, TEXT_BRIGHT if key == active else TEXT_MUTED, anchor="mm")
        cx -= 6


def build_preview():
    """Render 1920x1080 Warm Charcoal & Brass v2.0.0 overview mockup using exact generated sprites."""
    W, H = 1920, 1080
    canvas = Image.new("RGBA", (W, H), rgba("#0C0B0A"))
    draw = ImageDraw.Draw(canvas)
    # Subtle warm vignette + top/bottom header bands
    draw.rectangle([0, 0, W, 72], fill=rgba("#11100E"))
    draw.rectangle([0, 72, W, 73], fill=OBS_BORDER)
    draw.rectangle([0, H - 52, W, H], fill=rgba("#11100E"))
    draw.rectangle([0, H - 53, W, H - 52], fill=OBS_BORDER)

    f_hero = load_font(26, bold=True)
    f_tag = load_font(12, bold=True)
    f_sm = load_font(12, bold=False)
    f_xs = load_font(11, bold=False)

    canvas.alpha_composite(sprites["pack_icon"].resize((44, 44), Image.Resampling.NEAREST), (44, 14))
    stext(draw, (102, 26), "CELESTIAUI", f_hero, TEXT_BRIGHT)
    stext(draw, (318, 28), "WARM CHARCOAL & BRASS  |  V2.0.0", f_tag, BRASS_HI)
    stext(draw, (102, 50), "Non-Inventory  |  Paper 1.21.11 + Floodgate  |  576px Wide Java Canvas + Earth RTP", f_sm, TEXT_MUTED)
    stext(draw, (W - 44, 28), "MOCKUP ILUSTRATIF V2.0.0", f_tag, BRASS_SOFT, anchor="rm")
    stext(draw, (W - 44, 50), "Font in-game: celestiaearth:text + minecraft:default / Mojangles", f_xs, TEXT_MUTED, anchor="rm")

    # Quick bitmap text helper using our actual celestiaearth:text & text_bold atlases!
    reg_atlas, reg_json, bold_atlas, bold_json = _pf.build_fonts()
    def _load_bm(atlas, meta):
        mp = {}
        bm_p = next(p for p in meta["providers"] if p["type"] == "bitmap")
        sp_p = next(p for p in meta["providers"] if p["type"] == "space")
        for ri, row in enumerate(bm_p["chars"]):
            for ci, ch in enumerate(row):
                if ch == "\u0000":
                    continue
                cell = atlas.crop((ci * 8, ri * 8, ci * 8 + 8, ri * 8 + 8))
                bb = cell.getbbox()
                w_ = (bb[2] if bb else 1)
                mp[ch] = (cell, w_ + 1)
        mp[" "] = (None, sp_p["advances"][" "])
        return mp
    bm_r = _load_bm(reg_atlas, reg_json)
    bm_b = _load_bm(bold_atlas, bold_json)

    def _tw(txt, bold=False):
        mp = bm_b if bold else bm_r
        return sum(mp.get(ch, mp[" "])[1] for ch in txt)

    def _dt(img, x, y, txt, col, bold=False, center=False):
        if center:
            x = int(x - _tw(txt, bold) // 2)
        mp = bm_b if bold else bm_r
        r, g, b, _ = col
        sh = (8, 7, 6, 196)
        cx = int(x)
        for ch in txt:
            cell, adv = mp.get(ch, mp[" "])
            if cell is not None:
                cpx = cell.load()
                ipx = img.load()
                iw, ih = img.size
                for py in range(8):
                    for px_ in range(8):
                        if cpx[px_, py][3] > 128:
                            if 0 <= cx + px_ + 1 < iw and 0 <= y + py + 1 < ih:
                                ipx[cx + px_ + 1, y + py + 1] = sh
                            if 0 <= cx + px_ < iw and 0 <= y + py < ih:
                                ipx[cx + px_, y + py] = (r, g, b, 255)
            cx += adv

    c_icons = dict(make_java_canvas_icons())
    c_icons16 = dict(_pa.make_icons_16())
    tab_idle = make_flat_box(48, 16, rgba("#151311"), OBS_BORDER_S, corner_cut=1)
    tab_act = make_flat_box(48, 16, rgba("#261F15"), BRASS_MID, top_accent=BRASS_HI, corner_cut=1)
    bclose = make_flat_box(18, 16, rgba("#151311"), OBS_BORDER_S, corner_cut=1)
    for i in range(6):
        bclose.putpixel((6 + i, 5 + i), TEXT_MUTED)
        bclose.putpixel((11 - i, 5 + i), TEXT_MUTED)

    def _header(im, title, active_tab):
        _dt(im, 20, 9, title, TEXT_BRIGHT, bold=True)
        for ti, (tx, lbl) in enumerate(zip((322, 375, 428, 481), ("Menu", "Profil", "Peta", "Atur"))):
            im.alpha_composite(tab_act if ti == active_tab else tab_idle, (tx, 5))
            _dt(im, tx + 24, 9, lbl, TEXT_BRIGHT if ti == active_tab else TEXT_MUTED, bold=(ti == active_tab), center=True)
        im.alpha_composite(bclose, (538, 5))

    # 1. Left-top: /cmenu 576x302 (at exact 2x? 1152x604 -> scale 2x on left!)
    m_im = _make_base_sheet(576, 302)
    m_im.alpha_composite(make_flat_box(536, 31, rgba("#141210", 248), OBS_BORDER_S, corner_cut=1), (20, 256))
    _header(m_im, "MENU CEPAT", 0)
    cards = [
        ("slate", "user", "Profil Saya", "Paspor, stat & tim", "BUKA"),
        ("earth", "globe", "Peta Dunia", "Squaremap & titik lokasi", "BUKA"),
        ("amber", "compass", "Earth RTP", "6 benua & 3 dimensi", "JELAJAHI"),
        ("green", "sword", "Keahlian", "Level AuraSkills & buff", "BUKA"),
        ("slate", "pick", "Pekerjaan", "Jobs penghasilan uang", "BUKA"),
        ("blue",  "book", "Misi", "Daftar misi aktif", "BUKA"),
    ]
    for ci, (acc, icn, ttl, sub, cta) in enumerate(cards):
        col, row = ci % 3, ci // 3
        cx_, cy_ = 20 + col * 183, 42 + row * 108
        m_im.alpha_composite(_make_java_card(acc), (cx_, cy_))
        m_im.alpha_composite(c_icons16[icn], (cx_ + 77, cy_ + 19))
        _dt(m_im, cx_ + 85, cy_ + 48, ttl, TEXT_BRIGHT, bold=True, center=True)
        _dt(m_im, cx_ + 85, cy_ + 57, sub, TEXT_MUTED, center=True)
        _dt(m_im, cx_ + 85, cy_ + 75, cta, BRASS_HI if acc == "amber" else TEXT_PRI, bold=(acc == "amber"), center=True)
    _dt(m_im, 32, 261, "CelestiaEarth  ·  Halo, NusantaraID  ·  18 pintasan", TEXT_PRI)
    _dt(m_im, 32, 270, "Pilih kartu untuk membuka  ·  Lainnya: /crules  ·  /creport  ·  /coords", TEXT_MUTED)
    m_im.alpha_composite(make_flat_box(22, 16, rgba("#12110F"), rgba("#1E1B17"), corner_cut=1), (452, 265))
    m_im.alpha_composite(make_flat_box(22, 16, OBS_BTN, OBS_BORDER, corner_cut=1), (522, 265))
    _dt(m_im, 463, 270, "‹", TEXT_DIM, bold=True, center=True)
    _dt(m_im, 498, 270, "1 / 3", TEXT_MUTED, bold=True, center=True)
    _dt(m_im, 533, 270, "›", TEXT_BRIGHT, bold=True, center=True)

    stext(draw, (44, 96), "JAVA 1.21.11  |  /cmenu  (576x302 @ 2x integer)", f_tag, BRASS_SOFT)
    canvas.alpha_composite(m_im.resize((1152, 604), Image.Resampling.NEAREST), (44, 114))

    # 2. Right-top: /cearthrtp 576x302 (1x = 576x302 -> 1.15? keep crisp 1x at 660x346? use 1x = 576x302 or 1.0x centered with border!)
    e_im = _make_base_sheet(576, 302)
    e_im.alpha_composite(make_flat_box(536, 31, rgba("#141210", 248), OBS_BORDER_S, corner_cut=1), (20, 256))
    _header(e_im, "EARTH RTP", -1)
    ecards = [
        ("earth", "globe", "Amerika Utara", "Siap  ·  BetterRTP", "TELEPORT"),
        ("earth", "globe", "Amerika Selatan", "Siap  ·  BetterRTP", "TELEPORT"),
        ("earth", "globe", "Eropa", "Cooldown 42s", "TUNGGU"),
        ("earth", "globe", "Afrika", "Siap  ·  BetterRTP", "TELEPORT"),
        ("amber", "compass", "Asia", "Siap  ·  BetterRTP", "TELEPORT"),
        ("earth", "globe", "Australia", "Siap  ·  BetterRTP", "TELEPORT"),
    ]
    for ci, (acc, icn, ttl, sub, cta) in enumerate(ecards):
        col, row = ci % 3, ci // 3
        cx_, cy_ = 20 + col * 183, 42 + row * 108
        e_im.alpha_composite(_make_java_card(acc), (cx_, cy_))
        e_im.alpha_composite(c_icons16[icn], (cx_ + 77, cy_ + 19))
        _dt(e_im, cx_ + 85, cy_ + 48, ttl, TEXT_BRIGHT, bold=True, center=True)
        scol = ROSE_HI if "Cooldown" in sub else GRN_HI
        _dt(e_im, cx_ + 85, cy_ + 57, sub, scol, center=True)
        _dt(e_im, cx_ + 85, cy_ + 75, cta, TEXT_DIM if cta == "TUNGGU" else (BRASS_HI if acc == "amber" else TEXT_PRI), bold=(acc == "amber"), center=True)
    _dt(e_im, 32, 261, "Earth World (24.000 x 12.000)  ·  Cooldown 1m per benua (LuckPerms)", TEXT_PRI)
    _dt(e_im, 32, 270, "Halaman 2: Mining, Nether, The End  +  pintasan /earthrtp & /rtp", TEXT_MUTED)
    e_im.alpha_composite(make_flat_box(22, 16, rgba("#12110F"), rgba("#1E1B17"), corner_cut=1), (452, 265))
    e_im.alpha_composite(make_flat_box(22, 16, OBS_BTN, OBS_BORDER, corner_cut=1), (522, 265))
    _dt(e_im, 463, 270, "‹", TEXT_DIM, bold=True, center=True)
    _dt(e_im, 498, 270, "1 / 2", TEXT_MUTED, bold=True, center=True)
    _dt(e_im, 533, 270, "›", TEXT_BRIGHT, bold=True, center=True)

    stext(draw, (1248, 96), "JAVA 1.21.11  |  /cearthrtp  (576x302 @ 1x native)", f_tag, BRASS_SOFT)
    canvas.alpha_composite(e_im, (1248, 114))

    # 3. Right-bottom: /profile 576x288 (1x native)
    p_im = _make_java_profile_sheet(c_icons)
    _header(p_im, "PASPOR PEMAIN", 1)
    p_im.alpha_composite(_make_java_status_dot(True), (47, 73))
    _dt(p_im, 58, 54, "NusantaraID", TEXT_BRIGHT, bold=True)
    _dt(p_im, 58, 72, "KING  ·  Online  ·  playworld", BRASS_HI, bold=True)
    _dt(p_im, 32, 99, "Dunia: Earth World  ·  Waktu main: 142j", TEXT_PRI)
    _dt(p_im, 32, 108, "Bergabung sejak: 12 Jan 2026  ·  Level: 18", TEXT_MUTED)
    kpi_vals = [
        ("SALDO", "$245.500", GRN_HI), ("KOIN", "12.400", BRASS_HI),
        ("TIM", "Majapahit", TEXT_BRIGHT), ("KLAIM", "28 chunk", TEXT_PRI),
        ("DAYA SKILL", "412", BLU_HI), ("PEKERJAAN", "Miner Lv.24", TEXT_PRI),
        ("TOTAL VOTE", "86", TEXT_BRIGHT), ("KILL / DEATH", "34 / 9", ROSE_HI),
    ]
    for ki, (kl, kv, kc) in enumerate(kpi_vals):
        c_, r_ = ki % 2, ki // 2
        tx, ty = 20 + c_ * 168, 127 + r_ * 36
        _dt(p_im, tx + 31, ty + 8, kl, TEXT_MUTED)
        _dt(p_im, tx + 31, ty + 17, kv, kc, bold=True)
    _dt(p_im, 362, 45, "AKSI CEPAT", TEXT_MUTED, bold=True)
    pcards = [
        ("amber", "compass", "Earth RTP", "6 benua"),
        ("slate", "user", "Kelola Tim", "Info & home"),
        ("blue",  "sword", "Keahlian", "AuraSkills"),
        ("green", "pick", "Pekerjaan", "Jobs aktif"),
        ("slate", "gem", "Daftar Rank", "6 tier"),
        ("blue",  "globe", "Peta Dunia", "Squaremap"),
    ]
    for pi, (acc, icn, lbl, sub) in enumerate(pcards):
        c_, r_ = pi % 2, pi // 2
        px_, py_ = 362 + c_ * 101, 58 + r_ * 72
        p_im.alpha_composite(_make_java_pcard(acc), (px_, py_))
        p_im.alpha_composite(c_icons16[icn], (px_ + 38, py_ + 13))
        _dt(p_im, px_ + 46, py_ + 41, lbl, TEXT_BRIGHT, bold=True, center=True)
        _dt(p_im, px_ + 46, py_ + 50, sub, TEXT_MUTED, center=True)
    stext(draw, (1248, 444), "JAVA 1.21.11  |  /profile  (576x288 @ 1x native)", f_tag, BRASS_SOFT)
    canvas.alpha_composite(p_im, (1248, 462))

    # 4. Left-bottom: Bedrock 540x316 card-row summary strip + Split 576x300 @ 0.85? Put Confirm 408x148 @ 1.5x -> crisp 1x!
    cf_im = _make_base_sheet(408, 148, top_brass=True)
    cf_im.alpha_composite(make_flat_box(368, 54, rgba("#141210", 248), OBS_BORDER_S, corner_cut=1), (20, 42))
    _dt(cf_im, 20, 9, "KONFIRMASI", TEXT_BRIGHT, bold=True)
    cf_im.alpha_composite(bclose, (370, 5))
    _dt(cf_im, 32, 54, "Teleport acak ke benua Asia?", TEXT_BRIGHT, bold=True)
    _dt(cf_im, 32, 63, "Cooldown benua Asia akan aktif selama 1 menit.", TEXT_MUTED)
    cf_im.alpha_composite(make_flat_box(178, 21, GRN_CTA, BRASS_MID, corner_cut=1), (20, 110))
    cf_im.alpha_composite(make_flat_box(178, 21, OBS_BTN, OBS_BORDER, corner_cut=1), (210, 110))
    _dt(cf_im, 109, 117, "YA, LANJUTKAN", BRASS_HI, bold=True, center=True)
    _dt(cf_im, 299, 117, "BATAL", TEXT_PRI, bold=True, center=True)
    stext(draw, (44, 748), "MODAL KONFIRMASI (408x148)", f_tag, BRASS_SOFT)
    canvas.alpha_composite(cf_im, (44, 766))

    # Banner gallery strip
    stext(draw, (486, 748), "BANNER PIXEL-ART DESATURASI (1:1)", f_tag, BRASS_SOFT)
    for bi, (bn, bf) in enumerate([
        ("slate", make_banner_slate), ("blue", make_banner_blue),
        ("green", make_banner_green), ("amber", make_banner_amber), ("earth", make_banner_earth),
    ]):
        bx = 486 + (bi % 4) * 182
        by = 766 + (bi // 4) * 60
        b_im = bf(166, 42)
        draw.rectangle([bx - 1, by - 1, bx + 166, by + 42], outline=OBS_BORDER)
        canvas.alpha_composite(b_im, (bx, by))
        stext(draw, (bx, by + 46), bn.upper(), f_xs, TEXT_DIM)

    # Footer swatches
    swatches = [
        ("#11100E", "Charcoal"), ("#181613", "Card"), ("#2E2923", "Border"),
        ("#B8863B", "Brass"), ("#DDA654", "Brass Hi"), ("#F3EFE8", "Ivory"),
        ("#9A9184", "Muted"), ("#82B088", "Sage"), ("#89A8C2", "Steel"),
    ]
    fx_, fy_ = 44, H - 35
    for hc, nm in swatches:
        draw.rectangle([fx_, fy_, fx_ + 16, fy_ + 16], fill=rgba(hc), outline=OBS_BORDER, width=1)
        stext(draw, (fx_ + 23, fy_ + 8), nm, f_xs, TEXT_MUTED)
        fx_ += 136

    out_path = os.path.join(REPO, "celestiaui-preview.png")
    canvas.convert("RGB").save(out_path, format="PNG", optimize=True)
    print(f"Wrote {out_path} ({os.path.getsize(out_path)} bytes, {W}x{H})")

if __name__ == "__main__":
    build_bedrock_mcpack()
    build_java_rp()
    build_java_quick_actions_dp()
    if "--packs-only" not in sys.argv:
        build_preview()
