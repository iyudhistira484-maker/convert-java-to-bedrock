#!/usr/bin/env python3
"""
Deterministic pixel-art asset, resource-pack, and illustrative preview builder
for CelestiaHubUI v4 — "Astral Sea & Warm Oak Cartographer's Atlas".

100% original, anti-AI-slop, completely distinct from LocoUI:
- Warm Oak timber noticeboard with brass corner rivets & left vertical nav rail.
- Deep Astral Sea-Blue chart canvas with nautical meridian dotted grid lines.
- Asymmetric layout: wide top Survival hero row + 2 compact horizontal tickets below
  (Skyblock & KitPvP).
- Strict <= 16 hue-shifted colors per sprite AND per realm vignette painting.
- Zero AI imagery, zero anti-aliasing, zero blur, zero radial glow, zero baked text.
- Java Edition: ZERO vanilla Dialog API, ZERO gray vanilla buttons, ZERO assets/minecraft/ overrides.
  Ships 1.21.4+/1.21.7+ item definitions (assets/celestiahub/items/*.json) + flat UV quad models
  (assets/celestiahub/models/item/*.json) rendered as private in-world ItemDisplay + TextDisplay +
  Interaction buttons.
- Bedrock Edition: Isolated tag-gated ui/server_form.json using the exact same Atlas layout.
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

from atlas_art import (  # noqa: E402
    PAL,
    RGBA,
    build_all_sprites,
    hline,
    hx,
    new_img,
    px,
    rect,
    vline,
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

JAVA_DISPLAY_MODELS = [
    "panel_atlas",
    "compass_crest",
    "scene_survival",
    "scene_skyblock",
    "scene_kitpvp",
    "btn_tab",
    "btn_tab_hover",
    "btn_tab_active",
    "btn_tab_pressed",
    "btn_close",
    "btn_close_hover",
    "btn_close_pressed",
    "btn_join_emerald",
    "btn_join_emerald_hover",
    "btn_join_emerald_pressed",
    "btn_join_astral",
    "btn_join_astral_hover",
    "btn_join_astral_pressed",
    "btn_join_brass",
    "btn_join_brass_hover",
    "btn_join_brass_pressed",
]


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


def java_item_definition(name: str) -> dict:
    return {
        "model": {
            "type": "minecraft:model",
            "model": f"celestiahub:item/{name}",
        }
    }


def java_flat_quad_model(name: str) -> dict:
    """Crisp flat zero-thickness quad facing +Z (south) for ItemDisplayTransform.FIXED."""
    return {
        "textures": {
            "tex": f"celestiahub:item/{name}",
            "particle": f"celestiahub:item/{name}",
        },
        "gui_light": "front",
        "display": {
            "fixed": {
                "rotation": [0, 0, 0],
                "translation": [0, 0, 0],
                "scale": [1, 1, 1],
            }
        },
        "elements": [
            {
                "from": [0, 0, 8],
                "to": [16, 16, 8],
                "shade": False,
                "faces": {
                    "south": {"uv": [0, 0, 16, 16], "texture": "#tex"},
                    "north": {"uv": [16, 0, 0, 16], "texture": "#tex"},
                },
            }
        ],
    }


# ---------------------------------------------------------------------------
# Bedrock ui/server_form.json — Asymmetric Astral Sea & Warm Oak Atlas
# ---------------------------------------------------------------------------

def build_bedrock_server_form(cfg: dict) -> dict:
    games_tag = str(cfg["bedrock"]["games-title-tag"])
    sub_tag = str(cfg["bedrock"]["sub-title-tag"])
    play_label = str(cfg["ui"]["play-button-label"])
    games = [g for g in cfg["games"] if g.get("enabled", True)]

    def make_bevel_btn_template(tex_prefix: str, text_color: List[float], hover_color: List[float]) -> dict:
        return {
            "type": "button",
            "size": ["100%", 20],
            "layer": 6,
            "focus_enabled": True,
            "focus_magnet_enabled": True,
            "focus_wrap_enabled": True,
            "default_control": "default",
            "hover_control": "hover",
            "pressed_control": "pressed",
            "$btn_label|default": play_label,
            "button_mappings": [
                {"from_button_id": "button.menu_select", "to_button_id": "button.form_button_click", "mapping_type": "pressed"},
                {"from_button_id": "button.menu_ok", "to_button_id": "button.form_button_click", "mapping_type": "focused"},
            ],
            "bindings": [{"binding_type": "collection_details", "binding_collection_name": "form_buttons"}],
            "controls": [
                {
                    "default": {
                        "type": "image",
                        "texture": f"textures/ui/celestiahub/{tex_prefix}",
                        "size": ["100%", "100%"],
                        "controls": [{
                            "label": {
                                "type": "label",
                                "text": "$btn_label",
                                "color": text_color,
                                "shadow": False,
                                "font_scale_factor": 0.85,
                                "anchor_from": "center",
                                "anchor_to": "center",
                                "layer": 7,
                            }
                        }],
                    }
                },
                {
                    "hover": {
                        "type": "image",
                        "texture": f"textures/ui/celestiahub/{tex_prefix}_hover",
                        "size": ["100%", "100%"],
                        "controls": [{
                            "label": {
                                "type": "label",
                                "text": "$btn_label",
                                "color": hover_color,
                                "shadow": False,
                                "font_scale_factor": 0.85,
                                "anchor_from": "center",
                                "anchor_to": "center",
                                "layer": 7,
                            }
                        }],
                    }
                },
                {
                    "pressed": {
                        "type": "image",
                        "texture": f"textures/ui/celestiahub/{tex_prefix}_pressed",
                        "size": ["100%", "100%"],
                        "controls": [{
                            "label": {
                                "type": "label",
                                "text": "$btn_label",
                                "color": text_color,
                                "shadow": False,
                                "font_scale_factor": 0.85,
                                "anchor_from": "center",
                                "anchor_to": "center",
                                "offset": [0, 1],
                                "layer": 7,
                            }
                        }],
                    }
                },
            ],
        }

    def make_rail_tab(index: int, tab_id: str, active: bool) -> dict:
        template = "server_form.celestiahub_tab_active" if active else "server_form.celestiahub_tab"
        return {
            f"{tab_id}_col": {
                "type": "stack_panel",
                "orientation": "vertical",
                "size": ["100%", 24],
                "collection_name": "form_buttons",
                "controls": [{f"{tab_id}@{template}": {"collection_index": index}}],
            }
        }

    hero = games[0]
    sec_left = games[1]
    sec_right = games[2]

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
        "celestiahub_btn_emerald": make_bevel_btn_template("btn_join_emerald", [0.102, 0.071, 0.051], [0.05, 0.04, 0.02]),
        "celestiahub_btn_astral": make_bevel_btn_template("btn_join_astral", [0.937, 0.898, 0.808], [1.0, 1.0, 1.0]),
        "celestiahub_btn_brass": make_bevel_btn_template("btn_join_brass", [0.102, 0.071, 0.051], [0.05, 0.04, 0.02]),
        "celestiahub_tab": {
            "type": "button",
            "size": ["100%", 24],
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
                        "texture": "textures/ui/celestiahub/btn_tab",
                        "size": ["100%", "100%"],
                        "controls": [{
                            "row": {
                                "type": "stack_panel",
                                "orientation": "horizontal",
                                "size": ["100% - 10px", 14],
                                "anchor_from": "center",
                                "anchor_to": "center",
                                "controls": [
                                    {
                                        "ico": {
                                            "type": "image",
                                            "texture": "#texture",
                                            "size": [12, 12],
                                            "layer": 7,
                                            "bindings": [
                                                {"binding_name": "#form_button_texture", "binding_name_override": "#texture", "binding_type": "collection", "binding_collection_name": "form_buttons"}
                                            ],
                                        }
                                    },
                                    {"sp": {"type": "panel", "size": [4, 1]}},
                                    {
                                        "lbl": {
                                            "type": "label",
                                            "text": "#form_button_text",
                                            "color": [0.796, 0.725, 0.58],
                                            "shadow": True,
                                            "font_scale_factor": 0.78,
                                            "size": ["fill", 12],
                                            "layer": 7,
                                            "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                                        }
                                    },
                                ],
                            }
                        }],
                    }
                },
                {
                    "hover": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_tab_hover",
                        "size": ["100%", "100%"],
                        "controls": [{
                            "lbl": {
                                "type": "label",
                                "text": "#form_button_text",
                                "color": [0.937, 0.898, 0.808],
                                "shadow": True,
                                "font_scale_factor": 0.78,
                                "anchor_from": "center",
                                "anchor_to": "center",
                                "layer": 7,
                                "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                            }
                        }],
                    }
                },
                {
                    "pressed": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_tab_pressed",
                        "size": ["100%", "100%"],
                        "controls": [{
                            "lbl": {
                                "type": "label",
                                "text": "#form_button_text",
                                "color": [0.937, 0.898, 0.808],
                                "shadow": False,
                                "font_scale_factor": 0.78,
                                "anchor_from": "center",
                                "anchor_to": "center",
                                "offset": [0, 1],
                                "layer": 7,
                                "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                            }
                        }],
                    }
                },
            ],
        },
        "celestiahub_tab_active@server_form.celestiahub_tab": {
            "controls": [
                {
                    "default": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_tab_active",
                        "size": ["100%", "100%"],
                        "controls": [{
                            "row": {
                                "type": "stack_panel",
                                "orientation": "horizontal",
                                "size": ["100% - 12px", 14],
                                "anchor_from": "center",
                                "anchor_to": "center",
                                "offset": [2, 0],
                                "controls": [
                                    {
                                        "ico": {
                                            "type": "image",
                                            "texture": "#texture",
                                            "size": [12, 12],
                                            "layer": 7,
                                            "bindings": [
                                                {"binding_name": "#form_button_texture", "binding_name_override": "#texture", "binding_type": "collection", "binding_collection_name": "form_buttons"}
                                            ],
                                        }
                                    },
                                    {"sp": {"type": "panel", "size": [4, 1]}},
                                    {
                                        "lbl": {
                                            "type": "label",
                                            "text": "#form_button_text",
                                            "color": [0.937, 0.898, 0.808],
                                            "shadow": True,
                                            "font_scale_factor": 0.78,
                                            "size": ["fill", 12],
                                            "layer": 7,
                                            "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                                        }
                                    },
                                ],
                            }
                        }],
                    }
                },
                {
                    "hover": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_tab_active",
                        "size": ["100%", "100%"],
                        "controls": [{
                            "lbl": {
                                "type": "label",
                                "text": "#form_button_text",
                                "color": [1.0, 1.0, 1.0],
                                "shadow": True,
                                "font_scale_factor": 0.78,
                                "anchor_from": "center",
                                "anchor_to": "center",
                                "layer": 7,
                                "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                            }
                        }],
                    }
                },
                {
                    "pressed": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_tab_active",
                        "size": ["100%", "100%"],
                        "controls": [{
                            "lbl": {
                                "type": "label",
                                "text": "#form_button_text",
                                "color": [0.937, 0.898, 0.808],
                                "shadow": False,
                                "font_scale_factor": 0.78,
                                "anchor_from": "center",
                                "anchor_to": "center",
                                "offset": [0, 1],
                                "layer": 7,
                                "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                            }
                        }],
                    }
                },
            ],
        },
        "celestiahub_close_button@common.close_button": {
            "size": [20, 20],
            "anchor_from": "center",
            "anchor_to": "center",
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
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.65, "size": ["100%", "100%"], "layer": 1}},
                {
                    "atlas_board": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/panel_atlas",
                        "size": ["96%", "94%"],
                        "max_size": [420, 218],
                        "min_size": [300, 178],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [
                            # Left vertical oak navigation rail
                            {
                                "rail": {
                                    "type": "stack_panel",
                                    "orientation": "vertical",
                                    "size": [78, 194],
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "offset": [14, 15],
                                    "layer": 4,
                                    "controls": [
                                        {
                                            "crest": {
                                                "type": "image",
                                                "texture": "textures/ui/celestiahub/compass_crest",
                                                "size": [24, 24],
                                                "anchor_from": "center",
                                                "anchor_to": "center",
                                                "layer": 5,
                                            }
                                        },
                                        {"crest_gap": {"type": "panel", "size": ["100%", 17]}},
                                        make_rail_tab(3, "tab_realms", True),
                                        {"t_gap1": {"type": "panel", "size": ["100%", 6]}},
                                        make_rail_tab(4, "tab_wardrobe", False),
                                        {"t_gap2": {"type": "panel", "size": ["100%", 6]}},
                                        make_rail_tab(5, "tab_skills", False),
                                        {"rail_fill": {"type": "panel", "size": ["100%", "fill"]}},
                                        {"close_btn@server_form.celestiahub_close_button": {}},
                                    ],
                                }
                            },
                            # Right Astral Sea chart header
                            {
                                "header_title": {
                                    "type": "label",
                                    "text": "#text",
                                    "color": [0.169, 0.118, 0.078],
                                    "shadow": False,
                                    "font_scale_factor": 1.0,
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "offset": [122, 22],
                                    "layer": 5,
                                    "bindings": [
                                        {"binding_name": "#title_text"},
                                        {"binding_type": "view", "source_property_name": f"(#title_text - '{games_tag}')", "target_property_name": "#text"},
                                    ],
                                }
                            },
                            {
                                "header_online": {
                                    "type": "label",
                                    "text": "#form_text",
                                    "color": [0.937, 0.898, 0.808],
                                    "shadow": False,
                                    "font_scale_factor": 0.72,
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "offset": [344, 24],
                                    "layer": 5,
                                    "bindings": [{"binding_name": "#form_text"}],
                                }
                            },
                            # Primary Featured Horizontal Hero Row (Survival)
                            {
                                "hero_scene": {
                                    "type": "image",
                                    "texture": f"textures/ui/celestiahub/scene_{hero['id']}",
                                    "size": [128, 64],
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "offset": [114, 58],
                                    "layer": 5,
                                }
                            },
                            {
                                "hero_text_col": {
                                    "type": "stack_panel",
                                    "orientation": "vertical",
                                    "size": [142, 34],
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "offset": [250, 60],
                                    "collection_name": "form_buttons",
                                    "controls": [{
                                        "lbl": {
                                            "type": "label",
                                            "collection_index": 0,
                                            "size": ["100%", "100%"],
                                            "text": "#form_button_text",
                                            "color": [0.345, 0.757, 0.302],
                                            "shadow": True,
                                            "font_scale_factor": 0.82,
                                            "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                                        }
                                    }],
                                }
                            },
                            {
                                "hero_join_col": {
                                    "type": "stack_panel",
                                    "orientation": "vertical",
                                    "size": [142, 20],
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "offset": [250, 99],
                                    "collection_name": "form_buttons",
                                    "controls": [{
                                        "join_0@server_form.celestiahub_btn_emerald": {
                                            "collection_index": 0,
                                            "$btn_label": f"{play_label} {hero['name']}",
                                        }
                                    }],
                                }
                            },
                            # Bottom Compact Ticket 1 (Skyblock)
                            {
                                "t1_scene": {
                                    "type": "image",
                                    "texture": f"textures/ui/celestiahub/scene_{sec_left['id']}",
                                    "size": [56, 56],
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "offset": [113, 140],
                                    "layer": 5,
                                }
                            },
                            {
                                "t1_text_col": {
                                    "type": "stack_panel",
                                    "orientation": "vertical",
                                    "size": [74, 28],
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "offset": [173, 143],
                                    "collection_name": "form_buttons",
                                    "controls": [{
                                        "lbl": {
                                            "type": "label",
                                            "collection_index": 1,
                                            "size": ["100%", "100%"],
                                            "text": "#form_button_text",
                                            "color": [0.478, 0.655, 1.0],
                                            "shadow": True,
                                            "font_scale_factor": 0.72,
                                            "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                                        }
                                    }],
                                }
                            },
                            {
                                "t1_join_col": {
                                    "type": "stack_panel",
                                    "orientation": "vertical",
                                    "size": [73, 20],
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "offset": [173, 175],
                                    "collection_name": "form_buttons",
                                    "controls": [{
                                        "join_1@server_form.celestiahub_btn_astral": {
                                            "collection_index": 1,
                                            "$btn_label": play_label,
                                        }
                                    }],
                                }
                            },
                            # Bottom Compact Ticket 2 (KitPvP)
                            {
                                "t2_scene": {
                                    "type": "image",
                                    "texture": f"textures/ui/celestiahub/scene_{sec_right['id']}",
                                    "size": [56, 56],
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "offset": [264, 140],
                                    "layer": 5,
                                }
                            },
                            {
                                "t2_text_col": {
                                    "type": "stack_panel",
                                    "orientation": "vertical",
                                    "size": [74, 28],
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "offset": [324, 143],
                                    "collection_name": "form_buttons",
                                    "controls": [{
                                        "lbl": {
                                            "type": "label",
                                            "collection_index": 2,
                                            "size": ["100%", "100%"],
                                            "text": "#form_button_text",
                                            "color": [0.89, 0.706, 0.298],
                                            "shadow": True,
                                            "font_scale_factor": 0.72,
                                            "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                                        }
                                    }],
                                }
                            },
                            {
                                "t2_join_col": {
                                    "type": "stack_panel",
                                    "orientation": "vertical",
                                    "size": [73, 20],
                                    "anchor_from": "top_left",
                                    "anchor_to": "top_left",
                                    "offset": [324, 175],
                                    "collection_name": "form_buttons",
                                    "controls": [{
                                        "join_2@server_form.celestiahub_btn_brass": {
                                            "collection_index": 2,
                                            "$btn_label": play_label,
                                        }
                                    }],
                                }
                            },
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
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.65, "size": ["100%", "100%"], "layer": 1}},
                {
                    "sub_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/panel_atlas_9s",
                        "size": ["86%", "84%"],
                        "max_size": [340, 210],
                        "min_size": [230, 160],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [{
                            "sub_inner": {
                                "type": "stack_panel",
                                "orientation": "vertical",
                                "size": ["100% - 22px", "100% - 20px"],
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
                                                        "color": [0.937, 0.898, 0.808],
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
                        }],
                    }
                },
            ],
        },
    }


# ---------------------------------------------------------------------------
# Crisp pixel font (PREVIEW PNG ONLY — never bundled inside RP!)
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
    ".": (6, ["#"]),
    ",": (5, [".#", "#."]),
    ":": (2, ["#", ".", ".", ".", "#"]),
    "&": (0, [".##..", "#..#.", ".##..", "#.#.#", "#..#.", "#.##.", ".##.#"]),
    "/": (0, ["...#", "...#", "..#.", "..#.", ".#..", "#...", "#..."]),
    "|": (0, ["#", "#", "#", "#", "#", "#", "#"]),
    "·": (3, ["#"]),
    "(": (0, [".#", "#.", "#.", "#.", "#.", "#.", ".#"]),
    ")": (0, ["#.", ".#", ".#", ".#", ".#", ".#", "#."]),
    "[": (0, ["##", "#.", "#.", "#.", "#.", "#.", "##"]),
    "]": (0, ["##", ".#", ".#", ".#", ".#", ".#", "##"]),
    "+": (1, ["..#..", "..#..", "#####", "..#..", "..#.."]),
    "×": (2, ["#...#", ".#.#.", "..#..", ".#.#.", "#...#"]),
    "%": (0, ["##..#", "##.#.", "..#..", ".#.##", "#..##", ".....", "....."]),
    "<": (1, ["...#", "..#.", ".#..", "#...", ".#..", "..#.", "...#"]),
    "=": (2, ["####", "....", "####"]),
}


def measure_mc(text: str, scale: int = 1) -> int:
    if not text:
        return 0
    return max(0, sum((len(MC_FONT_GLYPHS.get(ch, MC_FONT_GLYPHS[" "])[1][0]) + 1) * scale for ch in text) - scale)


def draw_mc(img: Image.Image, x: int, y: int, text: str, col: RGBA, scale: int = 1, shadow: RGBA | None = None) -> None:
    cx = x
    for ch in text:
        yo, rows = MC_FONT_GLYPHS.get(ch, MC_FONT_GLYPHS[" "])
        gw = len(rows[0])
        if shadow is not None:
            for ry, row in enumerate(rows):
                for rx, v in enumerate(row):
                    if v == "#":
                        rect(img, cx + (rx + 1) * scale, y + (yo + ry + 1) * scale,
                             cx + (rx + 2) * scale - 1, y + (yo + ry + 2) * scale - 1, shadow)
        for ry, row in enumerate(rows):
            for rx, v in enumerate(row):
                if v == "#":
                    rect(img, cx + rx * scale, y + (yo + ry) * scale,
                         cx + (rx + 1) * scale - 1, y + (yo + ry + 1) * scale - 1, col)
        cx += (gw + 1) * scale


def draw_mini_icon(img: Image.Image, x: int, y: int, kind: str) -> None:
    """Tiny 10x10 schematic vanilla icons strictly for the illustrative preview PNG."""
    icons = {
        "compass": [
            "...####...",
            "..#WWWW#..",
            ".#WWPPWW#.",
            "#WWWRRWWW#",
            "#WWWRRWWW#",
            "#WWWBBWWW#",
            "#WWWBBWWW#",
            ".#WWBBWW#.",
            "..#WWWW#..",
            "...####...",
        ],
        "tunic": [
            ".###..###.",
            "##LL##LL##",
            "##LLLLLL##",
            "..LLLLLL..",
            "..LLddLL..",
            "..LLddLL..",
            "..LLLLLL..",
            "..LLLLLL..",
            "..dd..dd..",
            "..........",
        ],
        "book": [
            "..######..",
            ".#PPPPPP#.",
            ".#PCCCCP#.",
            ".#PPPPPP#.",
            ".#PWWWWP#.",
            ".#PPPPPP#.",
            ".#PPGGPP#.",
            ".#PPPPPP#.",
            "..######..",
            "..........",
        ],
    }
    cmap = {
        ".": (0, 0, 0, 0),
        "#": PAL["ink"],
        "W": PAL["parch"],
        "P": PAL["peri"],
        "R": hx("#C94A3B"),
        "B": PAL["sea_mid"],
        "L": hx("#A66742"),
        "d": hx("#6E4028"),
        "C": PAL["peri"],
        "G": PAL["brass"],
    }
    for ry, row in enumerate(icons[kind]):
        for rx, ch in enumerate(row):
            if ch != ".":
                px(img, x + rx, y + ry, cmap[ch])


def draw_atlas_instance(canvas: Image.Image, ox: int, oy: int, sprites: Dict[str, Image.Image], cfg: dict,
                        hovered_btn: str | None = None, show_crosshair: bool = False,
                        is_java: bool = True) -> None:
    """Draw one 2x nearest-neighbor (840x436) Astral Sea & Warm Oak Cartographer's Atlas."""
    S = 2

    def paste_2x(name: str, lx: int, ly: int) -> None:
        sp = sprites[name]
        canvas.alpha_composite(sp.resize((sp.width * S, sp.height * S), Image.Resampling.NEAREST), (ox + lx * S, oy + ly * S))

    paste_2x("panel_atlas", 0, 0)
    paste_2x("compass_crest", 33, 19)

    title = str(cfg["ui"]["title"])
    online = str(cfg["ui"]["subtitle"]).replace("{online}", "2")
    play_lbl = str(cfg["ui"]["play-button-label"])
    close_lbl = str(cfg["ui"]["close-button-label"])
    tabs = cfg["tabs"]
    games = cfg["games"]

    # Header parchment ribbon + brass online badge
    draw_mc(canvas, ox + 120 * S, oy + 20 * S, title, PAL["ink"], 2)
    draw_mc(canvas, ox + 346 * S, oy + 24 * S, online, PAL["parch"], 1)

    # Left wooden rail tabs (real vanilla icons represented schematically in preview only!)
    tab_defs = [
        ("tab_games", str(tabs["games"]["label"]), "compass", True, 56),
        ("tab_info", str(tabs["info"]["label"]), "tunic", False, 86),
        ("tab_links", str(tabs["links"]["label"]), "book", False, 116),
    ]
    for tid, tlbl, ikind, active, ty in tab_defs:
        sp_name = "btn_tab_active" if active else ("btn_tab_hover" if hovered_btn == tid else "btn_tab")
        paste_2x(sp_name, 14, ty)
        ico = new_img(10, 10)
        draw_mini_icon(ico, 0, 0, ikind)
        canvas.alpha_composite(ico.resize((20, 20), Image.Resampling.NEAREST), (ox + 19 * S, oy + (ty + 7) * S))
        tcol = PAL["parch"] if (active or hovered_btn == tid) else PAL["parch_dk"]
        draw_mc(canvas, ox + 33 * S, oy + (ty + 9) * S, tlbl, tcol, 1, PAL["ink"])

    # Bottom Close control on rail: Java uses custom Close [F] button; Bedrock uses verified common.close_button (x)
    if is_java:
        c_sp = "btn_close_hover" if hovered_btn == "btn_close" else "btn_close"
        paste_2x(c_sp, 14, 180)
        cl_txt = f"{close_lbl} [F]"
        draw_mc(canvas, ox + (14 + 39) * S - measure_mc(cl_txt, 1) // 2, oy + 188 * S, cl_txt, PAL["parch"], 1, PAL["ink"])
    else:
        cx0, cy0, cw = ox + 43 * S, oy + 180 * S, 20 * S
        rect(canvas, cx0, cy0, cx0 + cw - 1, cy0 + cw - 1, PAL["oak_dk"])
        hline(canvas, cx0, cx0 + cw - 1, cy0, PAL["ink"])
        hline(canvas, cx0, cx0 + cw - 1, cy0 + cw - 1, PAL["ink"])
        vline(canvas, cx0, cy0, cy0 + cw - 1, PAL["ink"])
        vline(canvas, cx0 + cw - 1, cy0, cy0 + cw - 1, PAL["ink"])
        draw_mc(canvas, cx0 + (cw - measure_mc("×", 2)) // 2, cy0 + (cw - 10) // 2, "×", PAL["parch"], 2, PAL["ink"])

    # Primary Hero Row: Survival (wide horizontal card!)
    hero = games[0]
    paste_2x(f"scene_{hero['id']}", 114, 58)
    draw_mc(canvas, ox + 250 * S, oy + 58 * S, str(hero["name"]), hx(str(hero["accent-color"])), 2, PAL["ink"])
    draw_mc(canvas, ox + 250 * S, oy + 76 * S, str(hero["description"]), PAL["parch"], 1)
    draw_mc(canvas, ox + 250 * S, oy + 87 * S, str(hero.get("features", "")), hx("#A6B8C9"), 1)
    h_sp = "btn_join_emerald_hover" if hovered_btn == "join_survival" else "btn_join_emerald"
    paste_2x(h_sp, 250, 99)
    h_btn_txt = f"{play_lbl} {hero['name']}"
    draw_mc(canvas, ox + (250 + 71) * S - measure_mc(h_btn_txt, 2) // 2, oy + 103 * S, h_btn_txt, PAL["ink"], 2)

    # Bottom Compact Horizontal Tickets: Skyblock & KitPvP
    for card, tx, b_base in (
        (games[1], 108, "btn_join_astral"),
        (games[2], 259, "btn_join_brass"),
    ):
        paste_2x(f"scene_{card['id']}", tx + 5, 140)
        draw_mc(canvas, ox + (tx + 65) * S, oy + 141 * S, str(card["name"]), hx(str(card["accent-color"])), 2, PAL["ink"])
        draw_mc(canvas, ox + (tx + 65) * S, oy + 158 * S, str(card["description"]), PAL["parch_dk"], 1)
        b_sp = f"{b_base}_hover" if hovered_btn == f"join_{card['id']}" else b_base
        paste_2x(b_sp, tx + 65, 175)
        fg = PAL["parch"] if b_base == "btn_join_astral" else PAL["ink"]
        draw_mc(canvas, ox + (tx + 65 + 37) * S - measure_mc(play_lbl, 2) // 2, oy + 179 * S, play_lbl, fg, 2)

    # Crisp Minecraft '+' crosshair cursor over hovered button (Java world-screen pointer!)
    if show_crosshair:
        cx, cy = ox + 321 * S, oy + 109 * S
        hline(canvas, cx - 7, cx + 7, cy, PAL["parch"])
        vline(canvas, cx, cy - 7, cy + 7, PAL["parch"])


def render_preview(cfg: dict, sprites: Dict[str, Image.Image]) -> Path:
    W, H = 900, 1004
    canvas = new_img(W, H, hx("#0B111A"))

    # Subtle ambient dark background blocks (pure flat pixel horizon behind the floating Java board)
    rect(canvas, 0, 0, W - 1, 26, hx("#14202E"))
    hline(canvas, 0, W - 1, 26, PAL["sea_lt"])
    disc = "Illustrative preview  ·  Not a live Minecraft screenshot  ·  Astral Sea & Warm Oak Atlas (v4)"
    draw_mc(canvas, (W - measure_mc(disc, 1)) // 2, 10, disc, PAL["parch_dk"], 1, PAL["ink"])

    # Section 1: Java Edition (100% custom buttons — ZERO vanilla Dialog API!)
    lbl_je = "Java Edition (1.21.7+)  ·  Custom ItemDisplay + Interaction Atlas Board  (ZERO vanilla Dialog!)"
    draw_mc(canvas, 30, 38, lbl_je, PAL["em"], 1, PAL["ink"])
    lbl_je_sub = "Crosshair hover swaps custom RP texture + click sound  ·  Press [F] or click Close to exit"
    draw_mc(canvas, 30, 50, lbl_je_sub, hx("#A6B8C9"), 1)
    draw_atlas_instance(canvas, 30, 64, sprites, cfg, hovered_btn="join_survival", show_crosshair=True, is_java=True)

    # Section 2: Bedrock Edition (.mcpack ui/server_form.json)
    lbl_be = "Bedrock Edition  ·  Floodgate SimpleForm + isolated ui/server_form.json (same Atlas layout)"
    draw_mc(canvas, 30, 514, lbl_be, PAL["peri"], 1, PAL["ink"])
    lbl_be_sub = "Mouse, touch & controller safe  ·  Mojangles font only  ·  Tag-isolated from Earth CelestiaUI"
    draw_mc(canvas, 30, 526, lbl_be_sub, hx("#A6B8C9"), 1)
    draw_atlas_instance(canvas, 30, 540, sprites, cfg, hovered_btn=None, show_crosshair=False, is_java=False)

    foot = "100% original design (zero LocoUI similarity)  ·  <= 16 colors per sprite/scene  ·  Native MC fonts in-game"
    draw_mc(canvas, (W - measure_mc(foot, 1)) // 2, H - 18, foot, PAL["parch_dk"], 1)

    PREVIEW_OUT.mkdir(parents=True, exist_ok=True)
    out = PREVIEW_OUT / "celestiahub-preview.png"
    canvas.save(out, optimize=False)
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
    pack_icon = sprites["compass_crest"].resize((64, 64), Image.Resampling.NEAREST)

    # --- Java Resource Pack (ZERO assets/minecraft/ overrides!) ---
    j_item_defs = java_root / "assets" / "celestiahub" / "items"
    j_item_models = java_root / "assets" / "celestiahub" / "models" / "item"
    j_item_tex = java_root / "assets" / "celestiahub" / "textures" / "item"
    j_gui_tex = java_root / "assets" / "celestiahub" / "textures" / "gui" / "sprites" / "celestiahub"
    j_font_tex = java_root / "assets" / "celestiahub" / "textures" / "font"
    for d in (j_item_defs, j_item_models, j_item_tex, j_gui_tex, j_font_tex):
        d.mkdir(parents=True, exist_ok=True)

    write_json(java_root / "pack.mcmeta", {
        "pack": {
            "description": "CelestiaHubUI Atlas v4 (namespace: celestiahub, custom ItemDisplay buttons)",
            "pack_format": 64,
            "supported_formats": [64, 75],
            "min_format": [64, 0],
            "max_format": [75, 0],
        }
    })
    pack_icon.save(java_root / "pack.png")

    for name in JAVA_DISPLAY_MODELS:
        sprites[name].save(j_item_tex / f"{name}.png")
        write_json(j_item_defs / f"{name}.json", java_item_definition(name))
        write_json(j_item_models / f"{name}.json", java_flat_quad_model(name))

    # Optional isolated 9-slice sidecars & font providers (compatibility, <= 16 colors!)
    ns_specs = {
        "panel_atlas_9s": (24, 24, 6),
        "ticket_9s": (20, 20, 4),
        "ribbon_9s": (24, 20, 4),
    }
    for name, (w, h, b) in ns_specs.items():
        sprites[name].save(j_gui_tex / f"{name}.png")
        write_json(j_gui_tex / f"{name}.png.mcmeta", java_nineslice_mcmeta(w, h, b))

    for scene_key in ("survival", "skyblock", "kitpvp"):
        sprites[f"scene_{scene_key}"].save(j_font_tex / f"{scene_key}_banner.png")
    write_json(java_root / "assets" / "celestiahub" / "font" / "ui.json", {
        "providers": [
            {"type": "bitmap", "file": "celestiahub:font/survival_banner.png", "height": 64, "ascent": 56, "chars": ["\uE901"]},
            {"type": "bitmap", "file": "celestiahub:font/skyblock_banner.png", "height": 56, "ascent": 48, "chars": ["\uE902"]},
            {"type": "bitmap", "file": "celestiahub:font/kitpvp_banner.png", "height": 56, "ascent": 48, "chars": ["\uE903"]},
        ]
    })

    # --- Bedrock Resource Pack (.mcpack) ---
    b_ui_tex = bedrock_root / "textures" / "ui" / "celestiahub"
    b_ui_tex.mkdir(parents=True, exist_ok=True)
    write_json(bedrock_root / "manifest.json", {
        "format_version": 2,
        "header": {
            "name": "CelestiaHubUI Atlas",
            "description": "Original Astral Sea & Warm Oak Cartographer's Hub UI (isolated tags).",
            "uuid": BEDROCK_HEADER_UUID,
            "version": [1, 0, 0],
            "min_engine_version": [1, 21, 0],
        },
        "modules": [{
            "description": "CelestiaHubUI Atlas textures and server_form JSON UI",
            "type": "resources",
            "uuid": BEDROCK_MODULE_UUID,
            "version": [1, 0, 0],
        }],
    })
    pack_icon.save(bedrock_root / "pack_icon.png")

    for name in ("panel_atlas", "compass_crest", "scene_survival", "scene_skyblock", "scene_kitpvp"):
        sprites[name].save(b_ui_tex / f"{name}.png")

    b_ns_specs = {
        "panel_atlas_9s": (24, 24, 6),
        "ticket_9s": (20, 20, 4),
        "ribbon_9s": (24, 20, 4),
        "btn_tab": (78, 24, 6),
        "btn_tab_hover": (78, 24, 6),
        "btn_tab_active": (78, 24, 6),
        "btn_tab_pressed": (78, 24, 6),
        "btn_close": (78, 22, 5),
        "btn_close_hover": (78, 22, 5),
        "btn_close_pressed": (78, 22, 5),
        "btn_join_emerald": (142, 20, 5),
        "btn_join_emerald_hover": (142, 20, 5),
        "btn_join_emerald_pressed": (142, 20, 5),
        "btn_join_astral": (75, 20, 5),
        "btn_join_astral_hover": (75, 20, 5),
        "btn_join_astral_pressed": (75, 20, 5),
        "btn_join_brass": (75, 20, 5),
        "btn_join_brass_hover": (75, 20, 5),
        "btn_join_brass_pressed": (75, 20, 5),
    }
    for name, (w, h, b) in b_ns_specs.items():
        sprites[name].save(b_ui_tex / f"{name}.png")
        write_json(b_ui_tex / f"{name}.json", bedrock_nineslice_json(w, h, b))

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
        f"# CelestiaHubUI v1.0.0 (Atlas v4) Resource Pack Checksums\n"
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
