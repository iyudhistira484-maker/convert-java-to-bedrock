#!/usr/bin/env python3
"""
Deterministic asset, resource-pack, and visual preview builder for
CelestiaAnarchyUI v1.3.0 — Brand-Matched Midnight Indigo:
  1. Main /menu   (Left-Rail + Split Board, real logo, §c§a§u§m)
  2. UTILITAS     (2x4 DonutCore utility grid, §c§a§u§u)
  3. PROFIL       (Custom Bedrock brand-matched card + 2x2 actions, §c§a§u§p)
  4. INFO/RULES   (Scrollable info/rules dialog, §c§a§u§i)

Codepoint isolation (ZERO collision with Hub v13 or SULTAN-FINAL):
  - U+E730..E77B : Preserved verbatim from CelestiaAnarchy-Logo-SULTAN-FINAL-ONLY-Java-RP.zip
  - U+E800..E91A : Reserved for CelestiaHubUI
  - U+EA00..EA9F : celestiaanarchy:canvas
  - U+EB00..EB1A : celestiaanarchy:space
"""

from __future__ import annotations

import hashlib
import io
import json
import shutil
import sys
import zipfile
from pathlib import Path
from typing import Dict, List, Tuple

from PIL import Image, ImageDraw

SCRIPT_DIR = Path(__file__).resolve().parent
ANARCHY_ROOT = SCRIPT_DIR.parent
REPO_ROOT = ANARCHY_ROOT.parent
HUB_TOOLS = REPO_ROOT / "CelestiaHubUI" / "tools"
if str(HUB_TOOLS) not in sys.path:
    sys.path.insert(0, str(HUB_TOOLS))

from mc_font import draw_mc_text, measure_mc_text  # noqa: E402

ASSETS_OUT = ANARCHY_ROOT / "assets-generated"
PREVIEW_OUT = REPO_ROOT / "previews" / "PREVIEW-CelestiaAnarchy-Menu.png"
DELIV_DIR = REPO_ROOT / "deliverables"
DIST_DIR = ANARCHY_ROOT / "dist"

ANARCHY_LOGO_ZIP = DELIV_DIR / "CelestiaAnarchy-Logo-SULTAN-FINAL-ONLY-Java-RP.zip"
HUB_BEDROCK_V16 = DELIV_DIR / "CelestiaNation-Hub-ALL-v16-DYN-BADGE-Bedrock-RP.mcpack"

JAVA_PACK_NAME = "CelestiaAnarchyUI-Java-RP-v1.3.0.zip"
BEDROCK_PACK_NAME = "CelestiaNation-Hub-ALL-v20-ANARCHY-UI-Bedrock-RP.mcpack"

TAG_MAIN = "§c§a§u§m"
TAG_UTIL = "§c§a§u§u"
TAG_PROF = "§c§a§u§p"
TAG_INFO = "§c§a§u§i"

RGBA = Tuple[int, int, int, int]

# Brand-unified Midnight Indigo-Obsidian + Celestial Ice-Blue + Anarchy Orchid-Magenta
PAL = {
    "outer_rim":  (66, 62, 98, 255),
    "bg":         (20, 17, 34, 255),
    "rail_bg":    (14, 11, 26, 255),
    "rail_rim":   (46, 42, 72, 255),
    "tile":       (31, 27, 51, 255),
    "tile_hi":    (43, 38, 69, 255),
    "tile_top":   (92, 98, 146, 120),
    "tile_lip":   (10, 8, 19, 255),
    "tile_rim":   (56, 51, 84, 255),
    "socket":     (16, 13, 28, 255),
    "socket_rim": (52, 48, 82, 255),
    "seam":       (45, 40, 70, 255),
    "ice":        (143, 184, 250, 255),
    "ice_hi":     (198, 222, 255, 255),
    "ice_deep":   (78, 98, 191, 255),
    "orchid":     (220, 92, 235, 255),
    "orchid_hi":  (244, 184, 255, 255),
    "orchid_bg":  (38, 18, 46, 255),
    "orchid_bh":  (58, 26, 70, 255),
    "orchid_rim": (122, 44, 128, 255),
    "text":       (240, 243, 252, 255),
    "muted":      (154, 156, 186, 255),
    "subtle":     (102, 104, 136, 255),
    "shadow":     (8, 6, 16, 235),
}

