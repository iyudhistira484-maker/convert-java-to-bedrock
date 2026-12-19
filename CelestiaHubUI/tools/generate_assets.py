#!/usr/bin/env python3
"""
Deterministic pixel-art asset, resource-pack, and illustrative preview builder
for CelestiaHubUI (Celestia Nation Hub) — v2 Sleek Deepslate Edition.

Design rules honored:
- Clean matte deepslate/obsidian floating game-selector layout inspired by
  LocoUI's minimalist fullscreen experience, with 100% original code, assets,
  branding, and naming (ZERO LocoUI/PHYNX code, logos, or textures copied).
- Three 128x80 orthographic isometric 3D voxel diorama banners (generated via
  voxel_banners.py with real 3-plane lighting, ambient occlusion, and point lights).
- Zero AI imagery, zero anti-aliasing, zero blur/glow, nearest-neighbor integer scaling.
- Strict <= 16 colors on every UI sprite/icon, <= 48 crisp opaque colors on each
  128x80 voxel diorama banner.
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

# Deterministic valid UUID v4s dedicated exclusively to CelestiaHubUI Bedrock RP
BEDROCK_HEADER_UUID = "9c4e7a12-5f3b-4d86-a21e-6c0b8d74e101"
BEDROCK_MODULE_UUID = "4a81d6c5-2e97-4b38-91f4-3e5d7a9c2b02"

RGBA = Tuple[int, int, int, int]


def hex_rgba(h: str, a: int = 255) -> RGBA:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


# ---------------------------------------------------------------------------
# Restrained Sleek Deepslate + Minecraft Emerald UI Palette (<= 16 colors!)
# 90% neutral dark stone, 10% crisp Minecraft emerald accent -> banners shine
# ---------------------------------------------------------------------------

UI_PALETTE = {
    "edge": hex_rgba("#07080B"),         # 1 crisp 1px outer frame
    "panel_dk": hex_rgba("#0F1218"),     # 2 recessed shadow / divider
    "panel": hex_rgba("#141820"),        # 3 main matte floating panel
    "card": hex_rgba("#1B202B"),         # 4 elevated game card fill
    "card_hi": hex_rgba("#232936"),      # 5 tab/card hover surface
    "rim_dk": hex_rgba("#262C38"),       # 6 subtle inner hairline
    "rim": hex_rgba("#323949"),          # 7 crisp 1px top/left bevel highlight
    "rim_hi": hex_rgba("#454E63"),       # 8 bright hover hairline
    "text": hex_rgba("#F5F7FA"),         # 9 primary crisp white text
    "muted": hex_rgba("#9AA3B5"),        # 10 calm stone-gray secondary text
    "em_shadow": hex_rgba("#195224"),    # 11 emerald button bottom ledge
    "em_base": hex_rgba("#2D8E3E"),      # 12 primary Play button fill
    "em_hi": hex_rgba("#41B352"),        # 13 Play button hover / top rim
    "em_lit": hex_rgba("#6AD876"),       # 14 Play button bright highlight / active bar
    "sky": hex_rgba("#72C2FF"),          # 15 crest core sparkle
    "silver": hex_rgba("#CBD4E3"),       # 16 crest rim metal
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


def notch_corners(img: Image.Image, edge_col: RGBA) -> None:
    """Clean 1px Minecraft pixel chamfer corners with crisp outline."""
    w, h = img.size
    for cx, cy in [(0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)]:
        px(img, cx, cy, (0, 0, 0, 0))
    for cx, cy in [(1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)]:
        px(img, cx, cy, edge_col)


# ---------------------------------------------------------------------------
# Sleek UI 9-Slice Sprites (zero chunky brown frames, crisp 1px hairlines)
# ---------------------------------------------------------------------------

def make_panel_hub() -> Image.Image:
    """24x24 sleek obsidian-slate matte panel (9-slice border=6)."""
    p = UI_PALETTE
    w, h = 24, 24
    img = new_canvas(w, h)
    rect(img, 0, 0, w - 1, h - 1, p["panel"])
    hline(img, 0, w - 1, 0, p["edge"])
    hline(img, 0, w - 1, h - 1, p["edge"])
    vline(img, 0, 0, h - 1, p["edge"])
    vline(img, w - 1, 0, h - 1, p["edge"])
    # Clean 1px inner hairline bevel (top slightly brighter for subtle lift)
    hline(img, 1, w - 2, 1, p["rim"])
    vline(img, 1, 1, h - 2, p["rim_dk"])
    vline(img, w - 2, 1, h - 2, p["rim_dk"])
    hline(img, 1, w - 2, h - 2, p["panel_dk"])
    notch_corners(img, p["edge"])
    return img


def make_card_frame(highlight: bool = False) -> Image.Image:
    """24x24 elevated card frame with crisp 1px hairline border (slice=5)."""
    p = UI_PALETTE
    w, h = 24, 24
    img = new_canvas(w, h)
    rect(img, 0, 0, w - 1, h - 1, p["card_hi"] if highlight else p["card"])
    hline(img, 0, w - 1, 0, p["edge"])
    hline(img, 0, w - 1, h - 1, p["edge"])
    vline(img, 0, 0, h - 1, p["edge"])
    vline(img, w - 1, 0, h - 1, p["edge"])
    top_rim = p["em_lit"] if highlight else p["rim"]
    side_rim = p["em_base"] if highlight else p["rim_dk"]
    hline(img, 1, w - 2, 1, top_rim)
    vline(img, 1, 2, h - 3, side_rim)
    vline(img, w - 2, 2, h - 3, side_rim)
    hline(img, 1, w - 2, h - 2, p["panel_dk"])
    notch_corners(img, p["edge"])
    return img


def make_play_button(state: str = "normal") -> Image.Image:
    """20x20 crisp Minecraft Emerald Play button (slice=4)."""
    p = UI_PALETTE
    w, h = 20, 20
    img = new_canvas(w, h)
    if state == "hover":
        fill, top, bot = p["em_hi"], p["em_lit"], p["em_base"]
    elif state == "pressed":
        fill, top, bot = p["em_shadow"], p["edge"], p["em_base"]
    else:
        fill, top, bot = p["em_base"], p["em_hi"], p["em_shadow"]

    rect(img, 0, 0, w - 1, h - 1, fill)
    hline(img, 0, w - 1, 0, p["edge"])
    hline(img, 0, w - 1, h - 1, p["edge"])
    vline(img, 0, 0, h - 1, p["edge"])
    vline(img, w - 1, 0, h - 1, p["edge"])
    # 1px crisp top bevel + chunky 2px shadow ledge on bottom (Minecraft button feel)
    hline(img, 1, w - 2, 1, top)
    vline(img, 1, 2, h - 3, top if state != "pressed" else p["edge"])
    hline(img, 1, w - 2, h - 2, bot)
    if state != "pressed":
        hline(img, 2, w - 3, h - 3, bot)
    notch_corners(img, p["edge"])
    return img


def make_nav_tab(state: str = "normal") -> Image.Image:
    """20x20 clean minimalist nav tab (LocoUI-inspired underline active state, slice=4)."""
    p = UI_PALETTE
    w, h = 20, 20
    img = new_canvas(w, h)
    if state == "active":
        rect(img, 0, 0, w - 1, h - 1, p["card_hi"])
        hline(img, 0, w - 1, 0, p["edge"])
        vline(img, 0, 0, h - 1, p["edge"])
        vline(img, w - 1, 0, h - 1, p["edge"])
        hline(img, 0, w - 1, h - 1, p["edge"])
        hline(img, 1, w - 2, 1, p["rim"])
        # Crisp Minecraft emerald active underline bar (2px inside bottom)
        hline(img, 2, w - 3, h - 2, p["em_lit"])
        hline(img, 2, w - 3, h - 3, p["em_base"])
        notch_corners(img, p["edge"])
    elif state == "hover":
        rect(img, 0, 0, w - 1, h - 1, p["card"])
        hline(img, 0, w - 1, 0, p["edge"])
        hline(img, 0, w - 1, h - 1, p["edge"])
        vline(img, 0, 0, h - 1, p["edge"])
        vline(img, w - 1, 0, h - 1, p["edge"])
        hline(img, 1, w - 2, 1, p["rim_hi"])
        vline(img, 1, 2, h - 3, p["rim_dk"])
        vline(img, w - 2, 2, h - 3, p["rim_dk"])
        notch_corners(img, p["edge"])
    else:
        # Quiet, minimal dark tab surface (never visually loud!)
        rect(img, 0, 0, w - 1, h - 1, p["panel_dk"])
        hline(img, 0, w - 1, 0, p["rim_dk"])
        hline(img, 0, w - 1, h - 1, p["rim_dk"])
        vline(img, 0, 0, h - 1, p["rim_dk"])
        vline(img, w - 1, 0, h - 1, p["rim_dk"])
        notch_corners(img, p["edge"])
    return img


def make_divider() -> Image.Image:
    """16x1 clean hairline slate divider (zero tacky dashes)."""
    p = UI_PALETTE
    img = new_canvas(16, 1)
    hline(img, 0, 15, 0, p["rim_dk"])
    return img


def make_hub_crest() -> Image.Image:
    """16x16 clean original Celestia diamond-compass crest (silver/sky/emerald)."""
    p = UI_PALETTE
    img = new_canvas(16, 16)
    art = [
        ".......oo.......",
        "......oSSo......",
        ".....oSTTSw.....",
        "....oSTccTSw....",
        "...oSTcWWcTSw...",
        "..oSTcWEEWcTSw..",
        ".oSTcWEKKEWcTSw.",
        "oSTcWEEKKWWcTSwo",
        "oSTcWEEKKWWcTSwo",
        ".oSTcWEKKEWcTSw.",
        "..oSTcWEEWcTSw..",
        "...oSTcWWcTSw...",
        "....oSTccTSw....",
        ".....oSTTSw.....",
        "......oSSo......",
        ".......oo.......",
    ]
    cmap = {
        ".": (0, 0, 0, 0),
        "o": p["edge"],
        "S": p["rim"],
        "w": p["rim_dk"],
        "T": p["silver"],
        "c": p["text"],
        "W": p["card"],
        "E": p["sky"],
        "K": p["em_lit"],
    }
    for y, row in enumerate(art):
        for x, ch in enumerate(row):
            img.putpixel((x, y), cmap[ch])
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
    Sleek Deepslate Bedrock JSON UI routing ONLY CelestiaHubUI forms:
    - Games selector: #title_text contains `§c§h§u§b`
    - Info / Links:   #title_text contains `§c§h§u§i`
    All other server/plugin forms keep vanilla `long_form` untouched.
    Uses non-destructive `modifications` (`insert_back`) on `main_screen_content`
    and `long_form`. Native Mojangles font ONLY (no custom `font_type`).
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
                            "size": ["100% - 4px", "100% - 4px"],
                            "anchor_from": "center",
                            "anchor_to": "center",
                            "controls": [
                                {
                                    "banner": {
                                        "type": "image",
                                        "texture": banner_texture,
                                        "size": ["100%", 88],
                                        "keep_ratio": True,
                                        "layer": 5,
                                    }
                                },
                                {
                                    "gap_a": {
                                        "type": "panel",
                                        "size": ["100%", 6],
                                    }
                                },
                                {
                                    "text_col": {
                                        "type": "stack_panel",
                                        "orientation": "vertical",
                                        "size": ["100% - 10px", "fill"],
                                        "collection_name": "form_buttons",
                                        "controls": [
                                            {
                                                "card_label": {
                                                    "type": "label",
                                                    "collection_index": index,
                                                    "size": ["100%", "100%"],
                                                    "text": "#form_button_text",
                                                    "text_alignment": "center",
                                                    "color": [0.96, 0.97, 0.98],
                                                    "shadow": True,
                                                    "font_scale_factor": 0.92,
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
                                    "play_wrap": {
                                        "type": "panel",
                                        "size": ["100% - 12px", 24],
                                        "controls": [
                                            {
                                                "play_btn_col": {
                                                    "type": "stack_panel",
                                                    "orientation": "vertical",
                                                    "size": ["100%", 22],
                                                    "anchor_from": "center",
                                                    "anchor_to": "center",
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
                                            }
                                        ],
                                    }
                                },
                                {
                                    "gap_bot": {
                                        "type": "panel",
                                        "size": ["100%", 4],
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
                "size": ["100%c", 18],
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
        "celestiahub_play_button": {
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
                                    "color": [0.96, 0.97, 0.98],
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
                                    "color": [0.85, 0.92, 0.86],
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
            "size": [42, 18],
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
                                    "color": [0.604, 0.639, 0.710],
                                    "shadow": False,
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
                                    "color": [0.96, 0.97, 0.98],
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
                                    "offset": [0, 1],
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
                                    "color": [0.96, 0.97, 0.98],
                                    "shadow": True,
                                    "font_scale_factor": 0.85,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "offset": [0, -1],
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
                                    "offset": [0, -1],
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
                                    "color": [0.96, 0.97, 0.98],
                                    "shadow": False,
                                    "font_scale_factor": 0.85,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "offset": [0, 0],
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
            "size": [18, 18],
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
                        "alpha": 0.68,
                        "size": ["100%", "100%"],
                        "layer": 1,
                    }
                },
                {
                    "hub_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/panel_hub",
                        "size": ["94%", "90%"],
                        "max_size": [480, 238],
                        "min_size": [272, 182],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [
                            {
                                "inner": {
                                    "type": "stack_panel",
                                    "orientation": "vertical",
                                    "size": ["100% - 20px", "100% - 18px"],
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
                                                    {"crest_gap": {"type": "panel", "size": [7, "100%"]}},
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
                                                                        "color": [0.96, 0.97, 0.98],
                                                                        "shadow": True,
                                                                        "size": ["100%", 11],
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
                                                                        "color": [0.604, 0.639, 0.710],
                                                                        "shadow": False,
                                                                        "font_scale_factor": 0.76,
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
                                                            "size": ["100%c", 18],
                                                            "controls": [
                                                                make_nav_tab(3, "tab_games", True),
                                                                {"nav_gap_1": {"type": "panel", "size": [3, 1]}},
                                                                make_nav_tab(4, "tab_info", False),
                                                                {"nav_gap_2": {"type": "panel", "size": [3, 1]}},
                                                                make_nav_tab(5, "tab_links", False),
                                                                {"nav_gap_3": {"type": "panel", "size": [6, 1]}},
                                                                {"close_btn@server_form.celestiahub_close_button": {}},
                                                            ],
                                                        }
                                                    },
                                                ],
                                            }
                                        },
                                        {"header_gap_a": {"type": "panel", "size": ["100%", 5]}},
                                        {
                                            "divider": {
                                                "type": "image",
                                                "texture": "textures/ui/celestiahub/divider",
                                                "tiled": "x",
                                                "size": ["100%", 1],
                                                "layer": 4,
                                            }
                                        },
                                        {"header_gap_b": {"type": "panel", "size": ["100%", 9]}},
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
                {"binding_name": "#title_text"},
                {
                    "binding_type": "view",
                    "source_property_name": f"(not ((#title_text - '{sub_tag}') = #title_text))",
                    "target_property_name": "#visible",
                },
            ],
            "controls": [
                {
                    "dim_bg": {
                        "type": "image",
                        "texture": "textures/ui/Black",
                        "alpha": 0.68,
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
                                                            "color": [0.96, 0.97, 0.98],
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
                                        {"gap_a": {"type": "panel", "size": ["100%", 5]}},
                                        {
                                            "divider": {
                                                "type": "image",
                                                "texture": "textures/ui/celestiahub/divider",
                                                "tiled": "x",
                                                "size": ["100%", 1],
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
# Proportional mixed-case Minecraft-proportion pixel font (PREVIEW PNG ONLY!)
# NEVER bundled into Java/Bedrock resource packs (in-game uses native MC fonts)
# ---------------------------------------------------------------------------

MC_FONT_GLYPHS: Dict[str, Tuple[int, List[str]]] = {
    # (baseline_offset_y, rows) — cap height 7px, descenders drop +1..+2px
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
    "(": (0, [".#", "#.", "#.", "#.", "#.", "#.", ".#"]),
    ")": (0, ["#.", ".#", ".#", ".#", ".#", ".#", "#."]),
    "[": (0, ["##", "#.", "#.", "#.", "#.", "#.", "##"]),
    "]": (0, ["##", ".#", ".#", ".#", ".#", ".#", "##"]),
    "+": (1, ["..#..", "..#..", "#####", "..#..", "..#.."]),
    "!": (0, ["#", "#", "#", "#", "#", ".", "#"]),
    "×": (2, ["#...#", ".#.#.", "..#..", ".#.#.", "#...#"]),
    "≤": (1, ["..##", ".#..", "#...", ".#..", "..##", "####"]),
    "—": (3, ["#####"]),
}


def measure_mc_text(text: str, scale: int = 1) -> int:
    if not text:
        return 0
    w = 0
    for ch in text:
        g = MC_FONT_GLYPHS.get(ch, MC_FONT_GLYPHS[" "])
        w += (len(g[1][0]) + 1) * scale
    return max(0, w - scale)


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


def measure_mc_bold(text: str, scale: int = 1) -> int:
    if not text:
        return 0
    w = 0
    for ch in text:
        g = MC_FONT_GLYPHS.get(ch, MC_FONT_GLYPHS[" "])
        w += (len(g[1][0]) + 2) * scale
    return max(0, w - 2 * scale)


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
    """Crisp nearest-neighbor 9-slice expansion (zero blending/AA)."""
    sw, sh = sprite.size
    out = new_canvas(target_w, target_h)
    b = border
    out.paste(sprite.crop((0, 0, b, b)), (0, 0))
    out.paste(sprite.crop((sw - b, 0, sw, b)), (target_w - b, 0))
    out.paste(sprite.crop((0, sh - b, b, sh)), (0, target_h - b))
    out.paste(sprite.crop((sw - b, sh - b, sw, sh)), (target_w - b, target_h - b))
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
    - Top: Bedrock Edition (Floodgate SimpleForm + CelestiaHubUI .mcpack sleek dark JSON UI)
    - Bottom: Java Edition (Native Paper Dialog API 1.21.7+ + 128x80 voxel diorama bitmap banners)
    Reads ALL titles, descriptions, tab names, and button labels straight from config.yml.
    """
    p = UI_PALETTE
    W, H = 520, 566
    canvas = new_canvas(W, H, hex_rgba("#0B0D12"))

    # Subtle matte top disclaimer bar
    rect(canvas, 0, 0, W - 1, 18, hex_rgba("#161922"))
    hline(canvas, 0, W - 1, 18, p["rim_dk"])
    disc = "Illustrative preview  |  Not a live Minecraft screenshot"
    draw_mc_text(canvas, (W - measure_mc_text(disc, 1)) // 2, 6, disc, p["muted"], 1, p["edge"])

    title = str(cfg["ui"]["title"])
    subtitle = str(cfg["ui"]["subtitle"])
    play_lbl = str(cfg["ui"]["play-button-label"])
    close_lbl = str(cfg["ui"]["close-button-label"])
    tabs = cfg["tabs"]
    tab_items = [(k, str(tabs[k]["label"])) for k in ("games", "info", "links") if tabs.get(k, {}).get("enabled", False)]
    games = [g for g in cfg["games"] if g.get("enabled", True)]

    # ------------------------------------------------------------------
    # SECTION 1: BEDROCK EDITION (Floodgate SimpleForm + .mcpack JSON UI)
    # ------------------------------------------------------------------
    lbl_be = "Bedrock Edition  •  Floodgate SimpleForm + .mcpack JSON UI"
    draw_mc_text(canvas, 20, 28, lbl_be, p["em_lit"], 1, p["edge"])

    bx, by, bw, bh = 20, 41, 480, 232
    panel = nine_slice_render(sprites["panel_hub"], bw, bh, 6)
    canvas.alpha_composite(panel, (bx, by))

    # Header bar
    crest = sprites["hub_crest"]
    canvas.alpha_composite(crest, (bx + 12, by + 13))
    draw_mc_text(canvas, bx + 35, by + 7, title, p["text"], 2, p["edge"])
    draw_mc_text(canvas, bx + 35, by + 28, subtitle, p["muted"], 1, p["edge"])

    # Top-right close button (mirrors common.close_button in ui/server_form.json)
    tx = bx + bw - 12 - 18
    rect(canvas, tx, by + 12, tx + 17, by + 29, p["card"])
    hline(canvas, tx, tx + 17, by + 12, p["edge"])
    hline(canvas, tx, tx + 17, by + 29, p["edge"])
    vline(canvas, tx, by + 12, by + 29, p["edge"])
    vline(canvas, tx + 17, by + 12, by + 29, p["edge"])
    draw_mc_text(canvas, tx + 6, by + 17, "×", p["muted"], 1, p["edge"])
    tx -= 6

    # Minimalist inline tab bar (Games active emerald underline, Info, Links)
    for key, tlabel in reversed(tab_items):
        tw = 44
        tx -= tw
        spr = sprites["btn_nav_active"] if key == "games" else sprites["btn_nav"]
        canvas.alpha_composite(nine_slice_render(spr, tw, 18, 4), (tx, by + 12))
        tcol = p["text"] if key == "games" else p["muted"]
        tw_px = measure_mc_text(tlabel, 1)
        draw_mc_text(canvas, tx + (tw - tw_px) // 2, by + 17, tlabel, tcol, 1, p["edge"] if key == "games" else None)
        tx -= 4

    # Crisp 1px slate hairline divider
    hline(canvas, bx + 12, bx + bw - 13, by + 42, p["rim_dk"])

    # 3 Edge-to-Edge Voxel Diorama Cards (exact 128x80 banners flush inside cards!)
    card_w = 146
    card_h = 167
    gap = 9
    start_x = bx + (bw - (card_w * 3 + gap * 2)) // 2
    card_y = by + 52
    for idx, g in enumerate(games[:3]):
        cx = start_x + idx * (card_w + gap)
        # Subtle card frame (hover emerald accent shown on Survival as preview hint? No — honest default!)
        canvas.alpha_composite(nine_slice_render(sprites["card_frame"], card_w, card_h, 5), (cx, card_y))
        # Exact 128x80 banner scaled cleanly flush (keep_ratio=True inside card width-4px -> 142x89 or crisp 128x80 centered!)
        banner = sprites[f"banner_{g['id']}"]
        canvas.alpha_composite(banner, (cx + (card_w - 128) // 2, card_y + 6))
        # Crisp title + short description in mixed-case MC font
        gname = str(g["name"])
        gdesc = str(g["description"])
        accent = hex_rgba(str(g.get("accent-color", "#F5F7FA")))
        nw = measure_mc_bold(gname, 1)
        draw_mc_text(canvas, cx + (card_w - nw) // 2, card_y + 94, gname, p["text"], 1, p["edge"], bold=True)
        # Tiny 12px subtle game accent bar under title (restraint, zero rainbow!)
        rect(canvas, cx + card_w // 2 - 8, card_y + 104, cx + card_w // 2 + 8, card_y + 104, accent)
        dlines = wrap_mc_text(gdesc, card_w - 18, 1)
        desc_y0 = card_y + (114 if len(dlines) == 1 else 109)
        for li, dl in enumerate(dlines[:2]):
            draw_mc_text(canvas, cx + (card_w - measure_mc_text(dl, 1)) // 2, desc_y0 + li * 10, dl, p["muted"], 1)
        # Primary Play button (Minecraft Emerald 9-slice)
        pb_w, pb_h = card_w - 16, 22
        pb_x, pb_y = cx + 8, card_y + card_h - 29
        canvas.alpha_composite(nine_slice_render(sprites["btn_play"], pb_w, pb_h, 4), (pb_x, pb_y))
        draw_mc_text(canvas, pb_x + (pb_w - measure_mc_bold(play_lbl, 1)) // 2, pb_y + 6, play_lbl, p["text"], 1, p["em_shadow"], bold=True)

    # ------------------------------------------------------------------
    # SECTION 2: JAVA EDITION (Honest Native Paper Dialog API 1.21.7+)
    # ------------------------------------------------------------------
    lbl_je = "Java Edition (1.21.7+)  •  Native Paper Dialog API + 128x80 Voxel RP"
    draw_mc_text(canvas, 20, 289, lbl_je, p["sky"], 1, p["edge"])
    lbl_je2 = "Honest note: native modal dialog frame (not a shader fullscreen cursor UI like LocoUI)"
    draw_mc_text(canvas, 20, 300, lbl_je2, p["muted"], 1)

    jx, jy, jw, jh = 20, 314, 480, 224
    # Authentic Minecraft darkened dialog backdrop look
    rect(canvas, jx, jy, jx + jw - 1, jy + jh - 1, hex_rgba("#14171D"))
    hline(canvas, jx, jx + jw - 1, jy, hex_rgba("#383E4B"))
    hline(canvas, jx, jx + jw - 1, jy + jh - 1, hex_rgba("#090B0E"))
    vline(canvas, jx, jy, jy + jh - 1, hex_rgba("#383E4B"))
    vline(canvas, jx + jw - 1, jy, jy + jh - 1, hex_rgba("#090B0E"))

    # Centered native dialog title + crest subtitle line
    draw_mc_text(canvas, jx + (jw - measure_mc_text(title, 2)) // 2, jy + 10, title, p["text"], 2, p["edge"])
    sub_w = 16 + 6 + measure_mc_text(subtitle, 1)
    sub_x = jx + (jw - sub_w) // 2
    canvas.alpha_composite(crest, (sub_x, jy + 29))
    draw_mc_text(canvas, sub_x + 22, jy + 33, subtitle, p["muted"], 1, p["edge"])

    # Exact 3x 128x80 voxel banners + 8px gap = 400px exact centered
    bx0 = jx + (jw - (128 * 3 + 8 * 2)) // 2
    for idx, g in enumerate(games[:3]):
        banner = sprites[f"banner_{g['id']}"]
        canvas.alpha_composite(banner, (bx0 + idx * 136, jy + 50))

    # Verbatim config.yml summary wrapped cleanly across 400px (avoiding orphaned separator)
    full_summary = "  |  ".join(f"{g['name']} — {g['description']}" for g in games[:3])
    s_lines = wrap_mc_text(full_summary, 360, 1)
    for li, sl in enumerate(s_lines[:2]):
        draw_mc_text(canvas, jx + (jw - measure_mc_text(sl, 1)) // 2, jy + 135 + li * 10, sl, p["muted"], 1, p["edge"])

    # Native Minecraft ActionButtons aligned pixel-for-pixel (128px width!) below banners
    def draw_vanilla_btn(x0: int, y0: int, w: int, h: int, text: str, fg: RGBA, is_bold: bool = False) -> None:
        rect(canvas, x0, y0, x0 + w - 1, y0 + h - 1, hex_rgba("#6E7178"))
        hline(canvas, x0, x0 + w - 1, y0, hex_rgba("#090A0D"))
        hline(canvas, x0, x0 + w - 1, y0 + h - 1, hex_rgba("#090A0D"))
        vline(canvas, x0, y0, y0 + h - 1, hex_rgba("#090A0D"))
        vline(canvas, x0 + w - 1, y0, y0 + h - 1, hex_rgba("#090A0D"))
        hline(canvas, x0 + 1, x0 + w - 2, y0 + 1, hex_rgba("#999DA6"))
        vline(canvas, x0 + 1, y0 + 1, y0 + h - 2, hex_rgba("#999DA6"))
        hline(canvas, x0 + 1, x0 + w - 2, y0 + h - 2, hex_rgba("#4A4C52"))
        tw = measure_mc_bold(text, 1) if is_bold else measure_mc_text(text, 1)
        draw_mc_text(canvas, x0 + (w - tw) // 2, y0 + (h - 7) // 2, text, fg, 1, hex_rgba("#1A1B1F"), bold=is_bold)

    for idx, g in enumerate(games[:3]):
        lbl = f"{play_lbl} {g['name']}"
        draw_vanilla_btn(bx0 + idx * 136, jy + 158, 128, 18, lbl, hex_rgba("#6BE875"), is_bold=True)

    for idx, (key, tlabel) in enumerate(tab_items[:3]):
        lbl = f"• {tlabel} •" if key == "games" else tlabel
        fg = hex_rgba("#6BE875") if key == "games" else hex_rgba("#E0E6F0")
        draw_vanilla_btn(bx0 + idx * 136, jy + 180, 128, 18, lbl, fg, is_bold=(key == "games"))

    draw_vanilla_btn(jx + (jw - 108) // 2, jy + 202, 108, 16, close_lbl, hex_rgba("#B4BAC6"))

    # Footer
    foot = "Same config.yml copy & voxel PNG assets  |  Native MC fonts only in-game"
    draw_mc_text(canvas, (W - measure_mc_text(foot, 1)) // 2, H - 16, foot, p["muted"], 1)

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

    if ASSETS_OUT.exists():
        shutil.rmtree(ASSETS_OUT)

    java_root = ASSETS_OUT / "java-rp"
    bedrock_root = ASSETS_OUT / "bedrock-rp"

    sprites = {
        "panel_hub": make_panel_hub(),
        "card_frame": make_card_frame(False),
        "card_frame_active": make_card_frame(True),
        "btn_play": make_play_button("normal"),
        "btn_play_hover": make_play_button("hover"),
        "btn_play_pressed": make_play_button("pressed"),
        "btn_nav": make_nav_tab("normal"),
        "btn_nav_hover": make_nav_tab("hover"),
        "btn_nav_active": make_nav_tab("active"),
        "divider": make_divider(),
        "hub_crest": make_hub_crest(),
        "banner_survival": build_survival_banner(),
        "banner_skyblock": build_skyblock_banner(),
        "banner_kitpvp": build_kitpvp_banner(),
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

    # Isolated bitmap font (128x80 exact 1:1 integer pixels, height=80, ascent=70)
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
                "height": 80,
                "ascent": 70,
                "chars": ["\uE901"],
            },
            {
                "type": "bitmap",
                "file": "celestiahub:font/skyblock_banner.png",
                "height": 80,
                "ascent": 70,
                "chars": ["\uE902"],
            },
            {
                "type": "bitmap",
                "file": "celestiahub:font/kitpvp_banner.png",
                "height": 80,
                "ascent": 70,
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
            "description": "Original Celestia Nation Hub sleek game-selector UI for Floodgate SimpleForm (isolated tags).",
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

    java_zip = DIST_OUT / JAVA_PACK_NAME
    bedrock_mcpack = DIST_OUT / BEDROCK_PACK_NAME
    write_deterministic_zip(java_root, java_zip)
    write_deterministic_zip(bedrock_root, bedrock_mcpack)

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

    preview_path = render_preview(cfg, sprites)

    print("Generated:")
    print(f"  Java RP:    {java_zip} ({java_zip.stat().st_size} bytes, sha1={j_s1})")
    print(f"  Bedrock RP: {bedrock_mcpack} ({bedrock_mcpack.stat().st_size} bytes, sha1={b_s1})")
    print(f"  Preview:    {preview_path} ({preview_path.stat().st_size} bytes)")
    print(f"  Merge JSON: {MERGE_OUT / 'server_form_merge_snippet.json'}")


if __name__ == "__main__":
    main()
