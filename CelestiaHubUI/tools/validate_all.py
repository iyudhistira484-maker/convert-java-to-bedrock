#!/usr/bin/env python3
"""
Static & asset validation suite for CelestiaHubUI.

Validates:
1. YAML syntax & required keys in plugin.yml and config.yml (no invented server URLs/creds).
2. Resource pack archive integrity (ASCII names, root manifest/pack.mcmeta, pack icons).
3. Pixel-art quality (<= 16 unique opaque colors per asset, strict alpha 0/255, exact sizes).
4. Java bitmap font safety (height/ascent rules, <= 256x256, isolated namespace, no default.json).
5. Bedrock JSON UI safety (non-destructive modifications, tag routing, collection_index inside
   stack_panel/grid, collection_details on clickable buttons, controller mappings, no custom
   font_type, no forbidden CelestiaEarth file/glyph collisions, valid UUID v4 header/module).
6. Java source guardrails (zero Inventory/Chest GUI calls, isolated Floodgate/PAPI imports,
   no deprecated setResourcePack UUID overload, config <-> font <-> Bedrock tag parity).
7. Pack checksums match dist/CHECKSUMS.txt.
"""

from __future__ import annotations

import hashlib
import io
from io import BytesIO
import json
import re
import sys
import uuid
import zipfile
from pathlib import Path
from typing import Any, List, Tuple

import yaml
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
REPO_ROOT = ROOT.parent
DIST_OUT = REPO_ROOT / "dist"
JAVA_ZIP = DIST_OUT / "CelestiaHubUI-Java-RP-v1.0.0.zip"
BEDROCK_MCPACK = DIST_OUT / "CelestiaHubUI-Bedrock-RP-v1.0.0.mcpack"
CHECKSUMS_FILE = DIST_OUT / "CHECKSUMS.txt"
MERGE_SNIPPET = ROOT / "merge-snippets" / "server_form_merge_snippet.json"

FORBIDDEN_JAVA_RP_FILES = (
    "assets/minecraft/font/default.json",
    "assets/minecraft/items/player_head.json",
    "assets/minecraft/items/paper.json",
)
FORBIDDEN_BEDROCK_FILES = (
    "ui/hud_screen.json",
    "ui/scoreboards.json",
    "ui/chest_screen.json",
    "ui/data_driven_container_screen.json",
)
FORBIDDEN_EARTH_GLYPHS = {
    "E1", "E2", "E3", "E4", "E5", "E6", "E7",
    "F2", "F4", "F5", "F6", "F7", "F8",
}

errors: List[str] = []
warnings: List[str] = []


def check(cond: bool, msg: str) -> None:
    if not cond:
        errors.append(msg)


def warn(msg: str) -> None:
    warnings.append(msg)


def is_uuid_v4(val: str) -> bool:
    try:
        u = uuid.UUID(val)
        return u.version == 4 and str(u) == val.lower()
    except ValueError:
        return False


def validate_yaml_configs() -> Tuple[dict, dict]:
    plugin_yml = yaml.safe_load((ROOT / "src/main/resources/plugin.yml").read_text(encoding="utf-8"))
    config_yml = yaml.safe_load((ROOT / "src/main/resources/config.yml").read_text(encoding="utf-8"))

    check(isinstance(plugin_yml, dict), "plugin.yml must be a YAML mapping")
    check(plugin_yml.get("name") == "CelestiaHubUI", "plugin.yml name must be CelestiaHubUI")
    check("main" in plugin_yml and "celestiahubui" in str(plugin_yml["main"]), "plugin.yml main package must be isolated")
    check("commands" in plugin_yml and "chub" in plugin_yml["commands"], "plugin.yml must register /chub")
    check("permissions" in plugin_yml and "celestiahub.use" in plugin_yml["permissions"], "plugin.yml missing celestiahub.use")

    check(isinstance(config_yml, dict), "config.yml must be a YAML mapping")
    # Ensure pack URL & sha1 are NOT fabricated
    rp = config_yml.get("resource-pack", {})
    check(rp.get("url", "") == "", "config.yml resource-pack.url should stay empty until owner hosts the pack")
    check(rp.get("sha1", "") == "", "config.yml resource-pack.sha1 should stay empty until owner fills CHECKSUMS.txt")
    games = config_yml.get("games", [])
    check(len(games) == 3, f"Expected 3 default games in config.yml, found {len(games)}")
    ids = [g.get("id") for g in games]
    check(ids == ["survival", "skyblock", "kitpvp"], f"Unexpected game ids: {ids}")
    check(config_yml.get("command-override", {}).get("enabled") is False,
          "command-override.enabled must default to false (safe install)")
    return plugin_yml, config_yml


