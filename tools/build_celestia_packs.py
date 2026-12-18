#!/usr/bin/env python3
"""
Deterministic generator for CelestiaUI v3.0.12 (Minecraft Ore UI Dark):
  - dist/CelestiaUI-Bedrock.mcpack  (ui/server_form.json + original 9-slice & scenic banners)
  - dist/CelestiaUI-Java-RP.zip     (MC 1.21.11 format 75, flat obsidian widgets + custom bitmap font + canvas)
  - dist/CelestiaUI-Java-QuickActions-DP.zip (MC 1.21.9-1.21.11 format 88-94, G key & Pause menu)
  - celestiaui-preview.png          (1920x1080 illustrative showcase; skipped with --packs-only)

100% original CelestiaEarth pixel-art artwork, isolated celestiaearth:text/text_bold bitmap fonts
(never overriding minecraft:default, so server pack PUA badges/icons stay intact), and strict
zero-collision compatibility with existing server packs.
"""
import copy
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
import celestia_ore_ui as _ore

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


sprites = _ore.build_shared_ore_sprites()
sprites["profile_crest"] = _ore.make_pack_icon(16)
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
        right_controls.append({"tab_close_gap": {"type": "panel", "size": [2, 16]}})
    right_controls.append({"close_btn@server_form.celestia_close_button": {}})

    title_width = "100% - 186px" if show_tabs else "100% - 24px"
    return {
        "header": {
            "type": "image",
            "texture": "textures/celestiaui/header_band",
            "size": ["100% - 2px", 29],
            "offset": [0, 1],
            "anchor_from": "top_middle",
            "anchor_to": "top_middle",
            "layer": 2,
            "controls": [
                {
                    "title_col": {
                        "type": "panel",
                        "size": [title_width, 22],
                        "anchor_from": "left_middle",
                        "anchor_to": "left_middle",
                        "offset": [8, 0],
                        "clip_children": True,
                        "controls": [
                            {
                                "title_lbl": {
                                    "type": "label",
                                    "text": "#celestia_title",
                                    "color": [1.0, 1.0, 1.0],
                                    "font_scale_factor": 1.0,
                                    "shadow": True,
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
                                                " - '\u00A7b\u00A7c\u00A7e\u00A7m\u00A71'"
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
                                    "color": [0.74, 0.75, 0.77],
                                    "font_scale_factor": 0.60,
                                    "shadow": True,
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
                        "anchor_from": "right_middle",
                        "anchor_to": "right_middle",
                        "offset": [-9, 0],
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


def _make_grid_screen(tag, subtitle, exclude_tag=None, max_size=(540, 316), grid_wrap="server_form.celestia_card_grid_wrap"):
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
                    "max_size": list(max_size),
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
                                        grid_wrap,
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
                            "footer_band_img": {
                                "type": "image",
                                "texture": "textures/celestiaui/footer_band",
                                "size": ["100% - 20px", 12],
                                "anchor_from": "bottom_middle",
                                "anchor_to": "bottom_middle",
                                "offset": [0, -4],
                                "layer": 1,
                            }
                        },
                        {
                            "footer_hint": {
                                "type": "label",
                                "text": "Pilih kartu   |   Tab untuk ganti menu   |   Kembali untuk tutup",
                                "color": [0.72, 0.74, 0.77],
                                "font_scale_factor": 0.62,
                                "shadow": True,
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
                            "footer_band_img": {
                                "type": "image",
                                "texture": "textures/celestiaui/footer_band",
                                "size": ["100% - 20px", 12],
                                "anchor_from": "bottom_middle",
                                "anchor_to": "bottom_middle",
                                "offset": [0, -4],
                                "layer": 1,
                            }
                        },
                        {
                            "footer_hint": {
                                "type": "label",
                                "text": "Pilih aksi   |   Tab untuk ganti menu   |   Kembali untuk tutup",
                                "color": [0.72, 0.74, 0.77],
                                "font_scale_factor": 0.62,
                                "shadow": True,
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
    """Dedicated Bedrock /profile Passport screen: scenic hero banner + structured stats + compact single-column action list."""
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
                                            "texture": "textures/celestiaui/surface_dark",
                                            "size": ["46%", "100%"],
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
                                                    "hero_caption": {
                                                        "type": "label",
                                                        "text": "PASPOR PEMAIN",
                                                        "color": [0.86, 0.84, 0.78],
                                                        "font_scale_factor": 0.62,
                                                        "shadow": True,
                                                        "anchor_from": "left_middle",
                                                        "anchor_to": "left_middle",
                                                        "offset": [10, 0],
                                                        "size": ["100% - 52px", "default"],
                                                        "layer": 2,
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
                                                    ["100% - 14px", "100% - 54px"],
                                                    offset=[0, 48],
                                                    anchor="top_middle",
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
                            "footer_band_img": {
                                "type": "image",
                                "texture": "textures/celestiaui/footer_band",
                                "size": ["100% - 20px", 12],
                                "anchor_from": "bottom_middle",
                                "anchor_to": "bottom_middle",
                                "offset": [0, -4],
                                "layer": 1,
                            }
                        },
                        {
                            "footer_hint": {
                                "type": "label",
                                "text": "Pilih aksi   |   Tab untuk ganti menu   |   Kembali untuk tutup",
                                "color": [0.72, 0.74, 0.77],
                                "font_scale_factor": 0.62,
                                "shadow": True,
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
                        _header_bar("Pastikan tindakan sebelum melanjutkan", show_tabs=False),
                        {
                            "msg_box": {
                                "type": "image",
                                "texture": "textures/celestiaui/surface_dark",
                                "size": ["100% - 20px", "100% - 88px"],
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
            "name": "CelestiaUI - Ore UI Dark",
            "description": "Skin UI Minecraft Ore UI Dark terisolasi (server_form.json) untuk CelestiaEarth. Font asli Mojangles.",
            "uuid": "9c4b2e81-6a1f-4d73-8b52-3e90a1f7c412",
            "version": [3, 0, 12],
            "min_engine_version": [1, 21, 70],
        },
        "modules": [
            {
                "type": "resources",
                "uuid": "5f18d402-3c7b-49e5-a164-7d23b8e9053a",
                "version": [3, 0, 12],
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
            "size": [36, 16],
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
                        "size": [33, 16],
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
                                    "color": [1.0, 1.0, 1.0],
                                    "font_scale_factor": 0.68,
                                    "shadow": True,
                                    "text_alignment": "center",
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "offset": [0, -1],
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
        # Responsive one-column grid: native Bedrock long-form viewports can be narrower than two compact cards.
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
                                    "grid_dimensions": [1, 18],
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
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
            "size": ["100%", 48],
            "controls": [
                {
                    "card_body": {
                        "type": "panel",
                        "size": ["100% - 8px", 42],
                        "anchor_from": "top_left",
                        "anchor_to": "top_left",
                        "offset": [3, 2],
                        "bindings": [
                            {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": "#form_button_text"},
                            {"binding_type": "view", "source_property_name": "((#form_button_text - '\u00A71\u00A79') = #form_button_text)", "target_property_name": "#visible"},
                        ],
                        "controls": (
                            _stacked_accent_images("card", ["100%", "100%"], layer=1)
                            + [
                                {
                                    "icon_wrap": {
                                        "type": "panel",
                                        "size": [20, 20],
                                        "anchor_from": "left_middle",
                                        "anchor_to": "left_middle",
                                        "offset": [5, -1],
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
                                    "card_text_clip": {
                                        "type": "panel",
                                        "size": ["100% - 40px", 30],
                                        "anchor_from": "left_middle",
                                        "anchor_to": "left_middle",
                                        "offset": [30, -1],
                                        "clip_children": True,
                                        "layer": 4,
                                        "controls": [
                                            {
                                                "card_lbl": {
                                                    "type": "label",
                                                    "text": "#celestia_card_text",
                                                    "color": [0.95, 0.95, 0.96],
                                                    "font_scale_factor": 0.62,
                                                    "line_padding": 0.5,
                                                    "shadow": True,
                                                    "text_alignment": "left",
                                                    "anchor_from": "left_middle",
                                                    "anchor_to": "left_middle",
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
                                {
                                    "chev": {
                                        "type": "image",
                                        "texture": "textures/celestiaui/chevron_right",
                                        "size": [4, 6],
                                        "anchor_from": "right_middle",
                                        "anchor_to": "right_middle",
                                        "offset": [-5, -1],
                                        "bilinear": False,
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
        "celestia_info_strip_content": {
            "type": "panel",
            "size": ["100%", "100%c"],
            "controls": [
                {
                    "info_lbl": {
                        "type": "label",
                        "text": "#form_text",
                        "color": [0.82, 0.83, 0.85],
                        "font_scale_factor": 0.72,
                        "line_padding": 1,
                        "shadow": True,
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
                        "color": [0.82, 0.83, 0.85],
                        "font_scale_factor": 0.78,
                        "line_padding": 2,
                        "shadow": True,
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
            "size": ["100%", 27],
            "bindings": [
                {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": "#form_button_text"},
                {"binding_type": "view", "source_property_name": "((#form_button_text - '\u00A71\u00A79') = #form_button_text)", "target_property_name": "#visible"},
            ],
            "controls": [
                {
                    "row_card": {
                        "type": "panel",
                        "size": ["100%", 24],
                        "anchor_from": "top_left",
                        "anchor_to": "top_left",
                        "controls": (
                            _stacked_accent_images("card", ["100%", "100%"], layer=1)
                            + [
                                {
                                    "row_inner": {
                                        "type": "stack_panel",
                                        "orientation": "horizontal",
                                        "size": ["100% - 10px", 18],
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
                                                                "color": [0.84, 0.85, 0.87],
                                                                "font_scale_factor": 0.76,
                                                                "shadow": True,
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
                                        "color": [0.88, 0.89, 0.91],
                                        "font_scale_factor": 0.78,
                                        "shadow": True,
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

        # Dedicated Passport /profile text + one-column mini banner-card grid
        "celestia_profile_text_content": {
            "type": "panel",
            "size": ["100%", "100%c"],
            "layer": 4,
            "controls": [
                {
                    "pbody_lbl": {
                        "type": "label",
                        "text": "#form_text",
                        "color": [0.84, 0.85, 0.87],
                        "font_scale_factor": 0.64,
                        "line_padding": 1.2,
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
                                    "grid_dimensions": [1, 6],
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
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
            "size": [132, 38],
            "controls": [
                {
                    "pcard_body": {
                        "type": "panel",
                        "size": [126, 33],
                        "anchor_from": "top_left",
                        "anchor_to": "top_left",
                        "offset": [3, 2],
                        "bindings": [
                            {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": "#form_button_text"},
                            {"binding_type": "view", "source_property_name": "((#form_button_text - '\u00A71\u00A79') = #form_button_text)", "target_property_name": "#visible"},
                        ],
                        "controls": (
                            _stacked_accent_images("card", ["100%", "100%"], layer=1)
                            + [
                                {
                                    "picon_wrap": {
                                        "type": "panel",
                                        "size": [20, 20],
                                        "anchor_from": "left_middle",
                                        "anchor_to": "left_middle",
                                        "offset": [5, -1],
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
                                        "size": ["100% - 31px", 26],
                                        "anchor_from": "left_middle",
                                        "anchor_to": "left_middle",
                                        "offset": [29, -1],
                                        "clip_children": True,
                                        "layer": 4,
                                        "controls": [
                                            {
                                                "pcard_lbl": {
                                                    "type": "label",
                                                    "text": "#celestia_pcard_text",
                                                    "color": [0.95, 0.95, 0.96],
                                                    "font_scale_factor": 0.66,
                                                    "line_padding": 0.5,
                                                    "shadow": True,
                                                    "text_alignment": "left",
                                                    "anchor_from": "left_middle",
                                                    "anchor_to": "left_middle",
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
                {"grid_menu": _make_grid_screen("\u00A7b\u00A7c\u00A7e\u00A7m", "Pilih fitur server", exclude_tag="\u00A7b\u00A7c\u00A7e\u00A7m\u00A71")},
                {"quick_hub_wide": _make_grid_screen("\u00A7b\u00A7c\u00A7e\u00A7m\u00A71", "Pilih pintasan server", max_size=(680, 316), grid_wrap="server_form.celestia_quick_card_grid_wrap")},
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

    # The Bedrock long-form host constrains panel width on some GUI scales. Use a
    # responsive single-column full-width card grid to avoid horizontal clipping.
    quick_grid_wrap = copy.deepcopy(server_form["celestia_card_grid_wrap"])
    quick_grid_wrap["controls"][0]["grid_holder"]["controls"][0]["card_grid"]["grid_item_template"] = (
        "server_form.celestia_quick_card_slot"
    )
    server_form["celestia_quick_card_grid_wrap"] = quick_grid_wrap
    quick_slot = copy.deepcopy(server_form["celestia_card_slot"])
    quick_slot["size"] = ["100%", 48]
    def _tune_quick_card(node):
        if isinstance(node, dict):
            for key, value in node.items():
                if key == "card_body" and isinstance(value, dict):
                    value["size"] = ["100% - 8px", 42]
                elif key == "icon_wrap" and isinstance(value, dict):
                    value["size"] = [20, 20]
                    value["offset"] = [5, -1]
                elif key == "disc" and isinstance(value, dict):
                    value["size"] = [20, 20]
                elif key == "item_icon" and isinstance(value, dict):
                    value["size"] = [14, 14]
                elif key == "card_text_clip" and isinstance(value, dict):
                    value["size"] = ["100% - 40px", 30]
                    value["offset"] = [30, -1]
                elif key == "card_lbl" and isinstance(value, dict):
                    value["font_scale_factor"] = 0.62
                elif key == "chev" and isinstance(value, dict):
                    value["size"] = [4, 6]
                    value["offset"] = [-5, -1]
                _tune_quick_card(value)
        elif isinstance(node, list):
            for item in node:
                _tune_quick_card(item)
    _tune_quick_card(quick_slot)
    server_form["celestia_quick_card_slot"] = quick_slot

    nineslices = {
        "sheet_obsidian":       {"nineslice_size": 4, "base_size": [24, 24]},
        "surface_dark":         {"nineslice_size": 3, "base_size": [16, 16]},
        "header_band":          {"nineslice_size": 4, "base_size": [24, 24]},
        "footer_band":          {"nineslice_size": 4, "base_size": [24, 20]},
        "card_slate":           {"nineslice_size": 4, "base_size": [16, 16]},
        "card_green":           {"nineslice_size": 4, "base_size": [16, 16]},
        "card_blue":            {"nineslice_size": 4, "base_size": [16, 16]},
        "card_amber":           {"nineslice_size": 4, "base_size": [16, 16]},
        "card_hover_rim_slate": {"nineslice_size": 2, "base_size": [16, 16]},
        "card_hover_rim_green": {"nineslice_size": 2, "base_size": [16, 16]},
        "card_hover_rim_blue":  {"nineslice_size": 2, "base_size": [16, 16]},
        "card_hover_rim_amber": {"nineslice_size": 2, "base_size": [16, 16]},
        "card_press_rim_slate": {"nineslice_size": 2, "base_size": [16, 16]},
        "card_press_rim_green": {"nineslice_size": 2, "base_size": [16, 16]},
        "card_press_rim_blue":  {"nineslice_size": 2, "base_size": [16, 16]},
        "card_press_rim_amber": {"nineslice_size": 2, "base_size": [16, 16]},
        "bar_slate":            {"nineslice_size": 4, "base_size": [24, 24]},
        "bar_green":            {"nineslice_size": 4, "base_size": [24, 24]},
        "bar_blue":             {"nineslice_size": 4, "base_size": [24, 24]},
        "bar_amber":            {"nineslice_size": 4, "base_size": [24, 24]},
        "tab_idle":             {"nineslice_size": 3, "base_size": [16, 16]},
        "tab_hover":            {"nineslice_size": 3, "base_size": [16, 16]},
        "tab_active":           {"nineslice_size": [3, 3, 3, 5], "base_size": [16, 16]},
        "btn_cta":              {"nineslice_size": 4, "base_size": [24, 24]},
        "btn_cta_hover":        {"nineslice_size": 4, "base_size": [24, 24]},
        "btn_pressed":          {"nineslice_size": 4, "base_size": [24, 24]},
        "scroll_track":         {"nineslice_size": 1, "base_size": [4, 12]},
        "scroll_box":           {"nineslice_size": 1, "base_size": [4, 12]},
    }
    plain_tex = [
        "banner_profile", "profile_crest", "icon_disc", "chevron_right",
        "btn_close_default", "btn_close_hover", "btn_close_pressed",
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
    return _ore.make_warning_btn(state)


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
    """Generate celestiaearth:space & 576px Minecraft Ore UI Dark canvas bitmap font (v3.0.12)."""
    # 1. Power-of-two space font (U+E000..E00A = +1..+1024, U+E010..E01A = -1..-1024)
    advances = {}
    for bit in range(11):
        advances[chr(0xE000 + bit)] = 1 << bit
        advances[chr(0xE010 + bit)] = -(1 << bit)
    entries["assets/celestiaearth/font/space.json"] = json_bytes({
        "providers": [{"type": "space", "advances": advances}]
    })

    # 2. Pre-baked Ore UI Dark sheets tiled strictly to <= 256x256 PNGs
    def put_tiled(name, img, cols, rows):
        w, h = img.size
        assert w % cols == 0 and h % rows == 0, f"{name} {w}x{h} not divisible by {cols}x{rows}"
        tw, th = w // cols, h // rows
        assert tw <= 256 and th <= 256, f"{name} tile {tw}x{th} exceeds 256"
        for r in range(rows):
            for c in range(cols):
                tile = _ore.pin_right(img.crop((c * tw, r * th, (c + 1) * tw, (r + 1) * th)))
                entries[f"assets/celestiaearth/textures/font/canvas/{name}_c{c}r{r}.png"] = png_bytes(tile)

    def put_png(rel_no_ext, img):
        assert img.width <= 256 and img.height <= 256, f"{rel_no_ext} {img.size} exceeds 256"
        entries[f"assets/celestiaearth/textures/font/canvas/{rel_no_ext}.png"] = png_bytes(img)

    put_tiled("sheet_hub_map",  _ore.make_hub_sheet(transparent_viewport=True),  3, 2)
    put_tiled("sheet_hub_logo", _ore.make_hub_sheet(transparent_viewport=False), 3, 2)
    put_tiled("sheet_grid2",    _ore.make_grid_sheet(two_page_tall=True),        3, 2)
    put_tiled("sheet_grid1",    _ore.make_grid_sheet(two_page_tall=False),       3, 1)
    put_tiled("sheet_split",    _ore.make_split_sheet(),                         3, 2)
    put_tiled("sheet_profile",  _ore.make_profile_sheet(),                       3, 2)
    put_tiled("sheet_confirm",  _ore.make_confirm_sheet(),                       2, 1)

    # 3. Opaque #0F0F10 line-0 backdrop masks (integer scale, ascent 11) covering FocusableTextWidget white outline
    mask_specs = [
        (0xE140, "mask_594x315", 198, 105, 315),  # hub/grid2/split/profile: 34 lines -> widget_h 314 (3x)
        (0xE141, "mask_594x207", 198, 69,  207),  # grid1:                   22 lines -> widget_h 206 (3x)
        (0xE142, "mask_426x170", 213, 85,  170),  # confirm:                 18 lines -> widget_h 170 (2x)
    ]
    for _cp, mname, mpw, mph, _mh in mask_specs:
        put_png(mname, _ore.make_mask(mpw, mph))

    # 4. Tactile 3D Ore UI interactive sprites
    put_png("tab_idle",       _ore.make_tab(False, 50, 18))
    put_png("tab_active",     _ore.make_tab(True,  50, 18))
    put_png("btn_close",      _ore.pin_right(_ore.make_close_btn(18, "default")))
    put_png("pg_l_on",        _ore.make_pg_btn("left",  True))
    put_png("pg_l_off",       _ore.make_pg_btn("left",  False))
    put_png("pg_r_on",        _ore.make_pg_btn("right", True))
    put_png("pg_r_off",       _ore.make_pg_btn("right", False))
    put_png("dot_online",     _ore.make_status_dot(True))
    put_png("dot_offline",    _ore.make_status_dot(False))
    put_png("cta_green_160",  _ore.make_cta_green(160, 30))
    put_png("cta_slate_160",  _ore.make_cta_slate(160, 30))
    put_png("cta_green_188",  _ore.make_cta_green(188, 30))
    put_png("cta_slate_188",  _ore.make_cta_slate(188, 30))

    variants = ("std", "feat", "ready", "dis")
    for v in variants:
        put_png(f"tile_hub_{v}",  _ore.make_tile(174, 48, v))
        put_png(f"tile_wide_{v}", _ore.make_tile(256, 48, v))

    put_png("row_std", _ore.make_split_row(192, 23, False))
    put_png("row_act", _ore.make_split_row(192, 23, True))
    put_png("pbtn_std", _ore.make_profile_action_btn(192, 32))

    # 4b. Invisible full-tile clickable hit rects (height 9, ascent 7)
    hit_widths = [174, 256, 192, 160, 188, 50, 20, 18]
    for hw in hit_widths:
        put_png(f"hit_{hw}", _ore.make_hit_rect(hw, 9))

    # 4c. 4 original Nautical-matched bold-outlined 16x16 icons (rest referenced directly from Nautical v12)
    for iname, iimg in _ore.make_extra_nautical_icons().items():
        put_png(iname, iimg)

    # 5. Build celestiaearth:canvas font providers (exact ascent = 7 - y_top on line 0)
    c_prov = []
    used_cps = set()

    def add_file_glyph(cp, file_ref, height, y_top):
        assert cp not in used_cps, f"duplicate canvas cp {hex(cp)}"
        used_cps.add(cp)
        ascent = 7 - y_top
        assert ascent <= height, f"ascent {ascent} > height {height} for {file_ref}"
        c_prov.append({
            "type": "bitmap",
            "file": file_ref,
            "ascent": ascent,
            "height": height,
            "chars": [chr(cp)],
        })

    def add_glyph(cp, rel, height, y_top):
        add_file_glyph(cp, f"celestiaearth:font/canvas/{rel}.png", height, y_top)

    # Tiled sheets
    for r in range(2):
        for c in range(3):
            add_glyph(0xE100 + r * 3 + c, f"sheet_hub_map_c{c}r{r}",  148, r * 148)
            add_glyph(0xE106 + r * 3 + c, f"sheet_hub_logo_c{c}r{r}", 148, r * 148)
            add_glyph(0xE10C + r * 3 + c, f"sheet_grid2_c{c}r{r}",    148, r * 148)
            add_glyph(0xE115 + r * 3 + c, f"sheet_split_c{c}r{r}",    148, r * 148)
            add_glyph(0xE11B + r * 3 + c, f"sheet_profile_c{c}r{r}",  148, r * 148)
    for c in range(3):
        add_glyph(0xE112 + c, f"sheet_grid1_c{c}r0", 188, 0)
    for c in range(2):
        add_glyph(0xE121 + c, f"sheet_confirm_c{c}r0", 148, 0)

    # Nautical v12 native artwork (referenced strictly by path — zero PNGs copied!)
    # earthrtp.png (176x107): inner map (10..165, 23..99) fits 156x77 hole (26..181, 48..124) at x=16, y=25
    add_file_glyph(0xE130, "minecraft:guis/menus/earth/earthrtp.png", 107, 25)
    # earthminingnetherend.png (176x119): centered biome panels through 156x77 hole at x=16, y=20
    add_file_glyph(0xE131, "minecraft:guis/menus/earth/earthminingnetherend.png", 119, 20)
    # celestiaearth/logo.png (240x74 -> 120x37 at height 37, centered in logo well 26..181, 48..124)
    add_file_glyph(0xE132, "minecraft:celestiaearth/logo.png", 37, 68)

    # Line-0 opaque #0F0F10 masks (ascent 11)
    for mcp, mname, _mpw, _mph, mh in mask_specs:
        add_glyph(mcp, mname, mh, -4)

    # Header tabs & close at y = 4
    add_glyph(0xE150, "tab_idle",   18, 4)
    add_glyph(0xE151, "tab_active", 18, 4)
    add_glyph(0xE152, "btn_close",  18, 4)

    # Footer pagination (296px -> y=275, 188px -> y=167)
    for idx, pname in enumerate(("pg_l_on", "pg_l_off", "pg_r_on", "pg_r_off")):
        add_glyph(0xE154 + idx, pname, 16, 275)
        add_glyph(0xE158 + idx, pname, 16, 167)

    # Status dots
    add_glyph(0xE15C, "dot_online",  4, 62)   # /profile avatar frame bottom-right
    add_glyph(0xE15D, "dot_offline", 4, 62)
    add_glyph(0xE15E, "dot_online",  4, 182)  # hub hero status row 20
    add_glyph(0xE15F, "dot_offline", 4, 182)

    # CTAs
    add_glyph(0xE160, "cta_green_160", 30, 215)
    add_glyph(0xE161, "cta_slate_160", 30, 215)
    add_glyph(0xE162, "cta_green_188", 30, 107)
    add_glyph(0xE163, "cta_slate_188", 30, 107)

    # Full-tile clickable hit rects (drawn inline on each text row, ascent 7)
    for idx, hw in enumerate(hit_widths):
        add_glyph(0xE170 + idx, f"hit_{hw}", 9, 0)

    # Hub 174x48 & Wide Grid 256x48 tiles (rows 0..3, y = 48 + r*54)
    for r in range(4):
        yt = 48 + r * 54
        for vi, v in enumerate(variants):
            add_glyph(0xE180 + r * 4 + vi, f"tile_hub_{v}",  48, yt)
            add_glyph(0xE190 + r * 4 + vi, f"tile_wide_{v}", 48, yt)

    # Split rows 192x23 (rows 0..7, y = 38 + r*27)
    for r in range(8):
        yt = 38 + r * 27
        add_glyph(0xE1A0 + r * 2,     "row_std", 23, yt)
        add_glyph(0xE1A0 + r * 2 + 1, "row_act", 23, yt)

    # Profile right action buttons 192x32 (rows 0..5, y = 48 + r*36)
    for r in range(6):
        add_glyph(0xE1B0 + r, "pbtn_std", 32, 48 + r * 36)

    # Profile 8 KPI Nautical 7x7 micro-icons (y = 104 + (k//2)*36 + 12)
    for k, (_nm, fref, _adv, ih) in enumerate(_ore.JAVA_KPI_MICRO_8):
        add_file_glyph(0xE1C0 + k, fref, ih, 102 + (k // 2) * 36 + 10)

    # 38 16x16 icons (stride 40) for hub & wide grid rows (r = 0..3, y = 48 + r*54 + 14)
    for r in range(4):
        iy = 48 + r * 54 + 14
        for idx, fref, _adv, _dx in _ore.JAVA_ICONS_16:
            add_file_glyph(0xE200 + r * 40 + idx, fref, 16, iy)

    # 38 16x16 icons (stride 40) for profile right action buttons (r = 0..5, y = 48 + r*36 + 8)
    for r in range(6):
        iy = 48 + r * 36 + 8
        for idx, fref, _adv, _dx in _ore.JAVA_ICONS_16:
            add_file_glyph(0xE2A0 + r * 40 + idx, fref, 16, iy)

    # 16 Nautical micro-icons for split rows (r = 0..7, y = 38 + r*27 + 7)
    for r in range(8):
        iy = 38 + r * 27 + 7
        for idx, (_nm, fref, _adv, ih) in enumerate(_ore.JAVA_SPLIT_MICRO_16):
            add_file_glyph(0xE3A0 + r * 16 + idx, fref, ih, iy)

    entries["assets/celestiaearth/font/canvas.json"] = json_bytes({"providers": c_prov})
    return len(c_prov)


def build_java_rp():
    out_path = os.path.join(DIST, "CelestiaUI-Java-RP.zip")
    pack_mcmeta = {
        "pack": {
            "pack_format": 75,
            "min_format": 75,
            "max_format": 75,
            "description": "CelestiaUI v3.0.12 - Minecraft Ore UI Dark",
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
        "pack.png": png_bytes(_wb.make_pack_icon_warm(64)),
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
    """Render public-safe 100% original CelestiaUI v3.0.12 Ore UI Dark preview images."""
    from PIL import ImageFont

    def _font(sz, bold=False):
        fp = (
            "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
            if bold else "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
        )
        return ImageFont.truetype(fp, sz) if os.path.exists(fp) else ImageFont.load_default()

    W, H = 1280, 760
    canvas = Image.new("RGBA", (W, H), rgba("#141517"))
    d = ImageDraw.Draw(canvas)
    f_h1 = _font(22, True)
    f_h2 = _font(14, True)
    f_sm = _font(11, False)
    f_xs = _font(10, False)

    d.text((36, 26), "CELESTIAUI v3.0.12  -  MINECRAFT ORE UI DARK", font=f_h1, fill=rgba("#FFFFFF"))
    d.text((36, 56), "100% original tactile 3D beveled sheets, tiles, buttons & bold-outlined icons (zero external paid assets)", font=f_sm, fill=rgba("#A6A8AB"))

    # Left: 1.5x scaled Hub sheet (with clean placeholder emerald/ocean viewport)
    hub = _ore.make_hub_sheet(transparent_viewport=False)
    # Place 6 sample original tiles on hub
    extra = _ore.make_extra_nautical_icons()
    demo_icons = ["ic16_user", "ic16_cont_na", "ic16_cont_sa", "ic16_cont_eu", "ic16_cont_af", "ic16_cont_as", "ic16_cont_au", "ic16_gear"]
    for i, nm in enumerate(demo_icons):
        c, r = i % 2, i // 2
        tx, ty = 208 + c * 182, 48 + r * 54
        var = "ready" if i in (1, 2, 4, 5, 6) else ("dis" if i == 3 else "std")
        hub.alpha_composite(_ore.make_tile(174, 48, var), (tx, ty))
        hub.alpha_composite(extra[nm], (tx + 14, ty + 14))
    hub.alpha_composite(_ore.make_tab(True, 50, 18), (330, 4))
    for tx in (384, 438, 492):
        hub.alpha_composite(_ore.make_tab(False, 50, 18), (tx, 4))
    hub.alpha_composite(_ore.make_close_btn(18, "default"), (546, 4))
    hub.alpha_composite(_ore.make_cta_green(160, 30), (24, 215))
    hub.alpha_composite(_ore.make_pg_btn("left", False), (480, 275))
    hub.alpha_composite(_ore.make_pg_btn("right", True), (544, 275))
    hub.alpha_composite(extra["ic16_crown"].resize((48, 48), Image.Resampling.NEAREST), (80, 62))

    # Minimal pixel text overlay (1x) before scaling
    demo_labels = [
        ("Profil", "Statistik & aksi"), ("Amerika Utara", "Siap teleport"),
        ("Amerika Selatan", "Siap teleport"), ("Eropa", "Tunggu 42d"),
        ("Afrika", "Siap teleport"), ("Asia", "Siap teleport"),
        ("Australia", "Siap teleport"), ("Pengaturan", "Preferensi UI"),
    ]
    for i, (lt, ls) in enumerate(demo_labels):
        c, r = i % 2, i // 2
        tx, ty = 208 + c * 182, 48 + r * 54
        _pf.draw_text(hub, tx + 43, ty + 15, lt, rgba("#7A7C80" if i == 3 else "#FFFFFF"), bold=True)
        _pf.draw_text(hub, tx + 43, ty + 25, ls, rgba("#F26D63" if i == 3 else ("#6CC349" if i in (1,2,4,5,6) else "#A6A8AB")))
    for lbl, x, y, col, bld in [
        ("MENU UTAMA", 14, 9, "#FFFFFF", True), ("Menu", 342, 9, "#FFFFFF", True),
        ("Profil", 396, 9, "#A6A8AB", False), ("Peta", 453, 9, "#A6A8AB", False), ("Atur", 507, 9, "#A6A8AB", False),
        ("Earth RTP", 24, 135, "#FFFFFF", True), ("Jelajahi peta bumi", 24, 152, "#E6E6E6", False),
        ("6 benua & 3 dimensi", 24, 162, "#A6A8AB", False), ("6 benua siap", 24, 180, "#6CC349", False),
        ("FITUR SERVER", 208, 36, "#A6A8AB", False),
        ("PILIH LOKASI", 70, 226, "#FFFFFF", True), ("1 / 2", 511, 279, "#E6E6E6", False),
    ]:
        _pf.draw_text(hub, x, y, lbl, rgba(col), bold=bld)
    hub_s = hub.resize((int(576 * 1.25), int(296 * 1.25)), Image.Resampling.NEAREST)
    canvas.alpha_composite(hub_s, (36, 96))
    d.text((36, 96 + hub_s.height + 10), "Asymmetric Hub Sheet (576x296)  -  in-game embeds Nautical earthrtp.png / logo.png by font path", font=f_xs, fill=rgba("#8C8F94"))

    # Bottom-left: Confirm sheet (1.2x)
    conf = _ore.make_confirm_sheet()
    conf.alpha_composite(_ore.make_close_btn(18, "default"), (378, 4))
    conf.alpha_composite(_ore.make_cta_green(188, 30), (12, 107))
    conf.alpha_composite(_ore.make_cta_slate(188, 30), (208, 107))
    _pf.draw_text(conf, 14, 9, "KONFIRMASI TPA", rgba("#FFFFFF"))
    _pf.draw_text(conf, 24, 54, "Kirim permintaan teleport ke pemain?", rgba("#E6E6E6"))
    _pf.draw_text(conf, 78, 117, "Ya, Kirim", rgba("#FFFFFF"))
    _pf.draw_text(conf, 286, 117, "Batal", rgba("#E6E6E6"))
    conf_s = conf.resize((int(408 * 1.25), int(148 * 1.25)), Image.Resampling.NEAREST)
    canvas.alpha_composite(conf_s, (36, 502))
    d.text((36, 502 + conf_s.height + 8), "Confirm Modal (408x148)  -  single emerald 3D primary CTA", font=f_xs, fill=rgba("#8C8F94"))

    # Right column: 10 original bold-outlined 16x16 icons (4x) + button states
    rx = 796
    d.text((rx, 96), "10 ORIGINAL BOLD-OUTLINED 16x16 ICONS", font=f_h2, fill=rgba("#E6E6E6"))
    for i, (nm, im) in enumerate(extra.items()):
        c, r = i % 5, i // 5
        ix, iy = rx + c * 88, 128 + r * 92
        slot = _ore.make_ore_well(68, 68, fill=rgba("#1F2022"), ink=rgba("#0F0F10"), top_sh=rgba("#141517"), bot_hi=rgba("#3C3E42"))
        canvas.alpha_composite(slot, (ix, iy))
        canvas.alpha_composite(im.resize((48, 48), Image.Resampling.NEAREST), (ix + 10, iy + 10))
        d.text((ix + 2, iy + 72), nm.replace("ic16_", ""), font=f_xs, fill=rgba("#A6A8AB"))

    d.text((rx, 336), "ORE UI 3D BUTTON & TILE PRIMITIVES", font=f_h2, fill=rgba("#E6E6E6"))
    prims = [
        ("Primary Emerald CTA", _ore.make_cta_green(180, 30)),
        ("Secondary Slate Button", _ore.make_cta_slate(180, 30)),
        ("Tile (Standard)", _ore.make_tile(180, 44, "std")),
        ("Tile (Ready)", _ore.make_tile(180, 44, "ready")),
        ("Tile (Featured)", _ore.make_tile(180, 44, "feat")),
        ("Tile (Cooldown)", _ore.make_tile(180, 44, "dis")),
    ]
    py = 368
    for lbl, pim in prims:
        canvas.alpha_composite(pim, (rx, py))
        d.text((rx + 194, py + pim.height // 2 - 6), lbl, font=f_sm, fill=rgba("#C4C6CA"))
        py += pim.height + 10

    # Footer swatches
    swatches = [
        ("#0F0F10", "Ink"), ("#2B2C2E", "Canvas"), ("#313233", "Header"),
        ("#3B3D40", "Tile"), ("#202123", "Well"), ("#3C8527", "Emerald"),
        ("#6CC349", "Ready"), ("#FFD83D", "Gold"), ("#F26D63", "Cooldown"),
    ]
    fx, fy = 36, H - 40
    for hc, nm in swatches:
        d.rectangle([fx, fy, fx + 16, fy + 16], fill=rgba(hc), outline=rgba("#52555A"), width=1)
        d.text((fx + 22, fy + 2), nm, font=f_xs, fill=rgba("#A6A8AB"))
        fx += 136

    for out_name in ("celestiaui-preview.png", "celestiaui-preview-realistic.png"):
        out_path = os.path.join(REPO, out_name)
        canvas.convert("RGB").save(out_path, format="PNG", optimize=True)
        print(f"Wrote {out_path} ({os.path.getsize(out_path)} bytes, {W}x{H})")


if __name__ == "__main__":
    build_bedrock_mcpack()
    build_java_rp()
    build_java_quick_actions_dp()
    if "--packs-only" not in sys.argv:
        build_preview()
