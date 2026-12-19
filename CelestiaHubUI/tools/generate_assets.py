#!/usr/bin/env python3
"""
Deterministic pixel-art asset, resource-pack, and illustrative preview builder
for CelestiaHubUI (Celestia Nation Hub) — v3 Reference-Matched Edition.

Matches the exact visual layout and hierarchy of the user's attached reference:
- Dark matte obsidian container (#0B0E14), crisp 1px border (#232A38), NO crest.
- Bold white "Choose your game" + live "{online} players online · hover a mode, click to join".
- Top-right slate-blue tab buttons ("Games" | "Wardrobe" | "Skills" | "x").
- Three tall color-coded cards:
  * Survival: bright emerald rim (#72E853), 144x81 branded banner, green title, forest PLAY [1]
  * Skyblock: subtle slate / sky-blue hover rim (#52A8FF), 144x81 branded banner, blue title, navy PLAY [2]
  * KitPvP:   subtle slate / warm amber hover rim (#E8963A), 144x81 branded banner, amber title, bronze PLAY [3]
- Full-width bottom detail strip with left vertical accent bar & right join hint.

Design guardrails honored:
- Zero AI imagery, zero anti-aliasing, zero blur/glow, nearest-neighbor scaling.
- Strict <= 16 colors per UI sprite/icon, <= 48 crisp opaque colors per 144x81 banner.
- Every 9-slice UI panel/button ships Java .png.mcmeta + Bedrock .json sidecars.
- Zero text fonts bundled in packs (Java stays on minecraft:default, Bedrock on Mojangles).
- Zero collisions with CelestiaEarth Java/Bedrock packs.
"""

from __future__ import annotations

import hashlib
import json
import shutil
import sys
import zipfile
from pathlib import Path
from typing import Dict, List, Tuple

import yaml
from PIL import Image

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from voxel_banners import (  # noqa: E402
    build_kitpvp_banner,
    build_skyblock_banner,
    build_survival_banner,
)

ROOT = SCRIPT_DIR.parent
REPO_ROOT = ROOT.parent
CONFIG_PATH = ROOT / "src" / "main" / "resources" / "config.yml"
ASSETS_OUT = ROOT / "assets-generated"
MERGE_OUT = ROOT / "merge-snippets"
PREVIEW_OUT = ROOT / "preview"
DIST_OUT = REPO_ROOT / "dist"

JAVA_PACK_NAME = "CelestiaHubUI-Java-RP-v1.0.0.zip"
BEDROCK_PACK_NAME = "CelestiaHubUI-Bedrock-RP-v1.0.0.mcpack"

BEDROCK_HEADER_UUID = "9c4e7a12-5f3b-4d86-a21e-6c0b8d74e101"
BEDROCK_MODULE_UUID = "4a81d6c5-2e97-4b38-91f4-3e5d7a9c2b02"

RGBA = Tuple[int, int, int, int]


def hex_rgba(h: str, a: int = 255) -> RGBA:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


# Palette matching the user's reference screenshot (strict <= 16 colors per UI sprite)
P = {
    "outer": hex_rgba("#06080C"),
    "bg": hex_rgba("#0B0E14"),
    "panel_rim": hex_rgba("#232A38"),
    "card_bg": hex_rgba("#10141D"),
    "card_rim": hex_rgba("#293242"),
    "strip_bg": hex_rgba("#111622"),
    "strip_rim": hex_rgba("#222A3A"),
    "nav_bg": hex_rgba("#141923"),
    "nav_rim": hex_rgba("#273041"),
    "nav_act": hex_rgba("#222C3E"),
    "nav_act_rim": hex_rgba("#3D4D68"),
    "nav_hov": hex_rgba("#1B2331"),
    "text": hex_rgba("#F4F6FA"),
    "muted": hex_rgba("#9AA4B6"),
    "dim": hex_rgba("#6A7488"),
    # Mode accents & button tints
    "surv_rim": hex_rgba("#7AE856"),
    "surv_btn": hex_rgba("#1E3A25"),
    "surv_btn_hov": hex_rgba("#295033"),
    "surv_btn_prs": hex_rgba("#152A1B"),
    "surv_btn_rim": hex_rgba("#3B6B46"),
    "sky_rim": hex_rgba("#52A8FF"),
    "sky_btn": hex_rgba("#1C324E"),
    "sky_btn_hov": hex_rgba("#274469"),
    "sky_btn_prs": hex_rgba("#132338"),
    "sky_btn_rim": hex_rgba("#3E628E"),
    "pvp_rim": hex_rgba("#E8963A"),
    "pvp_btn": hex_rgba("#3D281A"),
    "pvp_btn_hov": hex_rgba("#543622"),
    "pvp_btn_prs": hex_rgba("#291A11"),
    "pvp_btn_rim": hex_rgba("#734C2C"),
}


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


def chamfer_1px(img: Image.Image, border_col: RGBA) -> None:
    w, h = img.size
    for cx, cy in [(0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)]:
        px(img, cx, cy, (0, 0, 0, 0))
    for cx, cy in [(1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)]:
        px(img, cx, cy, border_col)


def make_bordered_box(w: int, h: int, fill: RGBA, rim: RGBA, thick: int = 1) -> Image.Image:
    img = new_canvas(w, h)
    rect(img, 0, 0, w - 1, h - 1, fill)
    for t in range(thick):
        hline(img, 0, w - 1, t, rim)
        hline(img, 0, w - 1, h - 1 - t, rim)
        vline(img, t, 0, h - 1, rim)
        vline(img, w - 1 - t, 0, h - 1, rim)
    chamfer_1px(img, rim)
    return img


def make_hub_crest() -> Image.Image:
    """16x16 Celestia pack icon (used only as pack.png / pack_icon.png)."""
    img = new_canvas(16, 16)
    art = [
        "................",
        "....oooooooo....",
        "...oGGGGGGGGoo..",
        "..oGLLGGGGLLGGo.",
        "..oGLGGGGGGGLGo.",
        "..oGGGSGGSGGGGo.",
        "..oGGSSSSSSGGGo.",
        "..oGGSSWWSSGGGo.",
        "..oGGSSWWSSGGGo.",
        "..oGGSSSSSSGGGo.",
        "..oGGGSGGSGGGGo.",
        "..oGLGGGGGGGLGo.",
        "..oGLLGGGGLLGGo.",
        "...ooGGGGGGooo..",
        ".....oooooo.....",
        "................",
    ]
    cmap = {
        ".": P["bg"],
        "o": P["outer"],
        "G": P["panel_rim"],
        "L": P["surv_rim"],
        "S": P["sky_rim"],
        "W": P["text"],
    }
    for y, row in enumerate(art):
        for x, ch in enumerate(row):
            img.putpixel((x, y), cmap[ch])
    return img


