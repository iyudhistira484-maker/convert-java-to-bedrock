#!/usr/bin/env python3
"""
Deterministic asset, resource-pack, and visual preview builder for
CelestiaAnarchyUI v1.0.0 — Dark Obsidian / Molten Gold / Crimson /menu GUI.

Codepoint isolation (ZERO collision with Hub v13 or SULTAN-FINAL):
  - U+E730..E77B : Preserved verbatim from CelestiaAnarchy-Logo-SULTAN-FINAL-ONLY-Java-RP.zip
  - U+E800..E91A : Reserved for CelestiaHubUI (celestiahub:canvas & celestiahub:space)
  - U+EA00..EAFF : celestiaanarchy:canvas (this pack)
  - U+EB00..EB1A : celestiaanarchy:space  (negative/positive spacing)

Bedrock ui/server_form.json title tag isolation (ZERO collision with Hub v16 / Earth):
  - §c§a§u§m : Celestia Anarchy main /menu form
  - §c§a§u§i : Celestia Anarchy info/rules/stats form
"""

from __future__ import annotations

import hashlib
import json
import math
import shutil
import sys
import zipfile
from pathlib import Path
from typing import Dict, List, Tuple

from PIL import Image, ImageDraw, ImageFilter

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

JAVA_PACK_NAME = "CelestiaAnarchyUI-Java-RP-v1.0.0.zip"
BEDROCK_PACK_NAME = "CelestiaNation-Hub-ALL-v17-ANARCHY-UI-Bedrock-RP.mcpack"

TAG_MAIN = "§c§a§u§m"
TAG_INFO = "§c§a§u§i"

RGBA = Tuple[int, int, int, int]

PAL = {
    "bg":        (14, 11, 18, 255),     # #0E0B12 obsidian charcoal
    "bg_deep":   (9, 7, 13, 255),       # #09070D
    "card":      (23, 19, 30, 255),     # #17131E
    "card_hi":   (31, 25, 40, 255),     # #1F1928
    "rim":       (58, 43, 62, 255),     # #3A2B3E muted obsidian rim
    "rim_gold":  (245, 197, 66, 255),   # #F5C542
    "gold":      (245, 197, 66, 255),   # #F5C542
    "gold_hi":   (255, 228, 122, 255),  # #FFE47A
    "orange":    (249, 115, 22, 255),   # #F97316
    "crimson":   (239, 68, 68, 255),    # #EF4444
    "emerald":   (34, 197, 94, 255),    # #22C55E
    "violet":    (167, 139, 250, 255),  # #A78BFA
    "cyan":      (56, 189, 248, 255),   # #38BDF8
    "text":      (246, 244, 250, 255),  # #F6F4FA
    "muted":     (176, 168, 190, 255),  # #B0A8BE
    "subtle":    (120, 110, 138, 255),  # #786E8A
    "shadow":    (6, 4, 9, 210),
}

CARDS: List[dict] = [
    {"id": "auction", "title": "LELANG", "sub": "/AH  ·  PASAR", "tag": "ECONOMY", "accent": PAL["gold"]},
    {"id": "orders",  "title": "ORDERS", "sub": "/ORDER  ·  PESAN", "tag": "REQUEST", "accent": PAL["emerald"]},
    {"id": "bounty",  "title": "BOUNTY", "sub": "/BOUNTY  ·  BURU", "tag": "TARGET",  "accent": PAL["crimson"]},
    {"id": "duels",   "title": "DUELS",  "sub": "/DUEL  ·  ARENA", "tag": "1V1 PVP", "accent": PAL["orange"]},
    {"id": "shards",  "title": "SHARDS", "sub": "/SHARD SHOP", "tag": "PREMIUM", "accent": PAL["violet"]},
    {"id": "rtp",     "title": "RTP",    "sub": "/RTP  ·  ACAK", "tag": "EXPLORE", "accent": PAL["cyan"]},
]

# Fixed 440x248 logical canvas (@ 2x = 880x496 master)
# Card layout: 3x2 grid of 130x78 logical (260x156 @ 2x), 7px gap (14px @ 2x) -> 18..422 EXACT!
# Utility row: 4 pills of 95x24 logical (190x48 @ 2x), 8px gap (16px @ 2x) -> 18..422 EXACT!
UTILITY_PILLS = [
    ("spawn", "SPAWN", PAL["gold"]),
    ("team",  "TEAM",  PAL["cyan"]),
    ("stats", "STATS", PAL["violet"]),
    ("rules", "ATURAN", PAL["crimson"]),
]


def _rgba(rgb: RGBA, a: int) -> RGBA:
    return (rgb[0], rgb[1], rgb[2], a)


