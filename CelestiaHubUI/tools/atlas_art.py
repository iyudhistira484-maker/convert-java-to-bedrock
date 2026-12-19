#!/usr/bin/env python3
"""
Hand-indexed <=16-color pixel-art builder for CelestiaHubUI v4
("Astral Sea & Warm Oak Cartographer's Atlas").

Strict pixel-art guardrails:
- ZERO AI imagery, ZERO anti-aliasing, ZERO blur, ZERO radial glow, ZERO mixels.
- ZERO baked text/wordmarks inside realm scene vignettes.
- Palette capped at <= 16 hue-shifted opaque colors per sprite/scene.
- 100% distinct from LocoUI (Astral Sea-Blue + Warm Oak + Parchment + Brass,
  asymmetric cartographer's noticeboard with left wooden rail).
"""

from __future__ import annotations

import math
from pathlib import Path
from typing import Dict, List, Tuple

from PIL import Image

RGBA = Tuple[int, int, int, int]


def hx(s: str, a: int = 255) -> RGBA:
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


# Shared Astral Sea & Warm Oak palette (16 hue-shifted core colors!)
PAL = {
    "trans": (0, 0, 0, 0),
    "ink": hx("#1A120D"),          # darkest warm sepia outline
    "oak_dk": hx("#3B2416"),       # deep timber seam/shadow
    "oak": hx("#6B442D"),          # primary warm oak wood
    "oak_lt": hx("#966748"),       # sunlit timber top bevel
    "sea_dk": hx("#0E1A26"),       # deep recessed astral groove
    "sea": hx("#16293B"),          # main chart canvas
    "sea_mid": hx("#1F3850"),      # card plate & meridian accent
    "sea_lt": hx("#305372"),       # subtle plate rim highlight
    "parch_dk": hx("#BFA980"),     # aged parchment shadow
    "parch": hx("#EFE5CE"),        # bright parchment ribbon / text
    "brass_dk": hx("#8C6019"),     # brass shadow
    "brass": hx("#E3B44C"),        # brass rivets / KitPvP accent
    "peri": hx("#7AA7FF"),         # Celestial Periwinkle accent
    "em_dk": hx("#2B6E24"),        # emerald shadow
    "em": hx("#58C14D"),           # Earth Meadow Green CTA
    "em_lt": hx("#95E385"),        # emerald top bevel
}

# Dedicated <= 16-color palettes per realm painting (hue-shifted classic pixel art)
SURV_PAL = [
    hx("#3B4D70"),  # 0 upper dusk blue sky
    hx("#5A78A0"),  # 1 mid sky
    hx("#98B6CE"),  # 2 pale horizon mist
    hx("#E8D6B5"),  # 3 warm cloud / lantern pale core
    hx("#223F30"),  # 4 distant pine dark
    hx("#345C3E"),  # 5 pine mid
    hx("#4E873F"),  # 6 meadow grass shadow
    hx("#72B34D"),  # 7 sunlit grass
    hx("#284D7A"),  # 8 river deep
    hx("#4682B8"),  # 9 river mid
    hx("#8EC4E6"),  # 10 river ripple highlight
    hx("#3D2518"),  # 11 oak log dark
    hx("#6E452B"),  # 12 oak plank mid
    hx("#9E6D45"),  # 13 warm lit plank / dock
    hx("#E69C3B"),  # 14 glowing lantern amber
    hx("#1F1815"),  # 15 dark roof / crisp shadow
]

SKY_PAL = [
    hx("#3562A3"),  # 0 zenith sky
    hx("#538CD1"),  # 1 mid sky
    hx("#8CC0ED"),  # 2 pale sky
    hx("#F2F4F7"),  # 3 crisp white cloud
    hx("#C9D6E3"),  # 4 cloud underside
    hx("#5C99E0"),  # 5 waterfall mid
    hx("#A3D6F7"),  # 6 waterfall foam
    hx("#3F4856"),  # 7 stone shadow
    hx("#6C7685"),  # 8 cobble mid
    hx("#9AA3B0"),  # 9 cobble light
    hx("#453122"),  # 10 dirt / trunk dark
    hx("#755136"),  # 11 dirt / trunk mid
    hx("#366E2E"),  # 12 oak leaves dark
    hx("#5EA63D"),  # 13 oak leaves mid
    hx("#91D15E"),  # 14 oak leaves highlight
    hx("#D9A648"),  # 15 warm chest highlight
]

