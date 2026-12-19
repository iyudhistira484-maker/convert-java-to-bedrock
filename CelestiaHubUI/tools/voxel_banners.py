#!/usr/bin/env python3
"""
100% original 144x81 (exact 16:9) Minecraft-style pixel-art game-mode banners
for CelestiaHubUI — inspired by the bold card-banner composition of the user's
reference screenshot, with 100% original voxel/pixel art, emblems, and logos.

Zero AI imagery, zero Mojang PNGs copied, zero anti-aliasing, crisp 1:1 pixels.
"""

from __future__ import annotations

import math
from typing import Dict, List, Tuple

from PIL import Image

RGB = Tuple[int, int, int]
RGBA = Tuple[int, int, int, int]


def hx(h: str) -> RGB:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


def mix(a: RGB, b: RGB, t: float) -> RGB:
    t = max(0.0, min(1.0, t))
    return (
        int(round(a[0] + (b[0] - a[0]) * t)),
        int(round(a[1] + (b[1] - a[1]) * t)),
        int(round(a[2] + (b[2] - a[2]) * t)),
    )


def hash2(x: int, y: int, seed: int = 0) -> float:
    n = (x * 374761393 + y * 668265263 + seed * 1274126177) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    n ^= (n >> 16)
    return (n & 0xFFFF) / 65535.0


def px(buf, w: int, h: int, x: int, y: int, c: RGB) -> None:
    if 0 <= x < w and 0 <= y < h:
        buf[x, y] = (*c, 255)


def rect(buf, w: int, h: int, x0: int, y0: int, x1: int, y1: int, c: RGB) -> None:
    for y in range(max(0, y0), min(h, y1 + 1)):
        for x in range(max(0, x0), min(w, x1 + 1)):
            buf[x, y] = (*c, 255)


def noise_rect(buf, w: int, h: int, x0: int, y0: int, x1: int, y1: int,
               c_mid: RGB, c_dark: RGB, c_light: RGB, seed: int = 1) -> None:
    for y in range(max(0, y0), min(h, y1 + 1)):
        for x in range(max(0, x0), min(w, x1 + 1)):
            r = hash2(x, y, seed)
            c = c_dark if r < 0.25 else (c_light if r > 0.78 else c_mid)
            buf[x, y] = (*c, 255)


def draw_sky(buf, w: int, h: int, stops: List[Tuple[float, RGB]], steps: int = 12) -> None:
    for y in range(h):
        t = y / max(1, h - 1)
        col = stops[-1][1]
        for i in range(len(stops) - 1):
            t0, c0 = stops[i]
            t1, c1 = stops[i + 1]
            if t0 <= t <= t1:
                lt = (t - t0) / max(1e-6, t1 - t0)
                lt = round(lt * steps) / float(steps)
                col = mix(c0, c1, lt)
                break
        for x in range(w):
            buf[x, y] = (*col, 255)


def draw_square_sun(buf, w: int, h: int, cx: int, cy: int, core_r: int,
                    c_core: RGB, c_glow1: RGB, c_glow2: RGB) -> None:
    """Minecraft-authentic square glowing sun disk (clean stepped pixel rings, no checker)."""
    for dy in range(-core_r - 4, core_r + 5):
        for dx in range(-core_r - 4, core_r + 5):
            adx, ady = abs(dx), abs(dy)
            d = max(adx, ady)
            if d <= core_r:
                px(buf, w, h, cx + dx, cy + dy, c_core)
            elif d <= core_r + 1:
                px(buf, w, h, cx + dx, cy + dy, c_glow1)
            elif d <= core_r + 3 and adx + ady <= core_r * 2 + 4:
                px(buf, w, h, cx + dx, cy + dy, c_glow2)


def draw_cloud(buf, w: int, h: int, x0: int, y0: int, cw: int, ch: int,
               c_top: RGB, c_sh: RGB) -> None:
    rect(buf, w, h, x0, y0, x0 + cw, y0 + ch, c_top)
    rect(buf, w, h, x0, y0 + ch, x0 + cw, y0 + ch, c_sh)
    if cw >= 10:
        rect(buf, w, h, x0 + 3, y0 - 2, x0 + cw - 4, y0, c_top)


