#!/usr/bin/env python3
"""Build CelestiaUI v3.2.0 Bedrock 1:1 Ore UI Dark resource pack (.mcpack).

Full 1:1 parity with Java CelestiaUI's 576x296 Ore UI Dark canvas (scaled
uniformly 0.75x -> 432x222), bundling:
  - Pre-baked Ore UI Dark sheets with crisp 1px #0F0F10 outer rim:
      * Quick Hub p1 (Earth Map), p2 (Logo)
      * Earth RTP p1 (Earth Map), p2 (Mining/Nether/End Dimensions)
      * Standalone 2x4 Wide Grid (Menu/Welcome/Vote/Guide/Teleport/Ranks/Map)
      * Profile Passport (self live_player_renderer pedestal + 8 Nautical KPI icons;
        other-player static avatar variant so the viewer's skin never leaks)
      * Split View (Rules/Changelog/Top/GuideTopic/RankDetail/TPA List/Waypoints)
      * Confirm Modal & Custom Form Modal
  - All 38 real CelestiaEarth Nautical v13 16x16 icons (self-contained)
  - Dynamic hero status + dot slots (green ready / rose cooldown) & dynamic page labels
  - Explicit font_type: "default" across all labels for crisp pixel typography
  - 8 full visual preview mockups for side-by-side verification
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
PACK_VERSION = [3, 3, 0]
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

# Bedrock JSON UI title tags (strictly valid Minecraft formatting code pairs)
TAG_PROFILE_BASE  = "\u00a7b\u00a7c\u00a7e\u00a7p"
TAG_PROFILE_SELF  = "\u00a7b\u00a7c\u00a7e\u00a7p\u00a71"
TAG_PROFILE_OTHER = "\u00a7b\u00a7c\u00a7e\u00a7p\u00a72"
TAG_MENU_BASE     = "\u00a7b\u00a7c\u00a7e\u00a7m"
TAG_HUB_MENU_P1   = "\u00a7b\u00a7c\u00a7e\u00a7m\u00a71"
TAG_HUB_MENU_P2   = "\u00a7b\u00a7c\u00a7e\u00a7m\u00a72"
TAG_HUB_RTP_P1    = "\u00a7b\u00a7c\u00a7e\u00a7m\u00a73"
TAG_HUB_RTP_P2    = "\u00a7b\u00a7c\u00a7e\u00a7m\u00a74"
TAG_MAP           = "\u00a7b\u00a7c\u00a7e\u00a7w"
TAG_CONFIRM       = "\u00a7b\u00a7c\u00a7e\u00a7k"
TAG_FORM          = "\u00a7b\u00a7c\u00a7e\u00a7f"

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


def add_outer_rim(img: Image.Image, col=(15, 15, 16, 255)) -> Image.Image:
    out = img.convert("RGBA").copy()
    w, h = out.size
    ImageDraw.Draw(out).rectangle([0, 0, w - 1, h - 1], outline=col)
    return out


def add_hover_rim(img: Image.Image, rim=(255, 255, 255, 255), tint_alpha: int = 20) -> Image.Image:
    out = img.convert("RGBA").copy()
    w, h = out.size
    ov = Image.new("RGBA", (w, h), (255, 255, 255, tint_alpha))
    out = Image.alpha_composite(out, ov)
    ImageDraw.Draw(out).rectangle([0, 0, w - 1, h - 1], outline=rim)
    return out


def make_pressed_variant(img: Image.Image) -> Image.Image:
    out = img.convert("RGBA").copy()
    r, g, b, a = out.split()
    rgb = Image.merge("RGB", (r, g, b))
    rgb = ImageEnhance.Brightness(rgb).enhance(0.82)
    out = Image.merge("RGBA", (*rgb.split(), a))
    w, h = out.size
    ImageDraw.Draw(out).rectangle([0, 0, w - 1, h - 1], outline=(10, 10, 11, 255))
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


def make_profile_passport_sheet(icons: dict[str, Image.Image], art: dict[str, Image.Image], for_self: bool) -> Image.Image:
    """576x296 Profile Passport with clean pedestal frame matching live_player_renderer (self) or avatar icon (other)."""
    im = ore.make_ore_window(576, 296, has_footer=True)

    # Top Identity Card (348x60 at x=12, y=36..95)
    ident = ore.make_ore_slab(348, 60, ore.HERO_FACE, ore.HERO_TOP, ore.HERO_LEFT, ore.HERO_RIGHT, ore.HERO_LIP, lip_h=2)
    id_d = ImageDraw.Draw(ident)
    # Lower recessed status strip (ident y=40..56 -> canvas y=76..92; 0.75x = y 57..69)
    id_d.rectangle([1, 39, 346, 39], fill=ore.INK)
    id_d.rectangle([1, 40, 346, 56], fill=ore.rgba("#242528"))
    id_d.rectangle([1, 40, 346, 40], fill=ore.rgba("#18191B"))

    # Recessed avatar pedestal frame at ident (8, 3) -> canvas (20..52, 39..73) (0.75x = x 15..39, y 29..55)
    av = ore.make_ore_well(32, 34, fill=ore.WELL_BG, ink=ore.INK, top_sh=ore.WELL_SHAD, bot_hi=ore.SLOT_HI)
    av_d = ImageDraw.Draw(av)
    if for_self:
        # Subtle pedestal oval stage for live_player_renderer feet
        av_d.ellipse([6, 25, 25, 31], fill=ore.rgba("#2B2D31"), outline=ore.rgba("#46484E"))
    ident.alpha_composite(av, (8, 3))
    im.alpha_composite(ident, (12, 36))

    if not for_self:
        # Crisp static Nautical user icon centered in other-player pedestal well
        u24 = icons["user"].resize((24, 24), Image.Resampling.NEAREST)
        im.alpha_composite(u24, (24, 44))

    # 8 recessed KPI Stat Wells with baked Nautical 7x7 micro-icons
    for row in range(4):
        for col in range(2):
            tx = 12 + col * 178
            ty = 102 + row * 36
            tile = ore.make_ore_well(170, 28, fill=ore.WELL_BG, ink=ore.INK, top_sh=ore.WELL_SHAD, bot_hi=ore.WELL_HI)
            slot = ore.make_ore_well(17, 17, fill=ore.rgba("#151618"), ink=ore.INK, top_sh=ore.rgba("#0B0B0C"), bot_hi=ore.rgba("#34363A"))
            tile.alpha_composite(slot, (7, 5))
            im.alpha_composite(tile, (tx, ty))
            nm = ore.JAVA_KPI_MICRO_8[row * 2 + col][0]
            micro = art[f"kpi_{nm}"]
            mx = tx + 7 + (17 - micro.width) // 2
            my = ty + 5 + (17 - micro.height) // 2
            im.alpha_composite(micro, (mx, my))

    return add_outer_rim(im)


def make_cooldown_dot() -> Image.Image:
    im = Image.new("RGBA", (4, 4), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 3, 3], fill=(168, 66, 66, 255))
    d.rectangle([1, 1, 2, 2], fill=(224, 120, 120, 255))
    return im


def load_nautical_assets() -> tuple[dict[str, Image.Image], dict[str, Image.Image]]:
    if not NAUTICAL_ZIP.exists():
        raise FileNotFoundError(f"Missing Nautical v13 zip: {NAUTICAL_ZIP}")
    extra = ore.make_extra_nautical_icons()
    icons: dict[str, Image.Image] = {}
    art: dict[str, Image.Image] = {}
    with zipfile.ZipFile(NAUTICAL_ZIP) as z:
        for key, ref in ICON_KEYS:
            if ref.startswith("extra:"):
                im = extra[ref.split(":", 1)[1]].convert("RGBA")
            else:
                im = Image.open(io.BytesIO(z.read(ref))).convert("RGBA")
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

        for nm, fref, _adv, _ih in ore.JAVA_KPI_MICRO_8:
            path = "assets/minecraft/textures/" + fref.split(":", 1)[1]
            art[f"kpi_{nm}"] = Image.open(io.BytesIO(z.read(path))).convert("RGBA")

    return icons, art


def build_textures() -> tuple[dict[str, bytes], dict[str, Image.Image], dict[str, Image.Image]]:
    tex: dict[str, bytes] = {}
    icons, art = load_nautical_assets()

    # All 38 real CelestiaEarth Nautical v13 16x16 icons
    for key, im in icons.items():
        tex[f"textures/celestiaui/icons/{key}.png"] = png_bytes(im)

    # 1. Pre-baked 576x296 Ore UI Dark sheets with crisp 1px outer #0F0F10 rim
    hub_frame_open = ore.make_hub_sheet(transparent_viewport=True)

    sheet_hub_map = Image.new("RGBA", (576, 296), (0, 0, 0, 0))
    sheet_hub_map.alpha_composite(art["earthrtp"], (16, 25))
    sheet_hub_map.alpha_composite(hub_frame_open, (0, 0))
    tex["textures/celestiaui/sheet_hub_map.png"] = png_bytes(add_outer_rim(sheet_hub_map))

    sheet_hub_dim = Image.new("RGBA", (576, 296), (0, 0, 0, 0))
    sheet_hub_dim.alpha_composite(art["earthdim"], (16, 20))
    sheet_hub_dim.alpha_composite(hub_frame_open, (0, 0))
    tex["textures/celestiaui/sheet_hub_dim.png"] = png_bytes(add_outer_rim(sheet_hub_dim))

    sheet_hub_logo = ore.make_hub_sheet(transparent_viewport=False)
    logo_small = art["logo"].resize((120, 37), Image.Resampling.LANCZOS)
    sheet_hub_logo.alpha_composite(logo_small, (44, 68))
    tex["textures/celestiaui/sheet_hub_logo.png"] = png_bytes(add_outer_rim(sheet_hub_logo))

    # Custom 2-line footer band for sheet_grid2 (starts at Java y=262 -> 196.5px on 432x222, cleanly holding 2-line Peta Dunia footer)
    grid2_im = ore.make_ore_window(576, 296, has_footer=False)
    gd2 = ImageDraw.Draw(grid2_im)
    fy2 = 296 - 34  # 262 -> 196.5px (row 3 ends at 194px)
    gd2.rectangle([0, fy2, 575, fy2], fill=ore.INK)
    gd2.rectangle([1, fy2 + 1, 574, 291], fill=ore.FOOTER_FACE)
    gd2.rectangle([1, fy2 + 1, 574, fy2 + 1], fill=ore.FOOTER_TOP)
    gd2.rectangle([1, 292, 574, 294], fill=ore.FRAME_EDGE)
    gd2.rectangle([1, 291, 574, 291], fill=ore.rgba("#2A2B2E"))
    tex["textures/celestiaui/sheet_grid2.png"] = png_bytes(add_outer_rim(grid2_im))
    tex["textures/celestiaui/sheet_split.png"] = png_bytes(add_outer_rim(ore.make_split_sheet()))
    tex["textures/celestiaui/sheet_profile_self.png"] = png_bytes(make_profile_passport_sheet(icons, art, for_self=True))
    tex["textures/celestiaui/sheet_profile_other.png"] = png_bytes(make_profile_passport_sheet(icons, art, for_self=False))
    tex["textures/celestiaui/sheet_confirm.png"] = png_bytes(add_outer_rim(ore.make_confirm_sheet()))

    sheet_form = ore.make_ore_window(380, 222, has_footer=False)
    well_form = ore.make_ore_well(356, 178, fill=ore.WELL_BG, top_sh=ore.WELL_SHAD, bot_hi=ore.WELL_HI)
    sheet_form.alpha_composite(well_form, (12, 32))
    tex["textures/celestiaui/sheet_form.png"] = png_bytes(add_outer_rim(sheet_form))

    # 2. Tactile tiles & buttons
    build_tile_variants(174, 48, "tile_hub", tex)
    build_tile_variants(256, 48, "tile_wide", tex)

    cta_g = ore.make_cta_green(160, 30)
    cta_s = ore.make_cta_slate(160, 30)
    tex["textures/celestiaui/cta_green.png"] = png_bytes(cta_g)
    tex["textures/celestiaui/cta_green_hover.png"] = png_bytes(add_hover_rim(cta_g, (235, 255, 232, 255), 22))
    tex["textures/celestiaui/cta_green_pressed.png"] = png_bytes(make_pressed_variant(cta_g))
    tex["textures/celestiaui/cta_slate.png"] = png_bytes(cta_s)
    tex["textures/celestiaui/cta_slate_hover.png"] = png_bytes(add_hover_rim(cta_s, (240, 240, 244, 255), 18))
    tex["textures/celestiaui/cta_slate_pressed.png"] = png_bytes(make_pressed_variant(cta_s))

    btn_tutup = ore.make_ore_slab(120, 18, ore.TILE_FACE, ore.TILE_TOP, ore.TILE_LEFT, ore.TILE_RIGHT, ore.TILE_LIP, lip_h=1)
    tex["textures/celestiaui/btn_tutup.png"] = png_bytes(btn_tutup)
    tex["textures/celestiaui/btn_tutup_hover.png"] = png_bytes(add_hover_rim(btn_tutup, (240, 240, 244, 255), 20))
    tex["textures/celestiaui/btn_tutup_pressed.png"] = png_bytes(make_pressed_variant(btn_tutup))

    # Matching Ore UI Dark brass/amber "Kembali ke Hub" bottom button (next to Tutup)
    btn_hub = ore.make_ore_slab(
        138, 18,
        ore.rgba("#2F271E"), ore.rgba("#DDA654"), ore.rgba("#9C753B"),
        ore.rgba("#6B5028"), ore.rgba("#4E391B"), lip_h=1,
    )
    tex["textures/celestiaui/btn_hub.png"] = png_bytes(btn_hub)
    tex["textures/celestiaui/btn_hub_hover.png"] = png_bytes(add_hover_rim(btn_hub, (255, 224, 150, 255), 22))
    tex["textures/celestiaui/btn_hub_pressed.png"] = png_bytes(make_pressed_variant(btn_hub))

    tab_idle = ore.make_tab(False, 50, 18)
    tab_act = ore.make_tab(True, 50, 18)
    tex["textures/celestiaui/tab_idle.png"] = png_bytes(tab_idle)
    tex["textures/celestiaui/tab_idle_hover.png"] = png_bytes(add_hover_rim(tab_idle, (220, 222, 226, 255), 18))
    tex["textures/celestiaui/tab_active.png"] = png_bytes(tab_act)

    tex["textures/celestiaui/btn_close.png"] = png_bytes(ore.make_close_btn(18, "default"))
    tex["textures/celestiaui/btn_close_hover.png"] = png_bytes(ore.make_close_btn(18, "hover"))
    tex["textures/celestiaui/btn_close_pressed.png"] = png_bytes(ore.make_close_btn(18, "pressed"))

    for side in ("left", "right"):
        short = "l" if side == "left" else "r"
        on = ore.make_pg_btn(side, True)
        off = ore.make_pg_btn(side, False)
        tex[f"textures/celestiaui/pg_{short}_on.png"] = png_bytes(on)
        tex[f"textures/celestiaui/pg_{short}_on_hover.png"] = png_bytes(add_hover_rim(on, (240, 240, 244, 255), 22))
        tex[f"textures/celestiaui/pg_{short}_on_pressed.png"] = png_bytes(make_pressed_variant(on))
        tex[f"textures/celestiaui/pg_{short}_off.png"] = png_bytes(off)

    pbtn = ore.make_profile_action_btn(192, 32)
    tex["textures/celestiaui/pbtn_std.png"] = png_bytes(pbtn)
    tex["textures/celestiaui/pbtn_std_hover.png"] = png_bytes(add_hover_rim(pbtn, (240, 240, 244, 255), 20))
    tex["textures/celestiaui/pbtn_std_pressed.png"] = png_bytes(make_pressed_variant(pbtn))

    for nm, act in (("std", False), ("act", True)):
        r = ore.make_split_row(192, 23, act)
        tex[f"textures/celestiaui/row_{nm}.png"] = png_bytes(r)
        tex[f"textures/celestiaui/row_{nm}_hover.png"] = png_bytes(add_hover_rim(r, (245, 245, 248, 255), 18))
        tex[f"textures/celestiaui/row_{nm}_pressed.png"] = png_bytes(make_pressed_variant(r))

    tex["textures/celestiaui/dot_online.png"] = png_bytes(ore.make_status_dot(True))
    tex["textures/celestiaui/dot_offline.png"] = png_bytes(ore.make_status_dot(False))
    tex["textures/celestiaui/dot_cooldown.png"] = png_bytes(make_cooldown_dot())
    tex["textures/celestiaui/scroll_track.png"] = png_bytes(Image.new("RGBA", (4, 4), (16, 17, 19, 255)))
    tex["textures/celestiaui/scroll_thumb.png"] = png_bytes(Image.new("RGBA", (4, 4), (92, 95, 102, 255)))
    tex["textures/celestiaui/backdrop.png"] = png_bytes(Image.new("RGBA", (4, 4), (10, 10, 12, 185)))
    tex["textures/celestiaui/empty.png"] = png_bytes(Image.new("RGBA", (2, 2), (0, 0, 0, 0)))

    c_on = ore.make_cta_green(24, 24)
    c_h = add_hover_rim(c_on, (235, 255, 232, 255), 22)
    c_p = make_pressed_variant(c_on)
    tex["textures/celestiaui/btn_cta.png"] = png_bytes(c_on)
    tex["textures/celestiaui/btn_cta_hover.png"] = png_bytes(c_h)
    tex["textures/celestiaui/btn_cta_pressed.png"] = png_bytes(c_p)
    for nm in ("btn_cta", "btn_cta_hover", "btn_cta_pressed"):
        tex[f"textures/celestiaui/{nm}.json"] = json_bytes({"nineslice_size": 4, "base_size": [24, 24]})

    tex["pack_icon.png"] = png_bytes(ore.make_pack_icon(64))
    return tex, icons, art


# ---------------------------------------------------------------------------
# Bedrock JSON UI helpers (explicit font_type: "default" + fixed indices)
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
        {"binding_type": "global", "binding_name": "#title_text"},
        {"binding_type": "view", "source_property_name": expr, "target_property_name": "#visible"},
    ]


def _btn_text_bindings(expr: str) -> list[dict]:
    return [
        {
            "binding_type": "collection",
            "binding_collection_name": "form_buttons",
            "binding_name": "#form_button_text",
            "binding_condition": "always",
        },
        {
            "binding_type": "view",
            "source_property_name": expr,
            "target_property_name": "#visible",
            "binding_condition": "always",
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
            "texture": "textures/ui/Black",
            "alpha": 0.65,
            "size": [4000, 4000],
            "anchor_from": "center",
            "anchor_to": "center",
            "layer": 30,
        }
    }


def _server_banner_title(offset_y: int = -120) -> dict:
    """Matches Java Paper Dialog API's centered 'CelestiaEarth' title above the window (image-29.png)."""
    return {
        "server_banner_title": {
            "type": "label",
            "font_type": "default",
            "text": "CelestiaEarth",
            "color": [0.85, 0.85, 0.87],
            "font_scale_factor": 0.78,
            "shadow": True,
            "text_alignment": "center",
            "size": [200, 12],
            "offset": [0, offset_y],
            "anchor_from": "center",
            "anchor_to": "center",
            "layer": 50,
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


def _tutup_btn(offset_y: int = 120, w: int = 92, h: int = 14, offset_x: int = 0) -> dict:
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
                        "font_type": "default",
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
            "offset": [offset_x, offset_y],
            "anchor_from": "center",
            "anchor_to": "center",
            "layer": 50,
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


def _hub_btn(btn_idx: int, offset_y: int = 120, w: int = 104, h: int = 14, offset_x: int = -51) -> dict:
    """Bottom-bar 'Kembali ke Hub' button next to Tutup (hidden cleanly if server sends EMPTY_TAG)."""
    vis_not_empty = _expr_excludes("#form_button_text", EMPTY_TAG)

    def _state(tex: str, dy: float = 0.0) -> dict:
        return {
            "type": "panel",
            "size": ["100%", "100%"],
            "controls": [
                {
                    "inner": {
                        "type": "image",
                        "texture": f"textures/celestiaui/{tex}",
                        "size": ["100%", "100%"],
                        "bilinear": True,
                        "bindings": _btn_text_bindings(vis_not_empty),
                        "controls": [
                            {
                                "lbl": {
                                    "type": "label",
                                    "font_type": "default",
                                    "text": "#form_button_text",
                                    "color": [1.0, 0.88, 0.56],
                                    "font_scale_factor": 0.62,
                                    "shadow": True,
                                    "text_alignment": "center",
                                    "size": ["100% - 8px", "default"],
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "offset": [0, dy],
                                    "layer": 2,
                                    "bindings": [
                                        {
                                            "binding_type": "collection",
                                            "binding_collection_name": "form_buttons",
                                            "binding_name": "#form_button_text",
                                            "binding_condition": "always",
                                        }
                                    ],
                                }
                            }
                        ],
                    }
                }
            ],
        }

    return {
        "bottom_hub_wrap": {
            "type": "stack_panel",
            "orientation": "vertical",
            "collection_name": "form_buttons",
            "size": [w, h],
            "offset": [offset_x, offset_y],
            "anchor_from": "center",
            "anchor_to": "center",
            "layer": 50,
            "controls": [
                {
                    "bottom_hub_btn": {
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
                            {"default": _state("btn_hub", 0.0)},
                            {"hover": _state("btn_hub_hover", 0.0)},
                            {"pressed": _state("btn_hub_pressed", 0.8)},
                        ],
                    }
                }
            ],
        }
    }


def _bottom_bar(hub_btn_idx: int, offset_y: int = 120) -> list[dict]:
    """Side-by-side centered 'Kembali ke Hub' (104px) + 6px gap + 'Tutup' (92px)."""
    return [
        _hub_btn(hub_btn_idx, offset_y=offset_y, w=104, h=14, offset_x=-49),
        _tutup_btn(offset_y=offset_y, w=92, h=14, offset_x=55),
    ]


def _header_title(w: int = 230) -> dict:
    return {
        "header_title": {
            "type": "label",
            "font_type": "default",
            "text": "#title_text",
            "color": [0.97, 0.97, 0.98],
            "font_scale_factor": 0.74,
            "shadow": True,
            "text_alignment": "left",
            "size": [w, 12],
            "offset": [11, 6],
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "layer": 18,
            "bindings": [{"binding_type": "global", "binding_name": "#title_text"}],
        }
    }


def _meta_label(name: str, btn_idx: int, x: int, y: int, w: int, h: int, color: list[float], scale: float, align: str = "left", anchor: str = "top_left", prefix: str = "") -> dict:
    return {
        name: {
            "type": "stack_panel",
            "orientation": "vertical",
            "collection_name": "form_buttons",
            "size": [w, h],
            "offset": [x, y],
            "anchor_from": anchor,
            "anchor_to": anchor,
            "layer": 15,
            "controls": [
                {
                    f"lbl_{name}": {
                        "type": "label",
                        "font_type": "default",
                        "collection_index": btn_idx,
                        "text": "#form_button_text",
                        "color": color,
                        "font_scale_factor": scale,
                        "shadow": True,
                        "text_alignment": align,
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


def _meta_dot(name: str, btn_idx: int, x: int, y: int, offline_tex: str = "dot_cooldown") -> dict:
    """Dynamic 4x4 square status dot bound to ACC_GREEN (on) vs ACC_DIS (off/cooldown) on button[btn_idx].

    Uses two overlapping 4x4 stack_panel collection containers (one per state) so each
    stack_panel holds strictly one direct collection_index child (Mojang/Bedrock rule).
    """
    return {
        name: {
            "type": "panel",
            "size": [4, 4],
            "offset": [x, y],
            "anchor_from": "top_left",
            "anchor_to": "top_left",
            "layer": 18,
            "controls": [
                {
                    f"{name}_on_wrap": {
                        "type": "stack_panel",
                        "orientation": "vertical",
                        "collection_name": "form_buttons",
                        "size": [4, 4],
                        "controls": [
                            {
                                f"dot_on_{name}": {
                                    "type": "image",
                                    "collection_index": btn_idx,
                                    "texture": "textures/celestiaui/dot_online",
                                    "size": [4, 4],
                                    "bilinear": False,
                                    "bindings": _btn_text_bindings(_expr_excludes("#form_button_text", ACC_DIS)),
                                }
                            }
                        ],
                    }
                },
                {
                    f"{name}_off_wrap": {
                        "type": "stack_panel",
                        "orientation": "vertical",
                        "collection_name": "form_buttons",
                        "size": [4, 4],
                        "controls": [
                            {
                                f"dot_off_{name}": {
                                    "type": "image",
                                    "collection_index": btn_idx,
                                    "texture": f"textures/celestiaui/{offline_tex}",
                                    "size": [4, 4],
                                    "bilinear": False,
                                    "bindings": _btn_text_bindings(_expr_contains("#form_button_text", ACC_DIS)),
                                }
                            }
                        ],
                    }
                },
            ],
        }
    }


def _tab_slot(name: str, btn_idx: int, x: int, y: int = 4, w: int = 37, h: int = 14) -> dict:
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
                        "font_type": "default",
                        "text": "#form_button_text",
                        "color": txt_color,
                        "font_scale_factor": 0.56,
                        "shadow": True,
                        "text_alignment": "center",
                        "size": ["100% - 4px", "default"],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "offset": [0, 0],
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
            "type": "stack_panel",
            "orientation": "vertical",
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
    return [_tab_slot(f"tab_{i}", start_idx + i, x=256 + i * 39, y=4, w=37, h=14) for i in range(4)]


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
            "type": "stack_panel",
            "orientation": "vertical",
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
                {
                    "inner": {
                        "type": "panel",
                        "size": ["100%", "100%"],
                        "bindings": _btn_text_bindings(vis_not_empty),
                        "controls": [
                            _variant_bg(f"std{suf}", _expr_excludes("#form_button_text", ACC_DIS, ACC_GREEN, ACC_AMBER)),
                            _variant_bg(f"ready{suf}", _expr_contains("#form_button_text", ACC_GREEN)),
                            _variant_bg(f"feat{suf}", _expr_contains("#form_button_text", ACC_AMBER)),
                            _variant_bg(f"dis{suf}", _expr_contains("#form_button_text", ACC_DIS)),
                            {
                                "tile_icon": {
                                    "type": "image",
                                    "size": [icon_sz, icon_sz],
                                    "offset": [icon_x, dy - 1.5],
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
                                            "binding_condition": "always",
                                        },
                                        {
                                            "binding_name": "#form_button_texture_file_system",
                                            "binding_name_override": "#texture_file_system",
                                            "binding_type": "collection",
                                            "binding_collection_name": "form_buttons",
                                            "binding_condition": "always",
                                        },
                                        {
                                            "binding_type": "view",
                                            "source_property_name": "(not ((#texture = '') or (#texture = 'loading')))",
                                            "target_property_name": "#visible",
                                            "binding_condition": "always",
                                        },
                                    ],
                                }
                            },
                            {
                                "tile_label": {
                                    "type": "label",
                                    "font_type": "default",
                                    "text": "#form_button_text",
                                    "color": [0.96, 0.96, 0.97],
                                    "font_scale_factor": font_scale,
                                    "line_padding": 1.5,
                                    "shadow": True,
                                    "text_alignment": "left",
                                    "size": [text_w, "default"],
                                    "offset": [text_x, dy - 1.0],
                                    "anchor_from": "left_middle",
                                    "anchor_to": "left_middle",
                                    "layer": 5,
                                    "bindings": [
                                        {
                                            "binding_type": "collection",
                                            "binding_collection_name": "form_buttons",
                                            "binding_name": "#form_button_text",
                                            "binding_condition": "always",
                                        }
                                    ],
                                }
                            },
                        ],
                    }
                }
            ],
        }

    return {
        name: {
            "type": "stack_panel",
            "orientation": "vertical",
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
                        "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}],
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
                        "font_type": "default",
                        "text": "#form_button_text",
                        "color": [0.99, 0.99, 0.99],
                        "font_scale_factor": 0.67,
                        "shadow": True,
                        "text_alignment": "center",
                        "size": ["100% - 8px", "default"],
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
            "type": "stack_panel",
            "orientation": "vertical",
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
            "font_type": "default",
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
    green_cta: bool,
    section_label: str,
) -> dict:
    # Fixed 17-button contract:
    #   [0]     = Hero CTA button
    #   [1..8]  = 8 tile buttons (2 cols x 4 rows)
    #   [9]     = Prev page '<'
    #   [10]    = Next page '>'
    #   [11..14]= Top-right 4 nav tab pills (Menu, Profil, Peta, Atur)
    #   [15]    = Dynamic hero status text + dot (ACC_GREEN ready / ACC_DIS cooldown)
    #   [16]    = Dynamic page label ("1 / 2", "2 / 2", etc.)
    controls: list[dict] = [
        _header_title(230),
        *_nav_tabs(11),
        _close_btn(412, 4, 14),
        # Left Hero texts + dynamic status dot/label from button[15]
        _static_lbl("hero_title", f"\u00a7l{hero_title}", 18, 100, 120, 12, [0.97, 0.97, 0.98], 0.72),
        _static_lbl("hero_d1", hero_desc1, 18, 114, 120, 10, [0.84, 0.83, 0.80], 0.56),
        _static_lbl("hero_d2", hero_desc2, 18, 124, 120, 10, [0.58, 0.59, 0.62], 0.54),
        _meta_dot("hero_dot", 15, x=18, y=140, offline_tex="dot_cooldown"),
        _meta_label("hero_status", 15, x=25, y=137, w=113, h=10, color=[0.37, 0.78, 0.42], scale=0.55),
        _cta_btn("hero_cta", 0, x=18, y=161, w=120, h=23, green=green_cta),
        # Right 2x4 section header + dynamic "Hal. X / Y" from button[16]
        _static_lbl("section_hdr", section_label, 156, 26, 170, 10, [0.62, 0.63, 0.66], 0.53),
        _static_lbl("page_top_prefix", "Hal.", x=-31, y=26, w=20, h=10, color=[0.49, 0.50, 0.53], scale=0.53, align="right", anchor="top_right"),
        _meta_label("page_top_hdr", 16, x=-9, y=26, w=22, h=10, color=[0.49, 0.50, 0.53], scale=0.53, align="right", anchor="top_right"),
    ]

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
                text_x=32, text_w=88,
                font_scale=0.54,
            )
        )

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
                "font_type": "default",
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
        _meta_label("pg_label", 16, x=382, y=205, w=25, h=10, color=[0.64, 0.65, 0.68], scale=0.54, align="center"),
        _pg_button("pg_next", "right", 10, x=408, y=204),
    ])

    return {
        "type": "panel",
        "size": ["100%", "100%"],
        "bindings": _title_vis(include=tag),
        "controls": [
            _backdrop(),
            _server_banner_title(-120),
            {
                "sheet": {
                    "type": "image",
                    "texture": f"textures/celestiaui/{sheet_tex}",
                    "size": [432, 222],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "offset": [0, 0],
                    "bilinear": True,
                    "layer": 31,
                    "controls": controls,
                }
            },
            *_bottom_bar(17, offset_y=120),
        ],
    }