PVP_PAL = [
    hx("#34243D"),  # 0 dusk plum sky
    hx("#6B3B45"),  # 1 sunset crimson mid
    hx("#BA6442"),  # 2 warm horizon orange
    hx("#E8A756"),  # 3 glowing sunset gold
    hx("#2E231D"),  # 4 dark outline / iron
    hx("#574336"),  # 5 arena shadow stone
    hx("#8A6E53"),  # 6 sandstone dark
    hx("#BA9668"),  # 7 sandstone mid
    hx("#DFC18F"),  # 8 sandstone highlight
    hx("#474F5E"),  # 9 iron blade dark
    hx("#8D99AE"),  # 10 iron blade mid
    hx("#DAE1EB"),  # 11 iron glint
    hx("#9C2A24"),  # 12 war banner crimson
    hx("#D6552E"),  # 13 brazier fire mid
    hx("#FFD26E"),  # 14 brazier flame core
    hx("#6E452B"),  # 15 wood beam / shield
]


def new_img(w: int, h: int, fill: RGBA = (0, 0, 0, 0)) -> Image.Image:
    return Image.new("RGBA", (w, h), fill)


def px(img: Image.Image, x: int, y: int, c: RGBA) -> None:
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((x, y), c)


def rect(img: Image.Image, x0: int, y0: int, x1: int, y1: int, c: RGBA) -> None:
    for y in range(max(0, y0), min(img.height, y1 + 1)):
        for x in range(max(0, x0), min(img.width, x1 + 1)):
            img.putpixel((x, y), c)


def hline(img: Image.Image, x0: int, x1: int, y: int, c: RGBA) -> None:
    rect(img, x0, y, x1, y, c)


def vline(img: Image.Image, x: int, y0: int, y1: int, c: RGBA) -> None:
    rect(img, x, y0, x, y1, c)


def notch_corners(img: Image.Image, outline: RGBA) -> None:
    """Classic 1px chamfer notch on a rectangular RPG panel/button."""
    w, h = img.size
    for cx, cy in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
        px(img, cx, cy, (0, 0, 0, 0))
    for cx, cy in ((1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)):
        px(img, cx, cy, outline)


def draw_rivet(img: Image.Image, x: int, y: int) -> None:
    """3x3 chunky brass corner rivet."""
    rect(img, x, y, x + 2, y + 2, PAL["brass_dk"])
    rect(img, x, y, x + 1, y + 1, PAL["brass"])
    px(img, x, y, PAL["parch"])


def make_bevel_button(w: int, h: int, fill: RGBA, hi: RGBA, sh: RGBA, outline: RGBA,
                      left_bar: RGBA | None = None, rivets: bool = False) -> Image.Image:
    """Chunky notched RPG pixel button with 1px dark outline & 1px inner bevel."""
    img = new_img(w, h)
    rect(img, 0, 0, w - 1, h - 1, outline)
    rect(img, 1, 1, w - 2, h - 2, fill)
    # 1px top/left highlight bevel, 2px bottom shadow for tactile push feel
    hline(img, 1, w - 2, 1, hi)
    vline(img, 1, 1, h - 2, hi)
    hline(img, 1, w - 2, h - 2, sh)
    hline(img, 1, w - 2, h - 3, sh)
    vline(img, w - 2, 1, h - 2, sh)
    # Re-apply outer crisp outline + notch corners
    hline(img, 0, w - 1, 0, outline)
    hline(img, 0, w - 1, h - 1, outline)
    vline(img, 0, 0, h - 1, outline)
    vline(img, w - 1, 0, h - 1, outline)
    notch_corners(img, outline)
    if left_bar is not None:
        rect(img, 1, 2, 3, h - 3, left_bar)
        vline(img, 4, 2, h - 3, outline)
    if rivets and w >= 20 and h >= 16:
        px(img, 3, 3, PAL["brass"])
        px(img, w - 4, 3, PAL["brass"])
        px(img, 3, h - 4, PAL["brass_dk"])
        px(img, w - 4, h - 4, PAL["brass_dk"])
    return img


def make_pressed_button(w: int, h: int, fill: RGBA, sh: RGBA, outline: RGBA,
                        left_bar: RGBA | None = None) -> Image.Image:
    img = new_img(w, h)
    rect(img, 0, 0, w - 1, h - 1, outline)
    rect(img, 1, 1, w - 2, h - 2, fill)
    hline(img, 1, w - 2, 1, sh)
    hline(img, 1, w - 2, 2, sh)
    vline(img, 1, 1, h - 2, sh)
    hline(img, 0, w - 1, 0, outline)
    hline(img, 0, w - 1, h - 1, outline)
    vline(img, 0, 0, h - 1, outline)
    vline(img, w - 1, 0, h - 1, outline)
    notch_corners(img, outline)
    if left_bar is not None:
        rect(img, 1, 2, 3, h - 3, left_bar)
    return img