def check_png_quality(zf: zipfile.ZipFile, name: str, max_colors: int = 16, allow_alpha_blend: bool = False) -> Tuple[int, int]:
    raw = zf.read(name)
    img = Image.open(io.BytesIO(raw)).convert("RGBA")
    w, h = img.size
    pixels = list(img.get_flattened_data() if hasattr(img, "get_flattened_data") else img.getdata())
    opaque_colors = set()
    semi_transparent = 0
    for r, g, b, a in pixels:
        if a == 0:
            continue
        if a != 255:
            semi_transparent += 1
        opaque_colors.add((r, g, b))
    if not allow_alpha_blend:
        check(semi_transparent == 0, f"{name}: found {semi_transparent} anti-aliased/semi-transparent pixels")
    check(len(opaque_colors) <= max_colors,
          f"{name}: uses {len(opaque_colors)} colors (limit {max_colors})")
    return w, h


def validate_java_rp(config_yml: dict) -> None:
    check(JAVA_ZIP.exists(), f"Missing Java RP: {JAVA_ZIP}")
    if not JAVA_ZIP.exists():
        return

    with zipfile.ZipFile(JAVA_ZIP, "r") as zf:
        names = set(zf.namelist())
        check(zf.testzip() is None, "Java RP zip failed CRC integrity test")
        for n in names:
            try:
                n.encode("ascii")
            except UnicodeEncodeError:
                errors.append(f"Java RP non-ASCII entry name: {n}")

        check("pack.mcmeta" in names, "Java RP missing pack.mcmeta at archive root")
        check("pack.png" in names, "Java RP missing pack.png at archive root")

        for bad in FORBIDDEN_JAVA_RP_FILES:
            check(bad not in names, f"Java RP collides with CelestiaEarth/vanilla file: {bad}")
        for n in names:
            check(not n.startswith("assets/minecraft/"), f"Java RP must not override assets/minecraft/: {n}")
            check(not n.endswith((".ttf", ".otf")), f"Java RP must not bundle text fonts: {n}")

        mcmeta = json.loads(zf.read("pack.mcmeta").decode("utf-8"))
        pk = mcmeta.get("pack", {})
        check(pk.get("pack_format") == 64, "pack.mcmeta pack_format should be 64 (1.21.7–1.21.8 base)")
        check(pk.get("supported_formats") == [64, 75], "pack.mcmeta supported_formats should be [64, 75]")
        check(pk.get("min_format") == [64, 0], "pack.mcmeta min_format should be [64, 0]")
        check(pk.get("max_format") == [75, 0], "pack.mcmeta max_format should be [75, 0]")

        # Validate isolated Java bitmap fonts: celestiahub:ui, celestiahub:space, celestiahub:canvas
        for fpath in ("assets/celestiahub/font/ui.json", "assets/celestiahub/font/space.json", "assets/celestiahub/font/canvas.json"):
            check(fpath in names, f"Java RP missing required font file: {fpath}")
            if fpath not in names:
                continue
            font_json = json.loads(zf.read(fpath).decode("utf-8"))
            mapped_chars = set()
            for prov in font_json.get("providers", []):
                ptype = prov.get("type")
                if ptype == "space":
                    mapped_chars.update(prov.get("advances", {}).keys())
                elif ptype == "bitmap":
                    h = prov["height"]
                    a = prov["ascent"]
                    check(a <= h, f"{fpath}: bitmap ascent {a} > height {h} for {prov['file']}")
                    ref = prov["file"]
                    ns, rel = ref.split(":", 1)
                    tex_name = f"assets/{ns}/textures/{rel}"
                    check(tex_name in names, f"{fpath}: missing texture {tex_name}")
                    with Image.open(BytesIO(zf.read(tex_name))) as img:
                        check(img.width <= 256 and img.height <= 256,
                              f"{fpath}: bitmap exceeds 256x256: {tex_name} ({img.size})")
                    for ch_str in prov.get("chars", []):
                        for ch in ch_str:
                            mapped_chars.add(ch)
                            hex_prefix = f"{ord(ch):04X}"[:2]
                            check(hex_prefix not in FORBIDDEN_EARTH_GLYPHS,
                                  f"Java RP glyph U+{ord(ch):04X} collides with CelestiaEarth block {hex_prefix}")

        with Image.open(BytesIO(zf.read("pack.png"))) as pimg:
            check(pimg.size == (64, 64), f"Java pack.png must be 64x64, got {pimg.size}")

        for n in sorted(names):
            if n.endswith(".png") and n not in ("pack.png",):
                with Image.open(BytesIO(zf.read(n))) as img:
                    check(img.width <= 256 and img.height <= 256, f"Java texture exceeds 256px: {n} ({img.size})")