def java_nineslice_mcmeta(w: int, h: int, border: int) -> dict:
    return {
        "gui": {
            "scaling": {
                "type": "nine_slice",
                "width": w,
                "height": h,
                "border": {"left": border, "top": border, "right": border, "bottom": border},
            }
        }
    }


def bedrock_nineslice_json(w: int, h: int, border: int) -> dict:
    return {"nineslice_size": border, "base_size": [w, h]}


# ---------------------------------------------------------------------------
# Bedrock ui/server_form.json — Exact visual match to user's reference image
# Non-destructive modifications + §c§h§u§b / §c§h§u§i isolation + Mojangles
# ---------------------------------------------------------------------------

def build_bedrock_server_form(cfg: dict) -> dict:
    games_tag = str(cfg["bedrock"]["games-title-tag"])
    sub_tag = str(cfg["bedrock"]["sub-title-tag"])
    play_label = str(cfg["ui"]["play-button-label"])
    games = [g for g in cfg["games"] if g.get("enabled", True)]

    def make_mode_play_btn(card_id: str, accent_rgb: List[float]) -> dict:
        return {
            "type": "button",
            "size": ["100%", 22],
            "layer": 6,
            "focus_enabled": True,
            "focus_magnet_enabled": True,
            "focus_wrap_enabled": True,
            "default_control": "default",
            "hover_control": "hover",
            "pressed_control": "pressed",
            "$play_text|default": play_label,
            "$hotkey_text|default": "",
            "button_mappings": [
                {"from_button_id": "button.menu_select", "to_button_id": "button.form_button_click", "mapping_type": "pressed"},
                {"from_button_id": "button.menu_ok", "to_button_id": "button.form_button_click", "mapping_type": "focused"},
            ],
            "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}],
            "controls": [
                {
                    "default": {
                        "type": "image",
                        "texture": f"textures/ui/celestiahub/btn_play_{card_id}",
                        "size": ["100%", "100%"],
                        "controls": [
                            {
                                "label": {
                                    "type": "label",
                                    "text": "$play_text",
                                    "color": [0.957, 0.965, 0.98],
                                    "shadow": True,
                                    "font_scale_factor": 0.9,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "layer": 7,
                                }
                            },
                            {
                                "hotkey": {
                                    "type": "label",
                                    "text": "$hotkey_text",
                                    "color": accent_rgb,
                                    "font_scale_factor": 0.78,
                                    "anchor_from": "right_middle",
                                    "anchor_to": "right_middle",
                                    "offset": [-6, 0],
                                    "layer": 7,
                                }
                            },
                        ],
                    }
                },
                {
                    "hover": {
                        "type": "image",
                        "texture": f"textures/ui/celestiahub/btn_play_{card_id}_hover",
                        "size": ["100%", "100%"],
                        "controls": [
                            {
                                "label": {
                                    "type": "label",
                                    "text": "$play_text",
                                    "color": [1.0, 1.0, 1.0],
                                    "shadow": True,
                                    "font_scale_factor": 0.9,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "layer": 7,
                                }
                            },
                            {
                                "hotkey": {
                                    "type": "label",
                                    "text": "$hotkey_text",
                                    "color": [1.0, 1.0, 1.0],
                                    "font_scale_factor": 0.78,
                                    "anchor_from": "right_middle",
                                    "anchor_to": "right_middle",
                                    "offset": [-6, 0],
                                    "layer": 7,
                                }
                            },
                        ],
                    }
                },
                {
                    "pressed": {
                        "type": "image",
                        "texture": f"textures/ui/celestiahub/btn_play_{card_id}_pressed",
                        "size": ["100%", "100%"],
                        "controls": [
                            {
                                "label": {
                                    "type": "label",
                                    "text": "$play_text",
                                    "color": [0.85, 0.88, 0.92],
                                    "shadow": False,
                                    "font_scale_factor": 0.9,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "offset": [0, 1],
                                    "layer": 7,
                                }
                            }
                        ],
                    }
                },
            ],
        }

    def hex_rgb01(h: str) -> List[float]:
        h = h.lstrip("#")
        return [round(int(h[0:2], 16) / 255.0, 3), round(int(h[2:4], 16) / 255.0, 3), round(int(h[4:6], 16) / 255.0, 3)]

    def make_card(index: int, g: dict) -> dict:
        cid = str(g["id"])
        accent = hex_rgb01(str(g.get("accent-color", "#52A8FF")))
        hk = str(g.get("hotkey", str(index + 1)))
        return {
            f"card_{cid}": {
                "type": "image",
                "texture": f"textures/ui/celestiahub/card_{cid}",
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
                                        "texture": f"textures/ui/celestiahub/banners/{cid}",
                                        "size": ["100%", 76],
                                        "keep_ratio": True,
                                        "layer": 5,
                                    }
                                },
                                {"gap_a": {"type": "panel", "size": ["100%", 6]}},
                                {
                                    "accent_dash": {
                                        "type": "image",
                                        "texture": "textures/ui/Black",
                                        "color": accent,
                                        "size": [18, 2],
                                        "layer": 5,
                                    }
                                },
                                {"gap_dash": {"type": "panel", "size": ["100%", 3]}},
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
                                                    "text_alignment": "left",
                                                    "color": accent,
                                                    "shadow": True,
                                                    "font_scale_factor": 0.72,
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
                                    "play_btn_col": {
                                        "type": "stack_panel",
                                        "orientation": "vertical",
                                        "size": ["100%", 22],
                                        "collection_name": "form_buttons",
                                        "controls": [
                                            {
                                                f"play_button_{index}@server_form.celestiahub_play_btn_{cid}": {
                                                    "collection_index": index,
                                                    "$play_text": play_label,
                                                    "$hotkey_text": hk,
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
                "controls": [{f"{tab_id}@{template}": {"collection_index": index}}],
            }
        }

    # Featured default detail strip text pulled directly from config.yml (first enabled game)
    featured = games[0] if games else {"name": "Survival", "detail": "", "accent-color": "#72E853"}
    feat_accent = hex_rgb01(str(featured.get("accent-color", "#72E853")))

    out = {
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
                                    "control_ids": {"long_form": "@server_form.celestiahub_long_form_router"},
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
                        {"binding_name": "#title_text"},
                        {
                            "binding_type": "view",
                            "source_property_name": f"((#title_text - '{games_tag}' - '{sub_tag}') = #title_text)",
                            "target_property_name": "#visible",
                        },
                    ],
                }
            ]
        },
        "celestiahub_nav_button": {
            "type": "button",
            "size": [48, 20],
            "layer": 6,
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
            "bindings": [
                {"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"},
                {"binding_type": "collection_details", "binding_collection_name": "form_buttons"},
                {"binding_type": "view", "source_property_name": "(not (#form_button_text = ''))", "target_property_name": "#visible"},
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
                                    "color": [0.604, 0.643, 0.714],
                                    "shadow": False,
                                    "font_scale_factor": 0.8,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "layer": 7,
                                    "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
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
                                    "color": [0.957, 0.965, 0.98],
                                    "shadow": True,
                                    "font_scale_factor": 0.8,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "layer": 7,
                                    "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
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
                                    "font_scale_factor": 0.8,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "offset": [0, 1],
                                    "layer": 7,
                                    "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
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
                                    "color": [0.957, 0.965, 0.98],
                                    "shadow": True,
                                    "font_scale_factor": 0.8,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "layer": 7,
                                    "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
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
                                    "font_scale_factor": 0.8,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "layer": 7,
                                    "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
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
                                    "font_scale_factor": 0.8,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "offset": [0, 1],
                                    "layer": 7,
                                    "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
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
            "$close_button_panel_size": [12, 12],
            "$close_button_to_button_id": "button.menu_exit",
            "bindings": [],
        },
        "celestiahub_long_form_router": {
            "type": "panel",
            "size": ["100%", "100%"],
            "controls": [
                {"games_screen@server_form.celestiahub_games_screen": {}},
                {"sub_screen@server_form.celestiahub_sub_screen": {}},
            ],
        },
        "celestiahub_games_screen": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": [
                {"binding_name": "#title_text"},
                {
                    "binding_type": "view",
                    "source_property_name": f"(not ((#title_text - '{games_tag}') = #title_text))",
                    "target_property_name": "#visible",
                },
            ],
            "controls": [
                {
                    "dim_bg": {
                        "type": "image",
                        "texture": "textures/ui/Black",
                        "alpha": 0.72,
                        "size": ["100%", "100%"],
                        "layer": 1,
                    }
                },
                {
                    "hub_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/panel_hub",
                        "size": ["96%", "94%"],
                        "max_size": [488, 250],
                        "min_size": [280, 192],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [
                            {
                                "inner": {
                                    "type": "stack_panel",
                                    "orientation": "vertical",
                                    "size": ["100% - 26px", "100% - 22px"],
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "layer": 3,
                                    "controls": [
                                        {
                                            "header": {
                                                "type": "stack_panel",
                                                "orientation": "horizontal",
                                                "size": ["100%", 26],
                                                "controls": [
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
                                                                        "color": [0.957, 0.965, 0.98],
                                                                        "shadow": True,
                                                                        "size": ["100%", 12],
                                                                        "layer": 5,
                                                                        "bindings": [
                                                                            {"binding_name": "#title_text"},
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
                                                                        "color": [0.56, 0.60, 0.69],
                                                                        "shadow": False,
                                                                        "font_scale_factor": 0.72,
                                                                        "size": ["100%", 9],
                                                                        "layer": 5,
                                                                        "bindings": [{"binding_name": "#form_text"}],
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
                                                                {"nav_gap_1": {"type": "panel", "size": [4, 1]}},
                                                                make_nav_tab(4, "tab_wardrobe", False),
                                                                {"nav_gap_2": {"type": "panel", "size": [4, 1]}},
                                                                make_nav_tab(5, "tab_skills", False),
                                                                {"nav_gap_3": {"type": "panel", "size": [6, 1]}},
                                                                {"close_btn@server_form.celestiahub_close_button": {}},
                                                            ],
                                                        }
                                                    },
                                                ],
                                            }
                                        },
                                        {"header_gap": {"type": "panel", "size": ["100%", 8]}},
                                        {
                                            "cards_row": {
                                                "type": "stack_panel",
                                                "orientation": "horizontal",
                                                "size": ["100%", "fill"],
                                                "controls": [
                                                    make_card(0, games[0]),
                                                    {"card_gap_1": {"type": "panel", "size": [7, "100%"]}},
                                                    make_card(1, games[1]),
                                                    {"card_gap_2": {"type": "panel", "size": [7, "100%"]}},
                                                    make_card(2, games[2]),
                                                ],
                                            }
                                        },
                                        {"strip_gap": {"type": "panel", "size": ["100%", 7]}},
                                        {
                                            "detail_strip": {
                                                "type": "image",
                                                "texture": "textures/ui/celestiahub/detail_strip",
                                                "size": ["100%", 26],
                                                "layer": 4,
                                                "controls": [
                                                    {
                                                        "strip_accent": {
                                                            "type": "image",
                                                            "texture": "textures/ui/Black",
                                                            "color": feat_accent,
                                                            "size": [3, "100% - 2px"],
                                                            "anchor_from": "left_middle",
                                                            "anchor_to": "left_middle",
                                                            "offset": [1, 0],
                                                            "layer": 5,
                                                        }
                                                    },
                                                    {
                                                        "strip_texts": {
                                                            "type": "stack_panel",
                                                            "orientation": "vertical",
                                                            "size": ["100% - 90px", "100%c"],
                                                            "anchor_from": "left_middle",
                                                            "anchor_to": "left_middle",
                                                            "offset": [10, 0],
                                                            "controls": [
                                                                {
                                                                    "strip_title": {
                                                                        "type": "label",
                                                                        "text": str(featured.get("name", "")),
                                                                        "color": feat_accent,
                                                                        "shadow": True,
                                                                        "font_scale_factor": 0.78,
                                                                        "size": ["100%", 9],
                                                                    }
                                                                },
                                                                {
                                                                    "strip_desc": {
                                                                        "type": "label",
                                                                        "text": str(featured.get("detail", "")),
                                                                        "color": [0.72, 0.76, 0.83],
                                                                        "font_scale_factor": 0.7,
                                                                        "size": ["100%", 9],
                                                                    }
                                                                },
                                                            ],
                                                        }
                                                    },
                                                    {
                                                        "strip_hint": {
                                                            "type": "label",
                                                            "text": "TAP TO JOIN",
                                                            "color": [0.46, 0.51, 0.60],
                                                            "font_scale_factor": 0.7,
                                                            "anchor_from": "right_middle",
                                                            "anchor_to": "right_middle",
                                                            "offset": [-10, 0],
                                                        }
                                                    },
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
                {"binding_name": "#title_text"},
                {
                    "binding_type": "view",
                    "source_property_name": f"(not ((#title_text - '{sub_tag}') = #title_text))",
                    "target_property_name": "#visible",
                },
            ],
            "controls": [
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.72, "size": ["100%", "100%"], "layer": 1}},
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
                                    "size": ["100% - 20px", "100% - 18px"],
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
                                                        "sub_title": {
                                                            "type": "label",
                                                            "text": "#text",
                                                            "color": [0.957, 0.965, 0.98],
                                                            "shadow": True,
                                                            "size": ["fill", 12],
                                                            "layer": 5,
                                                            "bindings": [
                                                                {"binding_name": "#title_text"},
                                                                {"binding_type": "view", "source_property_name": f"(#title_text - '{sub_tag}')", "target_property_name": "#text"},
                                                            ],
                                                        }
                                                    },
                                                    {"close_btn@server_form.celestiahub_close_button": {}},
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
                            }
                        ],
                    }
                },
            ],
        },
    }

    for g in games[:3]:
        cid = str(g["id"])
        out[f"celestiahub_play_btn_{cid}"] = make_mode_play_btn(cid, hex_rgb01(str(g.get("accent-color", "#52A8FF"))))
    return out


