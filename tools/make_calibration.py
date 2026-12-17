"""Build a tiny calibration pack for the attachable hold pose.

Ship it to Geyser, give the two items to a Bedrock player and look at them in
game:

  wl:kalibrasi        axis marker, no animation at all  -> shows Bedrock's raw
                      hand frame (where the bone sits, which way X/Y/Z point)
  wl:kalibrasi_pose   same marker with the pose currently generated from the
                      Java display transform -> shows how far the conversion is

Java side:  /give <player> paper[minecraft:custom_model_data=9990]
            /give <player> paper[minecraft:custom_model_data=9991]
"""
from __future__ import annotations

import json
import os
import shutil
import zipfile

import wl_hold
from wl_geometry import RENDER_CONTROLLERS

# 8x8 marker texture: one solid pixel per axis colour.
COLORS = {"white": (255, 255, 255), "red": (255, 40, 40),
          "green": (60, 255, 60), "blue": (60, 120, 255)}


def _png(path):
    from PIL import Image
    img = Image.new("RGB", (8, 8), (0, 0, 0))
    px = img.load()
    for x, (name, col) in enumerate(COLORS.items()):
        px[x, 0] = col
    img.save(path)


def _face(uv):
    return {d: {"uv": [uv, 0], "uv_size": [1, 1]}
            for d in ("north", "south", "east", "west", "up", "down")}


def geometry():
    # origin=white, +X=red, +Y=green, +Z=blue, 7 px long so the scale of the
    # hand frame can be measured on a screenshot (player is 32 px tall).
    cubes = [
        {"origin": [-1, -1, -1], "size": [2, 2, 2], "uv": _face(0)},
        {"origin": [1, 0, 0], "size": [6, 1, 1], "uv": _face(1)},
        {"origin": [0, 1, 0], "size": [1, 6, 1], "uv": _face(2)},
        {"origin": [0, 0, 1], "size": [1, 1, 6], "uv": _face(3)},
    ]
    return {
        "format_version": "1.16.0",
        "minecraft:geometry": [{
            "description": {"identifier": "geometry.kalibrasi",
                            "texture_width": 8, "texture_height": 8,
                            "visible_bounds_width": 4, "visible_bounds_height": 4,
                            "visible_bounds_offset": [0, 1, 0]},
            "bones": [{"name": "root", "pivot": [0, 0, 0],
                       "binding": "q.item_slot_to_bone_name(c.item_slot)",
                       "cubes": cubes}],
        }],
    }


def attachable(ident):
    return {"format_version": "1.10.0",
            "minecraft:attachable": {"description": {
                "identifier": f"wl:{ident}",
                "materials": {"default": "entity_alphatest"},
                "textures": {"default": "textures/items3d/kalibrasi"},
                "geometry": {"default": "geometry.kalibrasi"},
                "animations": {"third_person": f"animation.{ident}.third_person",
                               "first_person": f"animation.{ident}.first_person"},
                "scripts": {"animate": [{"third_person": "!c.is_first_person"},
                                        {"first_person": "c.is_first_person"}]},
                "render_controllers": ["controller.render.wl.item"],
            }}}


SWORD_DISPLAY = {"thirdperson_righthand": {"rotation": [0, -90, 55],
                                           "translation": [0, 4, 0.5],
                                           "scale": [0.85, 0.85, 0.85]},
                 "firstperson_righthand": {"rotation": [0, -90, 25],
                                           "translation": [1.13, 3.2, 1.13],
                                           "scale": [0.68, 0.68, 0.68]}}


def build(out_dir):
    rp = os.path.join(out_dir, "WeaponsLegends_KALIBRASI_RP")
    if os.path.isdir(rp):
        shutil.rmtree(rp)
    for sub in ("textures/items", "textures/items3d", "models/entity",
                "attachables", "animations", "render_controllers"):
        os.makedirs(os.path.join(rp, sub), exist_ok=True)

    _png(os.path.join(rp, "textures", "items", "kalibrasi.png"))
    _png(os.path.join(rp, "textures", "items3d", "kalibrasi.png"))
    shutil.copy(os.path.join(rp, "textures", "items", "kalibrasi.png"),
                os.path.join(rp, "pack_icon.png"))

    def dump(rel, doc):
        with open(os.path.join(rp, rel), "w", encoding="utf-8") as f:
            json.dump(doc, f, indent=1)

    dump("manifest.json", {
        "format_version": 2,
        "header": {"name": "Weapons Legends - kalibrasi pegangan",
                   "description": "Marker sumbu untuk menyetel posisi item di tangan",
                   "uuid": "3f7c1d20-9a4b-4c11-8f52-7b6d0e1a2c31",
                   "version": [1, 0, 0], "min_engine_version": [1, 21, 0]},
        "modules": [{"type": "resources",
                     "uuid": "b1d4e620-5c3f-4a90-9e77-1c2b3d4e5f41",
                     "version": [1, 0, 0]}]})
    dump("models/entity/kalibrasi.geo.json", geometry())
    dump("render_controllers/weapons.render_controllers.json", RENDER_CONTROLLERS)
    dump("textures/item_texture.json", {
        "resource_pack_name": "weapons_legends_kalibrasi",
        "texture_name": "atlas.items",
        "texture_data": {"kalibrasi": {"textures": "textures/items/kalibrasi"}}})

    zero = {"format_version": "1.8.0",
            "animations": {"animation.kalibrasi.third_person": {"loop": True, "bones": {}},
                           "animation.kalibrasi.first_person": {"loop": True, "bones": {}}}}
    dump("animations/kalibrasi.animation.json", zero)
    dump("attachables/kalibrasi.json", attachable("kalibrasi"))

    dump("animations/kalibrasi_pose.animation.json",
         wl_hold.animation_doc("kalibrasi_pose", SWORD_DISPLAY))
    dump("attachables/kalibrasi_pose.json", attachable("kalibrasi_pose"))

    pack_path = os.path.join(out_dir, "WeaponsLegends_KALIBRASI.mcpack")
    with zipfile.ZipFile(pack_path, "w", zipfile.ZIP_DEFLATED) as z:
        for root, _dirs, files in os.walk(rp):
            for name in files:
                full = os.path.join(root, name)
                z.write(full, os.path.relpath(full, rp))

    mapping = {"format_version": 2, "items": {"minecraft:paper": [
        {"type": "legacy", "custom_model_data": 9990,
         "bedrock_identifier": "wl:kalibrasi", "display_name": "Kalibrasi",
         "bedrock_options": {"icon": "kalibrasi"}},
        {"type": "legacy", "custom_model_data": 9991,
         "bedrock_identifier": "wl:kalibrasi_pose", "display_name": "Kalibrasi Pose",
         "bedrock_options": {"icon": "kalibrasi"}},
    ]}}
    map_path = os.path.join(out_dir, "kalibrasi.json")
    with open(map_path, "w", encoding="utf-8") as f:
        json.dump(mapping, f, indent=1)
    return pack_path, map_path


if __name__ == "__main__":
    import sys
    out = sys.argv[1] if len(sys.argv) > 1 else "dist/kalibrasi"
    os.makedirs(out, exist_ok=True)
    p, m = build(out)
    print(p)
    print(m)
