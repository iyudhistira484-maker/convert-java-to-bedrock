#!/usr/bin/env python3
"""
Weapons Legends - Java (ItemsAdder / ModelEngine / MMOItems) resource pack
=> Minecraft Bedrock Edition add-on converter.

What it does
------------
1. Reads every custom-model-data item of the Java pack (base item + command
   value -> 3D Blockbench model or flat texture).
2. Rasterises each 3D Java model with its real textures to produce the
   inventory icon exactly like Java shows it in the GUI.
3. Re-emits the models as Bedrock geometry (per-face UV, own texture atlas),
   wires them up as attachables + render controller + hold animations so the
   weapons are 3D in hand on Bedrock.
4. Copies/renames every texture + sound, generates item_texture.json,
   terrain_texture.json, sound_definitions.json, texts/en_US.lang.
5. Emits a behaviour pack with one custom item per converted weapon so the
   items can be obtained with /give.
6. Zips a .mcpack (resource), a .mcpack (behaviour) and a combined .mcaddon.

Usage:
    python convert.py --src /path/to/unpacked/java_pack \
                      --data /path/to/plugin_archive_root \
                      --out  /path/to/output_dir
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import sys
import zipfile
from collections import OrderedDict

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from wl_core import JavaPack, read_json          # noqa: E402
from wl_render import build_faces, euler_xyz, render_model  # noqa: E402
from pngtool import load_png                      # noqa: E402
import wl_geometry                                # noqa: E402

RP_UUID = "5d0b7c62-1f2a-4d47-9a8e-6a1c0f3f4a01"
BP_UUID = "8a94f0d4-3d21-4a63-b0c3-6b7f1e2a9c02"
RP_MODULE_UUID = "c1f0e5a2-6b4d-4a77-8f0e-2d3c4b5a6f03"
BP_MODULE_UUID = "d2a1f6b3-7c5e-4b88-9a1f-3e4d5c6b7a04"

NS = "wl"


# --------------------------------------------------------------------------- utils

def slugify(text):
    text = text.lower()
    text = re.sub(r"[^a-z0-9_./:-]+", "_", text)
    text = re.sub(r"_+", "_", text).strip("_")
    return text


def pretty_name(slug):
    return " ".join(w.capitalize() for w in re.split(r"[_\-.]+", slug) if w)


def strip_minecraft_colors(text):
    text = re.sub(r"<[^>]+>", "", text or "")
    text = text.replace("&", "\u00a7")
    text = re.sub(r"\u00a7[0-9a-fk-orx]", "", text)
    return text.strip()


def clean_ident(slug):
    s = slug.lower()
    s = re.sub(r"[^a-z0-9_]+", "_", s)
    s = re.sub(r"_+", "_", s).strip("_")
    if not s or s[0].isdigit():
        s = "i" + s
    return s


# --------------------------------------------------------------------------- catalog

class Item:
    __slots__ = ("slug", "model", "base_item", "cmd", "mmo", "name", "slug3d", "tex")

    def __init__(self, slug, model, base_item, cmd, mmo):
        self.slug = slug
        self.model = model
        self.base_item = base_item
        self.cmd = cmd
        self.mmo = mmo
        self.name = None
        self.tex = None


def load_mmoitems(data_root):
    """(material_lower, cmd_int) -> mmoitem dict {id, type, name, damage, durability...}"""
    table = {}
    if not data_root:
        return table
    item_dir = os.path.join(data_root, "MMOItems", "item")
    if not os.path.isdir(item_dir):
        return table
    try:
        import yaml
    except Exception:
        return table
    for f in sorted(os.listdir(item_dir)):
        if not f.endswith((".yml", ".yaml")):
            continue
        try:
            doc = yaml.safe_load(open(os.path.join(item_dir, f), encoding="utf-8")) or {}
        except Exception:
            continue
        itype = f.rsplit(".", 1)[0].upper()
        for iid, definition in doc.items():
            base = (definition or {}).get("base") or {}
            mat = base.get("material")
            cmd = base.get("custom-model-data")
            if not mat or cmd is None:
                continue
            try:
                cmd_i = int(float(cmd))
            except Exception:
                continue
            key = (str(mat).lower(), cmd_i)
            table[key] = {
                "id": iid,
                "type": itype,
                "name": strip_minecraft_colors(base.get("name") or ""),
                "attack": base.get("attack-damage"),
                "durability": base.get("max-durability"),
                "unbreakable": bool(base.get("unbreakable")),
                "rarity": base.get("tier") or base.get("rarity"),
                "lore": base.get("lore") or [],
            }
    return table


def build_catalog(pack: JavaPack, mmo_table):
    items = []
    seen = set()
    base_dir = os.path.join(pack.root, "assets", "minecraft", "models", "item")
    overlays = [d for d in _overlay_asset_dirs(pack) if d != os.path.join(pack.root, "assets")]
    base_files = sorted(os.listdir(base_dir)) if os.path.isdir(base_dir) else []
    # overlays can also add overrides
    all_files = []
    for d in overlays + [os.path.join(pack.root, "assets")]:
        dd = os.path.join(d, "minecraft", "models", "item")
        if os.path.isdir(dd):
            for f in sorted(os.listdir(dd)):
                all_files.append(os.path.join(dd, f))
    if not all_files:
        all_files = [os.path.join(base_dir, f) for f in base_files]

    for path in all_files:
        if not path.endswith(".json"):
            continue
        base_item = os.path.basename(path)[:-5]
        doc = read_json(path) or {}
        for ov in doc.get("overrides") or []:
            cmd = (ov.get("predicate") or {}).get("custom_model_data")
            model = ov.get("model")
            if cmd is None or not model:
                continue
            key = (base_item, int(float(cmd)))
            if key in seen:
                continue
            seen.add(key)
            if pack.model(model) is None:
                continue
            mmo = mmo_table.get((base_item, int(float(cmd))))
            items.append(Item(_slug_for(model), model, base_item, int(float(cmd)), mmo))

    # unique slugs (a model can be shared by several custom-model-data values)
    used = set()
    for it in items:
        base = it.slug
        slug = base
        n = 2
        while slug in used:
            slug = f"{base}_{n}"
            n += 1
        used.add(slug)
        it.slug = slug
    # display names
    for it in items:
        it.name = (it.mmo or {}).get("name") or pretty_name(it.slug)
    return items


def _overlay_asset_dirs(pack):
    return [os.path.join(pack.root, "assets")]


def _slug_for(model):
    ns, _, path = model.partition(":") if ":" in model else ("minecraft", "", model)
    parts = [p for p in re.split(r"[/]", path) if p]
    leaf = parts[-1] if parts else path
    for suffix in ("_model", "_texture", "_item"):
        if leaf.endswith(suffix) and len(leaf) > len(suffix) + 1:
            leaf = leaf[: -len(suffix)]
    ns_clean = clean_ident(ns)
    leaf_clean = clean_ident(leaf)
    if ns_clean in leaf_clean:
        slug = leaf_clean
    else:
        slug = f"{ns_clean}_{leaf_clean}"
    return slug


# --------------------------------------------------------------------------- pack writer

class PackWriter:
    def __init__(self, root):
        self.root = root
        self.files = 0
        self.bytes = 0

    def path(self, *parts):
        p = os.path.join(self.root, *parts)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        return p

    def json(self, rel, obj, indent=None):
        p = self.path(rel)
        with open(p, "w", encoding="utf-8") as f:
            if indent:
                json.dump(obj, f, indent=indent, ensure_ascii=False)
            else:
                json.dump(obj, f, separators=(",", ":"), ensure_ascii=False)
        self.files += 1

    def binary(self, rel, data):
        p = self.path(rel)
        with open(p, "wb") as f:
            f.write(data)
        self.files += 1
        self.bytes += len(data)

    def copy(self, rel, src):
        p = self.path(rel)
        shutil.copyfile(src, p)
        self.files += 1
        self.bytes += os.path.getsize(src)

    def text(self, rel, text):
        p = self.path(rel)
        with open(p, "w", encoding="utf-8") as f:
            f.write(text)
        self.files += 1


def manifest(writer, name, description, header_uuid, module_uuid, mtype, deps=None):
    doc = {
        "format_version": 2,
        "header": {
            "name": name,
            "description": description,
            "uuid": header_uuid,
            "version": [1, 0, 0],
            "min_engine_version": [1, 21, 0],
        },
        "modules": [
            {"type": mtype, "uuid": module_uuid, "version": [1, 0, 0]}
        ],
    }
    if deps:
        doc["dependencies"] = deps
    writer.json("manifest.json", doc, indent=2)


# --------------------------------------------------------------------------- main

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", required=True, help="unpacked Java resource pack")
    ap.add_argument("--data", default="", help="plugin archive root (MMOItems/MythicMobs/ModelEngine)")
    ap.add_argument("--out", required=True, help="output directory")
    ap.add_argument("--icon-size", type=int, default=64)
    ap.add_argument("--mode", choices=("bedrock", "geyser", "both"), default="bedrock",
                    help="bedrock = .mcaddon client-side; geyser = resource pack + custom_mappings "
                         "untuk server Geyser; both = dua-duanya")
    ap.add_argument("--keep-source-textures", action="store_true",
                    help="ikutkan semua tekstur Java mentah (textures/java/..) di pack Geyser")
    ap.add_argument("--keep-sounds", action="store_true",
                    help="ikutkan suara di pack Geyser")
    args = ap.parse_args()
    want_bp = args.mode in ("bedrock", "both")
    want_geyser = args.mode in ("geyser", "both")

    work = args.out
    rp_dir = os.path.join(work, "WeaponsLegends_RP")
    bp_dir = os.path.join(work, "WeaponsLegends_BP")
    for d in (rp_dir, bp_dir):
        if os.path.isdir(d):
            shutil.rmtree(d)
    rp = PackWriter(rp_dir)
    bp = PackWriter(bp_dir)

    print("[1/7] indexing java pack ...")
    pack = JavaPack(args.src)
    mmo_table = load_mmoitems(args.data)
    print(f"      models={len(pack.model_files)} textures={len(pack.texture_files)} "
          f"ia_atlas={len(pack.ia_atlas)} sounds={len(pack.sound_files)} mmoitems={len(mmo_table)}")

    print("[2/7] building item catalog ...")
    items = build_catalog(pack, mmo_table)
    print(f"      {len(items)} custom items")

    # ---------------- resource pack scaffolding
    manifest(rp, "Weapons Legends (Bedrock)", "Java -> Bedrock conversion of the Weapons Legends pack",
             RP_UUID, RP_MODULE_UUID, "resources")
    pack_png = os.path.join(pack.root, "pack.png")
    if os.path.isfile(pack_png):
        try:
            load_png(pack_png).save(os.path.join(rp_dir, "pack_icon.png"))
        except Exception:
            pass
    rp.json("textures/item_texture.json", {"resource_pack_name": "weapons_legends",
                                           "texture_name": "atlas.items", "texture_data": {}})
    item_tex = {}
    lang = {}
    bp_items = {}
    geo_docs = {}
    attachables = {}
    anims = {}
    report = {"items": [], "no_icon": [], "flat": 0, "3d": 0}
    display_ref = {}

    print("[3/7] converting items (icons + geometry) ...")
    total = len(items)
    for idx, it in enumerate(items, 1):
        if idx % 200 == 0 or idx == total:
            print(f"      {idx}/{total} ({it.slug})")
        elements, tex_size = pack.elements(it.model)
        textures, display, _ = pack.chain(it.model)
        icon = None
        if elements:
            report["3d"] += 1
            try:
                icon = render_model(pack, it.model, size=args.icon_size)
            except Exception as exc:
                icon = None
                report["no_icon"].append({"slug": it.slug, "model": it.model, "error": str(exc)[:120]})
            if icon is not None:
                rp.binary(f"textures/items/{it.slug}.png", _png_bytes(icon))
            try:
                geo, atlas = wl_geometry.convert_model(pack, it.model, it.slug)
                if geo:
                    geo_docs[it.slug] = geo
                    if atlas is not None:
                        rp.binary(f"textures/items3d/{it.slug}.png", _png_bytes(atlas))
                    attachables[it.slug] = wl_geometry.attachable_doc(it.slug, bool(atlas))
                    anims[it.slug] = wl_geometry.animation_doc(it.slug, display)
            except Exception as exc:
                report["no_icon"].append({"slug": it.slug, "model": it.model, "error": "geo:" + str(exc)[:120]})
        else:
            report["flat"] += 1
            tex_path = pack.texture_path(textures.get("layer0") or textures.get("layer1") or "", textures)
            if tex_path:
                try:
                    icon = load_png(tex_path)
                    if icon.width > 128:
                        icon = icon.resize((128, 128), Image.NEAREST)
                    rp.binary(f"textures/items/{it.slug}.png", _png_bytes(icon))
                except Exception:
                    icon = None
            if icon is None:
                report["no_icon"].append({"slug": it.slug, "model": it.model, "error": "flat texture missing"})
        if icon is not None:
            item_tex[it.slug] = {"textures": f"textures/items/{it.slug}"}
        lang[f"item.{NS}.{it.slug}.name"] = it.name
        if icon is not None:
            bp_items[it.slug] = _bp_item(it)
            display_ref[it.slug] = {k: display.get(k) for k in
                                    ("gui", "firstperson_righthand", "thirdperson_righthand")}
        report["items"].append({"slug": it.slug, "name": it.name, "model": it.model,
                                "base": it.base_item, "cmd": it.cmd,
                                "mmo": (it.mmo or {}).get("id"), "3d": bool(elements)})

    print(f"      3D={report['3d']} flat={report['flat']} icons={len(item_tex)} "
          f"geometry={len(geo_docs)} problems={len(report['no_icon'])}")

    report["with_icon"] = sorted(bp_items)
    os.makedirs(os.path.join(rp_dir, "docs"), exist_ok=True)
    with open(os.path.join(rp_dir, "docs", "java_display_transforms.json"), "w", encoding="utf-8") as f:
        json.dump(display_ref, f, indent=1)
    with open(os.path.join(work, "daftar_item.csv"), "w", encoding="utf-8") as f:
        f.write("id_bedrock,nama,base_java,cmd,model_java,mmoitems,3d\n")
        for row in report["items"]:
            f.write("{},{},{},{},{},{},{}\n".format(
                row["slug"], row["name"].replace(",", " "), row["base"], row["cmd"],
                row["model"], row["mmo"] or "", "ya" if row["3d"] else "tidak"))

    _write_extras(work, rp_dir, report)

    # ---------------- geometry / attachables / render controller
    print("[4/7] writing geometry + attachables ...")
    for slug, doc in geo_docs.items():
        rp.json(f"models/entity/{slug}.geo.json", doc)
    for slug, doc in attachables.items():
        rp.json(f"attachables/{slug}.json", doc)
    for slug, doc in anims.items():
        rp.json(f"animations/{slug}.animation.json", doc)
    rp.json("render_controllers/weapons.render_controllers.json", wl_geometry.RENDER_CONTROLLERS)
    rp.json("textures/item_texture.json", {"resource_pack_name": "weapons_legends",
                                           "texture_name": "atlas.items",
                                           "texture_data": item_tex})

    # ---------------- textures (all of them, namespaced) -------------------
    print("[5/7] copying textures / sounds ...")
    copy_src_tex = args.keep_source_textures or args.mode == "bedrock"
    copy_sounds = args.keep_sounds or args.mode != "geyser"
    copied = 0
    for key, src in (pack.texture_files.items() if copy_src_tex else []):
        ns, _, rel = key.partition(":")
        rel = rel.replace("/", os.sep)
        dst = os.path.join(rp_dir, "textures", "java", ns, rel + ".png")
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        try:
            shutil.copyfile(src, dst)
            copied += 1
        except Exception:
            pass
    print(f"      {copied} textures copied")
    snd = wl_sounds(pack, rp) if copy_sounds else 0
    print(f"      {snd} sound definitions")

    # ---------------- behaviour pack (client .mcaddon only) ----------------
    if want_bp:
        print("[6/7] writing behaviour pack ...")
        manifest(bp, "Weapons Legends Items (Bedrock)",
                 "Custom items for the Weapons Legends Bedrock conversion",
                 BP_UUID, BP_MODULE_UUID, "data",
                 deps=[{"uuid": RP_UUID, "version": [1, 0, 0]}])
        for slug, doc in bp_items.items():
            bp.json(f"items/{slug}.json", doc, indent=2)
        weapon_rows = sorted([r for r in report["items"]
                              if r["slug"] in bp_items and _is_weapon(r)],
                             key=lambda r: r["slug"])
        bp.text("functions/wl_senjata.mcfunction",
                "\n".join(f"give @s {NS}:{r['slug']} 1" for r in weapon_rows) + "\n")
        bp.text("functions/wl_semua_item.mcfunction",
                "\n".join(f"give @s {NS}:{slug} 1" for slug in bp_items) + "\n")
        bp.text("texts/en_US.lang", "\n".join(f"{k}={v}" for k, v in lang.items()) + "\n")
        bp.text("texts/languages.json", json.dumps(["en_US"], indent=2))
    rp.text("texts/en_US.lang", "\n".join(f"{k}={v}" for k, v in lang.items()) + "\n")
    rp.text("texts/languages.json", json.dumps(["en_US"], indent=2))

    # ---------------- Geyser mappings --------------------------------------
    geyser_root = None
    if want_geyser:
        print("[6/7] writing Geyser custom_mappings ...")
        geyser_root = os.path.join(work, "geyser")
        packs_dir = os.path.join(geyser_root, "packs")
        map_dir = os.path.join(geyser_root, "custom_mappings")
        opt_dir = os.path.join(geyser_root, "opsional")
        for d in (packs_dir, map_dir, opt_dir):
            os.makedirs(d, exist_ok=True)
        v2, v1 = build_geyser_mappings(report, set(bp_items))
        with open(os.path.join(map_dir, "weaponslegends.json"), "w", encoding="utf-8") as f:
            json.dump(v2, f, indent=1, ensure_ascii=False)
        with open(os.path.join(opt_dir, "weaponslegends_v1_geyser_lama.json"), "w", encoding="utf-8") as f:
            json.dump(v1, f, indent=1, ensure_ascii=False)
        report["geyser_mappings_v2"] = sum(len(a) for a in v2["items"].values())
        report["geyser_mappings_v1"] = sum(len(a) for a in v1["items"].values())
        print(f"      {report['geyser_mappings_v2']} mapping v2 "
              f"(+{report['geyser_mappings_v1']} untuk Geyser lama)")

    # ---------------- zip --------------------------------------------------
    print("[7/7] packaging ...")
    os.makedirs(work, exist_ok=True)
    rp_pack = os.path.join(work, "WeaponsLegends_RP.mcpack")
    bp_pack = os.path.join(work, "WeaponsLegends_BP.mcpack")
    addon = os.path.join(work, "WeaponsLegends.mcaddon")
    zip_dir(rp_dir, rp_pack)
    if want_bp:
        zip_dir(bp_dir, bp_pack)
        # .mcaddon = both packs as folders (most compatible with Minecraft)
        if os.path.exists(addon):
            os.remove(addon)
        with zipfile.ZipFile(addon, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
            for src_dir in (rp_dir, bp_dir):
                for root, _dirs, files in os.walk(src_dir):
                    for f in sorted(files):
                        full = os.path.join(root, f)
                        z.write(full, os.path.join(os.path.basename(src_dir),
                                                   os.path.relpath(full, src_dir)))
    if want_geyser and geyser_root:
        geyser_pack = os.path.join(geyser_root, "packs", "WeaponsLegends_Geyser.mcpack")
        zip_dir(rp_dir, geyser_pack)
        report["geyser_pack_mb"] = round(os.path.getsize(geyser_pack) / 1048576, 1)
    with open(os.path.join(work, "conversion_report.json"), "w", encoding="utf-8") as f:
        json.dump(report, f, indent=1, ensure_ascii=False)
    for p in ([rp_pack] + ([bp_pack, addon] if want_bp else []) +
              ([os.path.join(geyser_root, "packs", "WeaponsLegends_Geyser.mcpack")] if want_geyser else [])):
        print(f"      {os.path.basename(p)}  {os.path.getsize(p) / 1048576:.1f} MB")



WEAPON_BASES = ("sword", "axe", "bow", "trident", "hoe", "pickaxe", "shovel",
                "stick", "shield", "fishing_rod")
WEAPON_WORDS = ("blade", "sword", "axe", "scythe", "spear", "bow", "dagger", "hammer",
                "katana", "staff", "wand", "gauntlet", "knife", "glaive", "lance",
                "trident", "rapier", "mace", "halberd", "crossbow", "sickle", "cleaver",
                "scimitar", "longsword", "claymore", "tome", "shield", "arrow")
EFFECT_WORDS = ("fx_", "vfx", "_slash", "impact", "beam", "aura", "particle", "effect",
                "trail", "ring", "_circle", "explosion", "burst", "spark", "smoke",
                "wing", "body", "_head", "_arm", "_leg", "_hit", "_cast", "charge",
                "_spin", "dash", "anime", "shiny_e")


def _is_weapon(row):
    slug = row["slug"]
    if slug.startswith("modelengine_"):
        return False
    if any(e in slug for e in EFFECT_WORDS):
        return False
    return any(w in row["base"] for w in WEAPON_BASES) or any(w in slug for w in WEAPON_WORDS)


def _bp_slugs(report):
    return set(report.get("with_icon") or [])


def _html_escape(t):
    return (t or "").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def _write_extras(work, rp_dir, report):
    """Daftar senjata + galeri ikon (satu file HTML mandiri)."""
    import base64
    import io as _io

    rows = [r for r in report["items"] if r["slug"] in _bp_slugs(report)]
    weapons = sorted([r for r in rows if _is_weapon(r)], key=lambda r: r["name"].lower())
    others = sorted([r for r in rows if not _is_weapon(r)], key=lambda r: r["name"].lower())
    with open(os.path.join(work, "daftar_senjata.csv"), "w", encoding="utf-8") as f:
        f.write("id_bedrock,nama,base_java,cmd,model_java,mmoitems\n")
        for r in weapons:
            f.write("{},{},{},{},{},{}\n".format(
                r["slug"], r["name"].replace(",", " "), r["base"], r["cmd"],
                r["model"], r["mmo"] or ""))

    def card(r):
        p = os.path.join(rp_dir, "textures", "items", f"{r['slug']}.png")
        if not os.path.isfile(p):
            return ""
        img = Image.open(p)
        if img.width > 48:
            img = img.resize((48, 48), Image.NEAREST)
        buf = _io.BytesIO()
        img.save(buf, format="PNG", optimize=True)
        b64 = base64.b64encode(buf.getvalue()).decode("ascii")
        return (f'<figure data-k="{_html_escape((r["name"] + " " + r["slug"]).lower())}">'
                f'<img src="data:image/png;base64,{b64}" alt="">'
                f'<figcaption>{_html_escape(r["name"])}'
                f'<span>wl:{r["slug"]}</span></figcaption></figure>')

    parts = [GALLERY_HEAD.format(weapons=len(weapons), others=len(others))]
    parts.append('<h2 id="senjata">Senjata &amp; item tempur</h2><div class="grid">')
    parts += [card(r) for r in weapons]
    parts.append('</div><h2 id="lain">Efek, kosmetik &amp; lain-lain</h2><div class="grid">')
    parts += [card(r) for r in others]
    parts.append("</div>" + GALLERY_TAIL)
    with open(os.path.join(work, "galeri_ikon.html"), "w", encoding="utf-8") as f:
        f.write("".join(parts))
    report["weapons"] = len(weapons)


GALLERY_HEAD = """<!doctype html><html lang="id"><meta charset="utf-8">
<title>Weapons Legends - galeri ikon Bedrock</title>
<style>
body{{background:#14161c;color:#e8e8ef;font:14px/1.4 system-ui,sans-serif;margin:24px}}
h1{{font-size:20px;margin:0 0 4px}}h2{{font-size:16px;margin:28px 0 12px;color:#cfd3e0}}
p{{color:#9aa0b0;margin:0 0 16px}}
input{{width:100%;max-width:420px;padding:10px 12px;border-radius:8px;border:1px solid #2a2e3a;background:#1d2029;color:#e8e8ef}}
.grid{{display:grid;grid-template-columns:repeat(auto-fill,minmax(96px,1fr));gap:10px;margin-top:12px}}
figure{{margin:0;background:#1d2029;border:1px solid #2a2e3a;border-radius:10px;padding:8px;text-align:center}}
img{{image-rendering:pixelated;width:48px;height:48px}}
figcaption{{font-size:11px;margin-top:6px;word-break:break-word}}
figcaption span{{display:block;color:#6f7688;font-size:10px;margin-top:2px}}
</style>
<h1>Weapons Legends &mdash; ikon Bedrock</h1>
<p>{weapons} senjata + {others} item lain, semua dirender ulang dari model 3D Java aslinya.</p>
<input id="q" placeholder="cari nama / id item ...">
<script>
document.getElementById('q').addEventListener('input', function () {{
  var q = this.value.toLowerCase();
  document.querySelectorAll('figure').forEach(function (f) {{
    f.style.display = (!q || f.dataset.k.indexOf(q) >= 0) ? '' : 'none';
  }});
}});
</script>
"""
GALLERY_TAIL = ""


def build_geyser_mappings(report, with_icon):
    """Geyser custom item mappings (format v2 + legacy v1 fallback)."""
    v2 = {"format_version": 2, "items": {}}
    v1 = {"format_version": 1, "items": {}}
    for row in report["items"]:
        if row["slug"] not in with_icon:
            continue
        base = f"minecraft:{row['base']}"
        ident = f"{NS}:{row['slug']}"
        name = row["name"]
        handheld = any(w in row["base"] for w in
                       ("sword", "axe", "pickaxe", "shovel", "hoe", "stick", "trident", "bow"))
        opts = {"icon": row["slug"]}
        if handheld:
            opts["display_handheld"] = True
        if _is_weapon(row):
            opts["creative_category"] = "equipment"
        defn = {
            "type": "legacy",
            "custom_model_data": row["cmd"],
            "bedrock_identifier": ident,
            "display_name": name,
            "bedrock_options": opts,
        }
        v2["items"].setdefault(base, []).append(defn)
        v1_defn = {
            "name": row["slug"],
            "custom_model_data": row["cmd"],
            "display_name": name,
            "icon": row["slug"],
            "allow_offhand": True,
            "texture_size": 64,
        }
        if handheld or _is_weapon(row):
            v1_defn["display_handheld"] = True
        v1["items"].setdefault(base, []).append(v1_defn)
    return v2, v1


def _bp_item(it):
    """Bedrock custom item definition."""
    dmg = (it.mmo or {}).get("attack")
    try:
        dmg = int(round(float(dmg))) if dmg is not None else 7
    except Exception:
        dmg = 7
    dmg = max(0, min(dmg, 32))
    group = "itemGroup.name.sword"
    base = it.base_item
    if "axe" in base:
        group = "itemGroup.name.axe"
    elif "pickaxe" in base:
        group = "itemGroup.name.pickaxe"
    elif "shovel" in base:
        group = "itemGroup.name.shovel"
    elif "hoe" in base:
        group = "itemGroup.name.hoe"
    elif "bow" in base:
        group = "itemGroup.name.bow"
    elif "helmet" in base:
        group = "itemGroup.name.helmet"
    elif "chestplate" in base:
        group = "itemGroup.name.chestplate"
    elif "leggings" in base:
        group = "itemGroup.name.leggings"
    elif "boots" in base:
        group = "itemGroup.name.boots"
    return {
        "format_version": "1.20.80",
        "minecraft:item": {
            "description": {
                "identifier": f"{NS}:{it.slug}",
                "menu_category": {"category": "equipment", "group": group},
            },
            "components": {
                "minecraft:icon": {"texture": it.slug},
                "minecraft:display_name": {"value": it.name},
                "minecraft:max_stack_size": 1,
                "minecraft:hand_equipped": any(w in it.base_item for w in
                                               ("sword", "axe", "pickaxe", "shovel", "hoe", "stick", "trident", "bow")),
                "minecraft:damage": dmg,
                "minecraft:durability": {"max_durability": 2031},
                "minecraft:enchantable": {"value": 10, "slot": "sword"},
            },
        },
    }


def _png_bytes(img):
    import io
    buf = io.BytesIO()
    img.save(buf, format="PNG", optimize=True)
    return buf.getvalue()


def zip_dir(src, dst):
    if os.path.exists(dst):
        os.remove(dst)
    with zipfile.ZipFile(dst, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for root, _dirs, files in os.walk(src):
            for f in sorted(files):
                full = os.path.join(root, f)
                z.write(full, os.path.relpath(full, src))


def wl_sounds(pack, rp):
    """Convert java sounds.json + loose ogg files into one sound_definitions.json."""
    defs = {}
    used = set()
    for f in _find_sounds_json(pack.root):
        doc = read_json(f) or {}
        table = doc.get("sounds", doc)
        if not isinstance(table, dict):
            continue
        for key, val in table.items():
            if not isinstance(val, dict):
                continue
            entries = val.get("sounds") or []
            paths = []
            for e in entries:
                name = e.get("name") if isinstance(e, dict) else e
                if not isinstance(name, str):
                    continue
                ns, _, rel = name.partition(":")
                if not rel:
                    ns, rel = "minecraft", name
                if f"{ns}:{rel}" in pack.sound_files:
                    paths.append(f"sounds/java/{ns}/{rel}")
            if paths:
                ns_dir = os.path.dirname(f).split(os.sep)[-2] if os.sep in f else ""
                defs[f"{NS}.{key}"] = {"category": "player",
                                       "sounds": [{"name": p, "stream": False} for p in paths]}
                used.update(paths)
    # copy every ogg and add definitions for anything not covered
    for key, src in pack.sound_files.items():
        ns, _, rel = key.partition(":")
        dst = os.path.join(rp.root, "sounds", "java", ns, rel.replace("/", os.sep) + ".ogg")
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        try:
            shutil.copyfile(src, dst)
        except Exception:
            continue
        rel_path = f"sounds/java/{ns}/{rel}"
        if rel_path not in used:
            defs[f"{NS}.{ns}.{rel.replace('/', '.')}"] = {
                "category": "player", "sounds": [{"name": rel_path, "stream": False}]}
    rp.json("sounds/sound_definitions.json", {"format_version": "1.14.0", "sound_definitions": defs})
    return len(defs)


def _find_sounds_json(root):
    out = []
    for dirpath, _dirs, files in os.walk(root):
        if "sounds.json" in files:
            out.append(os.path.join(dirpath, "sounds.json"))
    return out


if __name__ == "__main__":
    main()