PIXEL_ICONS: Dict[str, Tuple[List[str], Dict[str, str]]] = {
    "auction": (
        [
            "................",
            "........###.....",
            ".......#ggg#....",
            "......#gGyyG#...",
            ".....#gGGGGgg#..",
            "....#gGGggGGgg#.",
            ".....#ggg#gGgg#.",
            ".....#wW##ggg#..",
            "....#wWW#..##...",
            "...#wWW#........",
            "..#wWW#.#######.",
            ".#wWW#.#dDDDDDd#",
            "..#w#..#ddddddd#",
            "...#...#########",
            "................",
            "................",
        ],
        {"#": "#120F0E", "g": "#B88826", "G": "#E2B340", "y": "#F8DE88",
         "w": "#6E4A2C", "W": "#A37246", "d": "#543B24", "D": "#7A5836"},
    ),
    "orders": (
        [
            "................",
            "................",
            "..############..",
            ".#WLLLLLLLLLLW#.",
            ".#wbbbbbbbbbbw#.",
            ".#wbbbb##bbbbw#.",
            ".#wbbb#gg#bbbw#.",
            ".#wbbb#GG#bbbw#.",
            ".#wbbb#gg#bbbw#.",
            ".#wbbbb##bbbbw#.",
            ".#wBBBBBBBBBBw#.",
            ".#wBBBBBBBBBBw#.",
            ".#WbbbbbbbbbbW#.",
            "..############..",
            "................",
            "................",
        ],
        {"#": "#120F0E", "w": "#6A4728", "W": "#8D6239", "L": "#B08252",
         "b": "#855A32", "B": "#6E4A29", "g": "#B88826", "G": "#F0CA5E"},
    ),
    "bounty": (
        [
            "................",
            ".......##.......",
            ".....##rr##.....",
            "....#rR##Rr#....",
            "...#r#SSSS#r#...",
            "..#r#SSSSSS#r#..",
            ".#rR#S#SS#S#Rr#.",
            "#rRR#S#SS#S#RRr#",
            ".#rR#SS##SS#Rr#.",
            "..#r##sSSs##r#..",
            "...#r#s##s#r#...",
            "....#r####r#....",
            ".....##rr##.....",
            ".......##.......",
            "................",
            "................",
        ],
        {"#": "#120F1E", "S": "#F0F3FC", "s": "#B6BCD6",
         "r": "#8E288A", "R": "#DC5CEB"},
    ),
    "duels": (
        [
            "................",
            "..##........##..",
            ".#WW#......#SS#.",
            ".#wW#......#sS#.",
            "..#wW#....#sS#..",
            "...#wW#..#sS#...",
            "....#wW##sS#....",
            "...#g##ww##g#...",
            "..#gG##sS##Gg#..",
            ".#g#.#t##t#.#g#.",
            ".##.#t#..#t#.##.",
            "...#t#....#t#...",
            "..#g#......#g#..",
            "...#........#...",
            "................",
            "................",
        ],
        {"#": "#120F1E", "W": "#EEF4FF", "w": "#A8B8E0", "S": "#DCE4FF",
         "s": "#8192CE", "g": "#7A2C80", "G": "#DC5CEB", "t": "#5B4A70"},
    ),
    "shards": (
        [
            "................",
            ".......##.......",
            "......#ll#......",
            ".....#lLLl#.....",
            "....#lLWWLl#....",
            "...#lLWWaALl#...",
            "...#laAAaaal#...",
            "....#daAAad#....",
            "....#ddAAdd#....",
            ".....#dddd#.....",
            "......#dd#......",
            ".......##.......",
            "................",
            "................",
            "................",
            "................",
        ],
        {"#": "#140D22", "l": "#A055C4", "L": "#DC85F2", "W": "#FADFFF",
         "a": "#803BA8", "A": "#BC5CE0", "d": "#512272"},
    ),
    "rtp": (
        [
            "................",
            ".....######.....",
            "...##cccccc##...",
            "..#ccCCCCCCcc#..",
            ".#cC#bbbbbb#Cc#.",
            ".#cC#b#kk#b#Cc#.",
            "#cC#bb#GG#bb#Cc#",
            "#cC#bb#gg#bb#Cc#",
            "#cC#bb#kk#bb#Cc#",
            ".#cC#b#rr#b#Cc#.",
            ".#cC#bbbbbb#Cc#.",
            "..#ccCCCCCCcc#..",
            "...##cccccc##...",
            ".....######.....",
            "................",
            "................",
        ],
        {"#": "#100E22", "c": "#4E62BF", "C": "#8FB8FA", "b": "#201D38",
         "k": "#161329", "G": "#C6DEFF", "g": "#8FB8FA", "r": "#DC5CEB"},
    ),
    "spawn": (
        [
            "................",
            "................",
            "................",
            ".......##.......",
            "......#gg#......",
            "....##gggg##....",
            "...#RR####RR#...",
            "..#rRRRRRRRRr#..",
            "..#rWWWWWWWWr#..",
            "..#rWWWWWWWWr#..",
            "..#wDDDDDDDDw#..",
            "..#w#......#w#..",
            "..###......###..",
            "................",
            "................",
            "................",
        ],
        {"#": "#120F1E", "R": "#6F88DC", "r": "#4B5EB0", "W": "#EEF2FC",
         "w": "#4D456C", "D": "#726798", "g": "#C6DEFF", "G": "#EEF4FF"},
    ),
    "team": (
        [
            "................",
            "....########....",
            "...#sSSSSSSs#...",
            "...#sGGggGGs#...",
            "...#sGg##gGs#...",
            "...#sGgRRgGs#...",
            "...#sGgRRgGs#...",
            "...#sGGggGGs#...",
            "....#sSSSSs#....",
            ".....#sSSs#.....",
            "......#ss#......",
            ".......##.......",
            "................",
            "................",
            "................",
            "................",
        ],
        {"#": "#120F1E", "s": "#565B82", "S": "#9AA4D2", "g": "#4E62BF",
         "G": "#8FB8FA", "R": "#DC5CEB"},
    ),
    "profil": (
        [
            "................",
            ".....######.....",
            "....#BBBBBB#....",
            "...#bBWWWWBb#...",
            "...#bB#WW#Bb#...",
            "...#bBWWWWBb#...",
            "....#bssssb#....",
            ".....##ss##.....",
            "...###CCCC###...",
            "..#cCCCCCCCCc#..",
            "..#cC#CCCC#Cc#..",
            "..#cC#OOOO#Cc#..",
            "..#cCCCCCCCCc#..",
            "...##########...",
            "................",
            "................",
        ],
        {"#": "#120F1E", "B": "#6F88DC", "b": "#4B5EB0", "W": "#F0F3FC",
         "s": "#B8C4E6", "C": "#8FB8FA", "c": "#4E62BF", "O": "#DC5CEB"},
    ),
    "util": (
        [
            "................",
            "................",
            "..#####..#####..",
            "..#CCC#..#OOO#..",
            "..#CcC#..#OoO#..",
            "..#####..#####..",
            "................",
            "................",
            "..#####..#####..",
            "..#OOO#..#CCC#..",
            "..#OoO#..#CcC#..",
            "..#####..#####..",
            "................",
            "................",
            "................",
            "................",
        ],
        {"#": "#120F1E", "C": "#8FB8FA", "c": "#4E62BF", "O": "#DC5CEB", "o": "#8E288A"},
    ),
    "hub": (
        [
            "................",
            "................",
            "......####......",
            ".....#rrrr#.....",
            "....#rRrrRr#....",
            "...#rRRRRRRr#...",
            "..##########.#..",
            "...#pGGGGGG#....",
            "...#pG#gg#G#....",
            "...#pG#gg#G#....",
            "...#pG####G#....",
            "...#ppppppp#....",
            "...#########....",
            "................",
            "................",
            "................",
        ],
        {"#": "#140D22", "r": "#7C2A88", "R": "#C952DB", "p": "#67648A",
         "G": "#8FB8FA", "g": "#4E62BF"},
    ),
    # ── Utility sub-screen icons ──
    "shop": (
        [
            "................",
            "......####......",
            ".....#s..s#.....",
            "....#s....s#....",
            "..############..",
            ".#cCCCCCCCCCCc#.",
            ".#cC#FFFFFF#Cc#.",
            ".#cC#C#FF#C#Cc#.",
            ".#cC#FFFFFF#Cc#.",
            ".#cCCCCCCCCCCc#.",
            ".#cDDDDDDDDDDc#.",
            ".#cDDDDDDDDDDc#.",
            "..############..",
            "................",
            "................",
            "................",
        ],
        {"#": "#120F1E", "s": "#9AA4D2", "c": "#4E62BF", "C": "#8FB8FA",
         "D": "#6B8BE0", "F": "#EEF4FF"},
    ),
    "sell": (
        [
            "................",
            ".......##.......",
            "......#gg#......",
            "....##GGGG##....",
            "...#gGYYYYGg#...",
            "...#gG#gg#Gg#...",
            "...#gG#GG#Gg#...",
            "...#gG#gg#Gg#...",
            "...#gGYYYYGg#...",
            "....##GGGG##....",
            "......#gg#......",
            ".......##.......",
            "................",
            "................",
            "................",
            "................",
        ],
        {"#": "#120F0E", "g": "#B88826", "G": "#E2B340", "Y": "#F8DE88"},
    ),
    "crates": (
        [
            "................",
            "................",
            "..############..",
            ".#oOOOOOOOOOOo#.",
            ".#o#s######s#o#.",
            ".#o#sPPPPPP#so#.",
            ".#o#s##GG##s#o#.",
            ".#o#s#GyyG#s#o#.",
            ".#o#s##GG##s#o#.",
            ".#o#sPPPPPP#so#.",
            ".#o#s######s#o#.",
            ".#oOOOOOOOOOOo#.",
            "..############..",
            "................",
            "................",
            "................",
        ],
        {"#": "#140D22", "o": "#6E237A", "O": "#B342C4", "P": "#DC85F2",
         "s": "#3A1A46", "G": "#8FB8FA", "y": "#EEF4FF"},
    ),
    "home": (
        [
            "................",
            "................",
            "......####......",
            ".....#cCCc#.....",
            "....#cCCCCc#....",
            "...#cCCCCCCc#...",
            "..###WWWWWW###..",
            "...#WWWWWWWW#...",
            "...#WW####WW#...",
            "...#WW#dd#WW#...",
            "...#WW#dD#WW#...",
            "...#WWWWWWWW#...",
            "...##########...",
            "................",
            "................",
            "................",
        ],
        {"#": "#120F1E", "c": "#4E62BF", "C": "#8FB8FA", "W": "#E8EEFA",
         "d": "#6E4A2C", "D": "#A37246"},
    ),
    "warp": (
        [
            "................",
            "....########....",
            "...#cCCCCCCc#...",
            "..#c#oooooo#c#..",
            "..#c#oOOOOo#c#..",
            "..#c#oOwwOo#c#..",
            "..#c#oOwwOo#c#..",
            "..#c#oOwwOo#c#..",
            "..#c#oOOOOo#c#..",
            "..#c#oooooo#c#..",
            "...#cCCCCCCc#...",
            "...#cCCCCCCc#...",
            "..############..",
            "................",
            "................",
            "................",
        ],
        {"#": "#120F1E", "c": "#4E62BF", "C": "#8FB8FA",
         "o": "#7A2C80", "O": "#DC5CEB", "w": "#F7D2FF"},
    ),
    "ec": (
        [
            "................",
            "................",
            "..############..",
            ".#kEEEEEEEEEEk#.",
            ".#ke#OOOOOO#ek#.",
            ".#ke#O####O#ek#.",
            ".#ke#O#CC#O#ek#.",
            ".#ke#O#cc#O#ek#.",
            ".#ke#O####O#ek#.",
            ".#ke#OOOOOO#ek#.",
            ".#keeeeeeeeeek#.",
            ".#kEEEEEEEEEEk#.",
            "..############..",
            "................",
            "................",
            "................",
        ],
        {"#": "#0F0C1B", "k": "#1D1933", "E": "#2D4759", "e": "#1B2E3C",
         "O": "#7A2C80", "C": "#C6DEFF", "c": "#8FB8FA"},
    ),
    "lb": (
        [
            "................",
            "................",
            "...###....###...",
            "..#gGG####GGg#..",
            "..#g#gGGGGg#g#..",
            "...##gGYYGg##...",
            "....#gGGGGg#....",
            ".....#gggg#.....",
            "......#gg#......",
            "......#GG#......",
            ".....#gggg#.....",
            "....#GGGGGG#....",
            "....########....",
            "................",
            "................",
            "................",
        ],
        {"#": "#120F0E", "g": "#B88826", "G": "#E2B340", "Y": "#F8DE88"},
    ),
    "settings": (
        [
            "................",
            "......####......",
            "......#SS#......",
            "..####sSSs####..",
            "..#sSSssssSSs#..",
            "...#sS####Ss#...",
            "..##s#CCCC#s##..",
            "..#sS#C##C#Ss#..",
            "..#sS#C##C#Ss#..",
            "..##s#CCCC#s##..",
            "...#sS####Ss#...",
            "..#sSSssssSSs#..",
            "..####sSSs####..",
            "......#SS#......",
            "......####......",
            "................",
        ],
        {"#": "#120F1E", "S": "#DCE4FF", "s": "#7D88B8", "C": "#8FB8FA"},
    ),
    "stats": (
        [
            "................",
            "................",
            "..##........##..",
            "..#w########w#..",
            "..#w........w#..",
            "..#w..##....w#..",
            "..#w..GG..##w#..",
            "..#w..GG..GGw#..",
            "..#w#.GG#.GGw#..",
            "..#wr.GG#.GGw#..",
            "..#wr#GG#.GGw#..",
            "..#w########w#..",
            "..###......###..",
            "................",
            "................",
            "................",
        ],
        {"#": "#120F1E", "w": "#8B90B6", "G": "#8FB8FA", "r": "#DC5CEB"},
    ),
    "back": (
        [
            "................",
            "................",
            "......##........",
            ".....#CC#.......",
            "....#CCC#.......",
            "...#CCCCCCCCCC#.",
            "..#CCCCCCCCCC#..",
            "...#CCCCCCCCCC#.",
            "....#CCC#.......",
            ".....#CC#.......",
            "......##........",
            "................",
            "................",
            "................",
            "................",
            "................",
        ],
        {"#": "#120F1E", "C": "#8FB8FA"},
    ),
}