# ---------------------------------------------------------------------------
# Proportional mixed-case Minecraft-proportion pixel font (PREVIEW PNG ONLY!)
# ---------------------------------------------------------------------------

MC_FONT_GLYPHS: Dict[str, Tuple[int, List[str]]] = {
    "A": (0, [".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"]),
    "B": (0, ["####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."]),
    "C": (0, [".####", "#....", "#....", "#....", "#....", "#....", ".####"]),
    "D": (0, ["####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."]),
    "E": (0, ["#####", "#....", "#....", "####.", "#....", "#....", "#####"]),
    "F": (0, ["#####", "#....", "#....", "####.", "#....", "#....", "#...."]),
    "G": (0, [".####", "#....", "#....", "#..##", "#...#", "#...#", ".###."]),
    "H": (0, ["#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"]),
    "I": (0, ["###", ".#.", ".#.", ".#.", ".#.", ".#.", "###"]),
    "J": (0, ["..###", "...#.", "...#.", "...#.", "#..#.", "#..#.", ".##.."]),
    "K": (0, ["#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"]),
    "L": (0, ["#....", "#....", "#....", "#....", "#....", "#....", "#####"]),
    "M": (0, ["#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"]),
    "N": (0, ["#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#", "#...#"]),
    "O": (0, [".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."]),
    "P": (0, ["####.", "#...#", "#...#", "####.", "#....", "#....", "#...."]),
    "Q": (0, [".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"]),
    "R": (0, ["####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"]),
    "S": (0, [".####", "#....", "#....", ".###.", "....#", "....#", "####."]),
    "T": (0, ["#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."]),
    "U": (0, ["#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."]),
    "V": (0, ["#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#.."]),
    "W": (0, ["#...#", "#...#", "#...#", "#.#.#", "#.#.#", "##.##", "#...#"]),
    "X": (0, ["#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"]),
    "Y": (0, ["#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."]),
    "Z": (0, ["#####", "....#", "...#.", "..#..", ".#...", "#....", "#####"]),
    "a": (2, [".###.", "....#", ".####", "#...#", "#..##", ".##.#"]),
    "b": (0, ["#....", "#....", "####.", "#...#", "#...#", "#...#", "####."]),
    "c": (2, [".####", "#....", "#....", "#....", ".####"]),
    "d": (0, ["....#", "....#", ".####", "#...#", "#...#", "#...#", ".####"]),
    "e": (2, [".###.", "#...#", "#####", "#....", ".####"]),
    "f": (0, [".##", "#..", "###", "#..", "#..", "#..", "#.."]),
    "g": (2, [".####", "#...#", "#...#", ".####", "....#", ".###."]),
    "h": (0, ["#....", "#....", "####.", "#...#", "#...#", "#...#", "#...#"]),
    "i": (0, ["#", ".", "#", "#", "#", "#", "#"]),
    "j": (0, ["..#", "...", "..#", "..#", "..#", "#.#", ".#."]),
    "k": (0, ["#...", "#..#", "#.#.", "##..", "#.#.", "#..#", "#..#"]),
    "l": (0, ["#.", "#.", "#.", "#.", "#.", "#.", ".#"]),
    "m": (2, ["##.#.", "#.#.#", "#.#.#", "#...#", "#...#"]),
    "n": (2, ["####.", "#...#", "#...#", "#...#", "#...#"]),
    "o": (2, [".###.", "#...#", "#...#", "#...#", ".###."]),
    "p": (2, ["####.", "#...#", "#...#", "####.", "#....", "#...."]),
    "q": (2, [".####", "#...#", "#...#", ".####", "....#", "....#"]),
    "r": (2, ["#.###", "##...", "#....", "#....", "#...."]),
    "s": (2, [".####", "#....", ".###.", "....#", "####."]),
    "t": (0, [".#.", ".#.", "###", ".#.", ".#.", ".#.", "..#"]),
    "u": (2, ["#...#", "#...#", "#...#", "#..##", ".##.#"]),
    "v": (2, ["#...#", "#...#", "#...#", ".#.#.", "..#.."]),
    "w": (2, ["#...#", "#...#", "#.#.#", "#.#.#", ".#.#."]),
    "x": (2, ["#...#", ".#.#.", "..#..", ".#.#.", "#...#"]),
    "y": (2, ["#...#", "#...#", ".####", "....#", ".###."]),
    "z": (2, ["#####", "...#.", "..#..", ".#...", "#####"]),
    "0": (0, [".###.", "#..##", "#.#.#", "#.#.#", "##..#", "#...#", ".###."]),
    "1": (0, [".#.", "##.", ".#.", ".#.", ".#.", ".#.", "###"]),
    "2": (0, [".###.", "#...#", "....#", "..##.", ".#...", "#....", "#####"]),
    "3": (0, ["####.", "....#", "....#", ".###.", "....#", "....#", "####."]),
    "4": (0, ["#...#", "#...#", "#...#", "#####", "....#", "....#", "....#"]),
    "5": (0, ["#####", "#....", "####.", "....#", "....#", "#...#", ".###."]),
    "6": (0, [".###.", "#....", "####.", "#...#", "#...#", "#...#", ".###."]),
    "7": (0, ["#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."]),
    "8": (0, [".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."]),
    "9": (0, [".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."]),
    " ": (0, ["..."]),
    "-": (3, ["###"]),
    "–": (3, ["####"]),
    ".": (6, ["#"]),
    ",": (5, [".#", "#."]),
    ":": (2, ["#", ".", ".", ".", "#"]),
    "&": (0, [".##..", "#..#.", ".##..", "#.#.#", "#..#.", "#.##.", ".##.#"]),
    "/": (0, ["...#", "...#", "..#.", "..#.", ".#..", "#...", "#..."]),
    "|": (0, ["#", "#", "#", "#", "#", "#", "#"]),
    "•": (3, ["##", "##"]),
    "·": (3, ["#"]),
    "(": (0, [".#", "#.", "#.", "#.", "#.", "#.", ".#"]),
    ")": (0, ["#.", ".#", ".#", ".#", ".#", ".#", "#."]),
    "+": (1, ["..#..", "..#..", "#####", "..#..", "..#.."]),
    "×": (2, ["#...#", ".#.#.", "..#..", ".#.#.", "#...#"]),
    "—": (3, ["#####"]),
}