def draw_banner_border(buf, w: int, h: int, outer: RGB, bright: RGB,
                       dark_in: RGB, corner_dot: RGB) -> None:
    """Signature crisp double-bevel colored card frame matching reference style."""
    # Dark outer rim
    rect(buf, w, h, 0, 0, w - 1, 0, hx("#090C10"))
    rect(buf, w, h, 0, h - 1, w - 1, h - 1, hx("#090C10"))
    rect(buf, w, h, 0, 0, 0, h - 1, hx("#090C10"))
    rect(buf, w, h, w - 1, 0, w - 1, h - 1, hx("#090C10"))
    # Bright colored border
    rect(buf, w, h, 1, 1, w - 2, 2, outer)
    rect(buf, w, h, 1, h - 3, w - 2, h - 2, outer)
    rect(buf, w, h, 1, 1, 2, h - 2, outer)
    rect(buf, w, h, w - 3, 1, w - 2, h - 2, outer)
    # 1px top/left bright highlight
    rect(buf, w, h, 1, 1, w - 2, 1, bright)
    rect(buf, w, h, 1, 1, 1, h - 2, bright)
    # 1px dark inner recessed groove
    rect(buf, w, h, 3, 3, w - 4, 3, dark_in)
    rect(buf, w, h, 3, h - 4, w - 4, h - 4, dark_in)
    rect(buf, w, h, 3, 3, 3, h - 4, dark_in)
    rect(buf, w, h, w - 4, 3, w - 4, h - 4, dark_in)
    # Crisp corner pixel highlights
    for cx, cy in [(2, 2), (w - 3, 2), (2, h - 3), (w - 3, h - 3)]:
        px(buf, w, h, cx, cy, corner_dot)
    # Subtle 1px chamfer on outside corners
    for cx, cy in [(0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)]:
        buf[cx, cy] = (0, 0, 0, 0)


# ---------------------------------------------------------------------------
# Bold chunky block-letter logo renderer (authentic Minecraft title-card style!)
# ---------------------------------------------------------------------------

LOGO_FONT: Dict[str, List[str]] = {
    "A": [".#####.", "##...##", "##...##", "#######", "##...##", "##...##", "##...##"],
    "B": ["######.", "##...##", "##...##", "######.", "##...##", "##...##", "######."],
    "C": [".######", "##.....", "##.....", "##.....", "##.....", "##.....", ".######"],
    "E": ["#######", "##.....", "##.....", "#####..", "##.....", "##.....", "#######"],
    "F": ["#######", "##.....", "##.....", "#####..", "##.....", "##.....", "##....."],
    "G": [".######", "##.....", "##.....", "##..###", "##...##", "##...##", ".######"],
    "H": ["##...##", "##...##", "##...##", "#######", "##...##", "##...##", "##...##"],
    "I": ["#####", "..#..", "..#..", "..#..", "..#..", "..#..", "#####"],
    "K": ["##...##", "##..##.", "##.##..", "####...", "##.##..", "##..##.", "##...##"],
    "L": ["##.....", "##.....", "##.....", "##.....", "##.....", "##.....", "#######"],
    "O": [".#####.", "##...##", "##...##", "##...##", "##...##", "##...##", ".#####."],
    "P": ["######.", "##...##", "##...##", "######.", "##.....", "##.....", "##....."],
    "R": ["######.", "##...##", "##...##", "######.", "##.##..", "##..##.", "##...##"],
    "S": [".######", "##.....", "##.....", ".#####.", ".....##", ".....##", "######."],
    "T": ["#######", "..###..", "..###..", "..###..", "..###..", "..###..", "..###.."],
    "U": ["##...##", "##...##", "##...##", "##...##", "##...##", "##...##", ".#####."],
    "V": ["##...##", "##...##", "##...##", "##...##", ".##.##.", "..###..", "...#..."],
    "Y": ["##...##", "##...##", ".##.##.", "..###..", "..###..", "..###..", "..###.."],
}

