#!/usr/bin/env python3
"""
Deterministic asset, resource-pack, and visual preview builder for
CelestiaAnarchyUI v1.4.0 — Official Mojang 1.21.11 Icons + Real Player Skin /profil:
  1. Main /menu   (Left-Rail real logo + AUCTION/ORDERS/BOUNTY/DUELS/SHARDS/RTP, §c§a§u§m)
  2. UTILITAS     (2x4 DonutCore utility grid, §c§a§u§u)
  3. PROFIL       (440x248 RPG card with live 3D player skin renderer + 2x2 actions, §c§a§u§p)
  4. INFO/RULES   (Scrollable rules dialog, §c§a§u§i)

All 21 icons are loaded straight from tools/vendor_icons/*.png
(official vanilla Minecraft 1.21.11 textures from PrismarineJS/minecraft-assets)
for 100% consistency, authenticity, and offline reproducibility.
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

VENDOR_ICONS = SCRIPT_DIR / "vendor_icons"
ASSETS_OUT = ANARCHY_ROOT / "assets-generated"
PREVIEW_OUT = REPO_ROOT / "previews" / "PREVIEW-CelestiaAnarchy-Menu.png"
DELIV_DIR = REPO_ROOT / "deliverables"
DIST_DIR = ANARCHY_ROOT / "dist"

ANARCHY_LOGO_ZIP = DELIV_DIR / "CelestiaAnarchy-Logo-SULTAN-FINAL-ONLY-Java-RP.zip"
HUB_BEDROCK_V16 = DELIV_DIR / "CelestiaNation-Hub-ALL-v16-DYN-BADGE-Bedrock-RP.mcpack"

JAVA_PACK_NAME = "CelestiaAnarchyUI-Java-RP-v1.9.3.zip"
BEDROCK_PACK_NAME = "CelestiaNation-Hub-ALL-v34-ANARCHY-UI-Bedrock-RP.mcpack"

TAG_MAIN = "§c§a§u§m"
TAG_UTIL = "§c§a§u§u"
TAG_PROF = "§c§a§u§p"
TAG_INFO = "§c§a§u§i"
TAG_SPAWN = "§c§a§u§s"
TAG_TEAM = "§c§a§u§t"
TAG_HUB = "§c§a§u§h"
TAG_WARPS = "§c§a§u§w"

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

PRIMARY_CARDS = [
    {"id": "auction", "title": "AUCTION", "sub": "/ah · pasar pemain",  "accent": PAL["ice"]},
    {"id": "orders",  "title": "ORDERS",  "sub": "/order · pesan item", "accent": PAL["ice"]},
    {"id": "bounty",  "title": "BOUNTY",  "sub": "/bounty · buruan",    "accent": PAL["orchid"]},
    {"id": "duels",   "title": "DUELS",   "sub": "/duel · arena 1v1",   "accent": PAL["orchid"]},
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
SPAWN_CARDS = [
    {"id": "spawn_tp",    "icon": "spawn", "title": "SPAWN UTAMA",  "sub": "/spawn · titik awal",     "accent": PAL["ice"]},
    {"id": "spawn_afk",   "icon": "afk",   "title": "AFK ZONE",     "sub": "/afk · kumpul shards",    "accent": PAL["orchid"]},
    {"id": "spawn_warps", "icon": "warp",  "title": "DAFTAR WARPS", "sub": "9 lokasi lengkap server", "accent": PAL["ice"]},
    {"id": "spawn_rtp",   "icon": "rtp",   "title": "RTP ACAK",     "sub": "/rtp · keluar aman",      "accent": PAL["orchid"]},
]
WARP_CARDS = [
    {"id": "spawn",    "icon": "spawn",    "title": "SPAWN",    "sub": "/spawn · area aman",       "accent": PAL["ice"]},
    {"id": "crates",   "icon": "crates",   "title": "CRATES",   "sub": "/warp crates · keyall",    "accent": PAL["orchid"]},
    {"id": "shop",     "icon": "shop",     "title": "SHOP",     "sub": "/warp shop · pasar spawn", "accent": PAL["ice"]},
    {"id": "afk",      "icon": "afk",      "title": "AFK ZONE", "sub": "/afk · farm shards",       "accent": PAL["orchid"]},
    {"id": "billford", "icon": "billford", "title": "BILLFORD", "sub": "/warp billford · trade",   "accent": PAL["ice"]},
    {"id": "rtpzone",  "icon": "rtpzone",  "title": "RTP ZONE", "sub": "/warp rtpzone · pvp",      "accent": PAL["orchid"]},
    {"id": "nether",   "icon": "nether",   "title": "NETHER",   "sub": "/warp nether · portal",    "accent": PAL["orchid"]},
    {"id": "end",      "icon": "end",      "title": "END",      "sub": "/warp end · portal",       "accent": PAL["ice"]},
]
INFO_CARDS = [
    {"id": "nv",       "icon": "nv",       "title": "NIGHT VISION", "sub": "/nv · terang / normal",     "accent": PAL["ice"]},
    {"id": "discord",  "icon": "discord",  "title": "DISCORD",      "sub": "/discord · komunitas",      "accent": PAL["orchid"]},
    {"id": "media",    "icon": "media",    "title": "MEDIA",        "sub": "/media · rank creator",     "accent": PAL["ice"]},
    {"id": "rules",    "icon": "rules",    "title": "RULES",        "sub": "/rules · aturan lengkap",   "accent": PAL["orchid"]},
    {"id": "worth",    "icon": "worth",    "title": "WORTH",        "sub": "/worth · cek harga item",   "accent": PAL["ice"]},
    {"id": "billford", "icon": "billford", "title": "BILLFORD",     "sub": "/billford · gui trade",     "accent": PAL["orchid"]},
]
TEAM_CARDS = [
    {"id": "team_gui",     "icon": "team",   "title": "TEAM GUI",    "sub": "/team · anggota & izin",  "accent": PAL["ice"]},
    {"id": "team_home",    "icon": "home",   "title": "TEAM HOME",   "sub": "/team home · ke markas",  "accent": PAL["ice"]},
    {"id": "team_sethome", "icon": "warp",   "title": "SET HOME",    "sub": "/team sethome · simpan",  "accent": PAL["orchid"]},
    {"id": "team_chat",    "icon": "orders", "title": "TEAM CHAT",   "sub": "/team chat · on / off",   "accent": PAL["orchid"]},
]


def load_mc_icon(name: str, target_px: int) -> Image.Image:
    """Load official vanilla Minecraft 1.21.11 icon with crisp nearest-neighbor scaling."""
    path = VENDOR_ICONS / f"{name}.png"
    if not path.exists():
        raise FileNotFoundError(f"Missing vendored Mojang icon: {path}")
    im = Image.open(path).convert("RGBA")
    if im.size != (target_px, target_px):
        im = im.resize((target_px, target_px), Image.Resampling.NEAREST)
    return im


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

    # Lower right header seam from y=70 -> y=76 (matches sub_bg!) so subtitle never touches seam at 0.25x Java scale
    ImageDraw.Draw(frame).rectangle([260, 76, 852, 77], fill=PAL["seam"])
    ImageDraw.Draw(frame).rectangle([260, 76, 326, 78], fill=PAL["ice"])
    ImageDraw.Draw(frame).rectangle([328, 76, 360, 78], fill=PAL["orchid"])
    return frame


def build_sub_bg(w: int = 880, h: int = 496) -> Image.Image:
    frame = rounded_rect((w, h), 20, PAL["bg"], outline=PAL["outer_rim"], border=3, ss=2)
    ImageDraw.Draw(frame).rectangle([28, 3, w - 29, 5], fill=(143, 184, 250, 72))
    ImageDraw.Draw(frame).rectangle([32, 76, 848, 77], fill=PAL["seam"])
    ImageDraw.Draw(frame).rectangle([32, 76, 118, 78], fill=PAL["ice"])
    ImageDraw.Draw(frame).rectangle([120, 76, 164, 78], fill=PAL["orchid"])
    return frame


def build_portrait_box() -> Image.Image:
    """232x364 @ 2x (116x182 logical) recessed 3D skin pedestal + hairline + lower live survival stats zone."""
    w, h = 232, 364
    im = rounded_rect((w, h), 14, PAL["rail_bg"], outline=PAL["rail_rim"], border=2, ss=2)
    # Raised oval stage calibrated for v34 live_player_renderer ([40,63]@[0,4] -> feet at y~94.2, center=95)
    stage = rounded_rect((148, 16), 8, (28, 25, 48, 255), outline=(66, 78, 128, 180), border=2, ss=2)
    im.alpha_composite(stage, ((w - 148) // 2, 182))
    # Subtle horizontal hairline dividing 3D skin pedestal from live HP/LVL, Food/Mob, Dunia, Status lines
    ImageDraw.Draw(im).rectangle([28, 212, w - 28, 214], fill=(58, 66, 107, 255))
    # Dual-brand subtle accent bar above label
    ImageDraw.Draw(im).rectangle([28, 318, 116, 320], fill=PAL["ice"])
    ImageDraw.Draw(im).rectangle([118, 318, 204, 320], fill=PAL["orchid"])
    lbl = "SKIN PEMAIN"
    lw = measure_mc_text(lbl, scale=1, tracking=1)
    draw_mc_text(im, (w - lw) // 2, 332, lbl, PAL["muted"], scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)
    return im


def build_stat_box() -> Image.Image:
    """560x224 @ 2x (280x112 logical) card with left brand bar + calibrated baked horizontal seam line."""
    w, h = 560, 224
    im = rounded_rect((w, h), 12, PAL["rail_bg"], outline=PAL["rail_rim"], border=2, ss=2)
    ImageDraw.Draw(im).rectangle([2, 24, 6, h - 24], fill=PAL["ice"])
    ImageDraw.Draw(im).rectangle([2, h // 2, 6, h - 24], fill=PAL["orchid"])
    # Calibrated from in-game Bedrock v33 image-28.png (4.000x exact):
    # row 0 bottom = 18.0, row 2 top = 41.8 -> midpoint = 29.9 logical px => y=58..61 @ 2x!
    ImageDraw.Draw(im).rectangle([26, 58, w - 26, 60], fill=PAL["seam"])
    return im


def build_crest_block() -> Image.Image:
    w, h = 208, 136
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    with zipfile.ZipFile(ANARCHY_LOGO_ZIP) as z:
        raw_logo = Image.open(io.BytesIO(z.read("assets/minecraft/textures/celestiaanarchy/logo.png"))).convert("RGBA")
    bbox = raw_logo.getbbox()
    if bbox:
        raw_logo = raw_logo.crop(bbox)
    max_w, max_h = 198, 102
    scale = min(max_w / raw_logo.width, max_h / raw_logo.height)
    nw, nh = max(1, round(raw_logo.width * scale)), max(1, round(raw_logo.height * scale))
    im.alpha_composite(raw_logo.resize((nw, nh), Image.Resampling.LANCZOS), ((w - nw) // 2, (h - nh) // 2 + 2))
    return im


def build_header_title(title: str, subtitle: str) -> Image.Image:
    im = Image.new("RGBA", (360, 40), (0, 0, 0, 0))
    draw_mc_text(im, 0, 5, title, PAL["text"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(im, 0, 24, subtitle, PAL["subtle"], scale=1, tracking=1)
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
    btn.alpha_composite(load_mc_icon(icon_name, 32), (10, 6))
    tx = 48
    draw_mc_text(btn, tx, 16, label, text_col, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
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
    btn.alpha_composite(load_mc_icon(card["id"], 48), (18 + 14, 24 + 14))

    title_col = (PAL["ice_hi"] if acc == PAL["ice"] else PAL["orchid_hi"]) if hovered else PAL["text"]
    draw_mc_text(btn, 108, 34, card["title"], title_col, scale=3, shadow=PAL["shadow"], shadow_offset=(0, 3), tracking=1)
    draw_mc_text(btn, 108, 76, card["sub"].upper(), PAL["text"] if hovered else PAL["muted"],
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
    btn.alpha_composite(load_mc_icon(card["id"], 32), (16 + 12, 13 + 12))

    title_col = (PAL["ice_hi"] if acc == PAL["ice"] else PAL["orchid_hi"]) if hovered else PAL["text"]
    draw_mc_text(btn, 88, 22, card["title"], title_col, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(btn, 88, 48, card["sub"].upper(), PAL["text"] if hovered else PAL["muted"],
                 scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)
    if hovered:
        ImageDraw.Draw(btn).polygon([(w - 26, h - 28), (w - 18, h - 22), (w - 26, h - 16)], fill=acc)
    return btn


def build_util_card(card: dict, hovered: bool = False) -> Image.Image:
    w, h = 396, 84
    acc: RGBA = card["accent"]
    face = PAL["tile_hi"] if hovered else PAL["tile"]
    rim = acc if hovered else PAL["tile_rim"]
    btn = tactile_tile((w, h), 11, face, rim, PAL["tile_top"], PAL["tile_lip"], hovered=hovered)

    sock = rounded_rect((56, 56), 9, PAL["socket"], outline=acc if hovered else PAL["socket_rim"], border=2, ss=2)
    btn.alpha_composite(sock, (14, 12))
    btn.alpha_composite(load_mc_icon(card.get("icon", card["id"]), 32), (14 + 12, 12 + 12))

    title_col = (PAL["ice_hi"] if acc == PAL["ice"] else PAL["orchid_hi"]) if hovered else PAL["text"]
    draw_mc_text(btn, 86, 20, card["title"], title_col, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(btn, 86, 46, card["sub"].upper(), PAL["text"] if hovered else PAL["muted"],
                 scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)
    ImageDraw.Draw(btn).rectangle([w - 24, 11, w - 13, 14], fill=acc)
    if hovered:
        ImageDraw.Draw(btn).polygon([(w - 26, h - 28), (w - 18, h - 22), (w - 26, h - 16)], fill=acc)
    return btn


def build_warp_card(card: dict, hovered: bool = False) -> Image.Image:
    """396x68 @ 2x (198x34 logical) crisp card for 9-warp page (4x2 + full-width OVERWORLD)."""
    w, h = 396, 68
    acc: RGBA = card["accent"]
    face = PAL["tile_hi"] if hovered else PAL["tile"]
    rim = acc if hovered else PAL["tile_rim"]
    btn = tactile_tile((w, h), 10, face, rim, PAL["tile_top"], PAL["tile_lip"], hovered=hovered)

    sock = rounded_rect((48, 48), 8, PAL["socket"], outline=acc if hovered else PAL["socket_rim"], border=2, ss=2)
    btn.alpha_composite(sock, (12, 8))
    btn.alpha_composite(load_mc_icon(card.get("icon", card["id"]), 30), (12 + 9, 8 + 9))

    title_col = (PAL["ice_hi"] if acc == PAL["ice"] else PAL["orchid_hi"]) if hovered else PAL["text"]
    draw_mc_text(btn, 74, 13, card["title"], title_col, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(btn, 74, 38, card["sub"].upper(), PAL["text"] if hovered else PAL["muted"],
                 scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)
    ImageDraw.Draw(btn).rectangle([w - 22, 9, w - 12, 12], fill=acc)
    if hovered:
        ImageDraw.Draw(btn).polygon([(w - 24, h - 26), (w - 16, h - 20), (w - 24, h - 14)], fill=acc)
    return btn


def build_warp_wide_card(hovered: bool = False) -> Image.Image:
    """816x64 @ 2x (408x32 logical) full-width OVERWORLD warp card."""
    w, h = 816, 64
    acc: RGBA = PAL["ice"]
    face = PAL["tile_hi"] if hovered else PAL["tile"]
    rim = acc if hovered else PAL["tile_rim"]
    btn = tactile_tile((w, h), 10, face, rim, PAL["tile_top"], PAL["tile_lip"], hovered=hovered)

    sock = rounded_rect((44, 44), 8, PAL["socket"], outline=acc if hovered else PAL["socket_rim"], border=2, ss=2)
    btn.alpha_composite(sock, (12, 8))
    btn.alpha_composite(load_mc_icon("overworld", 28), (12 + 8, 8 + 8))

    title_col = PAL["ice_hi"] if hovered else PAL["text"]
    draw_mc_text(btn, 70, 19, "OVERWORLD", title_col, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(btn, 260, 22, "/WARP OVERWORLD  ·  GERBANG PORTAL DUNIA UTAMA",
                 PAL["text"] if hovered else PAL["muted"], scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)
    ImageDraw.Draw(btn).rectangle([w - 24, 9, w - 13, 12], fill=acc)
    ImageDraw.Draw(btn).polygon([(w - 28, h // 2 - 7), (w - 18, h // 2 - 1), (w - 28, h // 2 + 5)],
                                fill=PAL["ice_hi"] if hovered else PAL["muted"])
    return btn


def build_info_strip_java() -> Image.Image:
    """816x88 @ 2x (408x44 logical) clean 3-line summary banner for INFO & FITUR page."""
    w, h = 816, 88
    im = rounded_rect((w, h), 10, PAL["rail_bg"], outline=PAL["rail_rim"], border=2, ss=2)
    ImageDraw.Draw(im).rectangle([20, 18, 26, 70], fill=PAL["orchid"])
    draw_mc_text(im, 42, 14, "CELESTIA ANARCHY  ·  PURPUR 1.21.11  ·  JAVA & BEDROCK",
                 PAL["ice_hi"], scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)
    draw_mc_text(im, 42, 38, "PVP AKTIF  ·  HARD  ·  KEEPINVENTORY NONAKTIF  ·  NO CHEAT / DUPE",
                 PAL["text"], scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)
    draw_mc_text(im, 42, 62, "RTP: OVERWORLD 175K  ·  NETHER 7.5K  ·  END 225K",
                 PAL["muted"], scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)
    return im


def build_prof_banner_java() -> Image.Image:
    """720x48 @ 2x (360x24 logical) sleek header banner for Java /profil dialog above live PLAYER_HEAD."""
    w, h = 720, 48
    im = rounded_rect((w, h), 10, PAL["rail_bg"], outline=PAL["rail_rim"], border=2, ss=2)
    ImageDraw.Draw(im).rectangle([16, 12, 22, 36], fill=PAL["ice"])
    draw_mc_text(im, 36, 13, "PROFIL PEMAIN", PAL["ice_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(im, 420, 17, "SKIN 3D ASLI  ·  STATS LIVE", PAL["muted"], scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)
    ImageDraw.Draw(im).rectangle([w - 28, 10, w - 16, 13], fill=PAL["orchid"])
    return im


def build_prof_action_btn(icon_name: str, label: str, acc: RGBA, hovered: bool = False) -> Image.Image:
    """272x56 @ 2x (136x28 logical) crisp action tile for PROFIL 2x2 grid."""
    w, h = 272, 56
    face = PAL["tile_hi"] if hovered else PAL["tile"]
    rim = acc if hovered else PAL["tile_rim"]
    btn = tactile_tile((w, h), 10, face, rim, PAL["tile_top"], PAL["tile_lip"], hovered=hovered)
    btn.alpha_composite(load_mc_icon(icon_name, 32), (14, 10))
    text_col = (PAL["ice_hi"] if acc == PAL["ice"] else PAL["orchid_hi"]) if hovered else PAL["text"]
    draw_mc_text(btn, 54, 19, label, text_col, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    return btn


def build_sub_card(card: dict, size: Tuple[int, int], hovered: bool = False) -> Image.Image:
    """Generous 2x2 sub-page card (SPAWN 396x160 or TEAM 396x136) with official Mojang 1.21.11 icon."""
    w, h = size
    acc: RGBA = card["accent"]
    face = PAL["tile_hi"] if hovered else PAL["tile"]
    rim = acc if hovered else PAL["tile_rim"]
    btn = tactile_tile((w, h), 12, face, rim, PAL["tile_top"], PAL["tile_lip"], hovered=hovered)

    sock_s = 76 if h >= 150 else 64
    icon_s = 48 if h >= 150 else 40
    sy = (h - 6 - sock_s) // 2 + 2
    sock = rounded_rect((sock_s, sock_s), 10, PAL["socket"], outline=acc if hovered else PAL["socket_rim"], border=2, ss=2)
    btn.alpha_composite(sock, (20, sy))
    ImageDraw.Draw(btn).rectangle([22, sy + 2, 20 + sock_s - 3, sy + 4], fill=(8, 6, 16, 185))
    pad = (sock_s - icon_s) // 2
    btn.alpha_composite(load_mc_icon(card["icon"], icon_s), (20 + pad, sy + pad))

    tx = 20 + sock_s + 18
    ty = (h - 6) // 2 - 22
    title_col = (PAL["ice_hi"] if acc == PAL["ice"] else PAL["orchid_hi"]) if hovered else PAL["text"]
    draw_mc_text(btn, tx, ty, card["title"], title_col, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(btn, tx, ty + 28, card["sub"].upper(), PAL["text"] if hovered else PAL["muted"],
                 scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)
    ImageDraw.Draw(btn).rectangle([w - 26, 12, w - 14, 15], fill=acc)
    if hovered:
        ImageDraw.Draw(btn).polygon([(w - 28, h - 30), (w - 20, h - 24), (w - 28, h - 18)], fill=acc)
    return btn


def build_hub_action_btn(icon_name: str, title: str, sub: str, acc: RGBA, danger: bool = False, hovered: bool = False) -> Image.Image:
    """Wide 396x92 @ 2x (198x46 logical) button for KE HUB confirmation page."""
    w, h = 396, 92
    if danger:
        face = PAL["orchid_bh"] if hovered else PAL["orchid_bg"]
        rim = PAL["orchid"] if hovered else PAL["orchid_rim"]
        hl = (220, 120, 240, 68)
        tcol = PAL["orchid_hi"] if hovered else PAL["text"]
    else:
        face = PAL["tile_hi"] if hovered else PAL["tile"]
        rim = acc if hovered else PAL["tile_rim"]
        hl = PAL["tile_top"]
        tcol = PAL["ice_hi"] if hovered else PAL["text"]
    btn = tactile_tile((w, h), 11, face, rim, hl, PAL["tile_lip"], hovered=hovered)
    sock = rounded_rect((56, 56), 9, PAL["socket"], outline=acc if hovered else PAL["socket_rim"], border=2, ss=2)
    btn.alpha_composite(sock, (18, 16))
    btn.alpha_composite(load_mc_icon(icon_name, 32), (18 + 12, 16 + 12))
    draw_mc_text(btn, 92, 24, title, tcol, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(btn, 92, 52, sub.upper(), PAL["text"] if hovered else PAL["muted"],
                 scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)
    return btn


def build_hub_banner_java() -> Image.Image:
    """816x184 @ 2x (408x92 logical) confirmation banner for Java KE HUB canvas page."""
    w, h = 816, 184
    im = rounded_rect((w, h), 14, PAL["rail_bg"], outline=PAL["orchid_rim"], border=2, ss=2)
    # Left pearl socket
    sock = rounded_rect((100, 100), 14, PAL["socket"], outline=PAL["orchid"], border=2, ss=2)
    im.alpha_composite(sock, (36, 42))
    im.alpha_composite(load_mc_icon("hub", 64), (36 + 18, 42 + 18))
    draw_mc_text(im, 164, 42, "PINDAH KE SERVER HUB", PAL["orchid_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(im, 164, 78, "SALDO, SHARDS, INVENTORY & PROGRES ANARCHY TERSIMPAN OTOMATIS.", PAL["text"], scale=1, tracking=1)
    draw_mc_text(im, 164, 100, "COMBAT-GUARD AKTIF: TIDAK BISA PINDAH SELAMA 15 DETIK SAAT PVP.", PAL["muted"], scale=1, tracking=1)
    draw_mc_text(im, 164, 128, "STATUS & PING LANGSUNG TAMPIL DI BARIS BAWAH.", PAL["ice"], scale=1, tracking=1)
    return im


def build_team_strip_java() -> Image.Image:
    """816x68 @ 2x (408x34 logical) crisp info strip for Java MENU TEAM canvas page."""
    w, h = 816, 68
    im = rounded_rect((w, h), 10, PAL["rail_bg"], outline=PAL["rail_rim"], border=2, ss=2)
    ImageDraw.Draw(im).rectangle([20, 20, 26, 48], fill=PAL["ice"])
    draw_mc_text(im, 42, 16, "SQUAD & MARKAS TEAM  ·  MAX 50 ANGGOTA", PAL["ice_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    draw_mc_text(im, 42, 42, "TIP: /TEAM CREATE (NAMA)  ·  /TEAM INVITE (PEMAIN)", PAL["muted"], scale=1, tracking=1)
    return im


def build_info_box_bedrock(w: int = 408, h: int = 92) -> Image.Image:
    """Clean nineslice-safe dark card for Bedrock TEAM/HUB #form_text content."""
    return rounded_rect((w, h), 10, PAL["rail_bg"], outline=PAL["rail_rim"], border=2, ss=2)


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
    w, h = 140, 38
    face = PAL["orchid_bh"] if hovered else PAL["tile"]
    rim = PAL["orchid"] if hovered else PAL["tile_rim"]
    btn = tactile_tile((w, h), 9, face, rim, PAL["tile_top"], PAL["tile_lip"], hovered=hovered)
    col = PAL["orchid_hi"] if hovered else PAL["text"]
    ImageDraw.Draw(btn).polygon([(22, 11), (13, 18), (22, 25)], fill=col)
    draw_mc_text(btn, 30, 11, "KEMBALI", col, scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2), tracking=1)
    return btn


