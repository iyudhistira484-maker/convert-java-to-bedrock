#!/usr/bin/env python3
"""
Builds CelestiaUI v2 — "Deep Jade & Cedar Atlas" (Paket Maksimal, Landscape):
  - dist/CelestiaUI-Bedrock.mcpack  (isolated ui/server_form.json, 3 menu tags, 2-pane landscape,
                                     sub-headers, 3 ribbon badges, custom cedar scrollbar, ornate 9-slice)
  - dist/CelestiaUI-Java-RP.zip     (MC 1.21.11 format 75, ornate widget/* + atlas sprites +
                                     assets/celestiaearth/font/ui.json sprite-only icons U+E801..U+E80F)
  - celestiaui-preview.png          (1920x1080 illustrative landscape showcase using exact v2 sprites)

100% original, zero LocoUI charcoal/amber/pills.
In-game text stays strictly on the native Minecraft font (minecraft:default / Mojangles).
"""
import io
import json
import math
import os
import sys
import zipfile
from PIL import Image, ImageDraw, ImageFont

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIST = os.path.join(REPO, "dist")
os.makedirs(DIST, exist_ok=True)

def rgba(h, a=255):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)

CLEAR       = (0, 0, 0, 0)
INK         = rgba("#071310")   # Abyss pine-ink outline
JADE_DEEP   = rgba("#0E241E")   # Primary panel body
JADE_WEAVE  = rgba("#112B24")   # Subtle inner panel texture
JADE_SLATE  = rgba("#15332A")   # Recessed card / button surface
JADE_GRID   = rgba("#1C4237")   # Faint cartography gridlines
JADE_HI     = rgba("#295C4C")   # Jade top/left highlight bevel
JADE_HI2    = rgba("#357360")   # Inner crisp sheen
JADE_DARK   = rgba("#091814")   # Recessed deep shadow
JADE_BTN_DN = rgba("#0C1E19")   # Pressed button face

CEDAR_MID   = rgba("#6B3F2E")   # Rich cedar wood frame
CEDAR_HI    = rgba("#8F5741")   # Cedar top/left highlight
CEDAR_GLINT = rgba("#A86B52")   # Fine wood highlight grain
CEDAR_SHAD  = rgba("#47281C")   # Cedar bottom/right shadow
CEDAR_DARK  = rgba("#2C170F")   # Deep wood groove

CREAM       = rgba("#F3ECDC")   # Warm cream / linen parchment primary text & highlight
LINEN_MID   = rgba("#E1D5BC")   # Ribbon body fill
LINEN_SHAD  = rgba("#CFC0A0")   # Ribbon lower shade
BRASS       = rgba("#C9BC9C")   # Sage-brass trim / brackets / secondary
BRASS_SHAD  = rgba("#8F8467")   # Brass shadow
BRASS_DARK  = rgba("#5C533E")   # Brass recessed edge

MINT        = rgba("#6CE5C7")   # Bright mint-aqua accent / jewel / hover
MINT_HI     = rgba("#A3F5E0")   # Bright mint glint
MINT_MID    = rgba("#216353")   # Hover button face
MINT_SHAD   = rgba("#123D32")   # Hover button bottom lip

EMERALD     = rgba("#48C76E")   # Verdant meadow emerald CTA
EMERALD_HI  = rgba("#84EB9F")   # CTA top highlight
EMERALD_MID = rgba("#339E54")   # CTA mid face
EMERALD_SH  = rgba("#1F6B36")   # CTA bottom lip
EMERALD_DK  = rgba("#113D1E")   # CTA outline

SAGE        = rgba("#90BFB1")   # Soft sea-sage muted labels
ROSE        = rgba("#C75B66")   # Close hover / muted alert
ROSE_HI     = rgba("#E8929B")
ROSE_SH     = rgba("#7A3038")
GOLD_ICON   = rgba("#E8C86B")   # Tiny sprite-only coin/star tint (not UI theme!)
GOLD_SHAD   = rgba("#9E7E32")
TEAL_SEA    = rgba("#237885")   # Tiny globe ocean sprite