# Crisp 3x5 micro-font for banner tagline ribbons
MICRO_FONT: Dict[str, List[str]] = {
    "A": [".#.", "#.#", "###", "#.#", "#.#"],
    "B": ["##.", "#.#", "##.", "#.#", "##."],
    "C": [".##", "#..", "#..", "#..", ".##"],
    "D": ["##.", "#.#", "#.#", "#.#", "##."],
    "E": ["###", "#..", "##.", "#..", "###"],
    "F": ["###", "#..", "##.", "#..", "#.."],
    "G": [".##", "#..", "#.#", "#.#", ".##"],
    "H": ["#.#", "#.#", "###", "#.#", "#.#"],
    "I": ["###", ".#.", ".#.", ".#.", "###"],
    "K": ["#.#", "#.#", "##.", "#.#", "#.#"],
    "L": ["#..", "#..", "#..", "#..", "###"],
    "M": ["#...#", "##.##", "#.#.#", "#...#", "#...#"],
    "N": ["#..#", "##.#", "#.##", "#..#", "#..#"],
    "O": [".#.", "#.#", "#.#", "#.#", ".#."],
    "P": ["##.", "#.#", "##.", "#..", "#.."],
    "R": ["##.", "#.#", "##.", "#.#", "#.#"],
    "S": [".##", "#..", ".#.", "..#", "##."],
    "T": ["###", ".#.", ".#.", ".#.", ".#."],
    "U": ["#.#", "#.#", "#.#", "#.#", "###"],
    "V": ["#.#", "#.#", "#.#", "#.#", ".#."],
    "W": ["#.#", "#.#", "###", "###", "#.#"],
    "X": ["#.#", "#.#", ".#.", "#.#", "#.#"],
    " ": ["..", "..", "..", "..", ".."],
    "•": ["...", "...", ".#.", "...", "..."],
}


def measure_logo(text: str, gap: int = 1, sx: int = 1) -> int:
    if not text:
        return 0
    return sum((len(LOGO_FONT[ch][0]) + gap) * sx for ch in text) - gap * sx


def draw_logo(buf, w: int, h: int, x0: int, y0: int, text: str,
              c_top: RGB, c_bot: RGB, c_extrude: RGB, c_outline: RGB,
              gap: int = 1, sx: int = 1, sy: int = 2) -> None:
    """Chunky 3D extruded Minecraft title-card wordmark with full dark outline."""
    # First build mask of foreground pixels
    fg = set()
    cx = x0
    for ch in text:
        rows = LOGO_FONT[ch]
        gw = len(rows[0])
        for ry, row in enumerate(rows):
            for rx, v in enumerate(row):
                if v == "#":
                    for dy in range(sy):
                        for dx in range(sx):
                            fg.add((cx + rx * sx + dx, y0 + ry * sy + dy))
        cx += (gw + gap) * sx

    # 1) Thick dark outline around text + 3px bottom extrusion
    ext = set()
    for x, y in fg:
        for ed in (1, 2, 3):
            ext.add((x, y + ed))
    outline = set()
    all_solid = fg | ext
    for x, y in all_solid:
        for ox in (-1, 0, 1):
            for oy in (-1, 0, 1):
                if (x + ox, y + oy) not in all_solid:
                    outline.add((x + ox, y + oy))

    for x, y in outline:
        px(buf, w, h, x, y, c_outline)
    for x, y in ext:
        if (x, y) not in fg:
            px(buf, w, h, x, y, c_extrude)
    # Crisp vertical white -> soft silver gradient face
    height_px = 7 * sy
    for x, y in fg:
        frac = (y - y0) / max(1, height_px - 1)
        px(buf, w, h, x, y, mix(c_top, c_bot, 1.0 if frac > 0.56 else 0.0))


def measure_micro(text: str) -> int:
    if not text:
        return 0
    return sum(len(MICRO_FONT[ch][0]) + 1 for ch in text) - 1


def draw_micro_ribbon(buf, w: int, h: int, cy: int, text: str,
                      c_bg: RGB, c_border: RGB, c_text: RGB) -> None:
    tw = measure_micro(text)
    rx0 = (w - tw) // 2 - 5
    rx1 = rx0 + tw + 9
    rect(buf, w, h, rx0, cy - 1, rx1, cy + 7, c_border)
    rect(buf, w, h, rx0 + 1, cy, rx1 - 1, cy + 6, c_bg)
    # Clean chamfer dots
    px(buf, w, h, rx0, cy - 1, hx("#0A0D12"))
    px(buf, w, h, rx1, cy - 1, hx("#0A0D12"))
    px(buf, w, h, rx0, cy + 7, hx("#0A0D12"))
    px(buf, w, h, rx1, cy + 7, hx("#0A0D12"))
    cx = (w - tw) // 2
    for ch in text:
        rows = MICRO_FONT[ch]
        for ry, row in enumerate(rows):
            for rx, v in enumerate(row):
                if v == "#":
                    px(buf, w, h, cx + rx, cy + 1 + ry, c_text)
        cx += len(rows[0]) + 1


