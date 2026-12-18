#!/usr/bin/env python3
"""
Deterministic generator for CelestiaUI v1.3.0 (Obsidian Multi — Modern Dark):
  - dist/CelestiaUI-Bedrock.mcpack  (ui/server_form.json + original 9-slice & scenic banners)
  - dist/CelestiaUI-Java-RP.zip     (MC 1.21.11 format 75, flat obsidian widgets + U+E801..U+E80F)
  - dist/CelestiaUI-Java-QuickActions-DP.zip (MC 1.21.9-1.21.11 format 88-94, G key & Pause menu)
  - celestiaui-preview.png          (1920x1080 illustrative showcase; skipped with --packs-only)

100% original CelestiaEarth pixel-art artwork, native Minecraft text fonts (minecraft:default /
Mojangles), and strict zero-collision compatibility with existing server packs.
"""
import io
import json
import math
import os
import sys
import zipfile
from PIL import Image, ImageDraw, ImageFilter, ImageFont

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIST = os.path.join(REPO, "dist")
os.makedirs(DIST, exist_ok=True)


def rgba(hex_str, a=255):
    h = hex_str.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


CLEAR = (0, 0, 0, 0)

# ---------------------------------------------------------------------------
# Obsidian Multi Palette (hue-shifted obsidian-navy base + multi-color accents)
# ---------------------------------------------------------------------------
INK          = rgba("#05080D")
OBS_BASE     = rgba("#0B1018", 240)
OBS_SOLID    = rgba("#0B1018")
OBS_SURFACE  = rgba("#0E1520", 246)
OBS_CARD     = rgba("#101722", 248)
OBS_CARD_HI  = rgba("#151F30", 252)
OBS_BTN      = rgba("#111926")
OBS_BTN_HI   = rgba("#182538")
OBS_BTN_DN   = rgba("#0A1019")
OBS_BTN_DIS  = rgba("#0C121B")
OBS_BORDER   = rgba("#222E40")
OBS_BORDER_S = rgba("#1A2434")
OBS_BORDER_H = rgba("#3A4D6B")
OBS_SHEEN    = rgba("#1C283B")

TEXT_PRI     = rgba("#E6EDF7")
TEXT_BRIGHT  = rgba("#F8FAFC")
TEXT_MUTED   = rgba("#8C9CB3")
TEXT_DIM     = rgba("#5B6B82")

# Multi-color card & semantic accents
GRN_BG       = rgba("#0D1914", 248)
GRN_BORDER   = rgba("#227A43")
GRN_MID      = rgba("#34D36B")
GRN_HI       = rgba("#4ADE80")
GRN_BAR      = rgba("#163825")
GRN_BAR_BD   = rgba("#266341")
GRN_BAR_HI   = rgba("#1F4F35")
GRN_CTA      = rgba("#1D6B3D")
GRN_CTA_HI   = rgba("#258A4F")
GRN_DK       = rgba("#0A2616")

BLU_BG       = rgba("#0D1624", 248)
BLU_BORDER   = rgba("#255BB0")
BLU_MID      = rgba("#3B82F6")
BLU_HI       = rgba("#60A5FA")
BLU_BAR      = rgba("#142A4A")
BLU_BAR_BD   = rgba("#244C85")
BLU_BAR_HI   = rgba("#1C3B66")

AMB_BG       = rgba("#19130D", 248)
AMB_BORDER   = rgba("#9E5B1A")
AMB_MID      = rgba("#D9822B")
AMB_HI       = rgba("#F59E0B")
AMB_BAR      = rgba("#3A220F")
AMB_BAR_BD   = rgba("#6E3F1A")
AMB_BAR_HI   = rgba("#4E2E14")

SLT_BORDER   = rgba("#26344A")
SLT_HI       = rgba("#94A3B8")
SLT_BAR      = rgba("#182232")
SLT_BAR_BD   = rgba("#2A3A54")

ROSE_HI      = rgba("#F87171")
ROSE         = rgba("#EF4444")
ROSE_DK      = rgba("#2A151A")
ROSE_BD      = rgba("#B91C1C")
GOLD_ICON    = rgba("#FBBF24")
GOLD_SHAD    = rgba("#B45309")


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
        im = make_flat_box(w, h, rgba("#0F1622"), OBS_BORDER, top_sheen=rgba("#182334"), corner_cut=1)
        xcol = TEXT_MUTED
    px = im.load()
    # Crisp 6x6 symmetric X centered in 16x16 (5..10)
    for i in range(6):
        px[5 + i, 5 + i] = xcol
        px[10 - i, 5 + i] = xcol
    return im


def make_icon_disc(size=28):
    """Dark translucent chamfered octagonal medallion behind vanilla card icons."""
    im = Image.new("RGBA", (size, size), CLEAR)
    px = im.load()
    fill = rgba("#070C14", 198)
    rim = rgba("#2C3E58", 220)
    hi = rgba("#47628A", 140)
    for y in range(size):
        for x in range(size):
            dx = min(x, size - 1 - x)
            dy = min(y, size - 1 - y)
            if dx + dy < 4:
                continue
            if dx == 0 or dy == 0 or dx + dy == 4:
                px[x, y] = hi if y < size // 3 else rim
            else:
                px[x, y] = fill
    return im