PRIMARY_CARDS = [
    {"id": "auction", "title": "LELANG", "sub": "/ah · pasar pemain", "accent": PAL["ice"]},
    {"id": "orders",  "title": "ORDERS", "sub": "/order · pesan item", "accent": PAL["ice"]},
    {"id": "bounty",  "title": "BOUNTY", "sub": "/bounty · buruan", "accent": PAL["orchid"]},
    {"id": "duels",   "title": "DUELS",  "sub": "/duel · arena 1v1", "accent": PAL["orchid"]},
]
COMPACT_CARDS = [
    {"id": "shards", "title": "SHARDS", "sub": "/shard shop", "accent": PAL["orchid"]},
    {"id": "rtp",    "title": "RTP",    "sub": "/rtp acak",   "accent": PAL["ice"]},
]
RAIL_ITEMS = [
    ("spawn",  "SPAWN"),
    ("team",   "TEAM"),
    ("profil", "PROFIL"),
    ("util",   "UTILITAS"),
]
UTIL_CARDS = [
    {"id": "shop",     "title": "SHOP",        "sub": "/shop · toko server",    "accent": PAL["ice"]},
    {"id": "sell",     "title": "SELL",        "sub": "/sell · jual item",      "accent": PAL["ice"]},
    {"id": "crates",   "title": "CRATES",      "sub": "/warp crates · keyall",  "accent": PAL["orchid"]},
    {"id": "home",     "title": "HOMES",       "sub": "/home · rumah kamu",     "accent": PAL["ice"]},
    {"id": "warp",     "title": "WARPS",       "sub": "/warp · lokasi cepat",   "accent": PAL["ice"]},
    {"id": "ec",       "title": "ENDERCHEST",  "sub": "/ec · penyimpanan aman", "accent": PAL["orchid"]},
    {"id": "lb",       "title": "LEADERBOARD", "sub": "/leaderboard · top",     "accent": PAL["ice"]},
    {"id": "settings", "title": "SETTINGS",    "sub": "/settings · preferensi", "accent": PAL["ice"]},
]


def _hex_rgba(hx: str) -> RGBA:
    h = hx.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


def render_pixel_icon(name: str, scale: int = 3) -> Image.Image:
    rows, cmap = PIXEL_ICONS[name]
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != "." and ch in cmap:
                px[x, y] = _hex_rgba(cmap[ch])
    return im.resize((16 * scale, 16 * scale), Image.Resampling.NEAREST)


def rounded_rect(size: Tuple[int, int], r: int, fill: RGBA, outline: RGBA | None = None,
                 border: int = 2, ss: int = 2) -> Image.Image:
    w, h = size
    hi = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(hi)
    if outline and border > 0:
        d.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1], radius=r * ss, fill=outline)
        d.rounded_rectangle([border * ss, border * ss, w * ss - 1 - border * ss, h * ss - 1 - border * ss],
                            radius=max(1, (r - border) * ss), fill=fill)
    else:
        d.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1], radius=r * ss, fill=fill)
    return hi.resize((w, h), Image.Resampling.LANCZOS)


def tactile_tile(size: Tuple[int, int], r: int, face: RGBA, rim: RGBA, top_hl: RGBA,
                 lip: RGBA, hovered: bool = False) -> Image.Image:
    w, h = size
    base = rounded_rect((w, h), r, lip, outline=rim, border=2, ss=2)
    inner = rounded_rect((w - 4, h - 8), max(2, r - 2), face, ss=2)
    base.alpha_composite(inner, (2, 2))
    hl = Image.new("RGBA", (w - 20, 2), top_hl if not hovered else (200, 222, 255, 95))
    base.alpha_composite(hl, (10, 4))
    return base


def build_panel_bg(w: int = 880, h: int = 496) -> Image.Image:
    frame = rounded_rect((w, h), 20, PAL["bg"], outline=PAL["outer_rim"], border=3, ss=2)
    ImageDraw.Draw(frame).rectangle([28, 3, w - 29, 5], fill=(143, 184, 250, 72))

    rail = rounded_rect((208, 440), 14, PAL["rail_bg"], outline=PAL["rail_rim"], border=2, ss=2)
    frame.alpha_composite(rail, (28, 28))

    ImageDraw.Draw(frame).rectangle([48, 166, 216, 167], fill=PAL["seam"])
    ImageDraw.Draw(frame).rectangle([104, 166, 134, 168], fill=PAL["ice"])
    ImageDraw.Draw(frame).rectangle([136, 166, 160, 168], fill=PAL["orchid"])
    ImageDraw.Draw(frame).rectangle([48, 400, 216, 401], fill=PAL["seam"])

    ImageDraw.Draw(frame).rectangle([260, 70, 852, 71], fill=PAL["seam"])
    ImageDraw.Draw(frame).rectangle([260, 70, 326, 72], fill=PAL["ice"])
    ImageDraw.Draw(frame).rectangle([328, 70, 360, 72], fill=PAL["orchid"])
    return frame


def build_sub_bg(w: int = 880, h: int = 496) -> Image.Image:
    """Open rounded midnight-indigo frame for UTILITAS & PROFIL sub-screens (no left rail)."""
    frame = rounded_rect((w, h), 20, PAL["bg"], outline=PAL["outer_rim"], border=3, ss=2)
    ImageDraw.Draw(frame).rectangle([28, 3, w - 29, 5], fill=(143, 184, 250, 72))
    # Header etched rule across width (logical x=16..424, y=38 -> @2x: 32..848, 76)
    ImageDraw.Draw(frame).rectangle([32, 76, 848, 77], fill=PAL["seam"])
    ImageDraw.Draw(frame).rectangle([32, 76, 118, 78], fill=PAL["ice"])
    ImageDraw.Draw(frame).rectangle([120, 76, 164, 78], fill=PAL["orchid"])
    return frame