def draw_pixel_sword_emblem(buf, w: int, h: int, x0: int, y0: int,
                            blade_hi: RGB, blade_mid: RGB, blade_dk: RGB,
                            hilt: RGB, grip: RGB) -> None:
    """Crisp original 16x16 diagonal pixel sword emblem with dark outline."""
    art = [
        "............##oo",
        "...........#BBoo",
        "..........#BMMoo",
        ".........#BMMo..",
        "........#BMMo...",
        ".......#BMMo....",
        "......#BMMo.....",
        "..oo.#BMMo......",
        ".oHooBMMo.......",
        "..oHHMMo........",
        "...oHHo.........",
        "..oGoHo.........",
        ".oGo..oo........",
        "oGo.............",
        "oo..............",
    ]
    cmap = {
        ".": None,
        "o": hx("#0B1014"),
        "#": blade_hi,
        "B": blade_mid,
        "M": blade_dk,
        "H": hilt,
        "G": grip,
    }
    for ry, row in enumerate(art):
        for rx, ch in enumerate(row):
            col = cmap.get(ch)
            if col is not None:
                px(buf, w, h, x0 + rx, y0 + ry, col)


def draw_mini_island_emblem(buf, w: int, h: int, x0: int, y0: int) -> None:
    """Crisp original 16x14 floating grass-island emblem for Skyblock logo."""
    art = [
        "....ooo.........",
        "...oGGGo........",
        "..oGLGLLo.......",
        "...oGGGo........",
        "ooooDDoooooo....",
        "oGGGGGGGGGGoo...",
        "oGLGGLLGGGLGo...",
        "oGDDGGDDGGDGo...",
        ".oDDDDDDDDDo....",
        "..oDSSSDDSo.....",
        "...oSSCSSo......",
        "....oSSSo.......",
        ".....ooo........",
    ]
    cmap = {
        ".": None,
        "o": hx("#0B1220"),
        "G": hx("#4DA637"),
        "L": hx("#80E052"),
        "D": hx("#7D5234"),
        "S": hx("#7F8A9C"),
        "C": hx("#545E6E"),
    }
    for ry, row in enumerate(art):
        for rx, ch in enumerate(row):
            col = cmap.get(ch)
            if col is not None:
                px(buf, w, h, x0 + rx, y0 + ry, col)


def quantize_crisp(img: Image.Image, max_colors: int = 48) -> Image.Image:
    alpha = img.getchannel("A")
    rgb = img.convert("RGB").quantize(colors=max_colors, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE).convert("RGBA")
    rgb.putalpha(alpha)
    return rgb


# ---------------------------------------------------------------------------
# 1. SURVIVAL (144x81) — Lush sunlit forest river + oak trees + SURVIVAL logo
# ---------------------------------------------------------------------------