def make_divider_h(w=160, h=5):
    """Ultra-slim modern 1px horizontal hairline divider with subtle center diamond."""
    im = Image.new("RGBA", (w, h), CLEAR)
    px = im.load()
    cy = h // 2
    cx = w // 2
    for x in range(w):
        dist = abs(x - cx) / max(1, cx)
        if dist < 0.72:
            px[x, cy] = rgba("#25344A", 220)
        elif dist < 0.90:
            px[x, cy] = rgba("#1B2738", 160)
        else:
            px[x, cy] = rgba("#141E2C", 90)
    # Crisp 3x3 tiny sky diamond in center
    px[cx, cy] = BLU_HI
    for ox, oy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
        if 0 <= cx + ox < w and 0 <= cy + oy < h:
            px[cx + ox, cy + oy] = BLU_BORDER
    return im


def make_scroll_track():
    return make_flat_box(4, 12, rgba("#080D14", 210), rgba("#162030", 200), corner_cut=0)


def make_scroll_box():
    return make_flat_box(4, 12, rgba("#2B3B54", 240), rgba("#3D5273", 250), corner_cut=0)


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


def make_banner_green(w=108, h=48):
    """Original emerald EarthSMP valley vista: twilight sky, terraced hills, pines, river."""
    im = Image.new("RGBA", (w, h), INK)
    px = im.load()
    sky = [(0, rgba("#0A2422")), (12, rgba("#12423D")), (24, rgba("#1F6B5D")), (32, rgba("#33947C"))]
    for y in range(h):
        c = _step_grad(sky, min(y, 32), steps=6)
        for x in range(w):
            px[x, y] = c
    # Stars & pale cloud strip
    for sx, sy in [(11, 6), (24, 9), (39, 5), (67, 7), (83, 6), (95, 10), (54, 9)]:
        px[sx, sy] = rgba("#CFFAEA")
    for x in range(14, 34):
        px[x, 15] = rgba("#4AA892")
        px[x, 16] = rgba("#2C7A68")
    for x in range(72, 96):
        px[x, 13] = rgba("#4AA892")
        px[x, 14] = rgba("#2C7A68")
    # Distant misty ridge
    for x in range(w):
        ry = int(26 - 5 * math.sin(x * 0.06) - 2 * math.cos(x * 0.14))
        for y in range(ry, h):
            px[x, y] = rgba("#174D3C") if y == ry else rgba("#113A2D")
    # Foreground terraced left & right grassy hills with river valley
    for x in range(w):
        valley = math.exp(-((x - 54) / 16.0) ** 2) * 10
        fy = int(28 + valley + math.sin(x * 0.11 + 1.0) * 2.2)
        if abs(x - 54) < 13:
            for y in range(36, h):
                shimmer = ((x + y * 2) % 7 == 0)
                px[x, y] = rgba("#5EEAD4") if shimmer and y < 42 else rgba("#1A6B82") if y < 42 else rgba("#124E61")
        for y in range(min(fy, h), h):
            if abs(x - 54) < 10 and y >= 37:
                continue
            if y == fy:
                px[x, y] = rgba("#4ADE80") if (x % 3 != 0) else rgba("#34D36B")
            elif y <= fy + 2:
                px[x, y] = rgba("#1E7A46")
            elif y <= fy + 5:
                px[x, y] = rgba("#3B2B22") if (x + y) % 4 != 0 else rgba("#2E211A")
            else:
                px[x, y] = rgba("#183028")
    # Tiny crisp pixel spruce trees
    def pine(tx, ty):
        if ty < 10:
            return
        px[tx, ty] = rgba("#2E1D14")
        for row, span in ((1, 2), (2, 2), (3, 1), (4, 1), (5, 0)):
            for dx in range(-span, span + 1):
                if 2 <= tx + dx < w - 2 and 2 <= ty - row < h - 2:
                    px[tx + dx, ty - row] = rgba("#195E38") if dx <= 0 else rgba("#0F3D24")
    for tx, ty in [(12, 29), (20, 27), (29, 30), (78, 30), (87, 27), (96, 29)]:
        pine(tx, ty)
    # Subtle warm lantern dots on hillside
    for lx, ly in [(24, 30), (83, 30)]:
        px[lx, ly] = rgba("#FDE68A")
        px[lx, ly - 1] = rgba("#F59E0B")
    return _frame_banner(im, GRN_BORDER, GRN_HI)


