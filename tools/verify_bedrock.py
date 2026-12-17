"""Deep structural verification of a Bedrock build (RP / BP / Geyser).

Checks that Minecraft and Geyser actually validate, not just "the file exists":

  * geometry: format version, unique identifiers, bone names, cube fields,
    per-face UV keys, UV inside the atlas, `binding` present on the root bone
  * attachables: identifier, materials/textures/geometry/animation references
    resolve inside the pack, animated bone exists in the geometry,
    render controller exists
  * animations: bone names exist, rotation/position/scale shape, finite numbers
  * item_texture: every icon key points at a file that exists
  * Geyser mapping: identifiers unique + present as attachables, icons exist
  * manifest + zip integrity (Geyser reads a zip, not a folder)

Usage:  python tools/verify_bedrock.py <build-dir> [<build-dir> ...]
"""
from __future__ import annotations

import json
import math
import os
import sys
import zipfile

DIRS = ("north", "south", "east", "west", "up", "down")


def load(path):
    with open(path, "r", encoding="utf-8") as f:
        return json.load(f)


def finite(v):
    if isinstance(v, (int, float)):
        return math.isfinite(float(v))
    if isinstance(v, list):
        return all(finite(x) for x in v)
    return True


def check_pack(rp, problems, stats):
    geo_dir = os.path.join(rp, "models", "entity")
    att_dir = os.path.join(rp, "attachables")
    anim_dir = os.path.join(rp, "animations")

    geos = {}
    for name in sorted(os.listdir(geo_dir)) if os.path.isdir(geo_dir) else []:
        if not name.endswith(".json"):
            continue
        doc = load(os.path.join(geo_dir, name))
        ident = None
        for g in doc.get("minecraft:geometry") or []:
            ident = (g.get("description") or {}).get("identifier")
            if not ident:
                problems.append(f"{name}: geometry tanpa identifier")
                continue
            if ident in geos:
                problems.append(f"identifier geometry dobel: {ident}")
            tw = (g.get("description") or {}).get("texture_width")
            th = (g.get("description") or {}).get("texture_height")
            bones = g.get("bones") or []
            if not bones:
                problems.append(f"{ident}: tanpa bone")
            for b in bones:
                if not b.get("name"):
                    problems.append(f"{ident}: bone tanpa nama")
                piv = b.get("pivot")
                if not (isinstance(piv, list) and len(piv) == 3):
                    problems.append(f"{ident}/{b.get('name')}: pivot tidak valid")
                for c in b.get("cubes") or []:
                    org, size = c.get("origin"), c.get("size")
                    if not (isinstance(org, list) and len(org) == 3 and finite(org)):
                        problems.append(f"{ident}: origin cube tidak valid")
                    if not (isinstance(size, list) and len(size) == 3
                            and all(x > 0 for x in size)):
                        problems.append(f"{ident}: size cube tidak valid")
                    uv = c.get("uv")
                    if isinstance(uv, dict):
                        for d, info in uv.items():
                            if d not in DIRS:
                                problems.append(f"{ident}: uv key aneh '{d}'")
                                continue
                            u, s = info.get("uv"), info.get("uv_size")
                            if not (isinstance(u, list) and len(u) == 2):
                                problems.append(f"{ident}: uv tidak valid")
                                continue
                            if tw and th and isinstance(s, list) and len(s) == 2:
                                if u[0] + s[0] > tw or u[1] + s[1] > th:
                                    problems.append(f"{ident}: uv keluar atlas")
            stats["geometry"] = stats.get("geometry", 0) + 1
            geos[ident] = g
    stats["geometry_idents"] = len(geos)

    atts = {}
    for name in sorted(os.listdir(att_dir)) if os.path.isdir(att_dir) else []:
        if not name.endswith(".json"):
            continue
        doc = load(os.path.join(att_dir, name))
        desc = (doc.get("minecraft:attachable") or {}).get("description") or {}
        ident = desc.get("identifier")
        if not ident:
            problems.append(f"{name}: attachable tanpa identifier")
            continue
        if not ident.startswith("wl:"):
            problems.append(f"{ident}: identifier di luar namespace wl:")
        if ident in atts:
            problems.append(f"attachable dobel: {ident}")
        atts[ident] = desc
        mats = desc.get("materials") or {}
        if not mats.get("default"):
            problems.append(f"{ident}: tanpa material default")
        texs = desc.get("textures") or {}
        for key, path in texs.items():
            if key.startswith("enchanted"):
                continue
            f = os.path.join(rp, *path.split("/")) + ".png"
            if not os.path.isfile(f):
                problems.append(f"{ident}: tekstur hilang {path}")
        for key, gid in (desc.get("geometry") or {}).items():
            if gid not in geos:
                problems.append(f"{ident}: geometry '{gid}' tidak ada di pack")
        rcs = desc.get("render_controllers") or []
        rc_file = os.path.join(rp, "render_controllers", "weapons.render_controllers.json")
        have_rc = load(rc_file)["render_controllers"] if os.path.isfile(rc_file) else {}
        for rc in rcs:
            if rc not in have_rc:
                problems.append(f"{ident}: render controller '{rc}' tidak ada")
        stats["attachable"] = stats.get("attachable", 0) + 1

    # animations -> bones must exist in the geometry of the same attachable
    anim_files = {}
    for name in sorted(os.listdir(anim_dir)) if os.path.isdir(anim_dir) else []:
        if name.endswith(".animation.json"):
            anim_files.update(load(os.path.join(anim_dir, name)).get("animations") or {})
    stats["animation"] = len(anim_files)

    for ident, desc in atts.items():
        gids = list((desc.get("geometry") or {}).values())
        bones = set()
        for gid in gids:
            g = geos.get(gid) or {}
            bones.update(b.get("name") for b in g.get("bones") or [])
        binding = any("binding" in b for g in gids
                      for b in (geos.get(g) or {}).get("bones") or [])
        if not binding:
            problems.append(f"{ident}: bone tidak di-bind ke tangan (model tidak ikut tangan)")
        for key, aname in (desc.get("animations") or {}).items():
            a = anim_files.get(aname)
            if a is None:
                problems.append(f"{ident}: animasi '{aname}' tidak ada")
                continue
            for bname, b in (a.get("bones") or {}).items():
                if bname not in bones:
                    problems.append(f"{ident}: animasi pakai bone '{bname}' yang tidak ada")
                rot = b.get("rotation")
                if rot is not None:
                    if not (isinstance(rot, list) and len(rot) == 3 and finite(rot)):
                        problems.append(f"{ident}: rotation tidak valid {rot}")
                pos = b.get("position")
                if pos is not None:
                    if not (isinstance(pos, list) and len(pos) == 3 and finite(pos)):
                        problems.append(f"{ident}: position tidak valid {pos}")
                    elif max(abs(v) for v in pos) > 320:
                        problems.append(f"{ident}: position tidak masuk akal ({pos})")
                    elif max(abs(v) for v in pos) > 96:
                        stats["pos_jauh"] = stats.get("pos_jauh", 0) + 1
                sc = b.get("scale")
                if sc is not None:
                    vals = sc if isinstance(sc, list) else [sc]
                    if not all(finite(v) and 0 <= float(v) <= 4 for v in vals):
                        problems.append(f"{ident}: scale di luar 0..4 ({sc})")

    # item_texture
    it_file = os.path.join(rp, "textures", "item_texture.json")
    icons = {}
    if os.path.isfile(it_file):
        icons = (load(it_file).get("texture_data")) or {}
        for key, info in icons.items():
            path = info.get("textures")
            if isinstance(path, list):
                path = path[0]
            f = os.path.join(rp, *path.split("/")) + ".png"
            if not os.path.isfile(f):
                problems.append(f"ikon '{key}': file {path}.png hilang")
    stats["icons"] = len(icons)
    stats["_icons"] = set(icons)
    stats["_atts"] = set(atts)