def measure_mc_text(text: str, scale: int = 1, bold: bool = False) -> int:
    if not text:
        return 0
    step_gap = 2 if bold else 1
    return max(0, sum((len(MC_FONT_GLYPHS.get(ch, MC_FONT_GLYPHS[" "])[1][0]) + step_gap) * scale for ch in text) - step_gap * scale)


def draw_mc_text(img: Image.Image, x: int, y: int, text: str, color: RGBA, scale: int = 1,
                 shadow: RGBA | None = None, bold: bool = False) -> int:
    cursor = x
    for ch in text:
        y_off, rows = MC_FONT_GLYPHS.get(ch, MC_FONT_GLYPHS[" "])
        gw = len(rows[0])
        if shadow is not None:
            for ry, row in enumerate(rows):
                for rx, val in enumerate(row):
                    if val == "#":
                        rect(img, cursor + (rx + 1) * scale, y + (y_off + ry + 1) * scale,
                             cursor + (rx + 2) * scale - 1 + (scale if bold else 0),
                             y + (y_off + ry + 2) * scale - 1, shadow)
        for ry, row in enumerate(rows):
            for rx, val in enumerate(row):
                if val == "#":
                    rect(img, cursor + rx * scale, y + (y_off + ry) * scale,
                         cursor + (rx + 1) * scale - 1, y + (y_off + ry + 1) * scale - 1, color)
                    if bold:
                        rect(img, cursor + (rx + 1) * scale, y + (y_off + ry) * scale,
                             cursor + (rx + 2) * scale - 1, y + (y_off + ry + 1) * scale - 1, color)
        cursor += (gw + (2 if bold else 1)) * scale
    return cursor - x