def make_banner_blue(w=108, h=48):
    """Original celestial sky-ocean archipelago vista: sapphire sky, floating isles, moon, sea."""
    im = Image.new("RGBA", (w, h), INK)
    px = im.load()
    sky = [(0, rgba("#081633")), (12, rgba("#102B5E")), (24, rgba("#1D4E9E")), (33, rgba("#387CD6"))]
    for y in range(34):
        c = _step_grad(sky, y, steps=6)
        for x in range(w):
            px[x, y] = c
    # Stars & bright blocky moon
    for sx, sy in [(9, 6), (21, 10), (35, 5), (61, 8), (74, 5), (96, 8), (47, 7)]:
        px[sx, sy] = rgba("#E0F2FE")
    for y in range(6, 13):
        for x in range(84, 91):
            if (x in (84, 90)) and (y in (6, 12)):
                continue
            px[x, y] = rgba("#E0F2FE") if (x + y) % 5 != 0 else rgba("#BAE6FD")
    # Layered sunlit clouds
    def cloud(x0, y0, cw):
        for x in range(x0, x0 + cw):
            if 1 <= x < w - 1:
                px[x, y0] = rgba("#93C5FD")
                px[x, y0 + 1] = rgba("#60A5FA")
                if x0 + 2 <= x < x0 + cw - 2:
                    px[x, y0 - 1] = rgba("#DBEAFE")
    cloud(10, 21, 20)
    cloud(66, 23, 24)
    cloud(38, 16, 14)
    # Floating voxel sky-islands (left & right flanks so center icon stays clear)
    def isle(cx, cy, rw):
        for x in range(cx - rw, cx + rw + 1):
            if 1 <= x < w - 1:
                px[x, cy] = rgba("#38BDF8") if abs(x - cx) < rw - 1 else rgba("#1E40AF")
                px[x, cy + 1] = rgba("#2E4A70")
                depth = max(0, int((1 - abs(x - cx) / (rw + 0.5)) * 6))
                for dy in range(2, 2 + depth):
                    if cy + dy < h - 2:
                        px[x, cy + dy] = rgba("#1E2F4A") if (x + dy) % 2 == 0 else rgba("#152236")
        # tiny waterfall pixel ribbon
        for dy in range(1, 11):
            if cy + dy < 34:
                px[cx + 2, cy + dy] = rgba("#7DD3FC") if dy % 2 == 0 else rgba("#38BDF8")
    isle(22, 18, 9)
    isle(86, 19, 8)
    # Shimmering sapphire ocean
    sea = [(34, rgba("#1D5FA8")), (40, rgba("#14427A")), (48, rgba("#0B2447"))]
    for y in range(34, h):
        c = _step_grad(sea, y, steps=4)
        for x in range(w):
            px[x, y] = c
        if (y - 34) % 3 == 1:
            for x in range((y * 9) % 14, w, 14):
                for ox in range(4):
                    if x + ox < w:
                        px[x + ox, y] = rgba("#60A5FA") if y < 40 else rgba("#2563EB")
    # Moon reflection
    for y in range(35, h - 1, 2):
        for dx in range(-2, 3):
            if (y + dx) % 2 == 0:
                px[87 + dx, y] = rgba("#BAE6FD")
    return _frame_banner(im, BLU_BORDER, BLU_HI)


def make_banner_amber(w=108, h=48):
    """Original warm dusk mesa & twilight lantern fortress vista."""
    im = Image.new("RGBA", (w, h), INK)
    px = im.load()
    sky = [(0, rgba("#1A0D10")), (12, rgba("#3D1B14")), (22, rgba("#7A3219")), (31, rgba("#C96420")), (36, rgba("#F59E0B"))]
    for y in range(37):
        c = _step_grad(sky, y, steps=7)
        for x in range(w):
            px[x, y] = c
    # Setting blocky sun centered softly behind dusk haze
    for y in range(25, 36):
        for x in range(48, 60):
            if (x in (48, 59)) and (y == 25):
                continue
            px[x, y] = rgba("#FDE68A") if y > 29 else rgba("#FBBF24")
    # Warm dusk clouds
    for x in range(12, 32):
        px[x, 14] = rgba("#B45309")
        px[x, 15] = rgba("#78350F")
    for x in range(74, 96):
        px[x, 12] = rgba("#B45309")
        px[x, 13] = rgba("#78350F")
    # Distant stepped mesa cliffs (left & right)
    for x in range(w):
        if x < 34:
            my = 22 if x < 16 else 26 if x < 26 else 31
        elif x > 74:
            my = 22 if x > 92 else 26 if x > 82 else 31
        else:
            my = 35
        for y in range(my, h):
            band = (y - my) % 4
            px[x, y] = rgba("#5C2616") if band == 0 else rgba("#3B1810") if band < 3 else rgba("#24100D")
    # Silhouetted watchtower crenellations on left/right ledges
    def tower(tx, base_y):
        for y in range(base_y - 9, base_y):
            for x in range(tx - 3, tx + 4):
                px[x, y] = rgba("#1C0E0C")
        for x in (tx - 3, tx - 1, tx + 1, tx + 3):
            px[x, base_y - 10] = rgba("#2E1713")
        px[tx, base_y - 6] = rgba("#FDE68A")
        px[tx, base_y - 5] = rgba("#F59E0B")
    tower(12, 22)
    tower(96, 22)
    # Floating warm lantern embers
    for ex, ey in [(22, 19), (30, 24), (77, 23), (85, 18), (40, 29), (68, 28), (18, 10), (89, 9)]:
        px[ex, ey] = rgba("#FDE68A")
    # Foreground dark basalt courtyard line
    for y in range(38, h):
        for x in range(w):
            px[x, y] = rgba("#1F1210") if (x + y) % 5 != 0 else rgba("#2E1A14")
    return _frame_banner(im, AMB_BORDER, AMB_HI)


def make_banner_slate(w=108, h=48):
    """Original midnight obsidian peak & subtle aurora vista."""
    im = Image.new("RGBA", (w, h), INK)
    px = im.load()
    sky = [(0, rgba("#070B14")), (14, rgba("#0D1526")), (28, rgba("#16233D")), (38, rgba("#223456"))]
    for y in range(h):
        c = _step_grad(sky, min(y, 38), steps=6)
        for x in range(w):
            px[x, y] = c
    # Delicate dithered cool-slate aurora ribbon
    for x in range(w):
        ay = int(12 + math.sin(x * 0.055) * 4)
        for dy in range(5):
            if (x + dy) % 2 == 0 and 1 <= ay + dy < h - 1:
                px[x, ay + dy] = rgba("#38568A") if dy < 2 else rgba("#263D66")
    # Crisp stars & slender crescent moon
    for sx, sy in [(8, 6), (19, 8), (33, 5), (52, 7), (68, 6), (82, 9), (96, 6), (42, 11), (75, 12)]:
        px[sx, sy] = rgba("#CBD5E1")
    for (mx, my) in [(17, 13), (16, 14), (16, 15), (16, 16), (17, 17), (18, 17), (18, 13)]:
        px[mx, my] = rgba("#E2E8F0")
    # Layered jagged mountain peaks with snow caps
    for x in range(w):
        d1 = abs(x - 24)
        d2 = abs(x - 84)
        d3 = abs(x - 54)
        py = min(19 + int(d1 * 0.72), 18 + int(d2 * 0.68), 27 + int(d3 * 0.55), 37)
        for y in range(py, 39):
            if y - py <= 2 and py < 24:
                px[x, y] = rgba("#94A3B8") if (x + y) % 2 == 0 else rgba("#CBD5E1")
            elif y == py:
                px[x, y] = rgba("#33445E")
            else:
                px[x, y] = rgba("#111A2B") if x < 54 else rgba("#0E1624")
    # Calm midnight alpine lake
    for y in range(39, h):
        for x in range(w):
            px[x, y] = rgba("#0A101C") if (x + y * 3) % 9 != 0 else rgba("#1F2F4A")
    return _frame_banner(im, SLT_BORDER, SLT_HI)