def make_oak_frame_9s(w: int = 24, h: int = 24) -> Image.Image:
    img = new_img(w, h)
    rect(img, 0, 0, w - 1, h - 1, PAL["ink"])
    rect(img, 1, 1, w - 2, h - 2, PAL["oak"])
    hline(img, 1, w - 2, 1, PAL["oak_lt"])
    vline(img, 1, 1, h - 2, PAL["oak_lt"])
    hline(img, 1, w - 2, h - 2, PAL["oak_dk"])
    vline(img, w - 2, 1, h - 2, PAL["oak_dk"])
    rect(img, 4, 4, w - 5, h - 5, PAL["sea_dk"])
    rect(img, 5, 5, w - 6, h - 6, PAL["sea"])
    notch_corners(img, PAL["ink"])
    return img


def make_ticket_9s(w: int = 20, h: int = 20) -> Image.Image:
    img = new_img(w, h)
    rect(img, 0, 0, w - 1, h - 1, PAL["sea_dk"])
    rect(img, 1, 1, w - 2, h - 2, PAL["sea_mid"])
    hline(img, 1, w - 2, 1, PAL["sea_lt"])
    vline(img, 1, 1, h - 2, PAL["sea_lt"])
    hline(img, 1, w - 2, h - 2, PAL["sea_dk"])
    vline(img, w - 2, 1, h - 2, PAL["sea_dk"])
    notch_corners(img, PAL["sea_dk"])
    return img


def make_parchment_ribbon_9s(w: int = 24, h: int = 20) -> Image.Image:
    img = new_img(w, h)
    rect(img, 0, 0, w - 1, h - 1, PAL["ink"])
    rect(img, 1, 1, w - 2, h - 2, PAL["parch"])
    hline(img, 1, w - 2, h - 2, PAL["parch_dk"])
    hline(img, 1, w - 2, h - 3, PAL["parch_dk"])
    vline(img, w - 2, 1, h - 2, PAL["parch_dk"])
    notch_corners(img, PAL["ink"])
    return img


def build_compass_crest() -> Image.Image:
    """24x24 Astral Compass Rose crest (strict <= 16 colors, zero mixels)."""
    img = new_img(24, 24)
    art = [
        "........................",
        "........OOOOOOOO........",
        "......OOBBBBBBBBOO......",
        ".....OBBbbYYYYbbBBO.....",
        "....OBbYYYNNNNYYYbBO....",
        "...OBbYY..NbbN..YYbBO...",
        "..OBbY....NPPN....YbBO..",
        "..OBY..s..NPPN..s..YBO..",
        ".OBbY..ss.NPPN.ss..YbBO.",
        ".OBY...sssNWWNSss...YBO.",
        ".OBY..SSSSPWWPSSSS..YBO.",
        ".OBYNPPPPPWWWWPPPPPNYBO.",
        ".OBY..SSSSPWWPSSSS..YBO.",
        ".OBY...sssNWWNSss...YBO.",
        ".OBbY..ss.NssN.ss..YbBO.",
        "..OBY..s..NssN..s..YBO..",
        "..OBbY....NssN....YbBO..",
        "...OBbYY..NssN..YYbBO...",
        "....OBbYYYNNNNYYYbBO....",
        ".....OBBbbYYYYbbBBO.....",
        "......OOBBBBBBBBOO......",
        "........OOOOOOOO........",
        "........................",
        "........................",
    ]
    cmap = {
        ".": PAL["trans"],
        "O": PAL["ink"],
        "B": PAL["oak"],
        "b": PAL["oak_lt"],
        "Y": PAL["brass"],
        "N": PAL["sea_dk"],
        "s": PAL["sea_mid"],
        "S": PAL["sea_lt"],
        "P": PAL["peri"],
        "W": PAL["parch"],
    }
    for y, row in enumerate(art):
        for x, ch in enumerate(row):
            px(img, x, y, cmap[ch])
    return img


def _bhash(x: int, y: int, seed: int) -> int:
    v = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    v = ((v ^ (v >> 13)) * 1274126177) & 0xFFFFFFFF
    return (v ^ (v >> 16)) & 0xFF