def build_all_sprites() -> Dict[str, Image.Image]:
    s: Dict[str, Image.Image] = {}
    s["panel_bg"] = build_panel_bg()
    s["sub_bg"] = build_sub_bg()
    s["portrait_box"] = build_portrait_box()
    s["stat_box"] = build_stat_box()
    s["crest"] = build_crest_block()
    s["right_title"] = build_header_title("MENU ANARCHY", "PILIH FITUR ATAU AKSES CEPAT")
    s["util_title"] = build_header_title("UTILITAS & FITUR", "AKSES CEPAT MODUL DONUTCORE")
    s["prof_title"] = build_header_title("PROFIL PEMAIN", "SKIN, STATISTIK & KONEKSI")
    s["spawn_title"] = build_header_title("SPAWN & LOKASI", "PILIH DESTINASI CEPAT")
    s["warps_title"] = build_header_title("DAFTAR WARPS", "9 LOKASI LENGKAP SERVER")
    s["info_title"] = build_header_title("INFO & FITUR", "ATURAN, KOMUNITAS & PINTASAN")
    s["team_title"] = build_header_title("MENU TEAM", "KELOLA SQUAD & MARKAS")
    s["hub_title"] = build_header_title("PINDAH KE HUB", "KONFIRMASI PINDAH SERVER")
    s["hub_banner"] = build_hub_banner_java()
    s["team_strip"] = build_team_strip_java()
    s["info_strip"] = build_info_strip_java()
    s["prof_banner"] = build_prof_banner_java()
    s["hub_box"] = build_info_box_bedrock(408, 92)
    s["team_box"] = build_info_box_bedrock(408, 34)
    s["info_box"] = build_info_box_bedrock(408, 44)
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
    for c in WARP_CARDS:
        s[f"warp_{c['id']}"] = build_warp_card(c, False)
        s[f"warp_{c['id']}_hover"] = build_warp_card(c, True)
    s["warp_overworld"] = build_warp_wide_card(False)
    s["warp_overworld_hover"] = build_warp_wide_card(True)
    for c in INFO_CARDS:
        s[f"info_{c['id']}"] = build_util_card(c, False)
        s[f"info_{c['id']}_hover"] = build_util_card(c, True)

    s["prof_settings"] = build_prof_action_btn("settings", "SETTINGS", PAL["ice"], False)
    s["prof_settings_hover"] = build_prof_action_btn("settings", "SETTINGS", PAL["ice"], True)
    s["prof_stats"] = build_prof_action_btn("stats", "STATS ASLI", PAL["ice"], False)
    s["prof_stats_hover"] = build_prof_action_btn("stats", "STATS ASLI", PAL["ice"], True)
    s["prof_lb"] = build_prof_action_btn("lb", "LEADERBOARD", PAL["orchid"], False)
    s["prof_lb_hover"] = build_prof_action_btn("lb", "LEADERBOARD", PAL["orchid"], True)
    s["prof_team"] = build_prof_action_btn("team", "TEAM", PAL["ice"], False)
    s["prof_team_hover"] = build_prof_action_btn("team", "TEAM", PAL["ice"], True)

    for c in SPAWN_CARDS:
        s[c["id"]] = build_sub_card(c, (396, 160), False)
        s[f"{c['id']}_hover"] = build_sub_card(c, (396, 160), True)
    for c in TEAM_CARDS:
        s[c["id"]] = build_sub_card(c, (396, 136), False)
        s[f"{c['id']}_hover"] = build_sub_card(c, (396, 136), True)
    s["hub_confirm"] = build_hub_action_btn("hub", "PINDAH KE HUB", "sambung ke server hub", PAL["orchid"], danger=True, hovered=False)
    s["hub_confirm_hover"] = build_hub_action_btn("hub", "PINDAH KE HUB", "sambung ke server hub", PAL["orchid"], danger=True, hovered=True)
    s["hub_cancel"] = build_hub_action_btn("back", "BATAL", "tetap di anarchy", PAL["ice"], danger=False, hovered=False)
    s["hub_cancel_hover"] = build_hub_action_btn("back", "BATAL", "tetap di anarchy", PAL["ice"], danger=False, hovered=True)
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
        assert 0xEA00 <= cp <= 0xECFF and not (0xEB00 <= cp <= 0xEBFF), f"cp out of range: {hex(cp)}"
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

    # Main /menu (U+EA00..EA63)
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

    # UTILITAS (U+EA70..EA91)
    add_frame_mask(0xEA70, "util_frame_460x270", sprites["sub_bg"])
    add_tiled(0xEA71, "util_title", sprites["util_title"], 2, 1, 20, 14)
    add_glyph(0xEA73, "btn_back", sprites["btn_back"], 19, 14)

    for i, c in enumerate(UTIL_CARDS):
        add_tiled(0xEA80 + i * 2, f"util_{c['id']}", sprites[f"util_{c['id']}"], 2, 1, 42, 48 + (i // 2) * 48)

    add_glyph(0xEA90, "hit_198", make_hit_rect(198, 9), 9, 0, pin=False)
    add_glyph(0xEA91, "hit_70", make_hit_rect(70, 9), 9, 0, pin=False)

    # SPAWN & LOKASI sub-screen (U+EAA0..EAAB)
    add_tiled(0xEAA0, "spawn_title", sprites["spawn_title"], 2, 1, 20, 14)
    for i, c in enumerate(SPAWN_CARDS):
        add_tiled(0xEAA4 + i * 2, c["id"], sprites[c["id"]], 2, 1, 80, 52 + (i // 2) * 92)

    # MENU TEAM sub-screen (U+EAB0..EABB)
    add_tiled(0xEAB0, "team_title", sprites["team_title"], 2, 1, 20, 14)
    add_tiled(0xEAB4, "team_strip", sprites["team_strip"], 4, 1, 34, 44)
    for i, c in enumerate(TEAM_CARDS):
        add_tiled(0xEAB8 + i * 2, c["id"], sprites[c["id"]], 2, 1, 68, 86 + (i // 2) * 78)

    # PINDAH KE HUB confirmation sub-screen (U+EAC0..EACB)
    add_tiled(0xEAC0, "hub_title", sprites["hub_title"], 2, 1, 20, 14)
    add_tiled(0xEAC4, "hub_confirm", sprites["hub_confirm"], 2, 1, 46, 164)
    add_tiled(0xEAC6, "hub_cancel", sprites["hub_cancel"], 2, 1, 46, 164)
    add_tiled(0xEAC8, "hub_banner", sprites["hub_banner"], 4, 1, 92, 52)

    # DAFTAR WARPS sub-screen (U+EAD0..EAF3): 4x2 compact (34px) + full-width OVERWORLD (32px)
    add_tiled(0xEAD0, "warps_title", sprites["warps_title"], 2, 1, 20, 14)
    for i, c in enumerate(WARP_CARDS):
        add_tiled(0xEAE0 + i * 2, f"warp_{c['id']}", sprites[f"warp_{c['id']}"], 2, 1, 34, 46 + (i // 2) * 39)
    add_tiled(0xEAF0, "warp_overworld", sprites["warp_overworld"], 4, 1, 32, 202)
    add_glyph(0xEAF4, "hit_204", make_hit_rect(204, 9), 9, 0, pin=False)

    # INFO & FITUR sub-screen (U+EC00..EC1B)
    add_tiled(0xEC00, "info_title", sprites["info_title"], 2, 1, 20, 14)
    add_tiled(0xEC04, "info_strip", sprites["info_strip"], 4, 1, 44, 44)
    for i, c in enumerate(INFO_CARDS):
        add_tiled(0xEC10 + i * 2, f"info_{c['id']}", sprites[f"info_{c['id']}"], 2, 1, 42, 98 + (i // 2) * 48)
    add_tiled(0xEC20, "prof_banner", sprites["prof_banner"], 4, 1, 24, 0)

    # Seamless unified Java /profil 460x270 frame (sub_bg + enlarged 38x38 head socket + stat_box_java, U+EC30..EC59)
    prof_bg = sprites["sub_bg"].copy()
    pbox_j = rounded_rect((232, 364), 14, PAL["rail_bg"], outline=PAL["rail_rim"], border=2, ss=2)
    # Enlarged 38x38 logical (76x76 @ 2x) glowing socket framing crisp 32x32 enlarged player face (sub_bg x=58..90, y=57..89)!
    sock_j = rounded_rect((76, 76), 10, PAL["socket"], outline=PAL["ice"], border=2, ss=2)
    pbox_j.alpha_composite(sock_j, ((232 - 76) // 2, 8))
    # Horizontal ice+orchid accent bar centered between row 21 Dunia (y=189..197) and row 23 SKIN ASLI/DEFAULT (y=207)
    ImageDraw.Draw(pbox_j).rectangle([28, 302, 116, 304], fill=PAL["ice"])
    ImageDraw.Draw(pbox_j).rectangle([118, 302, 204, 304], fill=PAL["orchid"])
    prof_bg.alpha_composite(pbox_j, (32, 100))

    sbox_j = rounded_rect((560, 224), 12, PAL["rail_bg"], outline=PAL["rail_rim"], border=2, ss=2)
    ImageDraw.Draw(sbox_j).rectangle([2, 24, 6, 200], fill=PAL["ice"])
    ImageDraw.Draw(sbox_j).rectangle([2, 112, 6, 200], fill=PAL["orchid"])
    # Seam line between row 8 (y=72..81 -> y_rel=22..31) and row 10 (y=90..99 -> y_rel=40..49) => y_rel=36 (72 @ 2x)!
    ImageDraw.Draw(sbox_j).rectangle([28, 72, 532, 74], fill=PAL["seam"])
    prof_bg.alpha_composite(sbox_j, (288, 100))

    add_frame_mask(0xEC30, "prof_frame_460x270", prof_bg)
    add_tiled(0xEC32, "prof_title", sprites["prof_title"], 2, 1, 20, 14)
    add_tiled(0xEC34, "prof_settings", sprites["prof_settings"], 2, 1, 28, 170)
    add_tiled(0xEC36, "prof_stats", sprites["prof_stats"], 2, 1, 28, 170)
    add_tiled(0xEC38, "prof_lb", sprites["prof_lb"], 2, 1, 28, 204)
    add_tiled(0xEC3A, "prof_team", sprites["prof_team"], 2, 1, 28, 204)
    add_glyph(0xEC3C, "hit_136", make_hit_rect(136, 9), 9, 0, pin=False)

    # Pure-white 4x9 vertical-slice glyphs (U+EC50..EC59, height=9, ascent=7) for enlarged 32x32 /profil face
    # mapped seamlessly across rows 6..9 (y=57..88) with zero scanlines or gaps.
    head_slices = [
        (0xEC50, "head_r3_6", 3, 6),
        (0xEC51, "head_r7_8", 7, 8),
        (0xEC52, "head_r0_1", 0, 1),
        (0xEC53, "head_r2_5", 2, 5),
        (0xEC54, "head_r6_8", 6, 8),
        (0xEC55, "head_r0_0", 0, 0),
        (0xEC56, "head_r1_4", 1, 4),
        (0xEC57, "head_r5_8", 5, 8),
        (0xEC58, "head_r0_3", 0, 3),
        (0xEC59, "head_r4_7", 4, 7),
    ]
    for cp, gname, y0, y1 in head_slices:
        hd_im = Image.new("RGBA", (4, 9), (0, 0, 0, 0))
        ImageDraw.Draw(hd_im).rectangle([0, y0, 3, y1], fill=(255, 255, 255, 255))
        add_glyph(cp, gname, hd_im, 9, 0, pin=False)

    write_json(j_font / "canvas.json", {"providers": providers})

    mcmeta_path = java_root / "pack.mcmeta"
    mcmeta = json.loads(mcmeta_path.read_text(encoding="utf-8"))
    mcmeta["pack"]["description"] = "Celestia Anarchy UI v1.9.3 (1.21-26.4.1 + Big 32x32 /profil Face + Rank Badges)"
    mcmeta["pack"]["pack_format"] = 34
    mcmeta["pack"]["supported_formats"] = [34, 104]
    mcmeta["pack"]["min_format"] = [34, 0]
    mcmeta["pack"]["max_format"] = 104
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
                        "layer": 16,
                        "focus_enabled": True,
                        "focus_magnet_enabled": True,
                        "focus_wrap_enabled": True,
                        "default_control": "default",
                        "hover_control": "hover",
                        "pressed_control": "pressed",
                        "button_mappings": [
                            {"from_button_id": "button.menu_select", "to_button_id": "button.form_button_click", "mapping_type": "pressed"},
                            {"from_button_id": "button.menu_ok", "to_button_id": "button.form_button_click", "mapping_type": "focused"},
                        ],
                        "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}],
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
            "layer": 16,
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

    util_rows = []
    for r in range(4):
        c0, c1 = UTIL_CARDS[r * 2], UTIL_CARDS[r * 2 + 1]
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

    warp_rows = []
    for r in range(4):
        c0, c1 = WARP_CARDS[r * 2], WARP_CARDS[r * 2 + 1]
        if r > 0:
            warp_rows.append(gy(5))
        warp_rows.append({
            f"wrow_{r}": {
                "type": "stack_panel",
                "orientation": "horizontal",
                "size": [408, 34],
                "controls": [
                    btn_ctrl(r * 2, f"warp_{c0['id']}", 198, 34),
                    gx(12),
                    btn_ctrl(r * 2 + 1, f"warp_{c1['id']}", 198, 34),
                ],
            }
        })
    warp_rows.append(gy(5))
    warp_rows.append({"wrow_overworld": {"type": "panel", "size": [408, 32], "controls": [btn_ctrl(8, "warp_overworld", 408, 32)]}})

    info_rows = []
    for r in range(3):
        c0, c1 = INFO_CARDS[r * 2], INFO_CARDS[r * 2 + 1]
        if r > 0:
            info_rows.append(gy(6))
        info_rows.append({
            f"irow_{r}": {
                "type": "stack_panel",
                "orientation": "horizontal",
                "size": [408, 42],
                "controls": [
                    btn_ctrl(r * 2, f"info_{c0['id']}", 198, 42),
                    gx(12),
                    btn_ctrl(r * 2 + 1, f"info_{c1['id']}", 198, 42),
                ],
            }
        })

    return {
        "celestiaanarchy_close_button": close_btn(),
        # 1) Main /menu (§c§a§u§m): 0..3 primary, 4..5 compact, 6..9 rail, 10 hub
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
                                                    {
                                                        "h_actions": {
                                                            "type": "stack_panel",
                                                            "orientation": "horizontal",
                                                            "size": [68, 19],
                                                            "anchor_from": "right_middle",
                                                            "anchor_to": "right_middle",
                                                            "controls": [
                                                                btn_ctrl(11, "btn_info", 44, 19),
                                                                gx(5),
                                                                {"close_btn@server_form.celestiaanarchy_close_button": {}},
                                                            ],
                                                        }
                                                    },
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
                            {
                                "live_footer": {
                                    "type": "label",
                                    "text": "#form_text",
                                    "font_scale_factor": 0.80,
                                    "color": [0.95, 0.97, 1.0],
                                    "shadow": True,
                                    "anchor_from": "bottom_middle",
                                    "anchor_to": "bottom_middle",
                                    "offset": [58, -4],
                                    "layer": 10,
                                    "bindings": [{"binding_name": "#form_text"}],
                                }
                            },
                        ],
                    }
                },
            ],
        },
        # 2) UTILITAS (§c§a§u§u): 0..7 grid, 8 back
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
        # 3) PROFIL PEMAIN (§c§a§u§p): 440x248 with LIVE 3D PLAYER SKIN + 2x2 actions (0..3) + header back (4)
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
                        "size": [440, 248],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [{
                            "prof_body": {
                                "type": "stack_panel",
                                "orientation": "vertical",
                                "size": [408, 220],
                                "anchor_from": "top_left",
                                "anchor_to": "top_left",
                                "offset": [16, 14],
                                "layer": 3,
                                "controls": [
                                    {
                                        "prof_header": {
                                            "type": "panel",
                                            "size": ["100%", 20],
                                            "controls": [
                                                {"p_title": {"type": "image", "texture": "textures/ui/celestiaanarchy/prof_title", "size": [180, 20], "anchor_from": "left_middle", "anchor_to": "left_middle"}},
                                                {
                                                    "p_actions": {
                                                        "type": "stack_panel",
                                                        "orientation": "horizontal",
                                                        "size": [96, 19],
                                                        "anchor_from": "right_middle",
                                                        "anchor_to": "right_middle",
                                                        "controls": [
                                                            btn_ctrl(4, "btn_back", 70, 19),
                                                            gx(7),
                                                            {"close_btn@server_form.celestiaanarchy_close_button": {}},
                                                        ],
                                                    }
                                                },
                                            ],
                                        }
                                    },
                                    gy(16),
                                    {
                                        "prof_split": {
                                            "type": "stack_panel",
                                            "orientation": "horizontal",
                                            "size": [408, 182],
                                            "controls": [
                                                # Left: live 3D Bedrock player skin pedestal + live HP/LVL/Food/Mob/Dunia/Status (Opsi B)
                                                {
                                                    "portrait_card": {
                                                        "type": "image",
                                                        "texture": "textures/ui/celestiaanarchy/portrait_box",
                                                        "size": [116, 182],
                                                        "layer": 4,
                                                        "controls": [
                                                            {
                                                                "skin_viewer": {
                                                                    "type": "custom",
                                                                    "renderer": "live_player_renderer",
                                                                    # Calibrated from in-game Bedrock v33 image-28.png (4.000x exact):
                                                                    # [60,95]@[0,10] rendered head=25.8, feet=145.2 (h=119.5).
                                                                    # Scaling by 40/60=0.667 at [0,4] yields head~14.5, feet~94.2 (h~80)
                                                                    # standing dead-center on raised pedestal oval (y=91..99, center=95).
                                                                    "size": [40, 63],
                                                                    "anchor_from": "top_middle",
                                                                    "anchor_to": "top_middle",
                                                                    "offset": [0, 4],
                                                                    "layer": 12,
                                                                }
                                                            },
                                                            {
                                                                "portrait_stats_slot": {
                                                                    "type": "stack_panel",
                                                                    "orientation": "vertical",
                                                                    "size": [106, 46],
                                                                    "anchor_from": "top_middle",
                                                                    "anchor_to": "top_middle",
                                                                    "offset": [0, 111],
                                                                    "collection_name": "form_buttons",
                                                                    "layer": 14,
                                                                    "controls": [
                                                                        {
                                                                            "portrait_stats_label": {
                                                                                "type": "label",
                                                                                "collection_index": 5,
                                                                                "text": "#form_button_text",
                                                                                "text_alignment": "center",
                                                                                "font_scale_factor": 0.72,
                                                                                "line_padding": 3,
                                                                                "color": [0.94, 0.95, 0.99],
                                                                                "shadow": True,
                                                                                "size": ["100%", "100%"],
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
                                                    }
                                                },
                                                gx(12),
                                                # Right: stats card + 2x2 action grid
                                                {
                                                    "prof_right": {
                                                        "type": "stack_panel",
                                                        "orientation": "vertical",
                                                        "size": [280, 182],
                                                        "controls": [
                                                            {
                                                                "stats_card": {
                                                                    "type": "image",
                                                                    "texture": "textures/ui/celestiaanarchy/stat_box",
                                                                    "size": [280, 112],
                                                                    "controls": [{
                                                                        "stats_label": {
                                                                            "type": "label",
                                                                            "text": "#form_text",
                                                                            "font_scale_factor": 0.90,
                                                                            "line_padding": 6,
                                                                            "text_alignment": "left",
                                                                            "size": ["100% - 24px", "100% - 16px"],
                                                                            "anchor_from": "center",
                                                                            "anchor_to": "center",
                                                                            "color": [0.94, 0.95, 0.99],
                                                                            "shadow": True,
                                                                            "layer": 15,
                                                                            "bindings": [{"binding_name": "#form_text"}],
                                                                        }
                                                                    }],
                                                                }
                                                            },
                                                            gy(8),
                                                            {"prow0": {"type": "stack_panel", "orientation": "horizontal", "size": [280, 28], "controls": [btn_ctrl(0, "prof_settings", 136, 28), gx(8), btn_ctrl(1, "prof_stats", 136, 28)]}},
                                                            gy(6),
                                                            {"prow1": {"type": "stack_panel", "orientation": "horizontal", "size": [280, 28], "controls": [btn_ctrl(2, "prof_lb", 136, 28), gx(8), btn_ctrl(3, "prof_team", 136, 28)]}},
                                                        ],
                                                    }
                                                },
                                            ],
                                        }
                                    },
                                ],
                            }
                        }],
                    }
                },
            ],
        },
        # 4) SPAWN & LOKASI (§c§a§u§s): 440x248 2x2 cards (0..3) + header back (4)
        "celestiaanarchy_spawn_screen": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": tag_visible(TAG_SPAWN),
            "controls": [
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.72, "size": ["100%", "100%"], "layer": 1}},
                {
                    "spawn_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiaanarchy/sub_bg",
                        "size": [440, 248],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [{
                            "spawn_body": {
                                "type": "stack_panel",
                                "orientation": "vertical",
                                "size": [408, 220],
                                "anchor_from": "top_left",
                                "anchor_to": "top_left",
                                "offset": [16, 14],
                                "layer": 3,
                                "controls": [
                                    {
                                        "spawn_header": {
                                            "type": "panel",
                                            "size": ["100%", 20],
                                            "controls": [
                                                {"s_title": {"type": "image", "texture": "textures/ui/celestiaanarchy/spawn_title", "size": [180, 20], "anchor_from": "left_middle", "anchor_to": "left_middle"}},
                                                {
                                                    "s_actions": {
                                                        "type": "stack_panel",
                                                        "orientation": "horizontal",
                                                        "size": [96, 19],
                                                        "anchor_from": "right_middle",
                                                        "anchor_to": "right_middle",
                                                        "controls": [
                                                            btn_ctrl(4, "btn_back", 70, 19),
                                                            gx(7),
                                                            {"close_btn@server_form.celestiaanarchy_close_button": {}},
                                                        ],
                                                    }
                                                },
                                            ],
                                        }
                                    },
                                    gy(18),
                                    {"srow0": {"type": "stack_panel", "orientation": "horizontal", "size": [408, 80], "controls": [btn_ctrl(0, "spawn_tp", 198, 80), gx(12), btn_ctrl(1, "spawn_afk", 198, 80)]}},
                                    gy(12),
                                    {"srow1": {"type": "stack_panel", "orientation": "horizontal", "size": [408, 80], "controls": [btn_ctrl(2, "spawn_warps", 198, 80), gx(12), btn_ctrl(3, "spawn_rtp", 198, 80)]}},
                                ],
                            }
                        }],
                    }
                },
            ],
        },
        # 5) MENU TEAM (§c§a§u§t): 440x248 info bar (#form_text) + 2x2 cards (0..3) + header back (4)
        "celestiaanarchy_team_screen": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": tag_visible(TAG_TEAM),
            "controls": [
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.72, "size": ["100%", "100%"], "layer": 1}},
                {
                    "team_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiaanarchy/sub_bg",
                        "size": [440, 248],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [{
                            "team_body": {
                                "type": "stack_panel",
                                "orientation": "vertical",
                                "size": [408, 220],
                                "anchor_from": "top_left",
                                "anchor_to": "top_left",
                                "offset": [16, 14],
                                "layer": 3,
                                "controls": [
                                    {
                                        "team_header": {
                                            "type": "panel",
                                            "size": ["100%", 20],
                                            "controls": [
                                                {"t_title": {"type": "image", "texture": "textures/ui/celestiaanarchy/team_title", "size": [180, 20], "anchor_from": "left_middle", "anchor_to": "left_middle"}},
                                                {
                                                    "t_actions": {
                                                        "type": "stack_panel",
                                                        "orientation": "horizontal",
                                                        "size": [96, 19],
                                                        "anchor_from": "right_middle",
                                                        "anchor_to": "right_middle",
                                                        "controls": [
                                                            btn_ctrl(4, "btn_back", 70, 19),
                                                            gx(7),
                                                            {"close_btn@server_form.celestiaanarchy_close_button": {}},
                                                        ],
                                                    }
                                                },
                                            ],
                                        }
                                    },
                                    gy(10),
                                    {
                                        "team_info_card": {
                                            "type": "image",
                                            "texture": "textures/ui/celestiaanarchy/team_strip",
                                            "size": [408, 34],
                                            "controls": [{
                                                "team_live_badge": {
                                                    "type": "label",
                                                    "text": "#form_text",
                                                    "font_scale_factor": 0.74,
                                                    "size": [144, 18],
                                                    "text_alignment": "right",
                                                    "anchor_from": "right_middle",
                                                    "anchor_to": "right_middle",
                                                    "offset": [-12, 0],
                                                    "color": [0.58, 0.74, 0.99],
                                                    "shadow": True,
                                                    "layer": 5,
                                                    "bindings": [{"binding_name": "#form_text"}],
                                                }
                                            }],
                                        }
                                    },
                                    gy(8),
                                    {"trow0": {"type": "stack_panel", "orientation": "horizontal", "size": [408, 68], "controls": [btn_ctrl(0, "team_gui", 198, 68), gx(12), btn_ctrl(1, "team_home", 198, 68)]}},
                                    gy(10),
                                    {"trow1": {"type": "stack_panel", "orientation": "horizontal", "size": [408, 68], "controls": [btn_ctrl(2, "team_sethome", 198, 68), gx(12), btn_ctrl(3, "team_chat", 198, 68)]}},
                                ],
                            }
                        }],
                    }
                },
            ],
        },
        # 6) PINDAH KE HUB confirmation (§c§a§u§h): 440x248 info card (#form_text) + 2 buttons (0=confirm, 1=cancel) + header back (2)
        "celestiaanarchy_hub_screen": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": tag_visible(TAG_HUB),
            "controls": [
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.72, "size": ["100%", "100%"], "layer": 1}},
                {
                    "hub_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiaanarchy/sub_bg",
                        "size": [440, 248],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [{
                            "hub_body": {
                                "type": "stack_panel",
                                "orientation": "vertical",
                                "size": [408, 220],
                                "anchor_from": "top_left",
                                "anchor_to": "top_left",
                                "offset": [16, 14],
                                "layer": 3,
                                "controls": [
                                    {
                                        "hub_header": {
                                            "type": "panel",
                                            "size": ["100%", 20],
                                            "controls": [
                                                {"h_title": {"type": "image", "texture": "textures/ui/celestiaanarchy/hub_title", "size": [180, 20], "anchor_from": "left_middle", "anchor_to": "left_middle"}},
                                                {
                                                    "h_actions": {
                                                        "type": "stack_panel",
                                                        "orientation": "horizontal",
                                                        "size": [96, 19],
                                                        "anchor_from": "right_middle",
                                                        "anchor_to": "right_middle",
                                                        "controls": [
                                                            btn_ctrl(2, "btn_back", 70, 19),
                                                            gx(7),
                                                            {"close_btn@server_form.celestiaanarchy_close_button": {}},
                                                        ],
                                                    }
                                                },
                                            ],
                                        }
                                    },
                                    gy(18),
                                    {
                                        "hub_info_card": {
                                            "type": "image",
                                            "texture": "textures/ui/celestiaanarchy/hub_banner",
                                            "size": [408, 92],
                                        }
                                    },
                                    gy(20),
                                    {"hrow": {"type": "stack_panel", "orientation": "horizontal", "size": [408, 46], "controls": [btn_ctrl(0, "hub_confirm", 198, 46), gx(12), btn_ctrl(1, "hub_cancel", 198, 46)]}},
                                ],
                            }
                        }],
                    }
                },
            ],
        },
        # 7) DAFTAR WARPS (§c§a§u§w): 440x248 2x4 grid (0..7) + header back (8)
        "celestiaanarchy_warps_screen": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": tag_visible(TAG_WARPS),
            "controls": [
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.72, "size": ["100%", "100%"], "layer": 1}},
                {
                    "warps_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiaanarchy/sub_bg",
                        "size": [440, 248],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [{
                            "warps_body": {
                                "type": "stack_panel",
                                "orientation": "vertical",
                                "size": [408, 220],
                                "anchor_from": "top_left",
                                "anchor_to": "top_left",
                                "offset": [16, 14],
                                "layer": 3,
                                "controls": [
                                    {
                                        "warps_header": {
                                            "type": "panel",
                                            "size": ["100%", 20],
                                            "controls": [
                                                {"w_title": {"type": "image", "texture": "textures/ui/celestiaanarchy/warps_title", "size": [180, 20], "anchor_from": "left_middle", "anchor_to": "left_middle"}},
                                                {
                                                    "w_actions": {
                                                        "type": "stack_panel",
                                                        "orientation": "horizontal",
                                                        "size": [96, 19],
                                                        "anchor_from": "right_middle",
                                                        "anchor_to": "right_middle",
                                                        "controls": [
                                                            btn_ctrl(9, "btn_back", 70, 19),
                                                            gx(7),
                                                            {"close_btn@server_form.celestiaanarchy_close_button": {}},
                                                        ],
                                                    }
                                                },
                                            ],
                                        }
                                    },
                                    gy(12),
                                    *warp_rows,
                                ],
                            }
                        }],
                    }
                },
            ],
        },
        # 8) INFO & FITUR framed screen (§c§a§u§i): 440x248 info strip + 2x3 quick-action grid (0..5) + back (6)
        "celestiaanarchy_info_screen": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": tag_visible(TAG_INFO),
            "controls": [
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.72, "size": ["100%", "100%"], "layer": 1}},
                {
                    "info_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiaanarchy/sub_bg",
                        "size": [440, 248],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [{
                            "info_body": {
                                "type": "stack_panel",
                                "orientation": "vertical",
                                "size": [408, 222],
                                "anchor_from": "top_left",
                                "anchor_to": "top_left",
                                "offset": [16, 14],
                                "layer": 3,
                                "controls": [
                                    {
                                        "info_header": {
                                            "type": "panel",
                                            "size": ["100%", 20],
                                            "controls": [
                                                {"i_title": {"type": "image", "texture": "textures/ui/celestiaanarchy/info_title", "size": [180, 20], "anchor_from": "left_middle", "anchor_to": "left_middle"}},
                                                {
                                                    "i_actions": {
                                                        "type": "stack_panel",
                                                        "orientation": "horizontal",
                                                        "size": [96, 19],
                                                        "anchor_from": "right_middle",
                                                        "anchor_to": "right_middle",
                                                        "controls": [
                                                            btn_ctrl(6, "btn_back", 70, 19),
                                                            gx(7),
                                                            {"close_btn@server_form.celestiaanarchy_close_button": {}},
                                                        ],
                                                    }
                                                },
                                            ],
                                        }
                                    },
                                    gy(10),
                                    {
                                        "info_box": {
                                            "type": "image",
                                            "texture": "textures/ui/celestiaanarchy/info_strip",
                                            "size": [408, 44],
                                        }
                                    },
                                    gy(10),
                                    *info_rows,
                                ],
                            }
                        }],
                    }
                },
            ],
        },
    }


