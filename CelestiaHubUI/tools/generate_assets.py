#!/usr/bin/env python3
"""
Deterministic pixel-art asset, resource-pack, and illustrative preview builder
for CelestiaHubUI (Celestia Nation Hub).

Design rules honored:
- Original "Astral Sea & Warm Oak Atlas" theme (100% distinct from LocoUI).
- Zero AI imagery, zero anti-aliasing, zero blur/glow, nearest-neighbor integer scaling.
- Strict <= 16 hue-shifted colors per individual asset.
- Every UI panel/button ships 9-slice metadata (Bedrock JSON sidecar + Java .png.mcmeta).
- Zero text fonts bundled in packs (Java stays on minecraft:default, Bedrock on Mojangles).
- Zero collisions with CelestiaEarth Java/Bedrock packs.
- Deterministic UUID v4 values (fixed constant UUIDs, reproducible builds).
- Preview PNG uses the EXACT config.yml strings and generated pack PNGs, and is
  explicitly labeled as an illustrative representation (not a live client screenshot).
"""

from __future__ import annotations

import hashlib
import json
import os
import zipfile
from pathlib import Path
from typing import Dict, List, Sequence, Tuple

import yaml
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
REPO_ROOT = ROOT.parent
CONFIG_PATH = ROOT / "src" / "main" / "resources" / "config.yml"
ASSETS_OUT = ROOT / "assets-generated"
MERGE_OUT = ROOT / "merge-snippets"
PREVIEW_OUT = ROOT / "preview"
DIST_OUT = REPO_ROOT / "dist"

JAVA_PACK_NAME = "CelestiaHubUI-Java-RP-v1.0.0.zip"
BEDROCK_PACK_NAME = "CelestiaHubUI-Bedrock-RP-v1.0.0.mcpack"

# Deterministic valid UUID v4s dedicated exclusively to CelestiaHubUI Bedrock RP
BEDROCK_HEADER_UUID = "9c4e7a12-5f3b-4d86-a21e-6c0b8d74e101"
BEDROCK_MODULE_UUID = "4a81d6c5-2e97-4b38-91f4-3e5d7a9c2b02"

RGBA = Tuple[int, int, int, int]


def hex_rgba(h: str, a: int = 255) -> RGBA:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


# ---------------------------------------------------------------------------
# Strict <= 16-color palettes (hue-shifted: cool shadows, warm highlights)
# ---------------------------------------------------------------------------

UI_PALETTE = {
    "ink": hex_rgba("#0B1320"),        # 1 darkest outline
    "sea_deep": hex_rgba("#132232"),   # 2 panel core shadow
    "sea_mid": hex_rgba("#1B3047"),    # 3 panel body
    "sea_hi": hex_rgba("#274463"),     # 4 panel inner bevel highlight
    "oak_dk": hex_rgba("#4B2F20"),     # 5 warm oak shadow
    "oak_mid": hex_rgba("#6E4730"),    # 6 warm oak frame
    "oak_hi": hex_rgba("#8C5D40"),     # 7 warm oak highlight
    "oak_lit": hex_rgba("#B07D56"),    # 8 corner bracket shine
    "parch_dk": hex_rgba("#CBB994"),   # 9 aged parchment shadow
    "parch": hex_rgba("#EFE6D2"),      # 10 parchment highlight
    "peri_dk": hex_rgba("#385A9E"),    # 11 celestial periwinkle shadow
    "peri": hex_rgba("#7AA7FF"),       # 12 celestial periwinkle bright
    "grn_dk": hex_rgba("#245E2A"),     # 13 earth meadow dark
    "grn_mid": hex_rgba("#3D9637"),    # 14 earth meadow mid
    "grn_hi": hex_rgba("#58C14D"),     # 15 earth meadow bright
    "grn_lit": hex_rgba("#92E07E"),    # 16 play button top rim
}

SURVIVAL_PAL = {
    "ink": hex_rgba("#0B1320"),
    "oak_dk": hex_rgba("#4B2F20"),
    "oak_hi": hex_rgba("#8C5D40"),
    "sky_top": hex_rgba("#2B3B6B"),
    "sky_mid": hex_rgba("#5C5F94"),
    "sky_low": hex_rgba("#D68265"),
    "sky_glow": hex_rgba("#F2C96B"),
    "hill_far": hex_rgba("#2D5659"),
    "grass_dk": hex_rgba("#2E6B33"),
    "grass_mid": hex_rgba("#499C3E"),
    "grass_hi": hex_rgba("#7CCC58"),
    "wood_dk": hex_rgba("#5C3A26"),
    "wood_hi": hex_rgba("#9B6B44"),
    "stone": hex_rgba("#7E8A99"),
    "leaf_dk": hex_rgba("#1E4735"),
    "cream": hex_rgba("#F5EAD0"),
}

SKYBLOCK_PAL = {
    "ink": hex_rgba("#0B1320"),
    "oak_dk": hex_rgba("#4B2F20"),
    "oak_hi": hex_rgba("#8C5D40"),
    "sky_top": hex_rgba("#2C5FA8"),
    "sky_mid": hex_rgba("#5292D6"),
    "sky_low": hex_rgba("#9FD4EE"),
    "cloud": hex_rgba("#F2F5FA"),
    "cloud_sh": hex_rgba("#BDD4EA"),
    "water": hex_rgba("#3E8AD6"),
    "water_hi": hex_rgba("#AEE8FA"),
    "grass_dk": hex_rgba("#317534"),
    "grass_hi": hex_rgba("#67C94F"),
    "dirt": hex_rgba("#7A4E32"),
    "stone_dk": hex_rgba("#4A5669"),
    "stone_hi": hex_rgba("#8594A8"),
    "gold": hex_rgba("#D99B43"),
}

KITPVP_PAL = {
    "ink": hex_rgba("#0B1320"),
    "oak_dk": hex_rgba("#4B2F20"),
    "oak_hi": hex_rgba("#8C5D40"),
    "sky_top": hex_rgba("#221C3A"),
    "sky_mid": hex_rgba("#563259"),
    "sky_low": hex_rgba("#C25E44"),
    "stone_dk": hex_rgba("#393F52"),
    "stone_mid": hex_rgba("#5F687D"),
    "stone_hi": hex_rgba("#949EB2"),
    "sand": hex_rgba("#B8986E"),
    "crim_dk": hex_rgba("#8A2736"),
    "crim_hi": hex_rgba("#CF4647"),
    "flame": hex_rgba("#F2B84B"),
    "flame_hi": hex_rgba("#FFF0A8"),
    "peri": hex_rgba("#7AA7FF"),
    "steel": hex_rgba("#D5DFED"),
}


# ---------------------------------------------------------------------------
# Low-level crisp pixel drawing primitives (alpha 0 or 255 only)
# ---------------------------------------------------------------------------

def new_canvas(w: int, h: int, fill: RGBA = (0, 0, 0, 0)) -> Image.Image:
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


def chamfer_clear(img: Image.Image, size: int = 1) -> None:
    w, h = img.size
    for dy in range(size):
        for dx in range(size - dy):
            px(img, dx, dy, (0, 0, 0, 0))
            px(img, w - 1 - dx, dy, (0, 0, 0, 0))
            px(img, dx, h - 1 - dy, (0, 0, 0, 0))
            px(img, w - 1 - dx, h - 1 - dy, (0, 0, 0, 0))


def bayer_band(img: Image.Image, y0: int, y1: int, c_top: RGBA, c_bot: RGBA) -> None:
    """Ordered 2x2 Bayer band dither between two palette colors (no AA)."""
    w = img.width
    mat = ((0, 2), (3, 1))
    span = max(1, y1 - y0)
    for y in range(y0, y1 + 1):
        t = (y - y0) / span
        for x in range(w):
            threshold = (mat[y & 1][x & 1] + 0.5) / 4.0
            img.putpixel((x, y), c_bot if t > threshold else c_top)


# ---------------------------------------------------------------------------
# UI 9-Slice Sprites (strict integer pixel grids)
# ---------------------------------------------------------------------------

def make_panel_hub() -> Image.Image:
    """24x24 Astral Sea & Warm Oak atlas 9-slice panel (slice=6)."""
    p = UI_PALETTE
    w, h = 24, 24
    img = new_canvas(w, h)
    # Base fill
    rect(img, 0, 0, w - 1, h - 1, p["sea_mid"])
    # 1px dark outer frame
    rect(img, 0, 0, w - 1, 0, p["ink"])
    rect(img, 0, h - 1, w - 1, h - 1, p["ink"])
    rect(img, 0, 0, 0, h - 1, p["ink"])
    rect(img, w - 1, 0, w - 1, h - 1, p["ink"])
    # Chamfer outer corners (1px pixel staircase)
    chamfer_clear(img, 1)
    # Re-outline chamfer diagonal pixels
    for cx, cy in [(1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)]:
        px(img, cx, cy, p["ink"])
    # Warm oak inlay ring (thickness 2px)
    hline(img, 2, w - 3, 1, p["oak_hi"])
    hline(img, 2, w - 3, 2, p["oak_mid"])
    vline(img, 1, 2, h - 3, p["oak_hi"])
    vline(img, 2, 2, h - 3, p["oak_mid"])
    hline(img, 2, w - 3, h - 2, p["oak_dk"])
    hline(img, 2, w - 3, h - 3, p["oak_mid"])
    vline(img, w - 2, 2, h - 3, p["oak_dk"])
    vline(img, w - 3, 2, h - 3, p["oak_mid"])
    # Inner dark ink groove
    hline(img, 3, w - 4, 3, p["ink"])
    hline(img, 3, w - 4, h - 4, p["ink"])
    vline(img, 3, 3, h - 4, p["ink"])
    vline(img, w - 4, 3, h - 4, p["ink"])
    # Inner sea bevel
    hline(img, 4, w - 5, 4, p["sea_hi"])
    vline(img, 4, 4, h - 5, p["sea_hi"])
    hline(img, 4, w - 5, h - 5, p["sea_deep"])
    vline(img, w - 5, 4, h - 5, p["sea_deep"])
    # Subtle corner brass/oak atlas brackets inside the 6x6 slice corners
    for x, y in [(2, 2), (w - 3, 2), (2, h - 3), (w - 3, h - 3)]:
        px(img, x, y, p["oak_lit"])
    px(img, 4, 1, p["oak_lit"])
    px(img, w - 5, 1, p["oak_lit"])
    px(img, 1, 4, p["oak_lit"])
    px(img, w - 2, 4, p["oak_dk"])
    return img