def build_crest_block() -> Image.Image:
    w, h = 208, 136
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    with zipfile.ZipFile(ANARCHY_LOGO_ZIP) as z:
        raw_logo = Image.open(io.BytesIO(z.read("assets/minecraft/textures/celestiaanarchy/logo.png"))).convert("RGBA")
    bbox = raw_logo.getbbox()
    if bbox:
        raw_logo = raw_logo.crop(bbox)
    max_w, max_h = 192, 62
    scale = min(max_w / raw_logo.width, max_h / raw_logo.height)
    nw, nh = max(1, round(raw_logo.width * scale)), max(1, round(raw_logo.height * scale))
    im.alpha_composite(raw_logo.resize((nw, nh), Image.Resampling.LANCZOS), ((w - nw) // 2, 10 + (max_h - nh) // 2))

    t1, t2 = "CELESTIA", "ANARCHY"
    w1, w2 = measure_mc_text(t1, scale=2, tracking=1), measure_mc_text(t2, scale=2, tracking=1)
    draw_mc_text(im, (w - w1) // 2, 84, t1, PAL["ice_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(im, (w - w2) // 2, 104, t2, PAL["orchid"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    return im


def build_header_title(title: str, subtitle: str) -> Image.Image:
    im = Image.new("RGBA", (360, 40), (0, 0, 0, 0))
    draw_mc_text(im, 0, 6, title, PAL["text"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(im, 0, 26, subtitle, PAL["subtle"], scale=1, tracking=1)
    return im


def build_rail_button(icon_name: str, label: str, hovered: bool = False, danger: bool = False) -> Image.Image:
    w, h = 176, 48
    if danger:
        face = PAL["orchid_bh"] if hovered else PAL["orchid_bg"]
        rim = PAL["orchid"] if hovered else PAL["orchid_rim"]
        hl = (220, 120, 240, 68)
        text_col = PAL["orchid_hi"] if hovered else PAL["text"]
    else:
        face = PAL["tile_hi"] if hovered else PAL["tile"]
        rim = PAL["ice"] if hovered else PAL["tile_rim"]
        hl = PAL["tile_top"]
        text_col = PAL["ice_hi"] if hovered else PAL["text"]

    btn = tactile_tile((w, h), 10, face, rim, hl, PAL["tile_lip"], hovered=hovered)
    btn.alpha_composite(render_pixel_icon(icon_name, scale=2), (10, 6))
    tx = 44 if len(label) >= 7 else 48
    trk = 0 if len(label) >= 7 else 1
    draw_mc_text(btn, tx, 16, label, text_col, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=trk)
    return btn


def build_primary_card(card: dict, hovered: bool = False) -> Image.Image:
    w, h = 288, 132
    acc: RGBA = card["accent"]
    face = PAL["tile_hi"] if hovered else PAL["tile"]
    rim = acc if hovered else PAL["tile_rim"]
    btn = tactile_tile((w, h), 12, face, rim, PAL["tile_top"], PAL["tile_lip"], hovered=hovered)

    sock = rounded_rect((76, 76), 10, PAL["socket"], outline=acc if hovered else PAL["socket_rim"], border=2, ss=2)
    btn.alpha_composite(sock, (18, 24))
    ImageDraw.Draw(btn).rectangle([20, 26, 91, 28], fill=(8, 6, 16, 185))
    btn.alpha_composite(render_pixel_icon(card["id"], scale=3), (18 + 14, 24 + 14))

    title_col = (PAL["ice_hi"] if acc == PAL["ice"] else PAL["orchid_hi"]) if hovered else PAL["text"]
    draw_mc_text(btn, 112, 34, card["title"], title_col, scale=3, shadow=PAL["shadow"], shadow_offset=(0, 3), tracking=1)
    draw_mc_text(btn, 112, 74, card["sub"].upper(), PAL["text"] if hovered else PAL["muted"],
                 scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)

    if hovered:
        ImageDraw.Draw(btn).polygon([(w - 28, h - 32), (w - 20, h - 26), (w - 28, h - 20)], fill=acc)
    ImageDraw.Draw(btn).rectangle([w - 26, 12, w - 14, 15], fill=acc)
    return btn


def build_compact_card(card: dict, hovered: bool = False) -> Image.Image:
    w, h = 288, 88
    acc: RGBA = card["accent"]
    face = PAL["tile_hi"] if hovered else PAL["tile"]
    rim = acc if hovered else PAL["tile_rim"]
    btn = tactile_tile((w, h), 12, face, rim, PAL["tile_top"], PAL["tile_lip"], hovered=hovered)

    sock = rounded_rect((56, 56), 9, PAL["socket"], outline=acc if hovered else PAL["socket_rim"], border=2, ss=2)
    btn.alpha_composite(sock, (16, 13))
    btn.alpha_composite(render_pixel_icon(card["id"], scale=2), (16 + 12, 13 + 12))

    title_col = (PAL["ice_hi"] if acc == PAL["ice"] else PAL["orchid_hi"]) if hovered else PAL["text"]
    draw_mc_text(btn, 88, 22, card["title"], title_col, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(btn, 88, 48, card["sub"].upper(), PAL["text"] if hovered else PAL["muted"],
                 scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)
    if hovered:
        ImageDraw.Draw(btn).polygon([(w - 26, h - 28), (w - 18, h - 22), (w - 26, h - 16)], fill=acc)
    return btn


def build_util_card(card: dict, hovered: bool = False) -> Image.Image:
    """396x84 @ 2x (198x42 logical) clean horizontal tile for the 2x4 UTILITAS sub-screen."""
    w, h = 396, 84
    acc: RGBA = card["accent"]
    face = PAL["tile_hi"] if hovered else PAL["tile"]
    rim = acc if hovered else PAL["tile_rim"]
    btn = tactile_tile((w, h), 11, face, rim, PAL["tile_top"], PAL["tile_lip"], hovered=hovered)

    sock = rounded_rect((56, 56), 9, PAL["socket"], outline=acc if hovered else PAL["socket_rim"], border=2, ss=2)
    btn.alpha_composite(sock, (14, 12))
    btn.alpha_composite(render_pixel_icon(card["id"], scale=2), (14 + 12, 12 + 12))

    title_col = (PAL["ice_hi"] if acc == PAL["ice"] else PAL["orchid_hi"]) if hovered else PAL["text"]
    draw_mc_text(btn, 86, 20, card["title"], title_col, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(btn, 86, 46, card["sub"].upper(), PAL["text"] if hovered else PAL["muted"],
                 scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)
    ImageDraw.Draw(btn).rectangle([w - 24, 11, w - 13, 14], fill=acc)
    if hovered:
        ImageDraw.Draw(btn).polygon([(w - 26, h - 28), (w - 18, h - 22), (w - 26, h - 16)], fill=acc)
    return btn


def build_prof_action_btn(icon_name: str, label: str, acc: RGBA, hovered: bool = False) -> Image.Image:
    """320x52 @ 2x (160x26 logical) tactile action button for Bedrock PROFIL 2x2 grid."""
    w, h = 320, 52
    face = PAL["tile_hi"] if hovered else PAL["tile"]
    rim = acc if hovered else PAL["tile_rim"]
    btn = tactile_tile((w, h), 10, face, rim, PAL["tile_top"], PAL["tile_lip"], hovered=hovered)
    btn.alpha_composite(render_pixel_icon(icon_name, scale=2), (14, 8))
    text_col = (PAL["ice_hi"] if acc == PAL["ice"] else PAL["orchid_hi"]) if hovered else PAL["text"]
    draw_mc_text(btn, 58, 18, label, text_col, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    return btn


def build_close_btn(hovered: bool = False) -> Image.Image:
    w = h = 38
    face = PAL["orchid_bh"] if hovered else PAL["tile"]
    rim = PAL["orchid"] if hovered else PAL["tile_rim"]
    btn = tactile_tile((w, h), 9, face, rim, PAL["tile_top"], PAL["tile_lip"], hovered=hovered)
    d = ImageDraw.Draw(btn)
    col = (255, 255, 255, 255) if hovered else PAL["muted"]
    d.line([(12, 11), (26, 25)], fill=col, width=4)
    d.line([(26, 11), (12, 25)], fill=col, width=4)
    return btn


def build_info_btn(hovered: bool = False) -> Image.Image:
    w, h = 88, 38
    face = PAL["tile_hi"] if hovered else PAL["tile"]
    rim = PAL["ice"] if hovered else PAL["tile_rim"]
    btn = tactile_tile((w, h), 9, face, rim, PAL["tile_top"], PAL["tile_lip"], hovered=hovered)
    tw = measure_mc_text("INFO", scale=2, tracking=1)
    draw_mc_text(btn, (w - tw) // 2, 11, "INFO", PAL["ice_hi"] if hovered else PAL["text"],
                 scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    return btn


def build_back_btn(hovered: bool = False) -> Image.Image:
    """140x38 @ 2x (70x19 logical) compact header back button with geometric left chevron."""
    w, h = 140, 38
    face = PAL["orchid_bh"] if hovered else PAL["tile"]
    rim = PAL["orchid"] if hovered else PAL["tile_rim"]
    btn = tactile_tile((w, h), 9, face, rim, PAL["tile_top"], PAL["tile_lip"], hovered=hovered)
    col = PAL["orchid_hi"] if hovered else PAL["text"]
    ImageDraw.Draw(btn).polygon([(22, 11), (13, 18), (22, 25)], fill=col)
    draw_mc_text(btn, 30, 11, "KEMBALI", col, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    return btn


def build_stat_box() -> Image.Image:
    """Clean recessed dark indigo stat card for Bedrock PROFIL screen (nineslice-safe, no rail seam)."""
    return rounded_rect((336, 102), 10, PAL["rail_bg"], outline=PAL["rail_rim"], border=2, ss=2)


def build_all_sprites() -> Dict[str, Image.Image]:
    s: Dict[str, Image.Image] = {}
    s["panel_bg"] = build_panel_bg()
    s["sub_bg"] = build_sub_bg()
    s["stat_box"] = build_stat_box()
    s["crest"] = build_crest_block()
    s["right_title"] = build_header_title("MENU ANARCHY", "PILIH FITUR ATAU AKSES CEPAT")
    s["util_title"] = build_header_title("UTILITAS & FITUR", "AKSES CEPAT MODUL DONUTCORE")
    s["prof_title"] = build_header_title("PROFIL PEMAIN", "STATISTIK, RANK & AKUN KAMU")
    s["btn_close"] = build_close_btn(False)
    s["btn_close_hover"] = build_close_btn(True)
    s["btn_info"] = build_info_btn(False)
    s["btn_info_hover"] = build_info_btn(True)
    s["btn_back"] = build_back_btn(False)
    s["btn_back_hover"] = build_back_btn(True)

    for c in PRIMARY_CARDS:
        s[f"card_{c['id']}"] = build_primary_card(c, False)
        s[f"card_{c['id']}_hover"] = build_primary_card(c, True)
    for c in COMPACT_CARDS:
        s[f"card_{c['id']}"] = build_compact_card(c, False)
        s[f"card_{c['id']}_hover"] = build_compact_card(c, True)
    for rid, lbl in RAIL_ITEMS:
        s[f"rail_{rid}"] = build_rail_button(rid, lbl, False)
        s[f"rail_{rid}_hover"] = build_rail_button(rid, lbl, True)
    s["rail_hub"] = build_rail_button("hub", "KE HUB", False, danger=True)
    s["rail_hub_hover"] = build_rail_button("hub", "KE HUB", True, danger=True)

    for c in UTIL_CARDS:
        s[f"util_{c['id']}"] = build_util_card(c, False)
        s[f"util_{c['id']}_hover"] = build_util_card(c, True)

    s["prof_settings"] = build_prof_action_btn("settings", "SETTINGS", PAL["ice"], False)
    s["prof_settings_hover"] = build_prof_action_btn("settings", "SETTINGS", PAL["ice"], True)
    s["prof_stats"] = build_prof_action_btn("stats", "STATS ASLI", PAL["ice"], False)
    s["prof_stats_hover"] = build_prof_action_btn("stats", "STATS ASLI", PAL["ice"], True)
    s["prof_lb"] = build_prof_action_btn("lb", "LEADERBOARD", PAL["ice"], False)
    s["prof_lb_hover"] = build_prof_action_btn("lb", "LEADERBOARD", PAL["ice"], True)
    s["prof_back"] = build_prof_action_btn("back", "KEMBALI", PAL["orchid"], False)
    s["prof_back_hover"] = build_prof_action_btn("back", "KEMBALI", PAL["orchid"], True)
    return s


def pin_right(img: Image.Image) -> Image.Image:
    out = img.copy()
    w, h = out.size
    if w > 0 and h > 0 and out.getpixel((w - 1, 0))[3] == 0:
        out.putpixel((w - 1, 0), (0, 0, 0, 1))
    return out


def make_hit_rect(w: int, h: int = 9) -> Image.Image:
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    im.putpixel((w - 1, 0), (0, 0, 0, 1))
    return im


def write_json(path: Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def write_deterministic_zip(source_dir: Path, out_zip: Path) -> None:
    out_zip.parent.mkdir(parents=True, exist_ok=True)
    fixed_dt = (2026, 12, 20, 0, 0, 0)
    files = sorted(p for p in source_dir.rglob("*") if p.is_file())
    with zipfile.ZipFile(out_zip, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        for file_path in files:
            arcname = file_path.relative_to(source_dir).as_posix()
            info = zipfile.ZipInfo(arcname, date_time=fixed_dt)
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            zf.writestr(info, file_path.read_bytes())


def sha1_hex(path: Path) -> str:
    return hashlib.sha1(path.read_bytes()).hexdigest()


def build_java_rp(sprites: Dict[str, Image.Image]) -> Path:
    java_root = ASSETS_OUT / "java-rp"
    if java_root.exists():
        shutil.rmtree(java_root)
    java_root.mkdir(parents=True, exist_ok=True)

    with zipfile.ZipFile(ANARCHY_LOGO_ZIP) as z:
        z.extractall(java_root)

    j_font = java_root / "assets" / "celestiaanarchy" / "font"
    j_tex = java_root / "assets" / "celestiaanarchy" / "textures" / "font" / "canvas"
    j_tex.mkdir(parents=True, exist_ok=True)

    advances = {}
    for bit in range(11):
        advances[chr(0xEB00 + bit)] = 1 << bit
        advances[chr(0xEB10 + bit)] = -(1 << bit)
    write_json(j_font / "space.json", {"providers": [{"type": "space", "advances": advances}]})

    providers: List[dict] = []
    used_cps: set[int] = set()

    def add_glyph(cp: int, rel: str, img: Image.Image, height: int, y_top: int, pin: bool = True) -> None:
        assert cp not in used_cps, f"duplicate cp {hex(cp)}"
        assert 0xEA00 <= cp <= 0xEAFF, f"cp out of range: {hex(cp)}"
        assert img.width <= 256 and img.height <= 256, f"{rel} size {img.size} > 256"
        used_cps.add(cp)
        ascent = 7 - y_top
        assert ascent <= height, f"ascent {ascent} > height {height} for {rel}"
        out = pin_right(img) if pin else img
        out.save(j_tex / f"{rel}.png", optimize=True)
        providers.append({
            "type": "bitmap",
            "file": f"celestiaanarchy:font/canvas/{rel}.png",
            "ascent": ascent,
            "height": height,
            "chars": [chr(cp)],
        })

    def add_tiled(base_cp: int, name: str, img: Image.Image, cols: int, rows: int,
                  logical_tile_h: int, y_offset: int) -> None:
        w, h = img.size
        assert w % cols == 0 and h % rows == 0, f"{name} {w}x{h} not divisible by {cols}x{rows}"
        tw, th = w // cols, h // rows
        assert tw <= 256 and th <= 256, f"{name} tile {tw}x{th} > 256"
        for r in range(rows):
            for c in range(cols):
                crop = img.crop((c * tw, r * th, (c + 1) * tw, (r + 1) * th))
                add_glyph(base_cp + r * cols + c, f"{name}_c{c}r{r}", crop,
                          logical_tile_h, y_offset + r * logical_tile_h)

    def add_frame_mask(cp: int, rel: str, bg: Image.Image) -> None:
        padded = Image.new("RGBA", (920, 540), (0, 0, 0, 0))
        padded.alpha_composite(bg, (20, 22))
        frame_glyph = padded.resize((230, 135), Image.Resampling.LANCZOS)
        used_cps.add(cp)
        frame_glyph.save(j_tex / f"{rel}.png", optimize=True)
        providers.append({
            "type": "bitmap",
            "file": f"celestiaanarchy:font/canvas/{rel}.png",
            "ascent": 9,
            "height": 270,
            "chars": [chr(cp)],
        })

    # ── Main /menu (U+EA00..EA63) ──
    add_frame_mask(0xEA00, "panel_frame_460x270", sprites["panel_bg"])
    add_glyph(0xEA01, "crest", sprites["crest"], 68, 14)
    add_tiled(0xEA02, "right_title", sprites["right_title"], 2, 1, 20, 14)
    add_glyph(0xEA10, "btn_info", sprites["btn_info"], 19, 14)
    add_glyph(0xEA11, "btn_close", sprites["btn_close"], 19, 14)

    for i, (rid, _lbl) in enumerate(RAIL_ITEMS):
        add_glyph(0xEA20 + i, f"rail_{rid}", sprites[f"rail_{rid}"], 24, 88 + i * 28)
    add_glyph(0xEA24, "rail_hub", sprites["rail_hub"], 24, 204)

    for i, c in enumerate(PRIMARY_CARDS):
        add_tiled(0xEA30 + i * 2, f"card_{c['id']}", sprites[f"card_{c['id']}"], 2, 1, 66, 42 if i < 2 else 116)
    for i, c in enumerate(COMPACT_CARDS):
        add_tiled(0xEA40 + i * 2, f"card_{c['id']}", sprites[f"card_{c['id']}"], 2, 1, 44, 190)

    for cp, hw in ((0xEA60, 144), (0xEA61, 88), (0xEA62, 44), (0xEA63, 19)):
        add_glyph(cp, f"hit_{hw}", make_hit_rect(hw, 9), 9, 0, pin=False)

    # ── UTILITAS sub-screen (U+EA70..EA91) ──
    add_frame_mask(0xEA70, "util_frame_460x270", sprites["sub_bg"])
    add_tiled(0xEA71, "util_title", sprites["util_title"], 2, 1, 20, 14)
    add_glyph(0xEA73, "btn_back", sprites["btn_back"], 19, 14)

    for i, c in enumerate(UTIL_CARDS):
        row = i // 2
        y_top = 48 + row * 48
        add_tiled(0xEA80 + i * 2, f"util_{c['id']}", sprites[f"util_{c['id']}"], 2, 1, 42, y_top)

    add_glyph(0xEA90, "hit_198", make_hit_rect(198, 9), 9, 0, pin=False)
    add_glyph(0xEA91, "hit_70", make_hit_rect(70, 9), 9, 0, pin=False)

    write_json(j_font / "canvas.json", {"providers": providers})

    mcmeta_path = java_root / "pack.mcmeta"
    mcmeta = json.loads(mcmeta_path.read_text(encoding="utf-8"))
    mcmeta["pack"]["description"] = "Celestia Anarchy UI v1.3 + SULTAN-FINAL Ranks & Logo"
    write_json(mcmeta_path, mcmeta)

    out_zip = DELIV_DIR / JAVA_PACK_NAME
    write_deterministic_zip(java_root, out_zip)
    DIST_DIR.mkdir(parents=True, exist_ok=True)
    shutil.copy2(out_zip, DIST_DIR / JAVA_PACK_NAME)
    return out_zip


def _build_anarchy_bedrock_screens() -> dict:
    def btn_ctrl(idx: int, tex: str, w: int, h: int) -> dict:
        return {
            f"slot_{idx}": {
                "type": "stack_panel",
                "orientation": "vertical",
                "size": [w, h],
                "collection_name": "form_buttons",
                "controls": [{
                    f"btn_{idx}": {
                        "type": "button",
                        "collection_index": idx,
                        "size": [w, h],
                        "layer": 6,
                        "focus_enabled": True,
                        "default_control": "default",
                        "hover_control": "hover",
                        "pressed_control": "pressed",
                        "button_mappings": [
                            {"from_button_id": "button.menu_select", "to_button_id": "button.form_button_click", "mapping_type": "pressed"},
                            {"from_button_id": "button.menu_ok", "to_button_id": "button.form_button_click", "mapping_type": "focused"},
                        ],
                        "controls": [
                            {"default": {"type": "image", "texture": f"textures/ui/celestiaanarchy/{tex}", "size": ["100%", "100%"]}},
                            {"hover": {"type": "image", "texture": f"textures/ui/celestiaanarchy/{tex}_hover", "size": ["100%", "100%"]}},
                            {"pressed": {"type": "image", "texture": f"textures/ui/celestiaanarchy/{tex}_hover", "size": ["100%", "100%"]}},
                        ],
                    }
                }],
            }
        }

    def close_btn() -> dict:
        return {
            "type": "button",
            "size": [19, 19],
            "layer": 6,
            "focus_enabled": True,
            "default_control": "default",
            "hover_control": "hover",
            "pressed_control": "pressed",
            "button_mappings": [
                {"from_button_id": "button.menu_select", "to_button_id": "button.menu_exit", "mapping_type": "pressed"},
                {"from_button_id": "button.menu_ok", "to_button_id": "button.menu_exit", "mapping_type": "focused"},
            ],
            "controls": [
                {"default": {"type": "image", "texture": "textures/ui/celestiaanarchy/btn_close", "size": ["100%", "100%"]}},
                {"hover": {"type": "image", "texture": "textures/ui/celestiaanarchy/btn_close_hover", "size": ["100%", "100%"]}},
                {"pressed": {"type": "image", "texture": "textures/ui/celestiaanarchy/btn_close_hover", "size": ["100%", "100%"]}},
            ],
        }

    def gx(px: int) -> dict:
        return {f"gx_{px}": {"type": "panel", "size": [px, "100%"]}}

    def gy(px: int) -> dict:
        return {f"gy_{px}": {"type": "panel", "size": ["100%", px]}}

    def tag_visible(tag: str) -> list:
        return [
            {"binding_name": "#title_text"},
            {"binding_type": "view", "source_property_name": f"(not ((#title_text - '{tag}') = #title_text))", "target_property_name": "#visible"},
        ]

    # Build 2x4 utility rows (indices 0..7)
    util_rows = []
    for r in range(4):
        c0 = UTIL_CARDS[r * 2]
        c1 = UTIL_CARDS[r * 2 + 1]
        if r > 0:
            util_rows.append(gy(6))
        util_rows.append({
            f"urow_{r}": {
                "type": "stack_panel",
                "orientation": "horizontal",
                "size": [408, 42],
                "controls": [
                    btn_ctrl(r * 2, f"util_{c0['id']}", 198, 42),
                    gx(12),
                    btn_ctrl(r * 2 + 1, f"util_{c1['id']}", 198, 42),
                ],
            }
        })

    return {
        "celestiaanarchy_close_button": close_btn(),
        # 1) Main /menu (§c§a§u§m): buttons 0..3 primary, 4..5 compact, 6..9 rail, 10 hub
        "celestiaanarchy_menu_screen": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": tag_visible(TAG_MAIN),
            "controls": [
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.72, "size": ["100%", "100%"], "layer": 1}},
                {
                    "anarchy_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiaanarchy/panel_bg",
                        "size": [440, 248],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [
                            {
                                "left_rail": {
                                    "type": "stack_panel",
                                    "orientation": "vertical",
                                    "size": [104, 220],
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "offset": [14, 14],
                                    "layer": 3,
                                    "controls": [
                                        {"crest": {"type": "image", "texture": "textures/ui/celestiaanarchy/crest", "size": [104, 68]}},
                                        gy(6),
                                        {"r_spawn": {"type": "panel", "size": ["100%", 24], "controls": [btn_ctrl(6, "rail_spawn", 88, 24)]}},
                                        gy(4),
                                        {"r_team": {"type": "panel", "size": ["100%", 24], "controls": [btn_ctrl(7, "rail_team", 88, 24)]}},
                                        gy(4),
                                        {"r_profil": {"type": "panel", "size": ["100%", 24], "controls": [btn_ctrl(8, "rail_profil", 88, 24)]}},
                                        gy(4),
                                        {"r_util": {"type": "panel", "size": ["100%", 24], "controls": [btn_ctrl(9, "rail_util", 88, 24)]}},
                                        gy(10),
                                        {"r_hub": {"type": "panel", "size": ["100%", 24], "controls": [btn_ctrl(10, "rail_hub", 88, 24)]}},
                                    ],
                                }
                            },
                            {
                                "right_area": {
                                    "type": "stack_panel",
                                    "orientation": "vertical",
                                    "size": [296, 220],
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "offset": [130, 14],
                                    "layer": 3,
                                    "controls": [
                                        {
                                            "header": {
                                                "type": "panel",
                                                "size": ["100%", 20],
                                                "controls": [
                                                    {"title_img": {"type": "image", "texture": "textures/ui/celestiaanarchy/right_title", "size": [180, 20], "anchor_from": "left_middle", "anchor_to": "left_middle"}},
                                                    {"close_btn@server_form.celestiaanarchy_close_button": {"anchor_from": "right_middle", "anchor_to": "right_middle"}},
                                                ],
                                            }
                                        },
                                        gy(8),
                                        {"row0": {"type": "stack_panel", "orientation": "horizontal", "size": [296, 66], "controls": [btn_ctrl(0, "card_auction", 144, 66), gx(8), btn_ctrl(1, "card_orders", 144, 66)]}},
                                        gy(8),
                                        {"row1": {"type": "stack_panel", "orientation": "horizontal", "size": [296, 66], "controls": [btn_ctrl(2, "card_bounty", 144, 66), gx(8), btn_ctrl(3, "card_duels", 144, 66)]}},
                                        gy(8),
                                        {"row2": {"type": "stack_panel", "orientation": "horizontal", "size": [296, 44], "controls": [btn_ctrl(4, "card_shards", 144, 44), gx(8), btn_ctrl(5, "card_rtp", 144, 44)]}},
                                    ],
                                }
                            },
                            # Subtle live status line along bottom edge inside Bedrock /menu (#form_text)
                            {
                                "live_footer": {
                                    "type": "label",
                                    "text": "#form_text",
                                    "font_scale_factor": 0.72,
                                    "color": [0.60, 0.61, 0.73],
                                    "shadow": True,
                                    "anchor_from": "bottom_middle",
                                    "anchor_to": "bottom_middle",
                                    "offset": [56, -3],
                                    "layer": 5,
                                    "bindings": [{"binding_name": "#form_text"}],
                                }
                            },
                        ],
                    }
                },
            ],
        },
        # 2) UTILITAS sub-screen (§c§a§u§u): buttons 0..7 grid, 8 back
        "celestiaanarchy_util_screen": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": tag_visible(TAG_UTIL),
            "controls": [
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.72, "size": ["100%", "100%"], "layer": 1}},
                {
                    "util_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiaanarchy/sub_bg",
                        "size": [440, 248],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [{
                            "util_body": {
                                "type": "stack_panel",
                                "orientation": "vertical",
                                "size": [408, 220],
                                "anchor_from": "top_left",
                                "anchor_to": "top_left",
                                "offset": [16, 14],
                                "layer": 3,
                                "controls": [
                                    {
                                        "util_header": {
                                            "type": "panel",
                                            "size": ["100%", 20],
                                            "controls": [
                                                {"u_title": {"type": "image", "texture": "textures/ui/celestiaanarchy/util_title", "size": [180, 20], "anchor_from": "left_middle", "anchor_to": "left_middle"}},
                                                {
                                                    "u_actions": {
                                                        "type": "stack_panel",
                                                        "orientation": "horizontal",
                                                        "size": [96, 19],
                                                        "anchor_from": "right_middle",
                                                        "anchor_to": "right_middle",
                                                        "controls": [
                                                            btn_ctrl(8, "btn_back", 70, 19),
                                                            gx(7),
                                                            {"close_btn@server_form.celestiaanarchy_close_button": {}},
                                                        ],
                                                    }
                                                },
                                            ],
                                        }
                                    },
                                    gy(14),
                                    *util_rows,
                                ],
                            }
                        }],
                    }
                },
            ],
        },
        # 3) Custom PROFIL screen (§c§a§u§p): styled card + 2x2 action grid (0..3)
        "celestiaanarchy_prof_screen": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": tag_visible(TAG_PROF),
            "controls": [
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.72, "size": ["100%", "100%"], "layer": 1}},
                {
                    "prof_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiaanarchy/sub_bg",
                        "size": [380, 232],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [{
                            "prof_body": {
                                "type": "stack_panel",
                                "orientation": "vertical",
                                "size": [336, 204],
                                "anchor_from": "center",
                                "anchor_to": "center",
                                "layer": 3,
                                "controls": [
                                    {
                                        "prof_header": {
                                            "type": "panel",
                                            "size": ["100%", 20],
                                            "controls": [
                                                {"p_title": {"type": "image", "texture": "textures/ui/celestiaanarchy/prof_title", "size": [180, 20], "anchor_from": "left_middle", "anchor_to": "left_middle"}},
                                                {"close_btn@server_form.celestiaanarchy_close_button": {"anchor_from": "right_middle", "anchor_to": "right_middle"}},
                                            ],
                                        }
                                    },
                                    gy(12),
                                    {
                                        "stats_card": {
                                            "type": "image",
                                            "texture": "textures/ui/celestiaanarchy/stat_box",
                                            "size": ["100%", 102],
                                            "controls": [{
                                                "stats_label": {
                                                    "type": "label",
                                                    "text": "#form_text",
                                                    "size": ["100% - 20px", "100% - 14px"],
                                                    "anchor_from": "center",
                                                    "anchor_to": "center",
                                                    "color": [0.94, 0.95, 0.99],
                                                    "shadow": True,
                                                    "layer": 5,
                                                    "bindings": [{"binding_name": "#form_text"}],
                                                }
                                            }],
                                        }
                                    },
                                    gy(10),
                                    {"prow0": {"type": "stack_panel", "orientation": "horizontal", "size": [336, 26], "controls": [btn_ctrl(0, "prof_settings", 160, 26), gx(16), btn_ctrl(1, "prof_stats", 160, 26)]}},
                                    gy(8),
                                    {"prow1": {"type": "stack_panel", "orientation": "horizontal", "size": [336, 26], "controls": [btn_ctrl(2, "prof_lb", 160, 26), gx(16), btn_ctrl(3, "prof_back", 160, 26)]}},
                                ],
                            }
                        }],
                    }
                },
            ],
        },
        # 4) INFO / RULES scrollable screen (§c§a§u§i)
        "celestiaanarchy_info_screen": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": tag_visible(TAG_INFO),
            "controls": [
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.72, "size": ["100%", "100%"], "layer": 1}},
                {
                    "sub_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiaanarchy/sub_bg",
                        "size": ["86%", "80%"],
                        "max_size": [390, 224],
                        "min_size": [250, 155],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [{
                            "sub_inner": {
                                "type": "stack_panel",
                                "orientation": "vertical",
                                "size": ["100% - 32px", "100% - 24px"],
                                "anchor_from": "center",
                                "anchor_to": "center",
                                "layer": 3,
                                "controls": [
                                    {
                                        "sub_header": {
                                            "type": "panel",
                                            "size": ["100%", 22],
                                            "controls": [
                                                {
                                                    "sub_title": {
                                                        "type": "label",
                                                        "text": "#text",
                                                        "color": [0.58, 0.74, 0.99],
                                                        "shadow": True,
                                                        "anchor_from": "left_middle",
                                                        "anchor_to": "left_middle",
                                                        "layer": 5,
                                                        "bindings": [
                                                            {"binding_name": "#title_text"},
                                                            {"binding_type": "view", "source_property_name": f"(#title_text - '{TAG_INFO}')", "target_property_name": "#text"},
                                                        ],
                                                    }
                                                },
                                                {"close_btn@server_form.celestiaanarchy_close_button": {"anchor_from": "right_middle", "anchor_to": "right_middle"}},
                                            ],
                                        }
                                    },
                                    gy(6),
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
                        }],
                    }
                },
            ],
        },
    }