def build_survival_banner() -> Image.Image:
    w, h = 144, 81
    img = Image.new("RGBA", (w, h), (0, 0, 0, 255))
    buf = img.load()

    # Vivid bright Minecraft daylight sky
    draw_sky(buf, w, h, [
        (0.0, hx("#2B78D4")),
        (0.35, hx("#53A8EC")),
        (0.62, hx("#9CD9F7")),
        (1.0, hx("#BCEB9E")),
    ], steps=10)
    draw_square_sun(buf, w, h, 86, 15, 4, hx("#FFFFFF"), hx("#E5F5FF"), hx("#A8DCFA"))
    draw_cloud(buf, w, h, 26, 11, 20, 4, hx("#FFFFFF"), hx("#C9E2F5"))
    draw_cloud(buf, w, h, 102, 13, 18, 3, hx("#FFFFFF"), hx("#C9E2F5"))

    # Far sunlit emerald rolling forest hills
    for x in range(w):
        hy = 34 + int(3.0 * math.sin(x * 0.065) + 1.5 * math.cos(x * 0.14))
        noise_rect(buf, w, h, x, hy, x, 54, hx("#438C35"), hx("#2D6B29"), hx("#5CA83E"), 7)
        rect(buf, w, h, x, hy, x, hy + 1, hx("#78CC49"))

    # Distant forest canopy silhouettes (right & left framing)
    for tx, ty, tw, th in [(14, 24, 16, 15), (34, 27, 14, 12), (108, 22, 18, 17), (124, 18, 18, 22)]:
        noise_rect(buf, w, h, tx, ty, tx + tw, ty + th, hx("#367D2C"), hx("#1F521E"), hx("#56A83A"), tx)
        rect(buf, w, h, tx + 2, ty, tx + tw - 2, ty + 2, hx("#7AD14B"))

    # Foreground sunlit meadow bank with winding blue river cutting diagonally
    for y in range(44, h):
        river_cx = int(68 - (y - 44) * 1.15 + math.sin(y * 0.25) * 3)
        river_hw = 10 + (y - 44) // 3
        for x in range(w):
            if abs(x - river_cx) <= river_hw:
                # Crystal Minecraft river with sunlit sparkles & darker banks
                if abs(x - river_cx) >= river_hw - 2:
                    c = hx("#7E5B3C") if hash2(x, y, 2) > 0.35 else hx("#5E412A")
                elif (x + y * 2) % 9 == 0:
                    c = hx("#92D8FF")
                else:
                    c = hx("#398BE0") if hash2(x, y, 5) > 0.3 else hx("#2B70C4")
                buf[x, y] = (*c, 255)
            else:
                # Rich grass bank with texture noise & dirt undercut
                r = hash2(x, y, 11)
                if y < 48:
                    c = hx("#86DE54") if r > 0.5 else hx("#64BF3E")
                elif y < 63:
                    c = hx("#52A634") if r > 0.3 else hx("#3D8729")
                else:
                    c = hx("#478A2D") if r > 0.4 else hx("#6E4B2E")
                buf[x, y] = (*c, 255)

    # Prominent Minecraft blocky oak trees framing left & right edges
    # Left tree trunk & layered leaf block clusters (stepped canopy top)
    noise_rect(buf, w, h, 8, 30, 15, 62, hx("#7A5434"), hx("#523721"), hx("#966A43"), 13)
    noise_rect(buf, w, h, 4, 12, 26, 33, hx("#43992E"), hx("#286420"), hx("#6FCF43"), 19)
    noise_rect(buf, w, h, 6, 8, 22, 13, hx("#5CC23B"), hx("#367D28"), hx("#7CE04F"), 21)
    # Right tall oak tree
    noise_rect(buf, w, h, 122, 24, 131, 60, hx("#7A5434"), hx("#523721"), hx("#966A43"), 17)
    noise_rect(buf, w, h, 108, 10, 140, 29, hx("#3D9129"), hx("#245C1C"), hx("#66C93E"), 23)
    noise_rect(buf, w, h, 112, 5, 137, 11, hx("#5CC23B"), hx("#367D28"), hx("#7CE04F"), 25)

    # Blocky dirt grass cliff ledges & golden/red wildflowers
    for lx, ly in [(16, 62), (24, 66), (112, 60), (96, 66), (104, 70)]:
        rect(buf, w, h, lx, ly, lx + 8, ly + 2, hx("#78D94B"))
        noise_rect(buf, w, h, lx, ly + 3, lx + 8, ly + 7, hx("#7B5233"), hx("#573822"), hx("#916341"), lx)
    for fx, fy, fc in [(28, 56, hx("#FFD942")), (40, 62, hx("#FF4D58")), (94, 58, hx("#FFD942")), (126, 68, hx("#FFD942"))]:
        px(buf, w, h, fx, fy, fc)
        px(buf, w, h, fx + 1, fy, fc)
        px(buf, w, h, fx, fy + 1, hx("#3A7D28"))

    # Center subtle dark readability backdrop behind logo (NOT blurry — crisp 1px stepped plate)
    # Wordmark: Emerald Pixel Sword + Bold "SURVIVAL"
    logo_text = "SURVIVAL"
    lw = measure_logo(logo_text, gap=1, sx=1)
    total_w = 18 + lw
    start_x = (w - total_w) // 2
    draw_pixel_sword_emblem(buf, w, h, start_x, 26,
                            hx("#C6FFBA"), hx("#5CE04A"), hx("#2B8F2C"),
                            hx("#E8B949"), hx("#6E4826"))
    draw_logo(buf, w, h, start_x + 19, 25, logo_text,
              c_top=hx("#FFFFFF"), c_bot=hx("#D2F5C8"),
              c_extrude=hx("#22591D"), c_outline=hx("#0A1A0B"),
              gap=1, sx=1, sy=2)
    # Crisp tagline ribbon underneath
    draw_micro_ribbon(buf, w, h, 47, "BUILD • GATHER • SURVIVE",
                      c_bg=hx("#1A4217"), c_border=hx("#5CE04A"), c_text=hx("#E6FFE0"))

    draw_banner_border(buf, w, h, outer=hx("#58C93E"), bright=hx("#9BF56E"),
                       dark_in=hx("#173B12"), corner_dot=hx("#DCFFB8"))
    return quantize_crisp(img, max_colors=48)


