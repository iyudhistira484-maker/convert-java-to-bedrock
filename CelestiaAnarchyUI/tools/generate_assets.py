#!/usr/bin/env python3
"""
Deterministic asset, resource-pack, and visual preview builder for
CelestiaAnarchyUI v1.2.0 — Brand-Matched Midnight Indigo Left-Rail + Split Board /menu GUI.

Design principles (distinct from Hub Showcase; zero AI/neon-template tropes):
  - Matte dark basalt-charcoal palette (#151418 / #1D1B21 / #25232A) with tactile
    1px top bevel highlight + 2px bottom shadow lip (crafted Minecraft GUI feel).
  - Restrained 2-accent identity: Burnished Gold (#E2B340) + Muted Crimson (#C94A4A).
  - Zero blurred neon orbs, zero micro-grid, zero filler micro-tags ("ECONOMY", etc.).
  - Rounded (non-sharp / non-lancip) frame, sidebar rail, tiles, and recessed item sockets.
  - Hand-authored 16x16 crisp pixel-art icons (nearest-neighbor scaled) for every slot.
  - Completely distinct Asymmetric Left-Rail + 2-Column Split Board layout (vs Hub's hero+3-card).

Codepoint isolation (ZERO collision with Hub v13 or SULTAN-FINAL):
  - U+E730..E77B : Preserved verbatim from CelestiaAnarchy-Logo-SULTAN-FINAL-ONLY-Java-RP.zip
  - U+E800..E91A : Reserved for CelestiaHubUI
  - U+EA00..EAFF : celestiaanarchy:canvas
  - U+EB00..EB1A : celestiaanarchy:space

Bedrock ui/server_form.json title tag isolation:
  - §c§a§u§m : Celestia Anarchy main /menu form
  - §c§a§u§i : Celestia Anarchy info/rules/stats form
"""

from __future__ import annotations

import hashlib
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

JAVA_PACK_NAME = "CelestiaAnarchyUI-Java-RP-v1.2.0.zip"
BEDROCK_PACK_NAME = "CelestiaNation-Hub-ALL-v19-ANARCHY-UI-Bedrock-RP.mcpack"

TAG_MAIN = "§c§a§u§m"
TAG_INFO = "§c§a§u§i"

RGBA = Tuple[int, int, int, int]

# Brand-unified Midnight Indigo-Obsidian + Celestial Ice-Blue + Anarchy Orchid-Magenta
# Sampled directly from assets/minecraft/textures/celestiaanarchy/logo.png & pack.png
PAL = {
    "outer_rim":  (66, 62, 98, 255),     # #423E62 muted indigo outer rim
    "bg":         (20, 17, 34, 255),     # #141122 matte midnight indigo-obsidian
    "rail_bg":    (14, 11, 26, 255),     # #0E0B1A darker recessed left sidebar (matches pack.png)
    "rail_rim":   (46, 42, 72, 255),     # #2E2A48
    "tile":       (31, 27, 51, 255),     # #1F1B33 tactile raised indigo-slate tile
    "tile_hi":    (43, 38, 69, 255),     # #2B2645 hover face
    "tile_top":   (92, 98, 146, 120),    # cool top inner bevel highlight
    "tile_lip":   (10, 8, 19, 255),      # #0A0813 bottom shadow lip
    "tile_rim":   (56, 51, 84, 255),     # #383354
    "socket":     (16, 13, 28, 255),     # #100D1C recessed item slot
    "socket_rim": (52, 48, 82, 255),     # #343052
    "seam":       (45, 40, 70, 255),     # #2D2846 etched divider
    "ice":        (143, 184, 250, 255),  # #8FB8FA CELESTIA ice-periwinkle blue
    "ice_hi":     (198, 222, 255, 255),  # #C6DEFF frost highlight
    "ice_deep":   (78, 98, 191, 255),    # #4E62BF CELESTIA 3D indigo shadow
    "orchid":     (220, 92, 235, 255),   # #DC5CEB ANARCHY orchid-magenta (matte-tuned)
    "orchid_hi":  (244, 184, 255, 255),  # #F4B8FF soft orchid highlight
    "orchid_bg":  (38, 18, 46, 255),     # #26122E dark plum base for KE HUB
    "orchid_bh":  (58, 26, 70, 255),     # #3A1A46 hover plum base
    "orchid_rim": (122, 44, 128, 255),   # #7A2C80 muted plum rim
    "text":       (240, 243, 252, 255),  # #F0F3FC crisp starlight white
    "muted":      (154, 156, 186, 255),  # #9A9CBA cool lavender-slate
    "subtle":     (102, 104, 136, 255),  # #666888
    "shadow":     (8, 6, 16, 235),
}