def _rounded_box(size: Tuple[int, int], radius: int, fill: RGBA, outline: RGBA | None = None,
                 outline_w: int = 2, ss: int = 2) -> Image.Image:
    w, h = size
    hi = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(hi)
    if outline and outline_w > 0:
        d.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1], radius=radius * ss, fill=outline)
        d.rounded_rectangle([outline_w * ss, outline_w * ss, w * ss - 1 - outline_w * ss, h * ss - 1 - outline_w * ss],
                            radius=max(1, (radius - outline_w) * ss), fill=fill)
    else:
        d.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1], radius=radius * ss, fill=fill)
    return hi.resize((w, h), Image.Resampling.LANCZOS)


def _clip_to_rounded(img: Image.Image, radius: int, inset: int = 2) -> Image.Image:
    w, h = img.size
    mask = Image.new("L", (w * 2, h * 2), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        [inset * 2, inset * 2, w * 2 - 1 - inset * 2, h * 2 - 1 - inset * 2],
        radius=max(1, (radius - inset) * 2), fill=255
    )
    mask = mask.resize((w, h), Image.Resampling.LANCZOS)
    out = img.copy()
    out.putalpha(Image.composite(out.getchannel("A"), Image.new("L", (w, h), 0), mask))
    return out


def _draw_gradient_vertical(w: int, h: int, top: RGBA, bot: RGBA) -> Image.Image:
    im = Image.new("RGBA", (w, h))
    px = im.load()
    for y in range(h):
        t = y / max(1, h - 1)
        c = (
            int(top[0] + (bot[0] - top[0]) * t),
            int(top[1] + (bot[1] - top[1]) * t),
            int(top[2] + (bot[2] - top[2]) * t),
            int(top[3] + (bot[3] - top[3]) * t),
        )
        for x in range(w):
            px[x, y] = c
    return im


def _draw_card_icon(icon_id: str, accent: RGBA, size: int = 72) -> Image.Image:
    """Bold, clean pixel-crisp Minecraft-inspired emblem drawn at 2x then downsampled cleanly."""
    ss = 2
    s = size * ss
    im = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    hi = (min(255, accent[0] + 55), min(255, accent[1] + 55), min(255, accent[2] + 55), 255)
    dk = (max(0, accent[0] - 80), max(0, accent[1] - 80), max(0, accent[2] - 80), 255)
    white = (250, 248, 255, 255)

    cx, cy = s // 2, s // 2
    if icon_id == "auction":
        # Golden gavel / hammer angled cleanly
        d.line([(cx - 32, cy + 32), (cx + 12, cy - 12)], fill=dk, width=18)
        d.line([(cx - 30, cy + 30), (cx + 12, cy - 12)], fill=accent, width=12)
        d.polygon([(cx - 8, cy - 42), (cx + 42, cy + 8), (cx + 22, cy + 28), (cx - 28, cy - 22)], fill=hi, outline=dk)
        d.polygon([(cx + 4, cy - 30), (cx + 30, cy - 4), (cx + 16, cy + 10), (cx - 10, cy - 16)], fill=accent)
        d.rounded_rectangle([cx - 44, cy + 26, cx + 8, cy + 42], radius=6, fill=accent, outline=dk, width=3)
    elif icon_id == "orders":
        # Emerald supply crate + upward arrow
        d.rounded_rectangle([cx - 38, cy - 26, cx + 38, cy + 38], radius=10, fill=dk)
        d.rounded_rectangle([cx - 32, cy - 20, cx + 32, cy + 32], radius=8, fill=accent)
        d.rectangle([cx - 32, cy - 20, cx + 32, cy - 4], fill=hi)
        d.rectangle([cx - 8, cy - 20, cx + 8, cy + 32], fill=dk)
        d.polygon([(cx, cy - 48), (cx + 20, cy - 24), (cx + 8, cy - 24), (cx + 8, cy + 8),
                   (cx - 8, cy + 8), (cx - 8, cy - 24), (cx - 20, cy - 24)], fill=white)
    elif icon_id == "bounty":
        # Crimson target crosshair + center skull gem
        d.ellipse([cx - 42, cy - 42, cx + 42, cy + 42], outline=accent, width=10)
        d.ellipse([cx - 22, cy - 22, cx + 22, cy + 22], outline=hi, width=6)
        d.line([(cx, cy - 54), (cx, cy - 26)], fill=white, width=8)
        d.line([(cx, cy + 26), (cx, cy + 54)], fill=white, width=8)
        d.line([(cx - 54, cy), (cx - 26, cy)], fill=white, width=8)
        d.line([(cx + 26, cy), (cx + 54, cy)], fill=white, width=8)
        d.ellipse([cx - 10, cy - 10, cx + 10, cy + 10], fill=accent)
    elif icon_id == "duels":
        # Crossed molten swords
        for sign in (-1, 1):
            d.line([(cx - sign * 38, cy + 38), (cx + sign * 38, cy - 38)], fill=dk, width=20)
            d.line([(cx - sign * 36, cy + 36), (cx + sign * 36, cy - 36)], fill=hi if sign == 1 else accent, width=12)
            # Blade tip
            d.polygon([(cx + sign * 44, cy - 44), (cx + sign * 24, cy - 38), (cx + sign * 38, cy - 24)], fill=white)
            # Guard
            d.line([(cx - sign * 32, cy + 4), (cx - sign * 4, cy + 32)], fill=PAL["gold"], width=12)
            # Pommel
            d.ellipse([cx - sign * 44 - 8, cy + 44 - 8, cx - sign * 44 + 8, cy + 44 + 8], fill=PAL["gold_hi"])
    elif icon_id == "shards":
        # Faceted glowing amethyst crystal shard
        pts = [(cx, cy - 50), (cx + 32, cy - 12), (cx + 22, cy + 36), (cx, cy + 50),
               (cx - 22, cy + 36), (cx - 32, cy - 12)]
        d.polygon(pts, fill=accent, outline=dk)
        d.polygon([(cx, cy - 50), (cx + 32, cy - 12), (cx, cy + 10), (cx - 10, cy - 16)], fill=hi)
        d.polygon([(cx, cy - 50), (cx - 32, cy - 12), (cx - 10, cy - 16)], fill=white)
        d.polygon([(cx, cy + 10), (cx + 22, cy + 36), (cx, cy + 50)], fill=dk)
        d.ellipse([cx + 18, cy - 38, cx + 30, cy - 26], fill=white)
    elif icon_id == "rtp":
        # Electric cyan rift portal diamond + rings
        d.ellipse([cx - 44, cy - 44, cx + 44, cy + 44], outline=_rgba(accent, 140), width=6)
        pts = [(cx, cy - 46), (cx + 34, cy), (cx, cy + 46), (cx - 34, cy)]
        d.polygon(pts, fill=dk, outline=accent)
        pts_in = [(cx, cy - 32), (cx + 22, cy), (cx, cy + 32), (cx - 22, cy)]
        d.polygon(pts_in, fill=accent)
        pts_core = [(cx, cy - 16), (cx + 10, cy), (cx, cy + 16), (cx - 10, cy)]
        d.polygon(pts_core, fill=white)

    return im.resize((size, size), Image.Resampling.LANCZOS)


