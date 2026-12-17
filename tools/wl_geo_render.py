"""
Renderer for the *generated Bedrock geometry*.

Used as a self check: rendering the produced geometry + atlas must look the same
as rendering the original Java model. Nothing here is shipped to Minecraft.
"""
from __future__ import annotations

import math

import numpy as np
from PIL import Image
from wl_render import _raster_quad

DIRS = ("north", "south", "east", "west", "up", "down")


def _corners(origin, size, d):
    x1, y1, z1 = origin
    x2, y2, z2 = x1 + size[0], y1 + size[1], z1 + size[2]
    if d == "north":
        return [(x2, y2, z1), (x1, y2, z1), (x1, y1, z1), (x2, y1, z1)]
    if d == "south":
        return [(x1, y2, z2), (x2, y2, z2), (x2, y1, z2), (x1, y1, z2)]
    if d == "east":
        return [(x2, y2, z2), (x2, y2, z1), (x2, y1, z1), (x2, y1, z2)]
    if d == "west":
        return [(x1, y2, z1), (x1, y2, z2), (x1, y1, z2), (x1, y1, z1)]
    if d == "up":
        return [(x1, y2, z1), (x2, y2, z1), (x2, y2, z2), (x1, y2, z2)]
    return [(x1, y1, z2), (x2, y1, z2), (x2, y1, z1), (x1, y1, z1)]


def _rot(axis, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    if axis == 0:
        return [(1, 0, 0), (0, c, -s), (0, s, c)]
    if axis == 1:
        return [(c, 0, s), (0, 1, 0), (-s, 0, c)]
    return [(c, -s, 0), (s, c, 0), (0, 0, 1)]


def _mm(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def _mv(m, v):
    return (m[0][0] * v[0] + m[0][1] * v[1] + m[0][2] * v[2],
            m[1][0] * v[0] + m[1][1] * v[1] + m[1][2] * v[2],
            m[2][0] * v[0] + m[2][1] * v[1] + m[2][2] * v[2])


def render_geo(geo_doc, atlas, size=64, pad=1, rot=(0, 0, 0), flip_y=False):
    desc = geo_doc["minecraft:geometry"][0]["description"]
    cubes = geo_doc["minecraft:geometry"][0]["bones"][0]["cubes"]
    R = _mm(_rot(2, rot[2]), _mm(_rot(1, rot[1]), _rot(0, rot[0])))
    atlas = np.array(atlas)
    faces = []
    for cube in cubes:
        origin = cube["origin"]
        sz = cube["size"]
        crot = cube.get("rotation")
        cp = cube.get("pivot", [0, 0, 0])
        M = None
        if crot:
            M = _mm(_rot(2, crot[2]), _mm(_rot(1, crot[1]), _rot(0, crot[0])))
        for d in DIRS:
            info = (cube.get("uv") or {}).get(d)
            if not info:
                continue
            uv, uv_size = info.get("uv"), info.get("uv_size")
            if not uv or not uv_size or uv_size[0] == 0 or uv_size[1] == 0:
                continue
            pts = _corners(origin, sz, d)
            out = []
            for p in pts:
                q = p
                if M:
                    rel = (q[0] - cp[0], q[1] - cp[1], q[2] - cp[2])
                    r = _mv(M, rel)
                    q = (r[0] + cp[0], r[1] + cp[1], r[2] + cp[2])
                out.append(q)
            q3 = [_mv(R, p) for p in out]
            u0, v0 = uv
            w, h = uv_size
            uvs = [(u0, v0), (u0 + w, v0), (u0 + w, v0 + h), (u0, v0 + h)]
            faces.append((q3, uvs))
    allx = [p[0] for q, _ in faces for p in q]
    ally = [p[1] for q, _ in faces for p in q]
    if not allx:
        return None
    w = max(max(allx) - min(allx), 1e-6)
    h = max(max(ally) - min(ally), 1e-6)
    sc = min((size - 2 * pad) / w, (size - 2 * pad) / h)
    cx = (max(allx) + min(allx)) / 2
    cy = (max(ally) + min(ally)) / 2
    canvas = np.zeros((size, size, 4), dtype=np.float32)
    drawable = []
    for q3, uvs in faces:
        q = [((p[0] - cx) * sc + size / 2, size / 2 - (p[1] - cy) * sc) for p in q3]
        area = 0.0
        for i in range(4):
            ax, ay = q[i]
            bx, by = q[(i + 1) % 4]
            area += ax * by - bx * ay
        if area <= 1e-9:
            continue
        drawable.append((sum(p[2] for p in q3) / 4, q, uvs))
    drawable.sort(key=lambda t: t[0])
    for depth, q, uvs in drawable:
        _raster_quad(canvas, atlas, q, uvs)
    return Image.fromarray(np.clip(canvas, 0, 255).astype(np.uint8), "RGBA")