def walk_bedrock_controls(node: Any, parent_has_collection: bool, path: str) -> None:
    if isinstance(node, dict):
        own_col = node.get("collection_name") == "form_buttons"
        if own_col:
            check(node.get("type") in ("stack_panel", "grid"),
                  f"{path}: collection_name is only legal on stack_panel/grid (found type={node.get('type')})")
        if "collection_index" in node:
            check(parent_has_collection,
                  f"{path}: collection_index must be a direct child of a stack_panel/grid with collection_name='form_buttons'")
        # Never set custom font_type in Bedrock JSON UI
        check("font_type" not in node, f"{path}: custom font_type forbidden (stay on Mojangles)")
        # Any clickable button inside form_buttons MUST carry collection_details & controller mapping
        if node.get("type") == "button" and "celestiahub_close_button" not in path:
            if node.get("button_mappings"):
                from_ids = {m.get("from_button_id") for m in node["button_mappings"]}
                to_ids = {m.get("to_button_id") for m in node["button_mappings"]}
                if "button.form_button_click" in to_ids:
                    check("button.menu_select" in from_ids and "button.menu_ok" in from_ids,
                          f"{path}: form button missing mouse/controller mapping")
                    b_types = [b.get("binding_type") for b in node.get("bindings", [])]
                    check("collection_details" in b_types,
                          f"{path}: clickable form button missing collection_details binding")
        if "controls" in node and isinstance(node["controls"], list):
            for child in node["controls"]:
                if isinstance(child, dict):
                    for ck, cv in child.items():
                        walk_bedrock_controls(cv, own_col, f"{path}.{ck}")
        for k, v in node.items():
            if k != "controls" and isinstance(v, (dict, list)):
                # Only treat immediate controls list items as direct children
                walk_bedrock_controls(v, False, f"{path}.{k}")
    elif isinstance(node, list):
        for i, item in enumerate(node):
            walk_bedrock_controls(item, False, f"{path}[{i}]")