def wrap_mc_text(text: str, max_px: int, scale: int = 1) -> List[str]:
    words = text.split()
    lines: List[str] = []
    cur = ""
    for word in words:
        cand = (cur + " " + word).strip()
        if measure_mc_text(cand, scale) <= max_px:
            cur = cand
        else:
            if cur:
                lines.append(cur)
            cur = word
    if cur:
        lines.append(cur)
    return lines


def nine_slice_render(sprite: Image.Image, target_w: int, target_h: int, border: int) -> Image.Image:
    sw, sh = sprite.size
    out = new_canvas(target_w, target_h)
    b = border
    out.paste(sprite.crop((0, 0, b, b)), (0, 0))
    out.paste(sprite.crop((sw - b, 0, sw, b)), (target_w - b, 0))
    out.paste(sprite.crop((0, sh - b, b, sh)), (0, target_h - b))
    out.paste(sprite.crop((sw - b, sh - b, sw, sh)), (target_w - b, target_h - b))
    out.paste(sprite.crop((b, 0, sw - b, b)).resize((max(1, target_w - 2 * b), b), Image.Resampling.NEAREST), (b, 0))
    out.paste(sprite.crop((b, sh - b, sw - b, sh)).resize((max(1, target_w - 2 * b), b), Image.Resampling.NEAREST), (b, target_h - b))
    out.paste(sprite.crop((0, b, b, sh - b)).resize((b, max(1, target_h - 2 * b)), Image.Resampling.NEAREST), (0, b))
    out.paste(sprite.crop((sw - b, b, sw, sh - b)).resize((b, max(1, target_h - 2 * b)), Image.Resampling.NEAREST), (target_w - b, b))
    out.paste(sprite.crop((b, b, sw - b, sh - b)).resize((max(1, target_w - 2 * b), max(1, target_h - 2 * b)), Image.Resampling.NEAREST), (b, b))
    return out


