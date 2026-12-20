#!/usr/bin/env python3
"""Strict asset & resource-pack validator for CelestiaAnarchyUI."""

from __future__ import annotations

import json
import sys
import zipfile
from pathlib import Path

import yaml
from PIL import Image
import io

ROOT = Path(__file__).resolve().parent.parent
REPO_ROOT = ROOT.parent
JAVA_ZIP = REPO_ROOT / "deliverables" / "CelestiaAnarchyUI-Java-RP-v1.0.0.zip"
BEDROCK_MCPACK = REPO_ROOT / "deliverables" / "CelestiaNation-Hub-ALL-v17-ANARCHY-UI-Bedrock-RP.mcpack"
PLUGIN_YML = ROOT / "src" / "main" / "resources" / "plugin.yml"
CONFIG_YML = ROOT / "src" / "main" / "resources" / "config.yml"


def main() -> int:
    errors: list[str] = []

    # 1. Validate YAML resources
    for ypath in (PLUGIN_YML, CONFIG_YML):
        if ypath.exists():
            try:
                yaml.safe_load(ypath.read_text(encoding="utf-8"))
            except Exception as exc:
                errors.append(f"Invalid YAML {ypath}: {exc}")
        else:
            errors.append(f"Missing {ypath}")

    # 2. Validate Java RP (JSON, codepoint isolation, PNG sizes, SULTAN-FINAL ranks intact)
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

            rank_pngs = [n for n in names if n.startswith("assets/minecraft/textures/celestiaanarchy/ranks/rank_")]
            if len(rank_pngs) != 12:
                errors.append(f"Expected 12 SULTAN-FINAL rank PNGs, got {len(rank_pngs)}")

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

    # 3. Validate merged Bedrock v17 RP (manifest, server_form.json JSON + tags + textures)
    if not BEDROCK_MCPACK.exists():
        errors.append(f"Missing Bedrock RP: {BEDROCK_MCPACK}")
    else:
        with zipfile.ZipFile(BEDROCK_MCPACK) as z:
            names = set(z.namelist())
            man = json.loads(z.read("manifest.json").decode("utf-8"))
            if man["header"]["version"] != [1, 0, 21]:
                errors.append(f"Unexpected Bedrock version: {man['header']['version']}")
            sf = json.loads(z.read("ui/server_form.json").decode("utf-8"))
            lf_expr = sf["long_form"]["modifications"][0]["value"][1]["source_property_name"]
            for req_tag in ("§c§a§u§m", "§c§a§u§i", "§c§h§u§b", "§c§h§u§i", "§c§h§u§w", "§b§c§e§m"):
                if req_tag not in lf_expr:
                    errors.append(f"long_form AND-chain missing tag {req_tag}")
            for req_ctrl in ("celestiaanarchy_menu_screen", "celestiaanarchy_info_screen",
                             "celestiahub_games_screen", "celestiahub_welcome_screen"):
                if req_ctrl not in sf:
                    errors.append(f"server_form.json missing control {req_ctrl}")
            router_txt = json.dumps(sf["celestiahub_long_form_router"])
            for r in ("anarchy_menu_screen", "anarchy_info_screen"):
                if r not in router_txt:
                    errors.append(f"Router missing {r}")
            # Verify all celestiaanarchy texture refs exist
            for ref in ("panel_bg", "wordmark", "btn_hub", "btn_hub_hover", "btn_close", "btn_close_hover",
                        "hint_bedrock", "card_auction", "card_auction_hover", "card_orders", "card_orders_hover",
                        "card_bounty", "card_bounty_hover", "card_duels", "card_duels_hover",
                        "card_shards", "card_shards_hover", "card_rtp", "card_rtp_hover",
                        "pill_spawn", "pill_spawn_hover", "pill_team", "pill_team_hover",
                        "pill_stats", "pill_stats_hover", "pill_rules", "pill_rules_hover"):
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