def build_merged_bedrock_v20(sprites: Dict[str, Image.Image]) -> Path:
    b_root = ASSETS_OUT / "bedrock-rp"
    if b_root.exists():
        shutil.rmtree(b_root)
    b_root.mkdir(parents=True, exist_ok=True)

    with zipfile.ZipFile(HUB_BEDROCK_V16) as z:
        z.extractall(b_root)

    tex_dir = b_root / "textures" / "ui" / "celestiaanarchy"
    tex_dir.mkdir(parents=True, exist_ok=True)
    for key, im in sprites.items():
        im.save(tex_dir / f"{key}.png", optimize=True)
    write_json(tex_dir / "panel_bg.json", {"nineslice_size": 16, "base_size": [880, 496]})
    write_json(tex_dir / "sub_bg.json", {"nineslice_size": 16, "base_size": [880, 496]})
    write_json(tex_dir / "stat_box.json", {"nineslice_size": 10, "base_size": [336, 102]})

    sf_path = b_root / "ui" / "server_form.json"
    sf = json.loads(sf_path.read_text(encoding="utf-8"))

    lf_bind = sf["long_form"]["modifications"][0]["value"][1]
    expr = lf_bind["source_property_name"]
    for t in (TAG_MAIN, TAG_UTIL, TAG_PROF, TAG_INFO):
        assert t not in expr, f"Tag {t} already in long_form!"
        expr = expr.replace("(#title_text - ", f"(#title_text - '{t}' - ", 1)
    lf_bind["source_property_name"] = expr

    router_ctrls = sf["celestiahub_long_form_router"]["controls"]
    router_ctrls.extend([
        {"anarchy_menu_screen@server_form.celestiaanarchy_menu_screen": {}},
        {"anarchy_util_screen@server_form.celestiaanarchy_util_screen": {}},
        {"anarchy_prof_screen@server_form.celestiaanarchy_prof_screen": {}},
        {"anarchy_info_screen@server_form.celestiaanarchy_info_screen": {}},
    ])

    sf.update(_build_anarchy_bedrock_screens())
    write_json(sf_path, sf)

    man_path = b_root / "manifest.json"
    man = json.loads(man_path.read_text(encoding="utf-8"))
    man["header"]["name"] = "Celestia Nation Hub ALL v20"
    man["header"]["description"] = "Celestia Anarchy v1.3 (/menu, /profil, Utilitas) + Dynamic Badges + SULTAN-FINAL"
    man["header"]["version"] = [1, 0, 24]
    man["modules"][0]["version"] = [1, 0, 24]
    write_json(man_path, man)

    out_mcpack = DELIV_DIR / BEDROCK_PACK_NAME
    write_deterministic_zip(b_root, out_mcpack)
    shutil.copy2(out_mcpack, DIST_DIR / BEDROCK_PACK_NAME)
    return out_mcpack


