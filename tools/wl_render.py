"""
Offline renderer that turns a Java (Blockbench "Java Block/Item") 3D item model
into a 2D inventory icon the way Minecraft's GUI shows it.

Bedrock item icons are flat textures, so instead of guessing an icon we rasterise
the real 3D model with its real textures -> the icon looks like the Java pack.
"""
from __future__ import annotations

import math

import numpy as np
from PIL import Image

from pngtool import load_png


def _corners(x1, y1, z1, x2, y2, z2, direction):
    if direction == "north":
        return [(x2, y2, z1), (x1, y2, z1), (x1, y1, z1), (x2, y1, z1)]
    if direction == "south":
        return [(x1, y2, z2), (x2, y2, z2), (x2, y1, z2), (x1, y1, z2)]
    if direction == "east":
        return [(x2, y2, z2), (x2, y2, z1), (x2, y1, z1), (x2, y1, z2)]
    if direction == "west":
        return [(x1, y2, z1), (x1, y2, z2), (x1, y1, z2), (x1, y1, z1)]
    if direction == "up":
        return [(x1, y2, z2), (x2, y2, z2), (x2, y2, z1), (x1, y2, z1)]
    return [(x1, y1, z1), (x2, y1, z1), (x2, y1, z2), (x1, y1, z2)]


def _rot_mat(axis, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    if axis == "x":
        return ((1, 0, 0), (0, c, -s), (0, s, c))
    if axis == "y":
        return ((c, 0, s), (0, 1, 0), (-s, 0, c))
    return ((c, -s, 0), (s, c, 0), (0, 0, 1))


def _mat_mul(a, b):
    return tuple(tuple(sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)) for i in range(3))


def _mv(m, v):
    return (m[0][0] * v[0] + m[0][1] * v[1] + m[0][2] * v[2],
            m[1][0] * v[0] + m[1][1] * v[1] + m[1][2] * v[2],
            m[2][0] * v[0] + m[2][1] * v[1] + m[2][2] * v[2])


def euler_xyz(rx, ry, rz):
    """JOML Quaternionf.rotationXYZ (rotation about X, then Y, then Z)."""
    return _mat_mul(_rot_mat("z", rz), _mat_mul(_rot_mat("y", ry), _rot_mat("x", rx)))


def build_faces(elements, texture_size):
    """Flatten a Java model into faces with per-vertex xyz + pixel uv."""
    tw, th = (texture_size or [16, 16])
    faces = []
    for el_i, el in enumerate(elements):
        f, t = el.get("from"), el.get("to")
        if not f or not t:
            continue
        x1, y1, z1 = [float(v) for v in f]
        x2, y2, z2 = [float(v) for v in t]
        x1, x2 = min(x1, x2), max(x1, x2)
        y1, y2 = min(y1, y2), max(y1, y2)
        z1, z2 = min(z1, z2), max(z1, z2)
        rot = el.get("rotation") or {}
        rotm = None
        pivot = (8.0, 8.0, 8.0)
        if rot.get("angle") and rot.get("axis") in ("x", "y", "z"):
            rotm = _rot_mat(rot["axis"], float(rot["angle"]))
            pivot = tuple(float(v) for v in rot.get("origin", [8, 8, 8]))
        el_faces = el.get("faces") or {}
        for direction in ("north", "south", "east", "west", "up", "down"):
            face = el_faces.get(direction)
            if not face:
                continue
            uv = face.get("uv")
            if not uv:
                continue
            pts = _corners(x1, y1, z1, x2, y2, z2, direction)
            u1, v1, u2, v2 = [float(v) for v in uv]
            rotsteps = int(round((face.get("rotation") or 0) / 90.0)) % 4
            uv_corners = [(u1, v1), (u2, v1), (u2, v2), (u1, v2)]
            verts, uvs = [], []
            for i, p in enumerate(pts):
                if rotm is not None:
                    rel = (p[0] - pivot[0], p[1] - pivot[1], p[2] - pivot[2])
                    rr = _mv(rotm, rel)
                    p = (rr[0] + pivot[0], rr[1] + pivot[1], rr[2] + pivot[2])
                verts.append(p)
                cu, cv = uv_corners[(i + rotsteps) % 4]
                uvs.append((cu / 16.0, cv / 16.0))
            faces.append({"verts": verts, "uvs": uvs, "tex": face.get("texture"),
                          "el": el_i, "dir": direction})
    return faces