def _make_wide_grid_screen(include_tag: str, excludes: tuple[str, ...] = ()) -> dict:
    # Fixed 15-button contract:
    #   [0..7]  = 8 wide 2x4 tile buttons
    #   [8]     = Prev page '<'
    #   [9]     = Next page '>'
    #   [10..13]= Top-right 4 nav tab pills
    #   [14]    = Dynamic page label ("1 / 2", etc.)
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
                text_x=34, text_w=148,
                font_scale=0.58,
            )
        )
    controls.extend([
        {
            "footer_text": {
                "type": "label",
                "font_type": "default",
                "text": "#form_text",
                "color": [0.80, 0.80, 0.82],
                "font_scale_factor": 0.48,
                "line_padding": 1.2,
                "shadow": True,
                "text_alignment": "left",
                "size": [350, 18],
                "offset": [10, 199],
                "anchor_from": "top_left",
                "anchor_to": "top_left",
                "layer": 15,
                "bindings": [{"binding_name": "#form_text"}],
            }
        },
        _pg_button("pg_prev", "left", 8, x=366, y=202),
        _meta_label("pg_label", 14, x=382, y=203, w=25, h=10, color=[0.64, 0.65, 0.68], scale=0.54, align="center"),
        _pg_button("pg_next", "right", 9, x=408, y=202),
    ])
    return {
        "type": "panel",
        "size": ["100%", "100%"],
        "bindings": _title_vis(include=include_tag, excludes=excludes),
        "controls": [
            _backdrop(),
            _server_banner_title(-120),
            {
                "sheet": {
                    "type": "image",
                    "texture": "textures/celestiaui/sheet_grid2",
                    "size": [432, 222],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "offset": [0, 0],
                    "bilinear": True,
                    "layer": 31,
                    "controls": controls,
                }
            },
            *_bottom_bar(15, offset_y=120),
        ],
    }


