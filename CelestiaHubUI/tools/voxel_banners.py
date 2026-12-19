#!/usr/bin/env python3
"""
100% original deterministic orthographic isometric 3D voxel diorama renderer
for CelestiaHubUI game banners (128x80 crisp pixel art, zero AA, zero AI art).

Features:
- Real 3D (x, y, z) voxel grid painted back-to-front (painter's algorithm).
- Three-plane Minecraft directional shading (bright top, mid left, cool right).
- Per-voxel edge ambient occlusion (crevice darkening under overhangs, eaves,
  grass lips, battlements, and tree canopies).
- Original procedural pixel micro-textures per block material (grass blades,
  dirt speckles, oak bark, planks, cobblestone mortar, leaf clusters, stone
  bricks, water ripples) — zero Mojang PNGs copied.
- Quantized warm point-light glow pools around lanterns, campfires, lava, and
  PvP braziers.
- Crisp sky atmospheric gradients with voxel-style pixel clouds (no crude
  checkerboard Bayer stripes).
"""

from __future__ import annotations

import math
from dataclasses import dataclass
from typing import Dict, List, Optional, Tuple

from PIL import Image

RGB = Tuple[int, int, int]
RGBA = Tuple[int, int, int, int]


def hx(h: str) -> RGB:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16))


def mix(a: RGB, b: RGB, t: float) -> RGB:
    t = max(0.0, min(1.0, t))
    return (
        int(round(a[0] + (b[0] - a[0]) * t)),
        int(round(a[1] + (b[1] - a[1]) * t)),
        int(round(a[2] + (b[2] - a[2]) * t)),
    )


def mul(c: RGB, r_s: float, g_s: float | None = None, b_s: float | None = None) -> RGB:
    if g_s is None:
        g_s = r_s
    if b_s is None:
        b_s = r_s
    return (
        max(0, min(255, int(round(c[0] * r_s)))),
        max(0, min(255, int(round(c[1] * g_s)))),
        max(0, min(255, int(round(c[2] * b_s)))),
    )


def hash3(x: int, y: int, z: int, seed: int = 0) -> float:
    n = (x * 374761393 + y * 668265263 + z * 2147483647 + seed * 1274126177) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    n ^= (n >> 16)
    return (n & 0xFFFF) / 65535.0


def quantize_crisp(img: Image.Image, max_colors: int = 36) -> Image.Image:
    """Crisp median-cut quantization with DITHER=NONE (zero noise/blur/AA)."""
    rgb = img.convert("RGB")
    q = rgb.quantize(colors=max_colors, method=Image.Quantize.MEDIANCUT, dither=Image.Dither.NONE)
    out = q.convert("RGBA")
    return out


# ---------------------------------------------------------------------------
# Block material definitions (original Minecraft-inspired tones, NO Mojang files)
# ---------------------------------------------------------------------------

@dataclass(frozen=True)
class Mat:
    top: RGB
    side: RGB
    pattern: str = "noise"
    accent: Optional[RGB] = None
    emit: Optional[Tuple[RGB, float]] = None  # (light_color, radius_blocks)
    opaque: bool = True