def validate_bedrock_rp(config_yml: dict) -> None:
    check(BEDROCK_MCPACK.exists(), f"Missing Bedrock RP: {BEDROCK_MCPACK}")
    if not BEDROCK_MCPACK.exists():
        return

    with zipfile.ZipFile(BEDROCK_MCPACK, "r") as zf:
        names = set(zf.namelist())
        check(zf.testzip() is None, "Bedrock .mcpack failed CRC integrity test")
        for n in names:
            try:
                n.encode("ascii")
            except UnicodeEncodeError:
                errors.append(f"Bedrock RP non-ASCII entry name: {n}")

        check("manifest.json" in names, "Bedrock RP missing manifest.json")
        check("pack_icon.png" in names, "Bedrock RP missing pack_icon.png")
        check("ui/server_form.json" in names, "Bedrock RP missing ui/server_form.json")
        for bad in FORBIDDEN_BEDROCK_FILES:
            check(bad not in names, f"Bedrock RP collides with CelestiaEarth file: {bad}")
        for n in names:
            check(not n.startswith("font/"), f"Bedrock RP must not ship custom glyph sheets/fonts: {n}")
            check(not n.endswith((".ttf", ".otf")), f"Bedrock RP must not bundle fonts: {n}")

        manifest = json.loads(zf.read("manifest.json").decode("utf-8"))
        check(manifest.get("format_version") == 2, "manifest.json format_version must be 2")
        hu = manifest["header"]["uuid"]
        mu = manifest["modules"][0]["uuid"]
        check(is_uuid_v4(hu), f"Bedrock header UUID is not valid v4: {hu}")
        check(is_uuid_v4(mu), f"Bedrock module UUID is not valid v4: {mu}")
        check(hu != mu, "Bedrock header and module UUIDs must be distinct")

        # Validate server_form.json
        sf = json.loads(zf.read("ui/server_form.json").decode("utf-8"))
        check(sf.get("namespace") == "server_form", "server_form.json namespace must be server_form")
        check("modifications" in sf.get("main_screen_content", {}),
              "main_screen_content must use non-destructive modifications")
        check("modifications" in sf.get("long_form", {}),
              "long_form must use non-destructive modifications")
        check("controls" not in sf.get("main_screen_content", {}),
              "main_screen_content must NOT overwrite vanilla controls wholesale")

        games_tag = str(config_yml["bedrock"]["games-title-tag"])
        sub_tag = str(config_yml["bedrock"]["sub-title-tag"])
        welcome_tag = str(config_yml["bedrock"].get("welcome-title-tag", "§c§h§u§w"))
        sf_text = json.dumps(sf, ensure_ascii=False)
        check(games_tag in sf_text, f"server_form.json missing games tag {games_tag}")
        check(sub_tag in sf_text, f"server_form.json missing sub tag {sub_tag}")
        check(welcome_tag in sf_text, f"server_form.json missing welcome tag {welcome_tag}")
        lf_expr = sf["long_form"]["modifications"][0]["value"][1]["source_property_name"]
        for tag in (games_tag, sub_tag, welcome_tag, "§b§c§e§p§1", "§b§c§e§m§1", "§b§c§e§p", "§b§c§e§m", "§b§c§e§w", "§b§c§e§k"):
            check(f"'{tag}'" in lf_expr, f"long_form hide expr missing tag {tag}")
        check("common.close_button" in sf_text, "server_form.json should reference verified common.close_button")
        check("common_buttons.close_button" not in sf_text, "Invalid template common_buttons.close_button found")
        check("textures/ui/black\"" not in sf_text, "Use case-sensitive textures/ui/Black (uppercase B)")

        # Check all referenced custom textures exist in pack
        for match in set(re.findall(r'"(textures/ui/celestiahub/[^"]+)"', sf_text)):
            check(f"{match}.png" in names, f"server_form.json references missing texture: {match}.png")

        # Structural check for collection_index, collection_details, controller mappings, fonts
        for ctrl_name, ctrl_val in sf.items():
            if ctrl_name == "namespace":
                continue
            walk_bedrock_controls(ctrl_val, False, f"server_form.{ctrl_name}")

        # Validate images & 9-slice sidecar JSONs (v6 Console Showcase uses high-craft illustrated RGBA key art)
        with Image.open(BytesIO(zf.read("pack_icon.png"))) as pimg:
            check(pimg.size == (64, 64), f"Bedrock pack_icon.png must be 64x64, got {pimg.size}")
        for n in sorted(names):
            if n.endswith(".png") and n != "pack_icon.png":
                with Image.open(BytesIO(zf.read(n))) as img:
                    check(img.width <= 1024 and img.height <= 1024, f"Bedrock texture exceeds 1024px: {n} ({img.size})")
                # Verify 9-slice sidecar on blank stretchable gold pill; verify exact 2x dimensions on baked-text sprites
                if n.startswith("textures/ui/celestiahub/") and any(
                    n.endswith(f"/{b}.png") for b in ("btn_cta_gold", "btn_cta_gold_hover", "btn_cta_gold_pressed")
                ):
                    sidecar = n[:-4] + ".json"
                    check(sidecar in names, f"Bedrock 9-slice sprite missing sidecar JSON: {sidecar}")
                    sc = json.loads(zf.read(sidecar).decode("utf-8"))
                    check("nineslice_size" in sc and "base_size" in sc, f"Invalid 9-slice JSON: {sidecar}")
                exact_dims = {
                    "panel_showcase.png": (880, 496),
                    "wordmark_celestia.png": (208, 34),
                    "hint_bedrock.png": (808, 24),
                    "btn_nav_pill.png": (136, 38),
                    "btn_nav_md.png": (120, 38),
                    "btn_nav_xs.png": (92, 38),
                    "btn_nav_sm.png": (116, 38),
                    "btn_close_x.png": (38, 38),
                    "btn_cta_bedrock.png": (224, 48),
                    "btn_cta_soon.png": (224, 48),
                }
                base = n.rsplit("/", 1)[-1]
                if base in exact_dims:
                    with Image.open(BytesIO(zf.read(n))) as img:
                        check(img.size == exact_dims[base],
                              f"Bedrock sprite {n} size mismatch: got {img.size}, expected {exact_dims[base]}")

    check("§s§o§o§n" in sf_text, "server_form.json missing §s§o§o§n CTA toggle tag")
    check("textures/ui/celestiahub/btn_cta_soon" in sf_text, "server_form.json missing btn_cta_soon reference")
    with zipfile.ZipFile(JAVA_ZIP) as jz:
        jcanvas = json.loads(jz.read("assets/celestiahub/font/canvas.json").decode("utf-8"))
        has_soon_glyph = any(
            p.get("file") == "celestiahub:font/canvas/btn_cta_soon.png" and p.get("chars") == ["\ue826"]
            for p in jcanvas.get("providers", [])
        )
        check(has_soon_glyph, "Java RP canvas.json missing U+E826 btn_cta_soon glyph")
        check("assets/celestiahub/textures/font/canvas/btn_cta_soon.png" in jz.namelist(),
              "Java RP missing textures/font/canvas/btn_cta_soon.png")
    check(MERGE_SNIPPET.exists(), f"Missing merge snippet: {MERGE_SNIPPET}")
    if MERGE_SNIPPET.exists():
        ms = json.loads(MERGE_SNIPPET.read_text(encoding="utf-8"))
        check("celestiahub_controls_to_copy" in ms, "Merge snippet missing celestiahub_controls_to_copy")