def _profile_action_btn(name: str, btn_idx: int, y: int) -> dict:
    vis = _expr_excludes("#form_button_text", EMPTY_TAG)

    def _state(tex: str, dy: float = 0.0) -> dict:
        return {
            "type": "panel",
            "size": ["100%", "100%"],
            "controls": [
                {
                    "inner": {
                        "type": "image",
                        "texture": f"textures/celestiaui/{tex}",
                        "size": ["100%", "100%"],
                        "bilinear": True,
                        "bindings": _btn_text_bindings(vis),
                        "controls": [
                            {
                                "icon": {
                                    "type": "image",
                                    "size": [14, 14],
                                    "offset": [6, dy - 0.75],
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
                                            "binding_condition": "always",
                                        },
                                        {
                                            "binding_name": "#form_button_texture_file_system",
                                            "binding_name_override": "#texture_file_system",
                                            "binding_type": "collection",
                                            "binding_collection_name": "form_buttons",
                                            "binding_condition": "always",
                                        },
                                        {
                                            "binding_type": "view",
                                            "source_property_name": "(not ((#texture = '') or (#texture = 'loading')))",
                                            "target_property_name": "#visible",
                                            "binding_condition": "always",
                                        },
                                    ],
                                }
                            },
                            {
                                "lbl": {
                                    "type": "label",
                                    "font_type": "default",
                                    "text": "#form_button_text",
                                    "color": [0.96, 0.96, 0.97],
                                    "font_scale_factor": 0.53,
                                    "line_padding": 0.8,
                                    "shadow": True,
                                    "text_alignment": "left",
                                    "size": [108, "default"],
                                    "offset": [25, dy - 0.75],
                                    "anchor_from": "left_middle",
                                    "anchor_to": "left_middle",
                                    "layer": 3,
                                    "bindings": [
                                        {
                                            "binding_type": "collection",
                                            "binding_collection_name": "form_buttons",
                                            "binding_name": "#form_button_text",
                                            "binding_condition": "always",
                                        }
                                    ],
                                }
                            },
                        ],
                    }
                }
            ],
        }

    return {
        name: {
            "type": "stack_panel",
            "orientation": "vertical",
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
                        "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}],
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


def _make_profile_screen(is_self: bool) -> dict:
    # Fixed 19-button contract:
    #   [0..5]  = 6 right horizontal action buttons
    #   [6..13] = 8 KPI stat labels (inside baked Nautical icon wells)
    #   [14..17]= 4 top-right nav tab pills
    #   [18]    = Dynamic status strip text + online/offline avatar corner dot
    tag = TAG_PROFILE_SELF if is_self else TAG_PROFILE_OTHER
    sheet_tex = "sheet_profile_self" if is_self else "sheet_profile_other"
    controls: list[dict] = [
        _header_title(230),
        *_nav_tabs(14),
        _close_btn(412, 4, 14),
        _static_lbl("aksi_hdr", "AKSI CEPAT", 279, 26, 120, 10, [0.62, 0.63, 0.66], 0.53),
        # Identity name + rank/tag right of pedestal well (well is x=15..39, y=29..55)
        {
            "ident_text": {
                "type": "label",
                "font_type": "default",
                "text": "#form_text",
                "color": [0.95, 0.95, 0.96],
                "font_scale_factor": 0.60,
                "line_padding": 2.4,
                "shadow": True,
                "text_alignment": "left",
                "size": [218, 25],
                "offset": [45, 31],
                "anchor_from": "top_left",
                "anchor_to": "top_left",
                "layer": 15,
                "bindings": [{"binding_name": "#form_text"}],
            }
        },
        # Lower status strip (y=57..69) driven by button[18] with pixel-sharp 4x4 online/offline dot
        _meta_dot("strip_dot", 18, x=15, y=61, offline_tex="dot_offline"),
        _meta_label("status_strip", 18, x=22, y=59, w=241, h=10, color=[0.84, 0.85, 0.88], scale=0.53),
        # Dynamic online/offline 4x4 square dot cleanly inside bottom-right corner of avatar pedestal (15..39, 29..55)
        _meta_dot("prof_dot", 18, x=34, y=50, offline_tex="dot_offline"),
        _static_lbl("prof_footer", "Pilih tombol di kanan untuk membuka menu terkait", 12, 205, 380, 10, [0.62, 0.63, 0.66], 0.54),
    ]
    if is_self:
        # Calibrated from live image-33.png crop: keep 3D feet & shadow fully inside 24x25 well, clear of prof_dot
        controls.append(
            {
                "live_avatar": {
                    "type": "custom",
                    "renderer": "live_player_renderer",
                    "size": [10, 15],
                    "anchor_from": "top_left",
                    "anchor_to": "top_left",
                    "offset": [22, 27],
                    "layer": 16,
                }
            }
        )

    for k in range(8):
        col = k % 2
        row = k // 2
        kx = round((12 + col * 178) * 0.75) + 23
        ky = round((102 + row * 36) * 0.75) + 2
        controls.append(
            {
                f"kpi_{k}": {
                    "type": "stack_panel",
                    "orientation": "vertical",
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
                                "font_type": "default",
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
    for r in range(6):
        controls.append(_profile_action_btn(f"pact_{r}", r, round((48 + r * 36) * 0.75)))

    return {
        "type": "panel",
        "size": ["100%", "100%"],
        "bindings": _title_vis(include=tag),
        "controls": [
            _backdrop(),
            _server_banner_title(-120),
            {
                "sheet": {
                    "type": "image",
                    "texture": f"textures/celestiaui/{sheet_tex}",
                    "size": [432, 222],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "offset": [0, 0],
                    "bilinear": True,
                    "layer": 31,
                    "controls": controls,
                }
            },
            *_bottom_bar(19, offset_y=120),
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
                {
                    "inner": {
                        "type": "panel",
                        "size": ["100%", "100%"],
                        "bindings": _btn_text_bindings(vis),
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
                                            "binding_condition": "always",
                                        },
                                        {
                                            "binding_name": "#form_button_texture_file_system",
                                            "binding_name_override": "#texture_file_system",
                                            "binding_type": "collection",
                                            "binding_collection_name": "form_buttons",
                                            "binding_condition": "always",
                                        },
                                        {
                                            "binding_type": "view",
                                            "source_property_name": "(not ((#texture = '') or (#texture = 'loading')))",
                                            "target_property_name": "#visible",
                                            "binding_condition": "always",
                                        },
                                    ],
                                }
                            },
                            {
                                "lbl": {
                                    "type": "label",
                                    "font_type": "default",
                                    "text": "#form_button_text",
                                    "color": [0.92, 0.92, 0.94],
                                    "font_scale_factor": 0.56,
                                    "shadow": True,
                                    "text_alignment": "left",
                                    "size": [120, "default"],
                                    "offset": [20, dy - 0.5],
                                    "anchor_from": "left_middle",
                                    "anchor_to": "left_middle",
                                    "layer": 4,
                                    "bindings": [
                                        {
                                            "binding_type": "collection",
                                            "binding_collection_name": "form_buttons",
                                            "binding_name": "#form_button_text",
                                            "binding_condition": "always",
                                        }
                                    ],
                                }
                            },
                        ],
                    }
                }
            ],
        }

    return {
        name: {
            "type": "stack_panel",
            "orientation": "vertical",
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
                        "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}],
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
        f"{name}@common.scrolling_panel": {
            "size": size,
            "offset": offset,
            "anchor_from": anchor,
            "anchor_to": anchor,
            "layer": 14,
            "$show_background": False,
            "$scrolling_content": content_ref,
            "$scroll_size": [4, "100% - 2px"],
            "$scrolling_pane_size": ["100% - 4px", "100%"],
            "$scrolling_pane_offset": [0, 0],
            "$scroll_bar_left_padding_size": [2, 0],
            "$scroll_bar_right_padding_size": [0, 0],
            "$scroll_track_image_control": "server_form.celestia_scroll_track",
            "$scroll_box_mouse_image_control": "server_form.celestia_scroll_box",
            "$scroll_box_touch_image_control": "server_form.celestia_scroll_box",
        }
    }


def _make_split_screen() -> dict:
    # Fixed 12-button contract:
    #   [0..7]  = up to 8 right-hand row buttons
    #   [8..11] = 4 top-right nav tab pills
    controls: list[dict] = [
        _header_title(230),
        *_nav_tabs(8),
        _close_btn(412, 4, 14),
        _scroll_panel("left_scroll", "server_form.celestia_split_text_content", [250, 158], [15, 32]),
        _static_lbl("split_footer", "Tekan Tutup atau [X] untuk menutup", 12, 205, 360, 10, [0.62, 0.63, 0.66], 0.54),
    ]
    for r in range(8):
        controls.append(_split_row_btn(f"srow_{r}", r, round((38 + r * 27) * 0.75)))

    return {
        "type": "panel",
        "size": ["100%", "100%"],
        "bindings": _title_vis(include=TAG_PROFILE_BASE, excludes=(TAG_PROFILE_SELF, TAG_PROFILE_OTHER)),
        "controls": [
            _backdrop(),
            _server_banner_title(-120),
            {
                "sheet": {
                    "type": "image",
                    "texture": "textures/celestiaui/sheet_split",
                    "size": [432, 222],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "offset": [0, 0],
                    "bilinear": True,
                    "layer": 31,
                    "controls": controls,
                }
            },
            *_bottom_bar(12, offset_y=120),
        ],
    }


def _make_confirm_screen() -> dict:
    return {
        "type": "panel",
        "size": ["100%", "100%"],
        "bindings": _title_vis(include=TAG_CONFIRM),
        "controls": [
            _backdrop(),
            _server_banner_title(-66),
            {
                "sheet": {
                    "type": "image",
                    "texture": "textures/celestiaui/sheet_confirm",
                    "size": [306, 111],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "bilinear": True,
                    "layer": 31,
                    "controls": [
                        _header_title(260),
                        _close_btn(285, 4, 14),
                        {
                            "msg": {
                                "type": "label",
                                "font_type": "default",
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
            _server_banner_title(-120),
            {
                "sheet": {
                    "type": "image",
                    "texture": "textures/celestiaui/sheet_form",
                    "size": [380, 222],
                    "anchor_from": "center",
                    "anchor_to": "center",
                    "offset": [0, 0],
                    "bilinear": True,
                    "layer": 31,
                    "controls": [
                        _header_title(330),
                        _close_btn(360, 4, 14),
                        _scroll_panel("form_scroll", "server_form.celestia_custom_form_content", [346, 168], [17, 37]),
                    ],
                }
            },
            _tutup_btn(offset_y=120, w=92, h=14),
        ],
    }


def build_server_form_json() -> dict:
    all_long_tags = (TAG_PROFILE_BASE, TAG_MENU_BASE, TAG_MAP, TAG_CONFIRM)
    return {
        "namespace": "server_form",
        "celestia_scroll_track": {
            "type": "image",
            "texture": "textures/celestiaui/scroll_track",
            "size": ["100%", "100%"],
        },
        "celestia_scroll_box": {
            "type": "image",
            "texture": "textures/celestiaui/scroll_thumb",
            "size": ["100%", "100%"],
        },
        "celestia_split_text_content": {
            "type": "stack_panel",
            "orientation": "vertical",
            "size": ["100% - 6px", "100%c"],
            "offset": [2, 0],
            "controls": [
                {
                    "text": {
                        "type": "label",
                        "font_type": "default",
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
            "offset": [2, 0],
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
                        {"binding_type": "global", "binding_name": "#title_text"},
                        {
                            "binding_type": "view",
                            "source_property_name": _expr_excludes("#title_text", *all_long_tags),
                            "target_property_name": "#visible",
                        },
                    ],
                }
            ]
        },
        "long_form_panel": {
            "modifications": [
                {
                    "array_name": "bindings",
                    "operation": "insert_back",
                    "value": [
                        {"binding_type": "global", "binding_name": "#title_text"},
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
                        {"binding_type": "global", "binding_name": "#title_text"},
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
                        {
                            "celestia_server_form_factory": {
                                "type": "panel",
                                "size": ["100%", "100%"],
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
                        green_cta=True,
                        section_label="FITUR SERVER",
                    )
                },
                {
                    "hub_menu_p2": _make_hub_screen(
                        tag=TAG_HUB_MENU_P2,
                        sheet_tex="sheet_hub_logo",
                        hero_title="CelestiaEarth",
                        hero_desc1="Rank Member ke King",
                        hero_desc2="Lihat keuntungan tier",
                        green_cta=True,
                        section_label="SOSIAL & LAINNYA",
                    )
                },
                {
                    "hub_rtp_p1": _make_hub_screen(
                        tag=TAG_HUB_RTP_P1,
                        sheet_tex="sheet_hub_map",
                        hero_title="Peta Bumi",
                        hero_desc1="Skala 24.000 x 12.000",
                        hero_desc2="Cooldown 1m per lokasi",
                        green_cta=False,
                        section_label="PILIH BENUA",
                    )
                },
                {
                    "hub_rtp_p2": _make_hub_screen(
                        tag=TAG_HUB_RTP_P2,
                        sheet_tex="sheet_hub_dim",
                        hero_title="Dimensi Lain",
                        hero_desc1="Mining, Nether, End",
                        hero_desc2="Dunia resource & loot",
                        green_cta=False,
                        section_label="PILIH DIMENSI",
                    )
                },
                {"grid_map": _make_wide_grid_screen(TAG_MAP)},
                {"grid_menu": _make_wide_grid_screen(TAG_MENU_BASE, (TAG_HUB_MENU_P1, TAG_HUB_MENU_P2, TAG_HUB_RTP_P1, TAG_HUB_RTP_P2))},
                {"profile_passport_self": _make_profile_screen(is_self=True)},
                {"profile_passport_other": _make_profile_screen(is_self=False)},
                {"split_view": _make_split_screen()},
                {"confirm_modal": _make_confirm_screen()},
            ],
        },
        "celestia_custom_form_root": _make_custom_form_screen(),
    }


# ---------------------------------------------------------------------------
# Full 8-screen visual preview renderer (for side-by-side QA)
# ---------------------------------------------------------------------------
def _fonts(S: int):
    def ld(bold: bool, sz: int):
        paths = (
            ("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf")
            if bold
            else ("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf")
        )
        for p in paths:
            if os.path.exists(p):
                return ImageFont.truetype(p, sz)
        return ImageFont.load_default()

    return {
        "title": ld(True, 10 * S),
        "hero": ld(True, 11 * S),
        "sub": ld(False, 8 * S),
        "tiny": ld(False, 7 * S),
        "tiny_b": ld(True, 7 * S),
        "tab": ld(True, 8 * S),
        "t_t": ld(True, 8 * S),
        "t_s": ld(False, 7 * S),
        "cta": ld(True, 9 * S),
    }


def _preview_base(S: int = 2) -> Image.Image:
    cw, ch = 640 * S, 360 * S
    canvas = Image.new("RGBA", (cw, ch), (24, 34, 48, 255))
    gd = ImageDraw.Draw(canvas)
    for y in range(ch):
        t = y / ch
        gd.line([(0, y), (cw, y)], fill=(int(42 - 18 * t), int(58 - 22 * t), int(78 - 30 * t), 255))
    return Image.alpha_composite(canvas, Image.new("RGBA", (cw, ch), (10, 10, 12, 185)))


def _draw_chrome(canvas: Image.Image, tex: dict[str, bytes], f: dict, sx: int, sy: int, S: int, title: str, active_tab: int, show_tutup: bool = True, w: int = 432) -> None:
    d = ImageDraw.Draw(canvas)
    bw = d.textlength("CelestiaEarth", font=f["tab"])
    by = sy - 11 * S
    d.text((640 * S / 2 - bw / 2, by), "CelestiaEarth", fill=(217, 217, 222), font=f["tab"])
    d.text((sx + 11 * S, sy + 5 * S), title, fill=(247, 247, 249), font=f["title"])
    if w == 432:
        for i, nm in enumerate(("Menu", "Profil", "Peta", "Atur")):
            tx = sx + (256 + i * 39) * S
            ty = sy + 4 * S
            tk = "tab_active" if i == active_tab else "tab_idle"
            tim = Image.open(io.BytesIO(tex[f"textures/celestiaui/{tk}.png"])).convert("RGBA").resize((37 * S, 14 * S), Image.Resampling.NEAREST)
            canvas.alpha_composite(tim, (tx, ty))
            tw = d.textlength(nm, font=f["tab"])
            d.text((tx + (37 * S - tw) / 2, ty + 2 * S), nm, fill=(255, 255, 255) if i == active_tab else (190, 192, 198), font=f["tab"])
    cx = Image.open(io.BytesIO(tex["textures/celestiaui/btn_close.png"])).convert("RGBA").resize((14 * S, 14 * S), Image.Resampling.NEAREST)
    canvas.alpha_composite(cx, (sx + (w - 20) * S, sy + 4 * S))
    if show_tutup:
        hub = Image.open(io.BytesIO(tex["textures/celestiaui/btn_hub.png"])).convert("RGBA").resize((104 * S, 14 * S), Image.Resampling.NEAREST)
        hbx, hby = (640 // 2 - 49 - 52) * S, (360 // 2 + 120 - 7) * S
        canvas.alpha_composite(hub, (hbx, hby))
        hw = d.textlength("Kembali ke Hub", font=f["cta"])
        d.text((hbx + (104 * S - hw) / 2, hby + 2 * S), "Kembali ke Hub", fill=(255, 224, 142), font=f["cta"])
        tutup = Image.open(io.BytesIO(tex["textures/celestiaui/btn_tutup.png"])).convert("RGBA").resize((92 * S, 14 * S), Image.Resampling.NEAREST)
        tbx, tby = (640 // 2 + 55 - 46) * S, (360 // 2 + 120 - 7) * S
        canvas.alpha_composite(tutup, (tbx, tby))
        tw = d.textlength("Tutup", font=f["cta"])
        d.text((tbx + (92 * S - tw) / 2, tby + 2 * S), "Tutup", fill=(244, 242, 236), font=f["cta"])


def render_all_previews(tex: dict[str, bytes]) -> None:
    PREVIEW_DIR.mkdir(parents=True, exist_ok=True)
    S = 2
    f = _fonts(S)
    sx, sy = (640 - 432) // 2 * S, ((360 - 222) // 2 - 7) * S

    def render_hub(name: str, title: str, sheet_key: str, section: str, active_tab: int, tiles: list[tuple[str, str, str, str]], hero: tuple[str, str, str, str, bool, str, bool], page_idx: int, total_pages: int, footer: str):
        c = _preview_base(S)
        sheet = Image.open(io.BytesIO(tex[f"textures/celestiaui/{sheet_key}.png"])).convert("RGBA").resize((432 * S, 222 * S), Image.Resampling.LANCZOS)
        c.alpha_composite(sheet, (sx, sy))
        _draw_chrome(c, tex, f, sx, sy, S, title, active_tab)
        d = ImageDraw.Draw(c)
        ht, hd1, hd2, hstat, online, hcta, green = hero
        d.text((sx + 18 * S, sy + 100 * S), ht, fill=(248, 248, 250), font=f["hero"])
        d.text((sx + 18 * S, sy + 114 * S), hd1, fill=(214, 212, 206), font=f["sub"])
        d.text((sx + 18 * S, sy + 125 * S), hd2, fill=(148, 150, 158), font=f["tiny"])
        dot_k = "dot_online" if online else "dot_cooldown"
        dot = Image.open(io.BytesIO(tex[f"textures/celestiaui/{dot_k}.png"])).convert("RGBA").resize((4 * S, 4 * S), Image.Resampling.NEAREST)
        c.alpha_composite(dot, (sx + 18 * S, sy + 140 * S))
        d.text((sx + 25 * S, sy + 137 * S), hstat, fill=(95, 200, 108) if online else (224, 120, 120), font=f["tiny"])
        cta = Image.open(io.BytesIO(tex[f"textures/celestiaui/{'cta_green' if green else 'cta_slate'}.png"])).convert("RGBA").resize((120 * S, 23 * S), Image.Resampling.NEAREST)
        c.alpha_composite(cta, (sx + 18 * S, sy + 161 * S))
        ctaw = d.textlength(hcta, font=f["cta"])
        d.text((sx + 18 * S + (120 * S - ctaw) / 2, sy + 167 * S), hcta, fill=(255, 255, 255), font=f["cta"])
        d.text((sx + 156 * S, sy + 26 * S), section, fill=(158, 160, 168), font=f["tiny"])
        ptxt = f"Hal. {page_idx + 1} / {total_pages}"
        d.text((sx + 423 * S - d.textlength(ptxt, font=f["tiny"]), sy + 26 * S), ptxt, fill=(125, 128, 134), font=f["tiny"])
        for i, (variant, icon_key, lbl, sub) in enumerate(tiles[:8]):
            col, row = i % 2, i // 2
            tx = sx + (156 + col * 136) * S
            ty = sy + round((48 + row * 54) * 0.75) * S
            tim = Image.open(io.BytesIO(tex[f"textures/celestiaui/tile_hub_{variant}.png"])).convert("RGBA").resize((131 * S, 36 * S), Image.Resampling.NEAREST)
            c.alpha_composite(tim, (tx, ty))
            ic = Image.open(io.BytesIO(tex[f"textures/celestiaui/icons/{icon_key}.png"])).convert("RGBA").resize((16 * S, 16 * S), Image.Resampling.NEAREST)
            c.alpha_composite(ic, (tx + 9 * S, ty + 9 * S))
            d.text((tx + 32 * S, ty + 8 * S), lbl, fill=(138, 140, 146) if variant == "dis" else (246, 246, 248), font=f["t_t"])
            d.text((tx + 32 * S, ty + 19 * S), sub, fill=(214, 110, 110) if variant == "dis" else (158, 160, 168), font=f["t_s"])
        uic = Image.open(io.BytesIO(tex["textures/celestiaui/icons/user.png"])).convert("RGBA").resize((10 * S, 10 * S), Image.Resampling.NEAREST)
        c.alpha_composite(uic, (sx + 10 * S, sy + 204 * S))
        d.text((sx + 24 * S, sy + 204 * S), footer, fill=(204, 205, 209), font=f["sub"])
        pl = Image.open(io.BytesIO(tex[f"textures/celestiaui/pg_l_{'on' if page_idx > 0 else 'off'}.png"])).convert("RGBA").resize((15 * S, 12 * S), Image.Resampling.NEAREST)
        pr = Image.open(io.BytesIO(tex[f"textures/celestiaui/pg_r_{'on' if page_idx + 1 < total_pages else 'off'}.png"])).convert("RGBA").resize((15 * S, 12 * S), Image.Resampling.NEAREST)
        c.alpha_composite(pl, (sx + 366 * S, sy + 204 * S))
        pt = f"{page_idx + 1} / {total_pages}"
        d.text((sx + (382 + 12.5) * S - d.textlength(pt, font=f["tiny"]) / 2, sy + 205 * S), pt, fill=(162, 164, 170), font=f["tiny"])
        c.alpha_composite(pr, (sx + 408 * S, sy + 204 * S))
        c.convert("RGB").save(PREVIEW_DIR / name, optimize=True)

    # 1. MENU CEPAT p1
    render_hub(
        "hub_page1.png", "MENU CEPAT", "sheet_hub_map", "FITUR SERVER", 0,
        [("std", "user", "Profil Saya", "Paspor, stat & tim"),
         ("std", "rtp", "Peta Dunia", "Squaremap & titik loka…"),
         ("std", "skills", "Keahlian", "Menu AuraSkills"),
         ("std", "jobs", "Pekerjaan", "Menu profesi"),
         ("std", "quests", "Misi", "Daftar misi aktif"),
         ("std", "shop", "Toko", "Toko item server"),
         ("std", "coinshop", "Coinshop", "Tukar Coins / rank"),
         ("std", "auction", "Lelang", "Balai lelang pemain")],
        ("Earth RTP", "Jelajahi peta bumi", "6 benua dan 3 dimensi", "6 benua siap", True, "PILIH LOKASI", True),
        0, 2, ".RiuRiuuu   /kits   /tags   /levels   /crules",
    )
    # 2. MENU CEPAT p2
    render_hub(
        "hub_page2.png", "MENU CEPAT", "sheet_hub_logo", "SOSIAL & LAINNYA", 0,
        [("std", "rewards", "Peti Hadiah", "Warp area crates"),
         ("std", "dailyrewards", "Hadiah", "Klaim bonus harian"),
         ("std", "weekendgrinder", "Vote", "Tautan vote server"),
         ("std", "teams", "Tim", "Menu tim EarthSMP"),
         ("std", "warps", "Teleport", "Hub TPA & warp"),
         ("std", "leaderboards", "Peringkat", "6 papan top server"),
         ("std", "help", "Panduan", "Wiki & tips bermain"),
         ("std", "gear", "Pengaturan", "Koordinat & suara")],
        ("CelestiaEarth", "Rank Member ke King", "Lihat keuntungan tier", "6 rank tersedia", True, "LIHAT RANK", True),
        1, 2, ".RiuRiuuu   /kits   /tags   /levels   /crules",
    )
    # 3. Earth RTP p1 (showing dynamic cooldown rose dot + disabled tile!)
    render_hub(
        "earthrtp_page1.png", "EARTH RTP", "sheet_hub_map", "PILIH BENUA", -1,
        [("ready", "cont_na", "Amerika Utara", "Siap teleport"),
         ("ready", "cont_sa", "Amerika Selatan", "Siap teleport"),
         ("dis",   "cont_eu", "Eropa", "Tunggu 42d"),
         ("ready", "cont_af", "Afrika", "Siap teleport"),
         ("ready", "cont_as", "Asia", "Siap teleport"),
         ("ready", "cont_au", "Australia", "Siap teleport"),
         ("std",   "mines", "Dimensi Lain", "Mining, Nether, End"),
         ("std",   "warps", "GUI /rtp", "Menu BetterRTP")],
        ("Peta Bumi", "Skala 24.000 x 12.000", "Cooldown 1m per lokasi", "1 lokasi cooldown", False, "GUI /EARTHRTP", False),
        0, 2, "Pilih benua di kanan untuk teleport acak",
    )
    # 4. Earth RTP p2 (Dimensions)
    render_hub(
        "earthrtp_page2.png", "EARTH RTP", "sheet_hub_dim", "PILIH DIMENSI", -1,
        [("ready", "mines", "Mining World", "Siap teleport"),
         ("ready", "nether", "Nether", "Siap teleport"),
         ("ready", "pw", "The End", "Siap teleport"),
         ("std",   "warps", "GUI /rtp", "Menu BetterRTP")],
        ("Dimensi Lain", "Mining, Nether, End", "Dunia resource & loot", "3 dimensi aktif", True, "KE 6 BENUA", False),
        1, 2, "Mining, Nether, dan The End memakai BetterRTP",
    )

    # 5. Profile Passport (other preview with crisp avatar + online dot + 8 KPIs + 6 action buttons)
    c = _preview_base(S)
    c.alpha_composite(Image.open(io.BytesIO(tex["textures/celestiaui/sheet_profile_other.png"])).convert("RGBA").resize((432 * S, 222 * S), Image.Resampling.LANCZOS), (sx, sy))
    _draw_chrome(c, tex, f, sx, sy, S, "PROFIL PEMAIN", 1)
    d = ImageDraw.Draw(c)
    d.text((sx + 279 * S, sy + 26 * S), "AKSI CEPAT", fill=(158, 160, 168), font=f["tiny"])
    d.text((sx + 45 * S, sy + 32 * S), ".RiuRiuuu", fill=(248, 248, 250), font=f["hero"])
    d.text((sx + 45 * S, sy + 44 * S), "KING   [MVP]", fill=(221, 166, 84), font=f["tiny"])
    dot = Image.open(io.BytesIO(tex["textures/celestiaui/dot_online.png"])).convert("RGBA").resize((4 * S, 4 * S), Image.Resampling.NEAREST)
    c.alpha_composite(dot, (sx + 15 * S, sy + 61 * S))
    d.text((sx + 22 * S, sy + 59 * S), "Online   Main: 12j 30m   Lv. 5", fill=(195, 225, 198), font=f["tiny"])
    c.alpha_composite(dot, (sx + 33 * S, sy + 49 * S))
    kpis = [("SALDO", "$123.90k", (110, 210, 120)), ("KOIN", "1.450", (221, 166, 84)),
            ("TIM", "Celestia", (244, 244, 246)), ("KLAIM", "4.200 blk", (225, 225, 228)),
            ("DAYA SKILL", "218", (137, 168, 194)), ("PEKERJAAN", "Miner / Farmer", (225, 225, 228)),
            ("TOTAL VOTE", "37", (244, 244, 246)), ("KILL / DEATH", "14 / 3", (224, 120, 120))]
    for k, (kl, kv, col) in enumerate(kpis):
        col_i, row_i = k % 2, k // 2
        kx = sx + (round((12 + col_i * 178) * 0.75) + 23) * S
        ky = sy + (round((102 + row_i * 36) * 0.75) + 2) * S
        d.text((kx, ky), kl, fill=(148, 150, 158), font=f["tiny"])
        d.text((kx, ky + 8 * S), kv, fill=col, font=f["tiny_b"])
    pacts = [("skills", "Keahlian", "Menu AuraSkills"), ("jobs", "Pekerjaan", "Menu profesi"),
             ("quests", "Misi", "Daftar misi"), ("deliveries", "Tas", "Backpack pemain"),
             ("teams", "Tim", "Menu tim"), ("rtp", "Peta Dunia", "Peta & titik")]
    pb_im = Image.open(io.BytesIO(tex["textures/celestiaui/pbtn_std.png"])).convert("RGBA").resize((144 * S, 24 * S), Image.Resampling.NEAREST)
    for r, (ik, tl, sb) in enumerate(pacts):
        py = sy + round((48 + r * 36) * 0.75) * S
        c.alpha_composite(pb_im, (sx + 279 * S, py))
        ic = Image.open(io.BytesIO(tex[f"textures/celestiaui/icons/{ik}.png"])).convert("RGBA").resize((14 * S, 14 * S), Image.Resampling.NEAREST)
        c.alpha_composite(ic, (sx + 286 * S, py + 5 * S))
        d.text((sx + 304 * S, py + 4 * S), tl, fill=(246, 246, 248), font=f["tiny_b"])
        d.text((sx + 304 * S, py + 13 * S), sb, fill=(158, 160, 168), font=f["tiny"])
    d.text((sx + 12 * S, sy + 205 * S), "Pilih tombol di kanan untuk membuka menu terkait", fill=(158, 160, 168), font=f["tiny"])
    c.convert("RGB").save(PREVIEW_DIR / "profile_passport.png", optimize=True)

    # 6. Wide Grid: Peta Dunia (with 2-line exact Java footer!)
    c = _preview_base(S)
    c.alpha_composite(Image.open(io.BytesIO(tex["textures/celestiaui/sheet_grid2.png"])).convert("RGBA").resize((432 * S, 222 * S), Image.Resampling.LANCZOS), (sx, sy))
    _draw_chrome(c, tex, f, sx, sy, S, "PETA DUNIA", 2)
    d = ImageDraw.Draw(c)
    map_tiles = [("ready", "rtp", "Buka Peta Web", "Squaremap interaktif"),
                 ("std", "npc", "Bagikan Lokasi", "Tampilkan di chat"),
                 ("std", "warps", "Spawn", "Jarak 182 blok"),
                 ("ready", "quests", "Simpan Lokasi", "Catat titik pribadi"),
                 ("std", "help", "Kelola Titik", "Hapus titik tersimpan")]
    for i, (var, ik, tl, sb) in enumerate(map_tiles):
        col, row = i % 2, i // 2
        tx = sx + (9 + col * 222) * S
        ty = sy + round((48 + row * 54) * 0.75) * S
        tim = Image.open(io.BytesIO(tex[f"textures/celestiaui/tile_wide_{var}.png"])).convert("RGBA").resize((192 * S, 36 * S), Image.Resampling.NEAREST)
        c.alpha_composite(tim, (tx, ty))
        ic = Image.open(io.BytesIO(tex[f"textures/celestiaui/icons/{ik}.png"])).convert("RGBA").resize((16 * S, 16 * S), Image.Resampling.NEAREST)
        c.alpha_composite(ic, (tx + 9 * S, ty + 9 * S))
        d.text((tx + 34 * S, ty + 8 * S), tl, fill=(246, 246, 248), font=f["t_t"])
        d.text((tx + 34 * S, ty + 19 * S), sb, fill=(158, 160, 168), font=f["t_s"])
    d.text((sx + 10 * S, sy + 199 * S), "X 124  Y 68  Z -412   Earth World   U   Plains", fill=(130, 210, 138), font=f["tiny"])
    d.text((sx + 10 * S, sy + 208 * S), "Titik (2/5): Rumah (14m)   Markas (320m)", fill=(221, 166, 84), font=f["tiny"])
    c.alpha_composite(Image.open(io.BytesIO(tex["textures/celestiaui/pg_l_off.png"])).convert("RGBA").resize((15 * S, 12 * S), Image.Resampling.NEAREST), (sx + 366 * S, sy + 202 * S))
    d.text((sx + (382 + 12.5) * S - d.textlength("1 / 1", font=f["tiny"]) / 2, sy + 203 * S), "1 / 1", fill=(162, 164, 170), font=f["tiny"])
    c.alpha_composite(Image.open(io.BytesIO(tex["textures/celestiaui/pg_r_off.png"])).convert("RGBA").resize((15 * S, 12 * S), Image.Resampling.NEAREST), (sx + 408 * S, sy + 202 * S))
    c.convert("RGB").save(PREVIEW_DIR / "grid_map.png", optimize=True)

    # 7. Split View: Papan Peringkat
    c = _preview_base(S)
    c.alpha_composite(Image.open(io.BytesIO(tex["textures/celestiaui/sheet_split.png"])).convert("RGBA").resize((432 * S, 222 * S), Image.Resampling.LANCZOS), (sx, sy))
    _draw_chrome(c, tex, f, sx, sy, S, "PAPAN PERINGKAT", -1)
    d = ImageDraw.Draw(c)
    lines = [("TOP SALDO TERKAYA", (221, 166, 84)), ("", (0, 0, 0)),
             ("#1 CellCrist — $4.2M", (245, 220, 120)),
             ("#2 .RiuRiuuu — $1.8M", (244, 244, 246)),
             ("#3 Kaze — $980k", (221, 166, 84)),
             ("#4 Arya — $710k", (200, 202, 206)),
             ("", (0, 0, 0)),
             ("Posisimu: #2 | $1.8M", (137, 168, 194))]
    for i, (ln, col) in enumerate(lines):
        if ln:
            d.text((sx + 16 * S, sy + (34 + i * 11) * S), ln, fill=col, font=f["sub"])
    rnames = [(True, "coinshop", "▸ Saldo"), (False, "bigmedal", "Koin"), (False, "skills", "Daya Skill"),
              (False, "weaponskins", "Kill"), (False, "jobs", "Waktu Main"), (False, "weekendgrinder", "Vote"),
              (False, "leaderboards", "GUI Lengkap")]
    for r, (act, ik, nm) in enumerate(rnames):
        ry = sy + round((38 + r * 27) * 0.75) * S
        rim = Image.open(io.BytesIO(tex[f"textures/celestiaui/row_{'act' if act else 'std'}.png"])).convert("RGBA").resize((144 * S, 17 * S), Image.Resampling.NEAREST)
        c.alpha_composite(rim, (sx + 279 * S, ry))
        ic = Image.open(io.BytesIO(tex[f"textures/celestiaui/icons/{ik}.png"])).convert("RGBA").resize((10 * S, 10 * S), Image.Resampling.NEAREST)
        c.alpha_composite(ic, (sx + 285 * S, ry + round(3.5 * S)))
        d.text((sx + 299 * S, ry + 4 * S), nm, fill=(255, 220, 140) if act else (232, 234, 238), font=f["tiny_b"] if act else f["tiny"])
    d.text((sx + 12 * S, sy + 205 * S), "Tekan Tutup atau [X] untuk menutup", fill=(158, 160, 168), font=f["tiny"])
    c.convert("RGB").save(PREVIEW_DIR / "split_top.png", optimize=True)

    # 8. Confirm Modal
    c = _preview_base(S)
    csx, csy = (640 - 306) // 2 * S, (360 - 111) // 2 * S
    c.alpha_composite(Image.open(io.BytesIO(tex["textures/celestiaui/sheet_confirm.png"])).convert("RGBA").resize((306 * S, 111 * S), Image.Resampling.LANCZOS), (csx, csy))
    _draw_chrome(c, tex, f, csx, csy, S, "KONFIRMASI TPA", -1, show_tutup=False, w=306)
    d = ImageDraw.Draw(c)
    d.text((csx + 14 * S, csy + 32 * S), "Kirim permintaan teleport ke CellCrist?", fill=(240, 240, 244), font=f["sub"])
    d.text((csx + 14 * S, csy + 44 * S), "Pemain harus menyetujui permintaanmu terlebih dahulu.", fill=(162, 164, 170), font=f["tiny"])
    cg = Image.open(io.BytesIO(tex["textures/celestiaui/cta_green.png"])).convert("RGBA").resize((137 * S, 22 * S), Image.Resampling.NEAREST)
    cs = Image.open(io.BytesIO(tex["textures/celestiaui/cta_slate.png"])).convert("RGBA").resize((137 * S, 22 * S), Image.Resampling.NEAREST)
    c.alpha_composite(cg, (csx + 12 * S, csy + 77 * S))
    c.alpha_composite(cs, (csx + 157 * S, csy + 77 * S))
    d.text((csx + 12 * S + (137 * S - d.textlength("Ya, Kirim", font=f["cta"])) / 2, csy + 82 * S), "Ya, Kirim", fill=(255, 255, 255), font=f["cta"])
    d.text((csx + 157 * S + (137 * S - d.textlength("Batal", font=f["cta"])) / 2, csy + 82 * S), "Batal", fill=(240, 240, 242), font=f["cta"])
    c.convert("RGB").save(PREVIEW_DIR / "confirm_tpa.png", optimize=True)


def validate_pack(entries: dict[str, bytes]) -> None:
    for p, data in entries.items():
        if p.endswith(".json"):
            json.loads(data.decode("utf-8"))

    sf = json.loads(entries["ui/server_form.json"].decode("utf-8"))
    missing = set()

    def scan(node):
        if isinstance(node, dict):
            tex_val = node.get("texture")
            if isinstance(tex_val, str) and tex_val.startswith("textures/celestiaui/") and f"{tex_val}.png" not in entries:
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

    for key, _ in ICON_KEYS:
        p = f"textures/celestiaui/icons/{key}.png"
        assert p in entries, f"Missing icon {p}"
        im = Image.open(io.BytesIO(entries[p]))
        assert im.size == (16, 16), f"Icon {p} size {im.size} != (16, 16)"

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

    # Strict Bedrock JSON UI wiring checks (prevent regression of image-31.png bugs):
    # 1. main_screen_content MUST mount server_form_factory for long_form + custom_form
    msc = sf["main_screen_content"]["modifications"][0]["value"]
    factories = [
        v["celestia_server_form_factory"]["factory"]
        for v in msc
        if isinstance(v, dict) and "celestia_server_form_factory" in v
    ]
    assert len(factories) == 1 and factories[0].get("name") == "server_form_factory", (
        "main_screen_content must mount celestia_server_form_factory"
    )
    assert factories[0]["control_ids"] == {
        "long_form": "@server_form.celestia_long_form_root",
        "custom_form": "@server_form.celestia_custom_form_root",
    }

    # 2. long_form, long_form_panel, custom_form must use global #title_text bindings
    for root_name in ("long_form", "long_form_panel", "custom_form"):
        vals = sf[root_name]["modifications"][0]["value"]
        assert vals[0].get("binding_type") == "global" and vals[0].get("binding_name") == "#title_text", (
            f"{root_name} must bind global #title_text"
        )

    # 3. Every collection_name='form_buttons' container MUST be a stack_panel with strictly 1
    #    direct child carrying collection_index; every button with collection_index MUST have
    #    strictly collection_details in its own bindings array.
    ci_count = 0

    def check_collections(node, path="root", parent_is_coll=False):
        nonlocal ci_count
        if isinstance(node, dict):
            is_coll = node.get("collection_name") == "form_buttons"
            if is_coll:
                assert node.get("type") == "stack_panel", f"{path} has collection_name=form_buttons with type={node.get('type')} (must be stack_panel)"
                direct_ci = 0
                for c in node.get("controls", []):
                    for ck, cv in c.items():
                        if isinstance(cv, dict) and "collection_index" in cv:
                            direct_ci += 1
                assert direct_ci == 1, f"{path} stack_panel must have strictly 1 direct collection_index child (got {direct_ci})"
            if "collection_index" in node:
                ci_count += 1
                assert parent_is_coll, f"{path} has collection_index without direct form_buttons stack_panel parent"
                if node.get("type") == "button":
                    assert node.get("bindings") == [
                        {"binding_type": "collection_details", "binding_collection_name": "form_buttons"}
                    ], f"{path} button bindings must be strictly collection_details (got {node.get('bindings')})"
            for k, v in node.items():
                if k == "controls" and isinstance(v, list):
                    for i, item in enumerate(v):
                        if isinstance(item, dict):
                            for ck, cv in item.items():
                                check_collections(cv, f"{path}.{ck}", parent_is_coll=is_coll)
                elif isinstance(v, dict):
                    check_collections(v, f"{path}.{k}", parent_is_coll=False)
                elif isinstance(v, list):
                    for i, item in enumerate(v):
                        check_collections(item, f"{path}.{k}[{i}]", parent_is_coll=False)

    check_collections(sf)
    assert ci_count >= 100, f"Expected >= 100 collection_index controls, got {ci_count}"

    # 4. Prevent regression of image-32/33/34.png bugs:
    #    - Never use raw type='scroll_view' with template prop 'scrolling_content' (must use @common.scrolling_panel)
    #    - Never put #visible bindings directly on a button's default/hover/pressed state root (state machine clobbers it!)
    #    - Every backdrop must use an explicit non-percentage size so [0, 0] main_screen_content never collapses it
    def check_v322(node, path="root"):
        if isinstance(node, dict):
            if node.get("type") == "scroll_view":
                assert "scrolling_content" not in node, f"{path} raw scroll_view cannot use 'scrolling_content'"
            if node.get("type") == "button":
                state_names = {node.get(k) for k in ("default_control", "hover_control", "pressed_control") if isinstance(node.get(k), str)}
                for item in node.get("controls", []):
                    if isinstance(item, dict):
                        for sk, sv in item.items():
                            if sk in state_names and isinstance(sv, dict):
                                has_vis = any(
                                    isinstance(b, dict) and b.get("target_property_name") == "#visible"
                                    for b in sv.get("bindings", [])
                                )
                                assert not has_vis, f"{path}.{sk} must not put #visible directly on button state root"
            for k, v in node.items():
                if k == "backdrop" and isinstance(v, dict):
                    sz = v.get("size", [0, 0])
                    assert isinstance(sz[0], int) and sz[0] >= 1920 and isinstance(sz[1], int) and sz[1] >= 1080, (
                        f"{path}.backdrop must have explicit fullscreen size (got {sz})"
                    )
                check_v322(v, f"{path}.{k}")
        elif isinstance(node, list):
            for i, item in enumerate(node):
                check_v322(item, f"{path}[{i}]")

    check_v322(sf)

    # 5. Assert v3.3.0 bottom-bar 'Kembali ke Hub' button contracts match BedrockFormRenderer.java
    hub_slots_found = []
    for item in sf["celestia_long_form_root"]["controls"]:
        if isinstance(item, dict):
            for sname, snode in item.items():
                if isinstance(snode, dict):
                    for c in snode.get("controls", []):
                        if isinstance(c, dict) and "bottom_hub_wrap" in c:
                            btn = c["bottom_hub_wrap"]["controls"][0]["bottom_hub_btn"]
                            hub_slots_found.append((sname, btn["collection_index"]))
    expected_slots = sorted([
        ("hub_menu_p1", 17), ("hub_menu_p2", 17),
        ("hub_rtp_p1", 17), ("hub_rtp_p2", 17),
        ("grid_map", 15), ("grid_menu", 15),
        ("profile_passport_self", 19), ("profile_passport_other", 19),
        ("split_view", 12),
    ])
    assert sorted(hub_slots_found) == expected_slots, (
        f"Hub slot mismatch: got {sorted(hub_slots_found)} expected {expected_slots}"
    )
    print(f"VALIDATION OK: server_form_factory + {ci_count} strict stack_panel slots + {len(hub_slots_found)} hub bottom buttons + @common.scrolling_panel + clean state roots + fullscreen backdrop")


def main() -> None:
    tex, _icons, _art = build_textures()
    manifest = {
        "format_version": 2,
        "header": {
            "name": "CelestiaUI v3.3.0 (Bedrock 1:1 Ore UI Dark)",
            "description": "Full 1:1 parity with Java CelestiaUI v3.3.0 (bottom 'Kembali ke Hub' button next to Tutup + Velocity Connect & PvP combat-guard + @common.scrolling_panel + live avatar)",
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

    render_all_previews(tex)
    print(f"ALL 8 PREVIEWS saved to {PREVIEW_DIR}")


if __name__ == "__main__":
    main()
