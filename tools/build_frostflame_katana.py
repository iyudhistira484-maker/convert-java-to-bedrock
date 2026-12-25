#!/usr/bin/env python3
"""
Procedural high-craft pixel-art generator for Celestia Weapons #1: Frostflame Katana.
Generates:
  - 8 smooth looping 64x64 -> 128x128 animated pixel-art frames (authentic curved frost-steel
    katana blade with crisp continuous dark outline, glowing cyan hamon runes, ornate winged
    tsuba, braided tsuka, and lush flowing multi-tone pixel-art blue soul-flames!)
  - Animated preview GIF + high-res showcase PNG (with authentic Minecraft first-person
    in-hand mockup, inventory GUI slot, tooltip, and 8-frame loop strip)
  - Java 1.21.11 Resource Pack (Celestia-Weapons-Java-v1.zip)
  - Bedrock Resource Pack (Celestia-Weapons-Bedrock-v1.mcpack) + Geyser v2 item mapping
"""
import json
import math
import os
import struct
import subprocess
import zipfile
import zlib

W = 64
H = 64
FRAMES = 8


class Canvas:
    def __init__(self, w=W, h=H, bg=(0, 0, 0, 0)):
        self.w = w
        self.h = h
        self.buf = [list(bg) for _ in range(w * h)]

    def get(self, x, y):
        if 0 <= x < self.w and 0 <= y < self.h:
            return self.buf[y * self.w + x]
        return [0, 0, 0, 0]

    def blend(self, x, y, col):
        if not (0 <= x < self.w and 0 <= y < self.h):
            return
        r, g, b, a = col
        if a <= 0:
            return
        i = y * self.w + x
        if a >= 255:
            self.buf[i] = [r, g, b, 255]
            return
        dr, dg, db, da = self.buf[i]
        sa = a / 255.0
        da_f = da / 255.0
        out_a = sa + da_f * (1.0 - sa)
        if out_a <= 1e-6:
            self.buf[i] = [0, 0, 0, 0]
            return
        out_r = int(round((r * sa + dr * da_f * (1.0 - sa)) / out_a))
        out_g = int(round((g * sa + dg * da_f * (1.0 - sa)) / out_a))
        out_b = int(round((b * sa + db * da_f * (1.0 - sa)) / out_a))
        self.buf[i] = [min(255, max(0, out_r)), min(255, max(0, out_g)), min(255, max(0, out_b)), min(255, int(round(out_a * 255)))]

    def set(self, x, y, col):
        if 0 <= x < self.w and 0 <= y < self.h:
            self.buf[y * self.w + x] = list(col)

    def scale_nn(self, factor):
        nw, nh = self.w * factor, self.h * factor
        c = Canvas(nw, nh)
        for y in range(nh):
            sy = y // factor
            for x in range(nw):
                sx = x // factor
                c.buf[y * nw + x] = list(self.buf[sy * self.w + sx])
        return c

    def scale_fit(self, nw, nh):
        c = Canvas(nw, nh)
        for y in range(nh):
            sy = min(self.h - 1, int(y * self.h / nh))
            for x in range(nw):
                sx = min(self.w - 1, int(x * self.w / nw))
                c.buf[y * nw + x] = list(self.buf[sy * self.w + sx])
        return c

    def paste(self, other, ox, oy):
        for y in range(other.h):
            ty = oy + y
            if 0 <= ty < self.h:
                for x in range(other.w):
                    tx = ox + x
                    if 0 <= tx < self.w:
                        p = other.buf[y * other.w + x]
                        if p[3] > 0:
                            self.blend(tx, ty, p)


def png_chunk(tag, data):
    return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)


def encode_png(canvas):
    raw = bytearray()
    for y in range(canvas.h):
        raw.append(0)
        for x in range(canvas.w):
            raw.extend(canvas.buf[y * canvas.w + x])
    ihdr = struct.pack(">IIBBBBB", canvas.w, canvas.h, 8, 6, 0, 0, 0)
    return (
        b"\x89PNG\r\n\x1a\n"
        + png_chunk(b"IHDR", ihdr)
        + png_chunk(b"IDAT", zlib.compress(bytes(raw), 9))
        + png_chunk(b"IEND", b"")
    )


def lerp_col(c1, c2, t):
    t = max(0.0, min(1.0, t))
    return (
        int(round(c1[0] + (c2[0] - c1[0]) * t)),
        int(round(c1[1] + (c2[1] - c1[1]) * t)),
        int(round(c1[2] + (c2[2] - c1[2]) * t)),
        int(round(c1[3] + (c2[3] - c1[3]) * t)),
    )