def make_card_frame(highlight: bool = False) -> Image.Image:
    """24x24 card frame 9-slice (slice=5)."""
    p = UI_PALETTE
    w, h = 24, 24
    img = new_canvas(w, h)
    rect(img, 0, 0, w - 1, h - 1, p["sea_deep"])
    hline(img, 1, w - 2, 0, p["ink"])
    hline(img, 1, w - 2, h - 1, p["ink"])
    vline(img, 0, 1, h - 2, p["ink"])
    vline(img, w - 1, 1, h - 2, p["ink"])
    chamfer_clear(img, 1)
    top_col = p["peri"] if highlight else p["oak_hi"]
    side_col = p["peri_dk"] if highlight else p["oak_mid"]
    bot_col = p["peri_dk"] if highlight else p["oak_dk"]
    hline(img, 1, w - 2, 1, top_col)
    vline(img, 1, 2, h - 3, side_col)
    hline(img, 1, w - 2, h - 2, bot_col)
    vline(img, w - 2, 2, h - 3, bot_col)
    # Inner bevel
    hline(img, 2, w - 3, 2, p["sea_hi"])
    vline(img, 2, 2, h - 3, p["sea_hi"])
    hline(img, 2, w - 3, h - 3, p["ink"])
    vline(img, w - 3, 2, h - 3, p["ink"])
    # Corner pixel rivets
    for rx, ry in [(1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)]:
        px(img, rx, ry, p["parch"] if highlight else p["oak_lit"])
    return img


def make_bevel_button(base: RGBA, hi: RGBA, shadow: RGBA, rim: RGBA, state: str = "normal") -> Image.Image:
    """20x20 crisp beveled 9-slice button (slice=4)."""
    p = UI_PALETTE
    w, h = 20, 20
    img = new_canvas(w, h)
    if state == "hover":
        fill = hi
        top = rim
        bot = base
    elif state == "pressed":
        fill = shadow
        top = p["ink"]
        bot = base
    else:
        fill = base
        top = hi
        bot = shadow

    rect(img, 0, 0, w - 1, h - 1, fill)
    hline(img, 1, w - 2, 0, p["ink"])
    hline(img, 1, w - 2, h - 1, p["ink"])
    vline(img, 0, 1, h - 2, p["ink"])
    vline(img, w - 1, 1, h - 2, p["ink"])
    chamfer_clear(img, 1)
    # Top/left bevel
    hline(img, 1, w - 2, 1, top)
    vline(img, 1, 1, h - 2, top if state != "pressed" else p["ink"])
    if state != "pressed":
        hline(img, 2, w - 3, 2, rim if state == "hover" else hi)
    # Bottom chunky shadow ledge (2px depth on normal/hover, 1px when pressed)
    hline(img, 1, w - 2, h - 2, bot)
    vline(img, w - 2, 1, h - 2, bot)
    if state != "pressed":
        hline(img, 2, w - 3, h - 3, shadow)
    # Re-apply dark corner outline inside chamfer
    for cx, cy in [(1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)]:
        px(img, cx, cy, p["ink"])
    return img


def make_divider() -> Image.Image:
    """16x3 meridian dotted atlas divider."""
    p = UI_PALETTE
    img = new_canvas(16, 3)
    for x in range(16):
        if x % 4 in (0, 1):
            px(img, x, 1, p["oak_hi"])
            px(img, x, 2, p["ink"])
        elif x % 4 == 2:
            px(img, x, 1, p["oak_lit"])
        else:
            px(img, x, 1, p["sea_deep"])
    return img


def make_hub_crest() -> Image.Image:
    """16x16 original Celestia Nation Hub star-compass crest (non-vanilla emblem)."""
    p = UI_PALETTE
    img = new_canvas(16, 16)
    art = [
        "......oooo......",
        "....ooPPPPoo....",
        "...oPPssssPPo...",
        "..oPssGGGGssPo..",
        ".oPsGGssssGGsPo.",
        ".oPsGssTTssGsPo.",
        "oPssGsTLLTsGssPo",
        "oPssGLTTTTLGssPo",
        "oPssGLTTTTLGssPo",
        "oPssGsTLLTsGssPo",
        ".oPsGssTTssGsPo.",
        ".oPsGGssssGGsPo.",
        "..oPssGGGGssPo..",
        "...oPPssssPPo...",
        "....ooPPPPoo....",
        "......oooo......",
    ]
    cmap = {
        ".": (0, 0, 0, 0),
        "o": p["ink"],
        "P": p["oak_hi"],
        "s": p["sea_deep"],
        "G": p["oak_lit"],
        "T": p["peri"],
        "L": p["parch"],
    }
    for y, row in enumerate(art):
        for x, ch in enumerate(row):
            img.putpixel((x, y), cmap[ch])
    return img


# ---------------------------------------------------------------------------
# 3 Original Hand-Authored Pixel-Art Banners (120x60, strict <=16 colors)
# ---------------------------------------------------------------------------

def draw_banner_frame(img: Image.Image, ink: RGBA, oak_dk: RGBA, oak_hi: RGBA) -> None:
    """Consistent 2px chamfered atlas frame shared by all 3 banners."""
    w, h = img.size
    hline(img, 0, w - 1, 0, ink)
    hline(img, 0, w - 1, h - 1, ink)
    vline(img, 0, 0, h - 1, ink)
    vline(img, w - 1, 0, h - 1, ink)
    hline(img, 1, w - 2, 1, oak_hi)
    vline(img, 1, 1, h - 2, oak_hi)
    hline(img, 1, w - 2, h - 2, oak_dk)
    vline(img, w - 2, 1, h - 2, oak_dk)
    # 1px corner chamfer clear + inner ink corner dots
    chamfer_clear(img, 1)
    for cx, cy in [(1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)]:
        px(img, cx, cy, ink)


