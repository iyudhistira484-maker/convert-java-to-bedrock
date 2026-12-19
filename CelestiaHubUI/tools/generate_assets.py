#!/usr/bin/env python3
"""
Deterministic asset, resource-pack, and illustrative preview builder for
CelestiaHubUI v7 — Celestia Console Showcase (3-mode widescreen layout).

Changes per user request:
  - Geometric Minecraft-style small-caps pixel font matching image-3.png (both preview AND
    live Java RP under isolated celestiahub:ui font key — ZERO assets/minecraft/ override!)
  - Wardrobe & Skills moved to sleek compact pill buttons in the TOP-RIGHT header beside X
  - Main showcase body displays ONLY the 3 realms (Survival, Skyblock, KitPvP) as a wide
    Hero Stage above 3 generous landscape cards (130x64 each, 7px gap -> 404px exact)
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

from mc_font import build_java_font_sheet, draw_mc_text, measure_mc_text  # noqa: E402
from showcase_art import MODE_IDS, PALETTE, SUB_IDS, build_all_sprites  # noqa: E402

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


def java_display_model_names() -> List[str]:
    names = [
        "panel_showcase",
        "wordmark_celestia",
        "btn_cta_gold",
        "btn_cta_gold_hover",
        "btn_cta_gold_pressed",
        "btn_nav_pill",
        "btn_nav_pill_hover",
        "btn_nav_pill_pressed",
        "btn_nav_md",
        "btn_nav_md_hover",
        "btn_nav_md_pressed",
        "btn_nav_xs",
        "btn_nav_xs_hover",
        "btn_nav_xs_pressed",
        "btn_nav_sm",
        "btn_nav_sm_hover",
        "btn_nav_sm_pressed",
        "btn_close_x",
        "btn_close_x_hover",
        "btn_close_x_pressed",
    ]
    for key in MODE_IDS:
        names.extend([f"hero_{key}", f"card_{key}", f"card_{key}_hover", f"card_{key}_active"])
    for key in SUB_IDS:
        names.append(f"sub_{key}")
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
# Bedrock ui/server_form.json — Exact 440x248 v7 Console Showcase
# Button indices:
#   0..2 : Survival, Skyblock, KitPvP wide landscape cards
#   3    : Top-right WARDROBE nav button (/uc menu)
#   4    : Top-right PARKOUR nav button (/ajparkour start)
#   5    : Top-right STORE nav button (tabs.links.items[id=store])
#   6    : Top-right DISCORD nav button (tabs.links.items[id=discord])
#   7    : Active Hero Stage button carrying hero_<activeId> artwork + PLAY pill
# ---------------------------------------------------------------------------

def build_bedrock_server_form(cfg: dict) -> dict:
    games_tag = str(cfg["bedrock"]["games-title-tag"])
    sub_tag = str(cfg["bedrock"]["sub-title-tag"])
    play_lbl = str(cfg["ui"].get("bedrock-play-label", "PLAY")).upper()

    def make_header_nav_btn(index: int, w: int, tex_prefix: str) -> dict:
        return {
            f"nav_{index}": {
                "type": "stack_panel",
                "orientation": "vertical",
                "size": [w, 19],
                "collection_name": "form_buttons",
                "controls": [{
                    f"btn_{index}": {
                        "type": "button",
                        "collection_index": index,
                        "size": [w, 19],
                        "layer": 6,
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
                                    "texture": f"textures/ui/celestiahub/{tex_prefix}",
                                    "size": ["100%", "100%"],
                                    "controls": [{
                                        "lbl": {
                                            "type": "label",
                                            "text": "#form_button_text",
                                            "color": [0.92, 0.94, 0.97],
                                            "shadow": True,
                                            "font_scale_factor": 0.68,
                                            "anchor_from": "center",
                                            "anchor_to": "center",
                                            "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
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
                                        "lbl": {
                                            "type": "label",
                                            "text": "#form_button_text",
                                            "color": [1.0, 0.89, 0.50],
                                            "shadow": True,
                                            "font_scale_factor": 0.68,
                                            "anchor_from": "center",
                                            "anchor_to": "center",
                                            "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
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
                                        "lbl": {
                                            "type": "label",
                                            "text": "#form_button_text",
                                            "color": [0.96, 0.77, 0.26],
                                            "shadow": False,
                                            "font_scale_factor": 0.68,
                                            "anchor_from": "center",
                                            "anchor_to": "center",
                                            "offset": [0, 1],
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

    def make_mode_card(index: int) -> dict:
        return {
            f"card_{index}": {
                "type": "stack_panel",
                "orientation": "vertical",
                "size": ["fill", 64],
                "collection_name": "form_buttons",
                "controls": [{
                    f"btn_{index}": {
                        "type": "button",
                        "collection_index": index,
                        "size": ["100%", 64],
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
                                            "color": [0.96, 0.97, 0.98],
                                            "shadow": True,
                                            "font_scale_factor": 0.78,
                                            "anchor_from": "bottom_left",
                                            "anchor_to": "bottom_left",
                                            "offset": [10, -7],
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
                                            "color": [1.0, 0.89, 0.50],
                                            "shadow": True,
                                            "font_scale_factor": 0.78,
                                            "anchor_from": "bottom_left",
                                            "anchor_to": "bottom_left",
                                            "offset": [10, -7],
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
                                    "alpha": 0.88,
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
                                            "color": [1.0, 0.89, 0.50],
                                            "shadow": False,
                                            "font_scale_factor": 0.78,
                                            "anchor_from": "bottom_left",
                                            "anchor_to": "bottom_left",
                                            "offset": [10, -6],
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
            "size": [19, 19],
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
                                                        "size": [108, 17],
                                                        "anchor_from": "left_middle",
                                                        "anchor_to": "left_middle",
                                                        "layer": 5,
                                                    }
                                                },
                                                {
                                                    "right_nav": {
                                                        "type": "stack_panel",
                                                        "orientation": "horizontal",
                                                        "size": ["100%c", 19],
                                                        "anchor_from": "right_middle",
                                                        "anchor_to": "right_middle",
                                                        "layer": 6,
                                                        "controls": [
                                                            make_header_nav_btn(3, 68, "btn_nav_pill"),
                                                            {"ng1": {"type": "panel", "size": [4, 1]}},
                                                            make_header_nav_btn(4, 60, "btn_nav_md"),
                                                            {"ng2": {"type": "panel", "size": [4, 1]}},
                                                            make_header_nav_btn(5, 46, "btn_nav_xs"),
                                                            {"ng3": {"type": "panel", "size": [4, 1]}},
                                                            make_header_nav_btn(6, 58, "btn_nav_sm"),
                                                            {"ng4": {"type": "panel", "size": [4, 1]}},
                                                            {"close_btn@server_form.celestiahub_close_button": {}},
                                                        ],
                                                    }
                                                },
                                            ],
                                        }
                                    },
                                    {"h_gap": {"type": "panel", "size": ["100%", 6]}},
                                    {
                                        "hero_holder": {
                                            "type": "stack_panel",
                                            "orientation": "vertical",
                                            "size": ["100%", 116],
                                            "collection_name": "form_buttons",
                                            "controls": [{
                                                "hero_cta": {
                                                    "type": "button",
                                                    "collection_index": 7,
                                                    "size": ["100%", 116],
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
                                                                            "offset": [16, 15],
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
                                                                            "offset": [16, -14],
                                                                            "layer": 8,
                                                                            "controls": [{
                                                                                "lbl": {
                                                                                    "type": "label",
                                                                                    "text": play_lbl,
                                                                                    "color": [0.08, 0.06, 0.04],
                                                                                    "shadow": False,
                                                                                    "font_scale_factor": 0.78,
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
                                                                            "offset": [16, 15],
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
                                                                            "offset": [16, -14],
                                                                            "layer": 8,
                                                                            "controls": [{
                                                                                "lbl": {
                                                                                    "type": "label",
                                                                                    "text": play_lbl,
                                                                                    "color": [0.06, 0.05, 0.03],
                                                                                    "shadow": False,
                                                                                    "font_scale_factor": 0.78,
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
                                                                        "offset": [16, -13],
                                                                        "layer": 8,
                                                                        "controls": [{
                                                                            "lbl": {
                                                                                "type": "label",
                                                                                "text": play_lbl,
                                                                                "color": [0.08, 0.06, 0.04],
                                                                                "shadow": False,
                                                                                "font_scale_factor": 0.78,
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
                                    {"m_gap": {"type": "panel", "size": ["100%", 8]}},
                                    {
                                        "carousel_3": {
                                            "type": "stack_panel",
                                            "orientation": "horizontal",
                                            "size": ["100%", 64],
                                            "controls": [
                                                make_mode_card(0),
                                                {"s1": {"type": "panel", "size": [7, 1]}},
                                                make_mode_card(1),
                                                {"s2": {"type": "panel", "size": [7, 1]}},
                                                make_mode_card(2),
                                            ],
                                        }
                                    },
                                    {"b_gap": {"type": "panel", "size": ["100%", 4]}},
                                    {
                                        "hint": {
                                            "type": "label",
                                            "size": ["100%", 9],
                                            "text": "TAP CARD TO PREVIEW  ·  TAP AGAIN OR PLAY TO ENTER",
                                            "color": [0.46, 0.51, 0.60],
                                            "font_scale_factor": 0.62,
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
                                                        "color": [1.0, 0.89, 0.50],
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
# Crisp pixel-font illustrative preview renderer (matches image-3.png!)
# ---------------------------------------------------------------------------

def render_showcase_instance(
    canvas: Image.Image,
    ox: int,
    oy: int,
    sprites: Dict[str, Image.Image],
    modes: List[dict],
    nav_labels: Tuple[str, str, str, str],
    active_idx: int,
    edition: str,
) -> None:
    active = modes[active_idx]

    # Outer sleek matte obsidian rounded window (880x496)
    canvas.alpha_composite(sprites["panel_showcase"], (ox, oy))

    # Header left: gold geometric pixel wordmark "CELESTIA"
    wm = sprites["wordmark_celestia"]
    wm_h = 34
    wm_w = int(round(wm.width * (wm_h / wm.height)))
    canvas.alpha_composite(wm.resize((wm_w, wm_h), Image.Resampling.NEAREST), (ox + 36, oy + 24))

    # Header right: [ WARDROBE ] [ PARKOUR ] [ STORE ] [ DISCORD ] [ × ]
    # Matches Java 1x (x=155..422, 4px gaps) and Bedrock right_nav exactly!
    close_x, nav_y = ox + 806, oy + 24
    disc_x = close_x - 8 - 116
    store_x = disc_x - 8 - 92
    park_x = store_x - 8 - 120
    ward_x = park_x - 8 - 136

    # Wardrobe pill (136x38 -> /uc menu)
    canvas.alpha_composite(sprites["btn_nav_pill"], (ward_x, nav_y))
    w_lbl = nav_labels[0].upper()
    draw_mc_text(canvas, ward_x + 68 - measure_mc_text(w_lbl, 2) // 2, nav_y + 12,
                 w_lbl, PALETTE["text"], scale=2, shadow=PALETTE["text_sh"], shadow_offset=(0, 1))

    # Parkour pill (120x38 -> /ajparkour start) — hover state preview on Java
    p_key = "btn_nav_md_hover" if edition == "java" else "btn_nav_md"
    canvas.alpha_composite(sprites[p_key], (park_x, nav_y))
    p_lbl = nav_labels[1].upper()
    p_col = PALETTE["gold_hi"] if edition == "java" else PALETTE["text"]
    draw_mc_text(canvas, park_x + 60 - measure_mc_text(p_lbl, 2) // 2, nav_y + 12,
                 p_lbl, p_col, scale=2, shadow=PALETTE["text_sh"], shadow_offset=(0, 1))

    # Store pill (92x38 -> tabs.links.items[id=store])
    canvas.alpha_composite(sprites["btn_nav_xs"], (store_x, nav_y))
    st_lbl = nav_labels[2].upper()
    draw_mc_text(canvas, store_x + 46 - measure_mc_text(st_lbl, 2) // 2, nav_y + 12,
                 st_lbl, PALETTE["text"], scale=2, shadow=PALETTE["text_sh"], shadow_offset=(0, 1))

    # Discord pill (116x38 -> tabs.links.items[id=discord])
    canvas.alpha_composite(sprites["btn_nav_sm"], (disc_x, nav_y))
    dc_lbl = nav_labels[3].upper()
    draw_mc_text(canvas, disc_x + 58 - measure_mc_text(dc_lbl, 2) // 2, nav_y + 12,
                 dc_lbl, PALETTE["text"], scale=2, shadow=PALETTE["text_sh"], shadow_offset=(0, 1))

    # Close chip
    canvas.alpha_composite(sprites["btn_close_x"], (close_x, nav_y))
    draw_mc_text(canvas, close_x + 19 - measure_mc_text("×", 2) // 2, nav_y + 12,
                 "×", PALETTE["muted"], scale=2)

    # Wide rounded Hero Stage (808x232 at ox+36, oy+84)
    hero_x, hero_y = ox + 36, oy + 84
    canvas.alpha_composite(sprites[f"hero_{active['id']}"], (hero_x, hero_y))

    # Small-caps pixel font hero text matching image-3.png!
    draw_mc_text(canvas, hero_x + 34, hero_y + 26, active["eyebrow"],
                 (224, 198, 134, 255), scale=2, shadow=(16, 18, 26, 255), shadow_offset=(0, 1))
    draw_mc_text(canvas, hero_x + 34, hero_y + 50, active["title"],
                 PALETTE["gold_hi"], scale=5, shadow=PALETTE["gold_sh"], shadow_offset=(0, 1))

    dlines = active["desc"].split("\n")
    dy = hero_y + 102
    for dl in dlines[:2]:
        draw_mc_text(canvas, hero_x + 34, dy, dl.strip(),
                     (224, 232, 244, 255), scale=2, shadow=(14, 16, 24, 255), shadow_offset=(0, 1))
        dy += 20

    # Golden pill CTA button
    cta_x, cta_y = hero_x + 34, hero_y + 158
    canvas.alpha_composite(sprites["btn_cta_gold"], (cta_x, cta_y))
    cta_label = "SPACE TO PLAY" if edition == "java" else "PLAY"
    draw_mc_text(canvas, cta_x + 112 - measure_mc_text(cta_label, 2) // 2, cta_y + 17,
                 cta_label, PALETTE["dark_ink"], scale=2)

    # Bottom 3 generous wide landscape cards (260x128 each, 14px gap -> 808px EXACT!)
    ty = oy + 332
    for idx, mode in enumerate(modes):
        tx = ox + 36 + idx * (260 + 14)
        state = "active" if idx == active_idx else "default"
        canvas.alpha_composite(sprites[f"card_{mode['id']}" + ("" if state == "default" else f"_{state}")], (tx, ty))
        m_lbl = mode["title"].upper()
        t_col = PALETTE["gold_hi"] if idx == active_idx else PALETTE["text"]
        t_sh = PALETTE["gold_sh"] if idx == active_idx else PALETTE["text_sh"]
        draw_mc_text(canvas, tx + 20, ty + 94, m_lbl, t_col, scale=2, shadow=t_sh, shadow_offset=(0, 1))
        sub_lbl = mode["eyebrow"].upper()
        draw_mc_text(canvas, tx + 240 - measure_mc_text(sub_lbl, 1), ty + 99, sub_lbl, (176, 186, 204, 255), scale=1)

    # Bottom hint bar (crisp small-caps pixel font)
    hint = (
        "A / D  PICK  ·  SPACE / CLICK  PLAY  ·  F  CLOSE"
        if edition == "java"
        else "TAP CARD TO PREVIEW  ·  TAP AGAIN OR PLAY TO ENTER"
    )
    draw_mc_text(canvas, ox + 440 - measure_mc_text(hint, 1) // 2, oy + 471,
                 hint, PALETTE["subtle"], scale=1)


def render_preview(cfg: dict, sprites: Dict[str, Image.Image]) -> Path:
    modes = []
    for g in cfg["games"][:3]:
        modes.append({
            "id": str(g["id"]),
            "title": str(g["name"]),
            "eyebrow": str(g.get("features") or "REALM"),
            "desc": str(g["description"]),
        })
    link_map = {str(it["id"]).lower(): str(it["label"]) for it in cfg["tabs"]["links"]["items"]}
    nav_labels = (
        str(cfg["tabs"]["info"]["label"]),
        str(cfg["tabs"]["parkour"]["label"]),
        link_map.get("store", "Store"),
        link_map.get("discord", "Discord"),
    )

    W, H = 960, 1140
    canvas = Image.new("RGBA", (W, H), (6, 8, 12, 255))

    # Top disclaimer bar
    for y in range(32):
        for x in range(W):
            canvas.putpixel((x, y), (12, 15, 22, 255))
    disc = "ILLUSTRATIVE PREVIEW  ·  PIXEL SMALL-CAPS FONT MATCHED LIVE VIA CELESTIAHUB:UI"
    draw_mc_text(canvas, (W - measure_mc_text(disc, 1)) // 2, 12, disc, PALETTE["muted"], scale=1)

    draw_mc_text(canvas, 40, 48, "JAVA EDITION 1.21.7+  ·  ITEMDISPLAY + INTERACTION + A/D/SPACE (NO VANILLA DIALOG)",
                 PALETTE["gold_hi"], scale=1, shadow=PALETTE["gold_sh"])
    render_showcase_instance(canvas, 40, 68, sprites, modes, nav_labels, active_idx=0, edition="java")

    draw_mc_text(canvas, 40, 594, "BEDROCK EDITION  ·  FLOODGATE SIMPLEFORM + UI/SERVER_FORM.JSON (KITPVP SELECTED)",
                 (130, 178, 255, 255), scale=1)
    render_showcase_instance(canvas, 40, 614, sprites, modes, nav_labels, active_idx=2, edition="bedrock")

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
    j_font_tex = java_root / "assets" / "celestiahub" / "textures" / "font"
    j_font_dir = java_root / "assets" / "celestiahub" / "font"
    for d in (j_item_defs, j_item_models, j_item_tex, j_font_tex, j_font_dir):
        d.mkdir(parents=True, exist_ok=True)

    write_json(java_root / "pack.mcmeta", {
        "pack": {
            "description": "CelestiaHubUI Console Showcase v7 (namespace: celestiahub)",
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

    # Isolated custom pixel small-caps font (celestiahub:ui — matches image-3.png!)
    font_sheet, font_json = build_java_font_sheet()
    font_sheet.save(j_font_tex / "mc_small.png", optimize=True)
    write_json(j_font_dir / "ui.json", font_json)

    # --- Bedrock Resource Pack (.mcpack) ---
    b_ui_tex = bedrock_root / "textures" / "ui" / "celestiahub"
    b_ui_tex.mkdir(parents=True, exist_ok=True)
    write_json(bedrock_root / "manifest.json", {
        "format_version": 2,
        "header": {
            "name": "CelestiaHubUI Showcase",
            "description": "3-mode console showcase with top-right menu pills for Celestia Nation.",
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
        write_json(b_ui_tex / f"{name}.json", bedrock_nineslice_json(224, 48, 12))

    for name in ("btn_nav_pill", "btn_nav_pill_hover", "btn_nav_pill_pressed"):
        sprites[name].save(b_ui_tex / f"{name}.png", optimize=True)
        write_json(b_ui_tex / f"{name}.json", bedrock_nineslice_json(136, 38, 10))

    for name in ("btn_nav_md", "btn_nav_md_hover", "btn_nav_md_pressed"):
        sprites[name].save(b_ui_tex / f"{name}.png", optimize=True)
        write_json(b_ui_tex / f"{name}.json", bedrock_nineslice_json(120, 38, 10))

    for name in ("btn_nav_xs", "btn_nav_xs_hover", "btn_nav_xs_pressed"):
        sprites[name].save(b_ui_tex / f"{name}.png", optimize=True)
        write_json(b_ui_tex / f"{name}.json", bedrock_nineslice_json(92, 38, 10))

    for name in ("btn_nav_sm", "btn_nav_sm_hover", "btn_nav_sm_pressed"):
        sprites[name].save(b_ui_tex / f"{name}.png", optimize=True)
        write_json(b_ui_tex / f"{name}.json", bedrock_nineslice_json(116, 38, 10))

    for name in ("btn_close_x", "btn_close_x_hover", "btn_close_x_pressed"):
        sprites[name].save(b_ui_tex / f"{name}.png", optimize=True)
        write_json(b_ui_tex / f"{name}.json", bedrock_nineslice_json(38, 38, 10))

    for key in MODE_IDS:
        sprites[f"hero_{key}"].save(b_ui_tex / f"hero_{key}.png", optimize=True)
        sprites[f"card_{key}"].save(b_ui_tex / f"card_{key}.png", optimize=True)
        sprites[f"card_{key}_active"].save(b_ui_tex / f"card_{key}_active.png", optimize=True)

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
        f"# CelestiaHubUI v1.0.0 (Console Showcase v7) Resource Pack Checksums\n"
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