# ---------------------------------------------------------------------------
# Ornate pixel-art 9-slice & sprite builders
# ---------------------------------------------------------------------------
def make_atlas_panel(size=40):
    """40x40 ornate 2-tier Deep Jade & Cedar frame (border=12, tileable 16x16 center).
    Features staggered cedar wood grain, thin brass-linen inlay rail, 4 multi-layered
    corner compass clasps with mint-aqua jewel studs, and subtle inner weave."""
    img = Image.new("RGBA", (size, size), CLEAR)
    px = img.load()
    w = h = size
    for y in range(h):
        for x in range(w):
            dx = min(x, w - 1 - x)
            dy = min(y, h - 1 - y)
            if dx + dy <= 1:
                continue  # 2px chamfered corner
            if dx == 0 or dy == 0 or dx + dy == 2:
                px[x, y] = INK
                continue
            d = min(dx, dy)
            top_left = (y < h - 1 - x)
            if d == 1:
                px[x, y] = CEDAR_HI if (x == 1 and y < h - 2) or (y == 1 and x < w - 2) else CEDAR_SHAD
                if x == w - 2 or y == h - 2:
                    px[x, y] = CEDAR_SHAD
            elif d in (2, 3, 4):
                # Rich cedar wood rail with crisp repeatable pixel grain
                px[x, y] = CEDAR_MID
                along = x if dy < dx else y
                if d == 2 and (y == 2 or x == 2):
                    if along % 8 in (1, 2):
                        px[x, y] = CEDAR_GLINT
                    elif along % 4 == 0:
                        px[x, y] = CEDAR_HI
                elif d == 3:
                    if along % 8 == 5:
                        px[x, y] = CEDAR_SHAD
                    elif along % 8 == 2 and top_left:
                        px[x, y] = CEDAR_HI
                elif d == 4:
                    px[x, y] = CEDAR_SHAD
                    if along % 8 == 0:
                        px[x, y] = CEDAR_DARK
                if x in (w - 3, w - 4) or y in (h - 3, h - 4):
                    if along % 8 == 3:
                        px[x, y] = CEDAR_DARK
            elif d == 5:
                px[x, y] = CEDAR_DARK
            elif d == 6:
                # Thin embossed sage-brass inlay rail
                if (x == 6 and y < h - 6) or (y == 6 and x < w - 6):
                    px[x, y] = BRASS
                else:
                    px[x, y] = BRASS_SHAD
                if x == w - 7 or y == h - 7:
                    px[x, y] = BRASS_SHAD
            elif d == 7:
                px[x, y] = INK
            elif d == 8:
                # Inner deep jade double bevel
                px[x, y] = JADE_HI if (x == 8 or y == 8) else JADE_DARK
                if x == w - 9 or y == h - 9:
                    px[x, y] = JADE_DARK
            elif d == 9:
                px[x, y] = JADE_SLATE if (x == 9 or y == 9) else JADE_DARK
                if x == w - 10 or y == h - 10:
                    px[x, y] = JADE_DARK
            else:
                # Subtle repeatable diamond weave in center jade panel
                px[x, y] = JADE_WEAVE if ((x + y) % 8 == 0 or (x - y) % 8 == 0) and (x % 2 == 0) else JADE_DEEP

    # Mid-edge tiny brass seam ticks on border center (x=19..20, y=19..20)
    for mx in (w // 2 - 1, w // 2):
        px[mx, 3] = BRASS_SHAD
        px[mx, h - 4] = BRASS_DARK
        px[3, mx] = BRASS_SHAD
        px[w - 4, mx] = BRASS_DARK

    # 4 ornate corner compass clasps (strictly inside 12x12 corner slice!)
    clasp = [
        # Outer L-plate
        (2, 1, CREAM), (3, 1, CREAM), (4, 1, BRASS), (5, 1, BRASS), (6, 1, BRASS), (7, 1, BRASS), (8, 1, BRASS_SHAD), (9, 1, BRASS_DARK),
        (1, 2, CREAM), (2, 2, BRASS), (3, 2, CREAM), (4, 2, BRASS), (5, 2, BRASS), (6, 2, BRASS_SHAD), (7, 2, BRASS_DARK),
        (1, 3, CREAM), (2, 3, BRASS), (3, 3, BRASS_DARK), (4, 3, MINT), (5, 3, BRASS_SHAD),
        (1, 4, BRASS), (2, 4, BRASS), (3, 4, MINT), (4, 4, MINT_HI), (5, 4, BRASS_DARK), (6, 4, CEDAR_DARK),
        (1, 5, BRASS), (2, 5, BRASS_SHAD), (3, 5, BRASS_SHAD), (4, 5, BRASS_DARK), (5, 5, INK),
        (1, 6, BRASS), (2, 6, BRASS_SHAD),
        (1, 7, BRASS), (2, 7, BRASS_DARK),
        (1, 8, BRASS_SHAD),
        (1, 9, BRASS_DARK),
        # Inner brass corner fillet & mint jewel glint
        (6, 6, CREAM), (7, 6, BRASS), (6, 7, BRASS),
        (9, 9, MINT), (10, 9, JADE_HI2), (9, 10, JADE_HI2), (10, 10, JADE_HI),
    ]
    for bx, by, col in clasp:
        for sx, sy in ((bx, by), (w - 1 - bx, by), (bx, h - 1 - by), (w - 1 - bx, h - 1 - by)):
            c = col
            if sx > w // 2 and sy > h // 2:
                if col == CREAM:
                    c = BRASS
                elif col == BRASS:
                    c = BRASS_SHAD
                elif col == MINT_HI:
                    c = MINT
            px[sx, sy] = c
    return img


def make_recess_grid(size=32):
    """32x32 sunken cartography-grid card (border=5, tileable 22x22 center with faint meridian crosshairs)."""
    img = Image.new("RGBA", (size, size), CLEAR)
    px = img.load()
    w = h = size
    for y in range(h):
        for x in range(w):
            dx = min(x, w - 1 - x)
            dy = min(y, h - 1 - y)
            if dx + dy == 0:
                continue  # 1px chamfer
            if dx == 0 or dy == 0 or dx + dy == 1:
                px[x, y] = INK
                continue
            if y == 1 or x == 1:
                px[x, y] = JADE_DARK
            elif y == 2 or x == 2:
                px[x, y] = rgba("#0D211B")
            elif y == h - 2 or x == w - 2:
                px[x, y] = JADE_HI
            elif y == h - 3 or x == w - 3:
                px[x, y] = rgba("#1D4539")
            else:
                # Subtle cartography grid lines + tiny crosshair intersections
                gx = (x - 5) % 11
                gy = (y - 5) % 11
                if gx == 0 and gy == 0:
                    px[x, y] = rgba("#265748")
                elif (gx == 0 and gy % 2 == 0) or (gy == 0 and gx % 2 == 0):
                    px[x, y] = JADE_GRID
                else:
                    px[x, y] = JADE_SLATE
    # Tiny inner brass corner pins
    for cx, cy in ((3, 3), (w - 4, 3), (3, h - 4), (w - 4, h - 4)):
        px[cx, cy] = BRASS_DARK
    return img


def make_bevel_button(size=24, bg=JADE_SLATE, hi=JADE_HI, hi2=JADE_HI2, lo=JADE_DARK, rim=INK, rivet=BRASS, sunken=False):
    """24x24 chunky 3D beveled pixel button (border=5) with 3px bottom lip & brass rivets."""
    img = Image.new("RGBA", (size, size), CLEAR)
    px = img.load()
    w = h = size
    for y in range(h):
        for x in range(w):
            dx = min(x, w - 1 - x)
            dy = min(y, h - 1 - y)
            if dx + dy == 0:
                continue
            if dx == 0 or dy == 0 or dx + dy == 1:
                px[x, y] = rim
                continue
            if not sunken:
                if y >= h - 3:
                    px[x, y] = lo
                elif x == w - 2:
                    px[x, y] = lo
                elif y == 1:
                    px[x, y] = hi2 if x % 3 != 0 else hi
                elif y == 2 or x == 1:
                    px[x, y] = hi
                else:
                    px[x, y] = bg
            else:
                if y <= 2 or x == 1:
                    px[x, y] = lo
                elif y == h - 2 or x == w - 2:
                    px[x, y] = hi
                else:
                    px[x, y] = bg
    # Crisp 2x2 subtle rivets inside left/right 5px border
    if rivet is not None:
        ry = h // 2 - (0 if not sunken else -1)
        px[3, ry - 1] = rivet
        px[3, ry] = BRASS_DARK
        px[w - 4, ry - 1] = rivet
        px[w - 4, ry] = BRASS_DARK
    return img


def make_sub_header(w=24, h=12, accent=MINT):
    """24x12 beveled dark-jade sub-header plate (border=[6, 3, 6, 3]) with crisp cedar-brass rim."""
    img = Image.new("RGBA", (w, h), CLEAR)
    px = img.load()
    for y in range(h):
        for x in range(w):
            dx = min(x, w - 1 - x)
            dy = min(y, h - 1 - y)
            if dx + dy == 0:
                continue
            if dx == 0 or dy == 0 or dx + dy == 1:
                px[x, y] = INK
            elif y == 1:
                px[x, y] = JADE_HI2
            elif y == h - 2:
                px[x, y] = CEDAR_MID
            elif x == 1:
                px[x, y] = CEDAR_HI
            elif x == w - 2:
                px[x, y] = CEDAR_MID
            else:
                px[x, y] = rgba("#0C201A")
    cy = h // 2
    px[3, cy - 1] = accent; px[3, cy] = BRASS
    px[w - 4, cy - 1] = accent; px[w - 4, cy] = BRASS
    return img


def make_ribbon(w=32, h=18, stitch=CEDAR_MID, stitch_hi=CEDAR_HI):
    """32x18 layered swallowtail cream-parchment ribbon (border=[9, 5, 9, 5]) with folded cedar tails."""
    img = Image.new("RGBA", (w, h), CLEAR)
    px = img.load()
    for y in range(h):
        for x in range(w):
            dx = min(x, w - 1 - x)
            # Folded recessed swallowtail (dx 0..4, shifted down 2px)
            if dx <= 4:
                if y < 2 or y >= h:
                    continue
                if dx == 0 and (y in (2, 3, h - 2, h - 1) or y in (h // 2, h // 2 + 1)):
                    continue
                if dx == 1 and y in (h // 2, h // 2 + 1):
                    px[x, y] = INK
                    continue
                if y == 2 or y == h - 1 or dx == 0 or (dx == 1 and y in (2, 3, h - 2)):
                    px[x, y] = INK
                elif y == 3:
                    px[x, y] = CEDAR_HI
                elif y == h - 2:
                    px[x, y] = CEDAR_DARK
                else:
                    px[x, y] = CEDAR_SHAD if dx >= 3 else CEDAR_MID
                continue
            # Main raised parchment banner (dx >= 5, y 0..h-3)
            if y > h - 3:
                if y == h - 2 and dx >= 5:
                    px[x, y] = rgba("#071310", 130)  # soft shadow beneath banner
                continue
            if y == 0 or y == h - 3 or dx == 5:
                px[x, y] = INK
            elif y == 1:
                px[x, y] = CREAM
            elif y == h - 4:
                px[x, y] = BRASS_SHAD
            elif y == 2:
                px[x, y] = stitch_hi if (x % 2 == 0) else stitch
            elif y == h - 5:
                px[x, y] = stitch if (x % 2 == 0) else stitch_hi
            elif dx == 6:
                px[x, y] = stitch_hi
            else:
                px[x, y] = LINEN_SHAD if y >= h - 7 else (CREAM if y == 3 else LINEN_MID)
    # Embossed diamond studs on inside ends (inside 9px left/right border)
    cy = (h - 3) // 2
    for sx in (7, w - 8):
        px[sx, cy] = INK
        px[sx, cy - 1] = CREAM
        px[sx, cy + 1] = BRASS_SHAD
    return img


def make_badge(kind="atlas"):
    """13x13 high-contrast pixel badge drawn on the light cream ribbon."""
    img = Image.new("RGBA", (13, 13), CLEAR)
    px = img.load()
    c = 6
    if kind == "passport":
        # Emerald crest shield
        for y in range(1, 12):
            for x in range(2, 11):
                if y >= 8 and abs(x - c) > (11 - y):
                    continue
                if y == 1 or abs(x - c) == 4 and y < 8 or (y >= 8 and abs(x - c) == (11 - y)) or (x == c and y == 11):
                    px[x, y] = INK
                elif y == 2 or x == 3:
                    px[x, y] = EMERALD_HI
                elif y >= 9 or x == 9:
                    px[x, y] = EMERALD_SH
                else:
                    px[x, y] = EMERALD_MID
        px[c, 5] = CREAM; px[c, 6] = MINT_HI; px[c - 1, 6] = CREAM; px[c + 1, 6] = CREAM; px[c, 7] = CREAM
    elif kind == "globe":
        # Miniature Earth globe with cedar/ink ring
        for y in range(1, 12):
            for x in range(1, 12):
                d = math.hypot(x - c, y - c)
                if 4.3 < d <= 5.4:
                    px[x, y] = INK
                elif 3.6 < d <= 4.3:
                    px[x, y] = CEDAR_HI if x + y < 12 else CEDAR_SHAD
                elif d <= 3.6:
                    px[x, y] = TEAL_SEA
                    if (x - 5) ** 2 + (y - 5) ** 2 <= 2.5 or (x - 8) ** 2 + (y - 7) ** 2 <= 2.2 or (x == 7 and y == 4):
                        px[x, y] = EMERALD if (x + y) % 2 == 0 else EMERALD_MID
                    elif x <= 5 and y <= 4:
                        px[x, y] = MINT
    elif kind == "quill":
        # Crisp 13x13 brass gear / settings seal on cream ribbon
        for y in range(1, 12):
            for x in range(1, 12):
                d = math.hypot(x - c, y - c)
                tooth = (abs(x - c) <= 1 or abs(y - c) <= 1 or abs(abs(x - c) - abs(y - c)) == 0)
                if d <= 1.3:
                    px[x, y] = MINT
                elif d <= 2.3:
                    px[x, y] = INK
                elif d <= 3.7:
                    px[x, y] = CEDAR_HI if x + y < 12 else CEDAR_SHAD
                elif d <= 4.9 and tooth:
                    px[x, y] = INK if d > 4.2 else BRASS_DARK
                elif d <= 4.3:
                    px[x, y] = INK
        px[c, c - 1] = MINT_HI
    else:
        # 4-point cedar & mint compass rose
        for d in range(-5, 6):
            px[c + d, c] = INK if abs(d) == 5 else (CEDAR_SHAD if abs(d) >= 3 else CEDAR_HI)
            px[c, c + d] = INK if abs(d) == 5 else (CEDAR_SHAD if abs(d) >= 3 else CEDAR_HI)
        for dx in (-1, 1):
            for dy in (-1, 1):
                px[c + dx, c + dy] = INK
                px[c + dx * 2, c + dy * 2] = CEDAR_MID
                px[c + dx, c + dy * 2] = BRASS_DARK
                px[c + dx * 2, c + dy] = BRASS_DARK
        px[c, c] = MINT; px[c, c - 1] = MINT_HI
    return img


def make_close_button(state="default"):
    """14x14 crisp symmetric pixel close button (cedar default, rose hover)."""
    if state == "hover":
        img = make_bevel_button(14, bg=ROSE_SH, hi=ROSE_HI, hi2=ROSE_HI, lo=INK, rim=INK, rivet=None)
        xc = CREAM
    elif state == "pressed":
        img = make_bevel_button(14, bg=CEDAR_DARK, hi=CEDAR_HI, hi2=CEDAR_HI, lo=INK, rim=INK, rivet=None, sunken=True)
        xc = BRASS
    else:
        img = make_bevel_button(14, bg=CEDAR_MID, hi=CEDAR_HI, hi2=CEDAR_GLINT, lo=CEDAR_DARK, rim=INK, rivet=None)
        xc = CREAM
    px = img.load()
    off = 1 if state == "pressed" else 0
    for i in range(4, 9):
        j = 12 - i
        px[i, i + off] = xc
        px[i + 1, i + off] = xc
        px[j, i + off] = xc
        px[j + 1, i + off] = xc
    return img


def make_divider_h(w=120, h=7):
    """120x7 ornate dotted meridian divider with center ◇ brass-mint diamond."""
    img = Image.new("RGBA", (w, h), CLEAR)
    px = img.load()
    cy, cx = h // 2, w // 2
    for x in range(3, w - 3):
        if abs(x - cx) <= 6:
            continue
        if x % 3 != 0:
            px[x, cy] = BRASS if abs(x - cx) < 34 else BRASS_SHAD
    # End caps
    for ex in (2, w - 3):
        px[ex, cy] = CREAM
        px[ex, cy - 1] = BRASS_SHAD
        px[ex, cy + 1] = BRASS_SHAD
    # Flanking tiny pips
    px[cx - 5, cy] = CREAM
    px[cx + 5, cy] = CREAM
    # Center ◇ diamond
    for dy in range(-3, 4):
        dx = 3 - abs(dy)
        px[cx - dx, cy + dy] = INK if abs(dy) == 3 or dx == 3 else BRASS
        px[cx + dx, cy + dy] = INK if abs(dy) == 3 or dx == 3 else BRASS
        for ix in range(-dx + 1, dx):
            px[cx + ix, cy + dy] = CREAM if abs(ix) + abs(dy) <= 1 else BRASS
    px[cx, cy] = MINT
    return img


def make_divider_v(w=7, h=120):
    return make_divider_h(h, w).rotate(90, expand=True)


def make_scroll_track():
    img = Image.new("RGBA", (6, 12), CLEAR)
    px = img.load()
    for y in range(12):
        for x in range(6):
            if x in (0, 5) or y in (0, 11):
                px[x, y] = INK
            elif x == 1:
                px[x, y] = JADE_DARK
            elif x == 4:
                px[x, y] = JADE_HI
            else:
                px[x, y] = rgba("#0A1A15")
    return img


def make_scroll_box():
    img = Image.new("RGBA", (6, 12), CLEAR)
    px = img.load()
    for y in range(12):
        for x in range(6):
            if x in (0, 5) or y in (0, 11):
                px[x, y] = INK
            elif y == 1 or x == 1:
                px[x, y] = CEDAR_GLINT if y == 1 else CEDAR_HI
            elif y == 10 or x == 4:
                px[x, y] = CEDAR_DARK
            else:
                px[x, y] = CEDAR_MID
    px[2, 5] = CREAM; px[3, 5] = BRASS
    px[2, 6] = BRASS_SHAD; px[3, 6] = BRASS_DARK
    return img


def make_pack_icon(size=64):
    """64x64 crisp Deep Jade & Cedar Earth-Atlas pack emblem."""
    small = render_nineslice(make_atlas_panel(40), 32, 32, 12)
    px = small.load()
    for y in range(8, 25):
        for x in range(8, 25):
            d = math.hypot(x - 15.5, y - 15.5)
            if 6.3 < d <= 7.3:
                px[x, y] = BRASS if x + y < 31 else BRASS_SHAD
            elif d <= 6.3:
                px[x, y] = TEAL_SEA
                if (x - 13) ** 2 + (y - 14) ** 2 <= 6 or (x - 18) ** 2 + (y - 18) ** 2 <= 4.5 or (x == 17 and y == 12):
                    px[x, y] = EMERALD if (x + y) % 3 != 0 else EMERALD_MID
                elif d < 4.5 and x < 14 and y < 14:
                    px[x, y] = rgba("#3CA6B0")
    for sx, sy, col in [(15, 7, CREAM), (16, 7, CREAM), (15, 6, MINT_HI), (16, 6, MINT_HI),
                        (14, 7, MINT), (17, 7, MINT), (15, 8, MINT), (16, 8, MINT)]:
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
        "k": INK, "c": CREAM, "b": BRASS, "d": BRASS_SHAD,
        "m": MINT, "M": MINT_HI, "e": EMERALD, "E": EMERALD_HI, "s": EMERALD_SH,
        "w": CEDAR_MID, "W": CEDAR_HI, "g": GOLD_ICON, "G": GOLD_SHAD,
        "t": TEAL_SEA, "r": ROSE_HI, "R": ROSE,
    }
    return {
        "e801_star": draw_glyph([
            "....k....",
            "...kMk...",
            "..kMcmk..",
            ".kMcccmk.",
            "kMccMccmk",
            ".kmcccmk.",
            "..kmcmk..",
            "...kmk...",
            "....k....",
        ], P),
        "e802_coin": draw_glyph([
            "..kkkkk..",
            ".kggcggk.",
            "kgcgggGgk",
            "kgggcgGgk",
            "kgggcgGgk",
            "kgggcgGgk",
            "kgggGGGgk",
            ".kGGGGGk.",
            "..kkkkk..",
        ], P),
        "e803_gem": draw_glyph([
            "..kkkkk..",
            ".kMMcMMk.",
            "kMmmmmmmk",
            "kMmcmmmmk",
            ".kmttmmk.",
            "..ktttk..",
            "...ktk...",
            "....k....",
            ".........",
        ], P),
        "e804_shield": draw_glyph([
            ".kkkkkkk.",
            "kEEeeeeek",
            "kEeccceek",
            "kEecMceek",
            "kEeccceek",
            ".keeeesk.",
            "..keesk..",
            "...ksk...",
            "....k....",
        ], P),
        "e805_flag": draw_glyph([
            ".kk......",
            ".kWkkkkk.",
            ".kWccbbbk",
            ".kWcbmbbk",
            ".kWbbdddk",
            ".kWkkkkk.",
            ".kw......",
            ".kw......",
            "kwwk.....",
        ], P),
        "e806_sword": draw_glyph([
            "......kkk",
            ".....kMMk",
            "....kMcmk",
            "...kMcmk.",
            ".kkMcmk..",
            ".kbbmk...",
            "..kWk....",
            ".kWkk....",
            ".kk......",
        ], P),
        "e807_pick": draw_glyph([
            "..kkkkk..",
            ".kMccMMk.",
            "kMkkWkkMk",
            "kk..W..kk",
            "....w....",
            "...kwk...",
            "...kwk...",
            "...kwk...",
            "....k....",
        ], P),
        "e808_vote": draw_glyph([
            "....k....",
            "...kck...",
            "kkkcgckkk",
            "kcgggggGk",
            ".kggggGk.",
            "..kggGk..",
            ".kgk.kGk.",
            ".kk...kk.",
            ".........",
        ], P),
        "e809_kd": draw_glyph([
            "..kkkkk..",
            ".kccccck.",
            "kcckckcck",
            "kcckckcck",
            "kccccccbk",
            ".kcbkbck.",
            "..kckck..",
            "..kkkkk..",
            ".........",
        ], P),
        "e80a_compass": draw_glyph([
            "..kkkkk..",
            ".kbbMbbk.",
            "kbmMRmmbk",
            "kbmRRmmbk",
            "kbmmccmbk",
            "kbmmccmbk",
            "kbmmmmbbk",
            ".kdddddk.",
            "..kkkkk..",
        ], P),
        "e80b_globe": draw_glyph([
            "..kkkkk..",
            ".kttEEtk.",
            "ktEEEtttk",
            "ktEEtteek",
            "ktttteesk",
            "ktteeessk",
            "ktttesstk",
            ".ktttttk.",
            "..kkkkk..",
        ], P),
        "e80c_leaf": draw_glyph([
            "....kkkk.",
            "...kEEEek",
            "..kEEceek",
            ".kEEceesk",
            ".kEceessk",
            ".kceessk.",
            "kWssssk..",
            "kk.kkk...",
            ".........",
        ], P),
        "e80d_pin": draw_glyph([
            "..kkkkk..",
            ".krRRRrk.",
            "krRccRRrk",
            "krRccRRrk",
            ".krRRRrk.",
            "..krRrk..",
            "...krk...",
            "....k....",
            ".........",
        ], P),
        "e80e_book": draw_glyph([
            ".kkkkkkk.",
            "kWWWWWcwk",
            "kWcccccwk",
            "kWbbbbbwk",
            "kWcccccwk",
            "kWbbbbbwk",
            "kWcccccwk",
            "kwwwwwwwk",
            ".kkkkkkk.",
        ], P),
        "e80f_divider": make_divider_h(160, 7),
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
# Generate all sprites
# ---------------------------------------------------------------------------
sprites = {
    "panel_atlas":       make_atlas_panel(40),
    "panel_recess":      make_recess_grid(32),
    "ribbon_profile":    make_ribbon(32, 18, stitch=EMERALD_MID, stitch_hi=EMERALD),
    "ribbon_menu":       make_ribbon(32, 18, stitch=CEDAR_MID, stitch_hi=CEDAR_HI),
    "ribbon_map":        make_ribbon(32, 18, stitch=TEAL_SEA, stitch_hi=MINT),
    "ribbon_form":       make_ribbon(32, 18, stitch=BRASS_SHAD, stitch_hi=MINT),
    "badge_passport":    make_badge("passport"),
    "badge_atlas":       make_badge("atlas"),
    "badge_globe":       make_badge("globe"),
    "badge_quill":       make_badge("quill"),
    "sub_header_jade":   make_sub_header(24, 12, accent=MINT),
    "sub_header_emerald": make_sub_header(24, 12, accent=EMERALD),
    "sub_header_cedar":  make_sub_header(24, 12, accent=BRASS),
    "btn_default":       make_bevel_button(24, bg=JADE_SLATE, hi=JADE_HI, hi2=JADE_HI2, lo=JADE_DARK, rim=INK, rivet=BRASS),
    "btn_hover":         make_bevel_button(24, bg=MINT_MID, hi=MINT, hi2=MINT_HI, lo=MINT_SHAD, rim=INK, rivet=CREAM),
    "btn_pressed":       make_bevel_button(24, bg=JADE_BTN_DN, hi=JADE_HI, hi2=JADE_HI, lo=INK, rim=INK, rivet=BRASS_SHAD, sunken=True),
    "btn_disabled":      make_bevel_button(24, bg=rgba("#14211D"), hi=rgba("#20332D"), hi2=rgba("#20332D"), lo=rgba("#0A120F"), rim=INK, rivet=None),
    "btn_cta":           make_bevel_button(24, bg=EMERALD_MID, hi=EMERALD, hi2=EMERALD_HI, lo=EMERALD_SH, rim=EMERALD_DK, rivet=CREAM),
    "btn_cta_hover":     make_bevel_button(24, bg=EMERALD, hi=EMERALD_HI, hi2=CREAM, lo=EMERALD_MID, rim=EMERALD_DK, rivet=CREAM),
    "text_field":        make_bevel_button(24, bg=rgba("#0A1B16"), hi=JADE_HI, hi2=JADE_HI, lo=INK, rim=BRASS_SHAD, rivet=None, sunken=True),
    "text_field_hi":     make_bevel_button(24, bg=rgba("#0E261F"), hi=MINT, hi2=MINT_HI, lo=INK, rim=MINT, rivet=None, sunken=True),
    "icon_frame":        make_bevel_button(22, bg=JADE_DEEP, hi=CEDAR_HI, hi2=BRASS, lo=CEDAR_DARK, rim=INK, rivet=None, sunken=True),
    "btn_close_default": make_close_button("default"),
    "btn_close_hover":   make_close_button("hover"),
    "btn_close_pressed": make_close_button("pressed"),
    "divider_meridian":  make_divider_h(120, 7),
    "divider_meridian_v": make_divider_v(7, 120),
    "scroll_track":      make_scroll_track(),
    "scroll_box":        make_scroll_box(),
    "dim_backdrop":      Image.new("RGBA", (2, 2), INK),
    "pack_icon":         make_pack_icon(64),
}
java_icons = make_java_ui_icons()


# ---------------------------------------------------------------------------
# 1. Build dist/CelestiaUI-Bedrock.mcpack
# ---------------------------------------------------------------------------
def build_bedrock_mcpack():
    out_path = os.path.join(DIST, "CelestiaUI-Bedrock.mcpack")
    manifest = {
        "format_version": 2,
        "header": {
            "name": "CelestiaUI - Deep Jade & Cedar Atlas",
            "description": "Skin JSON UI non-inventory landscape 2-halaman terisolasi untuk CelestiaUI (Deep Jade & Cedar Atlas, font bawaan Mojangles).",
            "uuid": "9c4b2e81-6a1f-4d73-8b52-3e90a1f7c412",
            "version": [1, 1, 1],
            "min_engine_version": [1, 21, 70]
        },
        "modules": [
            {
                "description": "Addon ui/server_form.json CelestiaUI tanpa bentrok pack utama",
                "type": "resources",
                "uuid": "5f18d402-3c7b-49e5-a164-7d23b8e9053a",
                "version": [1, 1, 1]
            }
        ]
    }

    TAG_PROFILE = "\u00A7b\u00A7c\u00A7e\u00A7p"
    TAG_MENU    = "\u00A7b\u00A7c\u00A7e\u00A7m"
    TAG_MAP     = "\u00A7b\u00A7c\u00A7e\u00A7w"
    TAG_FORM    = "\u00A7b\u00A7c\u00A7e\u00A7f"
    TAG_CONFIRM = "\u00A7b\u00A7c\u00A7e\u00A7k"

    def make_form_template(tag, max_w, max_h, ribbon_w, ribbon_tex, badge_tex, sub_tex, left_pct, left_hdr, right_hdr, min_w=292, min_h=174, size_pct=None):
        if size_pct is None:
            size_pct = ["86%", "80%"]
        return {
            "type": "panel",
            "size": ["100%", "100%"],
            "layer": 12,
            "bindings": [
                {
                    "binding_type": "view",
                    "source_control_name": "celestia_long_form_root",
                    "source_property_name": f"(not ((#title_text - '{tag}') = #title_text))",
                    "target_property_name": "#visible"
                }
            ],
            "controls": [
                {
                    "dim_backdrop": {
                        "type": "image",
                        "texture": "textures/celestiaui/dim_backdrop",
                        "alpha": 0.50,
                        "size": ["100%", "100%"],
                        "layer": 1
                    }
                },
                {
                    "atlas_frame": {
                        "type": "image",
                        "texture": "textures/celestiaui/panel_atlas",
                        "size": size_pct,
                        "max_size": [max_w, max_h],
                        "min_size": [min_w, min_h],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [
                            {
                                "header_ribbon": {
                                    "type": "image",
                                    "texture": f"textures/celestiaui/{ribbon_tex}",
                                    "size": [ribbon_w, 24],
                                    "offset": [0, -10],
                                    "anchor_from": "top_middle",
                                    "anchor_to": "top_middle",
                                    "layer": 6,
                                    "controls": [
                                        {
                                            "badge_left": {
                                                "type": "image",
                                                "texture": f"textures/celestiaui/{badge_tex}",
                                                "size": [12, 12],
                                                "offset": [13, -1],
                                                "anchor_from": "left_middle",
                                                "anchor_to": "left_middle",
                                                "bilinear": False,
                                                "layer": 7
                                            }
                                        },
                                        {
                                            "badge_right": {
                                                "type": "image",
                                                "texture": f"textures/celestiaui/{badge_tex}",
                                                "size": [12, 12],
                                                "offset": [-13, -1],
                                                "anchor_from": "right_middle",
                                                "anchor_to": "right_middle",
                                                "bilinear": False,
                                                "layer": 7
                                            }
                                        },
                                        {
                                            "title_label": {
                                                "type": "label",
                                                "text": "#celestia_clean_title",
                                                "color": [0.027, 0.075, 0.063],
                                                "shadow": False,
                                                "size": ["100% - 54px", "default"],
                                                "text_alignment": "center",
                                                "anchor_from": "center",
                                                "anchor_to": "center",
                                                "offset": [0, -2],
                                                "layer": 8,
                                                "bindings": [
                                                    {"binding_name": "#title_text"},
                                                    {
                                                        "binding_type": "view",
                                                        "source_property_name": f"(#title_text - '{tag}')",
                                                        "target_property_name": "#celestia_clean_title"
                                                    }
                                                ]
                                            }
                                        }
                                    ]
                                }
                            },
                            {
                                "close_btn@common_buttons.light_text_button": {
                                    "size": [15, 15],
                                    "offset": [-12, 11],
                                    "anchor_from": "top_right",
                                    "anchor_to": "top_right",
                                    "layer": 8,
                                    "$pressed_button_name": "button.menu_exit",
                                    "$button_text": "",
                                    "$border_visible": False,
                                    "$default_button_texture": "textures/celestiaui/btn_close_default",
                                    "$hover_button_texture": "textures/celestiaui/btn_close_hover",
                                    "$pressed_button_texture": "textures/celestiaui/btn_close_pressed"
                                }
                            },
                            {
                                "inner_spread": {
                                    "type": "stack_panel",
                                    "orientation": "horizontal",
                                    "size": ["100% - 32px", "100% - 45px"],
                                    "offset": [0, 29],
                                    "anchor_from": "top_middle",
                                    "anchor_to": "top_middle",
                                    "layer": 4,
                                    "controls": [
                                        {
                                            "left_page": {
                                                "type": "stack_panel",
                                                "orientation": "vertical",
                                                "size": [left_pct, "100%"],
                                                "bindings": [
                                                    {"binding_name": "#form_text"},
                                                    {
                                                        "binding_type": "view",
                                                        "source_property_name": "(not (#form_text = ''))",
                                                        "target_property_name": "#visible"
                                                    }
                                                ],
                                                "controls": [
                                                    {
                                                        "left_hdr_bar": {
                                                            "type": "image",
                                                            "texture": f"textures/celestiaui/{sub_tex}",
                                                            "size": ["100%", 14],
                                                            "controls": [
                                                                {
                                                                    "lbl": {
                                                                        "type": "label",
                                                                        "text": left_hdr,
                                                                        "color": [0.788, 0.737, 0.612],
                                                                        "font_scale_factor": 0.78,
                                                                        "shadow": True,
                                                                        "anchor_from": "center",
                                                                        "anchor_to": "center"
                                                                    }
                                                                }
                                                            ]
                                                        }
                                                    },
                                                    {"hdr_gap_l": {"type": "panel", "size": ["100%", 3]}},
                                                    {
                                                        "left_card_wrap": {
                                                            "type": "panel",
                                                            "size": ["100%", "fill"],
                                                            "controls": [
                                                                {
                                                                    "left_card": {
                                                                        "type": "image",
                                                                        "texture": "textures/celestiaui/panel_recess",
                                                                        "size": ["100%", "100%"],
                                                                        "controls": [
                                                                            {
                                                                                "left_scroll@common.scrolling_panel": {
                                                                                    "size": ["100% - 10px", "100% - 10px"],
                                                                                    "anchor_from": "center",
                                                                                    "anchor_to": "center",
                                                                                    "$show_background": False,
                                                                                    "$scrolling_content": "server_form.celestia_left_text_content",
                                                                                    "$scroll_size": [5, "100% - 2px"],
                                                                                    "$scrolling_pane_size": ["100% - 7px", "100%"],
                                                                                    "$scrolling_pane_offset": [1, 0],
                                                                                    "$scroll_bar_right_padding_size": [0, 0],
                                                                                    "$scroll_track_image_control": "server_form.celestia_scroll_track",
                                                                                    "$scroll_box_mouse_image_control": "server_form.celestia_scroll_box",
                                                                                    "$scroll_box_touch_image_control": "server_form.celestia_scroll_box"
                                                                                }
                                                                            }
                                                                        ]
                                                                    }
                                                                }
                                                            ]
                                                        }
                                                    }
                                                ]
                                            }
                                        },
                                        {
                                            "spine_wrap": {
                                                "type": "panel",
                                                "size": [14, "100%"],
                                                "bindings": [
                                                    {"binding_name": "#form_text"},
                                                    {
                                                        "binding_type": "view",
                                                        "source_property_name": "(not (#form_text = ''))",
                                                        "target_property_name": "#visible"
                                                    }
                                                ],
                                                "controls": [
                                                    {
                                                        "meridian_v": {
                                                            "type": "image",
                                                            "texture": "textures/celestiaui/divider_meridian_v",
                                                            "size": [7, "100% - 8px"],
                                                            "anchor_from": "center",
                                                            "anchor_to": "center"
                                                        }
                                                    }
                                                ]
                                            }
                                        },
                                        {
                                            "right_page": {
                                                "type": "stack_panel",
                                                "orientation": "vertical",
                                                "size": ["fill", "100%"],
                                                "controls": [
                                                    {
                                                        "right_hdr_bar": {
                                                            "type": "image",
                                                            "texture": f"textures/celestiaui/{sub_tex}",
                                                            "size": ["100%", 14],
                                                            "controls": [
                                                                {
                                                                    "lbl": {
                                                                        "type": "label",
                                                                        "text": right_hdr,
                                                                        "color": [0.788, 0.737, 0.612],
                                                                        "font_scale_factor": 0.78,
                                                                        "shadow": True,
                                                                        "anchor_from": "center",
                                                                        "anchor_to": "center"
                                                                    }
                                                                }
                                                            ]
                                                        }
                                                    },
                                                    {"hdr_gap_r": {"type": "panel", "size": ["100%", 3]}},
                                                    {
                                                        "right_scroll_wrap": {
                                                            "type": "panel",
                                                            "size": ["100%", "fill"],
                                                            "controls": [
                                                                {
                                                                    "right_scroll@common.scrolling_panel": {
                                                                        "size": ["100%", "100%"],
                                                                        "anchor_from": "top_left",
                                                                        "anchor_to": "top_left",
                                                                        "$show_background": False,
                                                                        "$scrolling_content": "server_form.celestia_right_buttons_content",
                                                                        "$scroll_size": [5, "100% - 2px"],
                                                                        "$scrolling_pane_size": ["100% - 7px", "100%"],
                                                                        "$scrolling_pane_offset": [1, 0],
                                                                        "$scroll_bar_right_padding_size": [0, 0],
                                                                        "$scroll_track_image_control": "server_form.celestia_scroll_track",
                                                                        "$scroll_box_mouse_image_control": "server_form.celestia_scroll_box",
                                                                        "$scroll_box_touch_image_control": "server_form.celestia_scroll_box"
                                                                    }
                                                                }
                                                            ]
                                                        }
                                                    }
                                                ]
                                            }
                                        }
                                    ]
                                }
                            }
                        ]
                    }
                }
            ]
        }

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
                                        "custom_form": "@server_form.celestia_custom_form_root"
                                    }
                                }
                            }
                        }
                    ]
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
                            "source_property_name": f"((#title_text - '{TAG_PROFILE}' - '{TAG_MENU}' - '{TAG_MAP}' - '{TAG_CONFIRM}') = #title_text)",
                            "target_property_name": "#visible"
                        }
                    ]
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
                            "source_property_name": f"((#title_text - '{TAG_FORM}') = #title_text)",
                            "target_property_name": "#visible"
                        }
                    ]
                }
            ]
        },
        "celestia_long_form_root": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": [{"binding_name": "#title_text"}],
            "controls": [
                {"profile_screen@server_form.celestia_profile_form": {}},
                {"menu_screen@server_form.celestia_menu_form": {}},
                {"map_screen@server_form.celestia_map_form": {}},
                {"confirm_screen@server_form.celestia_confirm_form": {}}
            ]
        },
        "celestia_profile_form": make_form_template(
            TAG_PROFILE, 404, 212, 186, "ribbon_profile", "badge_passport", "sub_header_emerald",
            "52%", "IDENTITAS & STATISTIK", "AKSI CEPAT"
        ),
        "celestia_menu_form": make_form_template(
            TAG_MENU, 396, 208, 186, "ribbon_menu", "badge_atlas", "sub_header_cedar",
            "46%", "RINGKASAN", "PINTASAN"
        ),
        "celestia_map_form": make_form_template(
            TAG_MAP, 400, 210, 186, "ribbon_map", "badge_globe", "sub_header_jade",
            "48%", "LOKASI & PETA", "NAVIGASI"
        ),
        "celestia_confirm_form": make_form_template(
            TAG_CONFIRM, 312, 138, 182, "ribbon_profile", "badge_passport", "sub_header_emerald",
            "56%", "KONFIRMASI", "PILIHAN", min_w=252, min_h=122, size_pct=["76%", "56%"]
        ),
        "celestia_custom_form_root": {
            "type": "panel",
            "size": ["100%", "100%"],
            "layer": 12,
            "bindings": [
                {"binding_name": "#title_text"},
                {
                    "binding_type": "view",
                    "source_property_name": f"(not ((#title_text - '{TAG_FORM}') = #title_text))",
                    "target_property_name": "#visible"
                }
            ],
            "controls": [
                {
                    "dim_backdrop": {
                        "type": "image",
                        "texture": "textures/celestiaui/dim_backdrop",
                        "alpha": 0.50,
                        "size": ["100%", "100%"],
                        "layer": 1
                    }
                },
                {
                    "atlas_frame": {
                        "type": "image",
                        "texture": "textures/celestiaui/panel_atlas",
                        "size": ["82%", "82%"],
                        "max_size": [340, 214],
                        "min_size": [264, 168],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [
                            {
                                "header_ribbon": {
                                    "type": "image",
                                    "texture": "textures/celestiaui/ribbon_form",
                                    "size": [190, 24],
                                    "offset": [0, -10],
                                    "anchor_from": "top_middle",
                                    "anchor_to": "top_middle",
                                    "layer": 6,
                                    "controls": [
                                        {
                                            "badge_left": {
                                                "type": "image",
                                                "texture": "textures/celestiaui/badge_quill",
                                                "size": [12, 12],
                                                "offset": [13, -1],
                                                "anchor_from": "left_middle",
                                                "anchor_to": "left_middle",
                                                "bilinear": False,
                                                "layer": 7
                                            }
                                        },
                                        {
                                            "badge_right": {
                                                "type": "image",
                                                "texture": "textures/celestiaui/badge_quill",
                                                "size": [12, 12],
                                                "offset": [-13, -1],
                                                "anchor_from": "right_middle",
                                                "anchor_to": "right_middle",
                                                "bilinear": False,
                                                "layer": 7
                                            }
                                        },
                                        {
                                            "title_label": {
                                                "type": "label",
                                                "text": "#celestia_clean_title",
                                                "color": [0.027, 0.075, 0.063],
                                                "shadow": False,
                                                "size": ["100% - 54px", "default"],
                                                "text_alignment": "center",
                                                "anchor_from": "center",
                                                "anchor_to": "center",
                                                "offset": [0, -2],
                                                "layer": 8,
                                                "bindings": [
                                                    {"binding_name": "#title_text"},
                                                    {
                                                        "binding_type": "view",
                                                        "source_property_name": f"(#title_text - '{TAG_FORM}')",
                                                        "target_property_name": "#celestia_clean_title"
                                                    }
                                                ]
                                            }
                                        }
                                    ]
                                }
                            },
                            {
                                "close_btn@common_buttons.light_text_button": {
                                    "size": [15, 15],
                                    "offset": [-12, 11],
                                    "anchor_from": "top_right",
                                    "anchor_to": "top_right",
                                    "layer": 8,
                                    "$pressed_button_name": "button.menu_exit",
                                    "$button_text": "",
                                    "$border_visible": False,
                                    "$default_button_texture": "textures/celestiaui/btn_close_default",
                                    "$hover_button_texture": "textures/celestiaui/btn_close_hover",
                                    "$pressed_button_texture": "textures/celestiaui/btn_close_pressed"
                                }
                            },
                            {
                                "form_inner": {
                                    "type": "stack_panel",
                                    "orientation": "vertical",
                                    "size": ["100% - 32px", "100% - 45px"],
                                    "offset": [0, 29],
                                    "anchor_from": "top_middle",
                                    "anchor_to": "top_middle",
                                    "layer": 4,
                                    "controls": [
                                        {
                                            "form_hdr": {
                                                "type": "image",
                                                "texture": "textures/celestiaui/sub_header_jade",
                                                "size": ["100%", 14],
                                                "controls": [
                                                    {
                                                        "lbl": {
                                                            "type": "label",
                                                            "text": "FORMULIR & PENGATURAN",
                                                            "color": [0.788, 0.737, 0.612],
                                                            "font_scale_factor": 0.78,
                                                            "shadow": True,
                                                            "anchor_from": "center",
                                                            "anchor_to": "center"
                                                        }
                                                    }
                                                ]
                                            }
                                        },
                                        {"hdr_gap": {"type": "panel", "size": ["100%", 3]}},
                                        {
                                            "form_card_wrap": {
                                                "type": "panel",
                                                "size": ["100%", "fill"],
                                                "controls": [
                                                    {
                                                        "form_card": {
                                                            "type": "image",
                                                            "texture": "textures/celestiaui/panel_recess",
                                                            "size": ["100%", "100%"],
                                                            "controls": [
                                                                {
                                                                    "form_scroll@common.scrolling_panel": {
                                                                        "size": ["100% - 12px", "100% - 10px"],
                                                                        "anchor_from": "center",
                                                                        "anchor_to": "center",
                                                                        "$show_background": False,
                                                                        "$scrolling_content": "server_form.celestia_custom_form_content",
                                                                        "$scroll_size": [5, "100% - 2px"],
                                                                        "$scrolling_pane_size": ["100% - 8px", "100%"],
                                                                        "$scrolling_pane_offset": [1, 0],
                                                                        "$scroll_bar_right_padding_size": [0, 0],
                                                                        "$scroll_track_image_control": "server_form.celestia_scroll_track",
                                                                        "$scroll_box_mouse_image_control": "server_form.celestia_scroll_box",
                                                                        "$scroll_box_touch_image_control": "server_form.celestia_scroll_box"
                                                                    }
                                                                }
                                                            ]
                                                        }
                                                    }
                                                ]
                                            }
                                        }
                                    ]
                                }
                            }
                        ]
                    }
                }
            ]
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
                        "size": ["100%", 26],
                        "$button_text": "#submit_text",
                        "$button_text_binding_type": "global",
                        "$button_binding_condition": "once",
                        "$border_visible": False,
                        "$default_button_texture": "textures/celestiaui/btn_cta",
                        "$hover_button_texture": "textures/celestiaui/btn_cta_hover",
                        "$pressed_button_texture": "textures/celestiaui/btn_pressed",
                        "$default_text_color": [0.953, 0.925, 0.863],
                        "$hover_text_color": [1.0, 1.0, 1.0],
                        "$pressed_text_color": [0.788, 0.737, 0.612],
                        "bindings": [
                            {
                                "binding_name": "#submit_button_visible",
                                "binding_name_override": "#visible"
                            }
                        ]
                    }
                },
                {"bottom_pad": {"type": "panel", "size": ["100%", 4]}}
            ]
        },
        "celestia_scroll_track": {
            "type": "image",
            "texture": "textures/celestiaui/scroll_track",
            "size": ["100%", "100%"],
            "layer": 2
        },
        "celestia_scroll_box": {
            "type": "image",
            "texture": "textures/celestiaui/scroll_box",
            "size": ["100%", "100%"],
            "layer": 4
        },
        "celestia_left_text_content": {
            "type": "panel",
            "size": ["100%", "100%c"],
            "controls": [
                {
                    "body_label": {
                        "type": "label",
                        "text": "#form_text",
                        "color": [0.953, 0.925, 0.863],
                        "size": ["100% - 4px", "default"],
                        "offset": [2, 2],
                        "anchor_from": "top_left",
                        "anchor_to": "top_left",
                        "bindings": [{"binding_name": "#form_text"}]
                    }
                }
            ]
        },
        "celestia_right_buttons_content": {
            "type": "stack_panel",
            "orientation": "vertical",
            "size": ["100%", "100%c"],
            "factory": {
                "name": "buttons",
                "control_ids": {
                    "button": "@server_form.celestia_button_row",
                    "label": "@server_form.dynamic_label",
                    "header": "@server_form.dynamic_header",
                    "divider": "@settings_common.option_group_section_divider"
                }
            },
            "collection_name": "form_buttons",
            "bindings": [
                {
                    "binding_name": "#form_button_contents",
                    "binding_name_override": "#collection_length"
                }
            ]
        },
        "celestia_button_row": {
            "type": "panel",
            "size": ["100%", 27],
            "controls": [
                {
                    "row_stack": {
                        "type": "stack_panel",
                        "orientation": "horizontal",
                        "size": ["100%", 24],
                        "anchor_from": "top_left",
                        "anchor_to": "top_left",
                        "controls": [
                            {
                                "icon_slot_wrap": {
                                    "type": "panel",
                                    "size": [27, 24],
                                    "bindings": [
                                        {
                                            "binding_type": "view",
                                            "source_control_name": "btn_icon",
                                            "resolve_sibling_scope": True,
                                            "source_property_name": "(not (#texture = ''))",
                                            "target_property_name": "#visible"
                                        }
                                    ],
                                    "controls": [
                                        {
                                            "icon_bg": {
                                                "type": "image",
                                                "texture": "textures/celestiaui/icon_frame",
                                                "size": [24, 24],
                                                "anchor_from": "left_middle",
                                                "anchor_to": "left_middle",
                                                "layer": 2
                                            }
                                        },
                                        {
                                            "btn_icon": {
                                                "type": "image",
                                                "size": [16, 16],
                                                "offset": [4, 0],
                                                "anchor_from": "left_middle",
                                                "anchor_to": "left_middle",
                                                "layer": 4,
                                                "bilinear": False,
                                                "bindings": [
                                                    {
                                                        "binding_name": "#form_button_texture",
                                                        "binding_name_override": "#texture",
                                                        "binding_type": "collection",
                                                        "binding_collection_name": "form_buttons"
                                                    },
                                                    {
                                                        "binding_name": "#form_button_texture_file_system",
                                                        "binding_name_override": "#texture_file_system",
                                                        "binding_type": "collection",
                                                        "binding_collection_name": "form_buttons"
                                                    },
                                                    {
                                                        "binding_type": "view",
                                                        "source_property_name": "(not ((#texture = '') or (#texture = 'loading')))",
                                                        "target_property_name": "#visible"
                                                    }
                                                ]
                                            }
                                        }
                                    ]
                                }
                            },
                            {
                                "action_btn@common_buttons.light_text_button": {
                                    "size": ["fill", 24],
                                    "$pressed_button_name": "button.form_button_click",
                                    "$button_text": "#form_button_text",
                                    "$button_text_binding_type": "collection",
                                    "$button_text_grid_collection_name": "form_buttons",
                                    "$button_text_max_size": ["100% - 14px", 18],
                                    "$border_visible": False,
                                    "$default_button_texture": "textures/celestiaui/btn_default",
                                    "$hover_button_texture": "textures/celestiaui/btn_hover",
                                    "$pressed_button_texture": "textures/celestiaui/btn_pressed",
                                    "$default_text_color": [0.953, 0.925, 0.863],
                                    "$hover_text_color": [1.0, 1.0, 1.0],
                                    "$pressed_text_color": [0.788, 0.737, 0.612],
                                    "bindings": [
                                        {
                                            "binding_type": "collection_details",
                                            "binding_collection_name": "form_buttons"
                                        }
                                    ]
                                }
                            }
                        ]
                    }
                }
            ]
        }
    }

    nineslices = {
        "panel_atlas":        {"nineslice_size": 12, "base_size": [40, 40]},
        "panel_recess":       {"nineslice_size": 5,  "base_size": [32, 32]},
        "ribbon_profile":     {"nineslice_size": [9, 5, 9, 5], "base_size": [32, 18]},
        "ribbon_menu":        {"nineslice_size": [9, 5, 9, 5], "base_size": [32, 18]},
        "ribbon_map":         {"nineslice_size": [9, 5, 9, 5], "base_size": [32, 18]},
        "ribbon_form":        {"nineslice_size": [9, 5, 9, 5], "base_size": [32, 18]},
        "sub_header_jade":    {"nineslice_size": [6, 3, 6, 3], "base_size": [24, 12]},
        "sub_header_emerald": {"nineslice_size": [6, 3, 6, 3], "base_size": [24, 12]},
        "sub_header_cedar":   {"nineslice_size": [6, 3, 6, 3], "base_size": [24, 12]},
        "btn_default":        {"nineslice_size": 5,  "base_size": [24, 24]},
        "btn_hover":          {"nineslice_size": 5,  "base_size": [24, 24]},
        "btn_pressed":        {"nineslice_size": 5,  "base_size": [24, 24]},
        "btn_cta":            {"nineslice_size": 5,  "base_size": [24, 24]},
        "btn_cta_hover":      {"nineslice_size": 5,  "base_size": [24, 24]},
        "icon_frame":         {"nineslice_size": 4,  "base_size": [22, 22]},
        "scroll_track":       {"nineslice_size": 2,  "base_size": [6, 12]},
        "scroll_box":         {"nineslice_size": 2,  "base_size": [6, 12]},
    }
    plain_tex = [
        "badge_passport", "badge_atlas", "badge_globe", "badge_quill",
        "btn_close_default", "btn_close_hover", "btn_close_pressed",
        "divider_meridian", "divider_meridian_v", "dim_backdrop"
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
    print(f"Wrote {out_path} ({os.path.getsize(out_path)} bytes, {len(entries)} entries)")


# ---------------------------------------------------------------------------
# 2. Build dist/CelestiaUI-Java-RP.zip (format 75 + sprite-only font/ui.json)
# ---------------------------------------------------------------------------
def java_ns(w, h, border, stretch_inner=True):
    return {
        "gui": {
            "scaling": {
                "type": "nine_slice",
                "width": w,
                "height": h,
                "border": border,
                "stretch_inner": stretch_inner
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
            "description": "CelestiaUI - Deep Jade & Cedar Atlas (Font Teks Asli MC)"
        }
    }

    # Sprite-only bitmap font provider (U+E801..U+E80F, free gap, NO letters/text!)
    providers = []
    icon_order = sorted(java_icons.keys())
    entries = {
        "pack.mcmeta": json_bytes(pack_mcmeta),
        "pack.png": png_bytes(sprites["pack_icon"]),
        # Widget overrides (absent from CelestiaEarth-Java-Nautical-v12-CoOwner.zip)
        "assets/minecraft/textures/gui/sprites/widget/button.png": png_bytes(sprites["btn_default"]),
        "assets/minecraft/textures/gui/sprites/widget/button.png.mcmeta": json_bytes(java_ns(24, 24, 5)),
        "assets/minecraft/textures/gui/sprites/widget/button_highlighted.png": png_bytes(sprites["btn_hover"]),
        "assets/minecraft/textures/gui/sprites/widget/button_highlighted.png.mcmeta": json_bytes(java_ns(24, 24, 5)),
        "assets/minecraft/textures/gui/sprites/widget/button_disabled.png": png_bytes(sprites["btn_disabled"]),
        "assets/minecraft/textures/gui/sprites/widget/button_disabled.png.mcmeta": json_bytes(java_ns(24, 24, 5)),
        "assets/minecraft/textures/gui/sprites/widget/text_field.png": png_bytes(sprites["text_field"]),
        "assets/minecraft/textures/gui/sprites/widget/text_field.png.mcmeta": json_bytes(java_ns(24, 24, 4)),
        "assets/minecraft/textures/gui/sprites/widget/text_field_highlighted.png": png_bytes(sprites["text_field_hi"]),
        "assets/minecraft/textures/gui/sprites/widget/text_field_highlighted.png.mcmeta": json_bytes(java_ns(24, 24, 4)),
        # Custom namespace sprites
        "assets/celestiaearth/textures/gui/sprites/atlas_panel.png": png_bytes(sprites["panel_atlas"]),
        "assets/celestiaearth/textures/gui/sprites/atlas_panel.png.mcmeta": json_bytes(java_ns(40, 40, 12, stretch_inner=False)),
        "assets/celestiaearth/textures/gui/sprites/atlas_recess.png": png_bytes(sprites["panel_recess"]),
        "assets/celestiaearth/textures/gui/sprites/atlas_recess.png.mcmeta": json_bytes(java_ns(32, 32, 5, stretch_inner=False)),
        "assets/celestiaearth/textures/gui/sprites/ribbon_profile.png": png_bytes(sprites["ribbon_profile"]),
        "assets/celestiaearth/textures/gui/sprites/ribbon_profile.png.mcmeta": json_bytes(java_ns(32, 18, {"left": 9, "top": 5, "right": 9, "bottom": 5})),
        "assets/celestiaearth/textures/gui/sprites/ribbon_menu.png": png_bytes(sprites["ribbon_menu"]),
        "assets/celestiaearth/textures/gui/sprites/ribbon_menu.png.mcmeta": json_bytes(java_ns(32, 18, {"left": 9, "top": 5, "right": 9, "bottom": 5})),
        "assets/celestiaearth/textures/gui/sprites/ribbon_map.png": png_bytes(sprites["ribbon_map"]),
        "assets/celestiaearth/textures/gui/sprites/ribbon_map.png.mcmeta": json_bytes(java_ns(32, 18, {"left": 9, "top": 5, "right": 9, "bottom": 5})),
        "assets/celestiaearth/textures/gui/sprites/button_cta.png": png_bytes(sprites["btn_cta"]),
        "assets/celestiaearth/textures/gui/sprites/button_cta.png.mcmeta": json_bytes(java_ns(24, 24, 5)),
        "assets/celestiaearth/textures/gui/sprites/button_cta_highlighted.png": png_bytes(sprites["btn_cta_hover"]),
        "assets/celestiaearth/textures/gui/sprites/button_cta_highlighted.png.mcmeta": json_bytes(java_ns(24, 24, 5)),
        "assets/celestiaearth/textures/gui/sprites/atlas_divider.png": png_bytes(sprites["divider_meridian"]),
        "assets/celestiaearth/textures/gui/sprites/atlas_divider_v.png": png_bytes(sprites["divider_meridian_v"]),
        "assets/celestiaearth/textures/gui/sprites/badge_passport.png": png_bytes(sprites["badge_passport"]),
        "assets/celestiaearth/textures/gui/sprites/badge_atlas.png": png_bytes(sprites["badge_atlas"]),
        "assets/celestiaearth/textures/gui/sprites/badge_globe.png": png_bytes(sprites["badge_globe"]),
    }
    for key in icon_order:
        code_hex = key.split("_")[0]
        cp = chr(int(code_hex, 16))
        im = java_icons[key]
        entries[f"assets/celestiaearth/textures/font/icons/{key}.png"] = png_bytes(im)
        if key == "e80f_divider":
            providers.append({
                "type": "bitmap",
                "file": f"celestiaearth:font/icons/{key}.png",
                "ascent": 5,
                "height": 7,
                "chars": [cp]
            })
        else:
            providers.append({
                "type": "bitmap",
                "file": f"celestiaearth:font/icons/{key}.png",
                "ascent": 7,
                "height": 9,
                "chars": [cp]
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
# Registers CelestiaEarth dialog in #minecraft:quick_actions (key G) and
# #minecraft:pause_screen_additions without overwriting other packs.
# ---------------------------------------------------------------------------
def build_java_quick_actions_dp():
    out_path = os.path.join(DIST, "CelestiaUI-Java-QuickActions-DP.zip")
    pack_mcmeta = {
        "pack": {
            "pack_format": 94,
            "min_format": 88,
            "max_format": 94,
            "description": "CelestiaUI - Pintasan Tombol G & Pause Screen (Java 1.21.11)"
        }
    }
    quick_hub = {
        "type": "minecraft:multi_action",
        "external_title": {"text": "CelestiaEarth", "color": "#6CE5C7", "bold": True},
        "title": {"text": "MENU CEPAT CELESTIA", "color": "#F3ECDC", "bold": True},
        "can_close_with_escape": True,
        "after_action": "close",
        "pause": False,
        "columns": 3,
        "body": [
            {
                "type": "minecraft:plain_message",
                "contents": {
                    "text": "Pilih menu CelestiaUI (bisa dibuka kapan saja dengan tombol G atau Pause Screen).",
                    "color": "#90BFB1"
                },
                "width": 456
            }
        ],
        "inputs": [],
        "actions": [
            {
                "label": {"text": "Menu Cepat", "color": "#6CE5C7", "bold": True},
                "tooltip": {"text": "Buka /cmenu"},
                "width": 146,
                "action": {"type": "minecraft:run_command", "command": "cmenu"}
            },
            {
                "label": {"text": "Paspor Pemain", "color": "#F3ECDC"},
                "tooltip": {"text": "Buka /profile"},
                "width": 146,
                "action": {"type": "minecraft:run_command", "command": "profile"}
            },
            {
                "label": {"text": "Peta Dunia", "color": "#48C76E", "bold": True},
                "tooltip": {"text": "Buka /cmap (Squaremap & titik lokasi)"},
                "width": 146,
                "action": {"type": "minecraft:run_command", "command": "cmap"}
            },
            {
                "label": {"text": "Teleport & TPA", "color": "#F3ECDC"},
                "tooltip": {"text": "Buka /ctpa (hub teleportasi & TPA)"},
                "width": 146,
                "action": {"type": "minecraft:run_command", "command": "ctpa"}
            },
            {
                "label": {"text": "Panduan", "color": "#F3ECDC"},
                "tooltip": {"text": "Buka /cguide (panduan bermain)"},
                "width": 146,
                "action": {"type": "minecraft:run_command", "command": "cguide"}
            },
            {
                "label": {"text": "Peringkat", "color": "#F3ECDC"},
                "tooltip": {"text": "Buka /ctop (papan peringkat)"},
                "width": 146,
                "action": {"type": "minecraft:run_command", "command": "ctop"}
            },
            {
                "label": {"text": "Daftar Rank", "color": "#48C76E"},
                "tooltip": {"text": "Buka /crank (rank & keuntungan)"},
                "width": 146,
                "action": {"type": "minecraft:run_command", "command": "crank"}
            },
            {
                "label": {"text": "Lapor / Bug", "color": "#F3ECDC"},
                "tooltip": {"text": "Buka /creport (lapor pemain atau bug)"},
                "width": 146,
                "action": {"type": "minecraft:run_command", "command": "creport"}
            },
            {
                "label": {"text": "Pengaturan", "color": "#6CE5C7"},
                "tooltip": {"text": "Buka /csettings (koordinat, suara, privasi)"},
                "width": 146,
                "action": {"type": "minecraft:run_command", "command": "csettings"}
            }
        ],
        "exit_action": {
            "label": {"text": "Tutup", "color": "#C9BC9C"},
            "width": 148
        }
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
# 3. Render 1920x1080 illustrative landscape preview PNG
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


def make_player_head_art(px_size=68):
    g = Image.new("RGBA", (8, 8), CLEAR)
    p = g.load()
    skin, skin_s = rgba("#E2B18C"), rgba("#C99672")
    hair, hair_h = rgba("#3A2418"), rgba("#543524")
    band, band_g = rgba("#1F6B36"), rgba("#6CE5C7")
    for y in range(8):
        for x in range(8):
            p[x, y] = skin
    for x in range(8):
        p[x, 0] = hair_h if x in (2, 3, 5) else hair
        p[x, 1] = band if x not in (3, 4) else band_g
    p[0, 2] = p[1, 2] = p[6, 2] = p[7, 2] = hair
    p[0, 3] = p[7, 3] = hair
    p[1, 4] = p[6, 4] = rgba("#F3ECDC")
    p[2, 4] = p[5, 4] = rgba("#144D3D")
    p[3, 5] = p[4, 5] = skin_s
    p[3, 6] = p[4, 6] = rgba("#9E6B52")
    p[0, 7] = p[7, 7] = skin_s
    return g.resize((px_size, px_size), Image.Resampling.NEAREST)


def draw_pixel_backdrop(w=1920, h=1080):
    """Pixel-art twilight Deep Jade sea & terraced pine-island EarthSMP horizon (480x270 -> 4x NEAREST)."""
    sw, sh = 480, 270
    bg = Image.new("RGBA", (sw, sh), INK)
    px = bg.load()
    horizon = 164
    sky = [
        (0,   rgba("#081915")),
        (50,  rgba("#0D2620")),
        (100, rgba("#13372E")),
        (138, rgba("#1C4F42")),
        (164, rgba("#2E705F")),
    ]
    def interp(stops, y):
        for i in range(len(stops) - 1):
            y0, c0 = stops[i]; y1, c1 = stops[i + 1]
            if y0 <= y <= y1:
                t = round(((y - y0) / max(1, y1 - y0)) * 4) / 4
                return tuple(int(c0[k] + (c1[k] - c0[k]) * t) for k in range(3)) + (255,)
        return stops[-1][1]

    for y in range(horizon):
        c = interp(sky, y)
        for x in range(sw):
            px[x, y] = c

    # Soft aurora-mint ribbon high in sky (pixel-stepped, subtle)
    for x in range(sw):
        ay = int(38 + math.sin(x * 0.025) * 9 + math.cos(x * 0.05) * 3)
        for dy in range(10):
            if 0 <= ay + dy < horizon and (x + dy) % 2 == 0:
                if dy < 3:
                    px[x, ay + dy] = rgba("#1E594A")
                elif dy < 6:
                    px[x, ay + dy] = rgba("#17473B")

    # Crisp stars & firefly-like glints
    stars = [
        (20, 18, 2), (56, 34, 1), (90, 14, 1), (132, 42, 2), (174, 20, 1), (210, 36, 1),
        (254, 16, 2), (296, 30, 1), (344, 22, 1), (382, 34, 2), (434, 18, 1), (460, 44, 1),
        (46, 68, 1), (118, 72, 1), (238, 60, 1), (320, 66, 1), (416, 64, 1), (160, 56, 1),
        (280, 52, 1), (366, 48, 1), (82, 52, 1), (446, 74, 1), (18, 86, 1), (466, 24, 1),
        (36, 146, 1), (448, 144, 1), (62, 142, 1), (422, 140, 1),
    ]
    for sx, sy, st in stars:
        px[sx, sy] = CREAM if st == 2 else MINT_HI
        if st == 2:
            for ox, oy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
                px[sx + ox, sy + oy] = rgba("#3A8A76")

    # Square Minecraft moon
    mx, my = 414, 34
    for y in range(my, my + 20):
        for x in range(mx, mx + 20):
            if (x in (mx, mx + 19)) and (y in (my, my + 19)):
                continue
            px[x, y] = CREAM
    for cx, cy in [(418, 39), (419, 39), (418, 40), (426, 46), (427, 46), (427, 47), (423, 41)]:
        px[cx, cy] = BRASS

    # Boxy clouds
    def cloud(x0, y0, cw, ch):
        for y in range(y0, y0 + ch):
            for x in range(x0, x0 + cw):
                if 0 <= x < sw and 0 <= y < sh:
                    px[x, y] = rgba("#4B9480") if y == y0 else (rgba("#27594C") if y == y0 + ch - 1 else rgba("#387867"))
    cloud(26, 98, 72, 6)
    cloud(182, 86, 94, 6)
    cloud(336, 106, 86, 6)
    cloud(106, 122, 54, 5)

    # Terraced EarthSMP islands with tiny pixel spruce trees
    def island(cx, base_w, peak_h, grass, dirt, stone):
        for layer in range(peak_h):
            lw = max(10, base_w - layer * 5)
            y = horizon - 1 - layer
            x0 = cx - lw // 2
            for x in range(x0, x0 + lw):
                if 0 <= x < sw:
                    if layer == peak_h - 1 or (x - x0 < 2) or (x0 + lw - 1 - x < 2):
                        px[x, y] = grass
                    elif layer >= peak_h - 3:
                        px[x, y] = dirt
                    else:
                        px[x, y] = stone
        # Tiny pixel spruce silhouettes on top ridge
        top_y = horizon - 1 - peak_h
        for tx in (cx - 12, cx - 2, cx + 9):
            if 2 <= tx < sw - 2 and top_y > 8:
                px[tx, top_y] = rgba("#2C170F")
                for row, span in ((1, 2), (2, 2), (3, 1), (4, 1), (5, 0)):
                    for dx in range(-span, span + 1):
                        if 0 <= tx + dx < sw:
                            px[tx + dx, top_y - row] = rgba("#154534") if dx <= 0 else rgba("#0E3024")
    island(68, 130, 19, rgba("#2E7D4F"), rgba("#3E2B22"), rgba("#1E3833"))
    island(406, 146, 23, rgba("#287047"), rgba("#3A271F"), rgba("#1A332E"))
    island(242, 86, 11, rgba("#246341"), rgba("#33231C"), rgba("#172E2A"))

    # Deep jade ocean with pixel shimmer waves
    sea = [
        (164, rgba("#1E594E")),
        (190, rgba("#16453C")),
        (226, rgba("#0F312B")),
        (270, rgba("#091F1B")),
    ]
    for y in range(horizon, sh):
        c = interp(sea, y)
        for x in range(sw):
            px[x, y] = c
        if (y - horizon) % 6 == 2:
            step = 18 + (y - horizon) // 4
            for x in range((y * 7) % step, sw, step):
                for ox in range(4 + ((x + y) % 5)):
                    if x + ox < sw:
                        px[x + ox, y] = rgba("#3A8C7B") if y < 194 else rgba("#1F574C")

    for y in range(horizon + 2, sh, 3):
        span = 6 + (y - horizon) // 10
        for x in range(424 - span, 424 + span):
            if 0 <= x < sw and ((x * 3 + y) % 5 == 0):
                px[x, y] = rgba("#92D6C5") if y < 196 else rgba("#4A9482")

    return bg.resize((w, h), Image.Resampling.NEAREST)


def scaled_ns(key, w, h, border, scale=2, tile_inner=False):
    lw = max(1, round(w / scale))
    lh = max(1, round(h / scale))
    ns = render_nineslice(sprites[key], lw, lh, border, tile_inner=tile_inner)
    return ns.resize((lw * scale, lh * scale), Image.Resampling.NEAREST)


def stext(draw, xy, text, font, fill, shadow=INK, off=2, anchor=None):
    x, y = xy
    if shadow is not None:
        draw.text((x + off, y + off), text, font=font, fill=shadow, anchor=anchor)
    draw.text((x, y), text, font=font, fill=fill, anchor=anchor)


def draw_button(canvas, draw, x, y, w, h, label, font, state="default", glyph_key=None, scale=2):
    key = {"default": "btn_default", "hover": "btn_hover", "cta": "btn_cta"}[state]
    canvas.alpha_composite(scaled_ns(key, w, h, 5, scale=scale), (x, y))
    tx_col = CREAM if state != "hover" else (255, 255, 255, 255)
    sh_col = EMERALD_DK if state == "cta" else INK
    if glyph_key and glyph_key in java_icons:
        g = java_icons[glyph_key].resize((18, 18), Image.Resampling.NEAREST)
        bb = draw.textbbox((0, 0), label, font=font)
        tw = bb[2] - bb[0]
        total = 18 + 8 + tw
        sx = x + (w - total) // 2
        canvas.alpha_composite(g, (sx, y + (h - 18) // 2 - 2))
        stext(draw, (sx + 26, y + h // 2 - 2), label, font, tx_col, shadow=sh_col, off=2, anchor="lm")
        return
    stext(draw, (x + w // 2, y + h // 2 - 2), label, font, tx_col, shadow=sh_col, off=2, anchor="mm")


def draw_icon_row_btn(canvas, draw, x, y, w, h, label, icon_name, font, state="default", scale=2):
    canvas.alpha_composite(scaled_ns("icon_frame", h, h, 4, scale=scale), (x, y))
    ic_sz = max(16, h - 10)
    ic = load_preview_icon(icon_name, ic_sz)
    if ic:
        canvas.alpha_composite(ic, (x + (h - ic_sz) // 2, y + (h - ic_sz) // 2))
    gap = 8
    draw_button(canvas, draw, x + h + gap, y, w - h - gap, h, label, font, state=state, scale=scale)


def draw_sub_hdr(canvas, draw, x, y, w, h, text, tex_key, font):
    canvas.alpha_composite(scaled_ns(tex_key, w, h, (6, 3, 6, 3), scale=2), (x, y))
    stext(draw, (x + w // 2, y + h // 2 - 1), text, font, BRASS, shadow=INK, off=1, anchor="mm")


def draw_window(canvas, draw, x, y, w, h, title, ribbon_w, ribbon_key, badge_key, f_rib, show_close=True, badge_txt=None, f_badge=None):
    # Stepped crisp pixel drop shadow
    canvas.alpha_composite(Image.new("RGBA", (w, h), rgba("#030A08", 135)), (x + 8, y + 10))
    canvas.alpha_composite(scaled_ns("panel_atlas", w, h, 12, scale=2, tile_inner=True), (x, y))
    # Layered swallowtail ribbon
    rh = 44
    rx = x + (w - ribbon_w) // 2
    ry = y - 18
    canvas.alpha_composite(scaled_ns(ribbon_key, ribbon_w, rh, (9, 5, 9, 5), scale=2), (rx, ry))
    bdg = sprites[badge_key].resize((24, 24), Image.Resampling.NEAREST)
    canvas.alpha_composite(bdg, (rx + 26, ry + 7))
    canvas.alpha_composite(bdg, (rx + ribbon_w - 50, ry + 7))
    stext(draw, (rx + ribbon_w // 2, ry + 18), title, f_rib, INK, shadow=CREAM, off=1, anchor="mm")
    if show_close:
        cb = sprites["btn_close_default"].resize((26, 26), Image.Resampling.NEAREST)
        canvas.alpha_composite(cb, (x + w - 58, y + 24))
    if badge_txt and f_badge:
        bb = draw.textbbox((0, 0), badge_txt, font=f_badge)
        bw = (bb[2] - bb[0]) + 28
        bh = 26
        bx = x + (w - bw) // 2
        by = y - 48
        canvas.alpha_composite(scaled_ns("sub_header_jade", bw, bh, (6, 3, 6, 3), scale=2), (bx, by))
        stext(draw, (bx + bw // 2, by + bh // 2 - 1), badge_txt, f_badge, MINT_HI, shadow=INK, off=1, anchor="mm")


def draw_div_h(canvas, cx, y, w, h=14):
    canvas.alpha_composite(sprites["divider_meridian"].resize((w, h), Image.Resampling.NEAREST), (cx - w // 2, y))


def draw_div_v(canvas, x, cy, h, w=14):
    canvas.alpha_composite(sprites["divider_meridian_v"].resize((w, h), Image.Resampling.NEAREST), (x - w // 2, cy - h // 2))


def draw_stat_with_icon(canvas, draw, x, y, glyph_key, label, value, val_col, f_lbl, f_val):
    g = java_icons[glyph_key].resize((18, 18), Image.Resampling.NEAREST)
    canvas.alpha_composite(g, (x, y - 9))
    stext(draw, (x + 24, y), label, f_lbl, SAGE, off=1, anchor="lm")
    bb = draw.textbbox((0, 0), label, font=f_lbl)
    stext(draw, (x + 24 + (bb[2] - bb[0]) + 6, y), value, f_val, val_col, off=1, anchor="lm")


def draw_scrollbar(canvas, x, y, h, thumb_ratio=0.80):
    canvas.alpha_composite(scaled_ns("scroll_track", 10, h, 2, scale=2), (x, y))
    th = max(24, int((h - 4) * thumb_ratio))
    canvas.alpha_composite(scaled_ns("scroll_box", 10, th, 2, scale=2), (x, y + 2))


def build_preview():
    W, H = 1920, 1080
    canvas = draw_pixel_backdrop(W, H)
    ov = Image.new("RGBA", (W, H), CLEAR)
    od = ImageDraw.Draw(ov)
    od.rectangle([0, 0, W, 84], fill=rgba("#071310", 198))
    od.rectangle([0, 84, W, 88], fill=CEDAR_MID)
    od.rectangle([0, 88, W, 90], fill=BRASS_SHAD)
    od.rectangle([0, 90, W, 92], fill=INK)
    od.rectangle([0, H - 62, W, H], fill=rgba("#071310", 212))
    od.rectangle([0, H - 66, W, H - 62], fill=CEDAR_MID)
    od.rectangle([0, H - 68, W, H - 66], fill=BRASS_SHAD)
    od.rectangle([0, H - 70, W, H - 68], fill=INK)
    canvas = Image.alpha_composite(canvas, ov)
    draw = ImageDraw.Draw(canvas)

    f_hero  = load_font(32, bold=True)
    f_sub   = load_font(12, bold=False)
    f_badge = load_font(12, bold=True)
    f_rib   = load_font(20, bold=True)
    f_name  = load_font(20, bold=True)
    f_sec   = load_font(12, bold=True)
    f_body  = load_font(16, bold=False)
    f_val   = load_font(16, bold=True)
    f_btn   = load_font(16, bold=True)
    f_small = load_font(12, bold=False)
    f_sbold = load_font(12, bold=True)

    # Top banner
    canvas.alpha_composite(sprites["pack_icon"].resize((52, 52), Image.Resampling.NEAREST), (48, 16))
    stext(draw, (116, 30), "CELESTIAUI", f_hero, CREAM, off=3, anchor="lm")
    stext(draw, (396, 32), "DEEP JADE & CEDAR ATLAS  |  PAKET MAKSIMAL", f_badge, MINT_HI, off=2, anchor="lm")
    stext(draw, (116, 60), "Non-Inventory  |  Paper 1.21.11 + Floodgate  |  Landscape  |  Ikon Bitmap celestiaearth:ui", f_sub, SAGE, off=1, anchor="lm")
    stext(draw, (W - 48, 30), "MOCKUP ILUSTRATIF V1.2", f_badge, BRASS, off=1, anchor="rm")
    stext(draw, (W - 48, 56), "In-game memakai font teks asli Minecraft (Mojangles / default)", f_small, SAGE, off=1, anchor="rm")

    # -----------------------------------------------------------------------
    # PANEL 1 (TOP HERO — LANDSCAPE): Java 1.21.11 /profile + Bitmap Icons
    # -----------------------------------------------------------------------
    hx_w, hx_h = 1320, 358
    hx = (W - hx_w) // 2
    hy = 148
    draw_window(canvas, draw, hx, hy, hx_w, hx_h, "PASPOR PEMAIN", 390, "ribbon_profile", "badge_passport",
                f_rib, show_close=False, badge_txt="JAVA 1.21.11  |  /profile (Paper Dialog + Ikon Bitmap U+E801..E80F)", f_badge=f_badge)

    id_w, id_h = 468, 128
    canvas.alpha_composite(scaled_ns("panel_recess", id_w, id_h, 5, scale=2, tile_inner=True), (hx + 38, hy + 42))
    canvas.alpha_composite(scaled_ns("icon_frame", 84, 84, 4, scale=2), (hx + 56, hy + 64))
    canvas.alpha_composite(make_player_head_art(68), (hx + 64, hy + 72))
    stext(draw, (hx + 156, hy + 76), "[NAKHODA]", f_sec, MINT, off=2, anchor="lm")
    stext(draw, (hx + 266, hy + 76), "NusantaraID", f_name, CREAM, off=2, anchor="lm")
    draw.rectangle([hx + 156, hy + 102, hx + 166, hy + 112], fill=EMERALD, outline=EMERALD_DK)
    stext(draw, (hx + 176, hy + 107), "Online", f_val, EMERALD, off=1, anchor="lm")
    stext(draw, (hx + 268, hy + 107), "|  42j 18m", f_body, SAGE, off=1, anchor="lm")
    stext(draw, (hx + 156, hy + 136), "Tag: Penjelajah  |  PLAYER_HEAD tanpa CMD", f_small, BRASS, off=1, anchor="lm")

    # Right stats card with cartography grid + ACTUAL celestiaearth:ui bitmap icons!
    st_x = hx + 38 + id_w + 18
    st_w = hx_w - 76 - id_w - 18
    canvas.alpha_composite(scaled_ns("panel_recess", st_w, id_h, 5, scale=2, tile_inner=True), (st_x, hy + 42))
    draw_sub_hdr(canvas, draw, st_x + 16, hy + 52, st_w - 32, 22, "EKONOMI & WILAYAH", "sub_header_emerald", f_sec)
    draw_stat_with_icon(canvas, draw, st_x + 20, hy + 89, "e802_coin", "Saldo:", "$128k", EMERALD_HI, f_small, f_sbold)
    draw_stat_with_icon(canvas, draw, st_x + 194, hy + 89, "e803_gem", "Koin:", "2,400", MINT_HI, f_small, f_sbold)
    draw_stat_with_icon(canvas, draw, st_x + 362, hy + 89, "e804_shield", "Tim:", "Majapahit", CREAM, f_small, f_sbold)
    draw_stat_with_icon(canvas, draw, st_x + 566, hy + 89, "e805_flag", "Klaim:", "4,850", CREAM, f_small, f_sbold)

    draw_sub_hdr(canvas, draw, st_x + 16, hy + 109, st_w - 32, 22, "PROGRES", "sub_header_jade", f_sec)
    draw_stat_with_icon(canvas, draw, st_x + 20, hy + 146, "e806_sword", "Daya:", "186", MINT_HI, f_small, f_sbold)
    draw_stat_with_icon(canvas, draw, st_x + 178, hy + 146, "e807_pick", "Kerja:", "Miner, Farmer", CREAM, f_small, f_sbold)
    draw_stat_with_icon(canvas, draw, st_x + 412, hy + 146, "e808_vote", "Vote:", "64", EMERALD_HI, f_small, f_sbold)
    draw_stat_with_icon(canvas, draw, st_x + 566, hy + 146, "e809_kd", "K/D:", "12/4", CREAM, f_small, f_sbold)

    draw_div_h(canvas, hx + hx_w // 2, hy + 179, 860, 14)

    # 3x2 wide buttons with actual bitmap sprite icons
    prof_btns = [
        ("Keahlian", "default", "e806_sword"), ("Pekerjaan", "default", "e807_pick"), ("Misi", "default", "e80e_book"),
        ("Tas", "hover", "e801_star"),         ("Tim", "default", "e804_shield"),     ("Peta Dunia", "cta", "e80b_globe"),
    ]
    pbw, pbh, pgap_x, pgap_y = 402, 42, 19, 10
    pgx0, pgy0 = hx + 38, hy + 200
    for i, (lbl, st, gk) in enumerate(prof_btns):
        c, r = i % 3, i // 3
        draw_button(canvas, draw, pgx0 + c * (pbw + pgap_x), pgy0 + r * (pbh + pgap_y), pbw, pbh, lbl, f_btn, state=st, glyph_key=gk, scale=2)

    draw_button(canvas, draw, hx + (hx_w - 220) // 2, hy + 300, 220, 34, "Tutup", f_small, state="default", scale=2)
    stext(draw, (hx + 38, hy + 317), "Aktifkan use_ui_sprite_icons: true di config.yml", f_small, SAGE, off=1, anchor="lm")
    stext(draw, (hx + hx_w - 38, hy + 317), "Ikon 100% terpisah dari font/default.json", f_small, SAGE, off=1, anchor="rm")

    # -----------------------------------------------------------------------
    # PANEL 2 (BOTTOM LEFT — LANDSCAPE 2-PANE+): Bedrock /cmenu
    # -----------------------------------------------------------------------
    lx, ly, lw, lh = 52, 566, 888, 366
    draw_window(canvas, draw, lx, ly, lw, lh, "MENU CEPAT", 336, "ribbon_menu", "badge_atlas",
                f_rib, show_close=True, badge_txt="BEDROCK  |  /cmenu (2 Halaman + Header & Scrollbar Cedar)", f_badge=f_badge)

    top_y = 56
    sub_h = 26
    body_y = top_y + sub_h + 6
    lp_w = 372
    body_h = lh - body_y - 30
    rp_x = lx + 36 + lp_w + 32
    rp_w = lw - 72 - lp_w - 46

    # Left sub-header + cartography grid card
    draw_sub_hdr(canvas, draw, lx + 36, ly + top_y, lp_w, sub_h, "RINGKASAN", "sub_header_cedar", f_sec)
    canvas.alpha_composite(scaled_ns("panel_recess", lp_w, body_h, 5, scale=2, tile_inner=True), (lx + 36, ly + body_y))
    stext(draw, (lx + 36 + lp_w // 2, ly + body_y + 30), "CELESTIA EARTH", f_name, MINT_HI, off=2, anchor="mm")
    draw_div_h(canvas, lx + 36 + lp_w // 2, ly + body_y + 50, 260, 12)
    stext(draw, (lx + 58, ly + body_y + 78), "Halo, NusantaraID!", f_body, CREAM, off=1, anchor="lm")
    stext(draw, (lx + 58, ly + body_y + 102), "Pilih pintasan di sebelah kanan", f_small, SAGE, off=1, anchor="lm")
    stext(draw, (lx + 58, ly + body_y + 120), "untuk membuka fitur utama.", f_small, SAGE, off=1, anchor="lm")
    stext(draw, (lx + 58, ly + body_y + 144), "PERINTAH LAIN:", f_sec, BRASS, off=1, anchor="lm")
    stext(draw, (lx + 58, ly + body_y + 164), "* /crules  | /cvote", f_small, CREAM, off=1, anchor="lm")
    stext(draw, (lx + 58, ly + body_y + 180), "* /cguide  | /ctpa", f_small, MINT_HI, off=1, anchor="lm")
    stext(draw, (lx + 58, ly + body_y + 196), "* /ctop    | /crank", f_small, MINT_HI, off=1, anchor="lm")
    stext(draw, (lx + 58, ly + body_y + 212), "* /creport | /cbug", f_small, MINT_HI, off=1, anchor="lm")
    stext(draw, (lx + 58, ly + body_y + 228), "* /coords  | /csettings", f_small, CREAM, off=1, anchor="lm")

    # Center vertical meridian spine
    draw_div_v(canvas, lx + 36 + lp_w + 16, ly + top_y + (sub_h + 6 + body_h) // 2, sub_h + body_h, w=12)

    # Right sub-header + 6 crisp buttons (bigger 24px icon slots!) + custom cedar scrollbar
    draw_sub_hdr(canvas, draw, rp_x, ly + top_y, rp_w + 14, sub_h, "PINTASAN", "sub_header_cedar", f_sec)
    menu_rows = [
        ("Profil", "name_tag", "hover"),
        ("Peta Dunia", "map_filled", "cta"),
        ("Teleport Acak", "compass_item", "default"),
        ("Keahlian", "diamond_sword", "default"),
        ("Pekerjaan", "diamond_pickaxe", "default"),
        ("Misi", "book_writable", "default"),
    ]
    ry0 = ly + body_y
    for lbl, icn, st in menu_rows:
        draw_icon_row_btn(canvas, draw, rp_x, ry0, rp_w, 36, lbl, icn, f_small, state=st, scale=2)
        ry0 += 42
    draw_scrollbar(canvas, rp_x + rp_w + 4, ly + body_y, body_h, thumb_ratio=0.72)

    # -----------------------------------------------------------------------
    # PANEL 3 (BOTTOM RIGHT — LANDSCAPE 2-PANE+): Bedrock /cmap (dedicated tag!)
    # -----------------------------------------------------------------------
    rx, ry, rw, rh = 980, 566, 888, 366
    draw_window(canvas, draw, rx, ry, rw, rh, "PETA DUNIA", 330, "ribbon_map", "badge_globe",
                f_rib, show_close=True, badge_txt="BEDROCK  |  /cmap (Badge Globe Khusus + Tag Peta)", f_badge=f_badge)

    mrp_x = rx + 36 + lp_w + 32
    draw_sub_hdr(canvas, draw, rx + 36, ry + top_y, lp_w, sub_h, "LOKASI & PETA", "sub_header_jade", f_sec)
    canvas.alpha_composite(scaled_ns("panel_recess", lp_w, body_h, 5, scale=2, tile_inner=True), (rx + 36, ry + body_y))
    stext(draw, (rx + 36 + lp_w // 2, ry + body_y + 24), "POSISI SAAT INI", f_sec, BRASS, off=1, anchor="mm")
    stext(draw, (rx + 36 + lp_w // 2, ry + body_y + 50), "X 142 | Y 68 | Z -318", f_name, CREAM, off=2, anchor="mm")
    stext(draw, (rx + 58, ry + body_y + 78), "Dunia: Bumi (Overworld)", f_small, SAGE, off=1, anchor="lm")
    stext(draw, (rx + 58, ry + body_y + 96), "Arah: TL (Timur Laut)", f_small, MINT_HI, off=1, anchor="lm")
    stext(draw, (rx + 58, ry + body_y + 114), "Bioma: Plains", f_small, EMERALD_HI, off=1, anchor="lm")
    draw_div_h(canvas, rx + 36 + lp_w // 2, ry + body_y + 132, 270, 12)
    stext(draw, (rx + 58, ry + body_y + 156), "TITIK PRIBADI (2/3)", f_sec, BRASS, off=1, anchor="lm")
    stext(draw, (rx + 58, ry + body_y + 178), "* Rumah Utama", f_small, CREAM, off=1, anchor="lm")
    stext(draw, (rx + 78, ry + body_y + 194), "X 120, Z -290 (36 blok)", f_small, SAGE, off=1, anchor="lm")
    stext(draw, (rx + 58, ry + body_y + 214), "* Kebun Gandum", f_small, CREAM, off=1, anchor="lm")
    stext(draw, (rx + 78, ry + body_y + 230), "X 480, Z -110 (397 blok)", f_small, SAGE, off=1, anchor="lm")

    draw_div_v(canvas, rx + 36 + lp_w + 16, ry + top_y + (sub_h + 6 + body_h) // 2, sub_h + body_h, w=12)

    draw_sub_hdr(canvas, draw, mrp_x, ry + top_y, rp_w + 14, sub_h, "NAVIGASI", "sub_header_jade", f_sec)
    map_rows = [
        ("Buka Peta Web", "map_filled", "cta"),
        ("Bagikan Koordinat", "feather", "hover"),
        ("Spawn (348m)", "compass_item", "default"),
        ("Markas Tim", "icon_multiplayer", "default"),
        ("Daftar Warp", "lantern", "default"),
        ("Simpan Lokasi Ini", "book_writable", "default"),
    ]
    my0 = ry + body_y
    for lbl, icn, st in map_rows:
        draw_icon_row_btn(canvas, draw, mrp_x, my0, rp_w, 36, lbl, icn, f_small, state=st, scale=2)
        my0 += 42
    draw_scrollbar(canvas, mrp_x + rp_w + 4, ry + body_y, body_h, thumb_ratio=0.78)

    # Bottom optional /coords ActionBar (mathematically centered icon + text)
    ab_w, ab_h = 560, 40
    ab_x, ab_y = (W - ab_w) // 2, 962
    canvas.alpha_composite(scaled_ns("panel_recess", ab_w, ab_h, 5, scale=2), (ab_x, ab_y))
    c_txt = "X 142  |  Y 68  |  Z -318"
    d_txt = "TL"
    cw = draw.textbbox((0, 0), c_txt, font=f_val)[2]
    dw = draw.textbbox((0, 0), d_txt, font=f_val)[2]
    total_ab = 18 + 10 + cw + 18 + 16 + 10 + dw
    cur_x = ab_x + (ab_w - total_ab) // 2
    canvas.alpha_composite(java_icons["e80a_compass"].resize((18, 18), Image.Resampling.NEAREST), (cur_x, ab_y + 11))
    cur_x += 28
    stext(draw, (cur_x, ab_y + ab_h // 2), c_txt, f_val, CREAM, off=2, anchor="lm")
    cur_x += cw + 18
    canvas.alpha_composite(java_icons["e801_star"].resize((16, 16), Image.Resampling.NEAREST), (cur_x, ab_y + 12))
    cur_x += 26
    stext(draw, (cur_x, ab_y + ab_h // 2), d_txt, f_val, MINT_HI, off=2, anchor="lm")
    stext(draw, (W // 2, ab_y - 13), "ACTIONBAR OPSIONAL /coords  (Default: MATI agar aman dari AuraSkills/Jobs)", f_small, SAGE, off=1, anchor="mm")

    # Footer swatches + showcase of actual Java UI bitmap sprites!
    swatches = [
        ("#0E241E", "Deep Jade"),
        ("#15332A", "Jade Grid"),
        ("#6B3F2E", "Cedar"),
        ("#F3ECDC", "Cream"),
        ("#6CE5C7", "Mint Aqua"),
        ("#48C76E", "Emerald CTA"),
    ]
    sx, sy = 48, H - 43
    for hc, nm in swatches:
        draw.rectangle([sx, sy, sx + 22, sy + 22], fill=rgba(hc), outline=BRASS, width=2)
        stext(draw, (sx + 30, sy + 11), nm, f_small, BRASS, off=1, anchor="lm")
        sx += 174

    # Compact strip of 14 actual 9x9 Java bitmap icons (scaled 2x) on right side of footer
    ix = W - 48 - 14 * 24 - 230
    stext(draw, (ix, sy + 11), "IKON BITMAP JAVA:", f_small, SAGE, off=1, anchor="lm")
    ix += 188
    for k in sorted(java_icons.keys()):
        if k == "e80f_divider":
            continue
        canvas.alpha_composite(java_icons[k].resize((18, 18), Image.Resampling.NEAREST), (ix, sy + 2))
        ix += 24

    out_path = os.path.join(REPO, "celestiaui-preview.png")
    canvas.convert("RGB").save(out_path, format="PNG", optimize=True)
    print(f"Wrote {out_path} ({os.path.getsize(out_path)} bytes, {W}x{H})")


if __name__ == "__main__":
    build_bedrock_mcpack()
    build_java_rp()
    build_java_quick_actions_dp()
    if "--packs-only" not in sys.argv:
        build_preview()
