#!/usr/bin/env python3
"""Strict asset & resource-pack validator for CelestiaAnarchyUI v1.3.0."""

from __future__ import annotations

import io
import json
import zipfile
from pathlib import Path

import yaml
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
REPO_ROOT = ROOT.parent
JAVA_ZIP = REPO_ROOT / "deliverables" / "CelestiaAnarchyUI-Java-RP-v1.9.3.zip"
BEDROCK_MCPACK = REPO_ROOT / "deliverables" / "CelestiaNation-Hub-ALL-v34-ANARCHY-UI-Bedrock-RP.mcpack"
PLUGIN_YML = ROOT / "src" / "main" / "resources" / "plugin.yml"
CONFIG_YML = ROOT / "src" / "main" / "resources" / "config.yml"


def main() -> int:
    errors: list[str] = []

    for ypath in (PLUGIN_YML, CONFIG_YML):
        if ypath.exists():
            try:
                yaml.safe_load(ypath.read_text(encoding="utf-8"))
            except Exception as exc:
                errors.append(f"Invalid YAML {ypath}: {exc}")
        else:
            errors.append(f"Missing {ypath}")

    if not JAVA_ZIP.exists():
        errors.append(f"Missing Java RP: {JAVA_ZIP}")
    else:
        with zipfile.ZipFile(JAVA_ZIP) as z:
            names = set(z.namelist())
            for req in (
                "pack.mcmeta",
                "assets/minecraft/font/default.json",
                "assets/minecraft/textures/celestiaanarchy/logo.png",
                "assets/celestiaanarchy/font/canvas.json",
                "assets/celestiaanarchy/font/space.json",
            ):
                if req not in names:
                    errors.append(f"Java RP missing {req}")

            mcmeta = json.loads(z.read("pack.mcmeta").decode("utf-8")).get("pack", {})
            if (mcmeta.get("pack_format") != 34
                    or mcmeta.get("supported_formats") != [34, 104]
                    or mcmeta.get("min_format") != [34, 0]
                    or mcmeta.get("max_format") != 104):
                errors.append(f"Java RP pack.mcmeta not configured for 1.21-26.4.1: {mcmeta}")

            rank_pngs = [n for n in names if n.startswith("assets/minecraft/textures/celestiaanarchy/ranks/rank_")]
            if len(rank_pngs) != 12:
                errors.append(f"Expected 12 SULTAN-FINAL rank PNGs, got {len(rank_pngs)}")
            for gname in ("head_r3_6", "head_r7_8", "head_r0_1", "head_r2_5", "head_r6_8",
                          "head_r0_0", "head_r1_4", "head_r5_8", "head_r0_3", "head_r4_7"):
                hp = f"assets/celestiaanarchy/textures/font/canvas/{gname}.png"
                if hp not in names:
                    errors.append(f"Java RP missing enlarged head glyph {hp}")

            seen: dict[int, str] = {}
            for font_file in ("assets/minecraft/font/default.json",
                              "assets/celestiaanarchy/font/canvas.json",
                              "assets/celestiaanarchy/font/space.json"):
                if font_file not in names:
                    continue
                data = json.loads(z.read(font_file).decode("utf-8"))
                for p in data.get("providers", []):
                    ptype = p.get("type")
                    if ptype == "bitmap":
                        if p["ascent"] > p["height"]:
                            errors.append(f"{font_file}: ascent {p['ascent']} > height {p['height']} on {p['file']}")
                        ns, rel = p["file"].split(":", 1)
                        tex_path = f"assets/{ns}/textures/{rel}"
                        if tex_path not in names:
                            errors.append(f"Java RP missing texture {tex_path}")
                        else:
                            im = Image.open(io.BytesIO(z.read(tex_path)))
                            if im.width > 256 or im.height > 256:
                                errors.append(f"{tex_path}: {im.size} exceeds 256x256")
                        for row in p.get("chars", []):
                            for ch in row:
                                cp = ord(ch)
                                if cp == 0:
                                    continue
                                if 0xE800 <= cp <= 0xE9FF:
                                    errors.append(f"Codepoint U+{cp:04X} collides with CelestiaHubUI range!")
                                if cp in seen:
                                    errors.append(f"Duplicate codepoint U+{cp:04X}: {seen[cp]} vs {font_file}")
                                seen[cp] = font_file
                    elif ptype == "space":
                        for ch in p.get("advances", {}):
                            cp = ord(ch)
                            if 0xE800 <= cp <= 0xE9FF:
                                errors.append(f"Space codepoint U+{cp:04X} collides with CelestiaHubUI range!")
                            if cp in seen:
                                errors.append(f"Duplicate space U+{cp:04X}: {seen[cp]} vs {font_file}")
                            seen[cp] = font_file

    if not BEDROCK_MCPACK.exists():
        errors.append(f"Missing Bedrock RP: {BEDROCK_MCPACK}")
    else:
        with zipfile.ZipFile(BEDROCK_MCPACK) as z:
            names = set(z.namelist())
            man = json.loads(z.read("manifest.json").decode("utf-8"))
            if man["header"]["version"] != [1, 0, 38]:
                errors.append(f"Unexpected Bedrock version: {man['header']['version']}")
            # Verify v32 nineslice_size=0 on all Anarchy full-panel / fixed-size artwork
            for jname in ("panel_bg.json", "sub_bg.json", "stat_box.json", "hub_box.json", "team_box.json"):
                jp = f"textures/ui/celestiaanarchy/{jname}"
                if jp in names:
                    jd = json.loads(z.read(jp).decode("utf-8"))
                    if jd.get("nineslice_size", 0) != 0:
                        errors.append(f"{jp} must have nineslice_size=0 (got {jd.get('nineslice_size')})")
            sf = json.loads(z.read("ui/server_form.json").decode("utf-8"))
            # Verify v32 Bedrock fixes: proven v16 modifications/insert_back pattern on main_screen_content,
            # long_form & long_form_panel (NO bare override colliding with @common_dialogs.main_panel_no_buttons!),
            # binding_type=global on #title_text, root dim_bg>=30 & *_frame>=31, NO static visible/enabled=false,
            # and collection_details binding on every Anarchy form button.
            msc_txt = json.dumps(sf.get("main_screen_content", {}))
            if "modifications" not in sf.get("main_screen_content", {}) or "celestiahub_server_form_factory" not in msc_txt:
                errors.append("main_screen_content must use proven v16 modifications/insert_back celestiahub_server_form_factory!")
            for lf_key in ("long_form", "long_form_panel"):
                lf = sf.get(lf_key, {})
                if "modifications" not in lf or "controls" in lf or "type" in lf:
                    errors.append(f"{lf_key} must use proven v16 modifications/insert_back bindings (never bare override!)")
                else:
                    lf_vals = lf["modifications"][0]["value"]
                    if lf_vals[0].get("binding_type") != "global":
                        errors.append(f"{lf_key} #title_text binding should set binding_type=global")
                    lf_expr = lf_vals[1].get("source_property_name", "")
                    for req_tag in ("§c§a§u§m", "§c§a§u§u", "§c§a§u§p", "§c§a§u§s", "§c§a§u§t", "§c§a§u§h", "§c§a§u§w", "§c§a§u§i",
                                    "§c§h§u§b", "§c§h§u§i", "§c§h§u§w"):
                        if req_tag not in lf_expr:
                            errors.append(f"{lf_key} hide expression missing tag {req_tag}")
            # Verify every Anarchy form button carries collection_details binding for reliable clicks
            def _check_btns(node: object, path: str) -> None:
                if isinstance(node, dict):
                    if node.get("type") == "button" and "collection_index" in node:
                        has_cd = any(
                            b.get("binding_type") == "collection_details" and b.get("binding_collection_name") == "form_buttons"
                            for b in node.get("bindings", [])
                        )
                        if not has_cd:
                            errors.append(f"Button missing collection_details binding: {path}")
                    for k, v in node.items():
                        _check_btns(v, f"{path}/{k}")
                elif isinstance(node, list):
                    for i, item in enumerate(node):
                        _check_btns(item, f"{path}[{i}]")
            for k, v in sf.items():
                if (k.startswith("celestiaanarchy_") or k.startswith("celestiahub_")) and k.endswith("_screen"):
                    if k.startswith("celestiaanarchy_"):
                        _check_btns(v, k)
                    if v.get("visible") is False or v.get("enabled") is False:
                        errors.append(f"{k} must NOT set static visible=false or enabled=false!")
                    if not any(b.get("target_property_name") == "#visible" for b in v.get("bindings", [])):
                        errors.append(f"{k} missing #visible binding!")
                    if any("binding_condition" in b for b in v.get("bindings", [])):
                        errors.append(f"{k} should use clean v16 bindings (no binding_condition override!)")
                    for cw in v.get("controls", []):
                        for cn, cv in cw.items():
                            if cn == "dim_bg" and cv.get("layer", 0) < 30:
                                errors.append(f"{k}/{cn} layer {cv.get('layer')} < 30 (vanilla scrollbar leak risk!)")
                            if cn.endswith("_frame") and cv.get("layer", 0) < 31:
                                errors.append(f"{k}/{cn} layer {cv.get('layer')} < 31 (vanilla scrollbar leak risk!)")
            if "btn_info" not in json.dumps(sf["celestiaanarchy_menu_screen"]):
                errors.append("celestiaanarchy_menu_screen missing header btn_info (index 11)!")
            if "info_strip" not in json.dumps(sf["celestiaanarchy_info_screen"]):
                errors.append("celestiaanarchy_info_screen not using baked info_strip!")
            prof_txt = json.dumps(sf["celestiaanarchy_prof_screen"])
            for tok in ("portrait_stats_slot", "portrait_stats_label", "#form_button_text", '"collection_index": 5'):
                if tok not in prof_txt:
                    errors.append(f"celestiaanarchy_prof_screen missing {tok} for Opsi B left-card live stats!")
            if "hub_banner" not in json.dumps(sf["celestiaanarchy_hub_screen"]):
                errors.append("celestiaanarchy_hub_screen not using baked hub_banner!")
            if "team_strip" not in json.dumps(sf["celestiaanarchy_team_screen"]):
                errors.append("celestiaanarchy_team_screen not using baked team_strip!")
            for req_ctrl in ("celestiaanarchy_menu_screen", "celestiaanarchy_util_screen",
                             "celestiaanarchy_prof_screen", "celestiaanarchy_spawn_screen",
                             "celestiaanarchy_team_screen", "celestiaanarchy_hub_screen",
                             "celestiaanarchy_warps_screen", "celestiaanarchy_info_screen",
                             "celestiahub_games_screen", "celestiahub_welcome_screen"):
                if req_ctrl not in sf:
                    errors.append(f"server_form.json missing control {req_ctrl}")
            router_txt = json.dumps(sf["celestiahub_long_form_router"])
            for r in ("anarchy_menu_screen", "anarchy_util_screen", "anarchy_prof_screen",
                      "anarchy_spawn_screen", "anarchy_team_screen", "anarchy_hub_screen",
                      "anarchy_warps_screen", "anarchy_info_screen"):
                if r not in router_txt:
                    errors.append(f"Router missing {r}")
            for ref in ("panel_bg", "sub_bg", "portrait_box", "stat_box", "hub_banner", "team_strip", "info_strip", "crest",
                        "right_title", "util_title", "prof_title", "spawn_title", "warps_title", "info_title", "team_title", "hub_title",
                        "btn_info", "btn_info_hover",
                        "btn_close", "btn_close_hover", "btn_back", "btn_back_hover",
                        "rail_spawn", "rail_team", "rail_profil", "rail_util", "rail_hub",
                        "card_auction", "card_orders", "card_bounty", "card_duels", "card_shards", "card_rtp",
                        "util_shop", "util_sell", "util_crates", "util_home", "util_warp", "util_ec", "util_lb", "util_settings",
                        "prof_settings", "prof_stats", "prof_lb", "prof_team",
                        "spawn_tp", "spawn_afk", "spawn_warps", "spawn_rtp",
                        "warp_spawn", "warp_crates", "warp_shop", "warp_afk", "warp_billford", "warp_rtpzone", "warp_nether", "warp_end", "warp_overworld",
                        "info_nv", "info_discord", "info_media", "info_rules", "info_worth", "info_billford",
                        "team_gui", "team_home", "team_sethome", "team_chat",
                        "hub_confirm", "hub_cancel"):
                tpath = f"textures/ui/celestiaanarchy/{ref}.png"
                if tpath not in names:
                    errors.append(f"Bedrock RP missing {tpath}")

    if errors:
        for e in errors:
            print("ERROR:", e)
        return 1
    print("CelestiaAnarchyUI validate_all: 0 error(s), 0 warning(s)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