def build_merged_bedrock_v21(sprites: Dict[str, Image.Image]) -> Path:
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
    # Disable nineslice on ALL full-panel / fixed-size 2x artwork so Bedrock scales 880x496 -> 440x248
    # 1:1 with exact borders, left-rail margins, and visible cyan/magenta header seam lines!
    write_json(tex_dir / "panel_bg.json", {"nineslice_size": 0, "base_size": [880, 496]})
    write_json(tex_dir / "sub_bg.json", {"nineslice_size": 0, "base_size": [880, 496]})
    write_json(tex_dir / "stat_box.json", {"nineslice_size": 0, "base_size": [560, 224]})
    write_json(tex_dir / "hub_box.json", {"nineslice_size": 0, "base_size": [408, 92]})
    write_json(tex_dir / "team_box.json", {"nineslice_size": 0, "base_size": [408, 34]})

    sf_path = b_root / "ui" / "server_form.json"
    sf = json.loads(sf_path.read_text(encoding="utf-8"))

    # Keep v16's PROVEN main_screen_content (modifications/insert_back -> celestiahub_server_form_factory)
    # and v16's PROVEN long_form (modifications/insert_back -> bindings)!
    # Replacing bare "long_form" (without @common_dialogs.main_panel_no_buttons) in v29/v30 collided
    # with vanilla's inheritance merge and made BOTH Hub Welcome & Anarchy render completely blank!
    lf_vals = sf["long_form"]["modifications"][0]["value"]
    lf_vals[0]["binding_type"] = "global"
    lf_bind = lf_vals[1]
    expr = lf_bind["source_property_name"]
    for t in (TAG_MAIN, TAG_UTIL, TAG_PROF, TAG_SPAWN, TAG_TEAM, TAG_HUB, TAG_WARPS, TAG_INFO):
        assert t not in expr, f"Tag {t} already in long_form!"
        expr = expr.replace("(#title_text - ", f"(#title_text - '{t}' - ", 1)
    lf_bind["source_property_name"] = expr

    # Also bind #visible on long_form_panel (owns scrolling_panel & its #C6C6C6 scrollbar_box)
    # so vanilla scrollbar can never leak behind/between custom cards even if a client ignores parent #visible.
    sf["long_form_panel"] = {
        "modifications": [
            {
                "array_name": "bindings",
                "operation": "insert_back",
                "value": [
                    {"binding_type": "global", "binding_name": "#title_text"},
                    {
                        "binding_type": "view",
                        "source_property_name": expr,
                        "target_property_name": "#visible",
                    },
                ],
            }
        ]
    }

    router_ctrls = sf["celestiahub_long_form_router"]["controls"]
    router_ctrls.extend([
        {"anarchy_menu_screen@server_form.celestiaanarchy_menu_screen": {}},
        {"anarchy_util_screen@server_form.celestiaanarchy_util_screen": {}},
        {"anarchy_prof_screen@server_form.celestiaanarchy_prof_screen": {}},
        {"anarchy_spawn_screen@server_form.celestiaanarchy_spawn_screen": {}},
        {"anarchy_team_screen@server_form.celestiaanarchy_team_screen": {}},
        {"anarchy_hub_screen@server_form.celestiaanarchy_hub_screen": {}},
        {"anarchy_warps_screen@server_form.celestiaanarchy_warps_screen": {}},
        {"anarchy_info_screen@server_form.celestiaanarchy_info_screen": {}},
    ])

    anarchy_screens = _build_anarchy_bedrock_screens()

    def _lift_screen_root_layers(scr: dict, dim_layer: int = 30, frame_layer: int = 31) -> None:
        """Elevate screen dim_bg & frame root layers well above vanilla long_form/scrollbar (~layer 13-15)
        while keeping child relative layers small and cleanly ordered."""
        for ctrl_wrap in scr.get("controls", []):
            if not isinstance(ctrl_wrap, dict):
                continue
            for cname, cval in ctrl_wrap.items():
                if not isinstance(cval, dict):
                    continue
                if cname == "dim_bg":
                    cval["layer"] = dim_layer
                elif cname.endswith("_frame"):
                    cval["layer"] = frame_layer

    # Keep exact v16 bindings format (no static visible=false / enabled=false, no #enabled, no binding_condition).
    for scr_name, scr in anarchy_screens.items():
        if scr_name.endswith("_screen"):
            scr.pop("visible", None)
            scr.pop("enabled", None)
            _lift_screen_root_layers(scr, dim_layer=30, frame_layer=31)
    sf.update(anarchy_screens)

    for hub_scr_name in ("celestiahub_welcome_screen", "celestiahub_games_screen", "celestiahub_sub_screen"):
        hscr = sf[hub_scr_name]
        hscr.pop("visible", None)
        hscr.pop("enabled", None)
        _lift_screen_root_layers(hscr, dim_layer=30, frame_layer=31)

    write_json(sf_path, sf)

    man_path = b_root / "manifest.json"
    man = json.loads(man_path.read_text(encoding="utf-8"))
    man["header"]["name"] = "Celestia Nation Hub ALL v34"
    man["header"]["description"] = "Celestia Hub + Anarchy v1.9.9 (Java-parity /profil: left HP/LVL/Food/Mob/Dunia + SULTAN-FINAL badge + solid seam)"
    man["header"]["version"] = [1, 0, 38]
    man["modules"][0]["version"] = [1, 0, 38]
    write_json(man_path, man)

    out_mcpack = DELIV_DIR / BEDROCK_PACK_NAME
    write_deterministic_zip(b_root, out_mcpack)
    shutil.copy2(out_mcpack, DIST_DIR / BEDROCK_PACK_NAME)
    return out_mcpack