def make_survival_banner() -> Image.Image:
    """120x60 Survival scene: twilight hills, pine grove, cozy oak cabin, campfire."""
    c = SURVIVAL_PAL
    img = new_canvas(120, 60)
    # Sky bands with Bayer ordered dither
    bayer_band(img, 0, 14, c["sky_top"], c["sky_mid"])
    bayer_band(img, 15, 28, c["sky_mid"], c["sky_low"])
    bayer_band(img, 29, 38, c["sky_low"], c["sky_glow"])
    # Pixel stars
    for sx, sy in [(14, 7), (28, 11), (47, 6), (76, 9), (98, 7), (108, 13), (62, 12)]:
        px(img, sx, sy, c["cream"])
    px(img, 28, 10, c["sky_glow"])
    # Crescent moon (crisp pixels)
    for mx, my in [(92, 12), (93, 12), (94, 12), (91, 13), (92, 13), (90, 14), (91, 14),
                   (90, 15), (91, 15), (90, 16), (91, 16), (91, 17), (92, 17), (92, 18), (93, 18), (94, 18)]:
        px(img, mx, my, c["cream"])
    # Setting sun disk glow bar behind far hill
    rect(img, 50, 27, 66, 35, c["sky_glow"])
    rect(img, 52, 25, 64, 26, c["sky_glow"])
    rect(img, 54, 24, 62, 24, c["cream"])

    # Far hills silhouette
    for x in range(120):
        hill_y = 33 + ((x * 7 + 11) % 5) // 2
        if 10 <= x <= 42:
            hill_y -= min(6, (x - 10) // 3, (42 - x) // 3)
        if 72 <= x <= 112:
            hill_y -= min(8, (x - 72) // 3, (112 - x) // 3)
        vline(img, x, hill_y, 59, c["hill_far"])

    # Mid meadow ground
    for x in range(120):
        gy = 38 + (1 if (x // 12) % 2 == 0 else 0)
        vline(img, x, gy, 42, c["grass_hi"])
        vline(img, x, gy + 3, 49, c["grass_mid"])
        vline(img, x, 50, 59, c["grass_dk"])

    # Pine trees left & right
    def draw_pine(cx: int, base_y: int, h: int, shade: RGBA, hi: RGBA) -> None:
        rect(img, cx - 1, base_y - 4, cx + 1, base_y, c["wood_dk"])
        for row in range(h):
            ty = base_y - 4 - row
            half = max(1, ((h - row) * 3) // 5 + (1 if row % 3 == 0 else 0))
            hline(img, cx - half, cx, ty, shade)
            hline(img, cx + 1, cx + half, ty, hi)
        px(img, cx, base_y - 5 - h, hi)

    draw_pine(14, 44, 18, c["leaf_dk"], c["grass_dk"])
    draw_pine(26, 46, 14, c["leaf_dk"], c["grass_mid"])
    draw_pine(96, 45, 19, c["leaf_dk"], c["grass_dk"])
    draw_pine(108, 47, 13, c["leaf_dk"], c["grass_mid"])

    # Cozy Minecraft-style oak cabin centerpiece
    # Foundation stone
    rect(img, 41, 46, 75, 49, c["stone"])
    # Walls
    rect(img, 42, 34, 74, 46, c["wood_hi"])
    rect(img, 62, 34, 74, 46, c["wood_dk"])  # shaded side
    # Horizontal log plank lines
    for ly in (36, 39, 42, 45):
        hline(img, 42, 61, ly, c["wood_dk"])
        hline(img, 62, 74, ly, c["ink"])
    # Vertical oak corner pillars
    vline(img, 42, 34, 46, c["wood_dk"])
    vline(img, 61, 34, 46, c["wood_dk"])
    vline(img, 74, 34, 46, c["ink"])
    # Stepped pixel pitched roof
    for step in range(9):
        y = 33 - step
        x0 = 39 + step
        x1 = 77 - step
        hline(img, x0, x1, y, c["oak_dk"])
        hline(img, x0, min(61, x1), y, c["oak_hi"])
        px(img, x0, y, c["wood_hi"])
    # Stone chimney + crisp smoke puffs
    rect(img, 66, 20, 70, 29, c["stone"])
    vline(img, 70, 20, 29, c["ink"])
    for sm in [(68, 17, 2), (70, 14, 2), (73, 11, 1)]:
        rect(img, sm[0], sm[1], sm[0] + sm[2], sm[1] + 1, c["cream"])
    # Door & warm glowing windows + cozy wall lantern
    rect(img, 48, 39, 53, 46, c["ink"])
    rect(img, 49, 40, 52, 45, c["oak_dk"])
    px(img, 51, 43, c["sky_glow"])
    px(img, 46, 40, c["sky_glow"])  # wall lantern beside door
    px(img, 46, 41, c["sky_low"])
    # Front window
    rect(img, 55, 37, 59, 41, c["ink"])
    rect(img, 56, 38, 58, 40, c["sky_glow"])
    px(img, 57, 39, c["cream"])
    # Side window
    rect(img, 66, 37, 70, 41, c["ink"])
    rect(img, 67, 38, 69, 40, c["sky_glow"])

    # Cobblestone stepping path
    for sx, sy, sw in [(47, 49, 6), (45, 52, 8), (42, 55, 9)]:
        rect(img, sx, sy, sx + sw, sy + 1, c["stone"])
        px(img, sx + 1, sy, c["cream"])

    # Campfire right foreground
    rect(img, 81, 49, 86, 51, c["wood_dk"])
    rect(img, 82, 46, 85, 49, c["sky_low"])
    rect(img, 83, 45, 84, 48, c["sky_glow"])
    px(img, 83, 44, c["cream"])
    # Grass tufts
    for tx, ty in [(18, 53), (33, 52), (65, 53), (95, 54), (105, 52)]:
        px(img, tx, ty, c["grass_hi"])
        px(img, tx + 2, ty - 1, c["grass_hi"])
        px(img, tx + 1, ty, c["grass_mid"])

    draw_banner_frame(img, c["ink"], c["oak_dk"], c["oak_hi"])
    return img


def make_skyblock_banner() -> Image.Image:
    """120x60 Skyblock scene: floating grassy island, oak tree, chest, waterfall, distant isle."""
    c = SKYBLOCK_PAL
    img = new_canvas(120, 60)
    # Bright daylight sky bands
    bayer_band(img, 0, 22, c["sky_top"], c["sky_mid"])
    bayer_band(img, 23, 48, c["sky_mid"], c["sky_low"])
    rect(img, 0, 49, 119, 59, c["sky_low"])

    # Crisp blocky pixel clouds
    def draw_cloud(x0: int, y0: int, w: int, h: int) -> None:
        rect(img, x0, y0, x0 + w, y0 + h, c["cloud"])
        hline(img, x0, x0 + w, y0 + h, c["cloud_sh"])
        rect(img, x0 + 4, y0 - 2, x0 + w - 5, y0, c["cloud"])

    draw_cloud(8, 10, 22, 4)
    draw_cloud(84, 13, 26, 4)
    draw_cloud(14, 45, 18, 3)
    draw_cloud(94, 42, 16, 3)

    # Distant miniature floating island (right)
    rect(img, 91, 27, 103, 29, c["grass_hi"])
    hline(img, 91, 103, 29, c["grass_dk"])
    rect(img, 92, 30, 102, 32, c["dirt"])
    rect(img, 94, 33, 100, 35, c["stone_hi"])
    rect(img, 96, 36, 98, 37, c["stone_dk"])
    # Tiny tree on distant isle
    rect(img, 96, 24, 97, 26, c["dirt"])
    rect(img, 94, 21, 99, 24, c["grass_dk"])
    rect(img, 95, 20, 98, 22, c["grass_hi"])

    # Main floating island underside (tapered stone & dirt silhouette)
    # Stone crags bottom
    for y, x0, x1 in [
        (31, 34, 83),
        (32, 35, 82),
        (33, 36, 81),
        (34, 37, 80),
        (35, 39, 78),
        (36, 41, 76),
        (37, 44, 73),
        (38, 46, 70),
        (39, 49, 68),
        (40, 51, 65),
        (41, 53, 63),
        (42, 55, 61),
        (43, 56, 60),
        (44, 57, 59),
    ]:
        for x in range(x0, x1 + 1):
            col = c["dirt"] if y <= 33 else (c["stone_hi"] if (x < 60 and (x + y) % 3 != 0) else c["stone_dk"])
            if y == 34 and (x * 3) % 5 == 0:
                col = c["dirt"]
            px(img, x, y, col)
    # Dark rim on bottom-right edge of island for crisp depth
    vline(img, 83, 28, 31, c["ink"])
    rect(img, 76, 35, 78, 35, c["ink"])
    rect(img, 63, 40, 65, 40, c["ink"])
    rect(img, 57, 45, 59, 45, c["ink"])

    # Grass top slab (flat Minecraft blocky lip with clean turf dithering)
    rect(img, 33, 25, 83, 28, c["grass_hi"])
    for x in range(33, 84):
        drip = 29 + ((x * 5) % 2)
        vline(img, x, 28, drip, c["grass_dk"])
        if x % 5 == 0:
            px(img, x, 27, c["grass_dk"])
    hline(img, 33, 83, 25, c["grass_hi"])

    # Tiny cobblestone generator pool + wooden chest on island
    rect(img, 57, 26, 67, 28, c["stone_dk"])
    rect(img, 58, 26, 66, 27, c["water"])
    hline(img, 59, 64, 26, c["water_hi"])
    # Chest
    rect(img, 70, 21, 76, 25, c["ink"])
    rect(img, 71, 22, 75, 24, c["gold"])
    hline(img, 71, 75, 23, c["dirt"])
    px(img, 73, 23, c["cloud"])  # latch

    # Waterfall pouring off front-left edge into void
    rect(img, 60, 27, 65, 57, c["water"])
    for y in range(28, 57):
        if y % 3 == 0:
            px(img, 61, y, c["water_hi"])
        if (y + 1) % 4 == 0:
            px(img, 64, y, c["water_hi"])
        px(img, 60, y, c["water_hi"])
    # Splash mist pixels at top lip
    hline(img, 59, 66, 27, c["cloud"])

    # Iconic Oak Tree (left side of island)
    rect(img, 43, 15, 46, 26, c["dirt"])
    vline(img, 46, 15, 26, c["ink"])
    vline(img, 43, 16, 25, c["oak_hi"])
    # Layered leafy canopy
    rect(img, 36, 9, 53, 16, c["grass_dk"])
    rect(img, 38, 6, 51, 14, c["grass_hi"])
    rect(img, 40, 4, 49, 7, c["grass_hi"])
    # Shaded lower leaf pixels
    for lx in range(36, 54):
        if lx % 2 == 0:
            px(img, lx, 16, c["grass_dk"])
        if lx >= 48:
            vline(img, lx, 9, 15, c["grass_dk"])
    # Subtle sun sparkles in leaf canopy
    for sx, sy in [(41, 6), (44, 8), (47, 7), (40, 11)]:
        px(img, sx, sy, c["cloud"])

    # Hanging bottom pixel pebbles in sky
    for rx, ry in [(47, 45), (71, 41), (53, 49)]:
        px(img, rx, ry, c["stone_dk"])

    draw_banner_frame(img, c["ink"], c["oak_dk"], c["oak_hi"])
    return img


def make_kitpvp_banner() -> Image.Image:
    """120x60 KitPvP scene: stone colosseum battlements, waving banners, braziers, crossed blades emblem."""
    c = KITPVP_PAL
    img = new_canvas(120, 60)
    # Dramatic dusk sky bands
    bayer_band(img, 0, 16, c["sky_top"], c["sky_mid"])
    bayer_band(img, 17, 34, c["sky_mid"], c["sky_low"])
    rect(img, 0, 35, 119, 59, c["stone_dk"])

    # Distant colosseum ring wall silhouette
    for x in range(120):
        crenel = 25 if (x // 6) % 2 == 0 else 28
        vline(img, x, crenel, 41, c["stone_dk"])
        if x % 12 < 6:
            hline(img, x, x, crenel, c["stone_hi"])
    # Archway openings in arena background
    for ax in (16, 36, 80, 100):
        rect(img, ax - 3, 33, ax + 3, 40, c["sky_top"])
        rect(img, ax - 2, 31, ax + 2, 32, c["sky_top"])

    # Central elevated battle gate / keep wall
    rect(img, 45, 17, 74, 42, c["stone_mid"])
    for x in range(45, 75):
        if ((x - 45) // 5) % 2 == 0:
            rect(img, x, 13, x, 16, c["stone_mid"])
            px(img, x, 13, c["stone_hi"])
    # Stone brick horizontal courses
    for by in (21, 26, 31, 36):
        hline(img, 45, 74, by, c["stone_dk"])
    vline(img, 45, 17, 42, c["ink"])
    vline(img, 74, 17, 42, c["ink"])

    # Crossed pixel blades emblem on central shield plaque (non-item wall crest!)
    rect(img, 51, 20, 68, 37, c["ink"])
    rect(img, 52, 21, 67, 36, c["crim_dk"])
    rect(img, 53, 22, 66, 35, c["crim_hi"])
    # Diagonal steel crossed blades
    for i in range(10):
        px(img, 55 + i, 24 + i, c["steel"])
        px(img, 55 + i, 25 + i, c["stone_hi"])
        px(img, 64 - i, 24 + i, c["steel"])
        px(img, 64 - i, 25 + i, c["stone_hi"])
    # Crossguards
    rect(img, 54, 31, 57, 32, c["flame"])
    rect(img, 62, 31, 65, 32, c["flame"])

    # Hanging faction banners flanking the keep (crimson & celestial periwinkle)
    def draw_banner(x0: int, y0: int, base: RGBA, hi: RGBA) -> None:
        hline(img, x0 - 1, x0 + 5, y0, c["oak_hi"])
        rect(img, x0, y0 + 1, x0 + 4, y0 + 14, base)
        vline(img, x0, y0 + 1, y0 + 13, hi)
        px(img, x0 + 2, y0 + 14, c["ink"])
        px(img, x0 + 1, y0 + 15, base)
        px(img, x0 + 3, y0 + 15, base)
        px(img, x0 + 2, y0 + 6, c["flame"])

    draw_banner(28, 22, c["crim_dk"], c["crim_hi"])
    draw_banner(86, 22, c["stone_mid"], c["peri"])

    # Arena sandstone battle floor with crisp stone flagstones
    for y in range(42, 60):
        for x in range(120):
            tile_x = (x + (y // 4) * 5) % 10
            if y == 42:
                col = c["stone_hi"]
            elif y % 4 == 0 or tile_x == 0:
                col = c["stone_dk"]
            elif (x // 10 + y // 4) % 3 == 0:
                col = c["sand"]
            else:
                col = c["stone_mid"]
            px(img, x, y, col)

    # Recessed inlaid crimson & sandstone duel dais on arena floor
    rect(img, 39, 47, 80, 55, c["stone_dk"])
    rect(img, 40, 48, 79, 54, c["crim_dk"])
    rect(img, 42, 49, 77, 53, c["sand"])
    for rx in (42, 77):
        px(img, rx, 49, c["crim_hi"])
        px(img, rx, 53, c["crim_hi"])
    hline(img, 43, 76, 48, c["crim_hi"])
    hline(img, 43, 76, 54, c["crim_hi"])
    rect(img, 58, 50, 61, 52, c["crim_dk"])
    px(img, 59, 51, c["flame"])
    px(img, 60, 51, c["flame"])

    # Twin blazing stone braziers
    def draw_brazier(cx: int, base_y: int) -> None:
        rect(img, cx - 3, base_y - 5, cx + 3, base_y, c["stone_mid"])
        rect(img, cx - 4, base_y - 6, cx + 4, base_y - 5, c["stone_hi"])
        hline(img, cx - 3, cx + 3, base_y, c["ink"])
        # Pixel flame
        rect(img, cx - 2, base_y - 9, cx + 2, base_y - 6, c["crim_hi"])
        rect(img, cx - 1, base_y - 11, cx + 1, base_y - 7, c["flame"])
        px(img, cx, base_y - 12, c["flame"])
        px(img, cx, base_y - 9, c["flame_hi"])
        # Ember sparks
        px(img, cx - 2, base_y - 13, c["flame"])
        px(img, cx + 2, base_y - 14, c["flame_hi"])

    draw_brazier(16, 49)
    draw_brazier(103, 49)

    draw_banner_frame(img, c["ink"], c["oak_dk"], c["oak_hi"])
    return img


# ---------------------------------------------------------------------------
# Metadata Writers (Java .png.mcmeta + Bedrock sidecar .json)
# ---------------------------------------------------------------------------

def java_nineslice_mcmeta(w: int, h: int, border: int) -> dict:
    return {
        "gui": {
            "scaling": {
                "type": "nine_slice",
                "width": w,
                "height": h,
                "border": {
                    "left": border,
                    "top": border,
                    "right": border,
                    "bottom": border,
                },
            }
        }
    }


def bedrock_nineslice_json(w: int, h: int, border: int) -> dict:
    return {
        "nineslice_size": border,
        "base_size": [w, h],
    }


# ---------------------------------------------------------------------------
# Bedrock ui/server_form.json (non-destructive modifications + tag isolation)
# ---------------------------------------------------------------------------

def build_bedrock_server_form(games_tag: str = "§c§h§u§b", sub_tag: str = "§c§h§u§i", play_label: str = "Play") -> dict:
    """
    Isolated Bedrock JSON UI routing ONLY CelestiaHubUI forms:
    - Games selector: #title_text contains `§c§h§u§b`
    - Info / Links:   #title_text contains `§c§h§u§i`
    All other server/plugin forms keep vanilla `long_form` untouched.
    Uses non-destructive `modifications` (`insert_back`) on `main_screen_content`
    and `long_form` (zero wholesale replacement of vanilla `server_form.json`).
    Native Mojangles font ONLY (no custom `font_type`).
    """

    def make_card(index: int, banner_texture: str, card_id: str) -> dict:
        return {
            card_id: {
                "type": "image",
                "texture": "textures/ui/celestiahub/card_frame",
                "size": ["fill", "100%"],
                "layer": 4,
                "controls": [
                    {
                        "card_stack": {
                            "type": "stack_panel",
                            "orientation": "vertical",
                            "size": ["100% - 10px", "100% - 10px"],
                            "anchor_from": "center",
                            "anchor_to": "center",
                            "controls": [
                                {
                                    "banner": {
                                        "type": "image",
                                        "texture": banner_texture,
                                        "size": ["100%", 64],
                                        "keep_ratio": True,
                                        "layer": 5,
                                    }
                                },
                                {
                                    "gap_a": {
                                        "type": "panel",
                                        "size": ["100%", 5],
                                    }
                                },
                                {
                                    "text_col": {
                                        "type": "stack_panel",
                                        "orientation": "vertical",
                                        "size": ["100%", "fill"],
                                        "collection_name": "form_buttons",
                                        "controls": [
                                            {
                                                "card_label": {
                                                    "type": "label",
                                                    "collection_index": index,
                                                    "size": ["100%", "100%"],
                                                    "text": "#form_button_text",
                                                    "text_alignment": "center",
                                                    "color": [0.937, 0.902, 0.824],
                                                    "shadow": True,
                                                    "font_scale_factor": 0.9,
                                                    "layer": 6,
                                                    "bindings": [
                                                        {
                                                            "binding_name": "#form_button_text",
                                                            "binding_type": "collection",
                                                            "binding_collection_name": "form_buttons",
                                                        }
                                                    ],
                                                }
                                            }
                                        ],
                                    }
                                },
                                {
                                    "gap_b": {
                                        "type": "panel",
                                        "size": ["100%", 4],
                                    }
                                },
                                {
                                    "play_btn_col": {
                                        "type": "stack_panel",
                                        "orientation": "vertical",
                                        "size": ["100%", 24],
                                        "collection_name": "form_buttons",
                                        "controls": [
                                            {
                                                f"play_button_{index}@server_form.celestiahub_play_button": {
                                                    "collection_index": index,
                                                    "$play_text": play_label,
                                                }
                                            }
                                        ],
                                    }
                                },
                            ],
                        }
                    }
                ],
            }
        }

    def make_nav_tab(index: int, tab_id: str, active: bool) -> dict:
        template = "server_form.celestiahub_nav_button_active" if active else "server_form.celestiahub_nav_button"
        return {
            f"{tab_id}_col": {
                "type": "stack_panel",
                "orientation": "horizontal",
                "size": ["100%c", 20],
                "collection_name": "form_buttons",
                "controls": [
                    {
                        f"{tab_id}@{template}": {
                            "collection_index": index,
                        }
                    }
                ],
            }
        }

    return {
        "namespace": "server_form",
        "main_screen_content": {
            "modifications": [
                {
                    "array_name": "controls",
                    "operation": "insert_back",
                    "value": [
                        {
                            "celestiahub_server_form_factory": {
                                "type": "panel",
                                "size": ["100%", "100%"],
                                "factory": {
                                    "name": "server_form_factory",
                                    "control_ids": {
                                        "long_form": "@server_form.celestiahub_long_form_router"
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
                        {
                            "binding_name": "#title_text"
                        },
                        {
                            "binding_type": "view",
                            "source_property_name": f"((#title_text - '{games_tag}' - '{sub_tag}') = #title_text)",
                            "target_property_name": "#visible",
                        },
                    ],
                }
            ]
        },
        "celestiahub_play_button": {
            "type": "button",
            "size": ["100%", 24],
            "layer": 6,
            "focus_enabled": True,
            "focus_magnet_enabled": True,
            "focus_wrap_enabled": True,
            "default_control": "default",
            "hover_control": "hover",
            "pressed_control": "pressed",
            "$play_text|default": play_label,
            "button_mappings": [
                {
                    "from_button_id": "button.menu_select",
                    "to_button_id": "button.form_button_click",
                    "mapping_type": "pressed",
                },
                {
                    "from_button_id": "button.menu_ok",
                    "to_button_id": "button.form_button_click",
                    "mapping_type": "focused",
                },
            ],
            "bindings": [
                {
                    "binding_type": "collection_details",
                    "binding_collection_name": "form_buttons",
                }
            ],
            "controls": [
                {
                    "default": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_play",
                        "size": ["100%", "100%"],
                        "controls": [
                            {
                                "label": {
                                    "type": "label",
                                    "text": "$play_text",
                                    "color": [0.937, 0.902, 0.824],
                                    "shadow": True,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "offset": [0, -1],
                                    "layer": 7,
                                }
                            }
                        ],
                    }
                },
                {
                    "hover": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_play_hover",
                        "size": ["100%", "100%"],
                        "controls": [
                            {
                                "label": {
                                    "type": "label",
                                    "text": "$play_text",
                                    "color": [1.0, 1.0, 1.0],
                                    "shadow": True,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "offset": [0, -1],
                                    "layer": 7,
                                }
                            }
                        ],
                    }
                },
                {
                    "pressed": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_play_pressed",
                        "size": ["100%", "100%"],
                        "controls": [
                            {
                                "label": {
                                    "type": "label",
                                    "text": "$play_text",
                                    "color": [0.80, 0.725, 0.58],
                                    "shadow": False,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "offset": [1, 1],
                                    "layer": 7,
                                }
                            }
                        ],
                    }
                },
            ],
        },
        "celestiahub_nav_button": {
            "type": "button",
            "size": [40, 18],
            "layer": 6,
            "focus_enabled": True,
            "focus_magnet_enabled": True,
            "focus_wrap_enabled": True,
            "default_control": "default",
            "hover_control": "hover",
            "pressed_control": "pressed",
            "button_mappings": [
                {
                    "from_button_id": "button.menu_select",
                    "to_button_id": "button.form_button_click",
                    "mapping_type": "pressed",
                },
                {
                    "from_button_id": "button.menu_ok",
                    "to_button_id": "button.form_button_click",
                    "mapping_type": "focused",
                },
            ],
            "bindings": [
                {
                    "binding_name": "#form_button_text",
                    "binding_type": "collection",
                    "binding_collection_name": "form_buttons",
                },
                {
                    "binding_type": "collection_details",
                    "binding_collection_name": "form_buttons",
                },
                {
                    "binding_type": "view",
                    "source_property_name": "(not (#form_button_text = ''))",
                    "target_property_name": "#visible",
                },
            ],
            "controls": [
                {
                    "default": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_nav",
                        "size": ["100%", "100%"],
                        "controls": [
                            {
                                "tab_label": {
                                    "type": "label",
                                    "text": "#form_button_text",
                                    "color": [0.796, 0.725, 0.58],
                                    "shadow": True,
                                    "font_scale_factor": 0.85,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "layer": 7,
                                    "bindings": [
                                        {
                                            "binding_name": "#form_button_text",
                                            "binding_type": "collection",
                                            "binding_collection_name": "form_buttons",
                                        }
                                    ],
                                }
                            }
                        ],
                    }
                },
                {
                    "hover": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_nav_hover",
                        "size": ["100%", "100%"],
                        "controls": [
                            {
                                "tab_label": {
                                    "type": "label",
                                    "text": "#form_button_text",
                                    "color": [0.937, 0.902, 0.824],
                                    "shadow": True,
                                    "font_scale_factor": 0.85,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "layer": 7,
                                    "bindings": [
                                        {
                                            "binding_name": "#form_button_text",
                                            "binding_type": "collection",
                                            "binding_collection_name": "form_buttons",
                                        }
                                    ],
                                }
                            }
                        ],
                    }
                },
                {
                    "pressed": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_nav_active",
                        "size": ["100%", "100%"],
                        "controls": [
                            {
                                "tab_label": {
                                    "type": "label",
                                    "text": "#form_button_text",
                                    "color": [1.0, 1.0, 1.0],
                                    "shadow": False,
                                    "font_scale_factor": 0.85,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "offset": [1, 1],
                                    "layer": 7,
                                    "bindings": [
                                        {
                                            "binding_name": "#form_button_text",
                                            "binding_type": "collection",
                                            "binding_collection_name": "form_buttons",
                                        }
                                    ],
                                }
                            }
                        ],
                    }
                },
            ],
        },
        "celestiahub_nav_button_active@server_form.celestiahub_nav_button": {
            "controls": [
                {
                    "default": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_nav_active",
                        "size": ["100%", "100%"],
                        "controls": [
                            {
                                "tab_label": {
                                    "type": "label",
                                    "text": "#form_button_text",
                                    "color": [0.937, 0.902, 0.824],
                                    "shadow": True,
                                    "font_scale_factor": 0.85,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "layer": 7,
                                    "bindings": [
                                        {
                                            "binding_name": "#form_button_text",
                                            "binding_type": "collection",
                                            "binding_collection_name": "form_buttons",
                                        }
                                    ],
                                }
                            }
                        ],
                    }
                },
                {
                    "hover": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_nav_active",
                        "size": ["100%", "100%"],
                        "controls": [
                            {
                                "tab_label": {
                                    "type": "label",
                                    "text": "#form_button_text",
                                    "color": [1.0, 1.0, 1.0],
                                    "shadow": True,
                                    "font_scale_factor": 0.85,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "layer": 7,
                                    "bindings": [
                                        {
                                            "binding_name": "#form_button_text",
                                            "binding_type": "collection",
                                            "binding_collection_name": "form_buttons",
                                        }
                                    ],
                                }
                            }
                        ],
                    }
                },
                {
                    "pressed": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_nav_active",
                        "size": ["100%", "100%"],
                        "controls": [
                            {
                                "tab_label": {
                                    "type": "label",
                                    "text": "#form_button_text",
                                    "color": [0.937, 0.902, 0.824],
                                    "shadow": False,
                                    "font_scale_factor": 0.85,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "offset": [1, 1],
                                    "layer": 7,
                                    "bindings": [
                                        {
                                            "binding_name": "#form_button_text",
                                            "binding_type": "collection",
                                            "binding_collection_name": "form_buttons",
                                        }
                                    ],
                                }
                            }
                        ],
                    }
                },
            ],
        },
        "celestiahub_close_button@common.close_button": {
            "size": [20, 20],
            "anchor_from": "right_middle",
            "anchor_to": "right_middle",
            "focus_enabled": True,
            "$close_button_offset": [0, 0],
            "$close_button_panel_size": [14, 14],
            "$close_button_to_button_id": "button.menu_exit",
            "bindings": [],
        },
        "celestiahub_long_form_router": {
            "type": "panel",
            "size": ["100%", "100%"],
            "controls": [
                {
                    "games_screen@server_form.celestiahub_games_screen": {}
                },
                {
                    "sub_screen@server_form.celestiahub_sub_screen": {}
                },
            ],
        },
        "celestiahub_games_screen": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": [
                {
                    "binding_name": "#title_text"
                },
                {
                    "binding_type": "view",
                    "source_property_name": f"(not ((#title_text - '{games_tag}') = #title_text))",
                    "target_property_name": "#visible",
                }
            ],
            "controls": [
                {
                    "dim_bg": {
                        "type": "image",
                        "texture": "textures/ui/Black",
                        "alpha": 0.55,
                        "size": ["100%", "100%"],
                        "layer": 1,
                    }
                },
                {
                    "hub_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/panel_hub",
                        "size": ["94%", "90%"],
                        "max_size": [468, 224],
                        "min_size": [264, 178],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [
                            {
                                "inner": {
                                    "type": "stack_panel",
                                    "orientation": "vertical",
                                    "size": ["100% - 18px", "100% - 16px"],
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "layer": 3,
                                    "controls": [
                                        {
                                            "header": {
                                                "type": "stack_panel",
                                                "orientation": "horizontal",
                                                "size": ["100%", 24],
                                                "controls": [
                                                    {
                                                        "crest": {
                                                            "type": "image",
                                                            "texture": "textures/ui/celestiahub/hub_crest",
                                                            "size": [16, 16],
                                                            "anchor_from": "left_middle",
                                                            "anchor_to": "left_middle",
                                                            "layer": 5,
                                                        }
                                                    },
                                                    {
                                                        "crest_gap": {
                                                            "type": "panel",
                                                            "size": [6, "100%"],
                                                        }
                                                    },
                                                    {
                                                        "title_stack": {
                                                            "type": "stack_panel",
                                                            "orientation": "vertical",
                                                            "size": ["fill", "100%c"],
                                                            "controls": [
                                                                {
                                                                    "hub_title": {
                                                                        "type": "label",
                                                                        "text": "#text",
                                                                        "color": [0.937, 0.902, 0.824],
                                                                        "shadow": True,
                                                                        "size": ["100%", 11],
                                                                        "layer": 5,
                                                                        "bindings": [
                                                                            {
                                                                                "binding_name": "#title_text"
                                                                            },
                                                                            {
                                                                                "binding_type": "view",
                                                                                "source_property_name": f"(#title_text - '{games_tag}')",
                                                                                "target_property_name": "#text",
                                                                            },
                                                                        ],
                                                                    }
                                                                },
                                                                {
                                                                    "hub_subtitle": {
                                                                        "type": "label",
                                                                        "text": "#form_text",
                                                                        "color": [0.478, 0.655, 1.0],
                                                                        "shadow": False,
                                                                        "font_scale_factor": 0.78,
                                                                        "size": ["100%", 9],
                                                                        "layer": 5,
                                                                        "bindings": [
                                                                            {
                                                                                "binding_name": "#form_text"
                                                                            }
                                                                        ],
                                                                    }
                                                                },
                                                            ],
                                                        }
                                                    },
                                                    {
                                                        "nav_cluster": {
                                                            "type": "stack_panel",
                                                            "orientation": "horizontal",
                                                            "size": ["100%c", 20],
                                                            "controls": [
                                                                make_nav_tab(3, "tab_games", True),
                                                                {"nav_gap_1": {"type": "panel", "size": [3, 1]}},
                                                                make_nav_tab(4, "tab_info", False),
                                                                {"nav_gap_2": {"type": "panel", "size": [3, 1]}},
                                                                make_nav_tab(5, "tab_links", False),
                                                                {"nav_gap_3": {"type": "panel", "size": [4, 1]}},
                                                                {"close_btn@server_form.celestiahub_close_button": {}},
                                                            ],
                                                        }
                                                    },
                                                ],
                                            }
                                        },
                                        {
                                            "header_gap_a": {
                                                "type": "panel",
                                                "size": ["100%", 4],
                                            }
                                        },
                                        {
                                            "divider": {
                                                "type": "image",
                                                "texture": "textures/ui/celestiahub/divider",
                                                "tiled": "x",
                                                "size": ["100%", 3],
                                                "layer": 4,
                                            }
                                        },
                                        {
                                            "header_gap_b": {
                                                "type": "panel",
                                                "size": ["100%", 8],
                                            }
                                        },
                                        {
                                            "cards_row": {
                                                "type": "stack_panel",
                                                "orientation": "horizontal",
                                                "size": ["100%", "fill"],
                                                "controls": [
                                                    make_card(0, "textures/ui/celestiahub/banners/survival", "card_survival"),
                                                    {"card_gap_1": {"type": "panel", "size": [8, "100%"]}},
                                                    make_card(1, "textures/ui/celestiahub/banners/skyblock", "card_skyblock"),
                                                    {"card_gap_2": {"type": "panel", "size": [8, "100%"]}},
                                                    make_card(2, "textures/ui/celestiahub/banners/kitpvp", "card_kitpvp"),
                                                ],
                                            }
                                        },
                                    ],
                                }
                            }
                        ],
                    }
                },
            ],
        },
        "celestiahub_sub_screen": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": [
                {
                    "binding_name": "#title_text"
                },
                {
                    "binding_type": "view",
                    "source_property_name": f"(not ((#title_text - '{sub_tag}') = #title_text))",
                    "target_property_name": "#visible",
                }
            ],
            "controls": [
                {
                    "dim_bg": {
                        "type": "image",
                        "texture": "textures/ui/Black",
                        "alpha": 0.55,
                        "size": ["100%", "100%"],
                        "layer": 1,
                    }
                },
                {
                    "sub_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/panel_hub",
                        "size": ["86%", "84%"],
                        "max_size": [340, 210],
                        "min_size": [230, 160],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [
                            {
                                "sub_inner": {
                                    "type": "stack_panel",
                                    "orientation": "vertical",
                                    "size": ["100% - 18px", "100% - 16px"],
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "layer": 3,
                                    "controls": [
                                        {
                                            "sub_header": {
                                                "type": "stack_panel",
                                                "orientation": "horizontal",
                                                "size": ["100%", 20],
                                                "controls": [
                                                    {
                                                        "crest": {
                                                            "type": "image",
                                                            "texture": "textures/ui/celestiahub/hub_crest",
                                                            "size": [14, 14],
                                                            "layer": 5,
                                                        }
                                                    },
                                                    {"gap": {"type": "panel", "size": [6, 1]}},
                                                    {
                                                        "sub_title": {
                                                            "type": "label",
                                                            "text": "#text",
                                                            "color": [0.937, 0.902, 0.824],
                                                            "shadow": True,
                                                            "size": ["fill", 12],
                                                            "layer": 5,
                                                            "bindings": [
                                                                {"binding_name": "#title_text"},
                                                                {
                                                                    "binding_type": "view",
                                                                    "source_property_name": f"(#title_text - '{sub_tag}')",
                                                                    "target_property_name": "#text",
                                                                },
                                                            ],
                                                        }
                                                    },
                                                    {"close_btn@server_form.celestiahub_close_button": {}},
                                                ],
                                            }
                                        },
                                        {"gap_a": {"type": "panel", "size": ["100%", 4]}},
                                        {
                                            "divider": {
                                                "type": "image",
                                                "texture": "textures/ui/celestiahub/divider",
                                                "tiled": "x",
                                                "size": ["100%", 3],
                                            }
                                        },
                                        {"gap_b": {"type": "panel", "size": ["100%", 6]}},
                                        {
                                            "scroll@common.scrolling_panel": {
                                                "size": ["100%", "fill"],
                                                "$show_background": False,
                                                "$scrolling_content": "server_form.long_form_scrolling_content",
                                                "$scroll_size": [5, "100% - 4px"],
                                                "$scrolling_pane_size": ["100% - 4px", "100% - 2px"],
                                                "$scrolling_pane_offset": [2, 0],
                                                "$scroll_bar_right_padding_size": [0, 0],
                                            }
                                        },
                                    ],
                                }
                            }
                        ],
                    }
                },
            ],
        },
    }


