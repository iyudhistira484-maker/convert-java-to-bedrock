#!/usr/bin/env python3
"""
Deterministic asset, resource-pack, and illustrative preview builder for
CelestiaHubUI v5 — Modern Minecraft Ore-UI Minimal Stack.

- Compact single-column horizontal row selector (380x210):
  Header ("Celestia Hub" + quiet online count + square X close)
  3 tactile horizontal rows (Survival / Skyblock / KitPvP) with REAL vanilla icons
  2-up compact utility strip underneath (Wardrobe | Skills)
- Tactile Minecraft Ore-UI stone surfaces with subtle micro-grain + crisp 2px bottom bevel lip.
- Mojang Realms emerald (#3C8527) ONLY on primary CTA / hover focus.
- ZERO Python-drawn landscape clipart, ZERO baked logos, ZERO SaaS sidebar/pills/status dots,
  ZERO LocoUI similarity, ZERO vanilla Dialog API, ZERO assets/minecraft/ overrides.
- Strict <= 16 hue-shifted opaque colors per sprite.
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

from ore_art import C, RGBA, build_all_sprites, hline, hx, new_img, px, rect, vline  # noqa: E402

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
    "panel_ore",
    "row_ore",
    "row_ore_hover",
    "btn_play_primary",
    "btn_play_primary_hover",
    "btn_play_primary_pressed",
    "btn_play_secondary",
    "btn_play_secondary_hover",
    "btn_play_secondary_pressed",
    "btn_util",
    "btn_util_hover",
    "btn_util_pressed",
    "btn_close",
    "btn_close_hover",
    "btn_close_pressed",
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


# ---------------------------------------------------------------------------
# Bedrock ui/server_form.json — Exact same 380x210 Modern Ore-UI Stack
# Non-destructive modifications + §c§h§u§b / §c§h§u§i isolation + Mojangles
# ---------------------------------------------------------------------------

def build_bedrock_server_form(cfg: dict) -> dict:
    games_tag = str(cfg["bedrock"]["games-title-tag"])
    sub_tag = str(cfg["bedrock"]["sub-title-tag"])
    play_label = str(cfg["ui"]["play-button-label"])
    games = [g for g in cfg["games"] if g.get("enabled", True)]

    def make_action_btn(tex_prefix: str, w: int, h: int) -> dict:
        return {
            "type": "button",
            "size": [w, h],
            "layer": 6,
            "focus_enabled": True,
            "focus_magnet_enabled": True,
            "focus_wrap_enabled": True,
            "default_control": "default",
            "hover_control": "hover",
            "pressed_control": "pressed",
            "$btn_text|default": play_label,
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
                                "text": "$btn_text",
                                "color": [0.949, 0.957, 0.969],
                                "shadow": True,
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
                                "text": "$btn_text",
                                "color": [1.0, 1.0, 1.0],
                                "shadow": True,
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
                                "text": "$btn_text",
                                "color": [0.85, 0.87, 0.90],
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

    def make_util_btn() -> dict:
        return {
            "type": "button",
            "size": ["100%", 21],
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
                        "texture": "textures/ui/celestiahub/btn_util",
                        "size": ["100%", "100%"],
                        "controls": [
                            {
                                "ico": {
                                    "type": "image",
                                    "texture": "#texture",
                                    "size": [12, 12],
                                    "anchor_from": "left_middle",
                                    "anchor_to": "left_middle",
                                    "offset": [10, 0],
                                    "layer": 7,
                                    "bindings": [{
                                        "binding_name": "#form_button_texture",
                                        "binding_name_override": "#texture",
                                        "binding_type": "collection",
                                        "binding_collection_name": "form_buttons",
                                    }],
                                }
                            },
                            {
                                "lbl": {
                                    "type": "label",
                                    "text": "#form_button_text",
                                    "color": [0.949, 0.957, 0.969],
                                    "shadow": False,
                                    "font_scale_factor": 0.8,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "layer": 7,
                                    "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                                }
                            },
                        ],
                    }
                },
                {
                    "hover": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_util_hover",
                        "size": ["100%", "100%"],
                        "controls": [
                            {
                                "ico": {
                                    "type": "image",
                                    "texture": "#texture",
                                    "size": [12, 12],
                                    "anchor_from": "left_middle",
                                    "anchor_to": "left_middle",
                                    "offset": [10, 0],
                                    "layer": 7,
                                    "bindings": [{
                                        "binding_name": "#form_button_texture",
                                        "binding_name_override": "#texture",
                                        "binding_type": "collection",
                                        "binding_collection_name": "form_buttons",
                                    }],
                                }
                            },
                            {
                                "lbl": {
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
                            },
                        ],
                    }
                },
                {
                    "pressed": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/btn_util_pressed",
                        "size": ["100%", "100%"],
                        "controls": [
                            {
                                "ico": {
                                    "type": "image",
                                    "texture": "#texture",
                                    "size": [12, 12],
                                    "anchor_from": "left_middle",
                                    "anchor_to": "left_middle",
                                    "offset": [10, 1],
                                    "layer": 7,
                                    "bindings": [{
                                        "binding_name": "#form_button_texture",
                                        "binding_name_override": "#texture",
                                        "binding_type": "collection",
                                        "binding_collection_name": "form_buttons",
                                    }],
                                }
                            },
                            {
                                "lbl": {
                                    "type": "label",
                                    "text": "#form_button_text",
                                    "color": [0.85, 0.87, 0.90],
                                    "shadow": False,
                                    "font_scale_factor": 0.8,
                                    "anchor_from": "center",
                                    "anchor_to": "center",
                                    "offset": [0, 1],
                                    "layer": 7,
                                    "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                                }
                            },
                        ],
                    }
                },
            ],
        }

    def make_mode_row(index: int, primary: bool) -> dict:
        btn_ref = "server_form.celestiahub_btn_primary" if primary else "server_form.celestiahub_btn_secondary"
        return {
            f"row_{index}": {
                "type": "image",
                "texture": "textures/ui/celestiahub/row_ore",
                "size": ["100%", 36],
                "layer": 4,
                "controls": [
                    {
                        "icon_col": {
                            "type": "stack_panel",
                            "orientation": "vertical",
                            "size": [20, 20],
                            "anchor_from": "left_middle",
                            "anchor_to": "left_middle",
                            "offset": [9, 0],
                            "collection_name": "form_buttons",
                            "controls": [{
                                "ico": {
                                    "type": "image",
                                    "collection_index": index,
                                    "texture": "#texture",
                                    "size": [20, 20],
                                    "layer": 6,
                                    "bindings": [{
                                        "binding_name": "#form_button_texture",
                                        "binding_name_override": "#texture",
                                        "binding_type": "collection",
                                        "binding_collection_name": "form_buttons",
                                    }],
                                }
                            }],
                        }
                    },
                    {
                        "text_col": {
                            "type": "stack_panel",
                            "orientation": "vertical",
                            "size": [200, "100%c"],
                            "anchor_from": "left_middle",
                            "anchor_to": "left_middle",
                            "offset": [42, 0],
                            "collection_name": "form_buttons",
                            "controls": [{
                                "lbl": {
                                    "type": "label",
                                    "collection_index": index,
                                    "size": ["100%", "default"],
                                    "text": "#form_button_text",
                                    "color": [0.949, 0.957, 0.969],
                                    "shadow": True,
                                    "font_scale_factor": 0.82,
                                    "layer": 6,
                                    "bindings": [{"binding_name": "#form_button_text", "binding_type": "collection", "binding_collection_name": "form_buttons"}],
                                }
                            }],
                        }
                    },
                    {
                        "cta_col": {
                            "type": "stack_panel",
                            "orientation": "vertical",
                            "size": [62, 22],
                            "anchor_from": "right_middle",
                            "anchor_to": "right_middle",
                            "offset": [-10, 0],
                            "collection_name": "form_buttons",
                            "controls": [{f"play_{index}@{btn_ref}": {"collection_index": index, "$btn_text": play_label}}],
                        }
                    },
                ],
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
        "celestiahub_btn_primary": make_action_btn("btn_play_primary", 62, 22),
        "celestiahub_btn_secondary": make_action_btn("btn_play_secondary", 62, 22),
        "celestiahub_btn_util": make_util_btn(),
        "celestiahub_close_button@common.close_button": {
            "size": [22, 22],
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
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.65, "size": ["100%", "100%"], "layer": 1}},
                {
                    "ore_panel": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/panel_ore",
                        "size": ["92%", "90%"],
                        "max_size": [380, 210],
                        "min_size": [280, 190],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [{
                            "inner": {
                                "type": "stack_panel",
                                "orientation": "vertical",
                                "size": ["100% - 32px", "100% - 22px"],
                                "anchor_from": "center",
                                "anchor_to": "center",
                                "layer": 3,
                                "controls": [
                                    {
                                        "header": {
                                            "type": "panel",
                                            "size": ["100%", 26],
                                            "controls": [
                                                {
                                                    "title": {
                                                        "type": "label",
                                                        "text": "#text",
                                                        "color": [0.949, 0.957, 0.969],
                                                        "shadow": True,
                                                        "anchor_from": "left_middle",
                                                        "anchor_to": "left_middle",
                                                        "layer": 5,
                                                        "bindings": [
                                                            {"binding_name": "#title_text"},
                                                            {"binding_type": "view", "source_property_name": f"(#title_text - '{games_tag}')", "target_property_name": "#text"},
                                                        ],
                                                    }
                                                },
                                                {
                                                    "online": {
                                                        "type": "label",
                                                        "text": "#form_text",
                                                        "color": [0.573, 0.604, 0.659],
                                                        "font_scale_factor": 0.78,
                                                        "anchor_from": "right_middle",
                                                        "anchor_to": "right_middle",
                                                        "offset": [-30, 0],
                                                        "layer": 5,
                                                        "bindings": [{"binding_name": "#form_text"}],
                                                    }
                                                },
                                                {"close_btn@server_form.celestiahub_close_button": {}},
                                            ],
                                        }
                                    },
                                    {"hdr_gap": {"type": "panel", "size": ["100%", 12]}},
                                    make_mode_row(0, True),
                                    {"g1": {"type": "panel", "size": ["100%", 6]}},
                                    make_mode_row(1, False),
                                    {"g2": {"type": "panel", "size": ["100%", 6]}},
                                    make_mode_row(2, False),
                                    {"g3": {"type": "panel", "size": ["100%", 8]}},
                                    {
                                        "util_row": {
                                            "type": "stack_panel",
                                            "orientation": "horizontal",
                                            "size": ["100%", 21],
                                            "controls": [
                                                {
                                                    "u_left": {
                                                        "type": "stack_panel",
                                                        "orientation": "vertical",
                                                        "size": ["fill", 21],
                                                        "collection_name": "form_buttons",
                                                        "controls": [{"btn_wardrobe@server_form.celestiahub_btn_util": {"collection_index": 4}}],
                                                    }
                                                },
                                                {"u_gap": {"type": "panel", "size": [6, 1]}},
                                                {
                                                    "u_right": {
                                                        "type": "stack_panel",
                                                        "orientation": "vertical",
                                                        "size": ["fill", 21],
                                                        "collection_name": "form_buttons",
                                                        "controls": [{"btn_skills@server_form.celestiahub_btn_util": {"collection_index": 5}}],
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
                        "texture": "textures/ui/celestiahub/panel_ore_9s",
                        "size": ["84%", "80%"],
                        "max_size": [340, 200],
                        "min_size": [230, 150],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [{
                            "sub_inner": {
                                "type": "stack_panel",
                                "orientation": "vertical",
                                "size": ["100% - 24px", "100% - 20px"],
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
                                                        "color": [0.949, 0.957, 0.969],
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
# Crisp balanced pixel font (PREVIEW PNG ONLY — never bundled inside RP!)
# ---------------------------------------------------------------------------

GLYPHS: Dict[str, Tuple[int, List[str]]] = {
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
    "c": (2, [".###.", "#...#", "#....", "#...#", ".###."]),
    "d": (0, ["....#", "....#", ".####", "#...#", "#...#", "#...#", ".####"]),
    "e": (2, [".###.", "#...#", "#####", "#....", ".###."]),
    "f": (0, [".##", "#..", "###", "#..", "#..", "#..", "#.."]),
    "g": (2, [".####", "#...#", "#...#", ".####", "....#", ".###."]),
    "h": (0, ["#....", "#....", "####.", "#...#", "#...#", "#...#", "#...#"]),
    "i": (0, ["#", ".", "#", "#", "#", "#", "#"]),
    "j": (0, [".#", "..", ".#", ".#", ".#", ".#", "#."]),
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
    " ": (0, [".."]),
    "-": (3, ["###"]),
    ".": (6, ["#"]),
    ",": (5, [".#", "#."]),
    ":": (2, ["#", ".", ".", ".", "#"]),
    "/": (0, ["...#", "...#", "..#.", "..#.", ".#..", "#...", "#..."]),
    "|": (0, ["#", "#", "#", "#", "#", "#", "#"]),
    "·": (3, ["#"]),
    "(": (0, [".#", "#.", "#.", "#.", "#.", "#.", ".#"]),
    ")": (0, ["#.", ".#", ".#", ".#", ".#", ".#", "#."]),
    "[": (0, ["##", "#.", "#.", "#.", "#.", "#.", "##"]),
    "]": (0, ["##", ".#", ".#", ".#", ".#", ".#", "##"]),
    "+": (1, ["..#..", "..#..", "#####", "..#..", "..#.."]),
    "×": (2, ["#...#", ".#.#.", "..#..", ".#.#.", "#...#"]),
    "<": (1, ["...#", "..#.", ".#..", "#...", ".#..", "..#.", "...#"]),
    "=": (2, ["####", "....", "####"]),
    "%": (0, ["##..#", "##.#.", "..#..", ".#.##", "#..##"]),
    "&": (0, [".##..", "#..#.", ".##..", "#.#.#", "#..#.", "#..#.", ".##.#"]),
    "_": (6, ["#####"]),
}


def text_w(text: str, scale: int = 1) -> int:
    if not text:
        return 0
    return max(0, sum((len(GLYPHS.get(ch, GLYPHS[" "])[1][0]) + 1) * scale for ch in text) - scale)


def draw_text(img: Image.Image, x: int, y: int, text: str, col: RGBA, scale: int = 1, shadow: RGBA | None = None) -> None:
    cx = x
    for ch in text:
        yo, rows = GLYPHS.get(ch, GLYPHS[" "])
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


def draw_preview_vanilla_icon(kind: str) -> Image.Image:
    """Schematic 16x16 vanilla-item thumbnails strictly for the illustrative preview PNG (never packed!)."""
    img = new_img(16, 16)
    if kind == "GRASS_BLOCK":
        # Crisp isometric Minecraft grass block cube (schematic preview only)
        art = [
            "......TTTT......",
            "....TTTTTTTT....",
            "..TTTTtTTTTtTT..",
            ".TTTTTtTTTTtTTT.",
            ".GGTTTTTTTTTTgg.",
            ".GGGGtTTTTttggg.",
            ".GGGgGGGGGGgggg.",
            ".LLlGLLLLggRrRR.",
            ".LLLLLLLLRRRRRR.",
            ".LLLLlLLLRRrrRR.",
            ".LLLLLLLLRRRRRR.",
            ".LLlLLLLLRRrRRR.",
            "...LLLLLLRRRR...",
            ".....LLLLRR.....",
            ".......LR.......",
            "................",
        ]
        mp = {".": (0, 0, 0, 0), "T": hx("#6EB547"), "t": hx("#8AD45D"),
              "G": hx("#549635"), "g": hx("#3E7027"),
              "L": hx("#7A5437"), "l": hx("#966A46"),
              "R": hx("#5C3D28"), "r": hx("#472F1E")}
        for y, row in enumerate(art):
            for x, ch in enumerate(row):
                px(img, x, y, mp[ch])
    elif kind == "OAK_SAPLING":
        art = [
            "................",
            "......ggGG......",
            "....ggGGGGGg....",
            "...gGGGgGGGGG...",
            "...gGGGGgGGgG...",
            "..gGGgGGGGGGGg..",
            "...gGggggGGgg...",
            ".....ggWWgg.....",
            ".......WW.......",
            ".......wW.......",
            "......wWW.......",
            ".......WW.......",
            ".......WWw......",
            "......wWWw......",
            "................",
            "................",
        ]
        mp = {".": (0, 0, 0, 0), "g": hx("#3B7A28"), "G": hx("#64B33C"), "W": hx("#7A5233"), "w": hx("#4D321E")}
        for y, row in enumerate(art):
            for x, ch in enumerate(row):
                px(img, x, y, mp[ch])
    elif kind == "IRON_SWORD":
        art = [
            ".............OO.",
            "............OBO.",
            "...........OBBO.",
            "..........OBBO..",
            ".........OBBO...",
            "........OBBO....",
            ".......OBBO.....",
            "..OO..OBBO......",
            "..OGOOBBO.......",
            "...OGGGO........",
            "...OOGO.........",
            "..OWO.OO........",
            ".OWO............",
            ".OO.............",
            "................",
            "................",
        ]
        mp = {".": (0, 0, 0, 0), "O": hx("#2B2F36"), "B": hx("#D7DDE6"), "G": hx("#8C96A6"), "W": hx("#7A5233")}
        for y, row in enumerate(art):
            for x, ch in enumerate(row):
                px(img, x, y, mp[ch])
    elif kind == "LEATHER_CHESTPLATE":
        art = [
            "..OOO....OOO....",
            ".OLLLO..OLLLO...",
            "OLLdLLLLLLdLLO..",
            "OLLddLLLLddLLO..",
            "OO..LLLLLL..OO..",
            "....LLddLL......",
            "....LLLLLL......",
            "....LLddLL......",
            "....LLLLLL......",
            "....ddLLdd......",
            "....OOOOOO......",
            "................",
            "................",
            "................",
            "................",
            "................",
        ]
        mp = {".": (0, 0, 0, 0), "O": hx("#332116"), "L": hx("#A66742"), "d": hx("#73452A")}
        for y, row in enumerate(art):
            for x, ch in enumerate(row):
                px(img, x, y, mp[ch])
    elif kind == "ENCHANTED_BOOK":
        art = [
            "...OOOOOOOOOO...",
            "..OPPPPPPPPPPO..",
            "..OPCCCCCCCCPO..",
            "..OPPPPPPPPPPO..",
            "..OPWWWWWWWWPO..",
            "..OPPPPPPPPPPO..",
            "..OPPPGGGGPPPO..",
            "..OPPPPPPPPPPO..",
            "..OPPPPPPPPPPO..",
            "..OOddOOOOOOdO..",
            "...OOOOOOOOOO...",
            "................",
            "................",
            "................",
            "................",
            "................",
        ]
        mp = {".": (0, 0, 0, 0), "O": hx("#1A1324"), "P": hx("#6F4A9E"), "C": hx("#A8C6FF"),
              "W": hx("#D9E4FF"), "G": hx("#E3B44C"), "d": hx("#EFE5CE")}
        for y, row in enumerate(art):
            for x, ch in enumerate(row):
                px(img, x, y, mp[ch])
    return img


def draw_ore_preview(canvas: Image.Image, ox: int, oy: int, sprites: Dict[str, Image.Image], cfg: dict,
                     hovered_row: int | None = None, show_crosshair: bool = False) -> None:
    S = 2

    def paste_2x(name: str, lx: int, ly: int) -> None:
        sp = sprites[name]
        canvas.alpha_composite(sp.resize((sp.width * S, sp.height * S), Image.Resampling.NEAREST), (ox + lx * S, oy + ly * S))

    paste_2x("panel_ore", 0, 0)

    # Header
    draw_text(canvas, ox + 18 * S, oy + 14 * S, str(cfg["ui"]["title"]), C["text"], 2, C["out"])
    online = str(cfg["ui"]["subtitle"]).replace("{online}", "2")
    draw_text(canvas, ox + 333 * S - text_w(online, 1), oy + 19 * S, online, hx("#8E96A4"), 1)
    paste_2x("btn_close", 342, 11)
    draw_text(canvas, ox + 353 * S - text_w("×", 2) // 2, oy + 15 * S, "×", C["text"], 2, C["out"])

    # 3 stacked horizontal mode rows
    play_lbl = str(cfg["ui"]["play-button-label"])
    y = 49
    for idx, g in enumerate(cfg["games"][:3]):
        hovered = (hovered_row == idx)
        paste_2x("row_ore_hover" if hovered else "row_ore", 16, y)
        ico = draw_preview_vanilla_icon(str(g["java-vanilla-material"]))
        canvas.alpha_composite(ico.resize((40, 40), Image.Resampling.NEAREST), (ox + 25 * S, oy + (y + 8) * S))

        draw_text(canvas, ox + 58 * S, oy + (y + 7) * S, str(g["name"]), C["text"], 2, C["out"])
        draw_text(canvas, ox + 58 * S, oy + (y + 23) * S, str(g["description"]), hx("#929AA8"), 1)

        if idx == 0:
            btn_name = "btn_play_primary_hover" if hovered else "btn_play_primary"
        else:
            btn_name = "btn_play_secondary_hover" if hovered else "btn_play_secondary"
        paste_2x(btn_name, 292, y + 7)
        draw_text(canvas, ox + (292 + 31) * S - text_w(play_lbl, 2) // 2, oy + (y + 10) * S, play_lbl, C["text"], 2, C["out"])

        if hovered and show_crosshair:
            # Place crosshair on open row surface to demonstrate whole-row clickability without obscuring "Play"
            cx, cy = ox + 240 * S, oy + (y + 18) * S
            hline(canvas, cx - 7, cx + 7, cy, C["text"])
            vline(canvas, cx, cy - 7, cy + 7, C["text"])
        y += 42

    # Bottom 2-up utility strip (Wardrobe | Skills)
    for lx, tab_key, ikind in ((16, "info", "LEATHER_CHESTPLATE"), (193, "links", "ENCHANTED_BOOK")):
        paste_2x("btn_util", lx, 177)
        tlbl = str(cfg["tabs"][tab_key]["label"])
        ico = draw_preview_vanilla_icon(ikind)
        canvas.alpha_composite(ico.resize((24, 24), Image.Resampling.NEAREST), (ox + (lx + 10) * S, oy + 181 * S))
        draw_text(canvas, ox + (lx + 85) * S - text_w(tlbl, 1) // 2, oy + 184 * S, tlbl, C["text"], 1, C["out"])


def render_preview(cfg: dict, sprites: Dict[str, Image.Image]) -> Path:
    W, H = 820, 960
    canvas = new_img(W, H, hx("#0F1217"))

    rect(canvas, 0, 0, W - 1, 24, hx("#171B22"))
    hline(canvas, 0, W - 1, 24, C["row_hi"])
    disc = "Illustrative preview  ·  Schematic icons (live game uses real vanilla textures)"
    draw_text(canvas, (W - text_w(disc, 1)) // 2, 9, disc, hx("#9BA3B2"), 1, C["out"])

    draw_text(canvas, 30, 38, "Java Edition (1.21.7+)  ·  Custom ItemDisplay + Interaction (NO vanilla Dialog)", C["em_hi"], 1, C["out"])
    draw_text(canvas, 30, 50, "Whole row highlights on crosshair hover (shown on Skyblock)  ·  [F] or × to close", hx("#8E96A4"), 1)
    draw_ore_preview(canvas, 30, 66, sprites, cfg, hovered_row=1, show_crosshair=True)

    draw_text(canvas, 30, 500, "Bedrock Edition  ·  Floodgate SimpleForm + isolated ui/server_form.json", hx("#7AA7FF"), 1, C["out"])
    draw_text(canvas, 30, 512, "Same compact Ore-UI stack  ·  Mojangles font only  ·  Touch & controller safe", hx("#8E96A4"), 1)
    draw_ore_preview(canvas, 30, 528, sprites, cfg, hovered_row=None, show_crosshair=False)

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
    pack_icon = sprites["pack_crest"].resize((64, 64), Image.Resampling.NEAREST)

    # --- Java Resource Pack (ZERO assets/minecraft/ overrides, ZERO fake scene art!) ---
    j_item_defs = java_root / "assets" / "celestiahub" / "items"
    j_item_models = java_root / "assets" / "celestiahub" / "models" / "item"
    j_item_tex = java_root / "assets" / "celestiahub" / "textures" / "item"
    j_gui_tex = java_root / "assets" / "celestiahub" / "textures" / "gui" / "sprites" / "celestiahub"
    for d in (j_item_defs, j_item_models, j_item_tex, j_gui_tex):
        d.mkdir(parents=True, exist_ok=True)

    write_json(java_root / "pack.mcmeta", {
        "pack": {
            "description": "CelestiaHubUI Ore-UI v5 (namespace: celestiahub)",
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

    for name, (w, h, b) in {"panel_ore_9s": (24, 24, 4), "row_ore_9s": (24, 24, 4), "slot_well": (24, 24, 4)}.items():
        sprites[name].save(j_gui_tex / f"{name}.png")
        write_json(j_gui_tex / f"{name}.png.mcmeta", java_nineslice_mcmeta(w, h, b))

    # --- Bedrock Resource Pack (.mcpack) ---
    b_ui_tex = bedrock_root / "textures" / "ui" / "celestiahub"
    b_ui_tex.mkdir(parents=True, exist_ok=True)
    write_json(bedrock_root / "manifest.json", {
        "format_version": 2,
        "header": {
            "name": "CelestiaHubUI Ore-UI",
            "description": "Modern compact Minecraft Ore-UI selector for Celestia Nation Hub.",
            "uuid": BEDROCK_HEADER_UUID,
            "version": [1, 0, 0],
            "min_engine_version": [1, 21, 0],
        },
        "modules": [{
            "description": "CelestiaHubUI Ore-UI textures and server_form JSON UI",
            "type": "resources",
            "uuid": BEDROCK_MODULE_UUID,
            "version": [1, 0, 0],
        }],
    })
    pack_icon.save(bedrock_root / "pack_icon.png")

    sprites["panel_ore"].save(b_ui_tex / "panel_ore.png")
    sprites["row_ore"].save(b_ui_tex / "row_ore.png")
    sprites["row_ore_hover"].save(b_ui_tex / "row_ore_hover.png")

    b_ns_specs = {
        "panel_ore_9s": (24, 24, 4),
        "row_ore_9s": (24, 24, 4),
        "row_ore_9s_hover": (24, 24, 4),
        "slot_well": (24, 24, 4),
        "btn_play_primary": (62, 22, 4),
        "btn_play_primary_hover": (62, 22, 4),
        "btn_play_primary_pressed": (62, 22, 4),
        "btn_play_secondary": (62, 22, 4),
        "btn_play_secondary_hover": (62, 22, 4),
        "btn_play_secondary_pressed": (62, 22, 4),
        "btn_util": (171, 21, 4),
        "btn_util_hover": (171, 21, 4),
        "btn_util_pressed": (171, 21, 4),
        "btn_close": (22, 22, 4),
        "btn_close_hover": (22, 22, 4),
        "btn_close_pressed": (22, 22, 4),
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
        f"# CelestiaHubUI v1.0.0 (Ore-UI v5) Resource Pack Checksums\n"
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