def _render_skin_mockup(skin_path: Path, scale: int = 8) -> Image.Image:
    """Render clean front 2D Minecraft character bust from steve.png for the preview mockup."""
    sk = Image.open(skin_path).convert("RGBA")
    out = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    # Head + hat
    head = sk.crop((8, 8, 16, 16)).copy()
    head.alpha_composite(sk.crop((40, 8, 48, 16)))
    out.alpha_composite(head, (4, 0))
    # Body + jacket
    body = sk.crop((20, 20, 28, 32)).copy()
    body.alpha_composite(sk.crop((20, 36, 28, 48)))
    out.alpha_composite(body, (4, 8))
    # Right arm + sleeve
    r_arm = sk.crop((44, 20, 48, 32)).copy()
    r_arm.alpha_composite(sk.crop((44, 36, 48, 48)))
    out.alpha_composite(r_arm, (0, 8))
    # Left arm + sleeve
    l_arm = sk.crop((36, 52, 40, 64)).copy()
    l_arm.alpha_composite(sk.crop((52, 52, 56, 64)))
    out.alpha_composite(l_arm, (12, 8))
    # Right leg + pant
    r_leg = sk.crop((4, 20, 8, 32)).copy()
    r_leg.alpha_composite(sk.crop((4, 36, 8, 48)))
    out.alpha_composite(r_leg, (4, 20))
    # Left leg + pant
    l_leg = sk.crop((20, 52, 24, 64)).copy()
    l_leg.alpha_composite(sk.crop((4, 52, 8, 64)))
    out.alpha_composite(l_leg, (8, 20))
    return out.resize((16 * scale, 32 * scale), Image.Resampling.NEAREST)