def _raster_quad(canvas, img, q, uvq):
    """Draw one textured quad (screen coords q, texture coords uvq) into canvas.

    Faces are drawn far->near so a nearer face simply overwrites (painter's
    algorithm), which matches how Minecraft renders these single-sided models.
    """
    size = canvas.shape[0]
    xs = [p[0] for p in q]
    ys = [p[1] for p in q]
    x0 = max(0, int(math.floor(min(xs))))
    x1 = min(size - 1, int(math.ceil(max(xs))))
    y0 = max(0, int(math.floor(min(ys))))
    y1 = min(size - 1, int(math.ceil(max(ys))))
    if x1 < x0 or y1 < y0:
        return
    px, py = np.meshgrid(np.arange(x0, x1 + 1) + 0.5, np.arange(y0, y1 + 1) + 0.5)
    u_out = np.zeros(px.shape, dtype=np.float64)
    v_out = np.zeros(px.shape, dtype=np.float64)
    for tri in ((0, 1, 2), (0, 2, 3)):
        ax, ay = q[tri[0]]
        bx, by = q[tri[1]]
        cx, cy = q[tri[2]]
        det = (by - cy) * (ax - cx) + (cx - bx) * (ay - cy)
        if abs(det) < 1e-12:
            continue
        w0 = ((by - cy) * (px - cx) + (cx - bx) * (py - cy)) / det
        w1 = ((cy - ay) * (px - cx) + (ax - cx) * (py - cy)) / det
        w2 = 1.0 - w0 - w1
        m = (w0 >= -1e-6) & (w1 >= -1e-6) & (w2 >= -1e-6)
        if not m.any():
            continue
        u = w0 * uvq[tri[0]][0] + w1 * uvq[tri[1]][0] + w2 * uvq[tri[2]][0]
        v = w0 * uvq[tri[0]][1] + w1 * uvq[tri[1]][1] + w2 * uvq[tri[2]][1]
        u_out = np.where(m, u, u_out)
        v_out = np.where(m, v, v_out)
    covered = np.abs(u_out) + np.abs(v_out) > 0
    ih, iw = img.shape[:2]
    ui = np.clip(np.floor(u_out).astype(np.int32), 0, iw - 1)
    vi = np.clip(np.floor(v_out).astype(np.int32), 0, ih - 1)
    tex = img[vi, ui]
    sub = canvas[y0:y1 + 1, x0:x1 + 1]
    draw = covered & (tex[:, :, 3] > 8)
    if not draw.any():
        return
    src = tex[draw].astype(np.float32)
    a = src[:, 3:4] / 255.0
    dst = sub[draw]
    da = dst[:, 3:4] / 255.0
    out_a = a + da * (1 - a)
    rgb = np.where(out_a > 1e-6,
                   (src[:, :3] * a + dst[:, :3] * da * (1 - a)) / np.maximum(out_a, 1e-6), 0)
    sub[draw] = np.concatenate([rgb, out_a * 255.0], axis=1)
    canvas[y0:y1 + 1, x0:x1 + 1] = sub


def render_model(pack, model_key, size=64, display_key="gui", pad=1, shrink=1.0):
    """Render a Java 3D item model into an RGBA icon (numpy PIL image)."""
    elements, tex_size = pack.elements(model_key)
    if not elements:
        return None
    textures, display, _gui_light = pack.chain(model_key)
    faces = build_faces(elements, tex_size)
    if not faces:
        return None

    cache = {}

    def tex_arr(ref):
        p = pack.texture_path(ref, textures)
        if p is None:
            return None
        if p not in cache:
            try:
                cache[p] = np.array(load_png(p))
            except Exception:
                cache[p] = None
        return cache[p]

    tr = display.get(display_key) or {}
    rot = tr.get("rotation") or [0, 0, 0]
    scale = tr.get("scale") or [1, 1, 1]
    trans = tr.get("translation") or [0, 0, 0]
    R = euler_xyz(*[float(a) for a in rot])
    sx, sy, sz = [float(s) for s in scale]
    tx, ty, tz = [float(t) / 16.0 for t in trans]

    proj = []
    allx, ally = [], []
    for fc in faces:
        q3 = []
        for p in fc["verts"]:
            v = ((p[0] - 8.0) / 16.0 * sx, (p[1] - 8.0) / 16.0 * sy, (p[2] - 8.0) / 16.0 * sz)
            r = _mv(R, v)
            q3.append((r[0] + tx, r[1] + ty, r[2] + tz))
        proj.append(q3)
        allx += [p[0] for p in q3]
        ally += [p[1] for p in q3]
    if not allx:
        return None
    w = max(max(allx) - min(allx), 1e-6)
    h = max(max(ally) - min(ally), 1e-6)
    usable = (size - 2 * pad) * shrink
    sc = min(usable / w, usable / h)
    cx = (max(allx) + min(allx)) / 2.0
    cy = (max(ally) + min(ally)) / 2.0

    def to_screen(p):
        return ((p[0] - cx) * sc + size / 2.0, size / 2.0 - (p[1] - cy) * sc, p[2])

    canvas = np.zeros((size, size, 4), dtype=np.float32)
    drawable = []
    for fc, q3 in zip(faces, proj):
        q = [(to_screen(p)[0], to_screen(p)[1]) for p in q3]
        depth = sum(p[2] for p in q3) / 4.0
        area = 0.0
        for i in range(4):
            ax, ay = q[i][0], q[i][1]
            bx, by = q[(i + 1) % 4][0], q[(i + 1) % 4][1]
            area += ax * by - bx * ay
        if area <= 1e-9:      # back facing (screen y is flipped)
            continue
        drawable.append((depth, q, fc))
    drawable.sort(key=lambda t: t[0])   # far to near
    for depth, q, fc in drawable:
        img = tex_arr(fc["tex"])
        if img is None:
            continue
        ih, iw = img.shape[:2]
        uvs = [(u * iw, v * ih) for (u, v) in fc["uvs"]]
        _raster_quad(canvas, img, q, uvs)
    out = Image.fromarray(np.clip(canvas, 0, 255).astype(np.uint8), "RGBA")
    if display_key == "gui":
        # Java draws GUI item models through scale(16, -16, 16)
        out = out.transpose(Image.FLIP_TOP_BOTTOM)
    return out