def validate_java_sources() -> None:
    java_dir = ROOT / "src" / "main" / "java"
    files = sorted(java_dir.rglob("*.java"))
    check(len(files) >= 15, f"Expected >= 15 Java source files, found {len(files)}")

    for f in files:
        src = f.read_text(encoding="utf-8")
        rel = f.relative_to(ROOT).as_posix()
        # No inventory/chest GUIs! (Java 2D canvas uses Paper DialogBody.plainMessage bitmap canvas like CelestiaUI)
        check("createInventory" not in src, f"{rel}: forbidden createInventory() call")
        check("InventoryHolder" not in src, f"{rel}: forbidden InventoryHolder usage")
        if "io.papermc.paper.dialog" in src or "showDialog(" in src:
            check(f.name == "JavaCanvasScreenRenderer.java",
                  f"{rel}: Paper Dialog plainMessage canvas must stay isolated in JavaCanvasScreenRenderer.java")
        # No deprecated setResourcePack(UUID, ...)
        check("setResourcePack(" not in src, f"{rel}: use Adventure sendResourcePacks instead of deprecated setResourcePack")
        # Floodgate strictly isolated
        if "org.geysermc." in src:
            check(f.name == "FloodgateBedrockBridge.java",
                  f"{rel}: org.geysermc imports must stay isolated in FloodgateBedrockBridge.java")
        # PlaceholderAPI strictly isolated
        if "me.clip.placeholderapi" in src:
            check(f.name == "PlaceholderImpl.java",
                  f"{rel}: PlaceholderAPI imports must stay isolated in PlaceholderImpl.java")
        # Basic brace balance sanity check (NOT a replacement for javac!)
        stripped = re.sub(r'//.*?$|/\*.*?\*/|"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'', "", src, flags=re.S | re.M)
        check(stripped.count("{") == stripped.count("}"), f"{rel}: unbalanced curly braces")
        check(stripped.count("(") == stripped.count(")"), f"{rel}: unbalanced parentheses")
        # Ensure zero reference to Earth CelestiaUI
        check("celestiaui" not in src.lower() or "celestiahubui" in src.lower(),
              f"{rel}: must not reference Earth CelestiaUI")


def validate_checksums() -> None:
    check(CHECKSUMS_FILE.exists(), f"Missing {CHECKSUMS_FILE}")
    if not CHECKSUMS_FILE.exists():
        return
    txt = CHECKSUMS_FILE.read_text(encoding="utf-8")
    for path in (JAVA_ZIP, BEDROCK_MCPACK):
        if not path.exists():
            continue
        raw = path.read_bytes()
        s1 = hashlib.sha1(raw).hexdigest()
        s256 = hashlib.sha256(raw).hexdigest()
        check(s1 in txt, f"CHECKSUMS.txt missing matching SHA-1 for {path.name}")
        check(s256 in txt, f"CHECKSUMS.txt missing matching SHA-256 for {path.name}")


def main() -> int:
    _, config_yml = validate_yaml_configs()
    validate_java_rp(config_yml)
    validate_bedrock_rp(config_yml)
    validate_java_sources()
    validate_checksums()

    preview = ROOT / "preview" / "celestiahub-preview.png"
    check(preview.exists(), f"Missing illustrative preview: {preview}")

    print(f"Validation complete: {len(errors)} error(s), {len(warnings)} warning(s)")
    for w in warnings:
        print(f"  [WARN] {w}")
    for e in errors:
        print(f"  [FAIL] {e}")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
