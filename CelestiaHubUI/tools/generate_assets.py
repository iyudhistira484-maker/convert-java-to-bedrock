#!/usr/bin/env python3
"""
Deterministic asset, resource-pack, and illustrative preview builder for
CelestiaHubUI v6 — Celestia Console Showcase (inspired by modern console launchers).

Layout (440x248 logical px):
  - Sleek matte dark-obsidian rounded frame (#0A0D14) — ZERO Minecraft bevels/stone noise!
  - Bold golden block display wordmark ("CELESTIA") + subtle close chip (x)
  - Wide rounded cinematic Hero Stage (404x118) with dark-left scrim, eyebrow tag,
    bold golden title, 2-line description, and golden pill CTA ("SPACE to play" / "PLAY")
  - 5 rounded carousel thumbnail cards underneath (Survival, Skyblock, KitPvP, Wardrobe, Skills)
  - Subtle bottom keybind hint (Java only) / touch hint (Bedrock only)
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
from PIL import Image, ImageDraw, ImageFont

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from showcase_art import HERO_IDS, PALETTE, build_all_sprites  # noqa: E402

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

FONT_BOLD = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"
FONT_REG = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"


def java_display_model_names() -> List[str]:
    names = [
        "panel_showcase",
        "wordmark_celestia",
        "btn_cta_gold",
        "btn_cta_gold_hover",
        "btn_cta_gold_pressed",
        "btn_close_x",
        "btn_close_x_hover",
        "btn_close_x_pressed",
    ]
    for key in HERO_IDS:
        names.extend([f"hero_{key}", f"thumb_{key}", f"thumb_{key}_hover", f"thumb_{key}_active"])
    return names


def java_item_definition(name: str) -> dict:
    return {"model": {"type": "minecraft:model", "model": f"celestiahub:item/{name}"}}


def java_flat_quad_model(name: str) -> dict:
    return {
        "textures": {"tex": f"celestiahub:item/{name}", "particle": f"celestiahub:item/{name}"},
        "gui_light": "front",
        "display": {"fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}},
        "elements": [{
            "from": [0, 0, 8],
            "to": [16, 16, 8],
            "shade": False,
            "faces": {
                "south": {"uv": [0, 0, 16, 16], "texture": "#tex"},
                "north": {"uv": [16, 0, 0, 16], "texture": "#tex"},
            },
        }],
    }


def bedrock_nineslice_json(w: int, h: int, border: int) -> dict:
    return {"nineslice_size": border, "base_size": [w, h]}


# ---------------------------------------------------------------------------
# Bedrock ui/server_form.json — Exact 440x248 Celestia Console Showcase
# Button indices: 0..4 = 5 carousel thumbnails, 5 = active Hero Stage CTA
# ---------------------------------------------------------------------------

def build_bedrock_server_form(cfg: dict) -> dict:
    games_tag = str(cfg["bedrock"]["games-title-tag"])
    sub_tag = str(cfg["bedrock"]["sub-title-tag"])
    play_lbl = str(cfg["ui"].get("bedrock-play-label", "PLAY"))

    def make_thumb_tile(index: int) -> dict:
        return {
            f"tile_{index}": {
                "type": "stack_panel",
                "orientation": "vertical",
                "size": ["fill", 58],
                "collection_name": "form_buttons",
                "controls": [{
                    f"btn_{index}": {
                        "type": "button",
                        "collection_index": index,
                        "size": ["100%", 58],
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
                        "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}],
                        "controls": [
                            {
                                "default": {
                                    "type": "image",
                                    "texture": "#texture",
                                    "size": ["100%", "100%"],
                                    "bindings": [{
                                        "binding_name": "#form_button_texture",
                                        "binding_name_override": "#texture",
                                        "binding_type": "collection",
                                        "binding_collection_name": "form_buttons",
                                    }],
                                    "controls": [{
                                        "lbl": {
                                            "type": "label",
                                            "text": "#form_button_text",
                                            "color": [0.95, 0.96, 0.98],
                                            "shadow": True,
                                            "font_scale_factor": 0.68,
                                            "anchor_from": "bottom_middle",
                                            "anchor_to": "bottom_middle",
                                            "offset": [0, -5],
                                            "layer": 8,
                                            "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                                        }
                                    }],
                                }
                            },
                            {
                                "hover": {
                                    "type": "image",
                                    "texture": "#texture",
                                    "size": ["100%", "100%"],
                                    "bindings": [{
                                        "binding_name": "#form_button_texture",
                                        "binding_name_override": "#texture",
                                        "binding_type": "collection",
                                        "binding_collection_name": "form_buttons",
                                    }],
                                    "controls": [{
                                        "lbl": {
                                            "type": "label",
                                            "text": "#form_button_text",
                                            "color": [0.96, 0.77, 0.26],
                                            "shadow": True,
                                            "font_scale_factor": 0.68,
                                            "anchor_from": "bottom_middle",
                                            "anchor_to": "bottom_middle",
                                            "offset": [0, -5],
                                            "layer": 8,
                                            "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                                        }
                                    }],
                                }
                            },
                            {
                                "pressed": {
                                    "type": "image",
                                    "texture": "#texture",
                                    "alpha": 0.85,
                                    "size": ["100%", "100%"],
                                    "bindings": [{
                                        "binding_name": "#form_button_texture",
                                        "binding_name_override": "#texture",
                                        "binding_type": "collection",
                                        "binding_collection_name": "form_buttons",
                                    }],
                                    "controls": [{
                                        "lbl": {
                                            "type": "label",
                                            "text": "#form_button_text",
                                            "color": [1.0, 0.88, 0.49],
                                            "shadow": False,
                                            "font_scale_factor": 0.68,
                                            "anchor_from": "bottom_middle",
                                            "anchor_to": "bottom_middle",
                                            "offset": [0, -4],
                                            "layer": 8,
                                            "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                                        }
                                    }],
                                }
                            },
                        ],
                    }
                }],
            }
        }

    return {
        "namespace": "server_form",
        "main_screen_content": {
            "modifications": [{
                "array_name": "controls",
                "operation": "insert_back",
                "value": [{
                    "celestiahub_server_form_factory": {
                        "type": "panel",
                        "size": ["100%", "100%"],
                        "factory": {
                            "name": "server_form_factory",
                            "control_ids": {"long_form": "@server_form.celestiahub_long_form_router"},
                        },
                    }
                }],
            }]
        },
        "long_form": {
            "modifications": [{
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
            }]
        },
        "celestiahub_close_button@common.close_button": {
            "size": [20, 20],
            "anchor_from": "right_middle",
            "anchor_to": "right_middle",
            "focus_enabled": True,
            "$close_button_offset": [0, 0],
            "$close_button_panel_size": [10, 10],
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
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.72, "size": ["100%", "100%"], "layer": 1}},
                {
                    "showcase_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/panel_showcase",
                        "size": ["94%", "92%"],
                        "max_size": [440, 248],
                        "min_size": [300, 198],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [{
                            "inner": {
                                "type": "stack_panel",
                                "orientation": "vertical",
                                "size": ["100% - 36px", "100% - 22px"],
                                "anchor_from": "center",
                                "anchor_to": "center",
                                "layer": 3,
                                "controls": [
                                    {
                                        "header": {
                                            "type": "panel",
                                            "size": ["100%", 24],
                                            "controls": [
                                                {
                                                    "wordmark": {
                                                        "type": "image",
                                                        "texture": "textures/ui/celestiahub/wordmark_celestia",
                                                        "size": [108, 16],
                                                        "anchor_from": "left_middle",
                                                        "anchor_to": "left_middle",
                                                        "layer": 5,
                                                    }
                                                },
                                                {"close_btn@server_form.celestiahub_close_button": {}},
                                            ],
                                        }
                                    },
                                    {"h_gap": {"type": "panel", "size": ["100%", 6]}},
                                    {
                                        "hero_holder": {
                                            "type": "stack_panel",
                                            "orientation": "vertical",
                                            "size": ["100%", 118],
                                            "collection_name": "form_buttons",
                                            "controls": [{
                                                "hero_cta": {
                                                    "type": "button",
                                                    "collection_index": 5,
                                                    "size": ["100%", 118],
                                                    "layer": 4,
                                                    "focus_enabled": True,
                                                    "default_control": "default",
                                                    "hover_control": "hover",
                                                    "pressed_control": "pressed",
                                                    "button_mappings": [
                                                        {"from_button_id": "button.menu_select", "to_button_id": "button.form_button_click", "mapping_type": "pressed"},
                                                        {"from_button_id": "button.menu_ok", "to_button_id": "button.form_button_click", "mapping_type": "focused"},
                                                    ],
                                                    "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}],
                                                    "controls": [
                                                        {
                                                            "default": {
                                                                "type": "image",
                                                                "texture": "#texture",
                                                                "size": ["100%", "100%"],
                                                                "bindings": [{
                                                                    "binding_name": "#form_button_texture",
                                                                    "binding_name_override": "#texture",
                                                                    "binding_type": "collection",
                                                                    "binding_collection_name": "form_buttons",
                                                                }],
                                                                "controls": [
                                                                    {
                                                                        "hero_copy": {
                                                                            "type": "label",
                                                                            "text": "#form_button_text",
                                                                            "color": [0.95, 0.96, 0.98],
                                                                            "shadow": True,
                                                                            "size": ["56%", "default"],
                                                                            "anchor_from": "top_left",
                                                                            "anchor_to": "top_left",
                                                                            "offset": [16, 16],
                                                                            "layer": 7,
                                                                            "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                                                                        }
                                                                    },
                                                                    {
                                                                        "play_pill": {
                                                                            "type": "image",
                                                                            "texture": "textures/ui/celestiahub/btn_cta_gold",
                                                                            "size": [78, 20],
                                                                            "anchor_from": "bottom_left",
                                                                            "anchor_to": "bottom_left",
                                                                            "offset": [16, -15],
                                                                            "layer": 8,
                                                                            "controls": [{
                                                                                "lbl": {
                                                                                    "type": "label",
                                                                                    "text": play_lbl,
                                                                                    "color": [0.08, 0.06, 0.04],
                                                                                    "shadow": False,
                                                                                    "font_scale_factor": 0.8,
                                                                                    "anchor_from": "center",
                                                                                    "anchor_to": "center",
                                                                                }
                                                                            }],
                                                                        }
                                                                    },
                                                                ],
                                                            }
                                                        },
                                                        {
                                                            "hover": {
                                                                "type": "image",
                                                                "texture": "#texture",
                                                                "size": ["100%", "100%"],
                                                                "bindings": [{
                                                                    "binding_name": "#form_button_texture",
                                                                    "binding_name_override": "#texture",
                                                                    "binding_type": "collection",
                                                                    "binding_collection_name": "form_buttons",
                                                                }],
                                                                "controls": [
                                                                    {
                                                                        "hero_copy": {
                                                                            "type": "label",
                                                                            "text": "#form_button_text",
                                                                            "color": [1.0, 1.0, 1.0],
                                                                            "shadow": True,
                                                                            "size": ["56%", "default"],
                                                                            "anchor_from": "top_left",
                                                                            "anchor_to": "top_left",
                                                                            "offset": [16, 16],
                                                                            "layer": 7,
                                                                            "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                                                                        }
                                                                    },
                                                                    {
                                                                        "play_pill": {
                                                                            "type": "image",
                                                                            "texture": "textures/ui/celestiahub/btn_cta_gold_hover",
                                                                            "size": [78, 20],
                                                                            "anchor_from": "bottom_left",
                                                                            "anchor_to": "bottom_left",
                                                                            "offset": [16, -15],
                                                                            "layer": 8,
                                                                            "controls": [{
                                                                                "lbl": {
                                                                                    "type": "label",
                                                                                    "text": play_lbl,
                                                                                    "color": [0.06, 0.05, 0.03],
                                                                                    "shadow": False,
                                                                                    "font_scale_factor": 0.8,
                                                                                    "anchor_from": "center",
                                                                                    "anchor_to": "center",
                                                                                }
                                                                            }],
                                                                        }
                                                                    },
                                                                ],
                                                            }
                                                        },
                                                        {
                                                            "pressed": {
                                                                "type": "image",
                                                                "texture": "#texture",
                                                                "size": ["100%", "100%"],
                                                                "bindings": [{
                                                                    "binding_name": "#form_button_texture",
                                                                    "binding_name_override": "#texture",
                                                                    "binding_type": "collection",
                                                                    "binding_collection_name": "form_buttons",
                                                                }],
                                                                "controls": [{
                                                                    "play_pill": {
                                                                        "type": "image",
                                                                        "texture": "textures/ui/celestiahub/btn_cta_gold_pressed",
                                                                        "size": [78, 20],
                                                                        "anchor_from": "bottom_left",
                                                                        "anchor_to": "bottom_left",
                                                                        "offset": [16, -14],
                                                                        "layer": 8,
                                                                        "controls": [{
                                                                            "lbl": {
                                                                                "type": "label",
                                                                                "text": play_lbl,
                                                                                "color": [0.08, 0.06, 0.04],
                                                                                "shadow": False,
                                                                                "font_scale_factor": 0.8,
                                                                                "anchor_from": "center",
                                                                                "anchor_to": "center",
                                                                            }
                                                                        }],
                                                                    }
                                                                }],
                                                            }
                                                        },
                                                    ],
                                                }
                                            }],
                                        }
                                    },
                                    {"m_gap": {"type": "panel", "size": ["100%", 10]}},
                                    {
                                        "carousel": {
                                            "type": "stack_panel",
                                            "orientation": "horizontal",
                                            "size": ["100%", 58],
                                            "controls": [
                                                make_thumb_tile(0),
                                                {"s1": {"type": "panel", "size": [6, 1]}},
                                                make_thumb_tile(1),
                                                {"s2": {"type": "panel", "size": [6, 1]}},
                                                make_thumb_tile(2),
                                                {"s3": {"type": "panel", "size": [6, 1]}},
                                                make_thumb_tile(3),
                                                {"s4": {"type": "panel", "size": [6, 1]}},
                                                make_thumb_tile(4),
                                            ],
                                        }
                                    },
                                    {"b_gap": {"type": "panel", "size": ["100%", 5]}},
                                    {
                                        "hint": {
                                            "type": "label",
                                            "size": ["100%", 10],
                                            "text": "Tap card to preview  ·  Tap again or PLAY to enter",
                                            "color": [0.43, 0.48, 0.56],
                                            "font_scale_factor": 0.65,
                                            "text_alignment": "center",
                                            "layer": 5,
                                        }
                                    },
                                ],
                            }
                        }],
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
                        "texture": "textures/ui/celestiahub/panel_showcase",
                        "size": ["86%", "80%"],
                        "max_size": [380, 220],
                        "min_size": [240, 150],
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
                        }],
                    }
                },
            ],
        },
    }


# ---------------------------------------------------------------------------
# High-craft preview renderer (uses exact generated RP sprites @ 2x!)
# ---------------------------------------------------------------------------

def render_showcase_instance(
    canvas: Image.Image,
    ox: int,
    oy: int,
    sprites: Dict[str, Image.Image],
    entries: List[dict],
    active_idx: int,
    edition: str,
) -> None:
    f_eyebrow = ImageFont.truetype(FONT_BOLD, 13)
    f_title = ImageFont.truetype(FONT_BOLD, 34)
    f_desc = ImageFont.truetype(FONT_REG, 15)
    f_cta = ImageFont.truetype(FONT_BOLD, 15)
    f_tile = ImageFont.truetype(FONT_BOLD, 13)
    f_hint = ImageFont.truetype(FONT_REG, 12)
    f_close = ImageFont.truetype(FONT_BOLD, 16)
    f_online = ImageFont.truetype(FONT_REG, 13)

    d = ImageDraw.Draw(canvas)
    active = entries[active_idx]

    # Outer sleek matte obsidian rounded window (880x496)
    canvas.alpha_composite(sprites["panel_showcase"], (ox, oy))

    # Golden "CELESTIA" block wordmark (scaled crisp to 216x32)
    wm = sprites["wordmark_celestia"]
    wm_h = 34
    wm_w = int(round(wm.width * (wm_h / wm.height)))
    canvas.alpha_composite(wm.resize((wm_w, wm_h), Image.Resampling.NEAREST), (ox + 38, oy + 24))

    # Quiet online count + sleek close button
    online_txt = "2 online"
    ob = d.textbbox((0, 0), online_txt, font=f_online)
    d.text((ox + 786 - (ob[2] - ob[0]), oy + 35), online_txt, font=f_online, fill=PALETTE["subtle"])
    canvas.alpha_composite(sprites["btn_close_x"], (ox + 804, oy + 24))
    cb = d.textbbox((0, 0), "×", font=f_close)
    d.text((ox + 824 - (cb[2] - cb[0]) // 2 - cb[0], oy + 44 - (cb[3] - cb[1]) // 2 - cb[1]), "×", font=f_close, fill=PALETTE["muted"])

    # Wide rounded cinematic Hero Stage (808x236 at ox+36, oy+84)
    hero_x, hero_y = ox + 36, oy + 84
    canvas.alpha_composite(sprites[f"hero_{active['id']}"], (hero_x, hero_y))

    # Hero text overlay (eyebrow + big warm gold title + 2-line description)
    d.text((hero_x + 34, hero_y + 28), active["eyebrow"], font=f_eyebrow, fill=(214, 186, 122, 255))
    d.text((hero_x + 34, hero_y + 47), active["title"], font=f_title, fill=PALETTE["gold_hi"])
    d.multiline_text((hero_x + 34, hero_y + 92), active["desc"], font=f_desc, fill=(224, 230, 240, 255), spacing=6)

    # Golden pill CTA button
    cta_x, cta_y = hero_x + 34, hero_y + 158
    canvas.alpha_composite(sprites["btn_cta_gold"], (cta_x, cta_y))
    cta_label = "SPACE to play" if edition == "java" else "PLAY"
    tb = d.textbbox((0, 0), cta_label, font=f_cta)
    tw, th = tb[2] - tb[0], tb[3] - tb[1]
    d.text((cta_x + 104 - tw // 2, cta_y + 24 - th // 2 - tb[1]), cta_label, font=f_cta, fill=PALETTE["dark_ink"])

    # 5 rounded carousel thumbnail cards (152x116 each, 12px gap -> 5*152 + 4*12 = 808px EXACT!)
    ty = oy + 340
    for idx, ent in enumerate(entries):
        tx = ox + 36 + idx * (152 + 12)
        state = "active" if idx == active_idx else "default"
        canvas.alpha_composite(sprites[f"thumb_{ent['id']}" + ("" if state == "default" else f"_{state}")], (tx, ty))
        tl = ent["title"]
        lb = d.textbbox((0, 0), tl, font=f_tile)
        t_col = PALETTE["gold_hi"] if idx == active_idx else (228, 233, 242, 255)
        d.text((tx + 76 - (lb[2] - lb[0]) // 2, ty + 91), tl, font=f_tile, fill=t_col)

    # Quiet bottom hint bar
    hint = (
        "A / D  pick mode    ·    SPACE / Click  play    ·    F  close"
        if edition == "java"
        else "Tap card to preview    ·    Tap again or PLAY to enter"
    )
    hb = d.textbbox((0, 0), hint, font=f_hint)
    d.text((ox + 440 - (hb[2] - hb[0]) // 2, oy + 467), hint, font=f_hint, fill=PALETTE["subtle"])


def render_preview(cfg: dict, sprites: Dict[str, Image.Image]) -> Path:
    entries = []
    for g in cfg["games"][:3]:
        entries.append({
            "id": str(g["id"]),
            "title": str(g["name"]),
            "eyebrow": str(g.get("features") or "REALM"),
            "desc": str(g["description"]),
        })
    entries.append({
        "id": "wardrobe",
        "title": str(cfg["tabs"]["info"]["label"]),
        "eyebrow": "COSMETICS",
        "desc": "Equip royal armor sets, glowing elytra\nwings, crowns, and hub cosmetics.",
    })
    entries.append({
        "id": "skills",
        "title": str(cfg["tabs"]["links"]["label"]),
        "eyebrow": "PROGRESSION",
        "desc": "Level up abilities, unlock arcane buffs,\nand track seasonal milestones.",
    })

    W, H = 960, 1140
    canvas = Image.new("RGBA", (W, H), (6, 8, 12, 255))
    d = ImageDraw.Draw(canvas)
    f_bar = ImageFont.truetype(FONT_REG, 12)
    f_sec = ImageFont.truetype(FONT_BOLD, 14)

    d.rectangle([0, 0, W, 32], fill=(12, 15, 22, 255))
    d.line([(0, 32), (W, 32)], fill=(30, 36, 50, 255))
    disc = "Illustrative preview  ·  Built from exact generated RP textures (live in-game text uses native Minecraft / Mojangles fonts)"
    db = d.textbbox((0, 0), disc, font=f_bar)
    d.text(((W - (db[2] - db[0])) // 2, 9), disc, font=f_bar, fill=PALETTE["muted"])

    d.text((40, 48), "JAVA EDITION (1.21.7+)  ·  ItemDisplay + Interaction + A/D/SPACE (NO vanilla Dialog)", font=f_sec, fill=PALETTE["gold"])
    render_showcase_instance(canvas, 40, 74, sprites, entries, active_idx=0, edition="java")

    d.text((40, 594), "BEDROCK EDITION  ·  Floodgate SimpleForm + isolated ui/server_form.json (showing KitPvP selected)", font=f_sec, fill=(130, 178, 255, 255))
    render_showcase_instance(canvas, 40, 620, sprites, entries, active_idx=2, edition="bedrock")

    PREVIEW_OUT.mkdir(parents=True, exist_ok=True)
    out = PREVIEW_OUT / "celestiahub-preview.png"
    canvas.save(out, optimize=True)
    return out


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
    sprites = build_all_sprites()
    pack_icon = sprites["pack_crest"]

    # --- Java Resource Pack (ZERO assets/minecraft/ overrides!) ---
    j_item_defs = java_root / "assets" / "celestiahub" / "items"
    j_item_models = java_root / "assets" / "celestiahub" / "models" / "item"
    j_item_tex = java_root / "assets" / "celestiahub" / "textures" / "item"
    for d in (j_item_defs, j_item_models, j_item_tex):
        d.mkdir(parents=True, exist_ok=True)

    write_json(java_root / "pack.mcmeta", {
        "pack": {
            "description": "CelestiaHubUI Console Showcase v6 (namespace: celestiahub)",
            "pack_format": 64,
            "supported_formats": [64, 75],
            "min_format": [64, 0],
            "max_format": [75, 0],
        }
    })
    pack_icon.save(java_root / "pack.png", optimize=True)

    for name in java_display_model_names():
        sprites[name].save(j_item_tex / f"{name}.png", optimize=True)
        write_json(j_item_defs / f"{name}.json", java_item_definition(name))
        write_json(j_item_models / f"{name}.json", java_flat_quad_model(name))

    # --- Bedrock Resource Pack (.mcpack) ---
    b_ui_tex = bedrock_root / "textures" / "ui" / "celestiahub"
    b_ui_tex.mkdir(parents=True, exist_ok=True)
    write_json(bedrock_root / "manifest.json", {
        "format_version": 2,
        "header": {
            "name": "CelestiaHubUI Showcase",
            "description": "Sleek console-launcher Hub selector for Celestia Nation.",
            "uuid": BEDROCK_HEADER_UUID,
            "version": [1, 0, 0],
            "min_engine_version": [1, 21, 0],
        },
        "modules": [{
            "description": "CelestiaHubUI Showcase artwork and isolated server_form JSON UI",
            "type": "resources",
            "uuid": BEDROCK_MODULE_UUID,
            "version": [1, 0, 0],
        }],
    })
    pack_icon.save(bedrock_root / "pack_icon.png", optimize=True)

    for name in ("panel_showcase", "wordmark_celestia"):
        sprites[name].save(b_ui_tex / f"{name}.png", optimize=True)

    for name in ("btn_cta_gold", "btn_cta_gold_hover", "btn_cta_gold_pressed"):
        sprites[name].save(b_ui_tex / f"{name}.png", optimize=True)
        write_json(b_ui_tex / f"{name}.json", bedrock_nineslice_json(208, 48, 12))

    for name in ("btn_close_x", "btn_close_x_hover", "btn_close_x_pressed"):
        sprites[name].save(b_ui_tex / f"{name}.png", optimize=True)
        write_json(b_ui_tex / f"{name}.json", bedrock_nineslice_json(40, 40, 10))

    for key in HERO_IDS:
        sprites[f"hero_{key}"].save(b_ui_tex / f"hero_{key}.png", optimize=True)
        sprites[f"thumb_{key}"].save(b_ui_tex / f"thumb_{key}.png", optimize=True)
        sprites[f"thumb_{key}_active"].save(b_ui_tex / f"thumb_{key}_active.png", optimize=True)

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
        f"# CelestiaHubUI v1.0.0 (Console Showcase v6) Resource Pack Checksums\n"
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
