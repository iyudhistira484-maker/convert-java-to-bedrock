"""
CelestiaUI v2.0.0 — Warm Charcoal & Brass Editorial Pixel-Art Banners.

Strict 1:1 integer pixel art (zero blur, zero anti-aliasing, zero neon Tailwind colors).
Every scene uses a restrained, desaturated, warm-harmonized palette and settles
cleanly into the matte charcoal card surface (#181613) at its bottom edge.
"""
import math
from PIL import Image, ImageDraw

CLEAR = (0, 0, 0, 0)
CARD_BG = (0x18, 0x16, 0x13)


def hx(s, a=255):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def _blend(c1, c2, t):
    t = max(0.0, min(1.0, t))
    return (
        int(c1[0] + (c2[0] - c1[0]) * t),
        int(c1[1] + (c2[1] - c1[1]) * t),
        int(c1[2] + (c2[2] - c1[2]) * t),
        255,
    )


def _sky_smooth_bands(px, w, y0, y1, stops, checker_seam=False):
    """Clean horizontal pixel-art sky gradient (zero noisy woven stripes)."""
    span = max(1, y1 - y0)
    n = len(stops)
    for y in range(y0, y1):
        t = (y - y0) / max(1, span - 1) * (n - 1)
        i = min(n - 2, int(t))
        f = t - i
        if checker_seam:
            c = stops[i]
            nxt = stops[i + 1]
            # 3 discrete crisp levels inside each stop
            if f < 0.35:
                for x in range(w):
                    px[x, y] = c
            elif f < 0.65:
                mid = _blend(c, nxt, 0.5)
                for x in range(w):
                    px[x, y] = mid
            else:
                for x in range(w):
                    px[x, y] = nxt
        else:
            col = _blend(stops[i], stops[i + 1], f)
            for x in range(w):
                px[x, y] = col


def _ridge(px, w, h, pts, col, rim=None, sub=None):
    """Fill a clean silhouette ridge from normalized (x, y) keypoints."""
    kp = [(int(rx * (w - 1)), int(ry * (h - 1))) for rx, ry in pts]
    for x in range(w):
        ry = kp[-1][1]
        for i in range(len(kp) - 1):
            x0, y0 = kp[i]
            x1, y1 = kp[i + 1]
            if x0 <= x <= x1:
                t = (x - x0) / max(1, x1 - x0)
                ry = int(round(y0 + (y1 - y0) * t))
                break
        for y in range(max(0, ry), h):
            if rim is not None and y == ry:
                px[x, y] = rim
            elif sub is not None and y == ry + 1:
                px[x, y] = sub
            else:
                px[x, y] = col