def build_panel_bg() -> Image.Image:
    """880x496 master obsidian rounded window frame with molten gold + crimson rim accents."""
    w, h = 880, 496
    frame = _rounded_box((w, h), 28, PAL["bg"], outline=PAL["rim"], outline_w=3, ss=2)

    # Ambient top-left molten gold + bottom-right crimson glow clipped inside
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse([-120, -140, 440, 220], fill=(245, 197, 66, 36))
    gd.ellipse([540, 300, 1040, 620], fill=(239, 68, 68, 30))
    gd.ellipse([260, -80, 680, 150], fill=(249, 115, 22, 16))
    glow = glow.filter(ImageFilter.GaussianBlur(56))
    frame.alpha_composite(_clip_to_rounded(glow, 28, inset=3))

    # Subtle diagonal micro-grid lines inside background
    grid = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    g2 = ImageDraw.Draw(grid)
    for gx in range(0, w, 40):
        g2.line([(gx, 0), (gx, h)], fill=(255, 255, 255, 6), width=1)
    for gy in range(0, h, 40):
        g2.line([(0, gy), (w, gy)], fill=(255, 255, 255, 6), width=1)
    frame.alpha_composite(_clip_to_rounded(grid, 28, inset=3))

    # Top molten hairline divider below header (y=72 -> logical y=29)
    div = Image.new("RGBA", (w - 72, 2), (0, 0, 0, 0))
    dd = ImageDraw.Draw(div)
    for x in range(div.width):
        t = x / max(1, div.width - 1)
        r = int(PAL["gold"][0] * (1 - t) + PAL["crimson"][0] * t)
        g = int(PAL["gold"][1] * (1 - t) + PAL["crimson"][1] * t)
        b = int(PAL["gold"][2] * (1 - t) + PAL["crimson"][2] * t)
        a = int(170 * math.sin(math.pi * t))
        dd.line([(x, 0), (x, 1)], fill=(r, g, b, max(25, a)))
    frame.alpha_composite(div, (36, 68))
    return frame


