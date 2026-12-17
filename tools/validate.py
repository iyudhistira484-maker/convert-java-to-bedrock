#!/usr/bin/env python3
"""Sanity checks for the generated Bedrock packs (run after convert.py)."""
from __future__ import annotations

import json
import os
import sys
import zipfile


def load(p):
    with open(p, "r", encoding="utf-8") as f:
        return json.load(f)


def check_rp(rp):
    problems = []
    # every json must parse
    n_json = 0
    for root, _dirs, files in os.walk(rp):
        for f in files:
            if f.endswith(".json"):
                n_json += 1
                try:
                    load(os.path.join(root, f))
                except Exception as exc:
                    problems.append(f"JSON rusak: {os.path.relpath(os.path.join(root, f), rp)}: {exc}")
    man = load(os.path.join(rp, "manifest.json"))
    if man["modules"][0]["type"] != "resources":
        problems.append("manifest RP bukan type resources")

    item_tex = load(os.path.join(rp, "textures", "item_texture.json"))["texture_data"]
    for key, val in item_tex.items():
        path = os.path.join(rp, *val["textures"].split("/")) + ".png"
        if not os.path.isfile(path):
            problems.append(f"ikon hilang: {key} -> {val['textures']}")

    snd = load(os.path.join(rp, "sounds", "sound_definitions.json"))["sound_definitions"]
    for key, val in snd.items():
        for s in val["sounds"]:
            p = os.path.join(rp, *s["name"].split("/")) + ".ogg"
            if not os.path.isfile(p):
                problems.append(f"suara hilang: {key} -> {s['name']}")

    geo_ids = set()
    for f in os.listdir(os.path.join(rp, "models", "entity")):
        doc = load(os.path.join(rp, "models", "entity", f))
        for g in doc["minecraft:geometry"]:
            geo_ids.add(g["description"]["identifier"])

    att_ids = set()
    att_dir = os.path.join(rp, "attachables")
    for f in os.listdir(att_dir):
        doc = load(os.path.join(att_dir, f))
        desc = doc["minecraft:attachable"]["description"]
        att_ids.add(desc["identifier"])
        geo = desc["geometry"]["default"]
        if geo not in geo_ids:
            problems.append(f"geometry tidak ada: {f} -> {geo}")
        tex = desc["textures"]["default"]
        if not os.path.isfile(os.path.join(rp, *tex.split("/")) + ".png"):
            problems.append(f"tekstur attachable hilang: {f} -> {tex}")
        for anim in desc["animations"].values():
            pass
    return {"jsons": n_json, "icons": len(item_tex), "sounds": len(snd),
            "geometry": len(geo_ids), "attachables": len(att_ids)}, problems, att_ids


def check_bp(bp, att_ids):
    problems = []
    man = load(os.path.join(bp, "manifest.json"))
    if man["modules"][0]["type"] != "data":
        problems.append("manifest BP bukan type data")
    icon_keys = None
    n = 0
    for f in os.listdir(os.path.join(bp, "items")):
        doc = load(os.path.join(bp, "items", f))
        n += 1
        item = doc["minecraft:item"]
        ident = item["description"]["identifier"]
        icon = item["components"]["minecraft:icon"]["texture"]
        if ident.split(":", 1)[1] not in att_ids and ident.split(":", 1)[1] in att_ids:
            problems.append(f"identitas aneh: {ident}")
        if "minecraft:display_name" not in item["components"]:
            problems.append(f"tanpa nama: {f}")
    return {"items": n}, problems


def main():
    base = sys.argv[1] if len(sys.argv) > 1 else "build"
    rp = os.path.join(base, "WeaponsLegends_RP")
    bp = os.path.join(base, "WeaponsLegends_BP")
    rp_stats, rp_problems, att_ids = check_rp(rp)
    bp_stats, bp_problems = check_bp(bp, att_ids)
    item_tex = set(load(os.path.join(rp, "textures", "item_texture.json"))["texture_data"])
    missing_icons = []
    for f in os.listdir(os.path.join(bp, "items")):
        doc = load(os.path.join(bp, "items", f))
        icon = doc["minecraft:item"]["components"]["minecraft:icon"]["texture"]
        if icon not in item_tex:
            missing_icons.append((f, icon))
    print("RP:", rp_stats)
    print("BP:", bp_stats)
    print("masalah RP:", len(rp_problems))
    for p in rp_problems[:20]:
        print("   -", p)
    print("masalah BP:", len(bp_problems))
    for p in bp_problems[:20]:
        print("   -", p)
    print("item tanpa ikon:", len(missing_icons))
    for p in missing_icons[:10]:
        print("   -", p)
    ok = not (rp_problems or bp_problems or missing_icons)
    print("HASIL:", "LULUS" if ok else "ADA MASALAH")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