def build_preview(sprites: Dict[str, Image.Image]) -> Path:
    # 2-column panoramic dashboard (1880x2290): 7 complete screens!
    pw, ph = 1880, 2290
    canvas = Image.new("RGBA", (pw, ph), (9, 7, 17, 255))

    # 1) Main /menu
    draw_mc_text(canvas, 40, 24, "1. /MENU UTAMA V1.9.1  ·  BEDROCK V29 FIXED OVERLAY + SEAMLESS /PROFIL",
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
        key = f"card_{c['id']}_hover" if c["id"] == "auction" else f"card_{c['id']}"
        canvas.alpha_composite(sprites[key], (ox + 260 + col * 304, oy + 84 + row * 148))
    for i, c in enumerate(COMPACT_CARDS):
        canvas.alpha_composite(sprites[f"card_{c['id']}"], (ox + 260 + i * 304, oy + 380))
    # Exact match with Bedrock live_footer (offset [56, -4] inside 14px bottom band of panel_bg!)
    foot_txt = "42 ONLINE · 24MS · USD 125.4K · 1,850 SHARDS · AMAN"
    fw = measure_mc_text(foot_txt, scale=1, tracking=1)
    draw_mc_text(canvas, ox + 556 - fw // 2, oy + 477, foot_txt,
                 PAL["muted"], scale=1, shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)

    # 2) UTILITAS 2x4 sub-screen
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

    # 3) Redesigned PROFIL PEMAIN with Player Skin Pedestal!
    draw_mc_text(canvas, 40, 1152, "3. PROFIL PEMAIN (/PROFIL)  ·  LIVE SKIN + STATS + 2X2 AKSI",
                 PAL["orchid_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2))
    ox, oy = 40, 1180
    canvas.alpha_composite(sprites["sub_bg"], (ox, oy))
    canvas.alpha_composite(sprites["prof_title"], (ox + 32, oy + 28))
    canvas.alpha_composite(sprites["btn_back"], (ox + 656, oy + 28))
    canvas.alpha_composite(sprites["btn_close"], (ox + 810, oy + 28))

    # Left portrait card + skin bust mockup
    canvas.alpha_composite(sprites["portrait_box"], (ox + 32, oy + 100))
    skin_file = Path("/tmp/mc_icons/steve.png")
    if skin_file.exists():
        bust = _render_skin_mockup(skin_file, scale=8)  # 128x256
        canvas.alpha_composite(bust, (ox + 32 + (232 - 128) // 2, oy + 138))
    else:
        head = load_mc_icon("profil", 96)
        canvas.alpha_composite(head, (ox + 32 + 68, oy + 190))

    # Right stats card (560x224 = EXACT shared stat_box sprite + EXACT synced profile-lines!)
    canvas.alpha_composite(sprites["stat_box"], (ox + 288, oy + 100))
    p_lines = [
        ("IYUDHISTIRA  OWNER  ·  TEAM: CELESTIA", PAL["ice_hi"]),
        (None, PAL["seam"]),
        ("SALDO: USD 125.4K   ·   SHARDS: 1,850", PAL["text"]),
        ("KILLS: 34  ·  DEATHS: 7  (KDR 4.86)", PAL["text"]),
        ("PING: 24MS  ·  ONLINE: 42  ·  48 JAM", PAL["muted"]),
        ("STATUS: AMAN", PAL["ice"]),
    ]
    for r_idx, (line_txt, col) in enumerate(p_lines):
        if line_txt is None:
            ImageDraw.Draw(canvas).rectangle([ox + 318, oy + 122 + r_idx * 30 + 6, ox + 818, oy + 122 + r_idx * 30 + 7], fill=col)
        else:
            draw_mc_text(canvas, ox + 318, oy + 122 + r_idx * 30, line_txt, col, scale=1,
                         shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)

    canvas.alpha_composite(sprites["prof_settings"], (ox + 288, oy + 340))
    canvas.alpha_composite(sprites["prof_stats_hover"], (ox + 576, oy + 340))
    canvas.alpha_composite(sprites["prof_lb"], (ox + 288, oy + 408))
    canvas.alpha_composite(sprites["prof_team"], (ox + 576, oy + 408))

    # 4) NEW: SPAWN & LOKASI sub-screen
    rx = 960
    draw_mc_text(canvas, rx, 24, "4. SPAWN & LOKASI  ·  SPAWN / AFK / WARPS / RTP (HOVER SPAWN)",
                 PAL["ice_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2))
    ox, oy = rx, 52
    canvas.alpha_composite(sprites["sub_bg"], (ox, oy))
    canvas.alpha_composite(sprites["spawn_title"], (ox + 32, oy + 28))
    canvas.alpha_composite(sprites["btn_back"], (ox + 656, oy + 28))
    canvas.alpha_composite(sprites["btn_close"], (ox + 810, oy + 28))
    for i, c in enumerate(SPAWN_CARDS):
        col, row = i % 2, i // 2
        key = f"{c['id']}_hover" if i == 0 else c["id"]
        canvas.alpha_composite(sprites[key], (ox + 32 + col * 420, oy + 104 + row * 184))

    # 5) NEW: MENU TEAM sub-screen
    draw_mc_text(canvas, rx, 594, "5. MENU TEAM  ·  AKSI DONUTCORE TEAM (HOVER TEAM GUI)",
                 PAL["ice_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2))
    ox, oy = rx, 622
    canvas.alpha_composite(sprites["sub_bg"], (ox, oy))
    canvas.alpha_composite(sprites["team_title"], (ox + 32, oy + 28))
    canvas.alpha_composite(sprites["btn_back"], (ox + 656, oy + 28))
    canvas.alpha_composite(sprites["btn_close"], (ox + 810, oy + 28))
    canvas.alpha_composite(sprites["team_strip"], (ox + 32, oy + 88))
    tbadge = "TEAM: CELESTIA"
    tbw = measure_mc_text(tbadge, scale=1, tracking=1)
    draw_mc_text(canvas, ox + 32 + 816 - 24 - tbw, oy + 88 + 24, tbadge, PAL["ice_hi"], scale=1,
                 shadow=PAL["shadow"], shadow_offset=(0, 1), tracking=1)
    for i, c in enumerate(TEAM_CARDS):
        col, row = i % 2, i // 2
        key = f"{c['id']}_hover" if i == 0 else c["id"]
        canvas.alpha_composite(sprites[key], (ox + 32 + col * 420, oy + 172 + row * 156))

    # 6) NEW: PINDAH KE HUB confirmation sub-screen
    draw_mc_text(canvas, rx, 1152, "6. PINDAH KE HUB  ·  KONFIRMASI TRANSFER + COMBAT-GUARD",
                 PAL["orchid_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2))
    ox, oy = rx, 1180
    canvas.alpha_composite(sprites["sub_bg"], (ox, oy))
    canvas.alpha_composite(sprites["hub_title"], (ox + 32, oy + 28))
    canvas.alpha_composite(sprites["btn_back"], (ox + 656, oy + 28))
    canvas.alpha_composite(sprites["btn_close"], (ox + 810, oy + 28))
    canvas.alpha_composite(sprites["hub_banner"], (ox + 32, oy + 104))
    canvas.alpha_composite(sprites["hub_confirm_hover"], (ox + 32, oy + 328))
    canvas.alpha_composite(sprites["hub_cancel"], (ox + 452, oy + 328))

    # 7) DAFTAR WARPS — ALL 9 real destinations (4x2 + full-width OVERWORLD)!
    draw_mc_text(canvas, 40, 1704, "7. DAFTAR WARPS (/MENU WARPS)  ·  9/9 LOKASI LENGKAP (HOVER AFK ZONE)",
                 PAL["ice_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2))
    ox, oy = 40, 1732
    canvas.alpha_composite(sprites["sub_bg"], (ox, oy))
    canvas.alpha_composite(sprites["warps_title"], (ox + 32, oy + 28))
    canvas.alpha_composite(sprites["btn_back"], (ox + 656, oy + 28))
    canvas.alpha_composite(sprites["btn_close"], (ox + 810, oy + 28))
    for i, c in enumerate(WARP_CARDS):
        col, row = i % 2, i // 2
        key = f"warp_{c['id']}_hover" if c["id"] == "afk" else f"warp_{c['id']}"
        canvas.alpha_composite(sprites[key], (ox + 32 + col * 420, oy + 92 + row * 78))
    canvas.alpha_composite(sprites["warp_overworld"], (ox + 32, oy + 404))

    # 8) NEW: INFO & FITUR framed screen — Rules strip + 2x3 quick-action cards!
    draw_mc_text(canvas, rx, 1704, "8. INFO & FITUR (/MENU INFO)  ·  ATURAN + 6 PINTASAN (HOVER DISCORD)",
                 PAL["orchid_hi"], scale=2, shadow=PAL["shadow"], shadow_offset=(0, 2))
    ox, oy = rx, 1732
    canvas.alpha_composite(sprites["sub_bg"], (ox, oy))
    canvas.alpha_composite(sprites["info_title"], (ox + 32, oy + 28))
    canvas.alpha_composite(sprites["btn_back"], (ox + 656, oy + 28))
    canvas.alpha_composite(sprites["btn_close"], (ox + 810, oy + 28))
    canvas.alpha_composite(sprites["info_strip"], (ox + 32, oy + 88))
    for i, c in enumerate(INFO_CARDS):
        col, row = i % 2, i // 2
        key = f"info_{c['id']}_hover" if c["id"] == "discord" else f"info_{c['id']}"
        canvas.alpha_composite(sprites[key], (ox + 32 + col * 420, oy + 196 + row * 96))

    draw_mc_text(canvas, 40, 2248, "V1.9.1: BEDROCK V29 ([1,0,33]) FIXED LONG_FORM + COLLECTION_DETAILS + COLORS  ·  JAVA 1.21.11 SEAMLESS /PROFIL",
                 PAL["subtle"], scale=1, tracking=1)

    PREVIEW_OUT.parent.mkdir(parents=True, exist_ok=True)
    canvas.save(PREVIEW_OUT, optimize=True)
    return PREVIEW_OUT


def main() -> None:
    java_only = "--java-only" in sys.argv[1:]
    bedrock_only = "--bedrock-only" in sys.argv[1:]
    sprites = build_all_sprites()
    DIST_DIR.mkdir(parents=True, exist_ok=True)
    if bedrock_only:
        bedrock_mcpack = build_merged_bedrock_v21(sprites)
        b_sha1 = sha1_hex(bedrock_mcpack)
        j_path = DELIV_DIR / JAVA_PACK_NAME
        j_line = f"{JAVA_PACK_NAME}  size={j_path.stat().st_size}  sha1={sha1_hex(j_path)}\n" if j_path.exists() else ""
        (DIST_DIR / "CHECKSUMS.txt").write_text(
            f"{j_line}{BEDROCK_PACK_NAME}  size={bedrock_mcpack.stat().st_size}  sha1={b_sha1}\n",
            encoding="utf-8",
        )
        if j_path.exists():
            print(f"JAVA RP:    untouched ({j_path}, sha1={sha1_hex(j_path)})")
        print(f"BEDROCK RP: {bedrock_mcpack} ({bedrock_mcpack.stat().st_size} B, sha1={b_sha1})")
        return

    java_zip = build_java_rp(sprites)
    j_sha1 = sha1_hex(java_zip)
    if java_only:
        b_path = DELIV_DIR / BEDROCK_PACK_NAME
        b_line = f"{BEDROCK_PACK_NAME}  size={b_path.stat().st_size}  sha1={sha1_hex(b_path)}\n" if b_path.exists() else ""
        (DIST_DIR / "CHECKSUMS.txt").write_text(
            f"{JAVA_PACK_NAME}  size={java_zip.stat().st_size}  sha1={j_sha1}\n{b_line}",
            encoding="utf-8",
        )
        print(f"JAVA RP:    {java_zip} ({java_zip.stat().st_size} B, sha1={j_sha1})")
        if b_path.exists():
            print(f"BEDROCK RP: untouched ({b_path}, sha1={sha1_hex(b_path)})")
        return

    bedrock_mcpack = build_merged_bedrock_v21(sprites)
    preview = build_preview(sprites)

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
