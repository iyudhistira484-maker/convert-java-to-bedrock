"""
Java item model (Blockbench "Java Block/Item") -> Bedrock geometry conversion.

* every element becomes a Bedrock cube (per-axis rotation + pivot preserved)
* every face keeps its own texture region *and* its own orientation: all
  textures used by one Java model are packed into a single per-item atlas and
  per-face UVs are baked so the result matches the Java model pixel for pixel
* coordinates are recentred (Java item space is centred on 8,8,8, while Bedrock
  hands pivot around 0,0,0)
"""
from __future__ import annotations

import numpy as np
from PIL import Image

from pngtool import load_png
from wl_render import build_faces

MIN_SIZE = 0.011          # Bedrock drops zero-thickness cubes
CENTER = 8.0
DIRS = ("north", "south", "east", "west", "up", "down")


def _resample(patch, factor):
    """Nearest-neighbour downscale of an atlas patch."""
    h, w = patch.shape[:2]
    nw = max(1, int(round(w * factor)))
    nh = max(1, int(round(h * factor)))
    if nw == w and nh == h:
        return patch
    ys = np.clip((np.arange(nh) + 0.5) * h / nh, 0, h - 1).astype(np.int32)
    xs = np.clip((np.arange(nw) + 0.5) * w / nw, 0, w - 1).astype(np.int32)
    return patch[ys][:, xs]


def _img_cache(pack):
    cache = {}

    def get(path):
        if path and path not in cache:
            try:
                cache[path] = np.array(load_png(path))
            except Exception:
                cache[path] = None
        return cache.get(path)

    return get


def _sampling_grid(w, h, corners):
    """Bilinear uv map from a canonical (TL,TR,BR,BL) rect to the real corners."""
    (u0, v0), (u1, v1), (u2, v2), (u3, v3) = corners
    r = (np.arange(w) + 0.5) / max(w, 1)
    s = (np.arange(h) + 0.5) / max(h, 1)
    rr, ss = np.meshgrid(r, s)
    u = (1 - ss) * ((1 - rr) * u0 + rr * u1) + ss * ((1 - rr) * u3 + rr * u2)
    v = (1 - ss) * ((1 - rr) * v0 + rr * v1) + ss * ((1 - rr) * v3 + rr * v2)
    return u, v


def _shelf_pack(rects, width):
    x = y = shelf_h = 0
    out = []
    for (w, h) in rects:
        if w > width:
            return None
        if x + w > width:
            x = 0
            y += shelf_h
            shelf_h = 0
        out.append((x, y))
        x += w
        shelf_h = max(shelf_h, h)
    return out, width, y + shelf_h


