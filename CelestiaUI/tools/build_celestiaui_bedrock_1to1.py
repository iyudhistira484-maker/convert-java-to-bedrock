#!/usr/bin/env python3
"""Build CelestiaUI v3.1.0 Bedrock 1:1 Ore UI Dark resource pack (.mcpack).

Matches Java CelestiaUI (576x296 Ore UI Dark canvas) pixel-for-pixel at exact
0.75x uniform scale (432x222), bundling:
  - Pre-baked Ore UI Dark sheets (Quick Hub w/ Earth map, Dimensions, Logo;
    2x4 Wide Grid; Profile Passport w/ 8 Nautical KPI micro-icons; Split View;
    Confirm modal; Custom Form modal)
  - All 38 real CelestiaEarth Nautical v13 16x16 icons (self-contained)
  - Tactile 3D button/tile/tab/pagination/close sprites with hover & pressed states
  - Strictly isolated, non-overlapping fixed-index ui/server_form.json (min_engine 1.21.0)
  - Visual preview PNGs for side-by-side inspection against Java image-29.png
"""
from __future__ import annotations

import hashlib
import io
import json
import os
import sys
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw, ImageEnhance, ImageFont

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parent))
import celestia_ore_ui as ore  # noqa: E402

NAUTICAL_ZIP = ROOT / "deliverables" / "CelestiaEarth-Java-Nautical-v13-1.21-to-26.4.1.zip"
OUT_MCPACK = ROOT / "dist" / "CelestiaUI-Bedrock.mcpack"
PREVIEW_DIR = ROOT / "CelestiaUI" / "tools" / "previews"

PACK_UUID = "9c4b2e81-6a1f-4d73-8b52-3e90a1f7c412"
MODULE_UUID = "5f18d402-3c7b-49e5-a164-7d23b8e9053a"
PACK_VERSION = [3, 1, 0]
MIN_ENGINE = [1, 21, 0]

# Canonical icon names matching BedrockFormRenderer.java (textures/celestiaui/icons/<key>)
ICON_KEYS = [
    ("levels",         "assets/minecraft/textures/guis/icons/levels.png"),
    ("coinshop",       "assets/minecraft/textures/guis/icons/coinshop.png"),
    ("bigmedal",       "assets/minecraft/textures/guis/icons/bigmedal.png"),
    ("teams",          "assets/minecraft/textures/guis/icons/teams.png"),
    ("tags",           "assets/minecraft/textures/guis/icons/tags.png"),
    ("skills",         "assets/minecraft/textures/guis/icons/skills.png"),
    ("jobs",           "assets/minecraft/textures/guis/icons/jobs.png"),
    ("dailyrewards",   "assets/minecraft/textures/guis/icons/dailyrewards.png"),
    ("weaponskins",    "assets/minecraft/textures/guis/icons/weaponskins.png"),
    ("warps",          "assets/minecraft/textures/guis/icons/warps.png"),
    ("rtp",            "assets/minecraft/textures/guis/icons/rtp.png"),
    ("farming",        "assets/minecraft/textures/guis/icons/farming.png"),
    ("dungeon",        "assets/minecraft/textures/guis/icons/dungeon.png"),
    ("quests",         "assets/minecraft/textures/guis/icons/quests.png"),
    ("user",           "extra:ic16_user"),
    ("deliveries",     "assets/minecraft/textures/guis/icons/deliveries.png"),
    ("pw",             "assets/minecraft/textures/guis/icons/pw.png"),
    ("gear",           "extra:ic16_gear"),
    ("rewards",        "assets/minecraft/textures/guis/icons/rewards.png"),
    ("plot",           "assets/minecraft/textures/guis/icons/plot.png"),
    ("kits",           "assets/minecraft/textures/guis/icons/kits.png"),
    ("npc",            "assets/minecraft/textures/guis/icons/npc.png"),
    ("help",           "assets/minecraft/textures/guis/icons/help.png"),
    ("crown",          "extra:ic16_crown"),
    ("shop",           "assets/minecraft/textures/guis/icons/shop.png"),
    ("auction",        "assets/minecraft/textures/guis/icons/auction.png"),
    ("leaderboards",   "assets/minecraft/textures/guis/icons/leaderboards.png"),
    ("enchantedbook",  "assets/minecraft/textures/guis/icons/enchantedbook.png"),
    ("mines",          "assets/minecraft/textures/guis/icons/mines.png"),
    ("store",          "assets/minecraft/textures/guis/icons/store.png"),
    ("weekendgrinder", "assets/minecraft/textures/guis/icons/weekendgrinder.png"),
    ("nether",         "extra:ic16_nether"),
    ("cont_na",        "extra:ic16_cont_na"),
    ("cont_sa",        "extra:ic16_cont_sa"),
    ("cont_eu",        "extra:ic16_cont_eu"),
    ("cont_af",        "extra:ic16_cont_af"),
    ("cont_as",        "extra:ic16_cont_as"),
    ("cont_au",        "extra:ic16_cont_au"),
]

# Bedrock JSON UI tags (strictly valid Minecraft formatting code pairs)
TAG_PROFILE_BASE = "\u00a7b\u00a7c\u00a7e\u00a7p"
TAG_PROFILE_CARD = "\u00a7b\u00a7c\u00a7e\u00a7p\u00a71"
TAG_MENU_BASE    = "\u00a7b\u00a7c\u00a7e\u00a7m"
TAG_HUB_MENU_P1  = "\u00a7b\u00a7c\u00a7e\u00a7m\u00a71"
TAG_HUB_MENU_P2  = "\u00a7b\u00a7c\u00a7e\u00a7m\u00a72"
TAG_HUB_RTP_P1   = "\u00a7b\u00a7c\u00a7e\u00a7m\u00a73"
TAG_HUB_RTP_P2   = "\u00a7b\u00a7c\u00a7e\u00a7m\u00a74"
TAG_MAP          = "\u00a7b\u00a7c\u00a7e\u00a7w"
TAG_CONFIRM      = "\u00a7b\u00a7c\u00a7e\u00a7k"
TAG_FORM         = "\u00a7b\u00a7c\u00a7e\u00a7f"

# Button marker tags
ACC_GREEN = "\u00a71\u00a7a"
ACC_BLUE  = "\u00a71\u00a7b"
ACC_AMBER = "\u00a71\u00a76"
ACC_DIS   = "\u00a71\u00a78"
TAB_TAG   = "\u00a71\u00a79"
TAB_ACT   = "\u00a71\u00a79\u00a71\u00a7f"
EMPTY_TAG = "\u00a78\u00a70"


def png_bytes(img: Image.Image) -> bytes:
    buf = io.BytesIO()
    img.convert("RGBA").save(buf, format="PNG", optimize=True)
    return buf.getvalue()


def json_bytes(obj: object) -> bytes:
    return json.dumps(obj, ensure_ascii=False, indent=2).encode("utf-8")


def add_hover_rim(img: Image.Image, rim=(255, 255, 255, 255), tint_alpha: int = 20) -> Image.Image:
    out = img.convert("RGBA").copy()
    w, h = out.size
    ov = Image.new("RGBA", (w, h), (255, 255, 255, tint_alpha))
    out = Image.alpha_composite(out, ov)
    d = ImageDraw.Draw(out)
    d.rectangle([0, 0, w - 1, h - 1], outline=rim)
    return out


def make_pressed_variant(img: Image.Image) -> Image.Image:
    out = img.convert("RGBA").copy()
    r, g, b, a = out.split()
    rgb = Image.merge("RGB", (r, g, b))
    rgb = ImageEnhance.Brightness(rgb).enhance(0.82)
    out = Image.merge("RGBA", (*rgb.split(), a))
    # Shift down slightly by 1px top darkening
    d = ImageDraw.Draw(out)
    w, h = out.size
    d.rectangle([0, 0, w - 1, h - 1], outline=(10, 10, 11, 255))
    return out


def build_tile_variants(w: int, h: int, prefix: str, out: dict[str, bytes]) -> None:
    for v in ("std", "ready", "feat", "dis"):
        base = ore.make_tile(w, h, v)
        out[f"textures/celestiaui/{prefix}_{v}.png"] = png_bytes(base)
        if v == "dis":
            out[f"textures/celestiaui/{prefix}_{v}_hover.png"] = png_bytes(base)
            out[f"textures/celestiaui/{prefix}_{v}_pressed.png"] = png_bytes(base)
        else:
            out[f"textures/celestiaui/{prefix}_{v}_hover.png"] = png_bytes(add_hover_rim(base, (240, 240, 244, 255), 18))
            out[f"textures/celestiaui/{prefix}_{v}_pressed.png"] = png_bytes(make_pressed_variant(base))