MATS: Dict[str, Mat] = {
    "grass": Mat(hx("#63B447"), hx("#7C5338"), "grass", hx("#559E3C")),
    "grass_warm": Mat(hx("#72C24D"), hx("#7C5338"), "grass", hx("#559E3C")),
    "dirt": Mat(hx("#7D5436"), hx("#6E492F"), "noise", hx("#5C3B25")),
    "stone": Mat(hx("#808791"), hx("#6D747E"), "stone", hx("#585E67")),
    "cobble": Mat(hx("#7C818A"), hx("#696E77"), "cobble", hx("#494E57")),
    "brick": Mat(hx("#8A909C"), hx("#747A87"), "brick", hx("#4C515C")),
    "brick_dark": Mat(hx("#5C616E"), hx("#494D58"), "brick", hx("#2D303A")),
    "sandstone": Mat(hx("#D2BE93"), hx("#BDA679"), "brick", hx("#9C865E")),
    "oak_log": Mat(hx("#9F7D4E"), hx("#6B4F30"), "bark", hx("#4F3922")),
    "spruce_log": Mat(hx("#694A2D"), hx("#49321E"), "bark", hx("#332214")),
    "planks": Mat(hx("#AD814D"), hx("#996F40"), "planks", hx("#73522E")),
    "spruce_planks": Mat(hx("#704D2E"), hx("#614025"), "planks", hx("#472E19")),
    "spruce_roof": Mat(hx("#5B3C24"), hx("#4A301C"), "planks", hx("#332012")),
    "leaves": Mat(hx("#4B9C36"), hx("#367D29"), "leaves", hx("#275E20")),
    "leaves_hi": Mat(hx("#63B842"), hx("#448E30"), "leaves", hx("#2E6D24")),
    "pine": Mat(hx("#2C6E42"), hx("#205434"), "leaves", hx("#153A26")),
    "water": Mat(hx("#3D8CE0"), hx("#2D70C2"), "water", hx("#84C9FA"), opaque=True),
    "lava": Mat(hx("#FF8522"), hx("#E85A17"), "lava", hx("#FFD56A"), emit=(hx("#FF9436"), 3.2)),
    "window": Mat(hx("#F7C862"), hx("#F5B84B"), "glow", hx("#FFF2B8"), emit=(hx("#FFBA52"), 3.8)),
    "lantern": Mat(hx("#FFD26E"), hx("#FFB347"), "glow", hx("#FFF4C2"), emit=(hx("#FFBB54"), 4.2)),
    "fire": Mat(hx("#FF7B24"), hx("#F5501E"), "lava", hx("#FFE88A"), emit=(hx("#FF9238"), 4.5)),
    "chest": Mat(hx("#BA8030"), hx("#9E6822"), "chest", hx("#4D3112")),
    "gold_trim": Mat(hx("#F0CB5A"), hx("#D4AB3E"), "noise", hx("#8C691F")),
    "wheat": Mat(hx("#D8B844"), hx("#B5982F"), "wheat", hx("#7D9C35")),
    "crimson": Mat(hx("#B22C34"), hx("#8F1F28"), "cloth", hx("#CE484C")),
    "slate_cloth": Mat(hx("#3C5C88"), hx("#2C4569"), "cloth", hx("#5E86BA")),
    "flower_r": Mat(hx("#D93D43"), hx("#498F35"), "dot", hx("#FFD95E")),
    "flower_y": Mat(hx("#F5C83B"), hx("#498F35"), "dot", hx("#FFF4B8")),
    "iron": Mat(hx("#BCC5D1"), hx("#8F99A8"), "noise", hx("#5E6673")),
    "door": Mat(hx("#694629"), hx("#593A21"), "door", hx("#362213")),
    "chimney": Mat(hx("#6E737D"), hx("#5C616B"), "cobble", hx("#3D4047")),
    "smoke": Mat(hx("#DCDFE6"), hx("#C2C7D1"), "noise", hx("#A4ABB8")),
    "coal": Mat(hx("#2C2E35"), hx("#22242A"), "noise", hx("#16171C")),
}


class VoxelWorld:
    def __init__(self) -> None:
        self.blocks: Dict[Tuple[int, int, int], str] = {}
        self.lights: List[Tuple[float, float, float, RGB, float]] = []

    def set(self, x: int, y: int, z: int, mat: str) -> None:
        self.blocks[(x, y, z)] = mat

    def clear(self, x: int, y: int, z: int) -> None:
        self.blocks.pop((x, y, z), None)

    def has(self, x: int, y: int, z: int) -> bool:
        return (x, y, z) in self.blocks

    def fill(self, x0: int, y0: int, z0: int, x1: int, y1: int, z1: int, mat: str) -> None:
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    self.blocks[(x, y, z)] = mat

    def add_light(self, x: float, y: float, z: float, color: RGB, radius: float) -> None:
        self.lights.append((x, y, z, color, radius))

    def bake_lights(self) -> None:
        for (x, y, z), name in self.blocks.items():
            em = MATS[name].emit
            if em is not None:
                self.lights.append((x + 0.5, y + 0.5, z + 0.5, em[0], em[1]))


# ---------------------------------------------------------------------------
# Crisp 3-plane voxel surface painter (exact integer pixels, zero AA)
# ---------------------------------------------------------------------------