def convert_model(pack, model_key, slug, max_atlas=512):
    """Return (geometry_doc, atlas_image) or (None, None)."""
    elements, _tex_size = pack.elements(model_key)
    if not elements:
        return None, None
    textures, _display, _ = pack.chain(model_key)
    faces = build_faces(elements, [16, 16])
    if not faces:
        return None, None
    get_img = _img_cache(pack)

    # ---- unique face patches ---------------------------------------------
    patches = []
    patch_pos = []
    patch_of = {}
    for fc in faces:
        path = pack.texture_path(fc["tex"], textures)
        img = get_img(path)
        if img is None:
            continue
        ih, iw = img.shape[:2]
        corners = [(u * iw, v * ih) for (u, v) in fc["uvs"]]
        us = [c[0] for c in corners]
        vs = [c[1] for c in corners]
        w = max(1, int(round(max(us) - min(us))))
        h = max(1, int(round(max(vs) - min(vs))))
        key = (path, tuple((round(c[0], 2), round(c[1], 2)) for c in corners))
        if key not in patch_of:
            u, v = _sampling_grid(w, h, corners)
            patch_of[key] = len(patches)
            patches.append(img[np.clip(v.astype(np.int32), 0, ih - 1),
                                np.clip(u.astype(np.int32), 0, iw - 1)])
        fc["patch"] = patch_of[key]

    if not patches:
        return None, None

    # ---- pack the atlas ---------------------------------------------------
    order = sorted(range(len(patches)), key=lambda i: -patches[i].shape[0])  # tall first
    packed = None
    aw = ah = 0
    used_patches = patches
    perm = None
    for factor in (1.0, 0.75, 0.5, 0.35, 0.25, 0.18, 0.12, 0.08, 0.05):
        cand_patches = patches if factor > 0.999 else [_resample(p, factor) for p in patches]
        rects = [(cand_patches[i].shape[1], cand_patches[i].shape[0]) for i in order]
        for limit in (64, 128, 256, 512):
            if max(rects[i][0] for i in range(len(rects))) > limit:
                continue
            res = _shelf_pack(rects, limit)
            if res:
                cand, _w, cand_h = res
                if cand_h <= limit:
                    packed, aw, ah, used_patches, perm = cand, limit, limit, cand_patches, order
                    break
        if packed is not None:
            break
    if packed is None:
        return None, None
    atlas = np.zeros((int(ah), int(aw), 4), dtype=np.uint8)
    slot = {}
    for pos, idx in zip(packed, perm):
        patch = used_patches[idx]
        h, w = patch.shape[:2]
        atlas[pos[1]:pos[1] + h, pos[0]:pos[0] + w] = patch
        slot[idx] = (pos[0], pos[1])
    patches = used_patches
    packed = [(slot[i][0], slot[i][1]) if i in slot else (0, 0) for i in range(len(patches))]

    # ---- cubes ------------------------------------------------------------
    by_element = {}
    for fc in faces:
        by_element.setdefault(fc["el"], []).append(fc)

    cubes = []
    for el_i, el in enumerate(elements):
        el_faces = el.get("faces") or {}
        if not any(d in el_faces for d in DIRS):
            continue
        f, t = el.get("from"), el.get("to")
        if not f or not t:
            continue
        x1, y1, z1 = [float(v) for v in f]
        x2, y2, z2 = [float(v) for v in t]
        x1, x2 = min(x1, x2), max(x1, x2)
        y1, y2 = min(y1, y2), max(y1, y2)
        z1, z2 = min(z1, z2), max(z1, z2)
        cube = {
            "origin": [round(x1 - CENTER, 4), round(y1 - CENTER, 4), round(z1 - CENTER, 4)],
            "size": [round(max(x2 - x1, MIN_SIZE), 4),
                     round(max(y2 - y1, MIN_SIZE), 4),
                     round(max(z2 - z1, MIN_SIZE), 4)],
            "uv": {},
        }
        rot = el.get("rotation") or {}
        if rot.get("angle") and rot.get("axis") in ("x", "y", "z"):
            vec = [0.0, 0.0, 0.0]
            vec["xyz".index(rot["axis"])] = float(rot["angle"])
            cube["rotation"] = [round(v, 4) for v in vec]
            ox, oy, oz = [float(v) for v in rot.get("origin", [8, 8, 8])]
            cube["pivot"] = [round(ox - CENTER, 4), round(oy - CENTER, 4), round(oz - CENTER, 4)]
        for fc in by_element.get(el_i, []):
            if "patch" not in fc:
                continue
            x, y = packed[fc["patch"]]
            h, w = patches[fc["patch"]].shape[:2]
            cube["uv"][fc["dir"]] = {"uv": [x, y], "uv_size": [w, h]}
        for d in DIRS:
            if d not in el_faces:
                cube["uv"][d] = {"uv": [0, 0], "uv_size": [0, 0]}
        cubes.append(cube)

    geo = {
        "format_version": "1.16.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": f"geometry.{slug}",
                "texture_width": aw,
                "texture_height": ah,
                "visible_bounds_width": 4,
                "visible_bounds_height": 4,
                "visible_bounds_offset": [0, 1, 0],
            },
            "bones": [{"name": "root", "pivot": [0, 0, 0], "cubes": cubes}],
        }],
    }
    return geo, Image.fromarray(atlas, "RGBA")


RENDER_CONTROLLERS = {
    "format_version": "1.10.0",
    "render_controllers": {
        "controller.render.wl.item": {
            "geometry": "Geometry.default",
            "materials": [{"*": "Material.default"}],
            "textures": ["Texture.default"],
        }
    },
}


def attachable_doc(slug, has_atlas=True):
    return {
        "format_version": "1.10.0",
        "minecraft:attachable": {
            "description": {
                "identifier": f"wl:{slug}",
                "materials": {"default": "entity_alphatest"},
                "textures": {"default": f"textures/items3d/{slug}"},
                "geometry": {"default": f"geometry.{slug}"},
                "animations": {
                    "third_person": f"animation.{slug}.third_person",
                    "first_person": f"animation.{slug}.first_person",
                },
                "scripts": {
                    "animate": [
                        {"third_person": "!c.is_first_person"},
                        {"first_person": "c.is_first_person"},
                    ]
                },
                "render_controllers": ["controller.render.wl.item"],
            }
        },
    }


def animation_doc(slug):
    """Hold poses. Java's own display transforms are exported to
    docs/java_display_transforms.json so the numbers can be copied here."""
    zero = {"rotation": [0, 0, 0], "position": [0, 0, 0], "scale": 1}
    return {
        "format_version": "1.8.0",
        "animations": {
            f"animation.{slug}.third_person": {"loop": True, "bones": {"root": dict(zero)}},
            f"animation.{slug}.first_person": {"loop": True, "bones": {"root": dict(zero)}},
        },
    }
