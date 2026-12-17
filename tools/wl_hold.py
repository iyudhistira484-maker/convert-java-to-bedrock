"""Java item display transform -> Bedrock attachable hold pose.

Java renders a held item as::

    p = T(translation/16) . R(rotation) . S(scale) . (v/16 - 0.5)

Bedrock renders an attachable bone that is bound to the holder's hand bone as::

    p = Frame . T(position/16) . R(rotation) . S(scale) . (v/16 - 0.5)

``Frame`` is Bedrock's own hand space (hand anchor + rest orientation).  It is
not documented and differs per view (first / third person), so it is expressed
here as a constant base rotation + base offset in pixels and can be tuned from
``tools/hold_pose.json`` without touching the code::

    rotation = Frame.rot . java.rot
    position = Frame.rot . java.translation + Frame.pos      (pixels)
    scale    = java.scale * Frame.scale

Numbers are pixels (1 px = 1/16 block) and degrees, X/Y/Z = Bedrock model axes.
"""
from __future__ import annotations

import json
import math
import os

JAVA_KEY = {
    "third_person": "thirdperson_righthand",
    "first_person": "firstperson_righthand",
}

# Tuned starting point: "base offset on top of the Java display transform",
# the same shape of numbers other Java->Bedrock converters expose as knobs.
DEFAULTS = {
    "third_person": {"rot": [90.0, 0.0, 0.0], "pos": [0.0, 6.0, -10.0], "scale": 1.0},
    "first_person": {"rot": [-60.0, 123.0, 170.0], "pos": [-8.0, 7.5, -5.0], "scale": 1.0},
    "java_translation_sign": [1.0, 1.0, 1.0],
    "java_rotation_sign": [1.0, 1.0, 1.0],
}

_CFG_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "hold_pose.json")


def config():
    cfg = json.loads(json.dumps(DEFAULTS))
    try:
        with open(_CFG_PATH, "r", encoding="utf-8") as f:
            user = json.load(f)
        for k, v in user.items():
            cfg[k] = v
    except (OSError, ValueError):
        pass
    return cfg


def _rot(axis, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    if axis == 0:
        return [[1, 0, 0], [0, c, -s], [0, s, c]]
    if axis == 1:
        return [[c, 0, s], [0, 1, 0], [-s, 0, c]]
    return [[c, -s, 0], [s, c, 0], [0, 0, 1]]


def _mm(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def _mv(m, v):
    return [m[i][0] * v[0] + m[i][1] * v[1] + m[i][2] * v[2] for i in range(3)]


def euler_xyz(v):
    """R = Rx . Ry . Rz (what Minecraft's display rotation uses)."""
    return _mm(_rot(0, v[0]), _mm(_rot(1, v[1]), _rot(2, v[2])))


def from_euler_xyz(m):
    b = math.asin(max(-1.0, min(1.0, m[0][2])))
    a = math.atan2(-m[1][2], m[2][2])
    c = math.atan2(-m[0][1], m[0][0])
    return [math.degrees(a), math.degrees(b), math.degrees(c)]


def pose(display, mode, cfg=None):
    """Bedrock bone transform (rotation deg, position px, scale) for a view."""
    cfg = cfg or config()
    base = cfg.get(mode) or DEFAULTS[mode]
    tr = (display or {}).get(JAVA_KEY[mode]) or {}
    rs = cfg.get("java_rotation_sign") or [1, 1, 1]
    ts = cfg.get("java_translation_sign") or [1, 1, 1]
    jrot = [float(v) * rs[i] for i, v in enumerate(tr.get("rotation") or [0, 0, 0])]
    jtrans = [float(v) * ts[i] for i, v in enumerate(tr.get("translation") or [0, 0, 0])]
    jscale = [float(s) for s in (tr.get("scale") or [1, 1, 1])]

    rb = euler_xyz([float(v) for v in base.get("rot", [0, 0, 0])])
    rot = from_euler_xyz(_mm(rb, euler_xyz(jrot)))
    moved = _mv(rb, jtrans)
    pos = [round(moved[i] + float(base.get("pos", [0, 0, 0])[i]), 3) for i in range(3)]
    k = float(base.get("scale", 1.0))
    scale = [round(s * k, 4) for s in jscale]
    return {
        "rotation": [round(v, 3) for v in rot],
        "position": pos,
        "scale": scale if len(set(scale)) > 1 else scale[0],
    }


def animation_doc(slug, display=None, cfg=None):
    cfg = cfg or config()
    return {
        "format_version": "1.8.0",
        "animations": {
            f"animation.{slug}.third_person": {
                "loop": True, "bones": {"root": pose(display, "third_person", cfg)}},
            f"animation.{slug}.first_person": {
                "loop": True, "bones": {"root": pose(display, "first_person", cfg)}},
        },
    }