def load_nautical_assets() -> tuple[dict[str, Image.Image], dict[str, Image.Image]]:
    if not NAUTICAL_ZIP.exists():
        raise FileNotFoundError(f"Missing Nautical v13 zip: {NAUTICAL_ZIP}")
    extra = ore.make_extra_nautical_icons()
    icons: dict[str, Image.Image] = {}
    art: dict[str, Image.Image] = {}
    with zipfile.ZipFile(NAUTICAL_ZIP) as z:
        for key, ref in ICON_KEYS:
            if ref.startswith("extra:"):
                name = ref.split(":", 1)[1]
                im = extra[name].convert("RGBA")
            else:
                im = Image.open(io.BytesIO(z.read(ref))).convert("RGBA")
            # Normalize to crisp 16x16 canvas centered (handles 15x16, 17x16 cleanly)
            if im.size != (16, 16):
                canvas = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
                if im.width > 16 or im.height > 16:
                    im = im.resize((min(16, im.width), min(16, im.height)), Image.Resampling.NEAREST)
                canvas.alpha_composite(im, ((16 - im.width) // 2, (16 - im.height) // 2))
                im = canvas
            icons[key] = im

        for key, ref in [
            ("earthrtp", "assets/minecraft/textures/guis/menus/earth/earthrtp.png"),
            ("earthdim", "assets/minecraft/textures/guis/menus/earth/earthminingnetherend.png"),
            ("logo", "assets/minecraft/textures/celestiaearth/logo.png"),
        ]:
            art[key] = Image.open(io.BytesIO(z.read(ref))).convert("RGBA")

        for nm, fref, _adv, ih in ore.JAVA_KPI_MICRO_8:
            # fref = "minecraft:guis/icons/money.png"
            path = "assets/minecraft/textures/" + fref.split(":", 1)[1]
            art[f"kpi_{nm}"] = Image.open(io.BytesIO(z.read(path))).convert("RGBA")

    return icons, art


def build_textures() -> dict[str, bytes]:
    tex: dict[str, bytes] = {}
    icons, art = load_nautical_assets()

    # Save all 38 16x16 icons self-contained inside the pack
    for key, im in icons.items():
        tex[f"textures/celestiaui/icons/{key}.png"] = png_bytes(im)

    # 1. Pre-baked 576x296 Ore UI Dark sheets (exact pixel match to Java!)
    # Hub Earth Map (Menu p1 & EarthRTP p1)
    hub_frame_open = ore.make_hub_sheet(transparent_viewport=True)
    sheet_hub_map = Image.new("RGBA", (576, 296), (0, 0, 0, 0))
    sheet_hub_map.alpha_composite(art["earthrtp"], (16, 25))
    sheet_hub_map.alpha_composite(hub_frame_open, (0, 0))
    tex["textures/celestiaui/sheet_hub_map.png"] = png_bytes(sheet_hub_map)

    # Hub Dimensions (EarthRTP p2)
    sheet_hub_dim = Image.new("RGBA", (576, 296), (0, 0, 0, 0))
    sheet_hub_dim.alpha_composite(art["earthdim"], (16, 20))
    sheet_hub_dim.alpha_composite(hub_frame_open, (0, 0))
    tex["textures/celestiaui/sheet_hub_dim.png"] = png_bytes(sheet_hub_dim)

    # Hub Logo (Menu p2)
    sheet_hub_logo = ore.make_hub_sheet(transparent_viewport=False)
    logo_small = art["logo"].resize((120, 37), Image.Resampling.LANCZOS)
    sheet_hub_logo.alpha_composite(logo_small, (44, 68))
    tex["textures/celestiaui/sheet_hub_logo.png"] = png_bytes(sheet_hub_logo)

    # Standalone 2x4 Grid (Map, Welcome, Vote, Guide, Teleport, Ranks)
    sheet_grid2 = ore.make_grid_sheet(two_page_tall=True)
    tex["textures/celestiaui/sheet_grid2.png"] = png_bytes(sheet_grid2)

    # Split View (Rules, Changelog, Top, GuideTopic, RankDetail, TPA List, ManageWaypoints)
    sheet_split = ore.make_split_sheet()
    tex["textures/celestiaui/sheet_split.png"] = png_bytes(sheet_split)

    # Profile Passport with baked 8 Nautical KPI micro-icons + 18x18 avatar icon
    sheet_profile = ore.make_profile_sheet()
    for k, (nm, _fref, _adv, _ih) in enumerate(ore.JAVA_KPI_MICRO_8):
        col = k % 2
        row = k // 2
        tx = 12 + col * 178
        ty = 102 + row * 36
        micro = art[f"kpi_{nm}"]
        mx = tx + 7 + (17 - micro.width) // 2
        my = ty + 5 + (17 - micro.height) // 2
        sheet_profile.alpha_composite(micro, (mx, my))
    # Clean crisp avatar inside 18x18 recessed frame at canvas (22, 48)
    sheet_profile.alpha_composite(icons["user"], (23, 49))
    tex["textures/celestiaui/sheet_profile.png"] = png_bytes(sheet_profile)

    # Confirm Modal (408x148)
    sheet_confirm = ore.make_confirm_sheet()
    tex["textures/celestiaui/sheet_confirm.png"] = png_bytes(sheet_confirm)

    # Custom Form Window (380x222)
    sheet_form = ore.make_ore_window(380, 222, has_footer=False)
    well_form = ore.make_ore_well(356, 178, fill=ore.WELL_BG, top_sh=ore.WELL_SHAD, bot_hi=ore.WELL_HI)
    sheet_form.alpha_composite(well_form, (12, 32))
    tex["textures/celestiaui/sheet_form.png"] = png_bytes(sheet_form)

    # 2. Tactile tiles & buttons
    build_tile_variants(174, 48, "tile_hub", tex)
    build_tile_variants(256, 48, "tile_wide", tex)

    # 3D Emerald & Slate CTAs (160x30)
    cta_g = ore.make_cta_green(160, 30)
    cta_s = ore.make_cta_slate(160, 30)
    tex["textures/celestiaui/cta_green.png"] = png_bytes(cta_g)
    tex["textures/celestiaui/cta_green_hover.png"] = png_bytes(add_hover_rim(cta_g, (235, 255, 232, 255), 22))
    tex["textures/celestiaui/cta_green_pressed.png"] = png_bytes(make_pressed_variant(cta_g))
    tex["textures/celestiaui/cta_slate.png"] = png_bytes(cta_s)
    tex["textures/celestiaui/cta_slate_hover.png"] = png_bytes(add_hover_rim(cta_s, (240, 240, 244, 255), 18))
    tex["textures/celestiaui/cta_slate_pressed.png"] = png_bytes(make_pressed_variant(cta_s))

    # Footer / Dialog button (for bottom Tutup & custom form submit)
    btn_close_bottom = ore.make_ore_slab(120, 18, ore.TILE_FACE, ore.TILE_TOP, ore.TILE_LEFT, ore.TILE_RIGHT, ore.TILE_LIP, lip_h=1)
    tex["textures/celestiaui/btn_tutup.png"] = png_bytes(btn_close_bottom)
    tex["textures/celestiaui/btn_tutup_hover.png"] = png_bytes(add_hover_rim(btn_close_bottom, (240, 240, 244, 255), 20))
    tex["textures/celestiaui/btn_tutup_pressed.png"] = png_bytes(make_pressed_variant(btn_close_bottom))

    # Header Tabs (50x18)
    tab_idle = ore.make_tab(False, 50, 18)
    tab_act = ore.make_tab(True, 50, 18)
    tex["textures/celestiaui/tab_idle.png"] = png_bytes(tab_idle)
    tex["textures/celestiaui/tab_idle_hover.png"] = png_bytes(add_hover_rim(tab_idle, (220, 222, 226, 255), 18))
    tex["textures/celestiaui/tab_active.png"] = png_bytes(tab_act)

    # Close [X] (18x18)
    tex["textures/celestiaui/btn_close.png"] = png_bytes(ore.make_close_btn(18, "default"))
    tex["textures/celestiaui/btn_close_hover.png"] = png_bytes(ore.make_close_btn(18, "hover"))
    tex["textures/celestiaui/btn_close_pressed.png"] = png_bytes(ore.make_close_btn(18, "pressed"))

    # Footer pagination arrows (20x16)
    for side in ("left", "right"):
        short = "l" if side == "left" else "r"
        on = ore.make_pg_btn(side, True)
        off = ore.make_pg_btn(side, False)
        tex[f"textures/celestiaui/pg_{short}_on.png"] = png_bytes(on)
        tex[f"textures/celestiaui/pg_{short}_on_hover.png"] = png_bytes(add_hover_rim(on, (240, 240, 244, 255), 22))
        tex[f"textures/celestiaui/pg_{short}_on_pressed.png"] = png_bytes(make_pressed_variant(on))
        tex[f"textures/celestiaui/pg_{short}_off.png"] = png_bytes(off)

    # Profile right action button (192x32)
    pbtn = ore.make_profile_action_btn(192, 32)
    tex["textures/celestiaui/pbtn_std.png"] = png_bytes(pbtn)
    tex["textures/celestiaui/pbtn_std_hover.png"] = png_bytes(add_hover_rim(pbtn, (240, 240, 244, 255), 20))
    tex["textures/celestiaui/pbtn_std_pressed.png"] = png_bytes(make_pressed_variant(pbtn))

    # Split view right rows (192x23)
    for nm, act in (("std", False), ("act", True)):
        r = ore.make_split_row(192, 23, act)
        tex[f"textures/celestiaui/row_{nm}.png"] = png_bytes(r)
        tex[f"textures/celestiaui/row_{nm}_hover.png"] = png_bytes(add_hover_rim(r, (245, 245, 248, 255), 18))
        tex[f"textures/celestiaui/row_{nm}_pressed.png"] = png_bytes(make_pressed_variant(r))

    # Status dots & scrollbar
    tex["textures/celestiaui/dot_online.png"] = png_bytes(ore.make_status_dot(True))
    tex["textures/celestiaui/dot_offline.png"] = png_bytes(ore.make_status_dot(False))
    tex["textures/celestiaui/scroll_track.png"] = png_bytes(Image.new("RGBA", (4, 4), (16, 17, 19, 255)))
    tex["textures/celestiaui/scroll_thumb.png"] = png_bytes(Image.new("RGBA", (4, 4), (92, 95, 102, 255)))

    # Solid 1x1 backdrop dimmer & transparent helper
    tex["textures/celestiaui/backdrop.png"] = png_bytes(Image.new("RGBA", (4, 4), (10, 10, 12, 185)))
    tex["textures/celestiaui/empty.png"] = png_bytes(Image.new("RGBA", (2, 2), (0, 0, 0, 0)))

    # Custom form CTA buttons (9-sliceable)
    c_on = ore.make_cta_green(24, 24)
    c_h = add_hover_rim(c_on, (235, 255, 232, 255), 22)
    c_p = make_pressed_variant(c_on)
    tex["textures/celestiaui/btn_cta.png"] = png_bytes(c_on)
    tex["textures/celestiaui/btn_cta_hover.png"] = png_bytes(c_h)
    tex["textures/celestiaui/btn_cta_pressed.png"] = png_bytes(c_p)

    # 9-slice metadata for custom_form button & tutup button
    for nm in ("btn_cta", "btn_cta_hover", "btn_cta_pressed"):
        tex[f"textures/celestiaui/{nm}.json"] = json_bytes({"nineslice_size": 4, "base_size": [24, 24]})

    # Pack icon
    tex["pack_icon.png"] = png_bytes(ore.make_pack_icon(64))
    return tex


# ---------------------------------------------------------------------------
# Bedrock JSON UI helpers (fixed-index collection_index — zero wrapping!)
# ---------------------------------------------------------------------------
def _expr_contains(haystack: str, needle: str) -> str:
    return f"(not (({haystack} - '{needle}') = {haystack}))"


def _expr_excludes(haystack: str, *needles: str) -> str:
    chain = "".join(f" - '{n}'" for n in needles)
    return f"(({haystack}{chain}) = {haystack})"


def _title_vis(include: str | None = None, excludes: tuple[str, ...] = ()) -> list[dict]:
    parts = []
    if include:
        parts.append(_expr_contains("#title_text", include))
    if excludes:
        parts.append(_expr_excludes("#title_text", *excludes))
    expr = parts[0] if len(parts) == 1 else f"({' and '.join(parts)})"
    return [
        {"binding_name": "#title_text"},
        {"binding_type": "view", "source_property_name": expr, "target_property_name": "#visible"},
    ]


def _btn_text_bindings(expr: str) -> list[dict]:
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


def _btn_mappings() -> list[dict]:
    return [
        {"from_button_id": "button.menu_select", "to_button_id": "button.form_button_click", "mapping_type": "pressed"},
        {"from_button_id": "button.menu_ok", "to_button_id": "button.form_button_click", "mapping_type": "focused"},
    ]


def _exit_mappings() -> list[dict]:
    return [
        {"from_button_id": "button.menu_select", "to_button_id": "button.menu_exit", "mapping_type": "pressed"},
        {"from_button_id": "button.menu_ok", "to_button_id": "button.menu_exit", "mapping_type": "focused"},
    ]


def _backdrop() -> dict:
    return {
        "backdrop": {
            "type": "image",
            "texture": "textures/celestiaui/backdrop",
            "size": ["100%", "100%"],
            "layer": 1,
        }
    }


def _close_btn(x: int = 412, y: int = 4, size: int = 14) -> dict:
    return {
        "close_btn": {
            "type": "button",
            "size": [size, size],
            "offset": [x, y],
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "layer": 24,
            "focus_enabled": True,
            "default_control": "default",
            "hover_control": "hover",
            "pressed_control": "pressed",
            "button_mappings": _exit_mappings(),
            "controls": [
                {"default": {"type": "image", "texture": "textures/celestiaui/btn_close", "size": ["100%", "100%"], "bilinear": True}},
                {"hover": {"type": "image", "texture": "textures/celestiaui/btn_close_hover", "size": ["100%", "100%"], "bilinear": True}},
                {"pressed": {"type": "image", "texture": "textures/celestiaui/btn_close_pressed", "size": ["100%", "100%"], "bilinear": True}},
            ],
        }
    }


def _tutup_btn(offset_y: int = 113, w: int = 92, h: int = 14) -> dict:
    def _state(tex: str, dy: int = 0) -> dict:
        return {
            "type": "image",
            "texture": f"textures/celestiaui/{tex}",
            "size": ["100%", "100%"],
            "bilinear": True,
            "controls": [
                {
                    "lbl": {
                        "type": "label",
                        "text": "Tutup",
                        "color": [0.95, 0.94, 0.91],
                        "font_scale_factor": 0.65,
                        "shadow": True,
                        "text_alignment": "center",
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "offset": [0, dy],
                        "layer": 2,
                    }
                }
            ],
        }

    return {
        "bottom_tutup_btn": {
            "type": "button",
            "size": [w, h],
            "offset": [0, offset_y],
            "anchor_from": "center",
            "anchor_to": "center",
            "layer": 20,
            "focus_enabled": True,
            "default_control": "default",
            "hover_control": "hover",
            "pressed_control": "pressed",
            "button_mappings": _exit_mappings(),
            "controls": [
                {"default": _state("btn_tutup", 0)},
                {"hover": _state("btn_tutup_hover", 0)},
                {"pressed": _state("btn_tutup_pressed", 1)},
            ],
        }
    }


def _header_title(w: int = 230) -> dict:
    return {
        "header_title": {
            "type": "label",
            "text": "#title_text",
            "color": [0.97, 0.97, 0.98],
            "font_scale_factor": 0.78,
            "shadow": True,
            "text_alignment": "left",
            "size": [w, 14],
            "offset": [11, 6],
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "layer": 18,
            "bindings": [{"binding_name": "#title_text"}],
        }
    }


def _tab_slot(name: str, btn_idx: int, x: int, y: int = 3, w: int = 37, h: int = 14) -> dict:
    def _tab_face(tex: str, txt_color: list[float], is_active: bool) -> dict:
        cond = _expr_contains("#form_button_text", TAB_ACT) if is_active else _expr_excludes("#form_button_text", TAB_ACT)
        return {
            "type": "image",
            "texture": f"textures/celestiaui/{tex}",
            "size": ["100%", "100%"],
            "bilinear": True,
            "bindings": _btn_text_bindings(cond),
            "controls": [
                {
                    "lbl": {
                        "type": "label",
                        "text": "#form_button_text",
                        "color": txt_color,
                        "font_scale_factor": 0.56,
                        "shadow": True,
                        "text_alignment": "center",
                        "size": ["100% - 4px", 10],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "offset": [0, 0 if is_active else -0.5],
                        "layer": 2,
                        "bindings": [
                            {
                                "binding_type": "collection",
                                "binding_collection_name": "form_buttons",
                                "binding_name": "#form_button_text",
                            }
                        ],
                    }
                }
            ],
        }

    return {
        name: {
            "type": "panel",
            "collection_name": "form_buttons",
            "size": [w, h],
            "offset": [x, y],
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "layer": 22,
            "controls": [
                {
                    f"btn_{name}": {
                        "type": "button",
                        "collection_index": btn_idx,
                        "size": [w, h],
                        "focus_enabled": True,
                        "default_control": "default",
                        "hover_control": "hover",
                        "pressed_control": "pressed",
                        "button_mappings": _btn_mappings(),
                        "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}],
                        "controls": [
                            {
                                "default": {
                                    "type": "panel",
                                    "size": ["100%", "100%"],
                                    "controls": [
                                        {"active_img": _tab_face("tab_active", [1.0, 1.0, 1.0], True)},
                                        {"idle_img": _tab_face("tab_idle", [0.76, 0.77, 0.80], False)},
                                    ],
                                }
                            },
                            {
                                "hover": {
                                    "type": "panel",
                                    "size": ["100%", "100%"],
                                    "controls": [
                                        {"active_img": _tab_face("tab_active", [1.0, 1.0, 1.0], True)},
                                        {"idle_img": _tab_face("tab_idle_hover", [1.0, 1.0, 1.0], False)},
                                    ],
                                }
                            },
                            {
                                "pressed": {
                                    "type": "panel",
                                    "size": ["100%", "100%"],
                                    "controls": [
                                        {"active_img": _tab_face("tab_active", [0.92, 0.92, 0.95], True)},
                                        {"idle_img": _tab_face("tab_idle_hover", [0.85, 0.86, 0.88], False)},
                                    ],
                                }
                            },
                        ],
                    }
                }
            ],
        }
    }


def _nav_tabs(start_idx: int) -> list[dict]:
    out = []
    for i in range(4):
        out.append(_tab_slot(f"tab_{i}", start_idx + i, x=256 + i * 39, y=4, w=37, h=14))
    return out


def _pg_button(name: str, side: str, btn_idx: int, x: int, y: int) -> dict:
    short = "l" if side == "left" else "r"
    on_vis = _expr_excludes("#form_button_text", EMPTY_TAG)
    off_vis = _expr_contains("#form_button_text", EMPTY_TAG)

    def _state(tex_on: str) -> dict:
        return {
            "type": "panel",
            "size": ["100%", "100%"],
            "controls": [
                {"on": {"type": "image", "texture": f"textures/celestiaui/{tex_on}", "size": ["100%", "100%"], "bilinear": True, "bindings": _btn_text_bindings(on_vis)}},
                {"off": {"type": "image", "texture": f"textures/celestiaui/pg_{short}_off", "size": ["100%", "100%"], "bilinear": True, "bindings": _btn_text_bindings(off_vis)}},
            ],
        }

    return {
        name: {
            "type": "panel",
            "collection_name": "form_buttons",
            "size": [15, 12],
            "offset": [x, y],
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "layer": 20,
            "controls": [
                {
                    f"btn_{name}": {
                        "type": "button",
                        "collection_index": btn_idx,
                        "size": [15, 12],
                        "focus_enabled": True,
                        "default_control": "default",
                        "hover_control": "hover",
                        "pressed_control": "pressed",
                        "button_mappings": _btn_mappings(),
                        "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}],
                        "controls": [
                            {"default": _state(f"pg_{short}_on")},
                            {"hover": _state(f"pg_{short}_on_hover")},
                            {"pressed": _state(f"pg_{short}_on_pressed")},
                        ],
                    }
                }
            ],
        }
    }


def _tile_button(name: str, btn_idx: int, x: int, y: int, w: int, h: int, prefix: str, icon_x: int, icon_sz: int, text_x: int, text_w: int, font_scale: float) -> dict:
    vis_not_empty = _expr_excludes("#form_button_text", EMPTY_TAG)

    def _variant_bg(suffix: str, expr: str) -> dict:
        return {
            f"bg_{suffix}": {
                "type": "image",
                "texture": f"textures/celestiaui/{prefix}_{suffix}",
                "size": ["100%", "100%"],
                "bilinear": True,
                "layer": 1,
                "bindings": _btn_text_bindings(expr),
            }
        }

    def _state(mode: str, dy: float = 0.0) -> dict:
        suf = "" if mode == "default" else f"_{mode}"
        return {
            "type": "panel",
            "size": ["100%", "100%"],
            "controls": [
                _variant_bg(f"std{suf}", _expr_excludes("#form_button_text", ACC_DIS, ACC_GREEN, ACC_AMBER)),
                _variant_bg(f"ready{suf}", _expr_contains("#form_button_text", ACC_GREEN)),
                _variant_bg(f"feat{suf}", _expr_contains("#form_button_text", ACC_AMBER)),
                _variant_bg(f"dis{suf}", _expr_contains("#form_button_text", ACC_DIS)),
                {
                    "tile_icon": {
                        "type": "image",
                        "size": [icon_sz, icon_sz],
                        "offset": [icon_x, dy - 1],
                        "anchor_from": "left_middle",
                        "anchor_to": "left_middle",
                        "bilinear": False,
                        "layer": 4,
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
                {
                    "tile_label": {
                        "type": "label",
                        "text": "#form_button_text",
                        "color": [0.96, 0.96, 0.97],
                        "font_scale_factor": font_scale,
                        "line_padding": 1.5,
                        "shadow": True,
                        "text_alignment": "left",
                        "size": [text_w, h - 8],
                        "offset": [text_x, dy - 0.5],
                        "anchor_from": "left_middle",
                        "anchor_to": "left_middle",
                        "layer": 5,
                        "bindings": [
                            {
                                "binding_type": "collection",
                                "binding_collection_name": "form_buttons",
                                "binding_name": "#form_button_text",
                            }
                        ],
                    }
                },
            ],
        }

    return {
        name: {
            "type": "panel",
            "collection_name": "form_buttons",
            "size": [w, h],
            "offset": [x, y],
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "layer": 16,
            "controls": [
                {
                    f"btn_{name}": {
                        "type": "button",
                        "collection_index": btn_idx,
                        "size": [w, h],
                        "focus_enabled": True,
                        "default_control": "default",
                        "hover_control": "hover",
                        "pressed_control": "pressed",
                        "button_mappings": _btn_mappings(),
                        "bindings": [
                            {"binding_type": "collection_details", "binding_collection_name": "form_buttons"},
                            *_btn_text_bindings(vis_not_empty),
                        ],
                        "controls": [
                            {"default": _state("default", 0.0)},
                            {"hover": _state("hover", 0.0)},
                            {"pressed": _state("pressed", 0.8)},
                        ],
                    }
                }
            ],
        }
    }


def _cta_btn(name: str, btn_idx: int, x: int, y: int, w: int, h: int, green: bool = True) -> dict:
    base = "cta_green" if green else "cta_slate"

    def _state(tex: str, dy: float = 0.0) -> dict:
        return {
            "type": "image",
            "texture": f"textures/celestiaui/{tex}",
            "size": ["100%", "100%"],
            "bilinear": True,
            "controls": [
                {
                    "lbl": {
                        "type": "label",
                        "text": "#form_button_text",
                        "color": [0.99, 0.99, 0.99],
                        "font_scale_factor": 0.67,
                        "shadow": True,
                        "text_alignment": "center",
                        "size": ["100% - 8px", 12],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "offset": [0, dy - 0.5],
                        "layer": 2,
                        "bindings": [
                            {
                                "binding_type": "collection",
                                "binding_collection_name": "form_buttons",
                                "binding_name": "#form_button_text",
                            }
                        ],
                    }
                }
            ],
        }

    return {
        name: {
            "type": "panel",
            "collection_name": "form_buttons",
            "size": [w, h],
            "offset": [x, y],
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "layer": 18,
            "controls": [
                {
                    f"btn_{name}": {
                        "type": "button",
                        "collection_index": btn_idx,
                        "size": [w, h],
                        "focus_enabled": True,
                        "default_control": "default",
                        "hover_control": "hover",
                        "pressed_control": "pressed",
                        "button_mappings": _btn_mappings(),
                        "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}],
                        "controls": [
                            {"default": _state(base, 0.0)},
                            {"hover": _state(f"{base}_hover", 0.0)},
                            {"pressed": _state(f"{base}_pressed", 0.8)},
                        ],
                    }
                }
            ],
        }
    }


def _static_lbl(name: str, text: str, x: int, y: int, w: int, h: int, color: list[float], scale: float, align: str = "left", anchor: str = "top_left") -> dict:
    return {
        name: {
            "type": "label",
            "text": text,
            "color": color,
            "font_scale_factor": scale,
            "shadow": True,
            "text_alignment": align,
            "size": [w, h],
            "offset": [x, y],
            "anchor_from": anchor,
            "anchor_to": anchor,
            "layer": 14,
        }
    }


def _make_hub_screen(
    tag: str,
    sheet_tex: str,
    hero_title: str,
    hero_desc1: str,
    hero_desc2: str,
    hero_status: str,
    status_online: bool,
    green_cta: bool,
    section_label: str,
    page_top_label: str,
    page_bot_label: str,
) -> dict:
    # Fixed button contract:
    #   [0]     = Hero CTA button
    #   [1..8]  = 8 tile buttons (2 cols x 4 rows)
    #   [9]     = Prev page '<'
    #   [10]    = Next page '>'
    #   [11..14]= Top-right 4 nav tab pills (Menu, Profil, Peta, Atur)
    controls: list[dict] = [
        _header_title(230),
        *_nav_tabs(11),
        _close_btn(412, 4, 14),
        # Left Hero texts
        _static_lbl("hero_title", f"\u00a7l{hero_title}", 18, 100, 120, 12, [0.97, 0.97, 0.98], 0.72),
        _static_lbl("hero_d1", hero_desc1, 18, 114, 120, 10, [0.84, 0.83, 0.80], 0.56),
        _static_lbl("hero_d2", hero_desc2, 18, 124, 120, 10, [0.58, 0.59, 0.62], 0.54),
        {
            "hero_dot": {
                "type": "image",
                "texture": "textures/celestiaui/dot_online" if status_online else "textures/celestiaui/dot_offline",
                "size": [4, 4],
                "offset": [18, 140],
                "anchor_from": "top_left",
                "anchor_to": "top_left",
                "bilinear": False,
                "layer": 14,
            }
        },
        _static_lbl(
            "hero_status",
            hero_status,
            25, 137, 113, 10,
            [0.37, 0.78, 0.42] if status_online else [0.86, 0.46, 0.46],
            0.55,
        ),
        _cta_btn("hero_cta", 0, x=18, y=161, w=120, h=23, green=green_cta),
        # Right 2x4 section header
        _static_lbl("section_hdr", section_label, 156, 26, 170, 10, [0.62, 0.63, 0.66], 0.53),
        _static_lbl("page_top_hdr", page_top_label, -9, 26, 80, 10, [0.49, 0.50, 0.53], 0.53, align="right", anchor="top_right"),
    ]

    # Exact 2x4 tile positions (matching Java 208+col*182, 48+row*54 at 0.75x)
    for i in range(8):
        col = i % 2
        row = i // 2
        tx = 156 + col * 136
        ty = round((48 + row * 54) * 0.75)
        controls.append(
            _tile_button(
                f"hub_tile_{i}",
                btn_idx=1 + i,
                x=tx, y=ty, w=131, h=36,
                prefix="tile_hub",
                icon_x=9, icon_sz=16,
                text_x=32, text_w=93,
                font_scale=0.55,
            )
        )

    # Footer strip (Java y=264..296 -> 198..222)
    controls.extend([
        {
            "footer_user_ic": {
                "type": "image",
                "texture": "textures/celestiaui/icons/user",
                "size": [10, 10],
                "offset": [10, 204],
                "anchor_from": "top_left",
                "anchor_to": "top_left",
                "bilinear": False,
                "layer": 15,
            }
        },
        {
            "footer_text": {
                "type": "label",
                "text": "#form_text",
                "color": [0.80, 0.80, 0.82],
                "font_scale_factor": 0.57,
                "shadow": True,
                "text_alignment": "left",
                "size": [332, 12],
                "offset": [24, 204],
                "anchor_from": "top_left",
                "anchor_to": "top_left",
                "layer": 15,
                "bindings": [{"binding_name": "#form_text"}],
            }
        },
        _pg_button("pg_prev", "left", 9, x=366, y=204),
        _static_lbl("pg_label", page_bot_label, 382, 205, 25, 10, [0.64, 0.65, 0.68], 0.54, align="center"),
        _pg_button("pg_next", "right", 10, x=408, y=204),
    ])

    return {
        "type": "panel",
        "size": ["100%", "100%"],
        "bindings": _title_vis(include=tag),
        "controls": [
            _backdrop(),
            {
                "sheet": {
                    "type": "image",
                    "texture": f"textures/celestiaui/{sheet_tex}",
                    "size": [432, 222],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "offset": [0, -7],
                    "bilinear": True,
                    "layer": 2,
                    "controls": controls,
                }
            },
            _tutup_btn(offset_y=113, w=92, h=14),
        ],
    }


def _make_wide_grid_screen(include_tag: str, excludes: tuple[str, ...] = ()) -> dict:
    # Fixed button contract:
    #   [0..7]  = 8 wide 2x4 tile buttons
    #   [8]     = Prev page '<'
    #   [9]     = Next page '>'
    #   [10..13]= Top-right 4 nav tab pills
    controls: list[dict] = [
        _header_title(230),
        *_nav_tabs(10),
        _close_btn(412, 4, 14),
    ]
    for i in range(8):
        col = i % 2
        row = i // 2
        tx = 9 + col * 222
        ty = round((48 + row * 54) * 0.75)
        controls.append(
            _tile_button(
                f"wide_tile_{i}",
                btn_idx=i,
                x=tx, y=ty, w=192, h=36,
                prefix="tile_wide",
                icon_x=9, icon_sz=16,
                text_x=34, text_w=144,
                font_scale=0.58,
            )
        )
    controls.extend([
        {
            "footer_text": {
                "type": "label",
                "text": "#form_text",
                "color": [0.76, 0.77, 0.80],
                "font_scale_factor": 0.54,
                "shadow": True,
                "text_alignment": "left",
                "size": [348, 16],
                "offset": [10, 202],
                "anchor_from": "top_left",
                "anchor_to": "top_left",
                "layer": 15,
                "bindings": [{"binding_name": "#form_text"}],
            }
        },
        _pg_button("pg_prev", "left", 8, x=370, y=204),
        _pg_button("pg_next", "right", 9, x=406, y=204),
    ])
    return {
        "type": "panel",
        "size": ["100%", "100%"],
        "bindings": _title_vis(include=include_tag, excludes=excludes),
        "controls": [
            _backdrop(),
            {
                "sheet": {
                    "type": "image",
                    "texture": "textures/celestiaui/sheet_grid2",
                    "size": [432, 222],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "offset": [0, -7],
                    "bilinear": True,
                    "layer": 2,
                    "controls": controls,
                }
            },
            _tutup_btn(offset_y=113, w=92, h=14),
        ],
    }


def _profile_action_btn(name: str, btn_idx: int, y: int) -> dict:
    vis = _expr_excludes("#form_button_text", EMPTY_TAG)

    def _state(tex: str, dy: float = 0.0) -> dict:
        return {
            "type": "image",
            "texture": f"textures/celestiaui/{tex}",
            "size": ["100%", "100%"],
            "bilinear": True,
            "controls": [
                {
                    "icon": {
                        "type": "image",
                        "size": [14, 14],
                        "offset": [7, dy],
                        "anchor_from": "left_middle",
                        "anchor_to": "left_middle",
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
                {
                    "lbl": {
                        "type": "label",
                        "text": "#form_button_text",
                        "color": [0.96, 0.96, 0.97],
                        "font_scale_factor": 0.53,
                        "line_padding": 0.8,
                        "shadow": True,
                        "text_alignment": "left",
                        "size": [112, 20],
                        "offset": [25, dy - 0.5],
                        "anchor_from": "left_middle",
                        "anchor_to": "left_middle",
                        "layer": 3,
                        "bindings": [
                            {
                                "binding_type": "collection",
                                "binding_collection_name": "form_buttons",
                                "binding_name": "#form_button_text",
                            }
                        ],
                    }
                },
            ],
        }

    return {
        name: {
            "type": "panel",
            "collection_name": "form_buttons",
            "size": [144, 24],
            "offset": [279, y],
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "layer": 16,
            "controls": [
                {
                    f"btn_{name}": {
                        "type": "button",
                        "collection_index": btn_idx,
                        "size": [144, 24],
                        "focus_enabled": True,
                        "default_control": "default",
                        "hover_control": "hover",
                        "pressed_control": "pressed",
                        "button_mappings": _btn_mappings(),
                        "bindings": [
                            {"binding_type": "collection_details", "binding_collection_name": "form_buttons"},
                            *_btn_text_bindings(vis),
                        ],
                        "controls": [
                            {"default": _state("pbtn_std", 0.0)},
                            {"hover": _state("pbtn_std_hover", 0.0)},
                            {"pressed": _state("pbtn_std_pressed", 0.8)},
                        ],
                    }
                }
            ],
        }
    }


def _make_profile_screen() -> dict:
    # Fixed button contract:
    #   [0..5]  = 6 right horizontal action buttons
    #   [6..13] = 8 KPI stat labels (non-clickable text wells!)
    #   [14..17]= 4 top-right nav tab pills
    controls: list[dict] = [
        _header_title(230),
        *_nav_tabs(14),
        _close_btn(412, 4, 14),
        _static_lbl("aksi_hdr", "AKSI CEPAT", 279, 26, 120, 10, [0.62, 0.63, 0.66], 0.53),
        # Identity text inside top-left hero card (x=9..270, y=27..72; avatar frame at 16..30,36..50)
        {
            "ident_text": {
                "type": "label",
                "text": "#form_text",
                "color": [0.95, 0.95, 0.96],
                "font_scale_factor": 0.57,
                "line_padding": 2.5,
                "shadow": True,
                "text_alignment": "left",
                "size": [228, 38],
                "offset": [36, 32],
                "anchor_from": "top_left",
                "anchor_to": "top_left",
                "layer": 15,
                "bindings": [{"binding_name": "#form_text"}],
            }
        },
        # Footer text
        _static_lbl("prof_footer", "Paspor CelestiaEarth  •  Statistik langsung dari server", 12, 205, 360, 10, [0.62, 0.63, 0.66], 0.54),
    ]
    # 8 KPI labels mapped onto baked Nautical icon wells (Java tx=12+col*178, ty=102+row*36 at 0.75x)
    for k in range(8):
        col = k % 2
        row = k // 2
        kx = round((12 + col * 178) * 0.75) + 23
        ky = round((102 + row * 36) * 0.75) + 2
        controls.append(
            {
                f"kpi_{k}": {
                    "type": "panel",
                    "collection_name": "form_buttons",
                    "size": [101, 17],
                    "offset": [kx, ky],
                    "anchor_from": "top_left",
                    "anchor_to": "top_left",
                    "layer": 15,
                    "controls": [
                        {
                            f"kpi_lbl_{k}": {
                                "type": "label",
                                "collection_index": 6 + k,
                                "text": "#form_button_text",
                                "color": [0.92, 0.93, 0.95],
                                "font_scale_factor": 0.52,
                                "line_padding": 0.6,
                                "shadow": True,
                                "text_alignment": "left",
                                "size": ["100%", "100%"],
                                "bindings": [
                                    {
                                        "binding_type": "collection",
                                        "binding_collection_name": "form_buttons",
                                        "binding_name": "#form_button_text",
                                    }
                                ],
                            }
                        }
                    ],
                }
            }
        )
    # 6 Right Action Buttons (Java y = 48 + r*36 at 0.75x)
    for r in range(6):
        controls.append(_profile_action_btn(f"pact_{r}", r, round((48 + r * 36) * 0.75)))

    return {
        "type": "panel",
        "size": ["100%", "100%"],
        "bindings": _title_vis(include=TAG_PROFILE_CARD),
        "controls": [
            _backdrop(),
            {
                "sheet": {
                    "type": "image",
                    "texture": "textures/celestiaui/sheet_profile",
                    "size": [432, 222],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "offset": [0, -7],
                    "bilinear": True,
                    "layer": 2,
                    "controls": controls,
                }
            },
            _tutup_btn(offset_y=113, w=92, h=14),
        ],
    }


def _split_row_btn(name: str, btn_idx: int, y: int) -> dict:
    vis = _expr_excludes("#form_button_text", EMPTY_TAG)

    def _bg(tex: str, expr: str) -> dict:
        return {
            "type": "image",
            "texture": f"textures/celestiaui/{tex}",
            "size": ["100%", "100%"],
            "bilinear": True,
            "layer": 1,
            "bindings": _btn_text_bindings(expr),
        }

    def _state(mode: str, dy: float = 0.0) -> dict:
        suf = "" if mode == "default" else f"_{mode}"
        return {
            "type": "panel",
            "size": ["100%", "100%"],
            "controls": [
                {"bg_std": _bg(f"row_std{suf}", _expr_excludes("#form_button_text", ACC_AMBER))},
                {"bg_act": _bg(f"row_act{suf}", _expr_contains("#form_button_text", ACC_AMBER))},
                {
                    "icon": {
                        "type": "image",
                        "size": [10, 10],
                        "offset": [6, dy],
                        "anchor_from": "left_middle",
                        "anchor_to": "left_middle",
                        "bilinear": False,
                        "layer": 3,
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
                {
                    "lbl": {
                        "type": "label",
                        "text": "#form_button_text",
                        "color": [0.92, 0.92, 0.94],
                        "font_scale_factor": 0.56,
                        "shadow": True,
                        "text_alignment": "left",
                        "size": [120, 12],
                        "offset": [20, dy - 0.5],
                        "anchor_from": "left_middle",
                        "anchor_to": "left_middle",
                        "layer": 4,
                        "bindings": [
                            {
                                "binding_type": "collection",
                                "binding_collection_name": "form_buttons",
                                "binding_name": "#form_button_text",
                            }
                        ],
                    }
                },
            ],
        }

    return {
        name: {
            "type": "panel",
            "collection_name": "form_buttons",
            "size": [144, 17],
            "offset": [279, y],
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "layer": 16,
            "controls": [
                {
                    f"btn_{name}": {
                        "type": "button",
                        "collection_index": btn_idx,
                        "size": [144, 17],
                        "focus_enabled": True,
                        "default_control": "default",
                        "hover_control": "hover",
                        "pressed_control": "pressed",
                        "button_mappings": _btn_mappings(),
                        "bindings": [
                            {"binding_type": "collection_details", "binding_collection_name": "form_buttons"},
                            *_btn_text_bindings(vis),
                        ],
                        "controls": [
                            {"default": _state("default", 0.0)},
                            {"hover": _state("hover", 0.0)},
                            {"pressed": _state("pressed", 0.6)},
                        ],
                    }
                }
            ],
        }
    }


def _scroll_panel(name: str, content_ref: str, size: list, offset: list, anchor: str = "top_left") -> dict:
    return {
        name: {
            "type": "scroll_view",
            "size": size,
            "offset": offset,
            "anchor_from": anchor,
            "anchor_to": anchor,
            "layer": 14,
            "scrollbar_track_image": "server_form.celestia_scroll_track",
            "scrollbar_box_image": "server_form.celestia_scroll_box",
            "scrollbar_size": [3, "100%"],
            "scrolling_content": content_ref,
        }
    }


def _make_split_screen() -> dict:
    # Fixed button contract:
    #   [0..7]  = up to 8 right-hand row buttons
    #   [8..11] = 4 top-right nav tab pills
    controls: list[dict] = [
        _header_title(230),
        *_nav_tabs(8),
        _close_btn(412, 4, 14),
        _scroll_panel("left_scroll", "server_form.celestia_split_text_content", [250, 158], [15, 32]),
        _static_lbl("split_footer", "Klik Tutup atau tombol [X] untuk menutup", 12, 205, 360, 10, [0.62, 0.63, 0.66], 0.54),
    ]
    for r in range(8):
        controls.append(_split_row_btn(f"srow_{r}", r, round((38 + r * 27) * 0.75)))

    return {
        "type": "panel",
        "size": ["100%", "100%"],
        "bindings": _title_vis(include=TAG_PROFILE_BASE, excludes=(TAG_PROFILE_CARD,)),
        "controls": [
            _backdrop(),
            {
                "sheet": {
                    "type": "image",
                    "texture": "textures/celestiaui/sheet_split",
                    "size": [432, 222],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "offset": [0, -7],
                    "bilinear": True,
                    "layer": 2,
                    "controls": controls,
                }
            },
            _tutup_btn(offset_y=113, w=92, h=14),
        ],
    }


def _make_confirm_screen() -> dict:
    return {
        "type": "panel",
        "size": ["100%", "100%"],
        "bindings": _title_vis(include=TAG_CONFIRM),
        "controls": [
            _backdrop(),
            {
                "sheet": {
                    "type": "image",
                    "texture": "textures/celestiaui/sheet_confirm",
                    "size": [306, 111],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "bilinear": True,
                    "layer": 2,
                    "controls": [
                        _header_title(260),
                        _close_btn(285, 3, 14),
                        {
                            "msg": {
                                "type": "label",
                                "text": "#form_text",
                                "color": [0.92, 0.92, 0.94],
                                "font_scale_factor": 0.62,
                                "line_padding": 2.0,
                                "shadow": True,
                                "text_alignment": "left",
                                "size": [278, 36],
                                "offset": [14, 30],
                                "anchor_from": "top_left",
                                "anchor_to": "top_left",
                                "layer": 14,
                                "bindings": [{"binding_name": "#form_text"}],
                            }
                        },
                        _cta_btn("confirm_yes", 0, x=12, y=77, w=137, h=22, green=True),
                        _cta_btn("confirm_no", 1, x=157, y=77, w=137, h=22, green=False),
                    ],
                }
            },
        ],
    }


def _make_custom_form_screen() -> dict:
    return {
        "type": "panel",
        "size": ["100%", "100%"],
        "bindings": _title_vis(include=TAG_FORM),
        "controls": [
            _backdrop(),
            {
                "sheet": {
                    "type": "image",
                    "texture": "textures/celestiaui/sheet_form",
                    "size": [380, 222],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "offset": [0, -7],
                    "bilinear": True,
                    "layer": 2,
                    "controls": [
                        _header_title(330),
                        _close_btn(360, 4, 14),
                        _scroll_panel("form_scroll", "server_form.celestia_custom_form_content", [346, 168], [17, 37]),
                    ],
                }
            },
            _tutup_btn(offset_y=113, w=92, h=14),
        ],
    }


def build_server_form_json() -> dict:
    all_long_tags = (TAG_PROFILE_BASE, TAG_MENU_BASE, TAG_MAP, TAG_CONFIRM)
    return {
        "namespace": "server_form",
        "celestia_scroll_track": {
            "type": "image",
            "texture": "textures/celestiaui/scroll_track",
            "size": [3, "100%"],
        },
        "celestia_scroll_box": {
            "type": "image",
            "texture": "textures/celestiaui/scroll_thumb",
            "size": [3, "100%"],
        },
        "celestia_split_text_content": {
            "type": "stack_panel",
            "orientation": "vertical",
            "size": ["100% - 6px", "100%c"],
            "controls": [
                {
                    "text": {
                        "type": "label",
                        "text": "#form_text",
                        "color": [0.89, 0.89, 0.91],
                        "font_scale_factor": 0.60,
                        "line_padding": 2.2,
                        "shadow": True,
                        "size": ["100%", "default"],
                        "bindings": [{"binding_name": "#form_text"}],
                    }
                },
                {"pad": {"type": "panel", "size": ["100%", 6]}},
            ],
        },
        "celestia_custom_form_content": {
            "type": "stack_panel",
            "orientation": "vertical",
            "size": ["100% - 6px", "100%c"],
            "controls": [
                {"generated_form@server_form.generated_contents": {}},
                {"gap": {"type": "panel", "size": ["100%", 6]}},
                {
                    "submit_button@common_buttons.light_text_button": {
                        "$pressed_button_name": "button.submit_custom_form",
                        "size": ["100%", 22],
                        "$button_text": "#submit_text",
                        "$button_text_binding_type": "global",
                        "$button_binding_condition": "once",
                        "$border_visible": False,
                        "$default_button_texture": "textures/celestiaui/btn_cta",
                        "$hover_button_texture": "textures/celestiaui/btn_cta_hover",
                        "$pressed_button_texture": "textures/celestiaui/btn_cta_pressed",
                        "$default_text_color": [0.98, 0.98, 0.98],
                        "$hover_text_color": [1.0, 1.0, 1.0],
                        "$pressed_text_color": [0.86, 0.86, 0.86],
                        "bindings": [
                            {
                                "binding_name": "#submit_button_visible",
                                "binding_name_override": "#visible",
                            }
                        ],
                    }
                },
                {"pad": {"type": "panel", "size": ["100%", 4]}},
            ],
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
                            "source_property_name": _expr_excludes("#title_text", *all_long_tags),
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
                            "source_property_name": _expr_excludes("#title_text", TAG_FORM),
                            "target_property_name": "#visible",
                        },
                    ],
                }
            ]
        },
        "main_screen_content": {
            "modifications": [
                {
                    "array_name": "controls",
                    "operation": "insert_back",
                    "value": [
                        {"celestia_long_form_root@server_form.celestia_long_form_root": {}},
                        {"celestia_custom_form_root@server_form.celestia_custom_form_root": {}},
                    ],
                }
            ]
        },
        "celestia_long_form_root": {
            "type": "panel",
            "size": ["100%", "100%"],
            "controls": [
                {
                    "hub_menu_p1": _make_hub_screen(
                        tag=TAG_HUB_MENU_P1,
                        sheet_tex="sheet_hub_map",
                        hero_title="Earth RTP",
                        hero_desc1="Jelajahi peta bumi",
                        hero_desc2="6 benua dan 3 dimensi",
                        hero_status="6 benua siap",
                        status_online=True,
                        green_cta=True,
                        section_label="FITUR SERVER",
                        page_top_label="Hal. 1 / 2",
                        page_bot_label="1 / 2",
                    )
                },
                {
                    "hub_menu_p2": _make_hub_screen(
                        tag=TAG_HUB_MENU_P2,
                        sheet_tex="sheet_hub_logo",
                        hero_title="CelestiaEarth",
                        hero_desc1="Rank Member ke King",
                        hero_desc2="Lihat keuntungan tier",
                        hero_status="6 rank tersedia",
                        status_online=True,
                        green_cta=True,
                        section_label="SOSIAL & LAINNYA",
                        page_top_label="Hal. 2 / 2",
                        page_bot_label="2 / 2",
                    )
                },
                {
                    "hub_rtp_p1": _make_hub_screen(
                        tag=TAG_HUB_RTP_P1,
                        sheet_tex="sheet_hub_map",
                        hero_title="Peta Bumi",
                        hero_desc1="Skala 24.000 x 12.000",
                        hero_desc2="Cooldown 1m per lokasi",
                        hero_status="Siap teleport",
                        status_online=True,
                        green_cta=False,
                        section_label="PILIH BENUA",
                        page_top_label="Hal. 1 / 2",
                        page_bot_label="1 / 2",
                    )
                },
                {
                    "hub_rtp_p2": _make_hub_screen(
                        tag=TAG_HUB_RTP_P2,
                        sheet_tex="sheet_hub_dim",
                        hero_title="Dimensi Lain",
                        hero_desc1="Mining, Nether, End",
                        hero_desc2="Dunia resource & loot",
                        hero_status="3 dimensi aktif",
                        status_online=True,
                        green_cta=False,
                        section_label="PILIH DIMENSI",
                        page_top_label="Hal. 2 / 2",
                        page_bot_label="2 / 2",
                    )
                },
                {"grid_map": _make_wide_grid_screen(TAG_MAP)},
                {"grid_menu": _make_wide_grid_screen(TAG_MENU_BASE, (TAG_HUB_MENU_P1, TAG_HUB_MENU_P2, TAG_HUB_RTP_P1, TAG_HUB_RTP_P2))},
                {"profile_passport": _make_profile_screen()},
                {"split_view": _make_split_screen()},
                {"confirm_modal": _make_confirm_screen()},
            ],
        },
        "celestia_custom_form_root": _make_custom_form_screen(),
    }


def render_hub_preview(out_path: Path, tex: dict[str, bytes], sheet_key: str, tiles: list[tuple[str, str, str]], hero: tuple[str, str, str, str, str, bool], page_idx: int, total_pages: int) -> None:
    """Composite a 2x (864x444) visual preview matching exact server_form.json geometry."""
    S = 2
    cw, ch = 640 * S, 360 * S
    canvas = Image.new("RGBA", (cw, ch), (24, 34, 48, 255))
    # Subtle outdoor sky/ground backdrop tint
    gd = ImageDraw.Draw(canvas)
    for y in range(ch):
        t = y / ch
        col = (int(42 - 18 * t), int(58 - 22 * t), int(78 - 30 * t), 255)
        gd.line([(0, y), (cw, y)], fill=col)
    ov = Image.new("RGBA", (cw, ch), (10, 10, 12, 185))
    canvas = Image.alpha_composite(canvas, ov)

    sx, sy = (640 - 432) // 2 * S, ((360 - 222) // 2 - 7) * S
    sheet = Image.open(io.BytesIO(tex[f"textures/celestiaui/{sheet_key}.png"])).convert("RGBA").resize((432 * S, 222 * S), Image.Resampling.LANCZOS)
    canvas.alpha_composite(sheet, (sx, sy))

    def load_font(sz: int):
        for p in ("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf"):
            if os.path.exists(p):
                return ImageFont.truetype(p, sz)
        return ImageFont.load_default()

    def load_reg(sz: int):
        for p in ("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf"):
            if os.path.exists(p):
                return ImageFont.truetype(p, sz)
        return ImageFont.load_default()

    f_title = load_font(12 * S)
    f_hero = load_font(11 * S)
    f_sub = load_reg(8 * S)
    f_tiny = load_reg(7 * S)
    f_tab = load_font(8 * S)
    f_t_t = load_font(8 * S)
    f_t_s = load_reg(7 * S)
    f_cta = load_font(9 * S)

    d = ImageDraw.Draw(canvas)
    # Header title & tabs
    d.text((sx + 11 * S, sy + 6 * S), "MENU CEPAT", fill=(247, 247, 249), font=f_title)
    for i, nm in enumerate(("Menu", "Profil", "Peta", "Atur")):
        tx = sx + (256 + i * 39) * S
        ty = sy + 4 * S
        tk = "tab_active" if i == 0 else "tab_idle"
        tim = Image.open(io.BytesIO(tex[f"textures/celestiaui/{tk}.png"])).convert("RGBA").resize((37 * S, 14 * S), Image.Resampling.NEAREST)
        canvas.alpha_composite(tim, (tx, ty))
        tw = d.textlength(nm, font=f_tab)
        d.text((tx + (37 * S - tw) / 2, ty + 2 * S), nm, fill=(255, 255, 255) if i == 0 else (190, 192, 198), font=f_tab)
    cx = Image.open(io.BytesIO(tex["textures/celestiaui/btn_close.png"])).convert("RGBA").resize((14 * S, 14 * S), Image.Resampling.NEAREST)
    canvas.alpha_composite(cx, (sx + 412 * S, sy + 4 * S))

    # Hero
    htitle, hd1, hd2, hstat, hcta, green = hero
    d.text((sx + 18 * S, sy + 100 * S), htitle, fill=(248, 248, 250), font=f_hero)
    d.text((sx + 18 * S, sy + 114 * S), hd1, fill=(214, 212, 206), font=f_sub)
    d.text((sx + 18 * S, sy + 125 * S), hd2, fill=(148, 150, 158), font=f_tiny)
    dot = Image.open(io.BytesIO(tex["textures/celestiaui/dot_online.png"])).convert("RGBA").resize((4 * S, 4 * S), Image.Resampling.NEAREST)
    canvas.alpha_composite(dot, (sx + 18 * S, sy + 140 * S))
    d.text((sx + 25 * S, sy + 137 * S), hstat, fill=(95, 200, 108), font=f_tiny)
    cta = Image.open(io.BytesIO(tex[f"textures/celestiaui/{'cta_green' if green else 'cta_slate'}.png"])).convert("RGBA").resize((120 * S, 23 * S), Image.Resampling.NEAREST)
    canvas.alpha_composite(cta, (sx + 18 * S, sy + 161 * S))
    ctaw = d.textlength(hcta, font=f_cta)
    d.text((sx + 18 * S + (120 * S - ctaw) / 2, sy + 167 * S), hcta, fill=(255, 255, 255), font=f_cta)

    # Right header
    d.text((sx + 156 * S, sy + 26 * S), "FITUR SERVER" if page_idx == 0 else "SOSIAL & LAINNYA", fill=(158, 160, 168), font=f_tiny)
    ptxt = f"Hal. {page_idx + 1} / {total_pages}"
    d.text((sx + 423 * S - d.textlength(ptxt, font=f_tiny), sy + 26 * S), ptxt, fill=(125, 128, 134), font=f_tiny)

    # 8 tiles
    tile_img = Image.open(io.BytesIO(tex["textures/celestiaui/tile_hub_std.png"])).convert("RGBA").resize((131 * S, 36 * S), Image.Resampling.NEAREST)
    for i, (icon_key, lbl, sub) in enumerate(tiles[:8]):
        col = i % 2
        row = i // 2
        tx = sx + (156 + col * 136) * S
        ty = sy + round((48 + row * 54) * 0.75) * S
        canvas.alpha_composite(tile_img, (tx, ty))
        ic = Image.open(io.BytesIO(tex[f"textures/celestiaui/icons/{icon_key}.png"])).convert("RGBA").resize((16 * S, 16 * S), Image.Resampling.NEAREST)
        canvas.alpha_composite(ic, (tx + 9 * S, ty + 9 * S))
        d.text((tx + 32 * S, ty + 8 * S), lbl, fill=(246, 246, 248), font=f_t_t)
        d.text((tx + 32 * S, ty + 19 * S), sub, fill=(158, 160, 168), font=f_t_s)

    # Footer
    uic = Image.open(io.BytesIO(tex["textures/celestiaui/icons/user.png"])).convert("RGBA").resize((10 * S, 10 * S), Image.Resampling.NEAREST)
    canvas.alpha_composite(uic, (sx + 10 * S, sy + 204 * S))
    d.text((sx + 24 * S, sy + 204 * S), ".RiuRiuuu   /kits   /tags   /levels   /crules", fill=(204, 205, 209), font=f_sub)
    pl = Image.open(io.BytesIO(tex[f"textures/celestiaui/pg_l_{'on' if page_idx > 0 else 'off'}.png"])).convert("RGBA").resize((15 * S, 12 * S), Image.Resampling.NEAREST)
    pr = Image.open(io.BytesIO(tex[f"textures/celestiaui/pg_r_{'on' if page_idx + 1 < total_pages else 'off'}.png"])).convert("RGBA").resize((15 * S, 12 * S), Image.Resampling.NEAREST)
    canvas.alpha_composite(pl, (sx + 366 * S, sy + 204 * S))
    d.text((sx + 387 * S, sy + 205 * S), f"{page_idx + 1} / {total_pages}", fill=(162, 164, 170), font=f_tiny)
    canvas.alpha_composite(pr, (sx + 408 * S, sy + 204 * S))

    # Bottom Tutup
    tutup = Image.open(io.BytesIO(tex["textures/celestiaui/btn_tutup.png"])).convert("RGBA").resize((92 * S, 14 * S), Image.Resampling.NEAREST)
    tbx, tby = (640 - 92) // 2 * S, (360 // 2 + 113 - 7) * S
    canvas.alpha_composite(tutup, (tbx, tby))
    tw = d.textlength("Tutup", font=f_cta)
    d.text((tbx + (92 * S - tw) / 2, tby + 2 * S), "Tutup", fill=(244, 242, 236), font=f_cta)

    PREVIEW_DIR.mkdir(parents=True, exist_ok=True)
    canvas.convert("RGB").save(out_path, optimize=True)


def validate_pack(entries: dict[str, bytes]) -> None:
    # 1. Verify JSON validity of all JSON files
    for p, data in entries.items():
        if p.endswith(".json"):
            json.loads(data.decode("utf-8"))

    # 2. Verify every texture referenced in ui/server_form.json exists
    sf = json.loads(entries["ui/server_form.json"].decode("utf-8"))
    missing = set()

    def scan(node):
        if isinstance(node, dict):
            tex_val = node.get("texture")
            if isinstance(tex_val, str) and tex_val.startswith("textures/celestiaui/"):
                if f"{tex_val}.png" not in entries:
                    missing.add(tex_val)
            for k in ("$default_button_texture", "$hover_button_texture", "$pressed_button_texture"):
                v = node.get(k)
                if isinstance(v, str) and v.startswith("textures/celestiaui/") and f"{v}.png" not in entries:
                    missing.add(v)
            for v in node.values():
                scan(v)
        elif isinstance(node, list):
            for v in node:
                scan(v)

    scan(sf)
    if missing:
        raise AssertionError(f"Missing textures referenced in server_form.json: {sorted(missing)}")

    # 3. Verify all 38 icons exist and are 16x16 PNGs
    for key, _ in ICON_KEYS:
        p = f"textures/celestiaui/icons/{key}.png"
        assert p in entries, f"Missing icon {p}"
        im = Image.open(io.BytesIO(entries[p]))
        assert im.size == (16, 16), f"Icon {p} size {im.size} != (16, 16)"

    # 4. Verify balanced parens on all source_property_name view bindings
    def check_exprs(node, path="root"):
        if isinstance(node, dict):
            expr = node.get("source_property_name")
            if isinstance(expr, str):
                depth = 0
                for ch in expr:
                    if ch == "(":
                        depth += 1
                    elif ch == ")":
                        depth -= 1
                        if depth < 0:
                            raise AssertionError(f"Negative paren depth in {path}: {expr}")
                if depth != 0:
                    raise AssertionError(f"Unbalanced parens in {path}: {expr}")
            for k, v in node.items():
                check_exprs(v, f"{path}.{k}")
        elif isinstance(node, list):
            for i, v in enumerate(node):
                check_exprs(v, f"{path}[{i}]")

    check_exprs(sf)


def main() -> None:
    tex = build_textures()
    manifest = {
        "format_version": 2,
        "header": {
            "name": "CelestiaUI v3.1.0 (Bedrock 1:1 Ore UI Dark)",
            "description": "1:1 parity with Java CelestiaUI 576x296 Ore UI Dark + CelestiaEarth Nautical icons",
            "uuid": PACK_UUID,
            "version": PACK_VERSION,
            "min_engine_version": MIN_ENGINE,
        },
        "modules": [
            {
                "type": "resources",
                "uuid": MODULE_UUID,
                "version": PACK_VERSION,
            }
        ],
    }
    entries: dict[str, bytes] = {
        "manifest.json": json_bytes(manifest),
        "ui/server_form.json": json_bytes(build_server_form_json()),
    }
    entries.update(tex)

    validate_pack(entries)

    OUT_MCPACK.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(OUT_MCPACK, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for path in sorted(entries):
            info = zipfile.ZipInfo(path, date_time=(2026, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, entries[path])

    sha1 = hashlib.sha1(OUT_MCPACK.read_bytes()).hexdigest()
    print(f"BUILT {OUT_MCPACK} ({OUT_MCPACK.stat().st_size:,} B, {len(entries)} files, sha1={sha1})")

    # Render side-by-side preview mockups for visual verification
    render_hub_preview(
        PREVIEW_DIR / "hub_page1.png",
        tex,
        "sheet_hub_map",
        [
            ("user", "Profil Saya", "Paspor, stat & tim"),
            ("rtp", "Peta Dunia", "Squaremap & titik..."),
            ("skills", "Keahlian", "Menu AuraSkills"),
            ("jobs", "Pekerjaan", "Menu profesi"),
            ("quests", "Misi", "Daftar misi aktif"),
            ("shop", "Toko", "Toko item server"),
            ("coinshop", "Coinshop", "Tukar Coins / rank"),
            ("auction", "Lelang", "Balai lelang pemain"),
        ],
        ("Earth RTP", "Jelajahi peta bumi", "6 benua dan 3 dimensi", "6 benua siap", "PILIH LOKASI", True),
        0, 2,
    )
    render_hub_preview(
        PREVIEW_DIR / "hub_page2.png",
        tex,
        "sheet_hub_logo",
        [
            ("rewards", "Peti Hadiah", "Warp area crates"),
            ("dailyrewards", "Hadiah", "Klaim bonus harian"),
            ("weekendgrinder", "Vote", "Tautan vote server"),
            ("teams", "Tim", "Menu tim EarthSMP"),
            ("warps", "Teleport", "Hub TPA & warp"),
            ("leaderboards", "Peringkat", "6 papan top server"),
            ("help", "Panduan", "Wiki & tips bermain"),
            ("gear", "Pengaturan", "Koordinat & suara"),
        ],
        ("CelestiaEarth", "Rank Member ke King", "Lihat keuntungan tier", "6 rank tersedia", "LIHAT RANK", True),
        1, 2,
    )
    print(f"PREVIEWS saved to {PREVIEW_DIR}")


if __name__ == "__main__":
    main()