def hash2(a, b, seed=0):
    n = (a * 374761393 + b * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


# ---------------------------------------------------------------------------
# Authentic Curved Katana Geometry (strong sweeping diagonal silhouette!)
# ---------------------------------------------------------------------------
def blade_point(t):
    """t in [0, 1]: 0 at habaki collar (21, 43) -> 1 at curved razor tip (51, 10).
    Classic authentic Japanese sori (gentle elegant upward curve near tip)."""
    # Linear base from (21.0, 43.0) to (51.5, 10.5) + gentle sori curve
    x = 21.0 + 30.8 * t + 0.8 * (t ** 2)
    y = 43.0 - 33.4 * t + 2.1 * math.sin(t * math.pi) + 1.4 * (t ** 2)
    return x, y


def blade_tangent_normal(t):
    eps = 0.004
    x0, y0 = blade_point(max(0.0, t - eps))
    x1, y1 = blade_point(min(1.0, t + eps))
    dx, dy = x1 - x0, y1 - y0
    L = math.hypot(dx, dy) or 1.0
    tx, ty = dx / L, dy / L
    # nx, ny points down-right (cutting edge); -nx, -ny points up-left (spine)
    nx, ny = -ty, tx
    return tx, ty, nx, ny


def blade_bounds_u(t):
    """Generous, unmistakable curved katana width (spine to cutting edge)."""
    if t < 0.085:
        # Habaki collar
        return -2.6, 2.9
    if t < 0.84:
        k = (t - 0.085) / 0.755
        spine_w = 2.35 - 0.55 * k
        edge_w = 3.45 - 0.90 * k
        return -spine_w, edge_w
    # Kissaki (angled Japanese katana tip — sharp & iconic!)
    u = min(1.0, max(0.0, (t - 0.84) / 0.16))
    spine_w = max(0.15, 1.85 * ((1.0 - u) ** 0.58))
    edge_w = max(0.25, 2.60 * ((1.0 - u) ** 0.72))
    return -spine_w, edge_w


def handle_point(t):
    """t in [0, 1]: 0 inside tsuba (18.2, 45.2) -> 1 at kashira pommel (7.5, 56.2)."""
    x = 18.2 - 10.8 * t
    y = 45.2 + 11.2 * t
    return x, y


# ---------------------------------------------------------------------------
# Render one 64x64 frame of Frostflame Katana (crisp hand-crafted pixel art!)
# ---------------------------------------------------------------------------
def draw_frostflame_katana_frame(frame_idx):
    phase = (frame_idx / FRAMES) * 2.0 * math.pi
    c = Canvas(W, H)
    solid = [[False] * W for _ in range(H)]

    # Precompute nearest blade sample for every pixel once per frame
    px_t = [[0.0] * W for _ in range(H)]
    px_u = [[0.0] * W for _ in range(H)]
    px_s = [[0.0] * W for _ in range(H)]
    px_spine = [[0.0] * W for _ in range(H)]
    px_edge = [[0.0] * W for _ in range(H)]
    for y in range(H):
        for x in range(W):
            px, py = x + 0.5, y + 0.5
            best_sc = 999.0
            bt = 0.0
            bu = 0.0
            bs = 0.0
            for k in range(44):
                t = k / 43.0
                bx, by = blade_point(t)
                tx, ty, nx, ny = blade_tangent_normal(t)
                rx, ry = px - bx, py - by
                u = rx * nx + ry * ny
                s = rx * tx + ry * ty
                sc = math.hypot(u, s * 0.72)
                if sc < best_sc:
                    best_sc = sc
                    bt = t
                    bu = u
                    bs = s
            umin, umax = blade_bounds_u(bt)
            px_t[y][x] = bt
            px_u[y][x] = bu
            px_s[y][x] = bs
            px_spine[y][x] = umin
            px_edge[y][x] = umax

    # ------------------------------------------------------------------
    # 1. FLOWING, CONNECTED PIXEL-ART BLUE SOUL-FLAMES wrapping the katana!
    #    Continuous organic flame envelope with jagged rising pixel-art tongues!
    # ------------------------------------------------------------------
    flame_heat = [[0.0] * W for _ in range(H)]

    for y in range(H):
        for x in range(W):
            px, py = x + 0.5, y + 0.5
            bt = px_t[y][x]
            bu = px_u[y][x]
            bs = px_s[y][x]
            umin = px_spine[y][x]
            umax = px_edge[y][x]

            # Distance outside blade silhouette along spine (-u) and cutting edge (+u)
            dist_edge = bu - umax       # >0 outside cutting edge
            dist_spine = umin - bu      # >0 outside back spine

            # Check flame enveloping the blade (t from 0.04 to 1.05)
            heat = 0.0
            if 0.02 <= bt <= 1.06 and abs(bs) < 6.5:
                # Distance outside blade boundary (positive outside blade, negative inside)
                out_d = max(dist_edge, dist_spine, 0.0)
                if out_d < 9.5:
                    # Position along blade -> stronger flames mid-blade, near tip, and around guard
                    env = (
                        0.55
                        + 0.45 * math.sin(min(1.0, max(0.0, bt)) * math.pi)
                        + 0.55 * math.exp(-((bt - 0.08) / 0.14) ** 2)
                        + 0.65 * math.exp(-((bt - 0.94) / 0.15) ** 2)
                    )
                    # Asymmetric: bigger dancing flame plume rising off the cutting edge (+u) & tip, tighter off spine (-u)
                    side_scale = 1.28 if bu >= 0 else 0.92

                    # Multi-harmonic flowing fire turbulence moving smoothly UPWARD & TOWARD TIP!
                    # Seamless 8-frame periodic waves (rich flame presence on EVERY frame including frame 0!)
                    w_main = math.sin(phase * 2.0 - bt * 22.0 + (1.1 if bu >= 0 else 0.0) + 0.8)
                    w_fine = math.sin(phase * 3.0 - bt * 37.0 + out_d * 0.45 + 0.5)
                    w_curl = math.cos(phase * 2.0 - bt * 13.0 - out_d * 0.35 + (0.8 if bu >= 0 else -0.8))
                    # Jagged pixel-art flame tongues protruding outward!
                    tongue_wave = 0.58 + 0.28 * w_main + 0.16 * w_fine + 0.15 * w_curl
                    tongue_wave = max(0.24, tongue_wave)

                    # Flames also rise slightly upward (-y) in world space (buoyancy!)
                    bx, by = blade_point(bt)
                    up_rise = max(0.0, (by - py) * 0.32)
                    flame_reach = max(1.4, (4.9 * env * side_scale * tongue_wave) + up_rise)

                    if out_d < flame_reach:
                        # Organic jagged pixel modulation at the flame edge (seamless periodic hash across 8 frames!)
                        ph_i = frame_idx if frame_idx < 4 else (8 - frame_idx)
                        j = hash2(x + ph_i * 3, y + (11 if bu >= 0 else 29), 901)
                        raw_h = (1.0 - out_d / flame_reach) * (0.90 + 0.18 * j)
                        heat = max(heat, raw_h)

            # Roaring swirling flame plume bursting off the curved katana tip (kissaki)!
            tip_x, tip_y = blade_point(1.0)
            dx_tip = px - (tip_x + 0.8)
            dy_tip = py - (tip_y - 1.6)
            # Elongate slightly upward & forward along blade direction
            d_tip = math.hypot(dx_tip * 0.86, dy_tip * 0.68)
            if d_tip < 6.8:
                ang = math.atan2(dy_tip, dx_tip)
                tip_w = 0.76 + 0.24 * math.sin(phase * 3.0 + ang * 3.0) + 0.15 * math.cos(phase * 2.0 - ang * 2.0)
                r_tip = 5.6 * tip_w
                if d_tip < r_tip:
                    j = hash2(x + frame_idx * 7, y + 53, 313)
                    h_tip = (1.0 - d_tip / r_tip) * (0.94 + 0.18 * j)
                    heat = max(heat, h_tip)

            # Guard flame wisps curling around the winged tsuba
            dx_g = px - 19.0
            dy_g = py - 43.2
            d_g = math.hypot(dx_g * 0.85, dy_g * 0.75)
            if d_g < 6.2:
                ang_g = math.atan2(dy_g, dx_g)
                gw = 0.75 + 0.25 * math.sin(phase * 2.0 + ang_g * 2.0)
                if d_g < 5.2 * gw:
                    h_g = (1.0 - d_g / (5.2 * gw)) * 0.88
                    heat = max(heat, h_g)

            flame_heat[y][x] = heat

    # Render bold, crisp, layered pixel-art blue flames (with deep sapphire outer edge!)
    for y in range(H):
        for x in range(W):
            h = flame_heat[y][x]
            if h > 0.13:
                if h > 0.80:
                    col = (232, 253, 255, 250)  # incandescent white-blue core
                elif h > 0.60:
                    col = (98, 238, 255, 246)   # blazing cyan fire
                elif h > 0.42:
                    col = (28, 168, 255, 238)   # vivid electric blue
                elif h > 0.27:
                    col = (18, 108, 236, 222)   # royal sapphire flame
                elif h > 0.18:
                    col = (14, 72, 188, 195)    # deep cobalt outer flame body
                else:
                    col = (12, 44, 126, 138)    # crisp midnight-blue flame edge
                c.set(x, y, col)

    # Add crisp jagged upward-curling fire wisps breaking cleanly off the top of the flame silhouette!
    for k in range(12):
        t0 = 0.08 + (k / 11.0) * 0.88
        bx, by = blade_point(t0)
        tx, ty, nx, ny = blade_tangent_normal(t0)
        umin, umax = blade_bounds_u(t0)
        side = +1 if (k % 2 == 0) else -1
        u_cyc = (frame_idx / FRAMES + k * 0.19) % 1.0
        fade = math.sin(u_cyc * math.pi)
        if fade > 0.24:
            sgn = 1.0 if side > 0 else -1.0
            base_u = (umax if side > 0 else umin) + sgn * (1.2 + u_cyc * 4.8)
            # Curl upward (-y) and forward toward tip!
            wx = bx + nx * base_u + tx * (u_cyc * 3.4 + 1.0)
            wy = by + ny * base_u + ty * (u_cyc * 3.4) - u_cyc * 3.4 - 0.8
            ix, iy = int(round(wx - 0.5)), int(round(wy - 0.5))
            if 0 <= ix < W and 0 <= iy < H and not solid[iy][ix]:
                # 2-3 pixel jagged flame curl (like authentic pixel-art fire tongues!)
                col1 = lerp_col((18, 112, 240, 210), (196, 250, 255, 248), fade)
                c.blend(ix, iy, col1)
                if fade > 0.55:
                    c.blend(min(W - 1, ix + 1), max(0, iy - 1), (88, 232, 255, 230))
                if fade > 0.78:
                    c.blend(max(0, ix - 1), max(0, iy - 1), (235, 253, 255, 235))

    # ------------------------------------------------------------------
    # 2. Draw Ornate Braided Tsuka (Handle / Grip) with CRISP dark outline
    # ------------------------------------------------------------------
    handle_map = {}
    for y in range(H):
        for x in range(W):
            px, py = x + 0.5, y + 0.5
            best_d = 99.0
            best_t = 0.0
            best_u = 0.0
            dx, dy = -10.8, 11.2
            L = math.hypot(dx, dy)
            nx, ny = dy / L, -dx / L
            for k in range(34):
                t = k / 33.0
                hx, hy = handle_point(t)
                rx, ry = px - hx, py - hy
                d = math.hypot(rx, ry)
                if d < best_d:
                    best_d = d
                    best_t = t
                    best_u = rx * nx + ry * ny
            hw = 3.15 if best_t < 0.80 else 3.65
            if best_d <= hw + 0.92:
                handle_map[(x, y)] = (best_t, best_u, hw, best_d)

    for (x, y), (t, u, hw, d) in handle_map.items():
        if d > hw + 0.55:
            c.set(x, y, (5, 8, 18, 255))  # crisp dark outline
            solid[y][x] = True
        else:
            solid[y][x] = True
            if t >= 0.80:
                # Ornate Frost-Steel Kashira pommel + glowing sapphire drop!
                if t >= 0.89 and abs(u) < 1.65:
                    pulse = 0.5 + 0.5 * math.sin(phase * 2.0)
                    col = lerp_col((48, 204, 255, 255), (230, 253, 255, 255), pulse)
                elif u < 0.0:
                    col = (220, 246, 255, 255)
                elif u < 1.15:
                    col = (138, 192, 242, 255)
                else:
                    col = (46, 78, 132, 255)
            elif t < 0.13:
                # Fuchi metal collar below tsuba
                col = (206, 242, 255, 255) if (int(t * 32) % 2 == 0) else (68, 114, 178, 255)
            else:
                # Crisp braided frost-blue / silver Tsuka-ito wrap with bright glowing cyan diamond windows!
                seg = (t - 0.13) / 0.67 * 3.2
                seg_f = seg % 1.0
                in_diamond = (abs(u) * 0.65 + abs(seg_f - 0.5) * 1.75) < 1.05
                if in_diamond:
                    pulse = 0.5 + 0.5 * math.sin(phase * 2.0 + t * 5.5)
                    col = lerp_col((46, 204, 255, 255), (205, 253, 255, 255), pulse)
                else:
                    weave = ((t * 10.0 + u * 0.55) % 1.0)
                    if u > 1.85:
                        col = (34, 62, 116, 255)   # subtle lower-right edge shade
                    elif weave < 0.38:
                        col = (166, 218, 255, 255)  # bright frost-silver braid strand
                    elif weave < 0.72:
                        col = (84, 142, 212, 255)   # rich azure silk braid
                    else:
                        col = (44, 76, 138, 255)    # deep navy silk recess
            c.set(x, y, col)

    # ------------------------------------------------------------------
    # 3. Ornate Winged Tsuba (Frost-Blade Handguard + Glowing Sapphire Core + Twin Frost Horns!)
    # ------------------------------------------------------------------
    gx, gy = 18.6, 44.5
    tx0, ty0, nx0, ny0 = blade_tangent_normal(0.0)
    tsuba_cells = []
    for y in range(H):
        for x in range(W):
            px, py = x + 0.5, y + 0.5
            dx, dy = px - gx, py - gy
            along = dx * tx0 + dy * ty0
            across = dx * nx0 + dy * ny0
            # Wide ornate diamond-winged tsuba + twin curved forward horns!
            r_main = math.hypot(along / 2.5, across / 5.9)
            r_horn = (1.6 <= along <= 6.8 and 2.3 <= abs(across) <= 4.8 - (along - 1.6) * 0.36)
            if r_main <= 1.05 or r_horn:
                tsuba_cells.append((x, y, along, across, r_main, r_horn))
                solid[y][x] = True

    # First draw 1px crisp dark outline around entire tsuba silhouette!
    tsuba_set = {(x, y) for x, y, *_ in tsuba_cells}
    for x, y, along, across, r_main, r_horn in tsuba_cells:
        for ox in (-1, 0, 1):
            for oy in (-1, 0, 1):
                nx_p, ny_p = x + ox, y + oy
                if 0 <= nx_p < W and 0 <= ny_p < H and (nx_p, ny_p) not in tsuba_set:
                    c.set(nx_p, ny_p, (5, 8, 18, 255))
                    solid[ny_p][nx_p] = True

    for x, y, along, across, r_main, r_horn in tsuba_cells:
        if abs(along) < 1.25 and abs(across) < 1.45:
            # Glowing sapphire ice crystal core!
            pulse = 0.5 + 0.5 * math.sin(phase * 2.0)
            if abs(along) < 0.7 and abs(across) < 0.8:
                col = lerp_col((148, 248, 255, 255), (250, 255, 255, 255), pulse)
            else:
                col = lerp_col((12, 116, 232, 255), (56, 208, 255, 255), 1.0 - r_main)
            c.set(x, y, col)
        elif abs(along) < 1.95 and abs(across) < 2.5:
            col = (22, 42, 82, 255) if (along + across) > 0 else (62, 108, 174, 255)
            c.set(x, y, col)
        else:
            if along < -0.2 or (r_horn and along > 4.4):
                col = (228, 248, 255, 255)  # bright frost-silver edge
            elif abs(across) > 4.4:
                col = (132, 198, 252, 255)
            else:
                col = (40, 74, 138, 255)
            c.set(x, y, col)

    # ------------------------------------------------------------------
    # 4. Bold Curved Katana Blade (with GUARANTEED continuous crisp dark outline!)
    # ------------------------------------------------------------------
    gleam_pos = (frame_idx / FRAMES) * 1.25 - 0.12

    blade_cells = []
    for y in range(H):
        for x in range(W):
            t = px_t[y][x]
            u = px_u[y][x]
            s = px_s[y][x]
            umin = px_spine[y][x]
            umax = px_edge[y][x]
            # Strictly inside blade (margin 0.95 leaves a crisp 1px outline all around!)
            if t <= 0.99 and abs(s) <= 2.8 and (u >= umin + 0.92 and u <= umax - 0.92):
                blade_cells.append((x, y, t, u, umin, umax))
                solid[y][x] = True

    # Draw continuous 1px crisp dark outline around the ENTIRE katana blade!
    blade_set = {(x, y) for x, y, *_ in blade_cells}
    for x, y, t, u, umin, umax in blade_cells:
        for ox in (-1, 0, 1):
            for oy in (-1, 0, 1):
                nx_p, ny_p = x + ox, y + oy
                if 0 <= nx_p < W and 0 <= ny_p < H and (nx_p, ny_p) not in blade_set:
                    # Keep outline clean and dark midnight-navy so blade pops sharply against blue flames!
                    if u <= umax + 1.35 and u >= umin - 1.35:
                        c.set(nx_p, ny_p, (6, 10, 24, 255))
                        solid[ny_p][nx_p] = True

    # Shade the curved katana blade with rich metallic frost-steel bands + glowing cyan runes!
    for x, y, t, u, umin, umax in blade_cells:
        norm_u = (u - umin) / max(0.1, (umax - umin))  # 0 = back spine, 1 = razor cutting edge
        if t < 0.09:
            # Habaki metal collar
            if norm_u > 0.68:
                col = (198, 236, 255, 255)
            elif norm_u < 0.32:
                col = (40, 70, 124, 255)
            else:
                col = (132, 186, 232, 255)
        else:
            if norm_u < 0.28:
                # Deep midnight-blue shinogi-ji (spine ridge)
                col = (18, 34, 76, 255) if norm_u < 0.14 else (38, 70, 132, 255)
            elif norm_u < 0.47:
                # Frost-steel flat catching arctic light
                col = (78, 136, 204, 255)
            elif norm_u < 0.65:
                # Glowing Cyan Wavy Hamon + Arcane Frost Runes!
                rune_pulse = 0.5 + 0.5 * math.sin(phase * 2.0 - t * 11.0)
                hamon_wave = 0.54 + 0.08 * math.sin(t * 32.0 + phase * 2.0)
                rune_cell = (t - 0.16) * 4.8
                in_rune = (0.0 <= rune_cell <= 3.4) and (0.20 < (rune_cell % 1.0) < 0.80)
                if in_rune and abs(norm_u - 0.54) < 0.16:
                    sub = rune_cell % 1.0
                    if (0.35 < sub < 0.65) or (abs(norm_u - 0.54) < 0.05):
                        col = lerp_col((165, 252, 255, 255), (250, 255, 255, 255), rune_pulse)
                    else:
                        col = lerp_col((14, 152, 242, 255), (78, 228, 255, 255), rune_pulse)
                elif abs(norm_u - hamon_wave) < 0.09:
                    col = lerp_col((22, 158, 245, 255), (128, 242, 255, 255), rune_pulse)
                else:
                    col = (26, 114, 194, 255)
            elif norm_u < 0.84:
                # Luminous frost-silver blade body
                col = (188, 232, 255, 255)
            elif norm_u < 0.94:
                # Bright ice-white hardened edge
                col = (236, 250, 255, 255)
            else:
                # Pure white razor cutting edge
                col = (255, 255, 255, 255)

            # Sliding specular gleam along blade
            gleam_d = abs(t - gleam_pos)
            if gleam_d < 0.12 and norm_u > 0.34:
                g_str = (1.0 - gleam_d / 0.12) ** 1.5
                col = lerp_col(col, (255, 255, 255, 255), g_str * 0.88)

        c.set(x, y, col)

    # ------------------------------------------------------------------
    # 5. Crisp glowing cyan flame tongues curling OVER the blade edge (3D fire depth!)
    # ------------------------------------------------------------------
    for k in range(8):
        t = 0.14 + (k / 7.0) * 0.80
        bx, by = blade_point(t)
        tx, ty, nx, ny = blade_tangent_normal(t)
        _, umax = blade_bounds_u(t)
        u_cyc = (frame_idx / FRAMES + k * 0.16) % 1.0
        life = math.sin(u_cyc * math.pi)
        if life > 0.30:
            fx = bx + nx * (umax - 0.1 + u_cyc * 2.8) + tx * (u_cyc * 2.2)
            fy = by + ny * (umax - 0.1 + u_cyc * 2.8) + ty * (u_cyc * 2.2) - u_cyc * 2.2
            ix, iy = int(round(fx - 0.5)), int(round(fy - 0.5))
            if 0 <= ix < W and 0 <= iy < H:
                col = lerp_col((24, 158, 255, 195), (236, 254, 255, 248), life)
                c.blend(ix, iy, col)
                if life > 0.72 and 0 <= ix + 1 < W and 0 <= iy - 1 >= 0:
                    c.blend(ix + 1, iy - 1, (246, 255, 255, 238))

    # ------------------------------------------------------------------
    # 6. Detached Rising Blue Embers & Pixel-Art Frost Sparkles (seamless 8-frame loop!)
    # ------------------------------------------------------------------
    sparks = [
        (0.16, +1, 0.00, 4.8),
        (0.28, -1, 0.25, 5.2),
        (0.41, +1, 0.12, 5.8),
        (0.54, -1, 0.50, 5.0),
        (0.67, +1, 0.37, 6.0),
        (0.78, -1, 0.62, 4.8),
        (0.90, +1, 0.18, 4.6),
        (0.97, -1, 0.80, 4.4),
        (0.23, +1, 0.74, 6.4),
        (0.58, +1, 0.88, 5.5),
        (0.04, -1, 0.42, 4.4),
    ]
    for t0, side, offset, max_out in sparks:
        u = (frame_idx / FRAMES + offset) % 1.0
        bx, by = blade_point(t0)
        tx, ty, nx, ny = blade_tangent_normal(t0)
        sgn = 1.0 if side > 0 else -1.0
        px = bx + nx * sgn * (3.2 + u * max_out) + tx * (u * 3.8)
        py = by + ny * sgn * (3.2 + u * max_out) + ty * (u * 2.8) - u * 5.2
        ix, iy = int(round(px - 0.5)), int(round(py - 0.5))
        fade = math.sin(u * math.pi)
        if 0 <= ix < W and 0 <= iy < H and fade > 0.22:
            if fade > 0.74:
                c.set(ix, iy, (246, 255, 255, 255))
                for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    if 0 <= ix + ox < W and 0 <= iy + oy < H and not solid[iy + oy][ix + ox]:
                        c.blend(ix + ox, iy + oy, (64, 214, 255, 205))
            else:
                c.blend(ix, iy, (84, 220, 255, int(235 * fade)))

    # Crisp tiny frost-star gleams on peak frames
    star = math.sin(phase * 2.0)
    if star > 0.38:
        for sx, sy in ((47, 11), (15, 39)):
            if 0 <= sx < W and 0 <= sy < H and not solid[sy][sx]:
                c.set(sx, sy, (255, 255, 255, 255))
                for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    if 0 <= sx + ox < W and 0 <= sy + oy < H and not solid[sy + oy][sx + ox]:
                        c.blend(sx + ox, sy + oy, (118, 244, 255, int(195 * star)))

    return c


# ---------------------------------------------------------------------------
# Crisp 5x7 Pixel Bitmap Font
# ---------------------------------------------------------------------------
FONT_5X7 = {
    'A': ["01110", "10001", "10001", "11111", "10001", "10001", "10001"],
    'B': ["11110", "10001", "10001", "11110", "10001", "10001", "11110"],
    'C': ["01110", "10001", "10000", "10000", "10000", "10001", "01110"],
    'D': ["11100", "10010", "10001", "10001", "10001", "10010", "11100"],
    'E': ["11111", "10000", "10000", "11110", "10000", "10000", "11111"],
    'F': ["11111", "10000", "10000", "11110", "10000", "10000", "10000"],
    'G': ["01110", "10001", "10000", "10111", "10001", "10001", "01110"],
    'H': ["10001", "10001", "10001", "11111", "10001", "10001", "10001"],
    'I': ["11111", "00100", "00100", "00100", "00100", "00100", "11111"],
    'J': ["00111", "00010", "00010", "00010", "10010", "10010", "01100"],
    'K': ["10001", "10010", "10100", "11000", "10100", "10010", "10001"],
    'L': ["10000", "10000", "10000", "10000", "10000", "10000", "11111"],
    'M': ["10001", "11011", "10101", "10101", "10001", "10001", "10001"],
    'N': ["10001", "11001", "10101", "10011", "10001", "10001", "10001"],
    'O': ["01110", "10001", "10001", "10001", "10001", "10001", "01110"],
    'P': ["11110", "10001", "10001", "11110", "10000", "10000", "10000"],
    'Q': ["01110", "10001", "10001", "10001", "10101", "10010", "01101"],
    'R': ["11110", "10001", "10001", "11110", "10100", "10010", "10001"],
    'S': ["01111", "10000", "10000", "01110", "00001", "00001", "11110"],
    'T': ["11111", "00100", "00100", "00100", "00100", "00100", "00100"],
    'U': ["10001", "10001", "10001", "10001", "10001", "10001", "01110"],
    'V': ["10001", "10001", "10001", "10001", "10001", "01010", "00100"],
    'W': ["10001", "10001", "10001", "10101", "10101", "11011", "10001"],
    'X': ["10001", "10001", "01010", "00100", "01010", "10001", "10001"],
    'Y': ["10001", "10001", "01010", "00100", "00100", "00100", "00100"],
    'Z': ["11111", "00001", "00010", "00100", "01000", "10000", "11111"],
    '0': ["01110", "10001", "10011", "10101", "11001", "10001", "01110"],
    '1': ["00100", "01100", "00100", "00100", "00100", "00100", "01110"],
    '2': ["01110", "10001", "00001", "00110", "01000", "10000", "11111"],
    '3': ["11110", "00001", "00001", "01110", "00001", "00001", "11110"],
    '4': ["00010", "00110", "01010", "10010", "11111", "00010", "00010"],
    '5': ["11111", "10000", "11110", "00001", "00001", "10001", "01110"],
    '6': ["01110", "10000", "11110", "10001", "10001", "10001", "01110"],
    '7': ["11111", "00001", "00010", "00100", "01000", "01000", "01000"],
    '8': ["01110", "10001", "10001", "01110", "10001", "10001", "01110"],
    '9': ["01110", "10001", "10001", "01111", "00001", "00001", "01110"],
    '-': ["00000", "00000", "00000", "11111", "00000", "00000", "00000"],
    '+': ["00000", "00100", "00100", "11111", "00100", "00100", "00000"],
    ':': ["00000", "00100", "00100", "00000", "00100", "00100", "00000"],
    '.': ["00000", "00000", "00000", "00000", "00000", "01100", "01100"],
    '(': ["00010", "00100", "01000", "01000", "01000", "00100", "00010"],
    ')': ["01000", "00100", "00010", "00010", "00010", "00100", "01000"],
    '/': ["00001", "00010", "00010", "00100", "01000", "01000", "10000"],
    ' ': ["00000", "00000", "00000", "00000", "00000", "00000", "00000"],
}


def draw_text(canvas, x0, y0, text, scale=1, col=(240, 248, 255, 255)):
    cx = x0
    for ch in text.upper():
        g = FONT_5X7.get(ch, FONT_5X7[' '])
        for r, row in enumerate(g):
            for ci, bit in enumerate(row):
                if bit == '1':
                    for dy in range(scale):
                        for dx in range(scale):
                            canvas.set(cx + ci * scale + dx, y0 + r * scale + dy, col)
        cx += 6 * scale


def draw_fantasy_bg(w, h):
    c = Canvas(w, h, (13, 15, 26, 255))
    for y in range(h):
        ty = y / max(1, h - 1)
        for x in range(w):
            tx = x / max(1, w - 1)
            vign = math.hypot(tx - 0.5, ty - 0.45) * 1.4
            r = int(22 + 34 * (1 - vign) * (1 - ty * 0.6))
            g = int(16 + 18 * (1 - vign))
            b = int(32 + 44 * (1 - vign))
            c.set(x, y, (max(10, r), max(10, g), max(18, b), 255))
    border = (145, 34, 42, 255)
    border_hi = (228, 172, 78, 255)
    border_dk = (62, 16, 26, 255)
    for x in range(6, w - 6):
        c.set(x, 6, border)
        c.set(x, 7, border_dk)
        c.set(x, h - 8, border_dk)
        c.set(x, h - 7, border)
    for y in range(6, h - 6):
        c.set(6, y, border)
        c.set(7, y, border_dk)
        c.set(w - 8, y, border_dk)
        c.set(w - 7, y, border)
    for cx, cy, sx, sy in [(6, 6, 1, 1), (w - 7, 6, -1, 1), (6, h - 7, 1, -1), (w - 7, h - 7, -1, -1)]:
        for d in range(10):
            c.set(cx + sx * d, cy, border_hi if d < 4 else border)
            c.set(cx, cy + sy * d, border_hi if d < 4 else border)
    return c


def draw_mc_inventory_slot(canvas, x0, y0, size=72, katana_64=None):
    """Authentic Minecraft inventory slot with clean padding."""
    for y in range(size):
        for x in range(size):
            if x < 2 or y < 2:
                col = (22, 22, 26, 255)
            elif x >= size - 2 or y >= size - 2:
                col = (118, 122, 132, 255)
            elif x == 2 or y == 2:
                col = (46, 48, 56, 255)
            else:
                col = (34, 36, 44, 255)
            canvas.set(x0 + x, y0 + y, col)
    if katana_64:
        fitted = katana_64.scale_fit(58, 58)
        canvas.paste(fitted, x0 + 7, y0 + 7)


def draw_mc_hand_scene(canvas, x0, y0, bw, bh, katana_64):
    """Crisp Minecraft first-person scene: sky, blocky clouds, grass/dirt, stone brick, Steve arm gripping katana!"""
    for y in range(bh):
        ty = y / bh
        for x in range(bw):
            if x < 2 or y < 2 or x >= bw - 2 or y >= bh - 2:
                r, g, b = 28, 32, 46
            elif ty < 0.68:
                r = int(98 + 56 * (ty / 0.68))
                g = int(158 + 44 * (ty / 0.68))
                b = 248
                # Classic blocky Minecraft cloud
                if (18 <= x <= 92 and 16 <= y <= 26) or (28 <= x <= 74 and 10 <= y <= 16):
                    r, g, b = 242, 248, 255
            elif ty < 0.78:
                # Grass block top pixels
                gshade = ((x // 4) + (y // 2)) % 3
                r, g, b = 74 - gshade * 8, 138 - gshade * 10, 54 - gshade * 4
            else:
                # Dirt block pixels
                n = ((x * 7 + y * 13) % 5)
                r, g, b = 118 - n * 7, 84 - n * 5, 56 - n * 4
            canvas.set(x0 + x, y0 + y, (r, g, b, 255))

    # Small Minecraft stone-brick pillar on left background for unmistakable MC vibe!
    for y in range(42, 96):
        for x in range(18, 54):
            brick_row = y // 10
            mortar = (y % 10 == 0) or ((x + (8 if brick_row % 2 else 0)) % 16 == 0)
            if mortar:
                col = (92, 96, 102, 255)
            else:
                n = (x * 5 + y * 3) % 4
                col = (134 + n * 6, 138 + n * 6, 144 + n * 6, 255)
            canvas.set(x0 + x, y0 + y, col)

    # Draw katana FIRST (so fist wraps naturally around the lower grip!)
    # Grip bottom-left is around (11, 53) of the 64x64 image -> at 2x scale (128x128), grip center is at (+22, +102)
    kx, ky = x0 + bw - 134, y0 + bh - 116
    k_sc = katana_64.scale_nn(2)
    canvas.paste(k_sc, kx, ky)

    # Blocky Minecraft player forearm extending from bottom-right directly to the katana grip!
    gx_h, gy_h = kx + 22, ky + 104
    for y in range(bh):
        for x in range(bw):
            if x < 2 or y < 2 or x >= bw - 2 or y >= bh - 2:
                continue
            # Diagonal arm line from fist (gx_h - x0, gy_h - y0) down-right to bottom-right corner
            lx = x - (gx_h - x0)
            ly = y - (gy_h - y0)
            # Vector along arm: (+1.0, +0.75)
            along = lx * 0.8 + ly * 0.6
            perp = abs(-lx * 0.6 + ly * 0.8)
            if -4 <= along <= 66 and perp <= 15:
                if along < 2 or perp >= 14:
                    col = (92, 66, 52, 255) if along < 24 else (18, 58, 68, 255)  # crisp outline
                elif along < 24:
                    # Hand skin gripping the handle
                    if perp <= 5:
                        col = (224, 176, 142, 255)  # top highlight
                    elif perp <= 11:
                        col = (194, 144, 114, 255)  # mid skin
                    else:
                        col = (152, 108, 84, 255)   # lower skin shade
                else:
                    # Teal Minecraft tunic sleeve
                    if along == 24:
                        col = (72, 174, 188, 255)
                    elif perp <= 6:
                        col = (46, 142, 156, 255)
                    elif perp <= 11:
                        col = (34, 112, 128, 255)
                    else:
                        col = (22, 78, 92, 255)
                canvas.set(x0 + x, y0 + y, col)

    # Overlay front knuckle pixels right over the katana handle so it looks truly GRIPPED!
    for dy in range(-3, 8):
        for dx in range(-2, 10):
            if (dx + dy) >= -3 and (dx + dy) <= 6:
                canvas.set(gx_h + dx, gy_h + dy, (206, 156, 124, 255) if dy < 2 else (166, 118, 92, 255))


def main():
    out_dir = "deliverables/frostflame-katana-assets"
    os.makedirs(out_dir, exist_ok=True)

    # 1. Generate 8 animated frames (64x64 -> 128x128 crisp nearest-neighbor!)
    frames_64 = [draw_frostflame_katana_frame(i) for i in range(FRAMES)]
    frames_128 = [f.scale_nn(2) for f in frames_64]

    for i, f128 in enumerate(frames_128):
        with open(os.path.join(out_dir, f"frostflame_katana_f{i}.png"), "wb") as fp:
            fp.write(encode_png(f128))

    # Java vertical animated texture strip (128 x 1024 = 8 frames)
    strip = Canvas(128, 128 * FRAMES)
    for i, f128 in enumerate(frames_128):
        for y in range(128):
            for x in range(128):
                strip.buf[(i * 128 + y) * 128 + x] = list(f128.buf[y * 128 + x])
    with open(os.path.join(out_dir, "frostflame_katana_strip.png"), "wb") as fp:
        fp.write(encode_png(strip))

    with open(os.path.join(out_dir, "frostflame_katana_icon.png"), "wb") as fp:
        fp.write(encode_png(frames_128[0]))

    # ------------------------------------------------------------------
    # 2. Build Gorgeous Animated Preview GIF + Static Showcase Sheet!
    # ------------------------------------------------------------------
    PW, PH = 600, 440
    gif_frame_paths = []
    for i in range(FRAMES):
        stage = draw_fantasy_bg(PW, PH)
        draw_text(stage, 178, 20, "CELESTIA WEAPONS #1", scale=2, col=(232, 178, 82, 255))
        draw_text(stage, 122, 42, "FROSTFLAME KATANA", scale=3, col=(112, 232, 255, 255))
        draw_text(stage, 166, 72, "ANIMATED HYBRID WEAPON", scale=2, col=(224, 236, 248, 255))

        # Left hero aura + 4x animated Frostflame Katana
        for y in range(106, 378):
            for x in range(22, 266):
                dx = (x - 144) / 118.0
                dy = (y - 242) / 124.0
                d = math.hypot(dx, dy)
                if d < 1.0:
                    pulse = 0.82 + 0.18 * math.sin((i / FRAMES) * 2 * math.pi)
                    a = int(64 * ((1.0 - d) ** 1.8) * pulse)
                    stage.blend(x, y, (20, 130, 255, a))

        hero = frames_64[i].scale_nn(4)  # 256x256
        stage.paste(hero, 16, 110)

        # Right top: Minecraft Inventory Slot + Tooltip Mockup
        draw_text(stage, 290, 112, "INVENTORY / GUI", scale=1, col=(184, 208, 236, 255))
        draw_mc_inventory_slot(stage, 290, 128, size=72, katana_64=frames_64[i])

        tx0, ty0, tw, th = 372, 128, 206, 72
        for y in range(th):
            for x in range(tw):
                if x == 0 or y == 0 or x == tw - 1 or y == th - 1:
                    col = (86, 36, 168, 255)
                elif x == 1 or y == 1 or x == tw - 2 or y == th - 2:
                    col = (22, 10, 42, 255)
                else:
                    col = (16, 8, 28, 240)
                stage.set(tx0 + x, ty0 + y, col)
        draw_text(stage, tx0 + 12, ty0 + 11, "FROSTFLAME KATANA", scale=1, col=(85, 232, 255, 255))
        draw_text(stage, tx0 + 12, ty0 + 25, "+8 ATTACK DAMAGE", scale=1, col=(176, 186, 204, 255))
        draw_text(stage, tx0 + 12, ty0 + 39, "FROSTBITE + NOVA", scale=1, col=(96, 214, 255, 255))
        draw_text(stage, tx0 + 12, ty0 + 53, "ANIMATED BLUE FLAME", scale=1, col=(204, 148, 255, 255))

        # Right middle: In-Hand Minecraft First-Person Mockup
        draw_text(stage, 290, 214, "IN-HAND VIEW (JAVA + BEDROCK)", scale=1, col=(184, 208, 236, 255))
        draw_mc_hand_scene(stage, 290, 228, 288, 128, frames_64[i])

        # Bottom right: All 8 animation frames strip with active highlight!
        draw_text(stage, 290, 368, "8-FRAME FLAME LOOP", scale=1, col=(184, 208, 236, 255))
        for fi in range(FRAMES):
            fx0 = 290 + fi * 36
            fy0 = 382
            border_c = (80, 232, 255, 255) if fi == i else (54, 62, 84, 255)
            for y in range(32):
                for x in range(32):
                    if x == 0 or y == 0 or x == 31 or y == 31:
                        stage.set(fx0 + x, fy0 + y, border_c)
                    else:
                        stage.set(fx0 + x, fy0 + y, (24, 28, 42, 255))
            mini = frames_64[fi]
            for y in range(28):
                for x in range(28):
                    p = mini.get(int(x * 64 / 28), int(y * 64 / 28))
                    if p[3] > 0:
                        stage.blend(fx0 + 2 + x, fy0 + 2 + y, p)

        fpath = os.path.join(out_dir, f"preview_stage_{i}.png")
        with open(fpath, "wb") as fp:
            fp.write(encode_png(stage))
        gif_frame_paths.append(fpath)

    gif_path = "deliverables/frostflame-katana-PREVIEW.gif"
    subprocess.run(
        ["convert", "-delay", "10", "-loop", "0", "-dispose", "background", *gif_frame_paths, "-layers", "Optimize", gif_path],
        check=True,
    )
    subprocess.run(["cp", gif_frame_paths[2], "deliverables/frostflame-katana-SHOWCASE.png"], check=True)

    strip_view = Canvas(128 * 4, 128 * 2, (16, 18, 30, 255))
    for i in range(FRAMES):
        strip_view.paste(frames_128[i], (i % 4) * 128, (i // 4) * 128)
    with open("deliverables/frostflame-katana-8FRAMES.png", "wb") as fp:
        fp.write(encode_png(strip_view))

    # ------------------------------------------------------------------
    # 3. Build Java 1.21.11 Resource Pack (Celestia-Weapons-Java-v1.zip)
    # ------------------------------------------------------------------
    java_zip = "deliverables/Celestia-Weapons-Java-v1.zip"
    pack_mcmeta = {
        "pack": {
            "description": "Celestia Weapons v1: Frostflame Katana (Animated Blue Soul-Flame, Java 1.21-1.21.11)",
            "pack_format": 46,
            "supported_formats": [34, 75],
            "min_format": [34, 0],
            "max_format": 75,
        },
        "overlays": {
            "entries": [
                {
                    "directory": "overlay_1_21_0_3",
                    "formats": [34, 42],
                    "min_format": [34, 0],
                    "max_format": 42,
                }
            ]
        },
    }

    iron_sword_1_21_4 = {
        "model": {
            "type": "minecraft:range_dispatch",
            "property": "minecraft:custom_model_data",
            "fallback": {
                "type": "minecraft:model",
                "model": "minecraft:item/iron_sword",
            },
            "entries": [
                {
                    "threshold": 60001,
                    "model": {
                        "type": "minecraft:model",
                        "model": "celestia_weapons:item/frostflame_katana",
                    },
                }
            ],
        }
    }

    iron_sword_legacy = {
        "parent": "minecraft:item/handheld",
        "textures": {"layer0": "minecraft:item/iron_sword"},
        "overrides": [
            {"predicate": {"custom_model_data": 60001}, "model": "celestia_weapons:item/frostflame_katana"}
        ],
    }

    katana_java_model = {
        "parent": "minecraft:item/handheld",
        "gui_light": "front",
        "textures": {
            "layer0": "celestia_weapons:item/frostflame_katana",
        },
        "display": {
            "thirdperson_righthand": {
                "rotation": [0, -90, 46],
                "translation": [0, 3.2, 0.4],
                "scale": [1.12, 1.12, 1.12],
            },
            "thirdperson_lefthand": {
                "rotation": [0, 90, -46],
                "translation": [0, 3.2, 0.4],
                "scale": [1.12, 1.12, 1.12],
            },
            "firstperson_righthand": {
                "rotation": [-12, -82, 30],
                "translation": [1.13, 3.2, 1.13],
                "scale": [1.15, 1.15, 1.15],
            },
            "firstperson_lefthand": {
                "rotation": [-12, 82, -30],
                "translation": [1.13, 3.2, 1.13],
                "scale": [1.15, 1.15, 1.15],
            },
            "gui": {
                "rotation": [0, 0, 0],
                "translation": [0, 0, 0],
                "scale": [1.02, 1.02, 1.02],
            },
            "ground": {
                "rotation": [0, 0, 0],
                "translation": [0, 2.0, 0],
                "scale": [0.85, 0.85, 0.85],
            },
            "fixed": {
                "rotation": [0, 180, 0],
                "translation": [0, 0, 0],
                "scale": [1.0, 1.0, 1.0],
            },
        },
    }

    mcmeta_anim = {"animation": {"frametime": 2, "interpolate": True}}

    with zipfile.ZipFile(java_zip, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("pack.mcmeta", json.dumps(pack_mcmeta, indent=2))
        z.writestr("assets/minecraft/items/iron_sword.json", json.dumps(iron_sword_1_21_4, indent=2))
        z.writestr("overlay_1_21_0_3/assets/minecraft/models/item/iron_sword.json", json.dumps(iron_sword_legacy, indent=2))
        z.writestr("assets/celestia_weapons/models/item/frostflame_katana.json", json.dumps(katana_java_model, indent=2))
        z.writestr("assets/celestia_weapons/textures/item/frostflame_katana.png.mcmeta", json.dumps(mcmeta_anim, indent=2))
        z.write(os.path.join(out_dir, "frostflame_katana_strip.png"), "assets/celestia_weapons/textures/item/frostflame_katana.png")

    # ------------------------------------------------------------------
    # 4. Build Bedrock Resource Pack (Celestia-Weapons-Bedrock-v1.mcpack)
    #    + Geyser v2 Custom Item Mapping (celestia_weapons_v2_ITEMS.json)
    # ------------------------------------------------------------------
    bedrock_pack = "deliverables/Celestia-Weapons-Bedrock-v1.mcpack"
    manifest = {
        "format_version": 2,
        "header": {
            "name": "Celestia Weapons v1: Frostflame Katana",
            "description": "Animated Hybrid Frostflame Katana custom weapon for Bedrock (Geyser custom item + 8-frame held flame animation).",
            "uuid": "4c9e7b21-3f6a-4e82-9b14-7d5c2a91f301",
            "version": [1, 0, 0],
            "min_engine_version": [1, 21, 0],
        },
        "modules": [
            {
                "type": "resources",
                "uuid": "8a1d4c32-5e7b-4f93-a025-1e6d3b82c412",
                "version": [1, 0, 0],
            }
        ],
    }

    item_texture = {
        "resource_pack_name": "celestia_weapons",
        "texture_name": "atlas.items",
        "texture_data": {
            "celestia_weapon_frostflame_katana": {
                "textures": "textures/items/weapons/frostflame_katana"
            },
            **{
                f"celestia_weapon_frostflame_katana_f{i}": {
                    "textures": f"textures/items/weapons/frostflame_katana_f{i}"
                }
                for i in range(FRAMES)
            },
        },
    }

    katana_geo = {
        "format_version": "1.12.0",
        "minecraft:geometry": [
            {
                "description": {
                    "identifier": "geometry.celestia.weapon_frostflame_katana",
                    "texture_width": 128,
                    "texture_height": 128,
                    "visible_bounds_width": 4.0,
                    "visible_bounds_height": 4.0,
                    "visible_bounds_offset": [0, 0.8, 0],
                },
                "bones": [
                    {
                        "name": "root",
                        "pivot": [0, 0, 0],
                    },
                    {
                        "name": "katana_blade",
                        "parent": "root",
                        "pivot": [0, 2, 0],
                        "cubes": [
                            {
                                "origin": [-6.0, -2.0, -0.35],
                                "size": [12.0, 12.0, 0.7],
                                "uv": {
                                    "north": {"uv": [0, 0], "uv_size": [128, 128]},
                                    "south": {"uv": [128, 0], "uv_size": [-128, 128]},
                                    "east": {"uv": [0, 0], "uv_size": [4, 128]},
                                    "west": {"uv": [0, 0], "uv_size": [4, 128]},
                                    "up": {"uv": [0, 0], "uv_size": [128, 4]},
                                    "down": {"uv": [0, 0], "uv_size": [128, 4]},
                                },
                            }
                        ],
                    },
                ],
            }
        ],
    }

    render_controllers = {
        "format_version": "1.8.0",
        "render_controllers": {
            "controller.render.celestia_weapon_frostflame_katana": {
                "arrays": {
                    "textures": {
                        "array.flame_frames": [f"Texture.f{i}" for i in range(FRAMES)]
                    }
                },
                "geometry": "Geometry.default",
                "materials": [
                    {
                        "*": "query.is_enchanted ? Material.enchanted : Material.default"
                    }
                ],
                "textures": [
                    "array.flame_frames[math.mod(math.floor(query.time_stamp * 10.0), 8.0)]",
                    "Texture.enchanted",
                ],
            }
        },
    }

    katana_attachable = {
        "format_version": "1.10.0",
        "minecraft:attachable": {
            "description": {
                "identifier": "celestia_weapon:frostflame_katana",
                "materials": {
                    "default": "entity_alphatest",
                    "enchanted": "entity_alphatest_glint",
                },
                "textures": {
                    "default": "textures/items/weapons/frostflame_katana",
                    "enchanted": "textures/misc/enchanted_item_glint",
                    **{f"f{i}": f"textures/items/weapons/frostflame_katana_f{i}" for i in range(FRAMES)},
                },
                "geometry": {
                    "default": "geometry.celestia.weapon_frostflame_katana",
                },
                "animations": {
                    "wield": "animation.celestia_weapon.frostflame_katana.wield",
                },
                "scripts": {
                    "animate": [
                        {"wield": "q.is_first_person || !q.is_first_person"}
                    ],
                },
                "render_controllers": [
                    "controller.render.celestia_weapon_frostflame_katana"
                ],
                "item": {
                    "celestia_weapon:frostflame_katana": "query.owner_identifier == 'minecraft:player'"
                },
            }
        },
    }

    katana_animations = {
        "format_version": "1.8.0",
        "animations": {
            "animation.celestia_weapon.frostflame_katana.wield": {
                "loop": True,
                "bones": {
                    "katana_blade": {
                        "rotation": [
                            "q.is_first_person ? -58.0 : 18.0",
                            "q.is_first_person ? 42.0 : -90.0",
                            "q.is_first_person ? -16.0 : 34.0",
                        ],
                        "position": [
                            "q.is_first_person ? -2.6 : -0.4",
                            "q.is_first_person ? 3.2 : 4.2",
                            "q.is_first_person ? -1.2 : -2.2",
                        ],
                        "scale": [
                            "q.is_first_person ? 0.92 : 0.85",
                            "q.is_first_person ? 0.92 : 0.85",
                            "q.is_first_person ? 0.92 : 0.85",
                        ],
                    }
                },
            }
        },
    }

    with zipfile.ZipFile(bedrock_pack, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("manifest.json", json.dumps(manifest, indent=2))
        z.write(os.path.join(out_dir, "frostflame_katana_icon.png"), "pack_icon.png")
        z.writestr("textures/item_texture.json", json.dumps(item_texture, indent=2))
        z.write(os.path.join(out_dir, "frostflame_katana_icon.png"), "textures/items/weapons/frostflame_katana.png")
        for i in range(FRAMES):
            z.write(os.path.join(out_dir, f"frostflame_katana_f{i}.png"), f"textures/items/weapons/frostflame_katana_f{i}.png")
        z.writestr("models/entity/weapons/frostflame_katana.geo.json", json.dumps(katana_geo, indent=2))
        z.writestr("render_controllers/weapons.render_controllers.json", json.dumps(render_controllers, indent=2))
        z.writestr("attachables/frostflame_katana.attachable.json", json.dumps(katana_attachable, indent=2))
        z.writestr("animations/celestia_weapons.animation.json", json.dumps(katana_animations, indent=2))

    geyser_mapping = {
        "format_version": 2,
        "items": {
            "minecraft:iron_sword": [
                {
                    "type": "legacy",
                    "custom_model_data": 60001,
                    "bedrock_identifier": "celestia_weapon:frostflame_katana",
                    "display_name": "Frostflame Katana",
                    "bedrock_options": {
                        "icon": "celestia_weapon_frostflame_katana",
                        "allow_offhand": False,
                        "display_handheld": True,
                        "creative_category": "equipment",
                        "creative_group": "itemGroup.name.sword",
                    },
                    "components": {
                        "minecraft:max_stack_size": 1,
                        "minecraft:enchantable": {
                            "value": 15,
                            "slot": "sword",
                        },
                    },
                }
            ]
        },
    }
    with open("deliverables/celestia_weapons_v2_ITEMS.json", "w", encoding="utf-8") as fp:
        json.dump(geyser_mapping, fp, indent=2)

    print("Built upgraded Frostflame Katana packs & previews successfully!")


if __name__ == "__main__":
    main()