def render_preview(cfg: dict, sprites: dict) -> Path:
    """
    Razor-sharp illustrative preview matching exact visual proportions of the reference:
    - All pixel-art banners are scaled strictly at 2x nearest-neighbor (288x162).
    - Title uses 3x, card names 2x, tagline/features/details sleek 1x (zero text overflow,
      matching real Bedrock font_scale_factor ~0.68-0.72 vs banner resolution).
    - Top: Bedrock Edition (.mcpack JSON UI). Bottom: honest Java Paper Dialog API 1.21.7+.
    """
    W, H = 1040, 1068
    canvas = new_canvas(W, H, hex_rgba("#07090E"))

    # Top disclaimer strip
    rect(canvas, 0, 0, W - 1, 28, hex_rgba("#121620"))
    hline(canvas, 0, W - 1, 28, P["panel_rim"])
    disc = "Illustrative preview  ·  Not a live Minecraft screenshot  ·  2x integer pixel art"
    draw_mc_text(canvas, (W - measure_mc_text(disc, 1)) // 2, 10, disc, P["muted"], 1, P["outer"])

    title = str(cfg["ui"]["title"])
    subtitle = str(cfg["ui"]["subtitle"]).replace("{online}", "2")
    play_lbl = str(cfg["ui"]["play-button-label"])
    close_lbl = str(cfg["ui"]["close-button-label"])
    tabs = cfg["tabs"]
    tab_items = [(k, str(tabs[k]["label"])) for k in ("games", "info", "links") if tabs.get(k, {}).get("enabled", False)]
    games = [g for g in cfg["games"] if g.get("enabled", True)]

    # ------------------------------------------------------------------
    # SECTION 1: BEDROCK EDITION (Exact reference-matched .mcpack JSON UI)
    # ------------------------------------------------------------------
    lbl_be = "Bedrock Edition  ·  Floodgate SimpleForm + .mcpack JSON UI (matches reference)"
    draw_mc_text(canvas, 28, 44, lbl_be, P["surv_rim"], 2, P["outer"])

    bx, by, bw, bh = 28, 70, 984, 520
    canvas.alpha_composite(nine_slice_render(sprites["panel_hub"].resize((48, 48), Image.Resampling.NEAREST), bw, bh, 12), (bx, by))

    # Header (NO crest — bold white title + online subtitle + right pill tabs + X)
    draw_mc_text(canvas, bx + 28, by + 22, title, P["text"], 3, P["outer"])
    draw_mc_text(canvas, bx + 28, by + 54, subtitle, P["muted"], 2)

    tx = bx + bw - 28 - 34
    rect(canvas, tx, by + 26, tx + 33, by + 59, P["nav_bg"])
    hline(canvas, tx, tx + 33, by + 26, P["nav_rim"])
    hline(canvas, tx, tx + 33, by + 59, P["nav_rim"])
    vline(canvas, tx, by + 26, by + 59, P["nav_rim"])
    vline(canvas, tx + 33, by + 26, by + 59, P["nav_rim"])
    draw_mc_text(canvas, tx + 12, by + 38, "×", P["muted"], 2)
    tx -= 12

    for key, tlabel in reversed(tab_items):
        tw = max(92, measure_mc_text(tlabel, 2) + 34)
        tx -= tw
        spr = sprites["btn_nav_active"] if key == "games" else sprites["btn_nav"]
        canvas.alpha_composite(nine_slice_render(spr.resize((40, 40), Image.Resampling.NEAREST), tw, 34, 8), (tx, by + 26))
        tcol = P["text"] if key == "games" else P["muted"]
        draw_mc_text(canvas, tx + (tw - measure_mc_text(tlabel, 2)) // 2, by + 36, tlabel, tcol, 2, P["outer"] if key == "games" else None)
        tx -= 8

    # 3 Tall Color-Coded Mode Cards (exact 2x integer 288x162 branded banners!)
    card_w, card_h, gap = 304, 336, 12
    start_x = bx + (bw - (card_w * 3 + gap * 2)) // 2
    card_y = by + 92
    for idx, g in enumerate(games[:3]):
        cid = str(g["id"])
        cx = start_x + idx * (card_w + gap)
        accent = hex_rgba(str(g.get("accent-color", "#52A8FF")))
        card_spr = sprites[f"card_{cid}"].resize((48, 48), Image.Resampling.NEAREST)
        canvas.alpha_composite(nine_slice_render(card_spr, card_w, card_h, 10), (cx, card_y))
        banner_2x = sprites[f"banner_{cid}"].resize((288, 162), Image.Resampling.NEAREST)
        canvas.alpha_composite(banner_2x, (cx + (card_w - 288) // 2, card_y + 9))

        # Short colored accent dash under banner (left-aligned, matches reference!)
        rect(canvas, cx + 14, card_y + 184, cx + 48, card_y + 187, accent)
        # Mode title (colored, crisp 2x)
        draw_mc_text(canvas, cx + 14, card_y + 196, str(g["name"]), accent, 2, P["outer"])
        # Tagline & features (sleek crisp 1x -> HUGE breathing room, ZERO clipping!)
        draw_mc_text(canvas, cx + 14, card_y + 224, str(g["description"]), P["muted"], 1)
        draw_mc_text(canvas, cx + 14, card_y + 240, str(g.get("features", "")), P["dim"], 1)

        # Tinted PLAY button + right-aligned hotkey digit (1/2/3)
        pb_w, pb_h = card_w - 28, 46
        pb_x, pb_y = cx + 14, card_y + card_h - 60
        btn_spr = sprites[f"btn_play_{cid}"].resize((40, 40), Image.Resampling.NEAREST)
        canvas.alpha_composite(nine_slice_render(btn_spr, pb_w, pb_h, 8), (pb_x, pb_y))
        draw_mc_text(canvas, pb_x + (pb_w - measure_mc_text(play_lbl, 2, True)) // 2, pb_y + 16, play_lbl, P["text"], 2, P["outer"], bold=True)
        hk = str(g.get("hotkey", idx + 1))
        draw_mc_text(canvas, pb_x + pb_w - 22, pb_y + 16, hk, accent, 2)

    # Bottom detail strip (matches reference bar!)
    sx, sy, sw, sh = start_x, card_y + card_h + 18, card_w * 3 + gap * 2, 58
    canvas.alpha_composite(nine_slice_render(sprites["detail_strip"].resize((48, 48), Image.Resampling.NEAREST), sw, sh, 8), (sx, sy))
    feat = games[0]
    feat_acc = hex_rgba(str(feat["accent-color"]))
    rect(canvas, sx + 2, sy + 4, sx + 6, sy + sh - 5, feat_acc)
    draw_mc_text(canvas, sx + 20, sy + 12, str(feat["name"]), feat_acc, 2, P["outer"])
    draw_mc_text(canvas, sx + 20, sy + 35, str(feat.get("detail", "")), P["muted"], 1)
    hint = "TAP TO JOIN"
    draw_mc_text(canvas, sx + sw - measure_mc_text(hint, 1) - 20, sy + 25, hint, P["dim"], 1)

    # ------------------------------------------------------------------
    # SECTION 2: JAVA EDITION (Honest Native Paper Dialog API 1.21.7+)
    # ------------------------------------------------------------------
    lbl_je = "Java Edition (1.21.7+)  ·  Native Paper Dialog API + 144x81 Branded RP"
    draw_mc_text(canvas, 28, 610, lbl_je, P["sky_rim"], 2, P["outer"])
    lbl_je2 = "Honest note: native gray dialog buttons (full shader UI like reference requires boss-bar + GLSL core-shader engine)"
    draw_mc_text(canvas, 28, 632, lbl_je2, P["muted"], 1)

    jx, jy, jw, jh = 28, 650, 984, 376
    rect(canvas, jx, jy, jx + jw - 1, jy + jh - 1, hex_rgba("#12151C"))
    hline(canvas, jx, jx + jw - 1, jy, hex_rgba("#383F4E"))
    hline(canvas, jx, jx + jw - 1, jy + 1, hex_rgba("#383F4E"))
    hline(canvas, jx, jx + jw - 1, jy + jh - 1, P["outer"])
    vline(canvas, jx, jy, jy + jh - 1, hex_rgba("#383F4E"))
    vline(canvas, jx + jw - 1, jy, jy + jh - 1, P["outer"])

    draw_mc_text(canvas, jx + (jw - measure_mc_text(title, 3)) // 2, jy + 18, title, P["text"], 3, P["outer"])
    draw_mc_text(canvas, jx + (jw - measure_mc_text(subtitle, 1)) // 2, jy + 48, subtitle, P["muted"], 1)

    bx0 = jx + (jw - (288 * 3 + 16 * 2)) // 2
    for idx, g in enumerate(games[:3]):
        banner_2x = sprites[f"banner_{g['id']}"].resize((288, 162), Image.Resampling.NEAREST)
        canvas.alpha_composite(banner_2x, (bx0 + idx * 304, jy + 68))

    full_summary = "   |   ".join(f"{g['name']} - {g['description']}" for g in games[:3])
    draw_mc_text(canvas, jx + (jw - measure_mc_text(full_summary, 1)) // 2, jy + 244, full_summary, P["muted"], 1)

    def draw_vanilla_btn(x0: int, y0: int, w: int, h: int, text: str, fg: RGBA, scale: int = 2) -> None:
        rect(canvas, x0, y0, x0 + w - 1, y0 + h - 1, hex_rgba("#6E7178"))
        hline(canvas, x0, x0 + w - 1, y0, P["outer"])
        hline(canvas, x0, x0 + w - 1, y0 + h - 1, P["outer"])
        vline(canvas, x0, y0, y0 + h - 1, P["outer"])
        vline(canvas, x0 + w - 1, y0, y0 + h - 1, P["outer"])
        hline(canvas, x0 + 2, x0 + w - 3, y0 + 2, hex_rgba("#999DA6"))
        vline(canvas, x0 + 2, y0 + 2, y0 + h - 3, hex_rgba("#999DA6"))
        hline(canvas, x0 + 2, x0 + w - 3, y0 + h - 3, hex_rgba("#4A4C52"))
        tw = measure_mc_text(text, scale)
        draw_mc_text(canvas, x0 + (w - tw) // 2, y0 + (h - 7 * scale) // 2, text, fg, scale, hex_rgba("#1A1B1F"))

    for idx, g in enumerate(games[:3]):
        lbl = f"{play_lbl} {g['name']}  {g.get('hotkey', idx + 1)}"
        draw_vanilla_btn(bx0 + idx * 304, jy + 264, 288, 30, lbl, hex_rgba(str(g["accent-color"])), scale=2)

    for idx, (key, tlabel) in enumerate(tab_items[:3]):
        lbl = f"• {tlabel} •" if key == "games" else tlabel
        fg = P["surv_rim"] if key == "games" else hex_rgba("#E0E6F0")
        draw_vanilla_btn(bx0 + idx * 304, jy + 302, 288, 30, lbl, fg, scale=2)

    draw_vanilla_btn(jx + (jw - 200) // 2, jy + 340, 200, 26, close_lbl, hex_rgba("#B4BAC6"), scale=2)

    foot = "Same config.yml copy & 144x81 pixel banners  ·  Native MC fonts only in-game (Mojangles / minecraft:default)"
    draw_mc_text(canvas, (W - measure_mc_text(foot, 1)) // 2, H - 22, foot, P["dim"], 1)

    PREVIEW_OUT.mkdir(parents=True, exist_ok=True)
    out_path = PREVIEW_OUT / "celestiahub-preview.png"
    canvas.save(out_path, optimize=False)
    return out_path


def write_deterministic_zip(source_dir: Path, out_zip: Path) -> None:
    out_zip.parent.mkdir(parents=True, exist_ok=True)
    fixed_dt = (2026, 12, 19, 0, 0, 0)
    files = sorted(p for p in source_dir.rglob("*") if p.is_file())
    with zipfile.ZipFile(out_zip, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zf:
        for file_path in files:
            arcname = file_path.relative_to(source_dir).as_posix()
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
    if ASSETS_OUT.exists():
        shutil.rmtree(ASSETS_OUT)

    java_root = ASSETS_OUT / "java-rp"
    bedrock_root = ASSETS_OUT / "bedrock-rp"

    sprites = {
        "panel_hub": make_bordered_box(24, 24, P["bg"], P["panel_rim"], thick=1),
        "detail_strip": make_bordered_box(24, 24, P["strip_bg"], P["strip_rim"], thick=1),
        "card_survival": make_bordered_box(24, 24, P["card_bg"], P["surv_rim"], thick=2),
        "card_skyblock": make_bordered_box(24, 24, P["card_bg"], P["card_rim"], thick=1),
        "card_kitpvp": make_bordered_box(24, 24, P["card_bg"], P["card_rim"], thick=1),
        "btn_nav": make_bordered_box(20, 20, P["nav_bg"], P["nav_rim"], thick=1),
        "btn_nav_hover": make_bordered_box(20, 20, P["nav_hov"], P["nav_act_rim"], thick=1),
        "btn_nav_active": make_bordered_box(20, 20, P["nav_act"], P["nav_act_rim"], thick=1),
        "btn_play_survival": make_bordered_box(20, 20, P["surv_btn"], P["surv_btn_rim"], thick=1),
        "btn_play_survival_hover": make_bordered_box(20, 20, P["surv_btn_hov"], P["surv_rim"], thick=1),
        "btn_play_survival_pressed": make_bordered_box(20, 20, P["surv_btn_prs"], P["surv_btn_rim"], thick=1),
        "btn_play_skyblock": make_bordered_box(20, 20, P["sky_btn"], P["sky_btn_rim"], thick=1),
        "btn_play_skyblock_hover": make_bordered_box(20, 20, P["sky_btn_hov"], P["sky_rim"], thick=1),
        "btn_play_skyblock_pressed": make_bordered_box(20, 20, P["sky_btn_prs"], P["sky_btn_rim"], thick=1),
        "btn_play_kitpvp": make_bordered_box(20, 20, P["pvp_btn"], P["pvp_btn_rim"], thick=1),
        "btn_play_kitpvp_hover": make_bordered_box(20, 20, P["pvp_btn_hov"], P["pvp_rim"], thick=1),
        "btn_play_kitpvp_pressed": make_bordered_box(20, 20, P["pvp_btn_prs"], P["pvp_btn_rim"], thick=1),
        "hub_crest": make_hub_crest(),
        "banner_survival": build_survival_banner(),
        "banner_skyblock": build_skyblock_banner(),
        "banner_kitpvp": build_kitpvp_banner(),
    }

    pack_icon = sprites["hub_crest"].resize((64, 64), Image.Resampling.NEAREST)
    nineslice_specs = {
        "panel_hub": (24, 24, 6),
        "detail_strip": (24, 24, 4),
        "card_survival": (24, 24, 5),
        "card_skyblock": (24, 24, 5),
        "card_kitpvp": (24, 24, 5),
        "btn_nav": (20, 20, 4),
        "btn_nav_hover": (20, 20, 4),
        "btn_nav_active": (20, 20, 4),
        "btn_play_survival": (20, 20, 4),
        "btn_play_survival_hover": (20, 20, 4),
        "btn_play_survival_pressed": (20, 20, 4),
        "btn_play_skyblock": (20, 20, 4),
        "btn_play_skyblock_hover": (20, 20, 4),
        "btn_play_skyblock_pressed": (20, 20, 4),
        "btn_play_kitpvp": (20, 20, 4),
        "btn_play_kitpvp_hover": (20, 20, 4),
        "btn_play_kitpvp_pressed": (20, 20, 4),
    }

    # --- Java Resource Pack ---
    j_font_tex = java_root / "assets" / "celestiahub" / "textures" / "font"
    j_gui_tex = java_root / "assets" / "celestiahub" / "textures" / "gui" / "sprites" / "celestiahub"
    j_font_tex.mkdir(parents=True, exist_ok=True)
    j_gui_tex.mkdir(parents=True, exist_ok=True)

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
    for name, (w, h, border) in nineslice_specs.items():
        sprites[name].save(j_gui_tex / f"{name}.png")
        write_json(j_gui_tex / f"{name}.png.mcmeta", java_nineslice_mcmeta(w, h, border))

    # Isolated bitmap font (144x81 exact 1:1 integer pixels, height=81, ascent=72)
    write_json(java_root / "assets" / "celestiahub" / "font" / "ui.json", {
        "providers": [
            {
                "type": "space",
                "advances": {
                    "\uE920": 4, "\uE921": 6, "\uE922": 8, "\uE923": 12,
                    "\uE924": 16, "\uE925": 40, "\uE926": -1, "\uE927": -4, "\uE928": -8,
                },
            },
            {"type": "bitmap", "file": "celestiahub:font/survival_banner.png", "height": 81, "ascent": 72, "chars": ["\uE901"]},
            {"type": "bitmap", "file": "celestiahub:font/skyblock_banner.png", "height": 81, "ascent": 72, "chars": ["\uE902"]},
            {"type": "bitmap", "file": "celestiahub:font/kitpvp_banner.png", "height": 81, "ascent": 72, "chars": ["\uE903"]},
        ]
    })

    # --- Bedrock Resource Pack (.mcpack) ---
    b_ui_tex = bedrock_root / "textures" / "ui" / "celestiahub"
    b_banners = b_ui_tex / "banners"
    b_ui_tex.mkdir(parents=True, exist_ok=True)
    b_banners.mkdir(parents=True, exist_ok=True)

    write_json(bedrock_root / "manifest.json", {
        "format_version": 2,
        "header": {
            "name": "CelestiaHubUI Resources",
            "description": "Original Celestia Nation Hub game-selector UI matching reference layout (isolated tags).",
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
    for name, (w, h, border) in nineslice_specs.items():
        sprites[name].save(b_ui_tex / f"{name}.png")
        write_json(b_ui_tex / f"{name}.json", bedrock_nineslice_json(w, h, border))

    server_form = build_bedrock_server_form(cfg)
    write_json(bedrock_root / "ui" / "server_form.json", server_form)

    games_tag = str(cfg["bedrock"]["games-title-tag"])
    sub_tag = str(cfg["bedrock"]["sub-title-tag"])
    MERGE_OUT.mkdir(parents=True, exist_ok=True)
    write_json(MERGE_OUT / "server_form_merge_snippet.json", {
        "_readme": (
            "Jika Anda menjalankan Geyser di Velocity dan sudah memiliki pack lain dengan ui/server_form.json "
            "(mis. CelestiaUI/Earth), JANGAN menimpa file tersebut. Gabungkan isi folder textures/ui/celestiahub/ "
            "lalu tambahkan factory, binding AND-chain pengaman long_form, dan semua kontrol celestiahub_* di bawah ini."
        ),
        "long_form_visibility_condition_to_and_chain": f"((#title_text - '{games_tag}' - '{sub_tag}') = #title_text)",
        "main_screen_content_modification_to_append": server_form["main_screen_content"]["modifications"][0]["value"][0],
        "control_ids_to_merge_into_server_form_factory": {"long_form": "@server_form.celestiahub_long_form_router"},
        "celestiahub_controls_to_copy": {k: v for k, v in server_form.items() if k.startswith("celestiahub_")},
    })

    java_zip = DIST_OUT / JAVA_PACK_NAME
    bedrock_mcpack = DIST_OUT / BEDROCK_PACK_NAME
    write_deterministic_zip(java_root, java_zip)
    write_deterministic_zip(bedrock_root, bedrock_mcpack)

    j_s1, j_s256 = sha1_sha256(java_zip)
    b_s1, b_s256 = sha1_sha256(bedrock_mcpack)
    (DIST_OUT / "CHECKSUMS.txt").write_text(
        f"# CelestiaHubUI v1.0.0 Resource Pack Checksums\n"
        f"# Use the Java SHA-1 in CelestiaHubUI/config.yml -> resource-pack.sha1\n\n"
        f"{JAVA_PACK_NAME}\n  size:   {java_zip.stat().st_size} bytes\n  sha1:   {j_s1}\n  sha256: {j_s256}\n\n"
        f"{BEDROCK_PACK_NAME}\n  size:   {bedrock_mcpack.stat().st_size} bytes\n  sha1:   {b_s1}\n  sha256: {b_s256}\n",
        encoding="utf-8",
    )

    preview_path = render_preview(cfg, sprites)
    print("Generated:")
    print(f"  Java RP:    {java_zip} ({java_zip.stat().st_size} bytes, sha1={j_s1})")
    print(f"  Bedrock RP: {bedrock_mcpack} ({bedrock_mcpack.stat().st_size} bytes, sha1={b_s1})")
    print(f"  Preview:    {preview_path} ({preview_path.stat().st_size} bytes)")


if __name__ == "__main__":
    main()