# Hand-authored 16x16 Minecraft-style pixel art icons (pure integer grid!)
PIXEL_ICONS: Dict[str, Tuple[List[str], Dict[str, str]]] = {
    "crest": (
        [
            "................",
            ".......##.......",
            "......#gg#......",
            ".....#gGGg#.....",
            "....#gGrrGg#....",
            "...#gGrRRrGg#...",
            "...#ggrRRrgg#...",
            "..#o#gRRRRg#o#..",
            "..#o#gRyyRg#o#..",
            "..#og#RyyR#go#..",
            "...#g#rRRr#g#...",
            "...#g#rrrr#g#...",
            "....#gg##gg#....",
            ".....#dddd#.....",
            "......####......",
            "................",
        ],
        {"#": "#0F0C0D", "g": "#B88424", "G": "#E2B340", "o": "#8C5820",
         "r": "#A83636", "R": "#D14E4E", "y": "#F5D476", "d": "#5E4316"},
    ),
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
    "rules": (
        [
            "................",
            "................",
            "....########....",
            "...#RggggggR#...",
            "..#rRRRRRRRR#...",
            "..#r#RRRRRRR#...",
            "..#r#RggRRgR#...",
            "..#r#RRRRRRR#...",
            "..#r#RgggggR#...",
            "..#r#RRRRRRR#...",
            "..#r#PPPPPPP#...",
            "..#r#p#ppp#p#...",
            "...#r#######....",
            "....########....",
            "................",
            "................",
        ],
        {"#": "#140D22", "r": "#662270", "R": "#9B38A8", "P": "#F0F3FC",
         "p": "#B2B6D2", "g": "#8FB8FA"},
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
}

# Right-area 2-column split cards (296px wide = 2 * 144 + 8 gap)
# Row 0 (y=42..108, h=66) & Row 1 (y=116..182, h=66)
PRIMARY_CARDS = [
    {"id": "auction", "title": "LELANG", "sub": "/ah · pasar pemain", "accent": PAL["ice"]},
    {"id": "orders",  "title": "ORDERS", "sub": "/order · pesan item", "accent": PAL["ice"]},
    {"id": "bounty",  "title": "BOUNTY", "sub": "/bounty · buruan", "accent": PAL["orchid"]},
    {"id": "duels",   "title": "DUELS",  "sub": "/duel · arena 1v1", "accent": PAL["orchid"]},
]
# Row 2 (y=190..234, h=44) compact horizontal strips
COMPACT_CARDS = [
    {"id": "shards", "title": "SHARDS", "sub": "/shard shop", "accent": PAL["orchid"]},
    {"id": "rtp",    "title": "RTP",    "sub": "/rtp acak",   "accent": PAL["ice"]},
]
RAIL_ITEMS = [
    ("spawn", "SPAWN"),
    ("team",  "TEAM"),
    ("stats", "STATS"),
    ("rules", "ATURAN"),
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
    """Rounded non-sharp tile with crisp crafted bevel (top 2px light + bottom 4px shadow lip @ 2x)."""
    w, h = size
    base = rounded_rect((w, h), r, lip, outline=rim, border=2, ss=2)
    inner = rounded_rect((w - 4, h - 8), max(2, r - 2), face, ss=2)
    base.alpha_composite(inner, (2, 2))
    # Subtle 2px top highlight inside face (handcrafted GUI sheen, NOT neon glow!)
    hl = Image.new("RGBA", (w - 20, 2), top_hl if not hovered else (200, 222, 255, 95))
    base.alpha_composite(hl, (10, 4))
    return base


def build_panel_bg(w: int = 880, h: int = 496) -> Image.Image:
    """Rounded midnight-indigo main frame with recessed left sidebar rail + etched seam."""
    frame = rounded_rect((w, h), 20, PAL["bg"], outline=PAL["outer_rim"], border=3, ss=2)
    # Subtle top rim inner highlight line (cool indigo stone bevel)
    ImageDraw.Draw(frame).rectangle([28, 3, w - 29, 5], fill=(143, 184, 250, 72))

    # Recessed left sidebar rail (logical x=14..118, y=14..234 -> @2x: 28..236, 28..468)
    rail = rounded_rect((208, 440), 14, PAL["rail_bg"], outline=PAL["rail_rim"], border=2, ss=2)
    frame.alpha_composite(rail, (28, 28))

    # Etched divider inside rail under crest
    ImageDraw.Draw(frame).rectangle([48, 166, 216, 167], fill=PAL["seam"])
    # Tiny dual-brand accent notch centered under crest divider
    ImageDraw.Draw(frame).rectangle([104, 166, 134, 168], fill=PAL["ice"])
    ImageDraw.Draw(frame).rectangle([136, 166, 160, 168], fill=PAL["orchid"])
    # Hairline cleanly centered between ATURAN (bottom 392) and KE HUB (top 408)
    ImageDraw.Draw(frame).rectangle([48, 400, 216, 401], fill=PAL["seam"])

    # Right area title bar etched underline (logical x=130..426, y=35 -> @2x: 260..852, 70)
    ImageDraw.Draw(frame).rectangle([260, 70, 852, 71], fill=PAL["seam"])
    # Echo the real logo wordmark: CELESTIA (ice blue) + ANARCHY (orchid magenta)
    ImageDraw.Draw(frame).rectangle([260, 70, 326, 72], fill=PAL["ice"])
    ImageDraw.Draw(frame).rectangle([328, 70, 360, 72], fill=PAL["orchid"])
    return frame


def build_crest_block() -> Image.Image:
    """208x136 @ 2x (104x68 logical) real Celestia Anarchy logo directly above brand text."""
    import io
    w, h = 208, 136
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))

    with zipfile.ZipFile(ANARCHY_LOGO_ZIP) as z:
        raw_logo = Image.open(io.BytesIO(z.read("assets/minecraft/textures/celestiaanarchy/logo.png"))).convert("RGBA")
    bbox = raw_logo.getbbox()
    if bbox:
        raw_logo = raw_logo.crop(bbox)
    # Fit inside 192x62 maintaining exact aspect ratio
    max_w, max_h = 192, 62
    scale = min(max_w / raw_logo.width, max_h / raw_logo.height)
    nw = max(1, round(raw_logo.width * scale))
    nh = max(1, round(raw_logo.height * scale))
    logo_img = raw_logo.resize((nw, nh), Image.Resampling.LANCZOS)
    im.alpha_composite(logo_img, ((w - nw) // 2, 10 + (max_h - nh) // 2))

    # Crisp dual-brand wordmark directly beneath the real logo
    t1 = "CELESTIA"
    t2 = "ANARCHY"
    w1 = measure_mc_text(t1, scale=2, tracking=1)
    w2 = measure_mc_text(t2, scale=2, tracking=1)
    draw_mc_text(im, (w - w1) // 2, 84, t1, PAL["ice_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(im, (w - w2) // 2, 104, t2, PAL["orchid"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    return im


def build_right_title() -> Image.Image:
    """320x40 @ 2x (160x20 logical) clean understated header for right area."""
    w, h = 320, 40
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    draw_mc_text(im, 0, 6, "MENU ANARCHY", PAL["text"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(im, 0, 26, "PILIH FITUR ATAU AKSES CEPAT", PAL["subtle"], scale=1, tracking=1)
    return im


def build_rail_button(icon_name: str, label: str, hovered: bool = False, danger: bool = False) -> Image.Image:
    """176x48 @ 2x (88x24 logical) tactile left-rail menu item."""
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
    icon = render_pixel_icon(icon_name, scale=2)  # 32x32
    btn.alpha_composite(icon, (12, 6))
    draw_mc_text(btn, 52, 16, label, text_col, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    return btn


def build_primary_card(card: dict, hovered: bool = False) -> Image.Image:
    """288x132 @ 2x (144x66 logical) handcrafted tile with recessed 16x16 pixel-art item socket."""
    w, h = 288, 132
    acc: RGBA = card["accent"]
    face = PAL["tile_hi"] if hovered else PAL["tile"]
    rim = acc if hovered else PAL["tile_rim"]
    btn = tactile_tile((w, h), 12, face, rim, PAL["tile_top"], PAL["tile_lip"], hovered=hovered)

    # Recessed square item socket on left (76x76)
    sock_rim = acc if hovered else PAL["socket_rim"]
    sock = rounded_rect((76, 76), 10, PAL["socket"], outline=sock_rim, border=2, ss=2)
    btn.alpha_composite(sock, (18, 24))
    # Tiny inner corner shadow inside socket for authentic MC slot depth
    ImageDraw.Draw(btn).rectangle([20, 26, 91, 28], fill=(8, 6, 16, 185))

    icon = render_pixel_icon(card["id"], scale=3)  # 48x48 crisp nearest-neighbor!
    btn.alpha_composite(icon, (18 + (76 - 48) // 2, 24 + (76 - 48) // 2))

    # Crisp label + command right beside socket
    title_col = (PAL["ice_hi"] if acc == PAL["ice"] else PAL["orchid_hi"]) if hovered else PAL["text"]
    draw_mc_text(btn, 112, 34, card["title"], title_col,
                 scale=3, shadow=PAL["shadow"], shadow_offset=(0, 3), tracking=1)
    draw_mc_text(btn, 112, 74, card["sub"].upper(), PAL["text"] if hovered else PAL["muted"],
                 scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)

    if hovered:
        d = ImageDraw.Draw(btn)
        d.polygon([(w - 28, h - 32), (w - 20, h - 26), (w - 28, h - 20)], fill=acc)
    # Subtle right-top brand accent notch (ice-blue vs orchid-magenta)
    ImageDraw.Draw(btn).rectangle([w - 26, 12, w - 14, 15], fill=acc)
    return btn


def build_compact_card(card: dict, hovered: bool = False) -> Image.Image:
    """288x88 @ 2x (144x44 logical) slim bottom tile with 56x56 recessed item socket."""
    w, h = 288, 88
    acc: RGBA = card["accent"]
    face = PAL["tile_hi"] if hovered else PAL["tile"]
    rim = acc if hovered else PAL["tile_rim"]
    btn = tactile_tile((w, h), 12, face, rim, PAL["tile_top"], PAL["tile_lip"], hovered=hovered)

    sock_rim = acc if hovered else PAL["socket_rim"]
    sock = rounded_rect((56, 56), 9, PAL["socket"], outline=sock_rim, border=2, ss=2)
    btn.alpha_composite(sock, (16, 13))
    icon = render_pixel_icon(card["id"], scale=2)  # 32x32
    btn.alpha_composite(icon, (16 + (56 - 32) // 2, 13 + (56 - 32) // 2))

    title_col = (PAL["ice_hi"] if acc == PAL["ice"] else PAL["orchid_hi"]) if hovered else PAL["text"]
    draw_mc_text(btn, 88, 22, card["title"], title_col,
                 scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(btn, 88, 48, card["sub"].upper(), PAL["text"] if hovered else PAL["muted"],
                 scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)

    if hovered:
        ImageDraw.Draw(btn).polygon([(w - 26, h - 28), (w - 18, h - 22), (w - 26, h - 16)], fill=acc)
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


def build_all_sprites() -> Dict[str, Image.Image]:
    s: Dict[str, Image.Image] = {}
    s["panel_bg"] = build_panel_bg()
    s["crest"] = build_crest_block()
    s["right_title"] = build_right_title()
    s["btn_close"] = build_close_btn(False)
    s["btn_close_hover"] = build_close_btn(True)
    s["btn_info"] = build_info_btn(False)
    s["btn_info_hover"] = build_info_btn(True)

    for c in PRIMARY_CARDS:
        s[f"card_{c['id']}"] = build_primary_card(c, hovered=False)
        s[f"card_{c['id']}_hover"] = build_primary_card(c, hovered=True)
    for c in COMPACT_CARDS:
        s[f"card_{c['id']}"] = build_compact_card(c, hovered=False)
        s[f"card_{c['id']}_hover"] = build_compact_card(c, hovered=True)

    for rid, lbl in RAIL_ITEMS:
        s[f"rail_{rid}"] = build_rail_button(rid, lbl, hovered=False)
        s[f"rail_{rid}_hover"] = build_rail_button(rid, lbl, hovered=True)
    s["rail_hub"] = build_rail_button("hub", "KE HUB", hovered=False, danger=True)
    s["rail_hub_hover"] = build_rail_button("hub", "KE HUB", hovered=True, danger=True)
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

    if not ANARCHY_LOGO_ZIP.exists():
        raise FileNotFoundError(f"Missing required base logo pack: {ANARCHY_LOGO_ZIP}")
    with zipfile.ZipFile(ANARCHY_LOGO_ZIP) as z:
        z.extractall(java_root)

    j_font = java_root / "assets" / "celestiaanarchy" / "font"
    j_tex = java_root / "assets" / "celestiaanarchy" / "textures" / "font" / "canvas"
    j_tex.mkdir(parents=True, exist_ok=True)

    # Space font U+EB00..EB1A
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

    # U+EA00: Full rounded basalt window frame + recessed left rail (230x135 -> logical 460x270, ascent=12, height=270)
    fw, fh = 230, 135
    frame_full = Image.new("RGBA", (880, 496), (0, 0, 0, 0))
    frame_full.alpha_composite(sprites["panel_bg"], (0, 0))
    # Place inside 460x270 logical cavity (10px horizontal, 11px vertical border padding @ 1x -> 220x124)
    padded = Image.new("RGBA", (920, 540), (0, 0, 0, 0))
    padded.alpha_composite(frame_full, (20, 22))
    frame_glyph = padded.resize((fw, fh), Image.Resampling.LANCZOS)
    used_cps.add(0xEA00)
    frame_glyph.save(j_tex / "panel_frame_460x270.png", optimize=True)
    providers.append({
        "type": "bitmap",
        "file": "celestiaanarchy:font/canvas/panel_frame_460x270.png",
        "ascent": 9,
        "height": 270,
        "chars": [chr(0xEA00)],
    })

    # Left-rail crest (logical 104x68 at x=14, y=14)
    add_glyph(0xEA01, "crest", sprites["crest"], 68, 14)

    # Right header title (logical 160x20 at x=130, y=14)
    add_tiled(0xEA02, "right_title", sprites["right_title"], 2, 1, 20, 14)

    # Header buttons: [INFO] (44x19 at x=358, y=14), [x] (19x19 at x=407, y=14)
    add_glyph(0xEA10, "btn_info", sprites["btn_info"], 19, 14)
    add_glyph(0xEA11, "btn_close", sprites["btn_close"], 19, 14)

    # Left-rail navigation buttons (88x24 logical at x=22):
    #   SPAWN y=88, TEAM y=116, STATS y=144, ATURAN y=172, KE HUB y=204
    for i, (rid, _lbl) in enumerate(RAIL_ITEMS):
        add_glyph(0xEA20 + i, f"rail_{rid}", sprites[f"rail_{rid}"], 24, 88 + i * 28)
    add_glyph(0xEA24, "rail_hub", sprites["rail_hub"], 24, 204)

    # Right primary 2x2 cards (144x66 logical -> 2x1 tiles of 72x66 = 144x132px!)
    # Row 0: y=42; Row 1: y=116
    for i, c in enumerate(PRIMARY_CARDS):
        y_top = 42 if i < 2 else 116
        add_tiled(0xEA30 + i * 2, f"card_{c['id']}", sprites[f"card_{c['id']}"], 2, 1, 66, y_top)

    # Right compact bottom strips (144x44 logical -> 2x1 tiles of 72x44 = 144x88px!) at y=190
    for i, c in enumerate(COMPACT_CARDS):
        add_tiled(0xEA40 + i * 2, f"card_{c['id']}", sprites[f"card_{c['id']}"], 2, 1, 44, 190)

    # Invisible hitbox glyphs (height 9, ascent 7)
    for cp, hw in ((0xEA60, 144), (0xEA61, 88), (0xEA62, 44), (0xEA63, 19)):
        add_glyph(cp, f"hit_{hw}", make_hit_rect(hw, 9), 9, 0, pin=False)

    write_json(j_font / "canvas.json", {"providers": providers})

    mcmeta_path = java_root / "pack.mcmeta"
    mcmeta = json.loads(mcmeta_path.read_text(encoding="utf-8"))
    mcmeta["pack"]["description"] = "Celestia Anarchy UI v1.2 + SULTAN-FINAL Ranks & Logo"
    write_json(mcmeta_path, mcmeta)

    out_zip = DELIV_DIR / JAVA_PACK_NAME
    write_deterministic_zip(java_root, out_zip)
    DIST_DIR.mkdir(parents=True, exist_ok=True)
    shutil.copy2(out_zip, DIST_DIR / JAVA_PACK_NAME)
    return out_zip


def _build_anarchy_bedrock_screens() -> dict:
    """
    Distinct Asymmetric Left-Rail + Split Board Bedrock JSON UI (§c§a§u§m & §c§a§u§i).
    Button indices for §c§a§u§m:
      0..3 : auction, orders, bounty, duels (primary 2x2)
      4..5 : shards, rtp (compact row)
      6..9 : spawn, team, stats, rules (left rail)
      10   : KE HUB (left rail bottom)
    """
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

    return {
        "celestiaanarchy_close_button": close_btn(),
        "celestiaanarchy_menu_screen": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": [
                {"binding_name": "#title_text"},
                {"binding_type": "view", "source_property_name": f"(not ((#title_text - '{TAG_MAIN}') = #title_text))", "target_property_name": "#visible"},
            ],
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
                            # Left Sidebar Rail (x=14..118, y=14..234)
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
                                        {"r_stats": {"type": "panel", "size": ["100%", 24], "controls": [btn_ctrl(8, "rail_stats", 88, 24)]}},
                                        gy(4),
                                        {"r_rules": {"type": "panel", "size": ["100%", 24], "controls": [btn_ctrl(9, "rail_rules", 88, 24)]}},
                                        gy(10),
                                        {"r_hub": {"type": "panel", "size": ["100%", 24], "controls": [btn_ctrl(10, "rail_hub", 88, 24)]}},
                                    ],
                                }
                            },
                            # Right Main Split Area (x=130..426, y=14..234)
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
                                                    {"title_img": {"type": "image", "texture": "textures/ui/celestiaanarchy/right_title", "size": [160, 20], "anchor_from": "left_middle", "anchor_to": "left_middle"}},
                                                    {"close_btn@server_form.celestiaanarchy_close_button": {"anchor_from": "right_middle", "anchor_to": "right_middle"}},
                                                ],
                                            }
                                        },
                                        gy(8),
                                        {
                                            "row0": {
                                                "type": "stack_panel",
                                                "orientation": "horizontal",
                                                "size": [296, 66],
                                                "controls": [
                                                    btn_ctrl(0, "card_auction", 144, 66),
                                                    gx(8),
                                                    btn_ctrl(1, "card_orders", 144, 66),
                                                ],
                                            }
                                        },
                                        gy(8),
                                        {
                                            "row1": {
                                                "type": "stack_panel",
                                                "orientation": "horizontal",
                                                "size": [296, 66],
                                                "controls": [
                                                    btn_ctrl(2, "card_bounty", 144, 66),
                                                    gx(8),
                                                    btn_ctrl(3, "card_duels", 144, 66),
                                                ],
                                            }
                                        },
                                        gy(8),
                                        {
                                            "row2": {
                                                "type": "stack_panel",
                                                "orientation": "horizontal",
                                                "size": [296, 44],
                                                "controls": [
                                                    btn_ctrl(4, "card_shards", 144, 44),
                                                    gx(8),
                                                    btn_ctrl(5, "card_rtp", 144, 44),
                                                ],
                                            }
                                        },
                                    ],
                                }
                            },
                        ],
                    }
                },
            ],
        },
        "celestiaanarchy_info_screen": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": [
                {"binding_name": "#title_text"},
                {"binding_type": "view", "source_property_name": f"(not ((#title_text - '{TAG_INFO}') = #title_text))", "target_property_name": "#visible"},
            ],
            "controls": [
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.72, "size": ["100%", "100%"], "layer": 1}},
                {
                    "sub_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiaanarchy/panel_bg",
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


def build_merged_bedrock_v18(sprites: Dict[str, Image.Image]) -> Path:
    b_root = ASSETS_OUT / "bedrock-rp"
    if b_root.exists():
        shutil.rmtree(b_root)
    b_root.mkdir(parents=True, exist_ok=True)

    if not HUB_BEDROCK_V16.exists():
        raise FileNotFoundError(f"Missing v16 Bedrock RP: {HUB_BEDROCK_V16}")
    with zipfile.ZipFile(HUB_BEDROCK_V16) as z:
        z.extractall(b_root)

    tex_dir = b_root / "textures" / "ui" / "celestiaanarchy"
    tex_dir.mkdir(parents=True, exist_ok=True)
    for key, im in sprites.items():
        im.save(tex_dir / f"{key}.png", optimize=True)
    write_json(tex_dir / "panel_bg.json", {"nineslice_size": 16, "base_size": [880, 496]})

    sf_path = b_root / "ui" / "server_form.json"
    sf = json.loads(sf_path.read_text(encoding="utf-8"))

    lf_bind = sf["long_form"]["modifications"][0]["value"][1]
    expr = lf_bind["source_property_name"]
    for t in (TAG_MAIN, TAG_INFO):
        assert t not in expr, f"Tag {t} already in long_form!"
        expr = expr.replace("(#title_text - ", f"(#title_text - '{t}' - ", 1)
    lf_bind["source_property_name"] = expr

    router_ctrls = sf["celestiahub_long_form_router"]["controls"]
    router_ctrls.append({"anarchy_menu_screen@server_form.celestiaanarchy_menu_screen": {}})
    router_ctrls.append({"anarchy_info_screen@server_form.celestiaanarchy_info_screen": {}})

    sf.update(_build_anarchy_bedrock_screens())
    write_json(sf_path, sf)

    man_path = b_root / "manifest.json"
    man = json.loads(man_path.read_text(encoding="utf-8"))
    man["header"]["name"] = "Celestia Nation Hub ALL v19"
    man["header"]["description"] = "Celestia Anarchy /menu v1.2 (Brand-Matched Indigo) + Dynamic Badges + SULTAN-FINAL"
    man["header"]["version"] = [1, 0, 23]
    man["modules"][0]["version"] = [1, 0, 23]
    write_json(man_path, man)

    out_mcpack = DELIV_DIR / BEDROCK_PACK_NAME
    write_deterministic_zip(b_root, out_mcpack)
    shutil.copy2(out_mcpack, DIST_DIR / BEDROCK_PACK_NAME)
    return out_mcpack


def build_preview(sprites: Dict[str, Image.Image]) -> Path:
    pw, ph = 960, 1140
    canvas = Image.new("RGBA", (pw, ph), (9, 7, 17, 255))

    def draw_instance(ox: int, oy: int, hover_card: str | None, hover_rail: str | None, show_info: bool) -> None:
        canvas.alpha_composite(sprites["panel_bg"], (ox, oy))
        # Left rail
        canvas.alpha_composite(sprites["crest"], (ox + 28, oy + 28))
        for i, (rid, _lbl) in enumerate(RAIL_ITEMS):
            key = f"rail_{rid}_hover" if hover_rail == rid else f"rail_{rid}"
            canvas.alpha_composite(sprites[key], (ox + 44, oy + 176 + i * 56))
        hkey = "rail_hub_hover" if hover_rail == "hub" else "rail_hub"
        canvas.alpha_composite(sprites[hkey], (ox + 44, oy + 408))

        # Right area
        canvas.alpha_composite(sprites["right_title"], (ox + 260, oy + 28))
        if show_info:
            canvas.alpha_composite(sprites["btn_info"], (ox + 716, oy + 28))
        canvas.alpha_composite(sprites["btn_close"], (ox + 814, oy + 28))

        for i, c in enumerate(PRIMARY_CARDS):
            col, row = i % 2, i // 2
            tx = ox + 260 + col * (288 + 16)
            ty = oy + 84 + row * (132 + 16)
            key = f"card_{c['id']}_hover" if hover_card == c["id"] else f"card_{c['id']}"
            canvas.alpha_composite(sprites[key], (tx, ty))

        for i, c in enumerate(COMPACT_CARDS):
            tx = ox + 260 + i * (288 + 16)
            ty = oy + 380
            key = f"card_{c['id']}_hover" if hover_card == c["id"] else f"card_{c['id']}"
            canvas.alpha_composite(sprites[key], (tx, ty))

    draw_mc_text(canvas, 40, 26, "CELESTIA ANARCHY /MENU V1.2  ·  JAVA 1.21.11  (BRAND-MATCHED)",
                 PAL["ice_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2))
    draw_instance(40, 56, hover_card=None, hover_rail=None, show_info=True)

    draw_mc_text(canvas, 40, 586, "BEDROCK EDITION (V19 MERGED)  ·  HOVER BOUNTY + SPAWN",
                 PAL["orchid_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2))
    draw_instance(40, 616, hover_card="bounty", hover_rail="spawn", show_info=False)

    PREVIEW_OUT.parent.mkdir(parents=True, exist_ok=True)
    canvas.save(PREVIEW_OUT, optimize=True)
    return PREVIEW_OUT


def main() -> None:
    sprites = build_all_sprites()
    java_zip = build_java_rp(sprites)
    bedrock_mcpack = build_merged_bedrock_v18(sprites)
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