def build_survival_scene() -> Image.Image:
    """128x64 classic pixel painting: river bend, oak dock, lantern cabin, pines (<= 16 colors, NO text)."""
    W, H = 128, 64
    p = SURV_PAL
    img = new_img(W, H)

    # Stepped dusk sky bands
    for y in range(H):
        if y < 12:
            c = p[0]
        elif y < 22:
            c = p[1]
        else:
            c = p[2]
        hline(img, 0, W - 1, y, c)

    # Soft flat pixel clouds (stepped silhouette)
    for cx, cy, cw in ((16, 8, 22), (82, 6, 26), (104, 15, 16)):
        rect(img, cx, cy, cx + cw, cy + 4, p[3])
        rect(img, cx + 3, cy - 2, cx + cw - 4, cy, p[3])

    # Distant spruce hills silhouette
    for x in range(W):
        hill = int(28 + 3 * math.sin(x * 0.08) + 2 * math.cos(x * 0.21))
        vline(img, x, hill, H - 1, p[4])
    # Pointed spruce trees across background ridge
    for tx, ty, th in ((8, 22, 14), (18, 24, 11), (28, 20, 15), (42, 23, 12),
                       (64, 24, 11), (98, 21, 14), (110, 19, 16), (120, 23, 12)):
        for row in range(th):
            hw = 1 + (row * 5) // th
            if row % 3 == 2:
                hw -= 1
            col = p[4] if row % 2 == 0 else p[5]
            hline(img, tx - hw, tx + hw, ty + row, col)
        vline(img, tx, ty + th, ty + th + 3, p[11])

    # Rolling grass ground plane
    for y in range(34, H):
        for x in range(W):
            col = p[7] if (y < 41 or _bhash(x // 2, y // 2, 7) > 140) else p[6]
            px(img, x, y, col)

    # Winding river from mid-center to bottom-left
    for y in range(38, H):
        t = (y - 38) / (H - 38)
        cx = int(58 - t * 28 + 4 * math.sin(t * 4.0))
        hw = int(5 + t * 18)
        for x in range(cx - hw, cx + hw + 1):
            if 0 <= x < W:
                if x == cx - hw or x == cx + hw:
                    px(img, x, y, p[11])  # muddy bank edge
                elif _bhash(x // 3, y, 11) > 195:
                    px(img, x, y, p[10])  # crisp ripple
                elif abs(x - cx) < hw * 0.65:
                    px(img, x, y, p[9])
                else:
                    px(img, x, y, p[8])

    # Timber fishing dock extending into river
    rect(img, 54, 46, 72, 48, p[12])
    hline(img, 54, 72, 46, p[13])
    for px_x in (56, 63, 70):
        vline(img, px_x, 48, 53, p[11])
    # Warm lantern post on dock end
    vline(img, 56, 40, 46, p[11])
    hline(img, 55, 57, 40, p[15])
    px(img, 55, 41, p[14])
    px(img, 55, 42, p[3])
    # Crisp reflection pixels on river below lantern
    px(img, 55, 50, p[14])
    px(img, 55, 53, p[10])

    # Cozy oak cabin on right meadow bank
    # Walls
    rect(img, 76, 28, 108, 46, p[12])
    for ly in (31, 34, 37, 40, 43):
        hline(img, 76, 108, ly, p[11])
    # Corner oak logs
    vline(img, 76, 28, 46, p[11])
    vline(img, 77, 28, 46, p[13])
    vline(img, 107, 28, 46, p[11])
    vline(img, 108, 28, 46, p[15])
    # Warm pitched timber roof
    for step in range(11):
        hline(img, 72 + step, 112 - step, 28 - step, p[15] if step % 2 == 0 else p[11])
    hline(img, 82, 102, 17, p[15])
    # Chimney + gentle pixel smoke puffs
    rect(img, 99, 14, 103, 21, p[15])
    rect(img, 100, 14, 102, 20, p[11])
    rect(img, 101, 9, 104, 12, p[3])
    rect(img, 105, 5, 109, 7, p[3])
    # Glowing cabin windows & wooden door
    rect(img, 82, 34, 87, 39, p[14])
    rect(img, 83, 35, 86, 38, p[3])
    rect(img, 84, 34, 84, 39, p[11])  # window mullion
    rect(img, 99, 34, 104, 39, p[14])
    rect(img, 100, 35, 103, 38, p[3])
    rect(img, 90, 37, 95, 46, p[15])
    rect(img, 91, 38, 94, 46, p[13])
    px(img, 94, 42, p[14])  # brass handle

    # Stepped grass & oak tree foreground on left
    rect(img, 4, 24, 9, 44, p[11])
    vline(img, 5, 24, 44, p[12])
    rect(img, 0, 14, 16, 26, p[4])
    for y in range(14, 27):
        for x in range(17):
            if _bhash(x, y, 31) > 155:
                px(img, x, y, p[5] if y > 20 else p[6])
    # Crisp 1px grass tuft flowers
    for fx, fy, fc in ((22, 42, p[3]), (72, 54, p[14]), (85, 53, p[3]), (98, 56, p[14]), (116, 51, p[3])):
        px(img, fx, fy, fc)
        px(img, fx, fy + 1, p[6])

    # Subtle crisp 1px dark frame border inside scene
    hline(img, 0, W - 1, 0, p[15])
    hline(img, 0, W - 1, H - 1, p[15])
    vline(img, 0, 0, H - 1, p[15])
    vline(img, W - 1, 0, H - 1, p[15])
    return img


def build_skyblock_scene() -> Image.Image:
    """56x56 classic floating island vignette (<= 16 colors, NO text)."""
    S = 56
    p = SKY_PAL
    img = new_img(S, S)

    for y in range(S):
        hline(img, 0, S - 1, y, p[0] if y < 14 else (p[1] if y < 30 else p[2]))
    # Clouds
    for cx, cy, cw in ((4, 9, 14), (36, 13, 14), (8, 42, 16)):
        rect(img, cx, cy, cx + cw, cy + 3, p[3])
        hline(img, cx + 1, cx + cw - 1, cy + 3, p[4])
        rect(img, cx + 3, cy - 2, cx + cw - 3, cy, p[3])

    # Floating island tapered cobblestone underside
    for y in range(28, 46):
        t = (y - 28) / 18.0
        hw = int(20 * (1.0 - t * 0.72))
        for x in range(28 - hw, 28 + hw + 1):
            col = p[7] if (y > 38 or _bhash(x // 2, y // 2, 19) < 85) else (p[9] if _bhash(x, y, 23) > 175 else p[8])
            px(img, x, y, col)
    # Dirt layer + grass top
    rect(img, 8, 25, 48, 29, p[11])
    for x in range(8, 49):
        if _bhash(x, 27, 5) > 160:
            px(img, x, 28, p[10])
    rect(img, 8, 22, 48, 25, p[13])
    hline(img, 8, 48, 22, p[14])
    hline(img, 8, 48, 25, p[12])

    # Thin pixel waterfall tumbling off center-left edge
    for y in range(24, S - 1):
        for x in range(21, 27):
            col = p[6] if ((y + x) % 4 == 0 or y == 24) else p[5]
            px(img, x, y, col)

    # Starter oak tree on right side
    rect(img, 35, 13, 38, 22, p[11])
    vline(img, 35, 13, 22, p[10])
    rect(img, 28, 5, 46, 15, p[12])
    for y in range(5, 16):
        for x in range(28, 47):
            if _bhash(x, y, 41) > 130:
                px(img, x, y, p[14] if y < 10 else p[13])

    # Starter wooden chest on left side of grass
    rect(img, 12, 17, 19, 22, p[10])
    rect(img, 13, 18, 18, 21, p[15])
    hline(img, 13, 18, 19, p[10])
    px(img, 15, 19, p[3])

    # Distant mini island
    rect(img, 3, 27, 7, 29, p[10])
    hline(img, 3, 7, 27, p[13])

    hline(img, 0, S - 1, 0, p[7])
    hline(img, 0, S - 1, S - 1, p[7])
    vline(img, 0, 0, S - 1, p[7])
    vline(img, S - 1, 0, S - 1, p[7])
    return img


def build_kitpvp_scene() -> Image.Image:
    """56x56 classic sandstone arena & brazier vignette (<= 16 colors, NO text)."""
    S = 56
    p = PVP_PAL
    img = new_img(S, S)

    # Warm dusk sunset bands
    for y in range(S):
        col = p[0] if y < 10 else (p[1] if y < 20 else (p[2] if y < 28 else p[3]))
        hline(img, 0, S - 1, y, col)

    # Distant crimson war banner hanging from left & right towers
    for bx in (6, 44):
        rect(img, bx, 10, bx + 5, 24, p[12])
        hline(img, bx + 2, bx + 3, 14, p[3])
        vline(img, bx + 2, 14, 19, p[3])
        px(img, bx + 2, 24, p[1])
        px(img, bx + 3, 24, p[1])

    # Sandstone arena wall & merlon battlements
    rect(img, 0, 22, S - 1, 37, p[6])
    for mx in range(0, S, 8):
        rect(img, mx, 18, mx + 4, 22, p[7])
        hline(img, mx, mx + 4, 18, p[8])
    for wy in range(25, 37, 4):
        hline(img, 0, S - 1, wy, p[5])
    # Dark arched gate
    rect(img, 22, 27, 33, 37, p[4])
    hline(img, 23, 32, 26, p[4])
    hline(img, 25, 30, 25, p[4])

    # Sandstone floor perspective blocks
    for y in range(38, S):
        for x in range(S):
            col = p[7] if (x + y) % 5 != 0 else p[6]
            if y < 40:
                col = p[8] if _bhash(x, y, 7) > 120 else p[7]
            elif _bhash(x // 2, y // 2, 9) < 40:
                col = p[5]
            px(img, x, y, col)

    # Crossed iron swords with crisp 1px dark outline above sandstone gate
    for i in range(13):
        # Blade 1 (bottom-left to top-right)
        px(img, 19 + i, 33 - i, p[4])
        px(img, 20 + i, 32 - i, p[11] if i > 3 else p[15])
        px(img, 21 + i, 32 - i, p[10] if i > 3 else p[4])
        # Blade 2 (bottom-right to top-left)
        px(img, 36 - i, 33 - i, p[4])
        px(img, 35 - i, 32 - i, p[10] if i > 3 else p[15])
        px(img, 34 - i, 32 - i, p[9] if i > 3 else p[4])
    # Crisp crossguards on sword hilts
    hline(img, 21, 24, 29, p[3])
    hline(img, 31, 34, 29, p[3])
    px(img, 20, 32, p[15])
    px(img, 35, 32, p[15])

    # Twin iron braziers with crisp stepped flames
    for fx in (10, 44):
        rect(img, fx - 3, 41, fx + 3, 45, p[4])
        hline(img, fx - 2, fx + 2, 41, p[9])
        rect(img, fx - 2, 36, fx + 2, 40, p[13])
        rect(img, fx - 1, 34, fx + 1, 39, p[14])
        px(img, fx, 32, p[14])
        px(img, fx - 2, 30, p[13])

    hline(img, 0, S - 1, 0, p[4])
    hline(img, 0, S - 1, S - 1, p[4])
    vline(img, 0, 0, S - 1, p[4])
    vline(img, S - 1, 0, S - 1, p[4])
    return img


def build_atlas_board() -> Image.Image:
    """
    420x218 full Astral Sea & Warm Oak Cartographer's Noticeboard background.
    Exact <= 16 hue-shifted colors (drawn purely from PAL!).
    """
    W, H = 420, 218
    img = new_img(W, H)

    # Outer 2-tier notched Warm Oak timber frame
    rect(img, 0, 0, W - 1, H - 1, PAL["ink"])
    rect(img, 1, 1, W - 2, H - 2, PAL["oak"])
    hline(img, 1, W - 2, 1, PAL["oak_lt"])
    hline(img, 1, W - 2, 2, PAL["oak_lt"])
    vline(img, 1, 1, H - 2, PAL["oak_lt"])
    vline(img, 2, 1, H - 2, PAL["oak_lt"])
    hline(img, 1, W - 2, H - 2, PAL["oak_dk"])
    hline(img, 1, W - 2, H - 3, PAL["oak_dk"])
    vline(img, W - 2, 1, H - 2, PAL["oak_dk"])
    vline(img, W - 3, 1, H - 2, PAL["oak_dk"])
    # Subtle horizontal wood plank grain notches inside outer beam
    for gx in (64, 158, 254, 348):
        vline(img, gx, 3, 7, PAL["oak_dk"])
        vline(img, gx + 14, H - 8, H - 4, PAL["oak_dk"])
    notch_corners(img, PAL["ink"])

    # Left vertical oak navigation rail (x=9..95, y=9..208)
    rect(img, 9, 9, 95, 208, PAL["oak_dk"])
    rect(img, 10, 10, 94, 207, PAL["oak"])
    hline(img, 10, 94, 10, PAL["oak_lt"])
    vline(img, 10, 10, 207, PAL["oak_lt"])
    # Carved rail groove seam separating left rail from astral chart
    rect(img, 95, 9, 99, 208, PAL["ink"])
    rect(img, 96, 10, 98, 207, PAL["oak_dk"])
    # Brass hinge studs along seam
    for hy in (34, 108, 182):
        rect(img, 95, hy, 99, hy + 4, PAL["brass_dk"])
        rect(img, 96, hy + 1, 98, hy + 3, PAL["brass"])
        px(img, 96, hy + 1, PAL["parch"])

    # Dotted brass meridian divider below compass crest on rail
    for dx in range(20, 86, 4):
        rect(img, dx, 48, dx + 1, 48, PAL["brass"])

    # Right main Astral Sea chart canvas (x=100..410, y=9..208)
    rect(img, 100, 9, 410, 208, PAL["sea_dk"])
    rect(img, 101, 10, 409, 207, PAL["sea"])
    hline(img, 101, 409, 10, PAL["sea_lt"])
    vline(img, 101, 10, 207, PAL["sea_lt"])

    # Faint nautical meridian dotted grid lines on the chart (subtle authentic atlas feel!)
    for mx in (152, 204, 255, 306, 358):
        for my in range(16, 204, 6):
            px(img, mx, my, PAL["sea_mid"])
    for my in (47, 94, 130, 168):
        for mx in range(106, 404, 6):
            px(img, mx, my, PAL["sea_mid"])

    # Header aged-parchment ribbon (left)
    rect(img, 108, 15, 256, 39, PAL["ink"])
    rect(img, 109, 16, 255, 38, PAL["parch"])
    hline(img, 109, 255, 37, PAL["parch_dk"])
    hline(img, 109, 255, 38, PAL["parch_dk"])
    # Decorative swallowtail notches on right end of parchment ribbon (with crisp 1px ink outline)
    for ny in range(16, 39):
        d = min(ny - 16, 38 - ny)
        if d < 5:
            cut = 5 - d
            rect(img, 256 - cut + 1, ny, 256, ny, PAL["sea"])
            px(img, 256 - cut, ny, PAL["ink"])
    # Subtle brass tack pin on left end of ribbon
    rect(img, 113, 26, 114, 27, PAL["brass_dk"])
    px(img, 113, 26, PAL["brass"])

    # Header right brass online badge plate
    rect(img, 326, 17, 401, 37, PAL["ink"])
    rect(img, 327, 18, 400, 36, PAL["brass_dk"])
    hline(img, 327, 400, 18, PAL["brass"])
    vline(img, 327, 18, 36, PAL["brass"])
    rect(img, 329, 20, 398, 34, PAL["sea_dk"])
    # Tiny emerald status pip inside badge
    rect(img, 335, 25, 338, 28, PAL["em"])
    px(img, 335, 25, PAL["em_lt"])

    # Dashed brass meridian rule under header
    for dx in range(108, 402, 5):
        hline(img, dx, dx + 2, 46, PAL["brass_dk"])

    # Asymmetric Primary Hero Chart Plate (Survival: x=108..401, y=54..125)
    rect(img, 108, 54, 401, 125, PAL["sea_dk"])
    rect(img, 109, 55, 400, 124, PAL["sea_mid"])
    hline(img, 109, 400, 55, PAL["sea_lt"])
    vline(img, 109, 55, 124, PAL["sea_lt"])
    # Small brass tack pins in top corners
    px(img, 111, 57, PAL["brass"])
    px(img, 398, 57, PAL["brass"])
    px(img, 398, 122, PAL["brass_dk"])

    # Secondary Horizontal Ticket Pair (Skyblock & KitPvP: y=134..201)
    for tx0, tx1 in ((108, 250), (259, 401)):
        rect(img, tx0, 134, tx1, 201, PAL["sea_dk"])
        rect(img, tx0 + 1, 135, tx1 - 1, 200, PAL["sea_mid"])
        hline(img, tx0 + 1, tx1 - 1, 135, PAL["sea_lt"])
        vline(img, tx0 + 1, 135, 200, PAL["sea_lt"])
        px(img, tx0 + 3, 137, PAL["brass"])
        px(img, tx1 - 3, 137, PAL["brass"])

    # 4 chunky corner brass rivets on outer timber frame
    draw_rivet(img, 3, 3)
    draw_rivet(img, W - 6, 3)
    draw_rivet(img, 3, H - 6)
    draw_rivet(img, W - 6, H - 6)
    return img


def build_all_sprites() -> Dict[str, Image.Image]:
    """Generate every pixel sprite & scene (all verified <= 16 colors!)."""
    return {
        "panel_atlas": build_atlas_board(),
        "panel_atlas_9s": make_oak_frame_9s(24, 24),
        "ticket_9s": make_ticket_9s(20, 20),
        "ribbon_9s": make_parchment_ribbon_9s(24, 20),
        "compass_crest": build_compass_crest(),
        "scene_survival": build_survival_scene(),
        "scene_skyblock": build_skyblock_scene(),
        "scene_kitpvp": build_kitpvp_scene(),
        # Left-rail wooden bookmark tabs
        "btn_tab": make_bevel_button(78, 24, PAL["oak"], PAL["oak_lt"], PAL["oak_dk"], PAL["ink"]),
        "btn_tab_hover": make_bevel_button(78, 24, hx("#7D5237"), PAL["parch_dk"], PAL["oak_dk"], PAL["ink"]),
        "btn_tab_active": make_bevel_button(78, 24, PAL["sea_mid"], PAL["sea_lt"], PAL["sea_dk"], PAL["ink"], left_bar=PAL["peri"]),
        "btn_tab_pressed": make_pressed_button(78, 24, PAL["oak_dk"], PAL["ink"], PAL["ink"]),
        # Close button
        "btn_close": make_bevel_button(78, 22, PAL["oak_dk"], PAL["oak"], PAL["ink"], PAL["ink"]),
        "btn_close_hover": make_bevel_button(78, 22, hx("#7A332A"), hx("#B8584B"), PAL["ink"], PAL["ink"]),
        "btn_close_pressed": make_pressed_button(78, 22, hx("#4F201B"), PAL["ink"], PAL["ink"]),
        # Primary Survival Emerald CTA
        "btn_join_emerald": make_bevel_button(142, 20, PAL["em"], PAL["em_lt"], PAL["em_dk"], PAL["ink"], rivets=True),
        "btn_join_emerald_hover": make_bevel_button(142, 20, hx("#6CD65F"), hx("#C2F5B5"), PAL["em_dk"], PAL["ink"], rivets=True),
        "btn_join_emerald_pressed": make_pressed_button(142, 20, PAL["em_dk"], PAL["ink"], PAL["ink"]),
        # Skyblock Astral Periwinkle CTA
        "btn_join_astral": make_bevel_button(75, 20, hx("#3E6FB8"), PAL["peri"], hx("#234375"), PAL["ink"]),
        "btn_join_astral_hover": make_bevel_button(75, 20, hx("#5387D4"), hx("#B5D2FF"), hx("#234375"), PAL["ink"]),
        "btn_join_astral_pressed": make_pressed_button(75, 20, hx("#234375"), PAL["ink"], PAL["ink"]),
        # KitPvP Warm Brass CTA
        "btn_join_brass": make_bevel_button(75, 20, hx("#B37C2A"), PAL["brass"], hx("#694414"), PAL["ink"]),
        "btn_join_brass_hover": make_bevel_button(75, 20, hx("#CF9438"), PAL["parch"], hx("#694414"), PAL["ink"]),
        "btn_join_brass_pressed": make_pressed_button(75, 20, hx("#694414"), PAL["ink"], PAL["ink"]),
    }


def _count_colors(img: Image.Image) -> int:
    pixels = img.get_flattened_data() if hasattr(img, "get_flattened_data") else img.getdata()
    return len({(r, g, b) for r, g, b, a in pixels if a > 0})


def main() -> None:
    out_dir = Path("/tmp/atlas_check")
    out_dir.mkdir(parents=True, exist_ok=True)
    sprites = build_all_sprites()
    for name, img in sprites.items():
        print(f"{name:26s} {img.width:3d}x{img.height:3d}  colors={_count_colors(img)}")
    # Save quick 2x inspection sheet
    sheet = Image.new("RGBA", (880, 560), hx("#0A0E14"))
    sheet.alpha_composite(sprites["panel_atlas"].resize((840, 436), Image.Resampling.NEAREST), (20, 16))
    sheet.alpha_composite(sprites["scene_survival"].resize((256, 128), Image.Resampling.NEAREST), (20, 464))
    sheet.alpha_composite(sprites["scene_skyblock"].resize((112, 112), Image.Resampling.NEAREST), (292, 464))
    sheet.alpha_composite(sprites["scene_kitpvp"].resize((112, 112), Image.Resampling.NEAREST), (420, 464))
    sheet.alpha_composite(sprites["compass_crest"].resize((96, 96), Image.Resampling.NEAREST), (548, 464))
    sheet.save(out_dir / "atlas_check.png")


if __name__ == "__main__":
    main()
