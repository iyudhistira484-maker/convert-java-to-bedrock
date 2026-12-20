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
from PIL import Image, ImageDraw, ImageFilter

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from mc_font import build_java_font_sheet, draw_mc_text, measure_mc_text  # noqa: E402
from showcase_art import BADGE_SPECS, MODE_IDS, PALETTE, SUB_IDS, build_all_sprites, build_panel_showcase  # noqa: E402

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

# Coexist cleanly with CelestiaUI-Bedrock (Earth v3.0.14+) in the same Geyser-Velocity/packs/ folder.
# Both packs MUST hide vanilla long_form for ALL Hub + Earth title tags regardless of load order.
EARTH_LONG_FORM_TAGS = ("§b§c§e§p§1", "§b§c§e§m§1", "§b§c§e§p", "§b§c§e§m", "§b§c§e§w", "§b§c§e§k")


def java_display_model_names() -> List[str]:
    names = [
        "panel_showcase",
        "wordmark_celestia",
        "hint_java",
        "btn_cta_gold",
        "btn_cta_gold_hover",
        "btn_cta_gold_pressed",
        "btn_cta_java",
        "btn_cta_java_hover",
        "btn_cta_java_pressed",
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

def build_long_form_hide_expr(games_tag: str, sub_tag: str, welcome_tag: str) -> str:
    all_tags = (games_tag, sub_tag, welcome_tag, *EARTH_LONG_FORM_TAGS)
    return "((#title_text" + "".join(f" - '{t}'" for t in all_tags) + ") = #title_text)"


def build_bedrock_server_form(cfg: dict) -> dict:
    games_tag = str(cfg["bedrock"]["games-title-tag"])
    sub_tag = str(cfg["bedrock"]["sub-title-tag"])
    welcome_tag = str(cfg["bedrock"].get("welcome-title-tag", "§c§h§u§w"))
    long_form_hide_expr = build_long_form_hide_expr(games_tag, sub_tag, welcome_tag)

    def make_static_btn(ctrl_name: str, index: int, w: int, h: int, tex_prefix: str) -> dict:
        return {
            f"{ctrl_name}_wrap": {
                "type": "stack_panel",
                "orientation": "vertical",
                "size": [w, h],
                "collection_name": "form_buttons",
                "controls": [{
                    f"{ctrl_name}": {
                        "type": "button",
                        "collection_index": index,
                        "size": [w, h],
                        "layer": 8,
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
                            {"default": {"type": "image", "texture": f"textures/ui/celestiahub/{tex_prefix}", "size": ["100%", "100%"]}},
                            {"hover": {"type": "image", "texture": f"textures/ui/celestiahub/{tex_prefix}_hover", "size": ["100%", "100%"]}},
                            {"pressed": {"type": "image", "texture": f"textures/ui/celestiahub/{tex_prefix}_pressed", "size": ["100%", "100%"]}},
                        ],
                    }
                }],
            }
        }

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
                            {"default": {"type": "image", "texture": f"textures/ui/celestiahub/{tex_prefix}", "size": ["100%", "100%"]}},
                            {"hover": {"type": "image", "texture": f"textures/ui/celestiahub/{tex_prefix}_hover", "size": ["100%", "100%"]}},
                            {"pressed": {"type": "image", "texture": f"textures/ui/celestiahub/{tex_prefix}_pressed", "size": ["100%", "100%"]}},
                        ],
                    }
                }],
            }
        }

    def make_badge_overlays(prefix: str, size: list, offset: list) -> list:
        out_ctrls = []
        for b_key, _hero_lbl, _card_lbl, _st_key, tag in BADGE_SPECS:
            out_ctrls.append({
                f"{prefix}{b_key}": {
                    "type": "image",
                    "texture": f"textures/ui/celestiahub/{prefix}{b_key}",
                    "size": size,
                    "anchor_from": "top_right",
                    "anchor_to": "top_right",
                    "offset": offset,
                    "layer": 11,
                    "bindings": [
                        {
                            "binding_type": "collection",
                            "binding_collection_name": "form_buttons",
                            "binding_name": "#form_button_text",
                        },
                        {
                            "binding_type": "view",
                            "source_property_name": f"(not ((#form_button_text - '{tag}') = #form_button_text))",
                            "target_property_name": "#visible",
                        },
                    ],
                }
            })
        return out_ctrls

    def make_mode_card(index: int) -> dict:
        card_badges = make_badge_overlays("badge_card_", [34, 9], [-7, 7])
        return {
            f"card_{index}": {
                "type": "stack_panel",
                "orientation": "vertical",
                "size": [130, 64],
                "collection_name": "form_buttons",
                "controls": [{
                    f"btn_{index}": {
                        "type": "button",
                        "collection_index": index,
                        "size": [130, 64],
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
                                    "controls": card_badges,
                                }
                            },
                            {
                                "hover": {
                                    "type": "image",
                                    "texture": "#texture",
                                    "alpha": 0.96,
                                    "size": ["100%", "100%"],
                                    "bindings": [{
                                        "binding_name": "#form_button_texture",
                                        "binding_name_override": "#texture",
                                        "binding_type": "collection",
                                        "binding_collection_name": "form_buttons",
                                    }],
                                    "controls": card_badges,
                                }
                            },
                            {
                                "pressed": {
                                    "type": "image",
                                    "texture": "#texture",
                                    "alpha": 0.86,
                                    "size": ["100%", "100%"],
                                    "bindings": [{
                                        "binding_name": "#form_button_texture",
                                        "binding_name_override": "#texture",
                                        "binding_type": "collection",
                                        "binding_collection_name": "form_buttons",
                                    }],
                                    "controls": card_badges,
                                }
                            },
                        ],
                    }
                }],
            }
        }

    def make_hero_cta_controls(suffix: str) -> list:
        return [
            {
                "play_pill": {
                    "type": "image",
                    "texture": f"textures/ui/celestiahub/btn_cta_bedrock{suffix}",
                    "size": [112, 24],
                    "anchor_from": "top_left",
                    "anchor_to": "top_left",
                    "offset": [17, 79],
                    "layer": 8,
                    "bindings": [
                        {
                            "binding_type": "collection",
                            "binding_collection_name": "form_buttons",
                            "binding_name": "#form_button_text",
                        },
                        {
                            "binding_type": "view",
                            "source_property_name": "((#form_button_text - '§s§o§o§n') = #form_button_text)",
                            "target_property_name": "#visible",
                        },
                    ],
                }
            },
            {
                "soon_pill": {
                    "type": "image",
                    "texture": f"textures/ui/celestiahub/btn_cta_soon{suffix}",
                    "size": [112, 24],
                    "anchor_from": "top_left",
                    "anchor_to": "top_left",
                    "offset": [17, 79],
                    "layer": 8,
                    "bindings": [
                        {
                            "binding_type": "collection",
                            "binding_collection_name": "form_buttons",
                            "binding_name": "#form_button_text",
                        },
                        {
                            "binding_type": "view",
                            "source_property_name": "(not ((#form_button_text - '§s§o§o§n') = #form_button_text))",
                            "target_property_name": "#visible",
                        },
                    ],
                }
            },
            {
                "live_status_pill": {
                    "type": "image",
                    "texture": "textures/ui/Black",
                    "alpha": 0.68,
                    "size": ["100%c + 10px", 15],
                    "anchor_from": "bottom_right",
                    "anchor_to": "bottom_right",
                    "offset": [-12, -9],
                    "layer": 9,
                    "bindings": [
                        {"binding_name": "#form_text"},
                        {
                            "binding_type": "view",
                            "source_property_name": "(not (#form_text = ''))",
                            "target_property_name": "#visible",
                        },
                    ],
                    "controls": [{
                        "live_status_label": {
                            "type": "label",
                            "text": "#form_text",
                            "shadow": True,
                            "font_scale_factor": 0.75,
                            "anchor_from": "center",
                            "anchor_to": "center",
                            "layer": 10,
                            "bindings": [{"binding_name": "#form_text"}],
                        }
                    }],
                }
            },
            *make_badge_overlays("badge_hero_", [56, 9], [-12, 11]),
        ]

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
                        "source_property_name": long_form_hide_expr,
                        "target_property_name": "#visible",
                    },
                ],
            }]
        },
        "celestiahub_close_button@common.close_button": {
            "size": [19, 19],
            "focus_enabled": True,
            "$close_button_offset": [0, 0],
            "$close_button_panel_size": [19, 19],
            "$close_button_to_button_id": "button.menu_exit",
            "bindings": [],
            "controls": [
                {"default": {"type": "image", "texture": "textures/ui/celestiahub/btn_close_x", "size": ["100%", "100%"]}},
                {"hover": {"type": "image", "texture": "textures/ui/celestiahub/btn_close_x_hover", "size": ["100%", "100%"]}},
                {"pressed": {"type": "image", "texture": "textures/ui/celestiahub/btn_close_x_pressed", "size": ["100%", "100%"]}},
            ],
        },
        "celestiahub_long_form_router": {
            "type": "panel",
            "size": ["100%", "100%"],
            "controls": [
                {"welcome_screen@server_form.celestiahub_welcome_screen": {}},
                {"games_screen@server_form.celestiahub_games_screen": {}},
                {"sub_screen@server_form.celestiahub_sub_screen": {}},
            ],
        },
        "celestiahub_welcome_screen": {
            "type": "panel",
            "size": ["100%", "100%"],
            "bindings": [
                {"binding_name": "#title_text"},
                {
                    "binding_type": "view",
                    "source_property_name": f"(not ((#title_text - '{welcome_tag}') = #title_text))",
                    "target_property_name": "#visible",
                },
            ],
            "controls": [
                {"dim_bg": {"type": "image", "texture": "textures/ui/Black", "alpha": 0.72, "size": ["100%", "100%"], "layer": 1}},
                {
                    "welcome_frame": {
                        "type": "image",
                        "texture": "textures/ui/celestiahub/panel_showcase",
                        "size": [440, 248],
                        "anchor_from": "center",
                        "anchor_to": "center",
                        "layer": 2,
                        "controls": [{
                            "w_inner": {
                                "type": "stack_panel",
                                "orientation": "vertical",
                                "size": [404, 248],
                                "anchor_from": "top_middle",
                                "anchor_to": "top_middle",
                                "layer": 3,
                                "controls": [
                                    {"w_top_pad": {"type": "panel", "size": ["100%", 12]}},
                                    {
                                        "w_header": {
                                            "type": "panel",
                                            "size": ["100%", 19],
                                            "controls": [
                                                {
                                                    "w_wordmark": {
                                                        "type": "image",
                                                        "texture": "textures/ui/celestiahub/wordmark_celestia",
                                                        "size": [104, 17],
                                                        "anchor_from": "left_middle",
                                                        "anchor_to": "left_middle",
                                                        "layer": 5,
                                                    }
                                                },
                                                {
                                                    "w_right_nav": {
                                                        "type": "stack_panel",
                                                        "orientation": "horizontal",
                                                        "size": ["100%c", 19],
                                                        "anchor_from": "right_middle",
                                                        "anchor_to": "right_middle",
                                                        "layer": 6,
                                                        "controls": [
                                                            make_static_btn("w_discord", 2, 58, 19, "btn_nav_sm"),
                                                            {"wg1": {"type": "panel", "size": [4, 1]}},
                                                            {"w_close@server_form.celestiahub_close_button": {}},
                                                        ],
                                                    }
                                                },
                                            ],
                                        }
                                    },
                                    {"w_h_gap": {"type": "panel", "size": ["100%", 11]}},
                                    {
                                        "w_hero": {
                                            "type": "image",
                                            "texture": "textures/ui/celestiahub/welcome_hero",
                                            "size": [404, 148],
                                            "layer": 4,
                                            "controls": [
                                                {
                                                    "w_btn_row": {
                                                        "type": "stack_panel",
                                                        "orientation": "horizontal",
                                                        "size": ["100%c", 24],
                                                        "anchor_from": "top_left",
                                                        "anchor_to": "top_left",
                                                        "offset": [20, 102],
                                                        "layer": 7,
                                                        "controls": [
                                                            make_static_btn("w_choose", 0, 112, 24, "btn_welcome_cta"),
                                                            {"wbg": {"type": "panel", "size": [7, 1]}},
                                                            make_static_btn("w_explore", 1, 98, 24, "btn_welcome_explore"),
                                                        ],
                                                    }
                                                }
                                            ],
                                        }
                                    },
                                    {"w_m_gap": {"type": "panel", "size": ["100%", 8]}},
                                    {
                                        "w_chips": {
                                            "type": "stack_panel",
                                            "orientation": "horizontal",
                                            "size": [404, 30],
                                            "controls": [
                                                make_static_btn("w_chip_0", 3, 130, 30, "chip_welcome_0"),
                                                {"wc1": {"type": "panel", "size": [7, 1]}},
                                                make_static_btn("w_chip_1", 4, 130, 30, "chip_welcome_1"),
                                                {"wc2": {"type": "panel", "size": [7, 1]}},
                                                make_static_btn("w_chip_2", 5, 130, 30, "chip_welcome_2"),
                                            ],
                                        }
                                    },
                                    {"w_b_gap": {"type": "panel", "size": ["100%", 4]}},
                                    {
                                        "w_hint_img": {
                                            "type": "image",
                                            "texture": "textures/ui/celestiahub/hint_welcome",
                                            "size": [404, 12],
                                            "layer": 5,
                                        }
                                    },
                                    {"w_bot_pad": {"type": "panel", "size": ["100%", 4]}},
                                ],
                            }
                        }],
                    }
                },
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
                                    {"top_pad": {"type": "panel", "size": ["100%", 12]}},
                                    {
                                        "header": {
                                            "type": "panel",
                                            "size": ["100%", 19],
                                            "controls": [
                                                {
                                                    "wordmark": {
                                                        "type": "image",
                                                        "texture": "textures/ui/celestiahub/wordmark_celestia",
                                                        "size": [104, 17],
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
                                    {"h_gap": {"type": "panel", "size": ["100%", 11]}},
                                    {
                                        "hero_holder": {
                                            "type": "stack_panel",
                                            "orientation": "vertical",
                                            "size": [404, 116],
                                            "collection_name": "form_buttons",
                                            "controls": [{
                                                "hero_cta": {
                                                    "type": "button",
                                                    "collection_index": 7,
                                                    "size": [404, 116],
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
                                                                "controls": make_hero_cta_controls(""),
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
                                                                "controls": make_hero_cta_controls("_hover"),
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
                                                                "controls": make_hero_cta_controls("_pressed"),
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
                                            "size": [404, 64],
                                            "controls": [
                                                make_mode_card(0),
                                                {"s1": {"type": "panel", "size": [7, 1]}},
                                                make_mode_card(1),
                                                {"s2": {"type": "panel", "size": [7, 1]}},
                                                make_mode_card(2),
                                            ],
                                        }
                                    },
                                    {"b_gap": {"type": "panel", "size": ["100%", 2]}},
                                    {
                                        "hint_img": {
                                            "type": "image",
                                            "texture": "textures/ui/celestiahub/hint_bedrock",
                                            "size": [404, 12],
                                            "layer": 5,
                                        }
                                    },
                                    {"bot_pad": {"type": "panel", "size": ["100%", 4]}},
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
    active_idx: int,
    edition: str,
) -> None:
    """PURE sprite composition — ZERO preview-only text! Identical pixels to live Java & Bedrock packs."""
    active = modes[active_idx]

    # Outer sleek matte obsidian rounded window (880x496)
    canvas.alpha_composite(sprites["panel_showcase"], (ox, oy))

    # Header left: baked wordmark_celestia (exact 208x34 @ 2x -> 104x17 logical px)
    canvas.alpha_composite(sprites["wordmark_celestia"], (ox + 36, oy + 24))

    # Header right: baked [ WARDROBE ] [ PARKOUR ] [ STORE ] [ DISCORD ] [ × ]
    close_x, nav_y = ox + 806, oy + 24
    disc_x = close_x - 8 - 116
    store_x = disc_x - 8 - 92
    park_x = store_x - 8 - 120
    ward_x = park_x - 8 - 136

    canvas.alpha_composite(sprites["btn_nav_pill"], (ward_x, nav_y))
    p_key = "btn_nav_md_hover" if edition == "java" else "btn_nav_md"
    canvas.alpha_composite(sprites[p_key], (park_x, nav_y))
    canvas.alpha_composite(sprites["btn_nav_xs"], (store_x, nav_y))
    canvas.alpha_composite(sprites["btn_nav_sm"], (disc_x, nav_y))
    canvas.alpha_composite(sprites["btn_close_x"], (close_x, nav_y))

    # Wide rounded Hero Stage (808x232) + dynamic status badge overlay
    hero_x, hero_y = ox + 36, oy + 84
    canvas.alpha_composite(sprites[f"hero_{active['id']}"], (hero_x, hero_y))
    canvas.alpha_composite(sprites[f"badge_hero_{active['badge_key']}"], (hero_x + 808 - 24 - 112, hero_y + 22))

    # Baked golden pill CTA (PLAY for live realms, violet COMING SOON for unreleased/unconfigured)
    if active.get("is_live", True):
        cta_key = "btn_cta_java" if edition == "java" else "btn_cta_bedrock"
    else:
        cta_key = "btn_cta_soon"
    canvas.alpha_composite(sprites[cta_key], (hero_x + 34, hero_y + 158))

    # Bottom 3 generous wide landscape cards (260x128 each, 14px gap -> 808px EXACT!)
    ty = oy + 332
    for idx, mode in enumerate(modes):
        tx = ox + 36 + idx * (260 + 14)
        state = "active" if idx == active_idx else "default"
        canvas.alpha_composite(sprites[f"card_{mode['id']}" + ("" if state == "default" else f"_{state}")], (tx, ty))
        canvas.alpha_composite(sprites[f"badge_card_{mode['badge_key']}"], (tx + 260 - 14 - 68, ty + 14))

    # Baked bottom hint strip (404x12 logical -> 808x24 @ 2x)
    hint_key = "hint_java" if edition == "java" else "hint_bedrock"
    canvas.alpha_composite(sprites[hint_key], (ox + 36, oy + 464))


def render_preview(cfg: dict, sprites: Dict[str, Image.Image]) -> Path:
    modes = []
    for g in cfg["games"][:3]:
        act_type = str(g.get("action", {}).get("type", "none")).strip().lower()
        is_live = act_type == "connect" and bool(str(g.get("action", {}).get("target-server", "")).strip())
        modes.append({
            "id": str(g["id"]),
            "title": str(g["name"]),
            "eyebrow": str(g.get("features") or "REALM"),
            "desc": str(g["description"]),
            "is_live": is_live,
            "badge_key": "live" if is_live else ("soon_violet" if str(g["id"]) == "skyblock" else "soon_amber"),
        })

    W, H = 960, 1140
    canvas = Image.new("RGBA", (W, H), (6, 8, 12, 255))

    for y in range(32):
        for x in range(W):
            canvas.putpixel((x, y), (12, 15, 22, 255))
    disc = "PIXEL-IDENTICAL PREVIEW  ·  ALL TEXT BAKED INTO JAVA & BEDROCK PACK PNGS"
    draw_mc_text(canvas, (W - measure_mc_text(disc, 1)) // 2, 12, disc, PALETTE["muted"], scale=1)

    draw_mc_text(canvas, 40, 48, "JAVA EDITION 1.21.7+  ·  CELESTIA EARTH (ONLINE BADGE + PLAY CTA)",
                 PALETTE["gold_hi"], scale=1, shadow=PALETTE["gold_sh"])
    render_showcase_instance(canvas, 40, 68, sprites, modes, active_idx=0, edition="java")

    draw_mc_text(canvas, 40, 594, "BEDROCK EDITION  ·  UNKNOWN SELECTED (COMING SOON BADGE + MUTED CTA)",
                 (186, 162, 255, 255), scale=1)
    render_showcase_instance(canvas, 40, 614, sprites, modes, active_idx=1, edition="bedrock")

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


def pin_right(img: Image.Image) -> Image.Image:
    """Ensure rightmost column has alpha >= 1 so Minecraft bitmap advance equals logical_w + 1."""
    out = img.copy()
    w, h = out.size
    if w > 0 and h > 0 and out.getpixel((w - 1, 0))[3] == 0:
        out.putpixel((w - 1, 0), (0, 0, 0, 1))
    return out


def make_hit_rect(w: int, h: int = 9) -> Image.Image:
    """Invisible clickable hitbox glyph (single alpha=1 pixel in col w-1)."""
    assert 1 <= w <= 256 and 1 <= h <= 256
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    im.putpixel((w - 1, 0), (0, 0, 0, 1))
    return im


def _add_java_canvas_pack(java_root: Path, sprites: Dict[str, Image.Image]) -> None:
    """
    Build isolated celestiahub:space + celestiahub:canvas bitmap fonts for Paper 1.21.7-1.21.11
    Dialog plainMessage full-screen 2D overlay (same proven technique as CelestiaUI image-5.png).
    Zero assets/minecraft/ overrides; codepoints U+E800..E91A stay completely outside celestiaearth!
    """
    j_font_dir = java_root / "assets" / "celestiahub" / "font"
    j_canvas_tex = java_root / "assets" / "celestiahub" / "textures" / "font" / "canvas"
    j_canvas_tex.mkdir(parents=True, exist_ok=True)

    # 1. Negative/positive power-of-two space font (U+E900..E90A = +1..+1024, U+E910..E91A = -1..-1024)
    advances = {}
    for bit in range(11):
        advances[chr(0xE900 + bit)] = 1 << bit
        advances[chr(0xE910 + bit)] = -(1 << bit)
    write_json(j_font_dir / "space.json", {"providers": [{"type": "space", "advances": advances}]})

    providers = []
    used_cps = set()

    def add_glyph(cp: int, rel: str, img: Image.Image, height: int, y_top: int, pin: bool = True) -> None:
        assert cp not in used_cps, f"duplicate canvas cp {hex(cp)}"
        assert img.width <= 256 and img.height <= 256, f"{rel} {img.size} exceeds 256x256"
        used_cps.add(cp)
        ascent = 7 - y_top
        assert ascent <= height, f"ascent {ascent} > height {height} for {rel}"
        out = pin_right(img) if pin else img
        out.save(j_canvas_tex / f"{rel}.png", optimize=True)
        providers.append({
            "type": "bitmap",
            "file": f"celestiahub:font/canvas/{rel}.png",
            "ascent": ascent,
            "height": height,
            "chars": [chr(cp)],
        })

    def add_tiled(base_cp: int, name: str, img: Image.Image, cols: int, rows: int,
                  logical_tile_h: int, y_offset: int) -> None:
        w, h = img.size
        assert w % cols == 0 and h % rows == 0, f"{name} {w}x{h} not divisible by {cols}x{rows}"
        tw, th = w // cols, h // rows
        assert tw <= 256 and th <= 256, f"{name} tile {tw}x{th} exceeds 256x256"
        for r in range(rows):
            for c in range(cols):
                crop = img.crop((c * tw, r * th, (c + 1) * tw, (r + 1) * th))
                add_glyph(base_cp + r * cols + c, f"{name}_c{c}r{r}", crop,
                          logical_tile_h, y_offset + r * logical_tile_h)

    # 2. Single-glyph rounded obsidian window frame (230x135 PNG -> 460x270 @ 2x, height=270, ascent=12).
    # Drawn directly at 230x135 (4x supersampled) with radius=7 (14px logical) + crisp 1px #222A3A rim.
    # Alone on line 0 with ZERO spaces -> never wraps in StringSplitter, corners match Hero Stage & cards!
    fw, fh, fr, fss = 230, 135, 7, 4
    fhi = Image.new("RGBA", (fw * fss, fh * fss), (0, 0, 0, 0))
    fd = ImageDraw.Draw(fhi)
    fd.rounded_rectangle([0, 0, fw * fss - 1, fh * fss - 1], radius=fr * fss, fill=PALETTE["rim"])
    fd.rounded_rectangle([fss, fss, fw * fss - 1 - fss, fh * fss - 1 - fss],
                         radius=(fr - 1) * fss, fill=PALETTE["bg"])
    panel_frame = fhi.resize((fw, fh), Image.Resampling.LANCZOS)
    # Soft warm gold top-left ambient sheen clipped strictly inside the rounded inner cavity
    fglow = Image.new("RGBA", (fw, fh), (0, 0, 0, 0))
    ImageDraw.Draw(fglow).ellipse([-36, -50, 146, 46], fill=(245, 197, 66, 14))
    fglow = fglow.filter(ImageFilter.GaussianBlur(14))
    fglow_mask_hi = Image.new("L", (fw * fss, fh * fss), 0)
    ImageDraw.Draw(fglow_mask_hi).rounded_rectangle(
        [fss, fss, fw * fss - 1 - fss, fh * fss - 1 - fss], radius=(fr - 1) * fss, fill=255)
    fglow_mask = fglow_mask_hi.resize((fw, fh), Image.Resampling.LANCZOS)
    fglow.putalpha(Image.composite(fglow.getchannel("A"), Image.new("L", (fw, fh), 0), fglow_mask))
    panel_frame.alpha_composite(fglow)
    used_cps.add(0xE800)
    panel_frame.save(j_canvas_tex / "panel_frame_460x270.png", optimize=True)
    providers.append({
        "type": "bitmap",
        "file": "celestiahub:font/canvas/panel_frame_460x270.png",
        "ascent": 12,
        "height": 270,
        "chars": [chr(0xE800)],
    })

    # 3. Inner showcase content ONLY on r=0 (all x in [23..428], strictly inside [0..450] wrap width!)
    add_glyph(0xE870, "wordmark_celestia", sprites["wordmark_celestia"], 17, 6)

    # 4. Header pills + close [x] + golden PLAY CTA (shifted OFF_Y=-6 to center vertically inside 464x272)
    add_glyph(0xE820, "btn_nav_pill", sprites["btn_nav_pill"], 19, 6)
    add_glyph(0xE821, "btn_nav_md", sprites["btn_nav_md"], 19, 6)
    add_glyph(0xE822, "btn_nav_xs", sprites["btn_nav_xs"], 19, 6)
    add_glyph(0xE823, "btn_nav_sm", sprites["btn_nav_sm"], 19, 6)
    add_glyph(0xE824, "btn_close_x", sprites["btn_close_x"], 19, 6)
    add_glyph(0xE825, "btn_cta_java", sprites["btn_cta_java"], 24, 115)
    add_glyph(0xE826, "btn_cta_soon", sprites["btn_cta_soon"], 24, 115)

    # 5. Hero Stage banners (808x232 @ 2x -> 4x1 tiles of 202x232, logical 101x116 each -> 404x116 at y=36)
    for idx, key in enumerate(MODE_IDS):
        add_tiled(0xE830 + idx * 4, f"hero_{key}", sprites[f"hero_{key}"], 4, 1, 116, 36)

    # 6. Wide 3-up cards (260x128 @ 2x -> 2x1 tiles of 130x128, logical 65x64 each -> 130x64 at y=160)
    for idx, key in enumerate(MODE_IDS):
        add_tiled(0xE840 + idx * 2, f"card_{key}", sprites[f"card_{key}"], 2, 1, 64, 160)
        add_tiled(0xE846 + idx * 2, f"card_{key}_active", sprites[f"card_{key}_active"], 2, 1, 64, 160)

    # 7. Bottom hint strip (808x24 @ 2x -> 4x1 tiles of 202x24, logical 101x12 each -> 404x12 at y=226)
    add_tiled(0xE850, "hint_java", sprites["hint_java"], 4, 1, 12, 226)

    # 8. Dedicated Welcome Join screen glyphs (U+E884..E897, zero overlap! 4x2 tiles keep each <=202x148)
    add_tiled(0xE890, "welcome_hero", sprites["welcome_hero"], 4, 2, 74, 30)
    add_glyph(0xE884, "btn_welcome_cta", sprites["btn_welcome_cta"], 24, 132)
    add_glyph(0xE885, "btn_welcome_explore", sprites["btn_welcome_explore"], 24, 132)
    for idx in range(3):
        add_tiled(0xE886 + idx * 2, f"chip_welcome_{idx}", sprites[f"chip_welcome_{idx}"], 2, 1, 30, 186)
    add_tiled(0xE88C, "hint_welcome", sprites["hint_welcome"], 4, 1, 12, 224)

    # 9. Dynamic status badge overlays (U+E8A0..E8A6 hero 56x9 at y=47, U+E8B0..E8B6 card 34x9 at y=167)
    for b_idx, (b_key, _hl, _cl, _sk, _tag) in enumerate(BADGE_SPECS):
        add_glyph(0xE8A0 + b_idx, f"badge_hero_{b_key}", sprites[f"badge_hero_{b_key}"], 9, 47)
        add_glyph(0xE8B0 + b_idx, f"badge_card_{b_key}", sprites[f"badge_card_{b_key}"], 9, 167)

    # 10. Invisible clickable hitbox glyphs (height 9, ascent 7)
    for cp, hw in ((0xE860, 130), (0xE861, 112), (0xE862, 68), (0xE863, 60),
                   (0xE864, 58), (0xE865, 46), (0xE866, 19), (0xE867, 98)):
        add_glyph(cp, f"hit_{hw}", make_hit_rect(hw, 9), 9, 0, pin=False)

    write_json(j_font_dir / "canvas.json", {"providers": providers})


def main() -> None:
    cfg = yaml.safe_load(CONFIG_PATH.read_text(encoding="utf-8"))
    if ASSETS_OUT.exists():
        shutil.rmtree(ASSETS_OUT)

    java_root = ASSETS_OUT / "java-rp"
    bedrock_root = ASSETS_OUT / "bedrock-rp"
    sprites = build_all_sprites(cfg)
    pack_icon = sprites["pack_crest"]

    # --- Java Resource Pack (2D bitmap-canvas Dialog engine, ZERO assets/minecraft/ overrides!) ---
    j_font_tex = java_root / "assets" / "celestiahub" / "textures" / "font"
    j_font_dir = java_root / "assets" / "celestiahub" / "font"
    j_font_tex.mkdir(parents=True, exist_ok=True)
    j_font_dir.mkdir(parents=True, exist_ok=True)

    write_json(java_root / "pack.mcmeta", {
        "pack": {
            "description": "CelestiaHubUI Console Showcase 2D Canvas (namespace: celestiahub)",
            "pack_format": 64,
            "supported_formats": [64, 75],
            "min_format": [64, 0],
            "max_format": [75, 0],
        }
    })
    pack_icon.save(java_root / "pack.png", optimize=True)

    # Full-screen 2D canvas fonts (celestiahub:canvas + celestiahub:space)
    _add_java_canvas_pack(java_root, sprites)

    # Isolated custom pixel small-caps font (celestiahub:ui — used on info/links sub-pages)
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
            "version": [1, 0, 2],
            "min_engine_version": [1, 21, 0],
        },
        "modules": [{
            "description": "CelestiaHubUI Showcase artwork and isolated server_form JSON UI",
            "type": "resources",
            "uuid": BEDROCK_MODULE_UUID,
            "version": [1, 0, 2],
        }],
    })
    pack_icon.save(bedrock_root / "pack_icon.png", optimize=True)

    for name in ("panel_showcase", "wordmark_celestia", "hint_bedrock"):
        sprites[name].save(b_ui_tex / f"{name}.png", optimize=True)

    # Blank gold pill retains 9-slice sidecar for variable sub-screen buttons (BACK)
    for name in ("btn_cta_gold", "btn_cta_gold_hover", "btn_cta_gold_pressed"):
        sprites[name].save(b_ui_tex / f"{name}.png", optimize=True)
        write_json(b_ui_tex / f"{name}.json", bedrock_nineslice_json(224, 48, 12))

    # Baked-text sprites intentionally omit 9-slice sidecars so Bedrock never slices glyphs!
    for name in (
        "btn_cta_bedrock", "btn_cta_bedrock_hover", "btn_cta_bedrock_pressed",
        "btn_cta_soon", "btn_cta_soon_hover", "btn_cta_soon_pressed",
        "btn_nav_pill", "btn_nav_pill_hover", "btn_nav_pill_pressed",
        "btn_nav_md", "btn_nav_md_hover", "btn_nav_md_pressed",
        "btn_nav_xs", "btn_nav_xs_hover", "btn_nav_xs_pressed",
        "btn_nav_sm", "btn_nav_sm_hover", "btn_nav_sm_pressed",
        "btn_close_x", "btn_close_x_hover", "btn_close_x_pressed",
        "welcome_hero", "hint_welcome",
        "btn_welcome_cta", "btn_welcome_cta_hover", "btn_welcome_cta_pressed",
        "btn_welcome_explore", "btn_welcome_explore_hover", "btn_welcome_explore_pressed",
        "chip_welcome_0", "chip_welcome_0_hover", "chip_welcome_0_pressed",
        "chip_welcome_1", "chip_welcome_1_hover", "chip_welcome_1_pressed",
        "chip_welcome_2", "chip_welcome_2_hover", "chip_welcome_2_pressed",
    ):
        sprites[name].save(b_ui_tex / f"{name}.png", optimize=True)

    for key in MODE_IDS:
        sprites[f"hero_{key}"].save(b_ui_tex / f"hero_{key}.png", optimize=True)
        sprites[f"card_{key}"].save(b_ui_tex / f"card_{key}.png", optimize=True)
        sprites[f"card_{key}_active"].save(b_ui_tex / f"card_{key}_active.png", optimize=True)
    for b_key, _hl, _cl, _sk, _tag in BADGE_SPECS:
        sprites[f"badge_hero_{b_key}"].save(b_ui_tex / f"badge_hero_{b_key}.png", optimize=True)
        sprites[f"badge_card_{b_key}"].save(b_ui_tex / f"badge_card_{b_key}.png", optimize=True)

    server_form = build_bedrock_server_form(cfg)
    write_json(bedrock_root / "ui" / "server_form.json", server_form)

    games_tag = str(cfg["bedrock"]["games-title-tag"])
    sub_tag = str(cfg["bedrock"]["sub-title-tag"])
    welcome_tag = str(cfg["bedrock"].get("welcome-title-tag", "§c§h§u§w"))
    MERGE_OUT.mkdir(parents=True, exist_ok=True)
    write_json(MERGE_OUT / "server_form_merge_snippet.json", {
        "_readme": (
            "Jika Anda menjalankan Geyser di Velocity dan sudah memiliki pack lain dengan ui/server_form.json "
            "(mis. CelestiaUI/Earth), JANGAN menimpa file tersebut. Gabungkan isi folder textures/ui/celestiahub/ "
            "lalu tambahkan factory, binding AND-chain pengaman long_form, dan semua kontrol celestiahub_* di bawah ini."
        ),
        "long_form_visibility_condition_to_and_chain": build_long_form_hide_expr(games_tag, sub_tag, welcome_tag),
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