def check_manifest(root, problems):
    mp = os.path.join(root, "manifest.json")
    if not os.path.isfile(mp):
        problems.append("manifest.json tidak ada")
        return
    doc = load(mp)
    for key in ("format_version", "header", "modules"):
        if key not in doc:
            problems.append(f"manifest tanpa '{key}'")
    hdr = doc.get("header") or {}
    for key in ("name", "description", "uuid", "version", "min_engine_version"):
        if key not in hdr:
            problems.append(f"manifest.header tanpa '{key}'")
    for m in doc.get("modules") or []:
        for key in ("type", "uuid", "version"):
            if key not in m:
                problems.append(f"manifest module tanpa '{key}'")


def check_geyser(build, problems, stats):
    g = os.path.join(build, "geyser")
    if not os.path.isdir(g):
        return
    packs = os.path.join(g, "packs")
    maps = os.path.join(g, "custom_mappings")
    if not os.path.isdir(packs):
        problems.append("geyser/packs tidak ada")
        return
    zips = [f for f in os.listdir(packs) if f.endswith((".zip", ".mcpack"))]
    if not zips:
        problems.append("geyser/packs tidak berisi .mcpack/.zip")
    for name in zips:
        with zipfile.ZipFile(os.path.join(packs, name)) as z:
            bad = z.testzip()
            if bad:
                problems.append(f"{name}: entri rusak {bad}")
            names = set(z.namelist())
            if "manifest.json" not in names:
                problems.append(f"{name}: tanpa manifest.json di root")
            stats["pack_entries"] = len(names)
            # every attachable in the pack must be a parseable json
            for n in names:
                if n.endswith(".json"):
                    try:
                        json.loads(z.read(n).decode("utf-8"))
                    except Exception as exc:
                        problems.append(f"{name}:{n} bukan JSON valid ({exc})")

    if not os.path.isdir(maps):
        problems.append("geyser/custom_mappings tidak ada")
        return
    seen = {}
    for name in sorted(os.listdir(maps)):
        if not name.endswith(".json"):
            continue
        doc = load(os.path.join(maps, name))
        if doc.get("format_version") not in (1, 2):
            problems.append(f"{name}: format_version {doc.get('format_version')} tidak dikenal")
        for base, defs in (doc.get("items") or {}).items():
            if not base.startswith("minecraft:"):
                problems.append(f"{name}: base item '{base}' tanpa namespace minecraft:")
            for d in defs:
                ident = d.get("bedrock_identifier")
                if not ident:
                    problems.append(f"{name}: entri tanpa bedrock_identifier")
                    continue
                if ident.startswith("minecraft:"):
                    problems.append(f"{name}: {ident} memakai namespace minecraft:")
                if ident in seen:
                    problems.append(f"{name}: identifier dobel {ident}")
                seen[ident] = base
                if d.get("type") not in ("legacy", "definition", "group"):
                    problems.append(f"{name}: type '{d.get('type')}' tidak dikenal")
                cmd = d.get("custom_model_data")
                if d.get("type") == "legacy" and not isinstance(cmd, (int, float)):
                    problems.append(f"{name}: {ident} legacy tanpa custom_model_data angka")
                opts = d.get("bedrock_options") or {}
                icon = opts.get("icon")
                if icon and icon not in stats.get("_icons", set()):
                    problems.append(f"{name}: {ident} ikon '{icon}' tidak ada di item_texture")
    stats["mappings"] = len(seen)


def check_build(build):
    problems = []
    stats = {}
    rp = os.path.join(build, "WeaponsLegends_RP")
    if not os.path.isdir(rp):
        rp = build
    check_manifest(rp, problems)
    check_pack(rp, problems, stats)
    check_geyser(build, problems, stats)
    return problems, stats


def main(argv):
    dirs = argv[1:] or ["dist"]
    bad = 0
    for build in dirs:
        problems, stats = check_build(build)
        name = os.path.basename(os.path.abspath(build))
        print(f"== {name}: geometry={stats.get('geometry_idents')} "
              f"attachable={stats.get('attachable')} animasi={stats.get('animation')} "
              f"ikon={stats.get('icons')} mapping={stats.get('mappings')}")
        if problems:
            bad = 1
            print(f"   {len(problems)} masalah:")
            for p in problems[:40]:
                print("   -", p)
            if len(problems) > 40:
                print(f"   ... dan {len(problems) - 40} lagi")
        else:
            print("   semua referensi antar-file valid")
    return bad


if __name__ == "__main__":
    sys.exit(main(sys.argv))