def shade_texel(mat: Mat, face: str, u: int, v: int, bx: int, by: int, bz: int, base_side: RGB) -> RGB:
    """Compute crisp pixel variation per block face (0..5 integer UV approx)."""
    n = hash3(bx * 7 + u, by * 11 + v, bz * 13 + (u ^ v), 31)
    pat = mat.pattern
    c = mat.top if face == "top" else base_side
    acc = mat.accent or mul(c, 0.8)

    if pat == "grass":
        if face == "top":
            if n < 0.25:
                return acc
            if n > 0.82:
                return mul(c, 1.12, 1.10, 1.02)
            return c
        else:
            # Crisp hanging turf lip at top of dirt side!
            lip = 1 if (u + bx + bz) % 2 == 0 else 2
            if v < lip:
                return mix(mat.top, acc, 0.25 if face == "right" else 0.0)
            if v == lip and n < 0.5:
                return acc
            return mul(base_side, 0.9 if n < 0.35 else (1.07 if n > 0.8 else 1.0))

    if pat == "brick":
        if face != "top" and (v % 3 == 2 or (u + (v // 3) * 2) % 4 == 0):
            return mix(c, acc, 0.65)
        if face == "top" and (u % 3 == 0 or v % 3 == 0):
            return mix(c, acc, 0.4)
        return mul(c, 0.93 if n < 0.25 else (1.06 if n > 0.8 else 1.0))

    if pat == "cobble":
        if (u + v * 2 + bx) % 5 == 0 or (v + bz) % 3 == 0 and n < 0.55:
            return mix(c, acc, 0.58)
        return mul(c, 0.9 if n < 0.3 else (1.1 if n > 0.78 else 1.0))

    if pat == "planks":
        if face != "top" and v % 2 == 1 and n < 0.55:
            return mix(c, acc, 0.42)
        if face == "top" and u % 2 == 1:
            return mix(c, acc, 0.3)
        return mul(c, 0.95 if n < 0.3 else (1.05 if n > 0.8 else 1.0))

    if pat == "bark":
        if face != "top" and u % 2 == 0 and n < 0.65:
            return mix(c, acc, 0.55)
        if face == "top":
            return mat.top if (u in (1, 2, 3) and v in (1, 2, 3)) else acc
        return c

    if pat == "leaves":
        if n < 0.28:
            return acc
        if n > 0.74:
            return mul(c, 1.14, 1.15, 1.02)
        return c

    if pat == "water":
        wave = (u + v + bx + by) % 4 == 0
        return acc if (wave and n > 0.45) else c

    if pat == "lava":
        if n > 0.62:
            return acc
        if n < 0.22:
            return mul(c, 0.78, 0.65, 0.6)
        return c

    if pat == "glow":
        if u in (0, 4) or v in (0, 4):
            return hx("#4B3321")
        if 1 <= u <= 3 and 1 <= v <= 3 and n > 0.5:
            return acc
        return c

    if pat == "chest":
        if face == "left" and u == 2 and v in (1, 2):
            return hx("#F0D97D")
        if v == 1:
            return acc
        if u in (0, 4) or v in (0, 4):
            return acc
        return c

    if pat == "door":
        if face != "top" and u == 3 and v == 2:
            return hx("#D4B85A")
        if v == 1 and u in (1, 2, 3):
            return acc
        return c

    if pat == "cloth":
        if v in (0, 4) or u == 2 and v == 2:
            return acc
        return c

    if pat == "wheat":
        return acc if v >= 3 else (mul(c, 1.12) if n > 0.5 else c)

    if pat == "stone":
        if n < 0.2:
            return acc
        if n > 0.85:
            return mul(c, 1.09)
        return c

    if pat == "dot":
        return acc if (u in (1, 2) and v in (1, 2)) else c

    return mul(c, 0.9 if n < 0.28 else (1.08 if n > 0.8 else 1.0))


def apply_lighting(world: VoxelWorld, color: RGB, face: str, bx: int, by: int, bz: int,
                   ambient_tint: RGB, sun_strength: float = 1.0) -> RGB:
    # Directional 3-plane Minecraft shading (warm sunlit left/top, cool shaded right)
    if face == "top":
        lit = mul(color, 1.04 * sun_strength, 1.03 * sun_strength, 0.98 * sun_strength)
        # AO from adjacent upper corner blocks
        ao_occ = sum(1 for dx, dz in [(-1, 0), (1, 0), (0, -1), (0, 1)] if world.has(bx + dx, by + 1, bz + dz))
        lit = mix(lit, mul(ambient_tint, 0.42), min(0.32, ao_occ * 0.085))
    elif face == "left":  # +Z face facing lower-left
        lit = mul(color, 0.83 * sun_strength, 0.81 * sun_strength, 0.84 * sun_strength)
        ao_occ = sum(1 for dx, dy in [(-1, 0), (1, 0), (0, -1), (0, 1)] if world.has(bx + dx, by + dy, bz + 1))
        lit = mix(lit, mul(ambient_tint, 0.35), min(0.30, ao_occ * 0.09))
    else:  # right (+X face facing lower-right, cool shadow)
        lit = mul(color, 0.62 * sun_strength, 0.64 * sun_strength, 0.74 * sun_strength)
        ao_occ = sum(1 for dz, dy in [(-1, 0), (1, 0), (0, -1), (0, 1)] if world.has(bx + 1, by + dy, bz + dz))
        lit = mix(lit, mul(ambient_tint, 0.30), min(0.32, ao_occ * 0.09))

    # Point lights (lanterns, campfires, lava, braziers)
    if world.lights:
        fx, fy, fz = bx + 0.5, by + 0.5, bz + 0.5
        if face == "top":
            fy += 0.5
        elif face == "left":
            fz += 0.5
        else:
            fx += 0.5
        for lx, ly, lz, lcol, rad in world.lights:
            dist = math.sqrt((fx - lx) ** 2 + (fy - ly) ** 2 + (fz - lz) ** 2)
            if dist < rad:
                falloff = ((1.0 - dist / rad) ** 1.4) * 0.62
                lit = mix(lit, mul(mix(lit, lcol, 0.72), 1.25), falloff)

    return lit


def render_voxel_banner(
    world: VoxelWorld,
    w: int,
    h: int,
    origin_x: int,
    origin_y: int,
    scale_x: int,
    scale_y: int,
    sky_stops: List[Tuple[float, RGB]],
    cloud_col: RGB,
    cloud_sh: RGB,
    cloud_rects: List[Tuple[int, int, int, int]],
    ambient_tint: RGB,
    sun_strength: float = 1.0,
    max_colors: int = 36,
    stars: List[Tuple[int, int, RGB]] | None = None,
    sun_disk: Tuple[int, int, int, RGB, RGB] | None = None,
) -> Image.Image:
    """
    Renders a crisp 128x80 orthographic isometric voxel diorama.
    Camera looks from (+X, +Y, +Z) toward origin:
      screen_x = origin_x + (z - x) * scale_x   Wait: let +X go down-right, +Z go down-left!
      screen_x = origin_x + (x - z) * scale_x
      screen_y = origin_y + (x + z) * scale_y - y * (scale_y * 2)
    Painter sort: ascending (x + z), ascending y (far back -> near front, bottom -> top).
    """
    world.bake_lights()
    img = Image.new("RGBA", (w, h), (0, 0, 0, 255))

    # Crisp smooth stepped sky bands (atmospheric horizon, NO crude checker stripes!)
    for y in range(h):
        t = y / max(1, h - 1)
        col = sky_stops[-1][1]
        for i in range(len(sky_stops) - 1):
            t0, c0 = sky_stops[i]
            t1, c1 = sky_stops[i + 1]
            if t0 <= t <= t1:
                local_t = (t - t0) / max(1e-6, t1 - t0)
                # Step into smooth 12 bands so it feels clean, not plastic gradient
                local_t = round(local_t * 6) / 6.0
                col = mix(c0, c1, local_t)
                break
        for x in range(w):
            img.putpixel((x, y), (*col, 255))

    # Optional crisp pixel sun/moon disk behind clouds
    if sun_disk is not None:
        sx, sy, sr, c_core, c_rim = sun_disk
        for dy in range(-sr - 1, sr + 2):
            for dx in range(-sr - 1, sr + 2):
                d2 = dx * dx + dy * dy
                if 0 <= sx + dx < w and 0 <= sy + dy < h:
                    if d2 <= (sr - 1) ** 2:
                        img.putpixel((sx + dx, sy + dy), (*c_core, 255))
                    elif d2 <= sr * sr:
                        img.putpixel((sx + dx, sy + dy), (*c_rim, 255))

    # Optional crisp pixel stars
    if stars:
        for sx, sy, scol in stars:
            if 0 <= sx < w and 0 <= sy < h:
                img.putpixel((sx, sy), (*scol, 255))

    # Chunky blocky voxel-style sky clouds (behind diorama)
    for cx, cy, cw, ch in cloud_rects:
        for y in range(cy, cy + ch):
            for x in range(cx, cx + cw):
                if 0 <= x < w and 0 <= y < h:
                    img.putpixel((x, y), (*(cloud_sh if y == cy + ch - 1 else cloud_col), 255))
        for x in range(cx + 2, cx + cw - 2):
            if 0 <= x < w and 0 <= cy - 1 < h:
                img.putpixel((x, cy - 1), (*cloud_col, 255))

    px_buf = img.load()

    def put_px(x: int, y: int, c: RGB) -> None:
        if 0 <= x < w and 0 <= y < h:
            px_buf[x, y] = (*c, 255)

    # Sort voxels back-to-front
    sorted_keys = sorted(world.blocks.keys(), key=lambda p: (p[0] + p[2], p[1], -abs(p[0] - p[2])))

    sx_step = scale_x
    sy_step = scale_y
    h_step = scale_y * 2

    for bx, by, bz in sorted_keys:
        mat_name = world.blocks[(bx, by, bz)]
        mat = MATS[mat_name]
        # Screen center-top vertex of voxel cube
        cx = origin_x + (bx - bz) * sx_step
        cy = origin_y + (bx + bz) * sy_step - by * h_step

        draw_top = not world.has(bx, by + 1, bz)
        draw_left = not world.has(bx, by, bz + 1)   # +Z face (lower-left)
        draw_right = not world.has(bx + 1, by, bz)  # +X face (lower-right)

        # Tiny flower sprite exception
        if mat_name.startswith("flower_"):
            put_px(cx, cy + h_step - 2, mat.side)
            put_px(cx, cy + h_step - 3, mat.side)
            put_px(cx, cy + h_step - 4, mat.top)
            put_px(cx - 1, cy + h_step - 4, mat.top)
            put_px(cx + 1, cy + h_step - 4, mat.accent or mat.top)
            continue

        # Short wheat crop tufts (reads cleanly as Minecraft wheat, not flat blocks)
        if mat_name == "wheat":
            for ox in (-2, 0, 2):
                for oy in range(h_step):
                    col = mat.accent if oy == h_step - 1 else (mat.top if (ox + oy + bx) % 2 == 0 else mat.side)
                    put_px(cx + ox, cy + h_step - 1 + oy - 1, col)
                    if ox != 2:
                        put_px(cx + ox + 1, cy + h_step + oy - 2, mat.top if oy < 2 else mat.accent)
            continue

        # TOP DIAMOND FACE
        if draw_top:
            for row in range(h_step):
                # Diamond widens from 0..sy_step-1 then narrows sy_step..2*sy_step-1
                half = int((row + 1) * sx_step / sy_step) if row < sy_step else int((h_step - row) * sx_step / sy_step)
                half = max(1, half)
                for dx in range(-half, half):
                    u = int(((dx + half) / max(1, 2 * half)) * 5)
                    v = int((row / max(1, h_step)) * 5)
                    tc = shade_texel(mat, "top", u, v, bx, by, bz, mat.top)
                    lc = apply_lighting(world, tc, "top", bx, by, bz, ambient_tint, sun_strength)
                    # Crisp 1px bright lip along leading top-left edge when exposed
                    if row == 0 or dx == -half:
                        lc = mix(lc, (255, 255, 255), 0.08 if mat.emit is None else 0.2)
                    put_px(cx + dx, cy + row, lc)

        # LEFT FACE (+Z face, slopes down-right from left corner to front-bottom corner)
        if draw_left:
            for i in range(sx_step):
                drop = int((i + 1) * sy_step / sx_step)
                for j in range(h_step):
                    px_x = cx - sx_step + i
                    px_y = cy + sy_step + drop + j
                    u = int((i / max(1, sx_step)) * 5)
                    v = int((j / max(1, h_step)) * 5)
                    tc = shade_texel(mat, "left", u, v, bx, by, bz, mat.side)
                    lc = apply_lighting(world, tc, "left", bx, by, bz, ambient_tint, sun_strength)
                    put_px(px_x, px_y, lc)

        # RIGHT FACE (+X face, slopes up-right from front-bottom corner to right corner)
        if draw_right:
            for i in range(sx_step):
                drop = int((sx_step - i) * sy_step / sx_step)
                for j in range(h_step):
                    px_x = cx + i
                    px_y = cy + sy_step + drop + j
                    u = int((i / max(1, sx_step)) * 5)
                    v = int((j / max(1, h_step)) * 5)
                    tc = shade_texel(mat, "right", u, v, bx, by, bz, mat.side)
                    lc = apply_lighting(world, tc, "right", bx, by, bz, ambient_tint, sun_strength)
                    put_px(px_x, px_y, lc)

    # Subtle 1px crisp dark-slate inner card edge (matches sleek dark container)
    rim = hx("#0D1015")
    for x in range(w):
        px_buf[x, 0] = (*mix(px_buf[x, 0][:3], rim, 0.45), 255)
        px_buf[x, h - 1] = (*mix(px_buf[x, h - 1][:3], rim, 0.65), 255)
    for y in range(h):
        px_buf[0, y] = (*mix(px_buf[0, y][:3], rim, 0.45), 255)
        px_buf[w - 1, y] = (*mix(px_buf[w - 1, y][:3], rim, 0.45), 255)

    return quantize_crisp(img, max_colors=max_colors)


# ---------------------------------------------------------------------------
# 1. SURVIVAL — Cozy isometric timber cabin, terraced hills, pines & campfire
# ---------------------------------------------------------------------------

def build_survival_banner() -> Image.Image:
    w = VoxelWorld()
    # Rolling 13x13 terraced Minecraft chunk slice
    for x in range(13):
        for z in range(13):
            # Subtle raised mound in back-left
            h = 1
            if x <= 4 and z <= 4:
                h = 2
            if x == 12 or z == 12:
                h = 0 if (x + z) % 3 == 0 else 1
            # Deep dirt/stone cliff strata
            w.set(x, -2, z, "stone")
            w.set(x, -1, z, "stone" if hash3(x, -1, z, 2) > 0.4 else "dirt")
            for y in range(0, h):
                w.set(x, y, z, "dirt")
            w.set(x, h, z, "grass_warm" if (x + z) % 5 == 0 else "grass")

    # Winding cobblestone path leading from front cabin door
    for px, pz in [(5, 7), (5, 8), (6, 8), (6, 9), (6, 10), (7, 10), (7, 11)]:
        w.set(px, 1, pz, "cobble")

    # Cozy wheat farm patch (lower-right terrace)
    for x in range(9, 12):
        for z in range(7, 10):
            w.set(x, 1, z, "dirt")
            w.set(x, 2, z, "wheat")
    w.set(10, 1, 8, "water")

    # Cozy Survival Oak & Cobble Cabin (centered around x=3..7, z=2..6, y=2..4)
    w.fill(3, 1, 2, 7, 1, 6, "cobble")
    w.fill(3, 2, 2, 7, 4, 6, "planks")
    # Hollow/recessed front door & warm windows
    w.set(5, 2, 6, "door")
    w.set(5, 3, 6, "door")
    w.set(4, 3, 6, "window")
    w.set(6, 3, 6, "window")
    w.set(7, 3, 4, "window")
    # Oak log corner pillars
    for cx, cz in [(3, 2), (7, 2), (3, 6), (7, 6)]:
        w.fill(cx, 2, cz, cx, 4, cz, "oak_log")
    # Pitched overhanging spruce roof
    for step in range(4):
        y = 4 + step
        z_a = 1 + step
        z_b = 7 - step
        if z_a <= z_b:
            for x in range(2, 9):
                w.set(x, y, z_a, "spruce_roof")
                w.set(x, y, z_b, "spruce_roof")
                if step == 3 or x in (3, 7):
                    w.set(x, y, (z_a + z_b) // 2, "spruce_planks")
    # Fill gable triangles
    for gx in (3, 7):
        for gz in range(3, 6):
            w.set(gx, 5, gz, "planks")
        w.set(gx, 6, 4, "planks")
    # Chimney + pixel smoke puffs clearly rising in open dusk sky
    w.fill(6, 5, 2, 6, 7, 2, "chimney")
    w.set(6, 8, 2, "smoke")
    w.set(7, 9, 2, "smoke")
    # Warm doorway lantern
    w.set(4, 2, 7, "lantern")

    # Campfire clearing (front-right of cabin)
    w.set(8, 1, 7, "cobble")
    w.set(9, 1, 7, "cobble")
    w.set(9, 2, 7, "fire")
    w.set(10, 2, 7, "spruce_log")

    # Pine tree (back-left elevated hill)
    w.fill(1, 3, 1, 1, 6, 1, "spruce_log")
    for dy, r in [(5, 2), (6, 2), (7, 1), (8, 1), (9, 0)]:
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                if abs(dx) + abs(dz) <= r + 1 and (dx != 0 or dz != 0 or dy >= 7):
                    w.set(1 + dx, dy, 1 + dz, "pine")

    # Oak tree (front-left)
    w.fill(1, 2, 9, 1, 4, 9, "oak_log")
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            for dy in range(4, 6):
                if not (abs(dx) == 1 and abs(dz) == 1 and dy == 5):
                    w.set(1 + dx, dy, 9 + dz, "leaves_hi" if dy == 5 else "leaves")
    w.set(1, 6, 9, "leaves_hi")

    # Small oak tree (back-right)
    w.fill(10, 2, 2, 10, 4, 2, "oak_log")
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            w.set(10 + dx, 4, 2 + dz, "leaves")
            if abs(dx) + abs(dz) <= 1:
                w.set(10 + dx, 5, 2 + dz, "leaves_hi")

    # Wildflower dots
    w.set(3, 2, 9, "flower_r")
    w.set(4, 2, 10, "flower_y")
    w.set(8, 2, 4, "flower_r")

    return render_voxel_banner(
        w, 128, 80,
        origin_x=64, origin_y=36, scale_x=4, scale_y=2,
        sky_stops=[
            (0.0, hx("#1E2C4D")),
            (0.35, hx("#3D4F7A")),
            (0.68, hx("#9C6B6E")),
            (1.0, hx("#E3A468")),
        ],
        cloud_col=hx("#F5DFC2"),
        cloud_sh=hx("#C99B8A"),
        cloud_rects=[(6, 14, 22, 4), (96, 11, 24, 4)],
        ambient_tint=hx("#26304A"),
        sun_strength=0.98,
        max_colors=48,
        sun_disk=(106, 33, 5, hx("#FFF0C2"), hx("#F2BE72")),
        stars=[(18, 7, hx("#EFEAD8")), (38, 9, hx("#CBD4EB")), (84, 7, hx("#EFEAD8")), (116, 6, hx("#CBD4EB"))],
    )


# ---------------------------------------------------------------------------
# 2. SKYBLOCK — Classic floating sky island, waterfall, oak tree, cobble gen
# ---------------------------------------------------------------------------

def build_skyblock_banner() -> Image.Image:
    w = VoxelWorld()
    # Main L-shaped classic floating island (x=2..8, z=2..7, y=2..4)
    for x in range(2, 9):
        for z in range(2, 8):
            # Carve classic L-cut on back-right corner
            if x >= 7 and z <= 3:
                continue
            w.set(x, 4, z, "grass_warm" if (x + z) % 4 == 0 else "grass")
            w.set(x, 3, z, "dirt")
            # Jagged tapering rocky underside
            if 3 <= x <= 7 and 3 <= z <= 6:
                w.set(x, 2, z, "stone" if (x + z) % 2 == 0 else "dirt")
            if 4 <= x <= 6 and 4 <= z <= 6:
                w.set(x, 1, z, "stone")
            if x == 5 and z == 5:
                w.set(x, 0, z, "cobble")
    # Hanging rock stalactite tip
    w.set(4, 1, 4, "cobble")
    w.set(6, 2, 5, "cobble")
    w.set(5, -1, 5, "stone")

    # Iconic Oak Tree on left corner
    w.fill(3, 5, 3, 3, 7, 3, "oak_log")
    for dx in range(-2, 3):
        for dz in range(-2, 3):
            if abs(dx) == 2 and abs(dz) == 2:
                continue
            w.set(3 + dx, 7, 3 + dz, "leaves")
            if abs(dx) <= 1 and abs(dz) <= 1:
                w.set(3 + dx, 8, 3 + dz, "leaves_hi")
    w.set(3, 9, 3, "leaves_hi")
    w.set(2, 8, 4, "leaves")

    # Classic Oak Chest in clear sunlit grass spot + Cobble Generator with bright lava!
    w.set(6, 5, 5, "chest")
    w.set(5, 4, 6, "water")
    w.set(6, 4, 6, "cobble")
    w.set(7, 4, 6, "lava")
    w.set(7, 4, 5, "lava")  # extra visible orange lava pool glint
    # Cascading waterfall pouring off the front-left edge into the void!
    for y in range(-5, 5):
        w.set(4, y, 7, "water")
    w.set(4, 4, 6, "water")

    # Hanging tapered underside rock crags
    w.set(5, -2, 5, "cobble")
    w.set(4, 0, 5, "stone")

    # Tiny wheat sprout + flower
    w.set(6, 5, 3, "flower_y")
    w.set(5, 5, 4, "wheat")

    # Distant miniature floating sand/stone islet (upper-right)
    w.fill(10, 4, 1, 11, 4, 2, "grass")
    w.fill(10, 3, 1, 11, 3, 2, "dirt")
    w.set(10, 2, 1, "stone")
    w.set(11, 5, 1, "oak_log")
    w.set(11, 6, 1, "leaves_hi")
    w.set(10, 6, 1, "leaves")

    return render_voxel_banner(
        w, 128, 80,
        origin_x=60, origin_y=40, scale_x=4, scale_y=2,
        sky_stops=[
            (0.0, hx("#2B6BC4")),
            (0.45, hx("#519CE0")),
            (0.82, hx("#8ECAEF")),
            (1.0, hx("#C3E7F7")),
        ],
        cloud_col=hx("#F4F8FC"),
        cloud_sh=hx("#BCD5EB"),
        cloud_rects=[(6, 13, 26, 5), (84, 12, 32, 5), (14, 58, 30, 4), (78, 55, 28, 4)],
        ambient_tint=hx("#2F5A88"),
        sun_strength=1.02,
        max_colors=48,
    )


# ---------------------------------------------------------------------------
# 3. KITPVP — Sunken stone-brick duel arena, twin braziers, crimson banners
# ---------------------------------------------------------------------------

def build_kitpvp_banner() -> Image.Image:
    w = VoxelWorld()
    # Thick stone-brick colosseum foundation (x=0..12, z=0..12)
    for x in range(13):
        for z in range(13):
            w.set(x, -1, z, "brick_dark")
            # Checkered sandstone & smooth stone-brick duel court
            if 2 <= x <= 10 and 2 <= z <= 10:
                if x == 6 or z == 6:
                    w.set(x, 0, z, "crimson")
                elif (x + z) % 2 == 0:
                    w.set(x, 0, z, "sandstone")
                else:
                    w.set(x, 0, z, "brick")
            else:
                w.set(x, 0, z, "brick_dark")
    # Center duel dais platform
    w.fill(5, 1, 5, 7, 1, 7, "sandstone")
    w.set(6, 1, 6, "gold_trim")

    # Back-left elevated battlement wall (z=0..1, x=0..12)
    for x in range(13):
        w.fill(x, 1, 0, x, 4, 0, "brick")
        if x % 2 == 0:
            w.set(x, 5, 0, "brick")
        else:
            w.set(x, 5, 0, "brick_dark")
        # Raised arena spectator ledge
        w.set(x, 1, 1, "brick_dark")

    # Back-right battlement wall (x=0, z=0..12)
    for z in range(13):
        w.fill(0, 1, z, 0, 4, z, "brick")
        if z % 2 == 0:
            w.set(0, 5, z, "brick")
        else:
            w.set(0, 5, z, "brick_dark")
        w.set(1, 1, z, "brick_dark")

    # Grand stone gatehouse tower at corner (0..3, 0..3)
    w.fill(0, 1, 0, 3, 6, 3, "brick")
    w.fill(1, 1, 1, 2, 3, 3, "coal")  # dark recessed arch opening
    for gx in (0, 2, 3):
        w.set(gx, 7, 3, "brick_dark")
    for gz in (0, 2):
        w.set(3, 7, gz, "brick_dark")
    w.set(1, 4, 3, "gold_trim")
    w.set(2, 4, 3, "gold_trim")

    # Hanging faction banners (crimson & slate-blue)
    w.fill(7, 2, 1, 7, 4, 1, "crimson")
    w.fill(10, 2, 1, 10, 4, 1, "slate_cloth")
    w.fill(1, 2, 7, 1, 4, 7, "slate_cloth")
    w.fill(1, 2, 10, 1, 4, 10, "crimson")

    # Four blazing arena corner braziers casting dramatic amber glow
    for bx, bz in [(2, 10), (10, 2), (10, 10), (3, 3)]:
        w.set(bx, 1, bz, "brick_dark")
        w.set(bx, 2, bz, "fire")

    # Low front-right ruined pillar for silhouette depth
    w.fill(11, 1, 11, 11, 3, 11, "brick")
    w.set(11, 4, 11, "lantern")

    # Steel armor/blade marker stand on side
    w.set(4, 1, 9, "iron")
    w.set(9, 1, 4, "iron")

    return render_voxel_banner(
        w, 128, 80,
        origin_x=64, origin_y=34, scale_x=4, scale_y=2,
        sky_stops=[
            (0.0, hx("#1A162B")),
            (0.38, hx("#3D2745")),
            (0.72, hx("#873C40")),
            (1.0, hx("#C96543")),
        ],
        cloud_col=hx("#9C5257"),
        cloud_sh=hx("#542F42"),
        cloud_rects=[(6, 12, 22, 3), (94, 15, 24, 3)],
        ambient_tint=hx("#2B1F2E"),
        sun_strength=0.92,
        max_colors=48,
        stars=[(16, 6, hx("#D4C9DE")), (108, 7, hx("#D4C9DE"))],
    )


if __name__ == "__main__":
    import pathlib
    out = pathlib.Path("/tmp/voxel_check")
    out.mkdir(parents=True, exist_ok=True)
    b1 = build_survival_banner()
    b2 = build_skyblock_banner()
    b3 = build_kitpvp_banner()
    sheet = Image.new("RGBA", (128 * 3 + 16, 80 + 8), hx("#12151B"))
    sheet.paste(b1, (4, 4))
    sheet.paste(b2, (128 + 8, 4))
    sheet.paste(b3, (256 + 12, 4))
    sheet = sheet.resize((sheet.width * 3, sheet.height * 3), Image.Resampling.NEAREST)
    sheet.save(out / "banners_sheet.png")
    for name, im in [("survival", b1), ("skyblock", b2), ("kitpvp", b3)]:
        rgb_im = im.convert("RGB")
        n_cols = len(set(rgb_im.get_flattened_data() if hasattr(rgb_im, "get_flattened_data") else rgb_im.getdata()))
        print(f"{name}: {im.size}, colors={n_cols}")