# ---------------------------------------------------------------------------
# 2. SKYBLOCK (144x81) — Floating island + waterfall + SKYBLOCK logo
# ---------------------------------------------------------------------------

def build_skyblock_banner() -> Image.Image:
    w, h = 144, 81
    img = Image.new("RGBA", (w, h), (0, 0, 0, 255))
    buf = img.load()

    # Vivid sky-blue daytime backdrop
    draw_sky(buf, w, h, [
        (0.0, hx("#1E6AD1")),
        (0.42, hx("#439CEB")),
        (0.78, hx("#83C9F7")),
        (1.0, hx("#BFE7FC")),
    ], steps=10)
    draw_square_sun(buf, w, h, 30, 18, 5, hx("#FFFFFF"), hx("#E0F4FF"), hx("#99D4FA"))
    draw_cloud(buf, w, h, 50, 14, 24, 4, hx("#FFFFFF"), hx("#BDDCF5"))
    draw_cloud(buf, w, h, 114, 24, 20, 4, hx("#FFFFFF"), hx("#BDDCF5"))
    draw_cloud(buf, w, h, 10, 56, 26, 4, hx("#EEF7FF"), hx("#B4D4F0"))

    # Distant miniature floating grass islets (scale & depth)
    for ix, iy, iw in [(10, 44, 18), (118, 42, 16)]:
        rect(buf, w, h, ix, iy, ix + iw, iy + 2, hx("#69C443"))
        noise_rect(buf, w, h, ix + 1, iy + 3, ix + iw - 1, iy + 6, hx("#7A5336"), hx("#593A23"), hx("#916341"), ix)
        noise_rect(buf, w, h, ix + 4, iy + 7, ix + iw - 4, iy + 11, hx("#7A8596"), hx("#545E6E"), hx("#949FAD"), ix + 3)

    # Large main floating island on lower-right/center (matches iconic Skyblock silhouette!)
    # Jagged tapered stone underside
    for dy, x0, x1 in [
        (0, 72, 130), (4, 75, 127), (8, 79, 123), (12, 83, 119),
        (16, 88, 114), (20, 93, 109), (24, 98, 104),
    ]:
        noise_rect(buf, w, h, x0, 50 + dy, x1, 53 + dy, hx("#7D8594"), hx("#4F5663"), hx("#9AA4B5"), 31 + dy)
    # Dirt layer + grass overhang slab
    noise_rect(buf, w, h, 70, 46, 132, 51, hx("#7C5234"), hx("#593922"), hx("#966542"), 41)
    noise_rect(buf, w, h, 68, 42, 134, 46, hx("#5FB83B"), hx("#3E8C28"), hx("#85DE54"), 43)
    rect(buf, w, h, 68, 42, 134, 43, hx("#87E356"))

    # Lush oak tree rising on right side of island
    noise_rect(buf, w, h, 96, 18, 103, 43, hx("#785232"), hx("#523620"), hx("#966A43"), 51)
    noise_rect(buf, w, h, 83, 6, 118, 22, hx("#449C30"), hx("#25631E"), hx("#70D446"), 53)
    rect(buf, w, h, 86, 5, 114, 9, hx("#85E354"))

    # Wooden chest + mini cobblestone tower/lantern on island top
    rect(buf, w, h, 106, 37, 114, 42, hx("#4D3014"))
    rect(buf, w, h, 107, 38, 113, 41, hx("#C98934"))
    rect(buf, w, h, 109, 39, 111, 40, hx("#FFF0A3"))
    noise_rect(buf, w, h, 117, 34, 123, 42, hx("#7E8796"), hx("#545C69"), hx("#A4AEBD"), 59)
    px(buf, w, h, 120, 32, hx("#FFDA66"))  # glowing torch tip

    # Crystalline waterfall pouring off the island straight to bottom frame
    for y in range(44, h):
        for x in range(86, 98):
            r = hash2(x, y, 67)
            c = hx("#D6F4FF") if (x in (86, 90, 95) and r > 0.4) else (hx("#52B4FF") if r > 0.35 else hx("#2B7DD4"))
            buf[x, y] = (*c, 255)
    rect(buf, w, h, 84, 44, 100, 45, hx("#EBF9FF"))  # splash crest

    # Wordmark: Mini Island Emblem + Bold "SKYBLOCK"
    logo_text = "SKYBLOCK"
    lw = measure_logo(logo_text, gap=1, sx=1)
    total_w = 18 + lw
    start_x = (w - total_w) // 2
    draw_mini_island_emblem(buf, w, h, start_x, 26)
    draw_logo(buf, w, h, start_x + 19, 25, logo_text,
              c_top=hx("#FFFFFF"), c_bot=hx("#C9E7FF"),
              c_extrude=hx("#174D8A"), c_outline=hx("#08192E"),
              gap=1, sx=1, sy=2)
    draw_micro_ribbon(buf, w, h, 47, "BUILD • EXPAND • THRIVE",
                      c_bg=hx("#123663"), c_border=hx("#54B1FF"), c_text=hx("#E3F3FF"))

    draw_banner_border(buf, w, h, outer=hx("#409FF2"), bright=hx("#8DD2FF"),
                       dark_in=hx("#12325C"), corner_dot=hx("#D6F0FF"))
    return quantize_crisp(img, max_colors=48)