def make_pack_icon(size=64):
    """Crisp original Obsidian Multi CelestiaEarth emblem (32x32 -> NEAREST)."""
    small = make_flat_box(32, 32, OBS_SOLID, OBS_BORDER, top_sheen=OBS_SHEEN, corner_cut=1, top_accent=BLU_MID)
    px = small.load()
    for y in range(7, 25):
        for x in range(7, 25):
            d = math.hypot(x - 15.5, y - 15.5)
            if 6.8 < d <= 7.8:
                px[x, y] = BLU_HI if x + y < 31 else BLU_BORDER
            elif d <= 6.8:
                px[x, y] = rgba("#1D4E9E")
                if (x - 13) ** 2 + (y - 14) ** 2 <= 6 or (x - 18) ** 2 + (y - 18) ** 2 <= 4.5 or (x == 18 and y == 12):
                    px[x, y] = GRN_HI if (x + y) % 3 != 0 else GRN_MID
                elif d < 4.5 and x < 14 and y < 14:
                    px[x, y] = BLU_HI
    # Tiny bright north star glint
    for sx, sy, col in [(15, 6, TEXT_BRIGHT), (16, 6, TEXT_BRIGHT), (15, 5, AMB_HI), (16, 5, AMB_HI)]:
        px[sx, sy] = col
    return small.resize((size, size), Image.Resampling.NEAREST)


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
sprites = {
    "sheet_obsidian":        make_flat_box(24, 24, OBS_BASE, OBS_BORDER, top_sheen=rgba("#162030", 160), corner_cut=1),
    "surface_dark":          make_flat_box(16, 16, OBS_SURFACE, OBS_BORDER_S, corner_cut=1),
    "card_slate":            make_flat_box(16, 16, OBS_CARD, SLT_BORDER, corner_cut=1),
    "card_green":            make_flat_box(16, 16, GRN_BG, GRN_BORDER, corner_cut=1),
    "card_blue":             make_flat_box(16, 16, BLU_BG, BLU_BORDER, corner_cut=1),
    "card_amber":            make_flat_box(16, 16, AMB_BG, AMB_BORDER, corner_cut=1),
    "card_hover_rim_slate":  make_hover_rim(16, 16, SLT_HI, inner_tint=rgba("#94A3B8", 48)),
    "card_hover_rim_green":  make_hover_rim(16, 16, GRN_HI, inner_tint=rgba("#4ADE80", 60)),
    "card_hover_rim_blue":   make_hover_rim(16, 16, BLU_HI, inner_tint=rgba("#60A5FA", 60)),
    "card_hover_rim_amber":  make_hover_rim(16, 16, AMB_HI, inner_tint=rgba("#F59E0B", 60)),
    "card_press_rim_slate":  make_pressed_rim(16, 16, TEXT_BRIGHT, rgba("#FFFFFF", 18)),
    "card_press_rim_green":  make_pressed_rim(16, 16, GRN_HI, rgba("#4ADE80", 24)),
    "card_press_rim_blue":   make_pressed_rim(16, 16, BLU_HI, rgba("#60A5FA", 24)),
    "card_press_rim_amber":  make_pressed_rim(16, 16, AMB_HI, rgba("#F59E0B", 24)),
    "bar_slate":             make_flat_box(16, 12, SLT_BAR, SLT_BAR_BD, corner_cut=1),
    "bar_green":             make_flat_box(16, 12, GRN_BAR, GRN_BAR_BD, corner_cut=1),
    "bar_blue":              make_flat_box(16, 12, BLU_BAR, BLU_BAR_BD, corner_cut=1),
    "bar_amber":             make_flat_box(16, 12, AMB_BAR, AMB_BAR_BD, corner_cut=1),
    "tab_idle":              make_flat_box(16, 12, rgba("#0F1622"), rgba("#1E2A3B"), corner_cut=1),
    "tab_hover":             make_flat_box(16, 12, rgba("#192538"), rgba("#4A6285"), corner_cut=1),
    "tab_active":            make_flat_box(16, 12, rgba("#1E2B40"), rgba("#4B6488"), top_accent=BLU_HI, corner_cut=1),
    "banner_green":          make_banner_green(108, 48),
    "banner_blue":           make_banner_blue(108, 48),
    "banner_amber":          make_banner_amber(108, 48),
    "banner_slate":          make_banner_slate(108, 48),
    "icon_disc":             make_icon_disc(28),
    # Flat Obsidian buttons & inputs (shared with Java RP widget/* overrides)
    "btn_default":           make_flat_box(24, 24, OBS_BTN, OBS_BORDER, top_sheen=OBS_SHEEN, corner_cut=1),
    "btn_hover":             make_flat_box(24, 24, OBS_BTN_HI, BLU_HI, top_sheen=rgba("#253957"), corner_cut=1),
    "btn_pressed":           make_flat_box(24, 24, OBS_BTN_DN, BLU_BORDER, corner_cut=1),
    "btn_disabled":          make_flat_box(24, 24, OBS_BTN_DIS, rgba("#17202E"), corner_cut=1),
    "btn_cta":               make_flat_box(24, 24, GRN_CTA, GRN_MID, top_sheen=rgba("#288A50"), corner_cut=1),
    "btn_cta_hover":         make_flat_box(24, 24, GRN_CTA_HI, GRN_HI, top_sheen=rgba("#34B368"), corner_cut=1),
    "text_field":            make_flat_box(24, 24, rgba("#080D15"), OBS_BORDER, corner_cut=1),
    "text_field_hi":         make_flat_box(24, 24, rgba("#0D1522"), BLU_MID, corner_cut=1),
    "icon_frame":            make_flat_box(20, 20, rgba("#0A1018"), OBS_BORDER_S, corner_cut=1),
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
                                    "color": [0.95, 0.96, 0.98],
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
                                                "(#title_text - '\u00A7b\u00A7c\u00A7e\u00A7p'"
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
                                    "color": [0.55, 0.61, 0.70],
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
                    "size": ["94%", "90%"],
                    "max_size": [412, 224],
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
                                "color": [0.36, 0.42, 0.51],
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


def _make_split_screen(tag, subtitle):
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
                    "size": ["94%", "90%"],
                    "max_size": [412, 224],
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
                                "color": [0.36, 0.42, 0.51],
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
                    "max_size": [276, 138],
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
            "name": "CelestiaUI - Obsidian Multi",
            "description": "Skin UI modern gelap terisolasi (server_form.json) untuk CelestiaEarth. Font asli Mojangles.",
            "uuid": "9c4b2e81-6a1f-4d73-8b52-3e90a1f7c412",
            "version": [2, 0, 0],
            "min_engine_version": [1, 21, 70],
        },
        "modules": [
            {
                "type": "resources",
                "uuid": "5f18d402-3c7b-49e5-a164-7d23b8e9053a",
                "version": [2, 0, 0],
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
                                "((#title_text - '\u00A7b\u00A7c\u00A7e\u00A7p'"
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
                                    "color": [0.88, 0.91, 0.96],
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
            "size": [122, 108],
            "controls": [
                {
                    "card_body": {
                        "type": "panel",
                        "size": [116, 102],
                        "anchor_from": "top_left",
                        "anchor_to": "top_left",
                        "offset": [3, 2],
                        "bindings": [
                            {"binding_type": "collection", "binding_collection_name": "form_buttons", "binding_name": "#form_button_text"},
                            {"binding_type": "view", "source_property_name": "((#form_button_text - '\u00A71\u00A79') = #form_button_text)", "target_property_name": "#visible"},
                        ],
                        "controls": (
                            _stacked_accent_images("card", ["100%", "100%"], layer=1)
                            + _stacked_accent_images("banner", [108, 48], layer=2, offset=[0, 4], anchor="top_middle", bilinear=False)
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
                                                    "color": [0.92, 0.94, 0.97],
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
                                        "color": [0.85, 0.90, 0.96],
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
                        "color": [0.85, 0.89, 0.95],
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
                        "color": [0.90, 0.93, 0.97],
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
                                                                "color": [0.91, 0.94, 0.97],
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
                                        "color": [0.95, 0.96, 0.98],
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
        # 4 isolated long_form layouts
        "celestia_long_form_root": {
            "type": "panel",
            "size": ["100%", "100%"],
            "controls": [
                {"grid_menu": _make_grid_screen("\u00A7b\u00A7c\u00A7e\u00A7m", "Pilih kartu untuk membuka fitur CelestiaEarth")},
                {"grid_map": _make_grid_screen("\u00A7b\u00A7c\u00A7e\u00A7w", "Peta web Squaremap, waypoint server, dan titik pribadi")},
                {"split_profile": _make_split_screen("\u00A7b\u00A7c\u00A7e\u00A7p", "Ringkasan informasi dan pintasan aksi CelestiaEarth")},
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
                        "max_size": [340, 214],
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
                        "$default_text_color": [0.97, 0.98, 0.99],
                        "$hover_text_color": [1.0, 1.0, 1.0],
                        "$pressed_text_color": [0.80, 0.86, 0.92],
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
    plain_tex = [
        "banner_green", "banner_blue", "banner_amber", "banner_slate",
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


def build_java_rp():
    out_path = os.path.join(DIST, "CelestiaUI-Java-RP.zip")
    pack_mcmeta = {
        "pack": {
            "pack_format": 75,
            "min_format": 75,
            "max_format": 75,
            "description": "CelestiaUI - Obsidian Multi (Font Teks Asli MC)",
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

    with zipfile.ZipFile(out_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        for arc in sorted(entries.keys()):
            zi = zipfile.ZipInfo(arc, date_time=(2026, 12, 18, 0, 0, 0))
            zi.compress_type = zipfile.ZIP_DEFLATED
            zf.writestr(zi, entries[arc])
    print(f"Wrote {out_path} ({os.path.getsize(out_path)} bytes, {len(entries)} entries, {len(providers)} UI sprite glyphs)")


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
        "external_title": {"text": "CelestiaEarth", "color": "#60A5FA", "bold": True},
        "title": {"text": "MENU CEPAT CELESTIA", "color": "#F1F5F9", "bold": True},
        "can_close_with_escape": True,
        "after_action": "close",
        "pause": False,
        "columns": 3,
        "body": [
            {
                "type": "minecraft:plain_message",
                "contents": {
                    "text": "Pilih menu CelestiaUI (bisa dibuka kapan saja dengan tombol G atau Pause Screen).",
                    "color": "#94A3B8",
                },
                "width": 456,
            }
        ],
        "inputs": [],
        "actions": [
            {"label": {"text": "Menu Cepat", "color": "#4ADE80", "bold": True}, "tooltip": {"text": "Buka /cmenu"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "cmenu"}},
            {"label": {"text": "Paspor Pemain", "color": "#60A5FA"}, "tooltip": {"text": "Buka /profile"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "profile"}},
            {"label": {"text": "Peta Dunia", "color": "#4ADE80", "bold": True}, "tooltip": {"text": "Buka /cmap (Squaremap & titik lokasi)"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "cmap"}},
            {"label": {"text": "Teleport & TPA", "color": "#60A5FA"}, "tooltip": {"text": "Buka /ctpa (hub teleportasi & TPA)"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "ctpa"}},
            {"label": {"text": "Panduan", "color": "#E6EDF7"}, "tooltip": {"text": "Buka /cguide (panduan bermain)"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "cguide"}},
            {"label": {"text": "Peringkat", "color": "#F59E0B"}, "tooltip": {"text": "Buka /ctop (papan peringkat)"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "ctop"}},
            {"label": {"text": "Daftar Rank", "color": "#F59E0B"}, "tooltip": {"text": "Buka /crank (rank & keuntungan)"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "crank"}},
            {"label": {"text": "Lapor / Bug", "color": "#E6EDF7"}, "tooltip": {"text": "Buka /creport (lapor pemain atau bug)"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "creport"}},
            {"label": {"text": "Pengaturan", "color": "#94A3B8"}, "tooltip": {"text": "Buka /csettings (koordinat, suara, privasi)"}, "width": 146, "action": {"type": "minecraft:run_command", "command": "csettings"}},
        ],
        "exit_action": {"label": {"text": "Tutup", "color": "#94A3B8"}, "width": 148},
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
    W, H = 1920, 1080
    canvas = draw_pixel_backdrop(W, H).filter(ImageFilter.GaussianBlur(radius=3))
    canvas = Image.alpha_composite(canvas, Image.new("RGBA", (W, H), rgba("#04070C", 130)))
    ov = Image.new("RGBA", (W, H), CLEAR)
    od = ImageDraw.Draw(ov)
    od.rectangle([0, 0, W, 74], fill=rgba("#080D15", 232))
    od.rectangle([0, 74, W, 76], fill=OBS_BORDER)
    od.rectangle([0, H - 54, W, H], fill=rgba("#080D15", 238))
    od.rectangle([0, H - 56, W, H - 54], fill=OBS_BORDER)
    canvas = Image.alpha_composite(canvas, ov)
    draw = ImageDraw.Draw(canvas)

    f_hero = load_font(28, bold=True)
    f_h2   = load_font(22, bold=True)
    f_tag  = load_font(12, bold=True)
    f_body = load_font(15, bold=False)
    f_bval = load_font(15, bold=True)
    f_sm   = load_font(12, bold=False)
    f_smb  = load_font(12, bold=True)
    f_xs   = load_font(11, bold=False)

    # Top bar
    canvas.alpha_composite(sprites["pack_icon"].resize((46, 46), Image.Resampling.NEAREST), (44, 14))
    stext(draw, (104, 28), "CELESTIAUI", f_hero, TEXT_BRIGHT)
    stext(draw, (342, 30), "OBSIDIAN MULTI  |  MODERN DARK", f_tag, BLU_HI)
    stext(draw, (104, 54), "Non-Inventory  |  Paper 1.21.11 + Floodgate  |  100% Aset Orisinal CelestiaEarth", f_sm, TEXT_MUTED)
    stext(draw, (W - 44, 28), "MOCKUP ILUSTRATIF V1.3", f_tag, AMB_HI, anchor="rm")
    stext(draw, (W - 44, 52), "Bukan screenshot asli  |  Font in-game: Mojangles / minecraft:default", f_xs, TEXT_MUTED, anchor="rm")

    # -----------------------------------------------------------------------
    # HERO (TOP): Bedrock /cmenu — Modern Dark 3-Column Card Grid
    # -----------------------------------------------------------------------
    hx, hy, hw, hh = 340, 114, 1240, 456
    stext(draw, (hx, hy - 18), "BEDROCK EDITION  |  /cmenu (ui/server_form.json  -  Kartu 3 Kolom + Tab Kanan Atas)", f_tag, GRN_HI)
    canvas.alpha_composite(scaled_ns("sheet_obsidian", hw, hh, 4, scale=2), (hx, hy))
    stext(draw, (hx + 30, hy + 30), "MENU CEPAT", f_h2, TEXT_BRIGHT)
    stext(draw, (hx + 30, hy + 56), "Pilih kartu untuk membuka fitur CelestiaEarth", f_sm, TEXT_MUTED)
    draw_pill_tabs(canvas, draw, hx + hw - 30, hy + 20, "menu", f_smb)

    # Clipped card viewport (shows 1 full tall row + top peek of row 2)
    vx, vy, vw, vh = hx + 30, hy + 82, hw - 68, 272
    vp = Image.new("RGBA", (vw, vh), CLEAR)
    vpd = ImageDraw.Draw(vp)
    cw, ch, gap = 376, 232, 20
    draw_obsidian_card(vp, vpd, 0, 4, cw, ch, "blue", "name_tag", "Profil Saya", "Paspor, stat, tim", f_bval, f_sm, f_smb)
    draw_obsidian_card(vp, vpd, cw + gap, 4, cw, ch, "green", "map_filled", "Peta Dunia", "Squaremap + titik", f_bval, f_sm, f_smb, hovered=True)
    draw_obsidian_card(vp, vpd, (cw + gap) * 2, 4, cw, ch, "amber", "compass_item", "Teleport Acak", "Eksplorasi cepat", f_bval, f_sm, f_smb)
    draw_obsidian_card(vp, vpd, 0, ch + 20, cw, ch, "slate", "diamond_sword", "Keahlian", "Level AuraSkills", f_bval, f_sm, f_smb)
    draw_obsidian_card(vp, vpd, cw + gap, ch + 20, cw, ch, "green", "emerald", "Toko Server", "Beli & jual item", f_bval, f_sm, f_smb)
    draw_obsidian_card(vp, vpd, (cw + gap) * 2, ch + 20, cw, ch, "blue", "ender_pearl", "Teleport", "Hub & TPA pemain", f_bval, f_sm, f_smb)
    canvas.alpha_composite(vp, (vx, vy))
    # Ultra-slim scrollbar
    canvas.alpha_composite(scaled_ns("scroll_track", 6, vh - 8, 1, scale=2), (vx + vw + 6, vy + 4))
    canvas.alpha_composite(scaled_ns("scroll_box", 6, 92, 1, scale=2), (vx + vw + 6, vy + 6))

    # Bottom horizontal info strip
    sx, sy, sw_, sh_ = hx + 30, hy + hh - 86, hw - 60, 50
    canvas.alpha_composite(scaled_ns("surface_dark", sw_, sh_, 3, scale=2), (sx, sy))
    stext(draw, (sx + 16, sy + 16), "CelestiaEarth", f_smb, BLU_HI)
    stext(draw, (sx + 16, sy + 35), "Halo, NusantaraID! Pilih kartu di atas (16 pintasan tersedia). Ketik /creport untuk lapor.", f_sm, TEXT_MUTED)
    stext(draw, (hx + hw // 2, hy + hh - 18), "Ketuk kartu untuk membuka   |   Tab kanan atas pindah menu   |   ESC tutup", f_xs, TEXT_DIM, anchor="mm")

    # -----------------------------------------------------------------------
    # BOTTOM-LEFT: Java 1.21.11 /profile (Honest Paper Dialog + Flat Obsidian)
    # -----------------------------------------------------------------------
    jx, jy, jw, jh = 52, 616, 892, 378
    stext(draw, (jx, jy - 18), "JAVA 1.21.11  |  /profile (Paper Dialog API + Flat Obsidian widget/button)", f_tag, BLU_HI)
    jq = Image.new("RGBA", (jw, jh), rgba("#070B12", 198))
    jd = ImageDraw.Draw(jq)
    jd.rectangle([0, 0, jw - 1, jh - 1], outline=OBS_BORDER, width=1)
    jd.rectangle([0, 44, jw, 45], fill=OBS_BORDER)
    jd.rectangle([0, jh - 56, jw, jh - 55], fill=OBS_BORDER)
    stext(jd, (jw // 2, 22), "PASPOR PEMAIN", f_bval, TEXT_BRIGHT, anchor="mm")
    # Clickable text nav-tab row
    nav_x = jw // 2
    stext(jd, (nav_x, 66), "Menu   |   [ PROFIL ]   |   Peta   |   Atur", f_smb, BLU_HI, anchor="mm")
    jq.alpha_composite(sprites["divider_line"].resize((420, 6), Image.Resampling.NEAREST), (nav_x - 210, 80))
    # Player head + stats
    jq.alpha_composite(make_player_head_art(42), (nav_x - 196, 102))
    stext(jd, (nav_x - 140, 114), "[NAKHODA] NusantaraID", f_bval, TEXT_BRIGHT)
    stext(jd, (nav_x - 140, 134), "Online  |  Waktu Main: 42j 18m", f_sm, GRN_HI)
    stext(jd, (nav_x, 166), "Saldo: $128k  |  Koin: 2,400  |  Tim: Majapahit  |  Klaim: 4,850", f_sm, TEXT_PRI, anchor="mm")
    stext(jd, (nav_x, 188), "Daya: 186  |  Kerja: Miner, Farmer  |  Vote: 64  |  K/D: 12/4", f_sm, TEXT_MUTED, anchor="mm")
    jq.alpha_composite(sprites["divider_line"].resize((420, 6), Image.Resampling.NEAREST), (nav_x - 210, 206))
    # 3x2 flat obsidian buttons
    jbtns = [
        ("Keahlian", TEXT_PRI, False), ("Pekerjaan", TEXT_PRI, False), ("Misi", TEXT_PRI, False),
        ("Tas", TEXT_BRIGHT, True), ("Tim", BLU_HI, False), ("Peta Dunia", GRN_HI, False),
    ]
    bw_, bh_, gx_, gy_ = 248, 34, 14, 10
    bx0, by0 = (jw - (3 * bw_ + 2 * gx_)) // 2, 224
    for i, (lbl, col, hov) in enumerate(jbtns):
        c, r = i % 3, i // 3
        bx, by = bx0 + c * (bw_ + gx_), by0 + r * (bh_ + gy_)
        jq.alpha_composite(scaled_ns("btn_hover" if hov else "btn_default", bw_, bh_, 4, scale=2), (bx, by))
        stext(jd, (bx + bw_ // 2, by + bh_ // 2), lbl, f_smb, col, anchor="mm")
    # Footer exit button
    jq.alpha_composite(scaled_ns("btn_default", 220, 34, 4, scale=2), ((jw - 220) // 2, jh - 45))
    stext(jd, (jw // 2, jh - 28), "Tutup", f_smb, TEXT_MUTED, anchor="mm")
    canvas.alpha_composite(jq, (jx, jy))

    # -----------------------------------------------------------------------
    # BOTTOM-RIGHT: Bedrock /profile — Obsidian Split Dashboard
    # -----------------------------------------------------------------------
    px_, py_, pw_, ph_ = 976, 616, 892, 378
    stext(draw, (px_, py_ - 18), "BEDROCK EDITION  |  /profile (Split Dashboard  -  Teks + Aksi Beraksen)", f_tag, AMB_HI)
    canvas.alpha_composite(scaled_ns("sheet_obsidian", pw_, ph_, 4, scale=2), (px_, py_))
    stext(draw, (px_ + 24, py_ + 24), "PASPOR PEMAIN", f_bval, TEXT_BRIGHT)
    stext(draw, (px_ + 24, py_ + 44), "Ringkasan info + pintasan aksi", f_xs, TEXT_MUTED)
    draw_pill_tabs(canvas, draw, px_ + pw_ - 24, py_ + 16, "profile", f_smb)

    lx_, ly_, lw_, lh_ = px_ + 24, py_ + 68, 466, 272
    canvas.alpha_composite(scaled_ns("surface_dark", lw_, lh_, 3, scale=2), (lx_, ly_))
    lines = [
        ("[NAKHODA] NusantaraID", TEXT_BRIGHT, f_bval),
        ("Online  |  Waktu Main: 42j 18m", GRN_HI, f_sm),
        ("EKONOMI + WILAYAH", BLU_HI, f_tag),
        ("Saldo: $128,400   |   Koin: 2,400", TEXT_PRI, f_sm),
        ("Tim: Majapahit    |   Klaim: 4,850", TEXT_MUTED, f_sm),
        ("PROGRES", AMB_HI, f_tag),
        ("Daya Keahlian: 186", TEXT_PRI, f_sm),
        ("Pekerjaan: Miner, Farmer", TEXT_MUTED, f_sm),
        ("Total Vote: 64    |   K/D: 12 / 4", TEXT_MUTED, f_sm),
    ]
    cy = ly_ + 22
    for txt, col, fnt in lines:
        stext(draw, (lx_ + 18, cy), txt, fnt, col)
        cy += 27 if fnt is f_bval else 24

    rx_, ry_, rw_ = lx_ + lw_ + 16, ly_, pw_ - 48 - lw_ - 16
    rows = [
        ("Keahlian", "diamond_sword", "slate", False),
        ("Pekerjaan", "diamond_pickaxe", "slate", False),
        ("Misi Aktif", "book_writable", "blue", True),
        ("Tas Tambahan", "bundle_brown", "slate", False),
        ("Kelola Tim", "icon_multiplayer", "blue", False),
        ("Peta Dunia", "map_filled", "green", False),
    ]
    for i, (lbl, icn, acc, hov) in enumerate(rows):
        yy = ry_ + i * 44
        canvas.alpha_composite(scaled_ns(f"card_{acc}", rw_, 38, 3, scale=2), (rx_, yy))
        ic = load_preview_icon(icn, 24)
        if ic:
            canvas.alpha_composite(ic, (rx_ + 12, yy + 7))
        stext(draw, (rx_ + 46, yy + 19), lbl, f_smb, TEXT_BRIGHT if hov else TEXT_PRI)
        if hov:
            canvas.alpha_composite(scaled_ns(f"card_hover_rim_{acc}", rw_, 38, 3, scale=2), (rx_, yy))
    stext(draw, (px_ + pw_ // 2, py_ + ph_ - 16), "Ketuk aksi di kanan   |   Tab kanan atas pindah menu   |   ESC tutup", f_xs, TEXT_DIM, anchor="mm")

    # Footer swatches + Java bitmap icon strip
    swatches = [
        ("#0B1018", "Obsidian"), ("#222E40", "Border"),
        ("#34D36B", "Emerald"), ("#3B82F6", "Sky Blue"),
        ("#D9822B", "Amber"), ("#E6EDF7", "Text"),
    ]
    fx_, fy_ = 44, H - 36
    for hc, nm in swatches:
        draw.rectangle([fx_, fy_, fx_ + 18, fy_ + 18], fill=rgba(hc), outline=OBS_BORDER_H, width=1)
        stext(draw, (fx_ + 26, fy_ + 9), nm, f_xs, TEXT_MUTED)
        fx_ += 156

    ix = W - 44 - 14 * 22 - 196
    stext(draw, (ix, fy_ + 9), "IKON BITMAP JAVA:", f_xs, TEXT_DIM)
    ix += 172
    for k in sorted(java_icons.keys()):
        if k == "e80f_divider":
            continue
        canvas.alpha_composite(java_icons[k].resize((18, 18), Image.Resampling.NEAREST), (ix, fy_))
        ix += 22

    out_path = os.path.join(REPO, "celestiaui-preview.png")
    canvas.convert("RGB").save(out_path, format="PNG", optimize=True)
    print(f"Wrote {out_path} ({os.path.getsize(out_path)} bytes, {W}x{H})")


if __name__ == "__main__":
    build_bedrock_mcpack()
    build_java_rp()
    build_java_quick_actions_dp()
    if "--packs-only" not in sys.argv:
        build_preview()