def build_wordmark() -> Image.Image:
    """300x36 @ 2x (150x18 logical) molten-gold CELESTIA ANARCHY header wordmark with flame icon."""
    w, h = 300, 36
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    # Flame badge on left (28x28)
    badge = _rounded_box((32, 32), 8, (42, 22, 16, 255), outline=PAL["gold"], outline_w=2, ss=2)
    bd = ImageDraw.Draw(badge)
    bd.polygon([(16, 5), (24, 17), (21, 26), (11, 26), (8, 17)], fill=PAL["orange"])
    bd.polygon([(16, 11), (20, 20), (16, 25), (12, 20)], fill=PAL["gold_hi"])
    im.alpha_composite(badge, (0, 2))
    draw_mc_text(im, 42, 11, "CELESTIA", PAL["gold_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    cw = measure_mc_text("CELESTIA", scale=2, tracking=1)
    draw_mc_text(im, 42 + cw + 12, 11, "ANARCHY", PAL["crimson"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    return im


def build_pill(w_log: int, h_log: int, label: str, accent: RGBA, hovered: bool = False,
               outline_bright: bool = False) -> Image.Image:
    """2x crisp pill button sprite."""
    w, h = w_log * 2, h_log * 2
    fill_a = (46, 36, 56, 255) if hovered else (28, 22, 36, 255)
    rim = accent if (hovered or outline_bright) else (68, 54, 78, 255)
    im = _rounded_box((w, h), 10, fill_a, outline=rim, outline_w=2, ss=2)

    # Subtle bottom accent bar
    bar = Image.new("RGBA", (w - 20, 4), _rgba(accent, 230 if hovered else 155))
    im.alpha_composite(bar, (10, h - 6))

    # Crisp glow strip on top
    top_hl = Image.new("RGBA", (w - 16, 2), (255, 255, 255, 36 if hovered else 20))
    im.alpha_composite(top_hl, (8, 3))

    scale = 2
    tw = measure_mc_text(label, scale=scale, tracking=1)
    th = 7 * scale
    tx = (w - tw) // 2
    ty = (h - th) // 2 - 1
    draw_mc_text(im, tx, ty, label, PAL["text"] if not outline_bright else PAL["gold_hi"],
                 scale=scale, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    return im


def build_close_btn(hovered: bool = False) -> Image.Image:
    w = h = 38
    fill = (120, 30, 36, 255) if hovered else (36, 24, 34, 255)
    rim = PAL["crimson"] if hovered else (82, 54, 68, 255)
    im = _rounded_box((w, h), 10, fill, outline=rim, outline_w=2, ss=2)
    d = ImageDraw.Draw(im)
    col = (255, 255, 255, 255) if hovered else (235, 165, 175, 255)
    d.line([(12, 12), (26, 26)], fill=col, width=4)
    d.line([(26, 12), (12, 26)], fill=col, width=4)
    return im


def build_card(card: dict, hovered: bool = False) -> Image.Image:
    """260x156 @ 2x (130x78 logical) obsidian Anarchy card with glowing corner aura + crisp icon."""
    w, h = 260, 156
    acc: RGBA = card["accent"]
    bg_top = (36, 28, 48, 255) if hovered else (26, 21, 35, 255)
    bg_bot = (20, 15, 26, 255) if hovered else (16, 12, 22, 255)
    rim = acc if hovered else (74, 58, 86, 255)

    base = _rounded_box((w, h), 16, bg_top, outline=rim, outline_w=3 if hovered else 2, ss=2)
    grad = _clip_to_rounded(_draw_gradient_vertical(w, h, bg_top, bg_bot), 16, inset=3)
    base.alpha_composite(grad)

    # Accent radial glow behind right-side icon
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ImageDraw.Draw(glow).ellipse([w - 148, -16, w + 32, h + 12], fill=_rgba(acc, 68 if hovered else 42))
    glow = glow.filter(ImageFilter.GaussianBlur(24))
    base.alpha_composite(_clip_to_rounded(glow, 16, inset=3))

    # Crisp left vertical accent stripe
    stripe = Image.new("RGBA", (6, h - 28), _rgba(acc, 240 if hovered else 190))
    base.alpha_composite(stripe, (4, 14))

    # Top-left micro-tag pill
    tag = card["tag"]
    tw = measure_mc_text(tag, scale=1, tracking=1) + 14
    tp = _rounded_box((tw, 17), 5, _rgba(acc, 55), outline=_rgba(acc, 160), outline_w=1, ss=2)
    draw_mc_text(tp, 7, 5, tag, (min(255, acc[0] + 60), min(255, acc[1] + 60), min(255, acc[2] + 60), 255), scale=1, tracking=1)
    base.alpha_composite(tp, (22, 20))

    # Icon emblem on right side (82x82 @ 2x)
    icon = _draw_card_icon(card["id"], acc, size=82)
    base.alpha_composite(icon, (w - 94, (h - 82) // 2 + 2))

    # Title (scale=3 -> 21px tall @ 2x, ultra crisp!)
    draw_mc_text(base, 22, 54, card["title"], PAL["text"], scale=3,
                 shadow=PAL["shadow"], shadow_offset=(0, 3), tracking=1)
    # Subtitle
    draw_mc_text(base, 22, 96, card["sub"], PAL["muted"], scale=1,
                 shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)

    # Bottom mini action CTA label (+ crisp hand-drawn triangle on hover — avoids missing ▶ glyph)
    cta = "BUKA" if hovered else "KLIK BUKA"
    draw_mc_text(base, 22, 122, cta, acc if hovered else PAL["subtle"], scale=1, tracking=1)
    if hovered:
        tx = 22 + measure_mc_text(cta, scale=1, tracking=1) + 6
        ImageDraw.Draw(base).polygon([(tx, 122), (tx + 6, 125), (tx, 129)], fill=acc)
    return base


def build_hint_bar(text: str) -> Image.Image:
    w, h = 808, 22
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    tw = measure_mc_text(text, scale=1, tracking=1)
    draw_mc_text(im, (w - tw) // 2, 7, text, PAL["subtle"], scale=1, tracking=1)
    return im


def build_bedrock_header_banner() -> Image.Image:
    """808x72 @ 2x sleek dark Anarchy header strip for Bedrock menu form."""
    w, h = 808, 72
    im = _rounded_box((w, h), 14, (24, 18, 32, 255), outline=PAL["gold"], outline_w=2, ss=2)
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ImageDraw.Draw(glow).ellipse([-60, -60, 320, 130], fill=(245, 197, 66, 48))
    ImageDraw.Draw(glow).ellipse([560, -30, 880, 130], fill=(239, 68, 68, 42))
    glow = glow.filter(ImageFilter.GaussianBlur(24))
    im.alpha_composite(_clip_to_rounded(glow, 14, inset=2))
    wm = build_wordmark()
    im.alpha_composite(wm, (24, (h - wm.height) // 2))
    sub = "MENU CEPAT ANARCHY"
    sw = measure_mc_text(sub, scale=2, tracking=1)
    draw_mc_text(im, w - sw - 26, 29, sub, PAL["muted"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    return im


def build_all_sprites() -> Dict[str, Image.Image]:
    s: Dict[str, Image.Image] = {}
    s["panel_bg"] = build_panel_bg()
    s["wordmark"] = build_wordmark()
    s["btn_info"] = build_pill(46, 19, "INFO", PAL["violet"])
    s["btn_info_hover"] = build_pill(46, 19, "INFO", PAL["violet"], hovered=True)
    s["btn_hub"] = build_pill(54, 19, "KE HUB", PAL["gold"], outline_bright=True)
    s["btn_hub_hover"] = build_pill(54, 19, "KE HUB", PAL["gold"], hovered=True, outline_bright=True)
    s["btn_close"] = build_close_btn(False)
    s["btn_close_hover"] = build_close_btn(True)

    for c in CARDS:
        s[f"card_{c['id']}"] = build_card(c, hovered=False)
        s[f"card_{c['id']}_hover"] = build_card(c, hovered=True)

    for pid, label, acc in UTILITY_PILLS:
        s[f"pill_{pid}"] = build_pill(95, 24, label, acc)
        s[f"pill_{pid}_hover"] = build_pill(95, 24, label, acc, hovered=True)

    s["hint_java"] = build_hint_bar("ESC TUTUP  ·  /MENU  ·  TANPA ITEM HOTBAR  ·  CELESTIA ANARCHY")
    s["hint_bedrock"] = build_hint_bar("TAP FITUR DI ATAS  ·  /MENU  ·  CELESTIA ANARCHY")
    s["bedrock_header"] = build_bedrock_header_banner()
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

    # 1. Preserve SULTAN-FINAL logo + 12 ranks verbatim (default.json + textures + pack.mcmeta + pack.png)
    if ANARCHY_LOGO_ZIP.exists():
        with zipfile.ZipFile(ANARCHY_LOGO_ZIP) as z:
            z.extractall(java_root)
    else:
        raise FileNotFoundError(f"Missing required base logo pack: {ANARCHY_LOGO_ZIP}")

    # 2. Isolated celestiaanarchy:space font (U+EB00..EB0A = +1..+1024, U+EB10..EB1A = -1..-1024)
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
        assert 0xEA00 <= cp <= 0xEAFF, f"cp out of isolated range: {hex(cp)}"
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

    # U+EA00: Single-glyph rounded obsidian frame (230x135 PNG -> logical 460x270, height=270, ascent=12)
    fw, fh, fr, fss = 230, 135, 7, 4
    fhi = Image.new("RGBA", (fw * fss, fh * fss), (0, 0, 0, 0))
    fd = ImageDraw.Draw(fhi)
    fd.rounded_rectangle([0, 0, fw * fss - 1, fh * fss - 1], radius=fr * fss, fill=PAL["rim"])
    fd.rounded_rectangle([fss, fss, fw * fss - 1 - fss, fh * fss - 1 - fss],
                         radius=(fr - 1) * fss, fill=PAL["bg"])
    frame = fhi.resize((fw, fh), Image.Resampling.LANCZOS)
    fglow = Image.new("RGBA", (fw, fh), (0, 0, 0, 0))
    ImageDraw.Draw(fglow).ellipse([-36, -50, 130, 48], fill=(245, 197, 66, 22))
    ImageDraw.Draw(fglow).ellipse([130, 80, 265, 165], fill=(239, 68, 68, 20))
    fglow = fglow.filter(ImageFilter.GaussianBlur(14))
    mask_hi = Image.new("L", (fw * fss, fh * fss), 0)
    ImageDraw.Draw(mask_hi).rounded_rectangle(
        [fss, fss, fw * fss - 1 - fss, fh * fss - 1 - fss], radius=(fr - 1) * fss, fill=255)
    mask = mask_hi.resize((fw, fh), Image.Resampling.LANCZOS)
    fglow.putalpha(Image.composite(fglow.getchannel("A"), Image.new("L", (fw, fh), 0), mask))
    frame.alpha_composite(fglow)
    # Molten header hairline (logical y=29 -> ~y=14 on 135px half-scale frame)
    div = Image.new("RGBA", (fw - 20, 1), (0, 0, 0, 0))
    dd = ImageDraw.Draw(div)
    for x in range(div.width):
        t = x / max(1, div.width - 1)
        r = int(PAL["gold"][0] * (1 - t) + PAL["crimson"][0] * t)
        g = int(PAL["gold"][1] * (1 - t) + PAL["crimson"][1] * t)
        b = int(PAL["gold"][2] * (1 - t) + PAL["crimson"][2] * t)
        dd.point((x, 0), fill=(r, g, b, int(145 * math.sin(math.pi * t)) + 25))
    frame.alpha_composite(div, (10, 17))
    used_cps.add(0xEA00)
    frame.save(j_tex / "panel_frame_460x270.png", optimize=True)
    providers.append({
        "type": "bitmap",
        "file": "celestiaanarchy:font/canvas/panel_frame_460x270.png",
        "ascent": 12,
        "height": 270,
        "chars": [chr(0xEA00)],
    })

    # U+EA01..EA02: Wordmark (300x36 @ 2x -> 2x1 tiles of 150x36, logical 75x18 each -> 150x18 at y=6)
    add_tiled(0xEA01, "wordmark", sprites["wordmark"], 2, 1, 18, 6)

    # U+EA10..EA12: Header pills (y=6..25)
    add_glyph(0xEA10, "btn_info", sprites["btn_info"], 19, 6)
    add_glyph(0xEA11, "btn_hub", sprites["btn_hub"], 19, 6)
    add_glyph(0xEA12, "btn_close", sprites["btn_close"], 19, 6)

    # U+EA20..EA2B: 6 main cards (3x2 grid of 130x78 logical, each split 2x1 tiles of 65x78 = 130x156px)
    # Row 0 cards: y=36..114; Row 1 cards: y=122..200
    for idx, c in enumerate(CARDS):
        row = idx // 3
        y_top = 36 if row == 0 else 122
        add_tiled(0xEA20 + idx * 2, f"card_{c['id']}", sprites[f"card_{c['id']}"], 2, 1, 78, y_top)

    # U+EA30..EA33: 4 utility pills (95x24 logical at y=208..232)
    for idx, (pid, _lbl, _acc) in enumerate(UTILITY_PILLS):
        add_glyph(0xEA30 + idx, f"pill_{pid}", sprites[f"pill_{pid}"], 24, 208)

    # U+EA40..EA43: Hint bar (808x22 @ 2x -> 4x1 tiles of 202x22, logical 101x11 at y=236)
    add_tiled(0xEA40, "hint_java", sprites["hint_java"], 4, 1, 11, 236)

    # U+EA60..EA64: Invisible click hitbox glyphs (height 9, ascent 7)
    for cp, hw in ((0xEA60, 130), (0xEA61, 95), (0xEA62, 54), (0xEA63, 46), (0xEA64, 19)):
        add_glyph(cp, f"hit_{hw}", make_hit_rect(hw, 9), 9, 0, pin=False)

    write_json(j_font / "canvas.json", {"providers": providers})

    # Update pack.mcmeta description cleanly (keep pack_format range compatible with 1.21.11!)
    mcmeta_path = java_root / "pack.mcmeta"
    mcmeta = json.loads(mcmeta_path.read_text(encoding="utf-8"))
    mcmeta["pack"]["description"] = "Celestia Anarchy UI + SULTAN-FINAL Ranks & Logo"
    write_json(mcmeta_path, mcmeta)

    out_zip = DELIV_DIR / JAVA_PACK_NAME
    write_deterministic_zip(java_root, out_zip)
    DIST_DIR.mkdir(parents=True, exist_ok=True)
    shutil.copy2(out_zip, DIST_DIR / JAVA_PACK_NAME)
    return out_zip


def _build_anarchy_bedrock_screens() -> dict:
    """
    Isolated Bedrock JSON UI screens for Celestia Anarchy /menu:
      - §c§a§u§m : Main menu (button indices 0..5 = 6 cards, 6..9 = SPAWN/TEAM/STATS/ATURAN, 10 = KE HUB)
      - §c§a§u§i : Info / Rules / Stats scrollable modal sheet
    """
    def card_btn(idx: int, key: str) -> dict:
        return {
            f"slot_{idx}": {
                "type": "stack_panel",
                "orientation": "vertical",
                "size": [130, 78],
                "collection_name": "form_buttons",
                "controls": [{
                    f"btn_{idx}": {
                        "type": "button",
                        "collection_index": idx,
                        "size": [130, 78],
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
                            {"default": {"type": "image", "texture": f"textures/ui/celestiaanarchy/card_{key}", "size": ["100%", "100%"]}},
                            {"hover": {"type": "image", "texture": f"textures/ui/celestiaanarchy/card_{key}_hover", "size": ["100%", "100%"]}},
                            {"pressed": {"type": "image", "texture": f"textures/ui/celestiaanarchy/card_{key}_hover", "size": ["100%", "100%"]}},
                        ],
                    }
                }],
            }
        }

    def pill_btn(idx: int, tex: str, w: int, h: int) -> dict:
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

    def gap_x(px: int) -> dict:
        return {f"gx_{px}": {"type": "panel", "size": [px, "100%"]}}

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
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.74, "size": ["100%", "100%"], "layer": 1}},
                {
                    "anarchy_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiaanarchy/panel_bg",
                        "size": [440, 248],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [{
                            "inner": {
                                "type": "stack_panel",
                                "orientation": "vertical",
                                "size": [404, 248],
                                "anchor_from": "top_middle",
                                "anchor_to": "top_middle",
                                "layer": 3,
                                "controls": [
                                    {"top_pad": {"type": "panel", "size": ["100%", 9]}},
                                    {
                                        "header": {
                                            "type": "panel",
                                            "size": ["100%", 19],
                                            "controls": [
                                                {"wordmark": {"type": "image", "texture": "textures/ui/celestiaanarchy/wordmark", "size": [150, 18], "anchor_from": "left_middle", "anchor_to": "left_middle", "layer": 5}},
                                                {
                                                    "nav_right": {
                                                        "type": "stack_panel",
                                                        "orientation": "horizontal",
                                                        "size": ["100%c", 19],
                                                        "anchor_from": "right_middle",
                                                        "anchor_to": "right_middle",
                                                        "controls": [
                                                            pill_btn(10, "btn_hub", 54, 19),
                                                            gap_x(6),
                                                            {"close_btn@server_form.celestiaanarchy_close_button": {}},
                                                        ],
                                                    }
                                                },
                                            ],
                                        }
                                    },
                                    {"gap_h": {"type": "panel", "size": ["100%", 12]}},
                                    {
                                        "row0": {
                                            "type": "stack_panel",
                                            "orientation": "horizontal",
                                            "size": [404, 78],
                                            "controls": [
                                                card_btn(0, "auction"),
                                                gap_x(7),
                                                card_btn(1, "orders"),
                                                gap_x(7),
                                                card_btn(2, "bounty"),
                                            ],
                                        }
                                    },
                                    {"gap_r": {"type": "panel", "size": ["100%", 8]}},
                                    {
                                        "row1": {
                                            "type": "stack_panel",
                                            "orientation": "horizontal",
                                            "size": [404, 78],
                                            "controls": [
                                                card_btn(3, "duels"),
                                                gap_x(7),
                                                card_btn(4, "shards"),
                                                gap_x(7),
                                                card_btn(5, "rtp"),
                                            ],
                                        }
                                    },
                                    {"gap_u": {"type": "panel", "size": ["100%", 8]}},
                                    {
                                        "util_row": {
                                            "type": "stack_panel",
                                            "orientation": "horizontal",
                                            "size": [404, 24],
                                            "controls": [
                                                pill_btn(6, "pill_spawn", 95, 24),
                                                gap_x(8),
                                                pill_btn(7, "pill_team", 95, 24),
                                                gap_x(8),
                                                pill_btn(8, "pill_stats", 95, 24),
                                                gap_x(8),
                                                pill_btn(9, "pill_rules", 95, 24),
                                            ],
                                        }
                                    },
                                    {"hint_img": {"type": "image", "texture": "textures/ui/celestiaanarchy/hint_bedrock", "size": [404, 11], "layer": 5}},
                                ],
                            }
                        }],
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
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.74, "size": ["100%", "100%"], "layer": 1}},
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
                                                        "color": [0.96, 0.77, 0.26],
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
                                    {"gap_a": {"type": "panel", "size": ["100%", 6]}},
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


def build_merged_bedrock_v17(sprites: Dict[str, Image.Image]) -> Path:
    b_root = ASSETS_OUT / "bedrock-rp"
    if b_root.exists():
        shutil.rmtree(b_root)
    b_root.mkdir(parents=True, exist_ok=True)

    if not HUB_BEDROCK_V16.exists():
        raise FileNotFoundError(f"Missing v16 Bedrock RP: {HUB_BEDROCK_V16}")
    with zipfile.ZipFile(HUB_BEDROCK_V16) as z:
        z.extractall(b_root)

    # 1. Save isolated textures under textures/ui/celestiaanarchy/
    tex_dir = b_root / "textures" / "ui" / "celestiaanarchy"
    tex_dir.mkdir(parents=True, exist_ok=True)
    for key, im in sprites.items():
        im.save(tex_dir / f"{key}.png", optimize=True)
    # 9-slice metadata for panel_bg
    write_json(tex_dir / "panel_bg.json", {"nineslice_size": 16, "base_size": [880, 496]})

    # 2. Surgically extend ui/server_form.json (ZERO edits to existing Hub or Earth controls!)
    sf_path = b_root / "ui" / "server_form.json"
    sf = json.loads(sf_path.read_text(encoding="utf-8"))

    # Add §c§a§u§m and §c§a§u§i to long_form vanilla-hide AND-chain
    lf_bind = sf["long_form"]["modifications"][0]["value"][1]
    expr = lf_bind["source_property_name"]
    for t in (TAG_MAIN, TAG_INFO):
        assert t not in expr, f"Tag {t} already in long_form!"
        expr = expr.replace("(#title_text - ", f"(#title_text - '{t}' - ", 1)
    lf_bind["source_property_name"] = expr

    # Route §c§a§u§m and §c§a§u§i inside existing celestiahub_long_form_router
    router_ctrls = sf["celestiahub_long_form_router"]["controls"]
    router_ctrls.append({"anarchy_menu_screen@server_form.celestiaanarchy_menu_screen": {}})
    router_ctrls.append({"anarchy_info_screen@server_form.celestiaanarchy_info_screen": {}})

    # Append new controls
    sf.update(_build_anarchy_bedrock_screens())
    write_json(sf_path, sf)

    # 3. Bump manifest version 1.0.20 -> 1.0.21 (same UUIDs for seamless update!)
    man_path = b_root / "manifest.json"
    man = json.loads(man_path.read_text(encoding="utf-8"))
    man["header"]["name"] = "Celestia Nation Hub ALL v17"
    man["header"]["description"] = "Celestia Anarchy /menu UI + Dynamic Badges + SULTAN-FINAL Ranks + Logos"
    man["header"]["version"] = [1, 0, 21]
    man["modules"][0]["version"] = [1, 0, 21]
    write_json(man_path, man)

    out_mcpack = DELIV_DIR / BEDROCK_PACK_NAME
    write_deterministic_zip(b_root, out_mcpack)
    shutil.copy2(out_mcpack, DIST_DIR / BEDROCK_PACK_NAME)
    return out_mcpack


def build_preview(sprites: Dict[str, Image.Image]) -> Path:
    """Render side-by-side preview of Java /menu (default + LELANG hovered) & Bedrock /menu."""
    pw, ph = 960, 1140
    canvas = Image.new("RGBA", (pw, ph), (7, 5, 11, 255))

    def draw_instance(ox: int, oy: int, hover_idx: int | None, hint_key: str, show_info_pill: bool) -> None:
        canvas.alpha_composite(sprites["panel_bg"], (ox, oy))
        canvas.alpha_composite(sprites["wordmark"], (ox + 36, oy + 14))
        # Flush right edge at logical x=422 (844px @ 2x): [INFO] [KE HUB] [x]
        if show_info_pill:
            canvas.alpha_composite(sprites["btn_info"], (ox + 590, oy + 13))
        canvas.alpha_composite(sprites["btn_hub"], (ox + 690, oy + 13))
        canvas.alpha_composite(sprites["btn_close"], (ox + 806, oy + 13))

        for idx, c in enumerate(CARDS):
            col, row = idx % 3, idx // 3
            tx = ox + 36 + col * (260 + 14)
            ty = oy + 80 + row * (156 + 16)
            key = f"card_{c['id']}_hover" if hover_idx == idx else f"card_{c['id']}"
            canvas.alpha_composite(sprites[key], (tx, ty))

        for idx, (pid, _lbl, _acc) in enumerate(UTILITY_PILLS):
            tx = ox + 36 + idx * (190 + 16)
            ty = oy + 422
            canvas.alpha_composite(sprites[f"pill_{pid}"], (tx, ty))

        canvas.alpha_composite(sprites[hint_key], (ox + 36, oy + 472))

    draw_mc_text(canvas, 40, 26, "CELESTIA ANARCHY  /MENU  ·  JAVA 1.21.11 CANVAS (U+EA00..EB1A)",
                 PAL["gold_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2))
    draw_instance(40, 56, hover_idx=None, hint_key="hint_java", show_info_pill=True)

    draw_mc_text(canvas, 40, 586, "BEDROCK EDITION (GEYSER/FLOODGATE)  ·  HOVER STATE + v17 MERGED",
                 PAL["cyan"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2))
    draw_instance(40, 616, hover_idx=2, hint_key="hint_bedrock", show_info_pill=False)

    PREVIEW_OUT.parent.mkdir(parents=True, exist_ok=True)
    canvas.save(PREVIEW_OUT, optimize=True)
    return PREVIEW_OUT


def main() -> None:
    sprites = build_all_sprites()
    java_zip = build_java_rp(sprites)
    bedrock_mcpack = build_merged_bedrock_v17(sprites)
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
