#!/usr/bin/env python3
"""Sanity checks for the generated Bedrock packs / Geyser mappings.

    python validate.py <build-dir>

Memeriksa build "client" (RP+BP) bila ada, dan build "geyser" (RP +
custom_mappings) bila ada.
"""
from __future__ import annotations

import json
import os
import sys


def load(p):
    with open(p, "r", encoding="utf-8") as f:
        return json.load(f)


def check_json_tree(root, label, problems):
    n = 0
    for dirpath, _dirs, files in os.walk(root):
        for f in files:
            if f.endswith(".json"):
                n += 1
                try:
                    load(os.path.join(dirpath, f))
                except Exception as exc:
                    problems.append(f"JSON rusak ({label}): {os.path.relpath(os.path.join(dirpath, f), root)}: {exc}")
    return n


def check_rp(rp):
    problems = []
    n_json = check_json_tree(rp, "RP", problems)
    man = load(os.path.join(rp, "manifest.json"))
    if man["modules"][0]["type"] != "resources":
        problems.append("manifest RP bukan type resources")

    item_tex = load(os.path.join(rp, "textures", "item_texture.json"))["texture_data"]
    for key, val in item_tex.items():
        path = os.path.join(rp, *val["textures"].split("/")) + ".png"
        if not os.path.isfile(path):
            problems.append(f"ikon hilang: {key} -> {val['textures']}")

    stats = {"jsons": n_json, "icons": len(item_tex), "sounds": 0, "geometry": 0, "attachables": 0}
    snd_path = os.path.join(rp, "sounds", "sound_definitions.json")
    if os.path.isfile(snd_path):
        snd = load(snd_path)["sound_definitions"]
        stats["sounds"] = len(snd)
        for key, val in snd.items():
            for s in val["sounds"]:
                p = os.path.join(rp, *s["name"].split("/")) + ".ogg"
                if not os.path.isfile(p):
                    problems.append(f"suara hilang: {key} -> {s['name']}")

    geo_ids = set()
    geo_dir = os.path.join(rp, "models", "entity")
    if os.path.isdir(geo_dir):
        for f in os.listdir(geo_dir):
            doc = load(os.path.join(geo_dir, f))
            for g in doc["minecraft:geometry"]:
                geo_ids.add(g["description"]["identifier"])
    stats["geometry"] = len(geo_ids)

    att_ids = set()
    att_dir = os.path.join(rp, "attachables")
    if os.path.isdir(att_dir):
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
    stats["attachables"] = len(att_ids)
    return stats, problems, att_ids, set(item_tex)


def check_bp(bp, att_ids, item_tex):
    problems = []
    check_json_tree(bp, "BP", problems)
    man = load(os.path.join(bp, "manifest.json"))
    if man["modules"][0]["type"] != "data":
        problems.append("manifest BP bukan type data")
    n = 0
    for f in os.listdir(os.path.join(bp, "items")):
        doc = load(os.path.join(bp, "items", f))
        n += 1
        item = doc["minecraft:item"]
        icon = item["components"]["minecraft:icon"]["texture"]
        if icon not in item_tex:
            problems.append(f"ikon item BP tidak ada di item_texture: {f} -> {icon}")
        if "minecraft:display_name" not in item["components"]:
            problems.append(f"tanpa nama: {f}")
    return {"items": n}, problems


def check_geyser(gdir, att_ids, item_tex):
    problems = []
    stats = {}
    packs = os.path.join(gdir, "packs")
    if os.path.isdir(packs):
        zips = [f for f in os.listdir(packs) if f.endswith((".mcpack", ".zip", ".mcaddon"))]
        stats["packs"] = zips
        if not zips:
            problems.append("folder packs kosong (Geyser hanya membaca file .zip/.mcpack, bukan folder)")
    maps = os.path.join(gdir, "custom_mappings")
    ids = set()
    n = 0
    if os.path.isdir(maps):
        for f in os.listdir(maps):
            if not f.endswith(".json"):
                continue
            doc = load(os.path.join(maps, f))
            if doc.get("format_version") != 2:
                problems.append(f"format_version mapping bukan 2: {f}")
            for java_item, defs in doc["items"].items():
                if not java_item.startswith("minecraft:"):
                    problems.append(f"java item bukan minecraft: {java_item}")
                if not isinstance(defs, list):
                    problems.append(f"definitions bukan array: {java_item}")
                    continue
                for d in defs:
                    n += 1
                    ident = d.get("bedrock_identifier")
                    if not ident or ident.startswith("minecraft:"):
                        problems.append(f"bedrock_identifier tidak valid: {f} {ident}")
                    if ident in ids:
                        problems.append(f"bedrock_identifier dobel: {ident}")
                    ids.add(ident)
                    if "custom_model_data" not in d and "model" not in d:
                        problems.append(f"tanpa custom_model_data/model: {ident}")
                    icon = (d.get("bedrock_options") or {}).get("icon")
                    if icon and icon not in item_tex:
                        problems.append(f"icon mapping tidak ada di item_texture: {ident} -> {icon}")
                    if ident not in att_ids:
                        stats["tanpa_model_3d"] = stats.get("tanpa_model_3d", 0) + 1
    stats["mappings"] = n
    return stats, problems


def main():
    base = sys.argv[1] if len(sys.argv) > 1 else "build"
    all_ok = True

    rp = os.path.join(base, "WeaponsLegends_RP")
    bp = os.path.join(base, "WeaponsLegends_BP")
    gdir = os.path.join(base, "geyser")
    if os.path.isdir(rp):
        rp_stats, rp_problems, att_ids, item_tex = check_rp(rp)
        print("RP:", rp_stats)
        print("masalah RP:", len(rp_problems))
        for p in rp_problems[:15]:
            print("   -", p)
        all_ok &= not rp_problems
        if os.path.isdir(bp):
            bp_stats, bp_problems = check_bp(bp, att_ids, item_tex)
            print("BP:", bp_stats)
            print("masalah BP:", len(bp_problems))
            for p in bp_problems[:15]:
                print("   -", p)
            all_ok &= not bp_problems
        if os.path.isdir(gdir):
            g_stats, g_problems = check_geyser(gdir, att_ids, item_tex)
            print("GEYSER:", g_stats)
            print("masalah Geyser:", len(g_problems))
            for p in g_problems[:15]:
                print("   -", p)
            all_ok &= not g_problems
    else:
        print(f"folder {rp} tidak ada")
        all_ok = False
    print("HASIL:", "LULUS" if all_ok else "ADA MASALAH")
    return 0 if all_ok else 1


if __name__ == "__main__":
    sys.exit(main())