# ---------------------------------------------------------------------------
# Minimal crisp 5x7 pixel font for the ILLUSTRATIVE PREVIEW PNG ONLY
# (NEVER copied into resource packs! Resource packs ship zero text fonts.)
# ---------------------------------------------------------------------------

PIXEL_FONT_5X7: Dict[str, List[str]] = {
    "A": [".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
    "B": ["####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."],
    "C": [".####", "#....", "#....", "#....", "#....", "#....", ".####"],
    "D": ["####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."],
    "E": ["#####", "#....", "#....", "####.", "#....", "#....", "#####"],
    "F": ["#####", "#....", "#....", "####.", "#....", "#....", "#...."],
    "G": [".####", "#....", "#....", "#..##", "#...#", "#...#", ".###."],
    "H": ["#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"],
    "I": [".###.", "..#..", "..#..", "..#..", "..#..", "..#..", ".###."],
    "J": ["..###", "...#.", "...#.", "...#.", "#..#.", "#..#.", ".##.."],
    "K": ["#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"],
    "L": ["#....", "#....", "#....", "#....", "#....", "#....", "#####"],
    "M": ["#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"],
    "N": ["#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#", "#...#"],
    "O": [".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
    "P": ["####.", "#...#", "#...#", "####.", "#....", "#....", "#...."],
    "Q": [".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"],
    "R": ["####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"],
    "S": [".####", "#....", "#....", ".###.", "....#", "....#", "####."],
    "T": ["#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."],
    "U": ["#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
    "V": ["#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#.."],
    "W": ["#...#", "#...#", "#...#", "#.#.#", "#.#.#", "##.##", "#...#"],
    "X": ["#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"],
    "Y": ["#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."],
    "Z": ["#####", "....#", "...#.", "..#..", ".#...", "#....", "#####"],
    "0": [".###.", "#..##", "#.#.#", "#.#.#", "##..#", "#...#", ".###."],
    "1": ["..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."],
    "2": [".###.", "#...#", "....#", "..##.", ".#...", "#....", "#####"],
    "3": ["####.", "....#", "....#", ".###.", "....#", "....#", "####."],
    "4": ["#...#", "#...#", "#...#", "#####", "....#", "....#", "....#"],
    "5": ["#####", "#....", "####.", "....#", "....#", "#...#", ".###."],
    "6": [".###.", "#....", "####.", "#...#", "#...#", "#...#", ".###."],
    "7": ["#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."],
    "8": [".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."],
    "9": [".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."],
    " ": [".....", ".....", ".....", ".....", ".....", ".....", "....."],
    "-": [".....", ".....", ".....", "#####", ".....", ".....", "....."],
    ":": [".....", "..#..", ".....", ".....", ".....", "..#..", "....."],
    ".": [".....", ".....", ".....", ".....", ".....", ".....", "..#.."],
    ",": [".....", ".....", ".....", ".....", "..#..", "..#..", ".#..."],
    "&": [".##..", "#..#.", ".##..", ".#.#.", "#..#.", "#.##.", ".##.#"],
    "/": ["....#", "...#.", "...#.", "..#..", ".#...", ".#...", "#...."],
    "|": ["..#..", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."],
    "[": [".###.", ".#...", ".#...", ".#...", ".#...", ".#...", ".###."],
    "]": [".###.", "...#.", "...#.", "...#.", "...#.", "...#.", ".###."],
    "(": ["...#.", "..#..", ".#...", ".#...", ".#...", "..#..", "...#."],
    ")": [".#...", "..#..", "...#.", "...#.", "...#.", "..#..", ".#..."],
    "+": [".....", "..#..", "..#..", "#####", "..#..", "..#..", "....."],
    "!": ["..#..", "..#..", "..#..", "..#..", "..#..", ".....", "..#.."],
    "_": [".....", ".....", ".....", ".....", ".....", ".....", "#####"],
}


def draw_pixel_text(img: Image.Image, x: int, y: int, text: str, color: RGBA, scale: int = 1, shadow: RGBA | None = None) -> int:
    cursor = x
    for ch in text.upper():
        glyph = PIXEL_FONT_5X7.get(ch, PIXEL_FONT_5X7[" "])
        if shadow is not None:
            for ry, row in enumerate(glyph):
                for rx, val in enumerate(row):
                    if val == "#":
                        rect(img, cursor + rx * scale + scale, y + ry * scale + scale,
                             cursor + (rx + 1) * scale - 1 + scale, y + (ry + 1) * scale - 1 + scale, shadow)
        for ry, row in enumerate(glyph):
            for rx, val in enumerate(row):
                if val == "#":
                    rect(img, cursor + rx * scale, y + ry * scale,
                         cursor + (rx + 1) * scale - 1, y + (ry + 1) * scale - 1, color)
        cursor += 6 * scale
    return cursor - x


def measure_pixel_text(text: str, scale: int = 1) -> int:
    if not text:
        return 0
    return len(text) * 6 * scale - scale


def nine_slice_render(sprite: Image.Image, target_w: int, target_h: int, border: int) -> Image.Image:
    """Crisp nearest-neighbor 9-slice expansion (zero blending/AA)."""
    sw, sh = sprite.size
    out = new_canvas(target_w, target_h)
    b = border
    # Corners
    out.paste(sprite.crop((0, 0, b, b)), (0, 0))
    out.paste(sprite.crop((sw - b, 0, sw, b)), (target_w - b, 0))
    out.paste(sprite.crop((0, sh - b, b, sh)), (0, target_h - b))
    out.paste(sprite.crop((sw - b, sh - b, sw, sh)), (target_w - b, target_h - b))
    # Edges (tiled or nearest stretched)
    top = sprite.crop((b, 0, sw - b, b)).resize((max(1, target_w - 2 * b), b), Image.Resampling.NEAREST)
    bot = sprite.crop((b, sh - b, sw - b, sh)).resize((max(1, target_w - 2 * b), b), Image.Resampling.NEAREST)
    left = sprite.crop((0, b, b, sh - b)).resize((b, max(1, target_h - 2 * b)), Image.Resampling.NEAREST)
    right = sprite.crop((sw - b, b, sw, sh - b)).resize((b, max(1, target_h - 2 * b)), Image.Resampling.NEAREST)
    center = sprite.crop((b, b, sw - b, sh - b)).resize((max(1, target_w - 2 * b), max(1, target_h - 2 * b)), Image.Resampling.NEAREST)
    out.paste(top, (b, 0))
    out.paste(bot, (b, target_h - b))
    out.paste(left, (0, b))
    out.paste(right, (target_w - b, b))
    out.paste(center, (b, b))
    return out


def render_preview(cfg: dict, sprites: dict) -> Path:
    """
    Renders an honest side-by-side illustrative preview at exact 2x nearest-neighbor scale:
    - Top: Bedrock Edition (Floodgate SimpleForm + CelestiaHubUI .mcpack 3-card JSON UI)
    - Bottom: Java Edition (Native Paper Dialog API 1.21.7+ + CelestiaHubUI Java RP bitmap banners)
    Reads ALL titles, descriptions, tab names, and button labels straight from config.yml.
    """
    p = UI_PALETTE
    # Logical pixel canvas 520x520, scaled 2x -> 1040x1040 crisp nearest-neighbor
    W, H = 520, 520
    canvas = new_canvas(W, H, hex_rgba("#09101B"))

    # Top disclaimer banner
    rect(canvas, 0, 0, W - 1, 20, hex_rgba("#2B1E1A"))
    hline(canvas, 0, W - 1, 20, p["oak_hi"])
    disc = "ILLUSTRATIVE PREVIEW - NOT A LIVE MINECRAFT SCREENSHOT"
    draw_pixel_text(canvas, (W - measure_pixel_text(disc, 1)) // 2, 7, disc, p["parch"], 1, p["ink"])

    title = str(cfg["ui"]["title"])
    subtitle = str(cfg["ui"]["subtitle"])
    play_lbl = str(cfg["ui"]["play-button-label"])
    close_lbl = str(cfg["ui"]["close-button-label"])
    tabs = cfg["tabs"]
    tab_items = []
    for key in ("games", "info", "links"):
        if tabs.get(key, {}).get("enabled", False):
            tab_items.append((key, str(tabs[key]["label"])))
    games = [g for g in cfg["games"] if g.get("enabled", True)]

    # ------------------------------------------------------------------
    # SECTION 1: BEDROCK EDITION (Floodgate SimpleForm + JSON UI .mcpack)
    # ------------------------------------------------------------------
    lbl_be = "BEDROCK EDITION (FLOODGATE SIMPLEFORM + HUB .MCPACK JSON UI)"
    draw_pixel_text(canvas, 20, 30, lbl_be, p["peri"], 1, p["ink"])

    bx, by, bw, bh = 20, 42, 480, 210
    panel = nine_slice_render(sprites["panel_hub"], bw, bh, 6)
    canvas.alpha_composite(panel, (bx, by))

    # Header inside Bedrock panel
    crest = sprites["hub_crest"]
    canvas.alpha_composite(crest, (bx + 10, by + 12))
    draw_pixel_text(canvas, bx + 32, by + 8, title, p["parch"], 2, p["ink"])
    draw_pixel_text(canvas, bx + 32, by + 27, subtitle, p["peri"], 1, p["ink"])

    # Top-right close button (mirrors common.close_button in ui/server_form.json)
    tx = bx + bw - 10
    cb_sz = 16
    tx -= cb_sz
    rect(canvas, tx, by + 12, tx + cb_sz - 1, by + 12 + cb_sz - 1, hex_rgba("#525660"))
    hline(canvas, tx, tx + cb_sz - 1, by + 12, p["ink"])
    hline(canvas, tx, tx + cb_sz - 1, by + 12 + cb_sz - 1, p["ink"])
    vline(canvas, tx, by + 12, by + 12 + cb_sz - 1, p["ink"])
    vline(canvas, tx + cb_sz - 1, by + 12, by + 12 + cb_sz - 1, p["ink"])
    draw_pixel_text(canvas, tx + 5, by + 17, "X", p["parch"], 1, p["ink"])
    tx -= 5

    # Top-right nav tabs inside Bedrock panel
    for key, tlabel in reversed(tab_items):
        tw = 44
        tx -= tw
        btn_spr = sprites["btn_nav_active"] if key == "games" else sprites["btn_nav"]
        btn_img = nine_slice_render(btn_spr, tw, 18, 4)
        canvas.alpha_composite(btn_img, (tx, by + 11))
        tcol = p["parch"] if key == "games" else p["parch_dk"]
        draw_pixel_text(canvas, tx + (tw - measure_pixel_text(tlabel, 1)) // 2, by + 17, tlabel, tcol, 1, p["ink"])
        tx -= 4

    # Meridian divider clipped strictly to inner panel width
    div_tile = sprites["divider"]
    div_strip = new_canvas(bw - 20, 3)
    for dx in range(0, bw - 20, 16):
        div_strip.paste(div_tile, (dx, 0))
    canvas.alpha_composite(div_strip, (bx + 10, by + 40))

    # 3 Game Cards side-by-side (actual 120x60 banner PNGs!)
    card_w = 148
    card_h = 144
    gap = 8
    start_x = bx + (bw - (card_w * 3 + gap * 2)) // 2
    card_y = by + 50
    for idx, g in enumerate(games[:3]):
        cx = start_x + idx * (card_w + gap)
        frame = nine_slice_render(sprites["card_frame"], card_w, card_h, 5)
        canvas.alpha_composite(frame, (cx, card_y))
        banner = sprites[f"banner_{g['id']}"]  # exact 120x60!
        canvas.alpha_composite(banner, (cx + (card_w - 120) // 2, card_y + 8))
        # Game name + short desc
        gname = str(g["name"])
        gdesc = str(g["description"])
        accent = hex_rgba(str(g.get("accent-color", "#7AA7FF")))
        draw_pixel_text(canvas, cx + (card_w - measure_pixel_text(gname, 1)) // 2, card_y + 76, gname, accent, 1, p["ink"])
        # Wrap short desc if wider than card
        max_chars = 22
        if len(gdesc) <= max_chars:
            draw_pixel_text(canvas, cx + (card_w - measure_pixel_text(gdesc, 1)) // 2, card_y + 89, gdesc, p["parch_dk"], 1)
        else:
            words = gdesc.split()
            l1, l2 = "", ""
            for w_ in words:
                if len(l1) + len(w_) + (1 if l1 else 0) <= max_chars:
                    l1 = (l1 + " " + w_).strip()
                else:
                    l2 = (l2 + " " + w_).strip()
            draw_pixel_text(canvas, cx + (card_w - measure_pixel_text(l1, 1)) // 2, card_y + 86, l1, p["parch_dk"], 1)
            draw_pixel_text(canvas, cx + (card_w - measure_pixel_text(l2, 1)) // 2, card_y + 96, l2, p["parch_dk"], 1)
        # Play button (9-slice btn_play)
        pb_w, pb_h = card_w - 20, 22
        pb_x, pb_y = cx + 10, card_y + card_h - 30
        pb_img = nine_slice_render(sprites["btn_play"], pb_w, pb_h, 4)
        canvas.alpha_composite(pb_img, (pb_x, pb_y))
        draw_pixel_text(canvas, pb_x + (pb_w - measure_pixel_text(play_lbl, 1)) // 2, pb_y + 7, play_lbl, p["parch"], 1, p["ink"])

    # ------------------------------------------------------------------
    # SECTION 2: JAVA EDITION (Native Paper Dialog API + Hub Java RP)
    # ------------------------------------------------------------------
    lbl_je = "JAVA EDITION (NATIVE PAPER DIALOG API + BITMAP BANNER RP)"
    draw_pixel_text(canvas, 20, 266, lbl_je, p["peri"], 1, p["ink"])
    lbl_je2 = "NOTE: NATIVE DIALOG FRAME - NOT FREEFORM FULLSCREEN LIKE LOCOUI"
    draw_pixel_text(canvas, 20, 276, lbl_je2, p["oak_lit"], 1, p["ink"])

    # Native Minecraft darkened modal backdrop look (honest representation)
    jx, jy, jw, jh = 20, 288, 480, 206
    rect(canvas, jx, jy, jx + jw - 1, jy + jh - 1, hex_rgba("#1A1D24"))
    hline(canvas, jx, jx + jw - 1, jy, hex_rgba("#464C59"))
    hline(canvas, jx, jx + jw - 1, jy + jh - 1, hex_rgba("#0B0D12"))
    vline(canvas, jx, jy, jy + jh - 1, hex_rgba("#464C59"))
    vline(canvas, jx + jw - 1, jy, jy + jh - 1, hex_rgba("#0B0D12"))

    # Native dialog title centered
    draw_pixel_text(canvas, jx + (jw - measure_pixel_text(title, 2)) // 2, jy + 10, title, p["parch"], 2, p["ink"])
    # Header line matching JavaDialogRenderer.java (<crest> Celestia Nation Hub)
    sub_w = 16 + 6 + measure_pixel_text(subtitle, 1)
    sub_x = jx + (jw - sub_w) // 2
    canvas.alpha_composite(crest, (sub_x, jy + 29))
    draw_pixel_text(canvas, sub_x + 22, jy + 33, subtitle, p["peri"], 1, p["ink"])

    # 3 bitmap banners from celestiahub:ui (exact 120x60 + 8px gap = 376px centered)
    bx0 = jx + (jw - (120 * 3 + 8 * 2)) // 2
    for idx, g in enumerate(games[:3]):
        banner = sprites[f"banner_{g['id']}"]
        canvas.alpha_composite(banner, (bx0 + idx * 128, jy + 50))

    # Summary row text matching JavaDialogRenderer.java verbatim from config.yml (wraps across body width)
    full_summary = " | ".join(f"{g['name']} - {g['description']}" for g in games[:3])
    s_lines: List[str] = []
    cur = ""
    max_sum_chars = 72
    for tok in full_summary.split():
        cand = (cur + " " + tok).strip()
        if len(cand) <= max_sum_chars:
            cur = cand
        else:
            if cur:
                s_lines.append(cur)
            cur = tok
    if cur:
        s_lines.append(cur)
    for li, sline in enumerate(s_lines[:2]):
        draw_pixel_text(canvas, jx + (jw - measure_pixel_text(sline, 1)) // 2, jy + 113 + li * 9, sline, p["parch_dk"], 1, p["ink"])

    # Vanilla gray Paper Dialog ActionButton style (honest!)
    def draw_vanilla_btn(x0: int, y0: int, w: int, h: int, text: str, fg: RGBA) -> None:
        rect(canvas, x0, y0, x0 + w - 1, y0 + h - 1, hex_rgba("#6E7075"))
        hline(canvas, x0, x0 + w - 1, y0, hex_rgba("#0A0A0D"))
        hline(canvas, x0, x0 + w - 1, y0 + h - 1, hex_rgba("#0A0A0D"))
        vline(canvas, x0, y0, y0 + h - 1, hex_rgba("#0A0A0D"))
        vline(canvas, x0 + w - 1, y0, y0 + h - 1, hex_rgba("#0A0A0D"))
        hline(canvas, x0 + 1, x0 + w - 2, y0 + 1, hex_rgba("#999BA1"))
        vline(canvas, x0 + 1, y0 + 1, y0 + h - 2, hex_rgba("#999BA1"))
        hline(canvas, x0 + 1, x0 + w - 2, y0 + h - 2, hex_rgba("#4C4E54"))
        draw_pixel_text(canvas, x0 + (w - measure_pixel_text(text, 1)) // 2, y0 + (h - 7) // 2, text, fg, 1, p["ink"])

    # Row 1: 3 Play buttons (columns = 3)
    for idx, g in enumerate(games[:3]):
        lbl = f"{play_lbl} {g['name']}"
        draw_vanilla_btn(bx0 + idx * 128, jy + 137, 120, 17, lbl, p["grn_lit"])

    # Row 2: Navigation tab buttons (Games / Info / Links)
    for idx, (key, tlabel) in enumerate(tab_items[:3]):
        lbl = f"[ {tlabel} ]" if key == "games" else tlabel
        fg = p["peri"] if key == "games" else p["parch"]
        draw_vanilla_btn(bx0 + idx * 128, jy + 158, 120, 17, lbl, fg)

    # Exit button
    draw_vanilla_btn(jx + (jw - 100) // 2, jy + 181, 100, 16, close_lbl, p["parch_dk"])

    # Footer note
    foot = "SAME CONFIG.YML TEXT & PIXEL ASSETS  |  NATIVE MC FONTS ONLY IN-GAME"
    draw_pixel_text(canvas, (W - measure_pixel_text(foot, 1)) // 2, H - 15, foot, p["parch_dk"], 1)

    PREVIEW_OUT.mkdir(parents=True, exist_ok=True)
    out_path = PREVIEW_OUT / "celestiahub-preview.png"
    final = canvas.resize((W * 2, H * 2), Image.Resampling.NEAREST)
    final.save(out_path, optimize=False)
    return out_path


# ---------------------------------------------------------------------------
# Deterministic ZIP / .mcpack writing
# ---------------------------------------------------------------------------

def write_deterministic_zip(source_dir: Path, out_zip: Path) -> None:
    out_zip.parent.mkdir(parents=True, exist_ok=True)
    fixed_dt = (2026, 12, 19, 0, 0, 0)
    files = sorted(p for p in source_dir.rglob("*") if p.is_file())
    with zipfile.ZipFile(out_zip, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        for file_path in files:
            arcname = file_path.relative_to(source_dir).as_posix()
            # Ensure plain ASCII entry names (Pterodactyl/Linux safe)
            arcname.encode("ascii")
            info = zipfile.ZipInfo(arcname, date_time=fixed_dt)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            zf.writestr(info, file_path.read_bytes())


def write_json(path: Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def sha1_sha256(path: Path) -> Tuple[str, str]:
    raw = path.read_bytes()
    return hashlib.sha1(raw).hexdigest(), hashlib.sha256(raw).hexdigest()


def main() -> None:
    cfg = yaml.safe_load(CONFIG_PATH.read_text(encoding="utf-8"))
    games_tag = str(cfg["bedrock"]["games-title-tag"])
    sub_tag = str(cfg["bedrock"]["sub-title-tag"])
    play_label = str(cfg["ui"]["play-button-label"])

    # Clean output asset staging folders
    if ASSETS_OUT.exists():
        import shutil
        shutil.rmtree(ASSETS_OUT)

    java_root = ASSETS_OUT / "java-rp"
    bedrock_root = ASSETS_OUT / "bedrock-rp"

    p = UI_PALETTE
    sprites = {
        "panel_hub": make_panel_hub(),
        "card_frame": make_card_frame(False),
        "card_frame_active": make_card_frame(True),
        "btn_play": make_bevel_button(p["grn_mid"], p["grn_hi"], p["grn_dk"], p["grn_lit"], "normal"),
        "btn_play_hover": make_bevel_button(p["grn_hi"], p["grn_lit"], p["grn_dk"], p["parch"], "hover"),
        "btn_play_pressed": make_bevel_button(p["grn_dk"], p["grn_mid"], p["ink"], p["grn_hi"], "pressed"),
        "btn_nav": make_bevel_button(p["oak_mid"], p["oak_hi"], p["oak_dk"], p["oak_lit"], "normal"),
        "btn_nav_hover": make_bevel_button(p["oak_hi"], p["oak_lit"], p["oak_dk"], p["parch"], "hover"),
        "btn_nav_active": make_bevel_button(p["peri_dk"], p["peri"], p["ink"], p["parch"], "normal"),
        "divider": make_divider(),
        "hub_crest": make_hub_crest(),
        "banner_survival": make_survival_banner(),
        "banner_skyblock": make_skyblock_banner(),
        "banner_kitpvp": make_kitpvp_banner(),
    }

    pack_icon = sprites["hub_crest"].resize((64, 64), Image.Resampling.NEAREST)

    nineslice_specs = {
        "panel_hub": (24, 24, 6),
        "card_frame": (24, 24, 5),
        "card_frame_active": (24, 24, 5),
        "btn_play": (20, 20, 4),
        "btn_play_hover": (20, 20, 4),
        "btn_play_pressed": (20, 20, 4),
        "btn_nav": (20, 20, 4),
        "btn_nav_hover": (20, 20, 4),
        "btn_nav_active": (20, 20, 4),
    }

    # --- Java Resource Pack (`assets/celestiahub/...`) ---
    j_font_tex = java_root / "assets" / "celestiahub" / "textures" / "font"
    j_gui_tex = java_root / "assets" / "celestiahub" / "textures" / "gui" / "sprites" / "celestiahub"
    j_font_tex.mkdir(parents=True, exist_ok=True)
    j_gui_tex.mkdir(parents=True, exist_ok=True)

    # Pack metadata supporting MC 1.21.7 - 1.21.11 (formats 64..75)
    write_json(java_root / "pack.mcmeta", {
        "pack": {
            "description": "Celestia Nation Hub UI Resources v1.0.0 (namespace: celestiahub)",
            "pack_format": 64,
            "supported_formats": [64, 75],
            "min_format": [64, 0],
            "max_format": [75, 0],
        }
    })
    pack_icon.save(java_root / "pack.png")

    for name in ("survival", "skyblock", "kitpvp"):
        sprites[f"banner_{name}"].save(j_font_tex / f"{name}_banner.png")
    sprites["hub_crest"].save(j_font_tex / "hub_crest.png")

    for name, (w, h, border) in nineslice_specs.items():
        sprites[name].save(j_gui_tex / f"{name}.png")
        write_json(j_gui_tex / f"{name}.png.mcmeta", java_nineslice_mcmeta(w, h, border))
    sprites["divider"].save(j_gui_tex / "divider.png")

    # Isolated custom bitmap font (NO text letters, NO default.json override!)
    write_json(java_root / "assets" / "celestiahub" / "font" / "ui.json", {
        "providers": [
            {
                "type": "space",
                "advances": {
                    "\uE920": 4,
                    "\uE921": 6,
                    "\uE922": 8,
                    "\uE923": 12,
                    "\uE924": 16,
                    "\uE925": 40,
                    "\uE926": -1,
                    "\uE927": -4,
                    "\uE928": -8,
                },
            },
            {
                "type": "bitmap",
                "file": "celestiahub:font/survival_banner.png",
                "height": 60,
                "ascent": 52,
                "chars": ["\uE901"],
            },
            {
                "type": "bitmap",
                "file": "celestiahub:font/skyblock_banner.png",
                "height": 60,
                "ascent": 52,
                "chars": ["\uE902"],
            },
            {
                "type": "bitmap",
                "file": "celestiahub:font/kitpvp_banner.png",
                "height": 60,
                "ascent": 52,
                "chars": ["\uE903"],
            },
            {
                "type": "bitmap",
                "file": "celestiahub:font/hub_crest.png",
                "height": 16,
                "ascent": 12,
                "chars": ["\uE910"],
            },
        ]
    })

    # --- Bedrock Resource Pack (`.mcpack`) ---
    b_ui_tex = bedrock_root / "textures" / "ui" / "celestiahub"
    b_banners = b_ui_tex / "banners"
    b_ui_tex.mkdir(parents=True, exist_ok=True)
    b_banners.mkdir(parents=True, exist_ok=True)

    write_json(bedrock_root / "manifest.json", {
        "format_version": 2,
        "header": {
            "name": "CelestiaHubUI Resources",
            "description": "Original Celestia Nation Hub game-selector UI for Floodgate SimpleForm (isolated tags).",
            "uuid": BEDROCK_HEADER_UUID,
            "version": [1, 0, 0],
            "min_engine_version": [1, 21, 0],
        },
        "modules": [
            {
                "description": "CelestiaHubUI textures and server_form JSON UI",
                "type": "resources",
                "uuid": BEDROCK_MODULE_UUID,
                "version": [1, 0, 0],
            }
        ],
    })
    pack_icon.save(bedrock_root / "pack_icon.png")

    for name in ("survival", "skyblock", "kitpvp"):
        sprites[f"banner_{name}"].save(b_banners / f"{name}.png")
    sprites["hub_crest"].save(b_ui_tex / "hub_crest.png")
    sprites["divider"].save(b_ui_tex / "divider.png")

    for name, (w, h, border) in nineslice_specs.items():
        sprites[name].save(b_ui_tex / f"{name}.png")
        write_json(b_ui_tex / f"{name}.json", bedrock_nineslice_json(w, h, border))

    server_form = build_bedrock_server_form(games_tag, sub_tag, play_label)
    write_json(bedrock_root / "ui" / "server_form.json", server_form)

    # Save standalone merge snippet (for multi-pack Velocity+Geyser setups)
    MERGE_OUT.mkdir(parents=True, exist_ok=True)
    write_json(MERGE_OUT / "server_form_merge_snippet.json", {
        "_readme": (
            "Jika Anda menjalankan Geyser di Velocity dan sudah memiliki pack lain dengan ui/server_form.json "
            "(mis. CelestiaUI/Earth), JANGAN menimpa file tersebut. Gabungkan isi folder textures/ui/celestiahub/ "
            "lalu tambahkan factory, binding AND-chain pengaman long_form, dan semua kontrol celestiahub_* di bawah ini."
        ),
        "long_form_visibility_condition_to_and_chain": f"((#title_text - '{games_tag}' - '{sub_tag}') = #title_text)",
        "main_screen_content_modification_to_append": server_form["main_screen_content"]["modifications"][0]["value"][0],
        "control_ids_to_merge_into_server_form_factory": {
            "long_form": "@server_form.celestiahub_long_form_router"
        },
        "celestiahub_controls_to_copy": {
            k: v for k, v in server_form.items() if k.startswith("celestiahub_")
        },
    })

    # Write archives into dist/
    java_zip = DIST_OUT / JAVA_PACK_NAME
    bedrock_mcpack = DIST_OUT / BEDROCK_PACK_NAME
    write_deterministic_zip(java_root, java_zip)
    write_deterministic_zip(bedrock_root, bedrock_mcpack)

    # Write checksums
    j_s1, j_s256 = sha1_sha256(java_zip)
    b_s1, b_s256 = sha1_sha256(bedrock_mcpack)
    checksums = (
        f"# CelestiaHubUI v1.0.0 Resource Pack Checksums\n"
        f"# Use the Java SHA-1 in CelestiaHubUI/config.yml -> resource-pack.sha1\n\n"
        f"{JAVA_PACK_NAME}\n"
        f"  size:   {java_zip.stat().st_size} bytes\n"
        f"  sha1:   {j_s1}\n"
        f"  sha256: {j_s256}\n\n"
        f"{BEDROCK_PACK_NAME}\n"
        f"  size:   {bedrock_mcpack.stat().st_size} bytes\n"
        f"  sha1:   {b_s1}\n"
        f"  sha256: {b_s256}\n"
    )
    (DIST_OUT / "CHECKSUMS.txt").write_text(checksums, encoding="utf-8")

    # Render illustrative preview PNG using exact config strings & exact sprites
    preview_path = render_preview(cfg, sprites)

    print("Generated:")
    print(f"  Java RP:    {java_zip} ({java_zip.stat().st_size} bytes, sha1={j_s1})")
    print(f"  Bedrock RP: {bedrock_mcpack} ({bedrock_mcpack.stat().st_size} bytes, sha1={b_s1})")
    print(f"  Preview:    {preview_path} ({preview_path.stat().st_size} bytes)")
    print(f"  Merge JSON: {MERGE_OUT / 'server_form_merge_snippet.json'}")


if __name__ == "__main__":
    main()