# ---------------------------------------------------------------------------
# 3. KITPVP (144x81) — Fiery sunset colosseum + diamond sword + KITPVP logo
# ---------------------------------------------------------------------------

def build_kitpvp_banner() -> Image.Image:
    w, h = 144, 81
    img = Image.new("RGBA", (w, h), (0, 0, 0, 255))
    buf = img.load()

    # Dramatic fiery sunset horizon
    draw_sky(buf, w, h, [
        (0.0, hx("#521B17")),
        (0.32, hx("#A6341C")),
        (0.62, hx("#E36A22")),
        (1.0, hx("#FFC64F")),
    ], steps=10)
    draw_square_sun(buf, w, h, 72, 26, 6, hx("#FFF7D6"), hx("#FFD26E"), hx("#F08A30"))
    draw_cloud(buf, w, h, 16, 12, 22, 3, hx("#9E3524"), hx("#611F1B"))
    draw_cloud(buf, w, h, 108, 13, 24, 3, hx("#9E3524"), hx("#611F1B"))

    # Background stone-brick colosseum wall with crenellations & arches
    for x in range(w):
        crenel = 29 if (x // 7) % 2 == 0 else 33
        noise_rect(buf, w, h, x, crenel, x, 54, hx("#524143"), hx("#36282B"), hx("#705552"), 71)
        if x % 14 < 7:
            px(buf, w, h, x, crenel, hx("#A66042"))  # warm sunset rim light
    # Dark arched gate openings
    for ax in (30, 52, 92, 114):
        rect(buf, w, h, ax - 4, 41, ax + 4, 53, hx("#211417"))
        rect(buf, w, h, ax - 3, 39, ax + 3, 40, hx("#211417"))

    # Left & Right waving crimson war banners clearly visible beside torches
    for bx in (29, 107):
        rect(buf, w, h, bx - 1, 14, bx + 9, 15, hx("#785032"))
        noise_rect(buf, w, h, bx, 16, bx + 8, 36, hx("#B82520"), hx("#7A1617"), hx("#E03F2B"), bx)
        rect(buf, w, h, bx + 3, 20, bx + 5, 29, hx("#F0A93E"))  # gold banner stripe
        rect(buf, w, h, bx + 3, 35, bx + 5, 37, hx("#211417"))  # notched bottom

    # Checkered stone-brick arena battle floor receding toward viewer
    for y in range(52, h):
        for x in range(w):
            tx = (x - w // 2) // max(4, 5 + (y - 52) // 4)
            ty = (y - 52) // 5
            if (tx + ty) % 2 == 0:
                c = hx("#524D52") if hash2(x, y, 81) > 0.35 else hx("#3B373D")
            else:
                c = hx("#695F5F") if hash2(x, y, 83) > 0.35 else hx("#4A4042")
            # Warm orange reflection near torches
            if abs(x - 18) < 18 or abs(x - 126) < 18:
                c = mix(c, hx("#E87524"), 0.25)
            buf[x, y] = (*c, 255)

    # Twin blazing stone pillar braziers framing front edges
    for tx in (14, 120):
        noise_rect(buf, w, h, tx, 42, tx + 9, 64, hx("#544A4E"), hx("#30282C"), hx("#7D6B68"), tx + 5)
        rect(buf, w, h, tx - 1, 40, tx + 10, 42, hx("#786560"))
        # Pixel flames
        rect(buf, w, h, tx + 1, 34, tx + 8, 40, hx("#E84A1A"))
        rect(buf, w, h, tx + 2, 30, tx + 7, 38, hx("#FF9A26"))
        rect(buf, w, h, tx + 3, 32, tx + 6, 36, hx("#FFF29C"))
        px(buf, w, h, tx + 2, 27, hx("#FFC44D"))
        px(buf, w, h, tx + 7, 25, hx("#FFE88A"))

    # Wordmark: Cyan Diamond Sword + Bold "KITPVP"
    logo_text = "KITPVP"
    lw = measure_logo(logo_text, gap=1, sx=1)
    total_w = 19 + lw
    start_x = (w - total_w) // 2
    draw_pixel_sword_emblem(buf, w, h, start_x, 26,
                            hx("#C2FFFF"), hx("#3CD6D6"), hx("#1A8A94"),
                            hx("#F0C14D"), hx("#5E3D22"))
    draw_logo(buf, w, h, start_x + 20, 25, logo_text,
              c_top=hx("#FFFFFF"), c_bot=hx("#FFD6C4"),
              c_extrude=hx("#5E1B16"), c_outline=hx("#1F0908"),
              gap=1, sx=1, sy=2)
    draw_micro_ribbon(buf, w, h, 47, "FIGHT • IMPROVE • DOMINATE",
                      c_bg=hx("#4A1410"), c_border=hx("#F2662E"), c_text=hx("#FFE9DF"))

    draw_banner_border(buf, w, h, outer=hx("#D64B24"), bright=hx("#FF9938"),
                       dark_in=hx("#47130A"), corner_dot=hx("#FFD694"))
    return quantize_crisp(img, max_colors=48)


if __name__ == "__main__":
    import pathlib
    out = pathlib.Path("/tmp/voxel_check")
    out.mkdir(parents=True, exist_ok=True)
    b1 = build_survival_banner()
    b2 = build_skyblock_banner()
    b3 = build_kitpvp_banner()
    sheet = Image.new("RGBA", (144 * 3 + 16, 81 + 8), hx("#0C1017"))
    sheet.paste(b1, (4, 4))
    sheet.paste(b2, (144 + 8, 4))
    sheet.paste(b3, (288 + 12, 4))
    sheet = sheet.resize((sheet.width * 3, sheet.height * 3), Image.Resampling.NEAREST)
    sheet.save(out / "banners_v3.png")
    for name, im in [("survival", b1), ("skyblock", b2), ("kitpvp", b3)]:
        rgb_im = im.convert("RGB")
        n_cols = len(set(rgb_im.get_flattened_data() if hasattr(rgb_im, "get_flattened_data") else rgb_im.getdata()))
        print(f"{name}: {im.size}, colors={n_cols}")