def build_preview(sprites: Dict[str, Image.Image]) -> Path:
    pw, ph = 960, 1740
    canvas = Image.new("RGBA", (pw, ph), (9, 7, 17, 255))

    # 1) Main /menu
    draw_mc_text(canvas, 40, 24, "1. /MENU UTAMA V1.3  ·  JAVA 1.21.11 & BEDROCK V20",
                 PAL["ice_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2))
    ox, oy = 40, 52
    canvas.alpha_composite(sprites["panel_bg"], (ox, oy))
    canvas.alpha_composite(sprites["crest"], (ox + 28, oy + 28))
    for i, (rid, _lbl) in enumerate(RAIL_ITEMS):
        canvas.alpha_composite(sprites[f"rail_{rid}_hover" if rid == "profil" else f"rail_{rid}"],
                               (ox + 44, oy + 176 + i * 56))
    canvas.alpha_composite(sprites["rail_hub"], (ox + 44, oy + 408))
    canvas.alpha_composite(sprites["right_title"], (ox + 260, oy + 28))
    canvas.alpha_composite(sprites["btn_info"], (ox + 716, oy + 28))
    canvas.alpha_composite(sprites["btn_close"], (ox + 814, oy + 28))
    for i, c in enumerate(PRIMARY_CARDS):
        col, row = i % 2, i // 2
        canvas.alpha_composite(sprites[f"card_{c['id']}"], (ox + 260 + col * 304, oy + 84 + row * 148))
    for i, c in enumerate(COMPACT_CARDS):
        canvas.alpha_composite(sprites[f"card_{c['id']}"], (ox + 260 + i * 304, oy + 380))
    # Mock live status bar underneath Java canvas
    draw_mc_text(canvas, 40, 558, "42 ONLINE  ·  24MS  ·  $125.4K  ·  1,850 SHARDS  ·  AMAN",
                 PAL["muted"], scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)

    # 2) UTILITAS 2x4 sub-screen (hover CRATES)
    draw_mc_text(canvas, 40, 594, "2. SUB-HALAMAN UTILITAS  ·  8 MODUL DONUTCORE  (HOVER CRATES)",
                 PAL["ice_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2))
    ox, oy = 40, 622
    canvas.alpha_composite(sprites["sub_bg"], (ox, oy))
    canvas.alpha_composite(sprites["util_title"], (ox + 32, oy + 28))
    canvas.alpha_composite(sprites["btn_back"], (ox + 656, oy + 28))
    canvas.alpha_composite(sprites["btn_close"], (ox + 810, oy + 28))
    for i, c in enumerate(UTIL_CARDS):
        col, row = i % 2, i // 2
        key = f"util_{c['id']}_hover" if c["id"] == "crates" else f"util_{c['id']}"
        canvas.alpha_composite(sprites[key], (ox + 32 + col * 420, oy + 96 + row * 96))

    # 3) Custom PROFIL Bedrock screen mockup
    draw_mc_text(canvas, 40, 1148, "3. PROFIL PEMAIN (/PROFIL)  ·  BEDROCK CUSTOM UI V20 & JAVA",
                 PAL["orchid_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2))
    ox, oy = 100, 1178
    prof_bg = rounded_rect((760, 464), 20, PAL["bg"], outline=PAL["outer_rim"], border=3, ss=2)
    ImageDraw.Draw(prof_bg).rectangle([28, 3, 731, 5], fill=(143, 184, 250, 72))
    ImageDraw.Draw(prof_bg).rectangle([44, 86, 716, 87], fill=PAL["seam"])
    ImageDraw.Draw(prof_bg).rectangle([44, 86, 130, 88], fill=PAL["ice"])
    ImageDraw.Draw(prof_bg).rectangle([132, 86, 176, 88], fill=PAL["orchid"])
    canvas.alpha_composite(prof_bg, (ox, oy))
    canvas.alpha_composite(sprites["prof_title"], (ox + 44, oy + 28))
    canvas.alpha_composite(sprites["btn_close"], (ox + 678, oy + 28))

    stat_box = rounded_rect((672, 204), 14, PAL["rail_bg"], outline=PAL["rail_rim"], border=2, ss=2)
    canvas.alpha_composite(stat_box, (ox + 44, oy + 108))
    lines = [
        ("PEMAIN",   "iyudhistira  -  OWNER",          PAL["ice_hi"]),
        ("TEAM",     "Celestia",                       PAL["text"]),
        ("SALDO",    "USD 125.4K  ·  SHARDS 1,850",    PAL["orchid_hi"]),
        ("PVP",      "34 KILLS  /  7 DEATHS  ·  4.86", PAL["text"]),
        ("KONEKSI",  "24ms  ·  42 ONLINE  ·  48 JAM",  PAL["muted"]),
        ("COMBAT",   "AMAN - TIDAK SEDANG COMBAT",     PAL["ice"]),
    ]
    for idx, (k, v, vc) in enumerate(lines):
        ly = oy + 128 + idx * 28
        draw_mc_text(canvas, ox + 68, ly, f"{k}:", PAL["muted"], scale=2, tracking=1)
        draw_mc_text(canvas, ox + 224, ly, v, vc, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)

    canvas.alpha_composite(sprites["prof_settings"], (ox + 44, oy + 332))
    canvas.alpha_composite(sprites["prof_stats_hover"], (ox + 396, oy + 332))
    canvas.alpha_composite(sprites["prof_lb"], (ox + 44, oy + 396))
    canvas.alpha_composite(sprites["prof_back"], (ox + 396, oy + 396))

    draw_mc_text(canvas, 40, 1680, "ZERO HOTBAR ITEMS  ·  ZERO JOIN POPUP  ·  COMBAT-TAG GUARD 15S AKTIF",
                 PAL["subtle"], scale=1, tracking=1)

    PREVIEW_OUT.parent.mkdir(parents=True, exist_ok=True)
    canvas.save(PREVIEW_OUT, optimize=True)
    return PREVIEW_OUT


def main() -> None:
    sprites = build_all_sprites()
    java_zip = build_java_rp(sprites)
    bedrock_mcpack = build_merged_bedrock_v20(sprites)
    preview = build_preview(sprites)

    j_sha1 = sha1_hex(java_zip)
    b_sha1 = sha1_hex(bedrock_mcpack)
    (DIST_DIR / "CHECKSUMS.txt").write_text(
        f"{JAVA_PACK_NAME}  size={java_zip.stat().st_size}  sha1={j_sha1}\n"
        f"{BEDROCK_PACK_NAME}  size={bedrock_mcpack.stat().st_size}  sha1={b_sha1}\n",
        encoding="utf-8",
    )
    print(f"JAVA RP:    {java_zip} ({java_zip.stat().st_size} B, sha1={j_sha1})")
    print(f"BEDROCK RP: {bedrock_mcpack} ({bedrock_mcpack.stat().st_size} B, sha1={b_sha1})")
    print(f"PREVIEW:    {preview} ({preview.stat().st_size} B)")


if __name__ == "__main__":
    main()