def _cloud_strip(px, w, h, cx_r, cy_r, rw_r, col, hi=None):
    """Flat-bottomed minimal pixel cloud wisp."""
    cx = int(cx_r * w)
    cy = int(cy_r * h)
    rw = max(4, int(rw_r * w))
    for dx in range(-rw, rw + 1):
        x = cx + dx
        if 0 <= x < w and 0 <= cy < h:
            px[x, cy] = col
    for dx in range(-rw + 3, rw - 2):
        x = cx + dx
        if 0 <= x < w and 0 <= cy - 1 < h:
            px[x, cy - 1] = hi or col
    if rw >= 8:
        for dx in range(-rw // 2, rw // 2):
            x = cx + dx
            if 0 <= x < w and 0 <= cy - 2 < h:
                px[x, cy - 2] = hi or col


def _fade_bottom(im, fade_h=12, target=CARD_BG):
    """Smooth matte charcoal vignette at bottom so the banner melts into #181613."""
    w, h = im.size
    px = im.load()
    for dy in range(fade_h):
        y = h - 1 - dy
        if y < 0:
            break
        raw = 1.0 - (dy / max(1, fade_h))
        t = raw * raw * 0.96 + 0.04 if dy == 0 else raw ** 1.45
        if dy == 0:
            t = 1.0
        for x in range(w):
            r, g, b, _ = px[x, y]
            px[x, y] = _blend((r, g, b), target, t)


def _side_vignette(im, edge_w=10, target=CARD_BG):
    w, h = im.size
    px = im.load()
    for y in range(h):
        for dx in range(edge_w):
            t = 0.45 * (1.0 - dx / edge_w) ** 1.5
            for x in (dx, w - 1 - dx):
                r, g, b, _ = px[x, y]
                px[x, y] = _blend((r, g, b), target, t)


def _stars(px, w, h, coords, dim_col, hi_col):
    for rx, ry, bright in coords:
        x = int(rx * (w - 1))
        y = int(ry * (h - 1))
        if 0 <= x < w and 0 <= y < h:
            px[x, y] = hi_col if bright else dim_col


def _stamp_pine(px, w, h, cx, base_y, height, col, hi=None):
    for dy in range(height):
        y = base_y - dy
        if y < 0 or y >= h:
            continue
        if dy == 0:
            hw = 0
        else:
            tier = height - 1 - dy
            hw = max(0, (tier // 2) + (1 if tier % 3 == 2 and tier > 1 else 0))
        for x in range(cx - hw, cx + hw + 1):
            if 0 <= x < w:
                px[x, y] = hi if (hi and x == cx - hw and hw > 0 and dy % 2 == 1) else col


def make_banner_slate(w=166, h=42):
    """Quiet warm-charcoal alpine ridge with crescent moon & pale ivory starlight."""
    im = Image.new("RGBA", (w, h), hx("#141312"))
    px = im.load()
    _sky_smooth_bands(px, w, 0, int(h * 0.72), [
        hx("#1D1A18"), hx("#26221E"), hx("#302A25"), hx("#3B332C"),
    ])
    _stars(px, w, h, [
        (0.08, 0.16, True), (0.14, 0.30, False), (0.23, 0.12, False),
        (0.32, 0.24, True), (0.64, 0.14, False), (0.74, 0.28, True),
        (0.86, 0.13, False), (0.92, 0.26, False), (0.19, 0.42, False),
    ], hx("#665C51"), hx("#B5A796"))
    _cloud_strip(px, w, h, 0.21, 0.36, 0.08, hx("#363029"), hx("#433B33"))
    _cloud_strip(px, w, h, 0.69, 0.34, 0.06, hx("#363029"), hx("#433B33"))
    # Pale ivory crescent moon
    mx, my = int(w * 0.81), int(h * 0.23)
    for dy in range(-2, 3):
        for dx in range(-2, 3):
            if dx * dx + dy * dy <= 5 and not ((dx - 1) * (dx - 1) + dy * dy <= 3):
                if 0 <= mx + dx < w and 0 <= my + dy < h:
                    px[mx + dx, my + dy] = hx("#DDD2BD")
    # Far misty peaks
    _ridge(px, w, h, [
        (0.0, 0.68), (0.12, 0.48), (0.24, 0.62), (0.37, 0.43),
        (0.51, 0.58), (0.66, 0.39), (0.80, 0.56), (0.91, 0.45), (1.0, 0.60),
    ], hx("#2C2722"), rim=hx("#4E453B"))
    # Mid ridge
    _ridge(px, w, h, [
        (0.0, 0.76), (0.18, 0.60), (0.33, 0.72), (0.48, 0.64),
        (0.62, 0.74), (0.77, 0.57), (0.90, 0.68), (1.0, 0.64),
    ], hx("#201C18"), rim=hx("#38312A"))
    # Edge pines
    for rx, ph in [(0.05, 9), (0.10, 7), (0.15, 8), (0.85, 8), (0.91, 10), (0.96, 7)]:
        _stamp_pine(px, w, h, int(rx * w), h - 7, ph, hx("#151311"), hi=hx("#26211D"))
    _fade_bottom(im, fade_h=max(11, h // 3))
    _side_vignette(im, edge_w=8)
    return im


def make_banner_blue(w=166, h=42):
    """Muted nocturnal slate-indigo harbor with faint brass latitude lines & lighthouse."""
    im = Image.new("RGBA", (w, h), hx("#141517"))
    px = im.load()
    _sky_smooth_bands(px, w, 0, int(h * 0.66), [
        hx("#181D23"), hx("#202830"), hx("#28323C"), hx("#313D48"),
    ])
    # Faint cartographic hairlines
    gc = hx("#2B3641")
    for gy in (int(h * 0.22), int(h * 0.44)):
        for x in range(4, w - 4, 2):
            px[x, gy] = _blend(px[x, gy][:3], gc[:3], 0.45)
    for gx in (int(w * 0.24), int(w * 0.76)):
        for y in range(2, int(h * 0.56), 2):
            px[gx, y] = _blend(px[gx, y][:3], gc[:3], 0.45)
    _stars(px, w, h, [
        (0.09, 0.18, True), (0.18, 0.32, False), (0.29, 0.14, False),
        (0.69, 0.16, True), (0.79, 0.30, False), (0.88, 0.18, False),
        (0.93, 0.34, False),
    ], hx("#667686"), hx("#B8C5D1"))
    _cloud_strip(px, w, h, 0.17, 0.36, 0.08, hx("#2E3A45"), hx("#3B4854"))
    # Distant headland
    _ridge(px, w, h, [
        (0.0, 0.62), (0.14, 0.50), (0.28, 0.63), (0.42, 0.65),
        (0.62, 0.65), (0.78, 0.55), (0.90, 0.48), (1.0, 0.57),
    ], hx("#20262C"), rim=hx("#3E4852"))
    # Lighthouse on right headland with warm brass lantern
    lx, ly = int(w * 0.89), int(h * 0.48)
    if 1 <= lx < w - 1 and ly >= 7:
        for dy in range(1, 6):
            px[lx, ly - dy] = hx("#39424C")
        px[lx, ly - 6] = hx("#DDA654")
        px[lx - 1, ly - 6] = hx("#6E5A38")
        px[lx + 1, ly - 6] = hx("#6E5A38")
    # Calm water horizon + shimmer
    hy = int(h * 0.65)
    for y in range(hy, h):
        c = hx("#171D23") if (y - hy) % 2 == 0 else hx("#1B2228")
        for x in range(w):
            px[x, y] = c
    for dy, span in ((1, 2), (3, 1), (5, 1), (7, 0)):
        if hy + dy < h:
            for dx in range(-span, span + 1):
                if 0 <= lx + dx < w:
                    px[lx + dx, hy + dy] = hx("#8B6D3F")
    _fade_bottom(im, fade_h=max(11, h // 3))
    _side_vignette(im, edge_w=8)
    return im


def make_banner_green(w=166, h=42):
    """Muted sage-olive twilight valley with pine silhouettes & warm stone watchtower."""
    im = Image.new("RGBA", (w, h), hx("#141613"))
    px = im.load()
    _sky_smooth_bands(px, w, 0, int(h * 0.64), [
        hx("#181F19"), hx("#202921"), hx("#2A352A"), hx("#354134"),
    ])
    _stars(px, w, h, [
        (0.11, 0.16, True), (0.21, 0.28, False), (0.31, 0.15, False),
        (0.68, 0.18, False), (0.78, 0.14, True), (0.87, 0.28, False),
    ], hx("#637564"), hx("#ADC2AE"))
    _cloud_strip(px, w, h, 0.77, 0.34, 0.08, hx("#313D31"), hx("#3D4B3D"))
    # Far sage rolling hill
    _ridge(px, w, h, [
        (0.0, 0.64), (0.16, 0.48), (0.32, 0.58), (0.50, 0.54),
        (0.68, 0.47), (0.85, 0.55), (1.0, 0.51),
    ], hx("#283328"), rim=hx("#4A5C49"))
    # Mid mossy slope
    _ridge(px, w, h, [
        (0.0, 0.72), (0.22, 0.62), (0.44, 0.70), (0.64, 0.64),
        (0.84, 0.60), (1.0, 0.68),
    ], hx("#1E261E"), rim=hx("#384737"))
    # Stone watchtower on left ridge with warm amber lantern window
    tx, ty = int(w * 0.16), int(h * 0.48)
    if tx >= 2 and ty >= 7:
        for dy in range(1, 6):
            for dx in (-1, 0, 1):
                px[tx + dx, ty - dy] = hx("#2D322C")
        px[tx - 1, ty - 6] = hx("#3E463D")
        px[tx + 1, ty - 6] = hx("#3E463D")
        px[tx, ty - 3] = hx("#D49B4B")
    for rx, ph in [(0.05, 8), (0.09, 6), (0.24, 7), (0.76, 7), (0.83, 9), (0.90, 8), (0.95, 6)]:
        _stamp_pine(px, w, h, int(rx * w), h - 7, ph, hx("#151914"), hi=hx("#2B362A"))
    _fade_bottom(im, fade_h=max(11, h // 3))
    _side_vignette(im, edge_w=8)
    return im


def make_banner_amber(w=166, h=42):
    """Muted burnished-brass & warm umber dusk mesa (featured / brass-trimmed cards)."""
    im = Image.new("RGBA", (w, h), hx("#171310"))
    px = im.load()
    _sky_smooth_bands(px, w, 0, int(h * 0.64), [
        hx("#221912"), hx("#312318"), hx("#44301E"), hx("#5A3E24"), hx("#6E4C2B"),
    ])
    _stars(px, w, h, [
        (0.10, 0.16, True), (0.22, 0.24, False), (0.31, 0.13, False),
        (0.67, 0.14, False), (0.89, 0.18, True),
    ], hx("#7D6344"), hx("#CFAF7E"))
    # Soft warm low sun behind right mesa
    sx, sy = int(w * 0.80), int(h * 0.50)
    for dy in range(-6, 7):
        for dx in range(-6, 7):
            d2 = dx * dx + dy * dy
            if d2 <= 36 and 0 <= sx + dx < w and 0 <= sy + dy < h:
                if d2 <= 10:
                    px[sx + dx, sy + dy] = hx("#DDA654")
                elif d2 <= 22:
                    px[sx + dx, sy + dy] = hx("#A67736")
                else:
                    px[sx + dx, sy + dy] = hx("#7A5629")
    # Flat-topped distant mesa ridge
    _ridge(px, w, h, [
        (0.0, 0.60), (0.09, 0.46), (0.21, 0.46), (0.26, 0.59),
        (0.40, 0.62), (0.60, 0.62), (0.69, 0.51), (0.86, 0.51),
        (0.92, 0.60), (1.0, 0.58),
    ], hx("#312318"), rim=hx("#694C2D"))
    # Foreground warm charcoal dune
    _ridge(px, w, h, [
        (0.0, 0.72), (0.28, 0.64), (0.52, 0.72), (0.76, 0.64), (1.0, 0.70),
    ], hx("#211A14"), rim=hx("#3F3022"))
    _fade_bottom(im, fade_h=max(11, h // 3))
    _side_vignette(im, edge_w=8)
    return im


def make_banner_earth(w=166, h=42):
    """Handcrafted pixel-art Cartographer's World Map (Earth RTP / Peta Dunia)."""
    im = Image.new("RGBA", (w, h), hx("#141C20"))
    px = im.load()
    d = ImageDraw.Draw(im)
    _sky_smooth_bands(px, w, 0, h, [
        hx("#151F24"), hx("#1A272D"), hx("#1E2C33"), hx("#182329"),
    ])
    # Faint cartography grid
    gc = hx("#24343B")
    for gy in range(7, h, 9):
        for x in range(0, w, 2):
            px[x, gy] = gc
    for gx in range(14, w, 20):
        for y in range(0, h, 2):
            px[gx, y] = gc
    # Equator hairline
    eq = int(h * 0.54)
    for x in range(w):
        if x % 3 != 0:
            px[x, eq] = hx("#31424A")

    def poly(pts, fill, hi=None):
        sp = [(int(rx * (w - 1)), int(ry * (h - 1))) for rx, ry in pts]
        # Subtle coastal shallow-water ring
        d.line(sp + [sp[0]], fill=hx("#263A42"), width=3)
        d.polygon(sp, fill=fill)
        if hi:
            hp = [(x, max(0, y)) for x, y in sp[: max(3, len(sp) // 2)]]
            d.line(hp, fill=hi, width=1)

    sage_dk = hx("#354734")
    sage_md = hx("#475E43")
    sage_hi = hx("#637D5B")
    ochre   = hx("#6D5A3B")
    ochre_h = hx("#8C744C")
    frost   = hx("#5A6E75")

    # Greenland
    poly([(0.30, 0.08), (0.37, 0.05), (0.40, 0.14), (0.36, 0.23), (0.32, 0.25), (0.29, 0.16)], frost, hx("#738991"))
    # North America (Alaska -> Canada -> Hudson -> US -> Florida -> Mexico)
    poly([
        (0.03, 0.16), (0.10, 0.10), (0.19, 0.09), (0.24, 0.14), (0.27, 0.13),
        (0.29, 0.21), (0.26, 0.28), (0.22, 0.34), (0.22, 0.39), (0.19, 0.36),
        (0.16, 0.42), (0.18, 0.48), (0.15, 0.46), (0.12, 0.37), (0.10, 0.29),
        (0.08, 0.22), (0.04, 0.22),
    ], sage_md, sage_hi)
    # South America (Colombia -> Brazil bulge -> Argentina tip -> Andes)
    poly([
        (0.20, 0.50), (0.24, 0.51), (0.29, 0.57), (0.31, 0.63),
        (0.28, 0.72), (0.25, 0.82), (0.23, 0.90), (0.21, 0.82),
        (0.20, 0.70), (0.18, 0.60), (0.19, 0.54),
    ], sage_dk, sage_md)
    # Europe (Iberia -> France -> Scandinavia -> Urals -> Italy/Greece)
    poly([
        (0.43, 0.29), (0.44, 0.23), (0.48, 0.14), (0.53, 0.11),
        (0.57, 0.15), (0.57, 0.26), (0.54, 0.32), (0.50, 0.33),
        (0.47, 0.31), (0.44, 0.33),
    ], sage_md, sage_hi)
    # UK dot
    d.rectangle([int(0.43 * w), int(0.21 * h), int(0.445 * w), int(0.24 * h)], fill=sage_md)
    # Africa (Morocco -> Egypt -> Horn -> Cape -> Gulf of Guinea -> West)
    poly([
        (0.43, 0.38), (0.50, 0.37), (0.55, 0.40), (0.58, 0.49), (0.60, 0.52),
        (0.56, 0.62), (0.54, 0.73), (0.50, 0.79), (0.48, 0.69),
        (0.46, 0.57), (0.42, 0.52), (0.41, 0.44),
    ], ochre, ochre_h)
    # Madagascar
    d.rectangle([int(0.585 * w), int(0.64 * h), int(0.595 * w), int(0.71 * h)], fill=ochre)
    # Asia (Siberia -> Kamchatka -> China -> Indochina -> India -> Arabia)
    poly([
        (0.56, 0.14), (0.66, 0.09), (0.79, 0.10), (0.91, 0.17), (0.89, 0.24),
        (0.84, 0.29), (0.83, 0.37), (0.78, 0.43), (0.76, 0.49), (0.73, 0.43),
        (0.70, 0.49), (0.67, 0.42), (0.62, 0.40), (0.60, 0.45), (0.57, 0.42),
        (0.56, 0.34), (0.55, 0.27),
    ], sage_md, sage_hi)
    # Japan
    d.rectangle([int(0.875 * w), int(0.28 * h), int(0.888 * w), int(0.35 * h)], fill=sage_md)
    # Indonesia / Maritime SE Asia
    for rx, ry, rw in [(0.73, 0.53, 3), (0.77, 0.56, 3), (0.79, 0.52, 2), (0.83, 0.56, 3)]:
        ix, iy = int(rx * w), int(ry * h)
        d.rectangle([ix - rw // 2, iy, ix + rw // 2, iy + 1], fill=sage_md)
    # Australia
    poly([
        (0.78, 0.62), (0.84, 0.60), (0.89, 0.64), (0.90, 0.72),
        (0.86, 0.78), (0.81, 0.75), (0.77, 0.72), (0.76, 0.66),
    ], ochre, ochre_h)
    # New Zealand
    d.rectangle([int(0.93 * w), int(0.74 * h), int(0.945 * w), int(0.79 * h)], fill=sage_md)

    # 6 warm antique-brass pin dots on the RTP continents (with dark halo)
    for rx, ry in [(0.16, 0.24), (0.25, 0.62), (0.50, 0.22), (0.51, 0.52), (0.73, 0.28), (0.83, 0.69)]:
        bx, by = int(rx * w), int(ry * h)
        if 1 <= bx < w - 1 and 1 <= by < h - 1:
            px[bx, by] = hx("#DDA654")

    _fade_bottom(im, fade_h=max(11, h // 3))
    _side_vignette(im, edge_w=8)
    return im


def make_banner_profile(w=324, h=51):
    """Panoramic Warm Charcoal & Brass hero backdrop for /profile (zero vertical seams)."""
    im = Image.new("RGBA", (w, h), hx("#141311"))
    px = im.load()
    _sky_smooth_bands(px, w, 0, int(h * 0.72), [
        hx("#181613"), hx("#1F1C18"), hx("#28231D"), hx("#322B23"), hx("#3C3328"),
    ])

    # Faint subtle astrolabe compass rings on right half
    cx, cy = int(w * 0.80), int(h * 0.42)
    for r in (16, 28, 42):
        for deg in range(0, 360, 3):
            x = int(round(cx + r * math.cos(math.radians(deg))))
            y = int(round(cy + r * math.sin(math.radians(deg))))
            if int(w * 0.46) <= x < w - 2 and 1 <= y < int(h * 0.68):
                if (x + y) % 2 == 0:
                    px[x, y] = _blend(px[x, y][:3], (0x4D, 0x41, 0x31), 0.42)

    _stars(px, w, h, [
        (0.46, 0.18, False), (0.52, 0.30, True), (0.58, 0.14, False),
        (0.64, 0.26, False), (0.71, 0.16, True), (0.77, 0.34, False),
        (0.84, 0.14, False), (0.89, 0.26, True), (0.94, 0.18, False),
        (0.38, 0.22, False), (0.61, 0.40, False),
    ], hx("#665B4C"), hx("#C4A97B"))

    # Crisp warm ivory crescent moon
    mx, my = int(w * 0.82), int(h * 0.25)
    for dy in range(-3, 4):
        for dx in range(-3, 4):
            if dx * dx + dy * dy <= 10 and not ((dx - 2) * (dx - 2) + dy * dy <= 6):
                if 0 <= mx + dx < w and 0 <= my + dy < h:
                    px[mx + dx, my + dy] = hx("#E4D4B5")

    # Far layered mountain silhouette (low on left behind name + badge)
    _ridge(px, w, h, [
        (0.0, 0.78), (0.20, 0.74), (0.36, 0.66), (0.48, 0.72),
        (0.60, 0.52), (0.70, 0.63), (0.79, 0.45), (0.89, 0.58),
        (0.95, 0.49), (1.0, 0.60),
    ], hx("#27221C"), rim=hx("#4A3F31"))

    # Mid foreground silhouette
    _ridge(px, w, h, [
        (0.0, 0.84), (0.28, 0.80), (0.46, 0.76), (0.58, 0.82),
        (0.72, 0.72), (0.86, 0.78), (1.0, 0.72),
    ], hx("#1A1714"), rim=hx("#332B22"))

    # Tiny warm beacon lantern on right spur
    bx, by = int(w * 0.72), int(h * 0.72)
    if by >= 5:
        for dy in range(1, 4):
            px[bx, by - dy] = hx("#3A3228")
        px[bx, by - 4] = hx("#DDA654")
        if by + 2 < h:
            px[bx, by + 2] = hx("#826336")

    # Smooth unquantized left darkening behind playerName & rank badge (zero seam)
    fade_x = int(w * 0.52)
    for y in range(h):
        for x in range(fade_x):
            t = 0.48 * (1.0 - x / fade_x) ** 1.6
            r, g, b, _ = px[x, y]
            px[x, y] = _blend((r, g, b), (0x12, 0x10, 0x0E), t)

    _fade_bottom(im, fade_h=10, target=(0x14, 0x12, 0x10))
    return im


def make_pack_icon_warm(size=64):
    """Crisp 64x64 Warm Charcoal & Brass CelestiaEarth compass/globe pack icon."""
    im = Image.new("RGBA", (size, size), CLEAR)
    d = ImageDraw.Draw(im)
    d.rectangle([2, 1, size - 3, size - 2], fill=hx("#11100E"))
    d.rectangle([1, 2, size - 2, size - 3], fill=hx("#11100E"))
    d.rectangle([3, 2, size - 4, size - 3], outline=hx("#7A5B2C"))
    d.rectangle([5, 4, size - 6, size - 5], outline=hx("#2A251F"))
    for rx, ry in ((8, 8), (size - 10, 8), (8, size - 10), (size - 10, size - 10)):
        d.rectangle([rx, ry, rx + 1, ry + 1], fill=hx("#B8863B"))
    cx, cy, r = size // 2 - 0.5, size // 2 - 0.5, 17
    d.ellipse([14, 14, 49, 49], fill=hx("#1C2C34"))
    d.polygon([(20, 23), (29, 20), (32, 28), (25, 33), (19, 29)], fill=hx("#4E684A"))
    d.polygon([(25, 35), (30, 36), (28, 44), (24, 41)], fill=hx("#3E543B"))
    d.polygon([(35, 21), (44, 25), (42, 32), (35, 30)], fill=hx("#4E684A"))
    d.polygon([(35, 33), (41, 34), (39, 42), (35, 40)], fill=hx("#7E6844"))
    px = im.load()
    for y in range(13, 51):
        for x in range(13, 51):
            dist2 = (x - cx) ** 2 + (y - cy) ** 2
            if dist2 > 16.5 ** 2:
                if dist2 <= 18.0 ** 2:
                    px[x, y] = hx("#DDA654") if y < cy else hx("#8F6A34")
                else:
                    px[x, y] = hx("#11100E")
    # Symmetrical 2px cardinal brass ticks
    d.rectangle([31, 8, 32, 11], fill=hx("#DDA654"))
    d.rectangle([31, 52, 32, 55], fill=hx("#8F6A34"))
    d.rectangle([8, 31, 11, 32], fill=hx("#8F6A34"))
    d.rectangle([52, 31, 55, 32], fill=hx("#8F6A34"))
    return im


def make_icon_medallion(size=24, featured=False):
    """Refined chamfered dark-basalt icon medallion (no glowing neon disc)."""
    im = Image.new("RGBA", (size, size), CLEAR)
    d = ImageDraw.Draw(im)
    outer = hx("#090807")
    bd = hx("#9A7236") if featured else hx("#38312A")
    hi = hx("#D49B4B") if featured else hx("#50463C")
    fill = hx("#151310") if featured else hx("#11100E")
    d.rectangle([2, 0, size - 3, size - 1], fill=outer)
    d.rectangle([0, 2, size - 1, size - 3], fill=outer)
    d.rectangle([1, 1, size - 2, size - 2], fill=outer)
    d.rectangle([2, 1, size - 3, size - 2], fill=bd)
    d.rectangle([1, 2, size - 2, size - 3], fill=bd)
    d.rectangle([2, 2, size - 3, size - 3], fill=fill)
    d.rectangle([3, 1, size - 4, 1], fill=hi)
    return im
