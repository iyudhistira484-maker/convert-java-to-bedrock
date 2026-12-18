#!/usr/bin/env python3
"""
Hand-crafted indexed-palette pixel art for CelestiaUI (CelestiaEarth).
100% original assets adhering to `.agents/skills/pixel-art/SKILL.md`:
  - Strict locked hue-shifted palettes (<= 14 colors per banner, <= 12 per 16x16 icon)
  - Zero smooth 24-bit RGB gradients, zero soft float-alpha blurs/halos
  - Ordered Bayer/Codixel dithering ONLY on narrow intentional band seams
  - Consistent top-left directional lighting (bottom-lit clouds on sunset banner)
  - Hue-shifted selective outlines (sel-out) — never harsh flat #000000
  - 1:1 native texel density (16x16 icons for card discs, 9x9 for KPI wells/split rows)
  - Nearest-neighbor scaling only (zero anti-aliasing, zero mixels)
"""

from PIL import Image

CLEAR = (0, 0, 0, 0)

BAYER4 = (
    (0, 8, 2, 10),
    (12, 4, 14, 6),
    (3, 11, 1, 9),
    (15, 7, 13, 5),
)


def hx(s, a=255):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def _stamp(px, w, h, x0, y0, rows, pal):
    for ry, row in enumerate(rows):
        yy = y0 + ry
        if not (0 <= yy < h):
            continue
        for rx, ch in enumerate(row):
            if ch == "." or ch == " ":
                continue
            xx = x0 + rx
            if 0 <= xx < w and ch in pal:
                px[xx, yy] = pal[ch]


def _fill_rect(px, w, h, x0, y0, x1, y1, col):
    for y in range(max(0, y0), min(h, y1 + 1)):
        for x in range(max(0, x0), min(w, x1 + 1)):
            px[x, y] = col


def _draw_sky_bands(px, w, y_end, bands, pal, seam=1, y_start=0):
    """Draw horizontal hue-shifted sky/ocean bands with delicate 1px checker seams.
    bands: list of (y_bottom_exclusive, color_key) sorted ascending.
    """
    prev_y = y_start
    for yb, ckey in bands:
        if yb <= prev_y:
            continue
        col = pal[ckey]
        _fill_rect(px, w, y_end, 0, prev_y, w - 1, min(y_end, yb) - 1, col)
        prev_y = yb
    if seam <= 0:
        return
    # Single crisp 1px 50% checkerboard transition right along each band seam
    # (clean SNES/Celeste pixel-art sky — zero noisy 3-row zipper pattern!)
    for idx in range(len(bands) - 1):
        yb, _ = bands[idx]
        _, c_bot_k = bands[idx + 1]
        if yb <= y_start or yb >= y_end:
            continue
        c_bot = pal[c_bot_k]
        for x in range(w):
            if (x + yb) % 2 == 0:
                px[x, yb - 1] = c_bot


def _draw_ridge(px, w, h, keypoints, col, y_bottom=None, cap_col=None, cap_hi=None, cap_h=2):
    """Piecewise-linear clean stepped silhouette from hand-placed (x, y) control points."""
    yb = h if y_bottom is None else y_bottom
    pts = sorted(keypoints, key=lambda p: p[0])
    ys = [0] * w
    for x in range(w):
        if x <= pts[0][0]:
            y = pts[0][1]
        elif x >= pts[-1][0]:
            y = pts[-1][1]
        else:
            y = pts[-1][1]
            for i in range(len(pts) - 1):
                x0, y0 = pts[i]
                x1, y1 = pts[i + 1]
                if x0 <= x <= x1:
                    t = (x - x0) / max(1, x1 - x0)
                    y = round(y0 + (y1 - y0) * t)
                    break
        ys[x] = y
        for yy in range(max(0, y), min(h, yb)):
            px[x, yy] = col
        if cap_col is not None and 0 <= y < h:
            for d in range(cap_h):
                if y + d < min(h, yb):
                    px[x, y + d] = cap_hi if (d == 0 and cap_hi is not None and x % 3 != 2) else cap_col
    return ys


def _frame_banner(im, border_col, inner_top_col=None):
    """1px crisp solid palette-locked chamfered banner frame (zero off-palette blending)."""
    w, h = im.size
    px = im.load()
    for x in range(w):
        px[x, 0] = border_col
        px[x, h - 1] = border_col
    for y in range(h):
        px[0, y] = border_col
        px[w - 1, y] = border_col
    # Clean 1px corner chamfer (single diagonal step, zero doubled corner knots)
    for cx, cy in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
        px[cx, cy] = CLEAR
    for cx, cy in ((1, 1), (w - 2, 1), (1, h - 2), (w - 2, h - 2)):
        px[cx, cy] = border_col
    if inner_top_col is not None:
        for x in range(2, w - 2):
            if px[x, 1] != border_col:
                px[x, 1] = inner_top_col
    return im


def _star_cross(px, w, h, x, y, core, arm):
    if 0 <= x < w and 0 <= y < h:
        px[x, y] = core
    for ox, oy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
        if 0 <= x + ox < w and 0 <= y + oy < h:
            px[x + ox, y + oy] = arm


# ===========================================================================
# 1. CLEAN STEPPED-OCTAGON ICON MEDALLION DISC
# ===========================================================================

def make_icon_disc_clean(size=26):
    """Crisp chamfered octagonal medallion with strict single-pixel continuous outline."""
    im = Image.new("RGBA", (size, size), CLEAR)
    px = im.load()
    fill = hx("#080E18", 232)
    rim_lo = hx("#24364E", 255)
    rim_hi = hx("#4A6B96", 255)
    inner = hx("#0E1828", 232)
    cut = 4 if size >= 24 else 3
    for y in range(size):
        for x in range(size):
            dx = min(x, size - 1 - x)
            dy = min(y, size - 1 - y)
            if dx + dy < cut:
                continue
            if dx == 0 or dy == 0 or dx + dy == cut:
                px[x, y] = rim_hi if (x + y < size - 1) else rim_lo
            elif dx == 1 or dy == 1 or dx + dy == cut + 1:
                px[x, y] = inner if (y < size // 2) else fill
            else:
                px[x, y] = fill
    return im


# ===========================================================================
# 2. FIVE HAND-CRAFTED INDEXED-PALETTE SCENIC BANNERS (<= 14 colors each!)
# Focal landmarks live in left third (x=5..36) & right third (x=70..102)
# so the centered 26x26 icon disc NEVER obscures them!
# Java /cmenu crops rows 6..39 (108x34); Bedrock renders full 108x48.
# ===========================================================================

def make_banner_green(w=108, h=48):
    """Emerald Meadow & Pine Valley — 14 indexed hue-shifted colors."""
    P = {
        "s0": hx("#0B1A26"),  # deep indigo-teal zenith
        "s1": hx("#102B36"),  # upper sky
        "s2": hx("#174247"),  # mid sky / misty far ridge
        "s3": hx("#225E57"),  # lower sky
        "s4": hx("#398569"),  # horizon glow / sunlit cloud rim
        "cl": hx("#74BA8E"),  # pale mint cloud lit top / star core
        "f1": hx("#0E262B"),  # distant pine hill / dark foliage shade
        "g0": hx("#143D32"),  # shadowed emerald turf / mid spruce
        "g1": hx("#236E45"),  # rich sunlit meadow / bright spruce
        "g2": hx("#4EB35A"),  # chartreuse grass rim
        "g3": hx("#96E67E"),  # bright sunlit leaf tip
        "d0": hx("#2B1B18"),  # deep warm soil / roof shadow / tree trunk
        "d1": hx("#593928"),  # warm cliff earth / cottage timber
        "wn": hx("#FCD34D"),  # warm glowing lantern window
    }
    im = Image.new("RGBA", (w, h), P["s0"])
    px = im.load()

    # Crisp 5-band twilight-emerald sky
    _draw_sky_bands(px, w, h, [(11, "s0"), (17, "s1"), (23, "s2"), (29, "s3"), (48, "s4")], P, seam=2)

    # Delicate stars in upper sky (left & right corners, clear of center disc)
    _star_cross(px, w, h, 14, 9, P["cl"], P["s3"])
    _star_cross(px, w, h, 93, 8, P["cl"], P["s3"])
    for sx, sy in ((28, 7), (78, 10), (86, 13), (8, 14), (36, 11)):
        px[sx, sy] = P["s4"] if (sx + sy) % 2 else P["cl"]

    # Sculpted puffy pixel-art clouds (lit from above-left)
    cloud_l = [
        "....ccc......",
        "..cclllcc....",
        ".clllllllc...",
        "44lllllll44..",
        ".334444443...",
    ]
    cloud_r = [
        "......cccc...",
        "....ccllllc..",
        "..cclllllllc.",
        ".44llllllll4.",
        "..333444433..",
    ]
    cpal = {"l": P["cl"], "c": P["s4"], "4": P["s4"], "3": P["s3"]}
    _stamp(px, w, h, 7, 13, cloud_l, cpal)
    _stamp(px, w, h, 82, 12, cloud_r, cpal)
    # Tiny distant drifting wisp
    _stamp(px, w, h, 72, 18, ["..ccc.", ".44444", "..333."], cpal)

    # Parallax layer 1: distant misty asymmetric hills
    _draw_ridge(px, w, h, [
        (0, 29), (14, 24), (26, 22), (38, 26), (52, 29),
        (68, 26), (82, 21), (95, 24), (107, 27),
    ], P["s2"])
    # Subtle lighter rim on left-facing distant slopes
    _draw_ridge(px, w, h, [
        (0, 32), (18, 28), (34, 27), (48, 32),
        (62, 33), (76, 28), (91, 25), (107, 29),
    ], P["f1"])

    # Parallax layer 2: foreground asymmetric emerald hills (dip in center-left for stream)
    _draw_ridge(px, w, h, [
        (0, 34), (16, 33), (30, 34), (40, 37), (49, 40),
        (59, 40), (69, 36), (80, 33), (96, 32), (107, 34),
    ], P["g0"], cap_col=P["g1"], cap_hi=P["g2"], cap_h=3)

    # Sunlit terraced earth cliff undercut on foreground left & right
    _draw_ridge(px, w, h, [
        (0, 39), (15, 38), (27, 40), (36, 44), (42, 47),
    ], P["d1"], cap_col=P["g2"], cap_hi=P["g3"], cap_h=2)
    _draw_ridge(px, w, h, [
        (0, 43), (12, 42), (24, 44), (32, 47),
    ], P["d0"])

    _draw_ridge(px, w, h, [
        (66, 47), (73, 43), (84, 39), (98, 38), (107, 40),
    ], P["d1"], cap_col=P["g1"], cap_hi=P["g2"], cap_h=2)
    _draw_ridge(px, w, h, [
        (74, 47), (86, 43), (99, 42), (107, 43),
    ], P["d0"])

    # Winding calm valley stream in center-bottom (receding from wide to narrow!)
    stream_rows = [
        (40, 50, 58), (41, 49, 59), (42, 47, 60), (43, 45, 62),
        (44, 44, 64), (45, 43, 66), (46, 42, 67),
    ]
    for ry, sx0, sx1 in stream_rows:
        for sx in range(sx0, sx1 + 1):
            px[sx, ry] = P["s2"] if ry >= 44 else P["s3"]
        # Organic varied horizontal water shimmer (never grid-stamped!)
        px[sx0, ry] = P["s1"]
        px[sx1, ry] = P["s1"]
    for sx0, sx1, ry, ck in (
        (51, 55, 40, "cl"), (52, 56, 41, "s4"), (49, 52, 42, "s4"),
        (55, 58, 43, "cl"), (47, 51, 44, "s4"), (57, 62, 44, "s4"),
        (50, 56, 45, "cl"), (45, 48, 46, "s4"), (59, 64, 46, "s4"),
    ):
        for sx in range(sx0, sx1 + 1):
            px[sx, ry] = P[ck]

    # Hand-crafted multi-tier spruce & rounded oak tree stamps (left-lit!)
    spruce_tall = [
        "...3...",
        "..320..",
        "..210..",
        ".3210f.",
        ".2110f.",
        "32100ff",
        "21100ff",
        ".3210f.",
        "21100ff",
        "...d...",
        "...d...",
    ]
    spruce_med = [
        "..3..",
        ".320.",
        ".210.",
        "3210f",
        "2100f",
        "1100f",
        "..d..",
        "..d..",
    ]
    oak = [
        "..332..",
        ".32210.",
        "322110f",
        "211000f",
        ".1000f.",
        "...d...",
        "...d...",
    ]
    tpal = {"3": P["g3"], "2": P["g2"], "1": P["g1"], "0": P["g0"], "f": P["f1"], "d": P["d0"]}
    # Right-third dense varied pine cluster
    _stamp(px, w, h, 89, 21, spruce_tall, tpal)
    _stamp(px, w, h, 97, 23, spruce_med, tpal)
    _stamp(px, w, h, 81, 24, spruce_med, tpal)
    _stamp(px, w, h, 74, 27, oak, tpal)
    _stamp(px, w, h, 101, 25, spruce_med, tpal)

    # Left-third cozy explorer cottage with chimney smoke & glowing lantern window!
    cottage = [
        "........s..",
        ".......c...",
        ".......d...",
        "....111d...",
        "...111ddd..",
        "..1111dddd.",
        ".dddddddddd",
        "..1c1ww1dd.",
        "..1d1ww1dd.",
        "..dddddddd.",
    ]
    hpal = {"d": P["d0"], "1": P["d1"], "w": P["wn"], "c": P["cl"], "s": P["s4"]}
    _stamp(px, w, h, 18, 25, cottage, hpal)
    # Warm ground lantern spill pixel on grass in front of window
    px[23, 35] = P["g3"]
    px[24, 35] = P["g2"]
    # Flanking oak & small spruce on far left
    _stamp(px, w, h, 6, 26, spruce_med, tpal)
    _stamp(px, w, h, 11, 27, oak, tpal)
    _stamp(px, w, h, 31, 28, spruce_med, tpal)
    # Tiny distant treeline on mid-right hill crest
    _stamp(px, w, h, 86, 19, [".1.", "10f", "00f"], tpal)

    # Crisp wildflower / firefly dots on meadow
    for fx, fy in ((15, 36), (29, 36), (78, 36), (92, 35)):
        px[fx, fy] = P["g3"]
    px[16, 35] = P["wn"]
    px[86, 34] = P["cl"]

    return _frame_banner(im, P["g0"])


def make_banner_blue(w=108, h=48):
    """Starlit Ocean & Lighthouse Cliff — 14 indexed hue-shifted colors."""
    P = {
        "s0": hx("#0A0F24"),  # midnight violet-navy
        "s1": hx("#121E42"),  # upper night sky
        "s2": hx("#1B3266"),  # mid cobalt sky
        "s3": hx("#274C8F"),  # lower sky
        "s4": hx("#3B72BD"),  # luminous cerulean horizon
        "s5": hx("#609CE0"),  # light beam / moon halo step
        "mo": hx("#F7F2DC"),  # warm ivory moon & lighthouse white stripe
        "mb": hx("#BBD4F5"),  # pale blue moon shadow / bright wave glint
        "w0": hx("#0B1630"),  # deep ocean trough
        "w1": hx("#132752"),  # mid ocean
        "w2": hx("#1E3E7A"),  # near-horizon ocean
        "r0": hx("#0F182E"),  # cliff deep shadow / dark slate
        "r1": hx("#24395E"),  # cliff lit facet / lighthouse shadow
        "lm": hx("#FDE047"),  # warm glowing lighthouse lantern
    }
    im = Image.new("RGBA", (w, h), P["s0"])
    px = im.load()
    horizon = 33

    # Crisp 5-band night sky
    _draw_sky_bands(px, w, horizon, [(8, "s0"), (14, "s1"), (20, "s2"), (26, "s3"), (33, "s4")], P, seam=2)

    # Diagonal stepped pixel-art lighthouse beam (strictly 50% checkerboard in palette step s5!)
    lx, ly = 89, 17
    for bx in range(44, lx - 1):
        dist = lx - bx
        cy = ly - dist * 0.08
        half = 0.8 + dist * 0.085
        for by in range(int(cy - half), int(cy + half) + 1):
            if 3 <= by < horizon - 1 and 0 <= bx < w:
                if (bx + by) % 2 == 0 and (dist < 28 or (bx % 3 != 0)):
                    cur = px[bx, by]
                    if cur in (P["s0"], P["s1"]):
                        px[bx, by] = P["s2"]
                    elif cur == P["s2"]:
                        px[bx, by] = P["s3"]
                    elif cur == P["s3"]:
                        px[bx, by] = P["s4"]
                    elif cur == P["s4"]:
                        px[bx, by] = P["s5"]

    # Crisp crescent/gibbous moon in left-upper sky (x=19, y=13) with 1-step Bayer halo!
    mx, my = 19, 12
    for dy in range(-7, 8):
        for dx in range(-7, 8):
            d2 = dx * dx + dy * dy
            xx, yy = mx + dx, my + dy
            if not (1 <= xx < w - 1 and 1 <= yy < horizon - 1):
                continue
            if 15 < d2 <= 38 and (xx + yy) % 2 == 0:
                px[xx, yy] = P["s3"] if d2 <= 26 else P["s2"]
    moon_rows = [
        "..bmm..",
        ".bmmmm.",
        "bmmmmmm",
        "bmmmmmm",
        "bbmmmmb",
        ".bbmmb.",
        "..bbb..",
    ]
    _stamp(px, w, h, mx - 3, my - 3, moon_rows, {"m": P["mo"], "b": P["mb"]})

    # Delicate stars & 4-point cross sparkles
    _star_cross(px, w, h, 35, 9, P["mo"], P["s5"])
    _star_cross(px, w, h, 74, 8, P["mb"], P["s3"])
    _star_cross(px, w, h, 99, 10, P["mo"], P["s4"])
    for sx, sy in ((8, 9), (12, 17), (29, 14), (68, 12), (81, 10), (95, 14), (102, 17), (39, 13)):
        px[sx, sy] = P["mo"] if (sx + sy) % 3 == 0 else P["mb"]

    # Sculpted wispy pixel-art clouds (avoiding center disc!)
    cloud_a = [
        "...bbb...",
        ".bb555bb.",
        "b55555555",
        ".3344443.",
    ]
    cloud_b = [
        "....bbbb....",
        "..bb5555bb..",
        ".5555555555.",
        "..44433344..",
    ]
    cpal = {"b": P["mb"], "5": P["s5"], "4": P["s4"], "3": P["s3"]}
    _stamp(px, w, h, 7, 20, cloud_b, cpal)
    _stamp(px, w, h, 69, 20, cloud_a, cpal)
    _stamp(px, w, h, 27, 23, ["..bb..", ".5555.", "..44.."], cpal)

    # Distant low archipelago island on horizon
    _draw_ridge(px, w, h, [(3, 33), (10, 30), (17, 30), (24, 33)], P["s1"], y_bottom=horizon)
    _draw_ridge(px, w, h, [(65, 33), (71, 31), (77, 33)], P["s1"], y_bottom=horizon)

    # Ocean bands with crisp horizon line & dithered depth transitions (start AT horizon!)
    _draw_sky_bands(px, w, h, [(38, "w2"), (43, "w1"), (48, "w0")], P, seam=1, y_start=horizon)
    # Restore horizon gleam line
    for x in range(1, w - 1):
        px[x, horizon] = P["s4"] if (x in range(14, 25) or x in range(85, 95)) else P["s3"]

    # Tiny wooden sailboat with crisp triangular ivory sail on left-third open sea!
    boat = [
        "...m...",
        "...mm..",
        "..mmm..",
        "..mmmm.",
        ".bmmmm.",
        "r00000r",
        ".00000.",
    ]
    _stamp(px, w, h, 30, 29, boat, {"m": P["mo"], "b": P["mb"], "r": P["r1"], "0": P["r0"]})
    # Subtle water reflection under boat
    px[32, 36] = P["mb"]
    px[33, 36] = P["s4"]
    px[33, 38] = P["s3"]

    # Craggy coastal stone headland cliff on right third (x=78..107)
    _draw_ridge(px, w, h, [
        (76, 36), (80, 32), (85, 29), (94, 29), (101, 27), (107, 29),
    ], P["r0"], y_bottom=40)
    # Left-lit angled rock facets
    _draw_ridge(px, w, h, [
        (77, 36), (81, 32), (85, 29), (91, 29), (91, 39),
    ], P["r1"], y_bottom=38, cap_col=P["s4"], cap_h=1)
    _fill_rect(px, w, h, 91, 30, 107, 38, P["r0"])
    # Rock facet edge highlights
    for rx, ry in ((82, 33), (83, 34), (86, 31), (87, 32), (88, 34), (96, 30), (97, 31), (100, 28)):
        px[rx, ry] = P["r1"] if rx > 90 else P["s3"]
    # Crisp white foam line where waves meet cliff base
    for fx in (76, 77, 79, 81, 82, 85, 88, 89, 93, 97, 98, 102, 104):
        px[fx, 38 if fx < 82 else 39] = P["mb"] if fx % 2 else P["s5"]

    # Hand-crafted striped coastal lighthouse atop cliff (x=87, y=12..29)
    lh = [
        "...r...",
        "..r1r..",
        ".r000r.",
        "..lml..",
        "..lml..",
        ".00000.",
        "..mmm..",
        "..mmb..",
        "..110..",
        "..mmb..",
        ".mmmmb.",
        ".11100.",
        ".mmmmb.",
        ".11100.",
        ".mmmb0.",
        ".11000.",
        "0000000",
    ]
    _stamp(px, w, h, 86, 13, lh, {
        "r": P["r1"], "1": P["r1"], "0": P["r0"], "m": P["mo"], "b": P["mb"], "l": P["lm"],
    })
    # Lantern crisp cross-sparkle
    px[89, 16] = P["mo"]
    px[89, 17] = P["lm"]

    # Broken shimmering moon reflection column on ocean (x ~ 19)
    for ry, x0, x1, ck in (
        (34, 16, 22, "mo"), (35, 17, 21, "mb"), (36, 15, 20, "mb"),
        (37, 18, 22, "s5"), (38, 16, 21, "mo"), (39, 17, 20, "s5"),
        (41, 15, 22, "mb"), (42, 18, 21, "s4"), (44, 16, 20, "s5"), (45, 19, 21, "s4"),
    ):
        for sx in range(x0, x1 + 1):
            px[sx, ry] = P[ck]

    # Subtle warm lighthouse reflection glint
    for ry, x0, x1, ck in ((40, 88, 90, "lm"), (42, 87, 89, "lm"), (44, 88, 90, "s5")):
        for sx in range(x0, x1 + 1):
            px[sx, ry] = P[ck]

    # Organic varied perspective ocean wave glints (NO uniform grid stamping!)
    waves = [
        (35, 42, 46, "s4"), (35, 58, 61, "s4"), (36, 6, 10, "s3"), (36, 68, 72, "s3"),
        (37, 48, 53, "s3"), (38, 28, 34, "s4"), (38, 62, 68, "s4"),
        (40, 39, 45, "s3"), (40, 54, 60, "s3"), (41, 6, 12, "s3"), (41, 71, 78, "s3"),
        (42, 29, 37, "s4"), (43, 47, 56, "s3"), (43, 64, 72, "s3"), (43, 94, 101, "s3"),
        (45, 27, 36, "s3"), (45, 58, 67, "s4"), (45, 77, 84, "s3"), (46, 8, 15, "s2"),
    ]
    for ry, x0, x1, ck in waves:
        for sx in range(x0, x1 + 1):
            px[sx, ry] = P[ck]

    return _frame_banner(im, P["r1"])


def make_banner_amber(w=108, h=48):
    """Golden Canyon & Sunset Citadel — 14 indexed hue-shifted warm colors."""
    P = {
        "k0": hx("#160B18"),  # abyssal plum-obsidian foreground
        "k1": hx("#2B1322"),  # deep canyon mesa shadow
        "k2": hx("#4A1E2A"),  # mid silhouetted mesa / cloud dark top
        "k3": hx("#732D2C"),  # distant warm mesa / cloud mid
        "s0": hx("#211128"),  # dusk plum-indigo zenith
        "s1": hx("#3B192E"),  # wine-violet sky
        "s2": hx("#63252C"),  # crimson-rust sky
        "s3": hx("#963D26"),  # burnt terracotta sky
        "s4": hx("#C96A28"),  # glowing amber-orange sky
        "s5": hx("#F0A63A"),  # golden horizon sky
        "sn": hx("#FCE186"),  # bright sun core / lit cloud rim / tower window
        "sc": hx("#FFF7D1"),  # pale cream sun highlight
        "rl": hx("#E08230"),  # sunlit sandstone mesa rim facing sun
        "fl": hx("#E84A43"),  # crimson-coral fluttering citadel pennant
    }
    im = Image.new("RGBA", (w, h), P["s0"])
    px = im.load()

    # Warm 6-band hue-shifted sunset sky (plum -> wine -> crimson -> rust -> amber -> gold)
    _draw_sky_bands(px, w, h, [
        (8, "s0"), (13, "s1"), (18, "s2"), (23, "s3"), (28, "s4"), (48, "s5"),
    ], P, seam=2)

    # Crisp layered concentric setting sun in right-of-center sky (x=76, y=28)
    sx, sy = 76, 28
    for dy in range(-10, 11):
        for dx in range(-10, 11):
            d2 = dx * dx + dy * dy
            xx, yy = sx + dx, sy + dy
            if not (1 <= xx < w - 1 and 1 <= yy < h - 1):
                continue
            if d2 <= 22:
                px[xx, yy] = P["sc"] if dy < -1 else P["sn"]
            elif d2 <= 44:
                px[xx, yy] = P["sn"]
            elif d2 <= 72 and (xx + yy) % 2 == 0:
                px[xx, yy] = P["s5"] if d2 > 54 else P["sn"]

    # Dramatic sunset clouds — LIT FROM BELOW by the setting sun!
    cloud_l = [
        "....2222.....",
        "..22333322...",
        ".3344444433..",
        ".4455nnnn54..",
        "..55nnnnnn5..",
    ]
    cloud_r = [
        "...22222....",
        ".223333322..",
        "3344444443..",
        ".455nnnn54..",
    ]
    cpal = {"2": P["k2"], "3": P["k3"], "4": P["s4"], "5": P["s5"], "n": P["sn"]}
    _stamp(px, w, h, 8, 12, cloud_l, cpal)
    _stamp(px, w, h, 87, 11, cloud_r, cpal)
    _stamp(px, w, h, 31, 17, ["..333..", ".44554.", "..nnn.."], cpal)

    # Tiny flock of 4 distant soaring bird silhouettes
    for bx, by in ((66, 13), (71, 11), (75, 14), (82, 16)):
        px[bx - 1, by] = P["k2"]
        px[bx, by + 1] = P["k2"]
        px[bx + 1, by] = P["k2"]

    # Distant hazy flat-topped desert mesas (asymmetric stepped canyons)
    _draw_ridge(px, w, h, [
        (0, 29), (12, 29), (15, 25), (32, 25), (36, 30), (50, 32),
        (60, 32), (63, 29), (70, 32), (83, 32), (87, 26), (101, 26), (107, 29),
    ], P["k3"])
    # Subtle warm sunlit rim facing sun (x=76) on distant mesas
    for rx in range(28, 33):
        px[rx, 25] = P["rl"]
    for rx in range(87, 94):
        px[rx, 26] = P["rl"]

    # Mid-ground steep canyon mesa on left (supporting watchtower) & right butte
    _draw_ridge(px, w, h, [
        (0, 33), (9, 33), (12, 30), (29, 30), (33, 35), (43, 37),
        (56, 38), (69, 37), (80, 36), (86, 32), (98, 31), (107, 33),
    ], P["k2"])
    # Warm sunlit mesa-edge strata lines
    for rx in range(24, 30):
        px[rx, 30] = P["rl"]
    for rx in range(86, 92):
        px[rx, 32] = P["rl"]
    _fill_rect(px, w, h, 3, 35, 19, 35, P["k3"])
    _fill_rect(px, w, h, 90, 34, 104, 34, P["k3"])

    # Hand-crafted hilltop desert citadel watchtower + side arch on left mesa (x=14, y=15..30)
    tower = [
        "....kfff...",
        "....kff....",
        "....k......",
        "..k.k.k.k..",
        "..kkkkkkr..",
        "..k2kk2kr..",
        "...knnnr...",
        "...k2n2r...",
        "...k2k2r...",
        "...kk2kr...",
        "...k2n2r...",
        "...k2k2r...",
        ".kkkkkkkkk.",
        ".k2k222k2r.",
        ".k2k.n.k2r.",
        ".kkk...kkr.",
    ]
    tpal = {"k": P["k0"], "2": P["k1"], "r": P["rl"], "n": P["sn"], "f": P["fl"]}
    _stamp(px, w, h, 14, 15, tower, tpal)
    # Small low companion wall parapet left of tower
    _fill_rect(px, w, h, 8, 28, 14, 30, P["k0"])
    px[9, 27] = px[11, 27] = px[13, 27] = P["k0"]

    # Foreground dark canyon rim + terraced sandstone floor (zero diagonal stripe slop!)
    _draw_ridge(px, w, h, [
        (0, 38), (18, 37), (31, 40), (47, 42), (63, 41), (79, 39), (94, 37), (107, 38),
    ], P["k1"], cap_col=P["k2"], cap_h=1)
    _draw_ridge(px, w, h, [
        (0, 42), (22, 41), (38, 44), (58, 45), (77, 43), (95, 41), (107, 42),
    ], P["k0"])
    # Subtle golden sunlight streak catching canyon floor ridge
    for rx in range(69, 80):
        px[rx, 40] = P["k3"] if rx % 2 == 0 else P["s4"]
    for rx in range(47, 57):
        px[rx, 42] = P["k3"]
    # Tiny desert saguaro cactus silhouettes (left & right foreground)
    cactus = [
        "..k..",
        "k.k..",
        "kkk.k",
        "..kkk",
        "..k..",
        "..k..",
    ]
    _stamp(px, w, h, 34, 35, cactus, {"k": P["k0"]})
    _stamp(px, w, h, 96, 33, cactus, {"k": P["k0"]})

    return _frame_banner(im, P["k2"])


def make_banner_slate(w=108, h=48):
    """Alpine Frost Peaks & Moonlight — 14 indexed hue-shifted cool colors."""
    P = {
        "s0": hx("#0A0E19"),  # abyssal indigo-slate zenith
        "s1": hx("#121A2B"),  # upper night sky
        "s2": hx("#1C2840"),  # mid steel-blue sky
        "s3": hx("#2B3D5E"),  # lower slate sky
        "s4": hx("#425A82"),  # misty periwinkle horizon
        "m0": hx("#162033"),  # distant mountain silhouette
        "r0": hx("#0D1422"),  # shadowed mountain rock face
        "r1": hx("#1F2E47"),  # mid cool rock facet
        "r2": hx("#394E70"),  # sunlit rock ridge
        "n0": hx("#7A92B5"),  # shaded snow
        "n1": hx("#B4C7E0"),  # mid sunlit snow
        "n2": hx("#EBF2FA"),  # bright crisp snow cap / moon core / star
        "fg": hx("#080D17"),  # foreground alpine pine silhouette
        "mt": hx("#5B749C"),  # soft valley mist highlight
    }
    im = Image.new("RGBA", (w, h), P["s0"])
    px = im.load()

    # Crisp 5-band twilight-steel sky
    _draw_sky_bands(px, w, h, [(9, "s0"), (15, "s1"), (21, "s2"), (28, "s3"), (48, "s4")], P, seam=2)

    # Crisp slanted crescent moon upper-left (x=15, y=12)
    crescent = [
        "..nn..",
        ".nn0..",
        "nn0...",
        "nn....",
        "nn0...",
        ".nn0..",
        "..nn..",
    ]
    _stamp(px, w, h, 12, 9, crescent, {"n": P["n2"], "0": P["n1"]})

    # Delicate asymmetric 4-point star constellation (NO sine-wave checkerboard!)
    _star_cross(px, w, h, 28, 9, P["n2"], P["s4"])
    _star_cross(px, w, h, 72, 9, P["n2"], P["s4"])
    _star_cross(px, w, h, 96, 8, P["n1"], P["s3"])
    for sx, sy in (
        (7, 15), (22, 14), (35, 11), (67, 13), (79, 11),
        (88, 12), (101, 13), (40, 8), (64, 8), (92, 16),
    ):
        px[sx, sy] = P["n2"] if (sx + sy) % 3 == 0 else P["n0"]

    # Distant background Alpine ridge
    _draw_ridge(px, w, h, [
        (0, 32), (12, 26), (25, 29), (39, 25), (54, 30),
        (69, 24), (82, 28), (97, 23), (107, 27),
    ], P["m0"])

    # Helper for a single directional-lit craggy Alpine peak (top-left key light!)
    def draw_peak(peak_x, peak_y, left_x, right_x, base_y, snow_drop):
        for y in range(peak_y, min(h, base_y + 1)):
            t = (y - peak_y) / max(1, base_y - peak_y)
            xl = round(peak_x - (peak_x - left_x) * t)
            xr = round(peak_x + (right_x - peak_x) * t)
            # Jagged winding ridge spine (NOT a straight vertical line!)
            wiggle = [0, 1, 1, 0, -1, 0, 1, 2, 1, 0, 1, 0, -1, 0, 1, 2, 2, 1, 0, 1, 0, -1, 0, 1]
            spine = peak_x + wiggle[(y - peak_y) % len(wiggle)] + int(t * 2)
            for x in range(max(0, xl), min(w, xr + 1)):
                in_snow = (y - peak_y) < snow_drop + ((x * 3 + y) % 3) - 1
                if x <= spine:
                    if in_snow:
                        px[x, y] = P["n2"] if (x - xl <= 2 or y - peak_y < 4) else P["n1"]
                    else:
                        px[x, y] = P["r2"] if (x - xl <= 1) else P["r1"]
                else:
                    if in_snow and (x - spine) <= max(1, (snow_drop - (y - peak_y)) // 2):
                        px[x, y] = P["n0"]
                    else:
                        px[x, y] = P["r1"] if (x - spine == 1 and y % 2 == 0) else P["r0"]

    # Asymmetric 3-peak range (hero jagged peak right-third, strong peak left-third, low shoulder)
    draw_peak(peak_x=22, peak_y=18, left_x=-2, right_x=44, base_y=39, snow_drop=8)
    draw_peak(peak_x=73, peak_y=21, left_x=52, right_x=94, base_y=39, snow_drop=7)
    draw_peak(peak_x=89, peak_y=14, left_x=66, right_x=112, base_y=40, snow_drop=11)

    # Soft drifting valley mist puffs nestled along mountain base (y=34..39)
    mist = [
        "...tttttt...",
        ".tt444444tt.",
        "444433334444",
    ]
    mpal = {"t": P["mt"], "4": P["s4"], "3": P["s3"]}
    for mx, my in ((4, 34), (24, 35), (46, 36), (62, 35), (82, 34), (96, 35)):
        _stamp(px, w, h, mx, my, mist, mpal)
    # Mist base band
    _fill_rect(px, w, h, 0, 38, w - 1, 40, P["s3"])
    for x in range(w):
        if x % 2 == 0:
            px[x, 38] = P["s4"]
        px[x, 40] = P["m0"] if x % 2 else P["s3"]

    # Crisp irregular silhouette alpine pine forest along foreground bottom (NO dotted grid!)
    _fill_rect(px, w, h, 0, 42, w - 1, h - 1, P["fg"])
    tree_heights = [
        (3, 6), (7, 9), (12, 7), (16, 10), (21, 6), (25, 8), (30, 5), (34, 7),
        (39, 5), (44, 6), (50, 5), (56, 6), (61, 5), (66, 7), (71, 6), (76, 9),
        (81, 7), (86, 10), (91, 8), (96, 6), (100, 9), (104, 7),
    ]
    for tx, th in tree_heights:
        top = 43 - th
        for dy in range(th + 2):
            yy = top + dy
            half = dy // 2
            for dx in range(-half, half + 1):
                xx = tx + dx
                if 0 <= xx < w and 0 <= yy < h:
                    # Tiny crisp left-lit moonlight rim on tall spires
                    if dx == -half and dy % 2 == 1 and th >= 8:
                        px[xx, yy] = P["r1"]
                    else:
                        px[xx, yy] = P["fg"]

    return _frame_banner(im, P["r1"])


def make_banner_profile(w=212, h=35):
    """CelestiaEarth Aurora Archipelago — EXACT <= 14 indexed colors (down from 1,502!).
    Zero float alpha, zero smooth RGB gradients, zero blurry halos.
    Left ~55% fades into deep calm obsidian via stepped Bayer dither for razor-sharp
    white player name & rank readability.
    """
    P = {
        "k0": hx("#080D18"),  # deep obsidian night (matches profile card & vignette)
        "s0": hx("#0D162B"),  # upper midnight sky / deep ocean
        "s1": hx("#142442"),  # mid night sky / mid ocean
        "s2": hx("#1E3861"),  # lower indigo sky / near-horizon ocean
        "s3": hx("#2C5285"),  # horizon glow / wave reflection
        "a0": hx("#1F5E66"),  # aurora dim teal upper fade
        "a1": hx("#32A38D"),  # aurora rich emerald-cyan mid curtain
        "a2": hx("#7AE8B8"),  # aurora bright luminous mint lower ribbon
        "mb": hx("#B2CDEC"),  # pale blue moon shadow / star / bright shimmer
        "mo": hx("#F7F1D4"),  # warm ivory moon & star core
        "i0": hx("#070F1C"),  # near island & pine silhouette
        "i1": hx("#0F2036"),  # distant island ridge silhouette
        "lm": hx("#F5BE42"),  # warm golden coastal lantern beacon
        "tr": hx("#1D6B4F"),  # subtle emerald pine accent on island
    }
    im = Image.new("RGBA", (w, h), P["s0"])
    px = im.load()
    horizon = max(18, int(h * 0.68))

    # Crisp 4-band midnight sky
    b1 = max(5, horizon // 4)
    b2 = max(10, horizon // 2)
    b3 = max(14, (horizon * 3) // 4)
    _draw_sky_bands(px, w, horizon, [(b1, "s0"), (b2, "s1"), (b3, "s2"), (horizon, "s3")], P, seam=2)

    # Crisp vertical curtain-style pixel-art aurora borealis ribbon (right 65% of banner!)
    # Hand-authored smooth stepped wave curve via piecewise keypoints
    ax_start = int(w * 0.38)
    ax_end = int(w * 0.96)
    a_span = max(1, ax_end - ax_start)
    aurora_pts = [
        (0.00, 0.56), (0.14, 0.44), (0.28, 0.36), (0.42, 0.46),
        (0.56, 0.30), (0.72, 0.22), (0.86, 0.34), (1.00, 0.42),
    ]
    for x in range(ax_start, ax_end):
        u = (x - ax_start) / a_span
        # Interpolate wave bottom edge
        v = aurora_pts[-1][1]
        for i in range(len(aurora_pts) - 1):
            u0, v0 = aurora_pts[i]
            u1, v1 = aurora_pts[i + 1]
            if u0 <= u <= u1:
                t = (u - u0) / max(1e-6, u1 - u0)
                v = v0 + (v1 - v0) * t
                break
        by = int(horizon * v)
        # Taper aurora strength cleanly at left & right ends
        env = min(1.0, u * 4.5, (1.0 - u) * 5.0)
        # Vertical curtain height varies subtly per column (authentic pixel-art aurora!)
        curtain_h = int((5 + ((x * 5) % 4)) * env)
        if curtain_h <= 1:
            continue
        # Bright wavy bottom ribbon (1px solid a2 in strong center, dithered at ends)
        if 1 <= by < horizon - 2:
            if env > 0.65 and (x % 3 != 0 or env > 0.85):
                px[x, by] = P["a2"]
            elif (x + by) % 2 == 0:
                px[x, by] = P["a1"]
        # Rising vertical curtain streaks (a1 -> a0 -> sky via ordered vertical dither)
        for dy in range(1, curtain_h + 1):
            yy = by - dy
            if yy < 1:
                break
            frac = dy / curtain_h
            # Subtle vertical ray ribbing (x % 2 / x % 3)
            ray = ((x * 3 + dy) % 4)
            if frac < 0.38:
                px[x, yy] = P["a2"] if (dy == 1 and x % 2 == 0 and env > 0.7) else P["a1"]
            elif frac < 0.72:
                if ray != 0 or (x + yy) % 2 == 0:
                    px[x, yy] = P["a0"] if frac > 0.52 else P["a1"]
            else:
                if (x + yy) % 2 == 0 and x % 3 != 2:
                    px[x, yy] = P["a0"]

    # Crisp crescent moon on upper right with 1-step checkerboard halo
    mx = int(w * 0.86)
    my = max(7, int(horizon * 0.34))
    for dy in range(-6, 7):
        for dx in range(-6, 7):
            d2 = dx * dx + dy * dy
            xx, yy = mx + dx, my + dy
            if 1 <= xx < w - 1 and 1 <= yy < horizon - 2 and 12 < d2 <= 30:
                if (xx + yy) % 2 == 0 and px[xx, yy] in (P["s0"], P["s1"], P["s2"]):
                    px[xx, yy] = P["s3"]
    cmoon = [
        "..mm..",
        "...mm.",
        "....mm",
        "....mm",
        "...bmm",
        "..bbm.",
        ".bbb..",
    ]
    _stamp(px, w, h, mx - 3, my - 3, cmoon, {"m": P["mo"], "b": P["mb"]})

    # Delicate asymmetric 4-point cross stars & crisp 1px pinpricks
    star_crosses = [
        (int(w * 0.44), 5), (int(w * 0.62), 4), (int(w * 0.76), 6), (int(w * 0.94), 6),
    ]
    for sx, sy in star_crosses:
        if 2 <= sy < horizon - 6:
            _star_cross(px, w, h, sx, sy, P["mo"], P["s3"])
    star_dots = [
        (0.18, 0.22), (0.26, 0.38), (0.34, 0.18), (0.40, 0.32), (0.50, 0.16),
        (0.55, 0.28), (0.68, 0.18), (0.71, 0.42), (0.80, 0.22), (0.91, 0.44),
        (0.96, 0.30), (0.48, 0.50), (0.59, 0.48), (0.31, 0.52), (0.22, 0.16),
    ]
    for ux, uy in star_dots:
        sx, sy = int(w * ux), max(2, int(horizon * uy))
        if px[sx, sy] in (P["s0"], P["s1"], P["s2"]):
            px[sx, sy] = P["mo"] if (sx + sy) % 3 == 0 else P["mb"]

    # Asymmetric layered distant & near archipelago island silhouettes (right-weighted!)
    far_pts = [
        (0, horizon), (int(w * 0.46), horizon), (int(w * 0.54), horizon - 3),
        (int(w * 0.61), horizon - 2), (int(w * 0.69), horizon - 6),
        (int(w * 0.76), horizon - 3), (int(w * 0.84), horizon - 8),
        (int(w * 0.92), horizon - 5), (w - 1, horizon - 2),
    ]
    _draw_ridge(px, w, h, far_pts, P["i1"], y_bottom=horizon)

    near_pts = [
        (0, horizon), (int(w * 0.58), horizon), (int(w * 0.64), horizon - 3),
        (int(w * 0.71), horizon - 4), (int(w * 0.77), horizon - 1),
        (int(w * 0.83), horizon - 2), (int(w * 0.89), horizon - 5),
        (int(w * 0.95), horizon - 4), (w - 1, horizon - 1),
    ]
    _draw_ridge(px, w, h, near_pts, P["i0"], y_bottom=horizon)

    # Tiny cozy emerald pine spires & warm coastal lighthouse beacon on right-center island
    bx = int(w * 0.68)
    for tx, th, acc in ((bx - 6, 4, False), (bx - 4, 5, True), (bx + 4, 4, False),
                        (bx + 7, 5, True), (int(w * 0.90), 5, False), (int(w * 0.93), 4, True)):
        for dy in range(th):
            yy = horizon - 3 - (th - 1 - dy)
            hw = dy // 2
            for dx in range(-hw, hw + 1):
                if 0 <= tx + dx < w and 0 <= yy < horizon:
                    px[tx + dx, yy] = P["tr"] if (acc and dx == -hw and dy == 1) else P["i0"]
    # Miniature coastal watch-beacon with 2 glowing warm lantern pixels
    beacon = [
        ".i.",
        "ili",
        "imi",
        "iii",
    ]
    _stamp(px, w, h, bx - 1, horizon - 7, beacon, {"i": P["i0"], "l": P["lm"], "m": P["mo"]})

    # Ocean bands (start AT horizon so sky/aurora/moon/islands remain intact!)
    mid_sea = horizon + max(3, (h - horizon) // 2)
    _draw_sky_bands(px, w, h, [(mid_sea, "s1"), (h, "s0")], P, seam=1, y_start=horizon)
    for x in range(w):
        # Soft broken horizon sheen stronger under moon & open bay
        px[x, horizon] = P["s2"] if x < int(w * 0.45) else (P["s3"] if (x % 2 == 0 or abs(x - mx) < 10) else P["s2"])

    # Subtle aurora reflection tint + crisp broken moon & beacon reflections on water
    for dy in range(1, h - horizon):
        yy = horizon + dy
        # Aurora mint shimmer strip around x = 0.56..0.76
        if dy <= 5 and dy % 2 == 1:
            ax0 = int(w * 0.52) + dy * 3
            ax1 = ax0 + max(3, 14 - dy * 2)
            for rx in range(ax0, min(w - 1, ax1)):
                if (rx + dy) % 2 == 0:
                    px[rx, yy] = P["a0"] if dy > 2 else P["a1"]
        # Moon reflection column
        span = 3 if dy == 1 else max(1, 4 - (dy // 2))
        if dy % 2 == 1 or dy == 2:
            for dx in range(-span, span + 1):
                rx = mx + dx
                if 0 <= rx < w:
                    px[rx, yy] = P["mo"] if (abs(dx) == 0 and dy <= 5) else (P["mb"] if abs(dx) <= 1 and dy <= 4 else (P["mb"] if abs(dx) <= 2 and dy == 1 else P["s3"]))
        # Warm beacon reflection dot
        if dy in (1, 3, 5) and 0 <= bx < w:
            px[bx, yy] = P["lm"]

    # Organic varied perspective wave glints across ocean
    for ux, ln, dy, ck in (
        (0.42, 4, 2, "s2"), (0.48, 6, 4, "s2"), (0.60, 5, 3, "s3"),
        (0.75, 4, 2, "s3"), (0.72, 7, 6, "s2"), (0.93, 5, 4, "s2"),
        (0.55, 8, 7, "s2"), (0.64, 5, 8, "s3"), (0.79, 6, 9, "s2"),
    ):
        yy = horizon + dy
        if yy < h - 1:
            x0 = int(w * ux)
            for rx in range(x0, min(w - 1, x0 + ln)):
                px[rx, yy] = P[ck]

    # Subtle natural twilight shadow falloff on the left (1-step ramp shift + 2px checker seam,
    # zero harsh wide screen-door Bayer block!) so white name & rank text stay razor-sharp.
    step_down = {
        P["s3"]: P["s2"], P["s2"]: P["s1"], P["s1"]: P["s0"], P["s0"]: P["k0"],
        P["a2"]: P["a1"], P["a1"]: P["a0"], P["a0"]: P["s1"],
        P["i1"]: P["i0"], P["i0"]: P["k0"],
        P["mo"]: P["mb"], P["mb"]: P["s2"],
    }
    def darken(col, n):
        for _ in range(n):
            col = step_down.get(col, col)
        return col
    for y in range(h):
        curve = int(((y - h * 0.40) ** 2) * 0.03)
        for x in range(w):
            if y >= h - 2:
                if y == h - 1 and h < 40:
                    px[x, y] = P["k0"]
                elif (x + y) % 2 == 0 or x < int(w * 0.55):
                    px[x, y] = darken(px[x, y], 1 if y == h - 2 else 2)
                continue
            xc = x - curve
            bt = BAYER4[y & 3][x & 3] / 16.0
            shifts = 0
            for thr in (int(w * 0.64), int(w * 0.50), int(w * 0.36)):
                u = (thr - xc) / 10.0  # 10px ordered Bayer4 feather between 1-step tones
                if u >= 1.0 or (u > 0.0 and u > bt):
                    shifts += 1
            if shifts > 0:
                px[x, y] = darken(px[x, y], shifts)

    if h >= 40:
        _fill_rect(px, w, h, 0, h - 1, w - 1, h - 1, P["s2"])
    return im


# ===========================================================================
# 3. 24 HAND-CRAFTED 16x16 SEL-OUT RPG/MINECRAFT-GRADE ICONS (1:1 texels!)
# ===========================================================================

def _glyph(rows, pal):
    assert len(rows) == 16, f"Expected 16 rows, got {len(rows)}"
    im = Image.new("RGBA", (16, 16), CLEAR)
    px = im.load()
    for y, row in enumerate(rows):
        assert len(row) == 16, f"Row {y} len {len(row)} != 16"
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = pal[ch]
    return im


def make_icons_16():
    """Return ordered list of 24 (name, 16x16 RGBA Image) matching indices 0..23."""
    # Hue-shifted shared RPG material palette (ZERO flat #000000 outlines!)
    M = {
        # Gold / brass ramp (warm brown outline -> amber -> gold -> pale cream)
        "g0": hx("#3B2010"), "g1": hx("#7A4318"), "g2": hx("#B8701E"),
        "g3": hx("#E8A82A"), "g4": hx("#FCD856"), "g5": hx("#FFF7C2"),
        # Iron / steel ramp (cool indigo-slate outline -> blue-steel -> bright silver)
        "i0": hx("#1A1F30"), "i1": hx("#3B4761"), "i2": hx("#6A7B9C"),
        "i3": hx("#A6B7D4"), "i4": hx("#E2ECF7"), "i5": hx("#FFFFFF"),
        # Diamond / sapphire ramp (deep navy outline -> cobalt -> sky -> ice cyan)
        "b0": hx("#111D3B"), "b1": hx("#1F3F7A"), "b2": hx("#3070C4"),
        "b3": hx("#59B0F5"), "b4": hx("#A6E4FF"),
        # Emerald / jade ramp (deep forest outline -> jade -> emerald -> mint)
        "e0": hx("#0D2620"), "e1": hx("#17523A"), "e2": hx("#288F56"),
        "e3": hx("#52D170"), "e4": hx("#B3FF9E"),
        # Ruby / crimson ramp (deep wine outline -> crimson -> coral -> soft pink)
        "r0": hx("#38101E"), "r1": hx("#7D1F32"), "r2": hx("#C93446"),
        "r3": hx("#F5646B"), "r4": hx("#FFB8B3"),
        # Wood / leather ramp (dark espresso -> walnut -> saddle -> warm tan)
        "w0": hx("#2B1610"), "w1": hx("#592E1C"), "w2": hx("#8A4C2A"),
        "w3": hx("#BD7542"), "w4": hx("#E3A86E"),
        # Parchment / cream ramp
        "p0": hx("#3B2E28"), "p1": hx("#8C7A68"), "p2": hx("#C9BA9F"),
        "p3": hx("#EDE4D0"), "p4": hx("#FCF9F0"),
        # Amethyst / ender teal accent
        "t0": hx("#0D242E"), "t1": hx("#165B6B"), "t2": hx("#25A6A6"),
        "t3": hx("#6CE8D5"), "t4": hx("#D1FFF5"),
    }

    def g(rows, lut):
        pal = {k: M[v] for k, v in lut.items()}
        return _glyph(rows, pal)

    # 0. star — Faceted 4-point celestial star (gold + cream bevel)
    star = g([
        "................",
        ".......o........",
        "......o5o.......",
        "......o54o......",
        ".....o5432o.....",
        "....o543321o....",
        "..oo54433221oo..",
        ".o554433322111o.",
        "..oo43332211oo..",
        "....o332211o....",
        ".....o3211o.....",
        "......o21o......",
        "......o11o......",
        ".......oo.......",
        "................",
        "................",
    ], {"o": "g0", "1": "g1", "2": "g2", "3": "g3", "4": "g4", "5": "g5"})

    # 1. coin — Gleaming embossed royal gold coin with crisp center emblem
    coin = g([
        "................",
        ".....oooooo.....",
        "...oo444432oo...",
        "..o4544333221o..",
        ".o454222221121o.",
        ".o442444432211o.",
        ".o432445443211o.",
        ".o332453343211o.",
        ".o332445442211o.",
        ".o322344432211o.",
        ".o221222221111o.",
        "..o2211111121o..",
        "...oo112211oo...",
        ".....oooooo.....",
        "................",
        "................",
    ], {"o": "g0", "1": "g1", "2": "g2", "3": "g3", "4": "g4", "5": "g5"})

    # 2. gem — Faceted sapphire/diamond crystal
    gem = g([
        "................",
        "................",
        "....oooooooo....",
        "...o44333322o...",
        "..o4544332211o..",
        ".o444333322111o.",
        ".o334443322111o.",
        ".o233443322111o.",
        "..o2333322111o..",
        "...o22332211o...",
        "....o223211o....",
        ".....o2221o.....",
        "......o21o......",
        ".......oo.......",
        "................",
        "................",
    ], {"o": "b0", "1": "b1", "2": "b2", "3": "b3", "4": "b4", "5": "i5"})

    # 3. shield — Classic heraldic iron-rimmed kite shield with azure emblem
    shield = g([
        "................",
        "..oooooooooooo..",
        ".o443333322211o.",
        ".o43bbbbbbbb21o.",
        ".o32b344322121o.",
        ".o32b3gg321121o.",
        ".o32bggggg2111o.",
        ".o22b3gg221111o.",
        "..o2b2gg21111o..",
        "..o2b22221111o..",
        "...o2b221111o...",
        "....o2b1111o....",
        ".....o2111o.....",
        "......o11o......",
        ".......oo.......",
        "................",
    ], {"o": "i0", "1": "i1", "2": "i2", "3": "i3", "4": "i4", "b": "b2", "g": "g4"})

    # 4. flag — Claim banner pennant waving from gilded wooden pole
    flag = g([
        "................",
        "...oo...........",
        "..og4o..........",
        "..og2oooooo.....",
        "...ow444332ooo..",
        "...ow433322112o.",
        "...ow332222221o.",
        "...ow322112211o.",
        "...ow2211111ooo.",
        "...owoooooo.....",
        "...ow...........",
        "...ow...........",
        "...ow...........",
        "..oo1o..........",
        "..oooo..........",
        "................",
    ], {"o": "w0", "w": "w2", "1": "r1", "2": "r2", "3": "r3", "4": "r4", "g": "g4"})

    # 5. sword — Diagonal diamond-blue blade, gold crossguard, leather hilt
    sword = g([
        "................",
        "............ooo.",
        "...........o445o",
        "..........o4434o",
        ".........o4332o.",
        "........o4322o..",
        ".......o4322o...",
        "......o4322o....",
        "..oo.o4322o.....",
        "..oGo4322o......",
        "...oG322o.......",
        "....oGGGo.......",
        "...owgoGo.......",
        "..ow1o.oo.......",
        ".oG1o...........",
        ".ooo............",
    ], {"o": "b0", "2": "b2", "3": "b3", "4": "b4", "5": "i5", "G": "g3", "g": "g1", "w": "w2", "1": "w3"})

    # 6. pick — Classic 45-deg oak-handled diamond/steel miner pickaxe
    pick = g([
        "................",
        "......ooooo.....",
        "....oo44432oo...",
        "...o443332223o..",
        "...oo122oo3223o.",
        ".....ooo.oW3222o",
        "........oWwo221o",
        ".......oWwo.o21o",
        "......oWwo..o11o",
        ".....oWwo...o1o.",
        "....oWwo.....o..",
        "...oWwo.........",
        "..oWwo..........",
        ".ow1o...........",
        ".ooo............",
        "................",
    ], {"o": "i0", "1": "i1", "2": "b2", "3": "b3", "4": "b4", "W": "w3", "w": "w2"})

    # 7. vote — Emerald-green ballot box / glowing ribbon gift crate
    vote = g([
        "................",
        "....ooo..ooo....",
        "...o433oo332o...",
        "...o32233221o...",
        "..oooooooooooo..",
        ".o3333g44g2221o.",
        ".o2222g43g1111o.",
        "..oooooooooooo..",
        "..o222g43g111o..",
        "..o322g43g111o..",
        "..o322g32g111o..",
        "..o221g32g111o..",
        "..o211g21g111o..",
        "..o111g21g111o..",
        "..oooooooooooo..",
        "................",
    ], {"o": "r0", "1": "r1", "2": "r2", "3": "r3", "4": "r4", "g": "g4"})

    # 8. kd — Crossed crimson-accented combat skull trophy (clean sel-out)
    kd = g([
        "................",
        "....oooooooo....",
        "...o44444332o...",
        "..o4554443321o..",
        "..o4444443321o..",
        "..o44oo44oo21o..",
        "..o44or44or21o..",
        "..o33oo43oo11o..",
        "...o333oo221o...",
        "....o333321o....",
        "....o3o3o2o.....",
        "....o2o2o1o.....",
        "....ooooooo.....",
        "................",
        "................",
        "................",
    ], {"o": "i0", "1": "i1", "2": "i2", "3": "i3", "4": "i4", "5": "i5", "r": "r3"})

    # 9. compass — Brass adventurer compass with ruby north needle
    compass = g([
        "................",
        "......oooo......",
        ".....og43go.....",
        "...oogg43ggoo...",
        "..og4o3332og2o..",
        ".og4o344432og2o.",
        ".og3o342r32og1o.",
        ".og3o33rr22og1o.",
        ".og2o324r21og1o.",
        ".og2o22ii11og1o.",
        "..og2o2i11og1o..",
        "...oogg21ggoo...",
        ".....oooooo.....",
        "................",
        "................",
        "................",
    ], {"o": "g0", "g": "g2", "4": "g4", "3": "p3", "2": "p2", "1": "p1", "r": "r3", "i": "b2"})

    # 10. globe — CelestiaEarth miniature planet (emerald continents + cloud + specular)
    globe = g([
        "................",
        ".....oooooo.....",
        "...oo443322oo...",
        "..o454ee32211o..",
        ".o443eeE22ee11o.",
        ".o33eeEE22eee1o.",
        ".o332eeE221ee1o.",
        ".o3222e2211111o.",
        ".o222222ee1111o.",
        ".o22ee2eee1111o.",
        ".o21eee2ee1111o.",
        "..o11e2211111o..",
        "...oo111111oo...",
        ".....oooooo.....",
        "................",
        "................",
    ], {"o": "b0", "1": "b1", "2": "b2", "3": "b3", "4": "b4", "5": "i5", "e": "e2", "E": "e4"})

    # 11. leaf — Vibrant sunlit survival/nature leaf with curved stem
    leaf = g([
        "................",
        ".........ooooo..",
        ".......oo44432o.",
        "......o4443332o.",
        ".....o44332321o.",
        "....o433342221o.",
        "...o4332432211o.",
        "...o3324322111o.",
        "..o3224322111o..",
        "..o324221111o...",
        "..o2421111oo....",
        "..owooooooo.....",
        ".ow1o...........",
        ".ooo............",
        "................",
        "................",
    ], {"o": "e0", "1": "e1", "2": "e2", "3": "e3", "4": "e4", "w": "w2"})

    # 12. pin — Emerald/jade waypoint teardrop marker with gleaming core
    pin = g([
        "................",
        ".....oooooo.....",
        "...oo443322oo...",
        "..o4433322211o..",
        "..o433oooo211o..",
        "..o33o5443o11o..",
        "..o33o4332o11o..",
        "..o322oooo111o..",
        "...o22222111o...",
        "....o222111o....",
        ".....o2211o.....",
        "......o21o......",
        "......o11o......",
        ".......oo.......",
        "................",
        "................",
    ], {"o": "e0", "1": "e1", "2": "e2", "3": "e3", "4": "e4", "5": "i5"})

    # 13. book — Warm leather-bound codex with gold clasp & crimson bookmark
    book = g([
        "................",
        "....ooooooooo...",
        "...ow4443332wo..",
        "..ow433333222wo.",
        "..ow33gg33221wo.",
        "..ow333333221wo.",
        "..ow332222221wo.",
        "..ow332222111wo.",
        "..ow222221111wo.",
        "..ow221111111wo.",
        "..owooooooooowo.",
        "..owppppppppppo.",
        "..owpp1rpp1pppo.",
        "...oooo4oooooo..",
        ".......rr.......",
        "................",
    ], {"o": "w0", "w": "w1", "1": "w1", "2": "w2", "3": "w3", "4": "w4", "g": "g4", "p": "p3", "r": "r3"})

    # 14. user — Crisp sapphire-cloaked explorer portrait with warm ivory face & gold clasp
    user = g([
        "................",
        "....oooooooo....",
        "...o33322211o...",
        "..o32ffffff11o..",
        "..o2ffffffff1o..",
        "..o2ffoffofs1o..",
        "..o2fssssssp1o..",
        "...oossppppoo...",
        "..oo33bggb21oo..",
        ".o3433bggb2211o.",
        ".o33322bb22111o.",
        ".o232222221111o.",
        ".o222221111111o.",
        ".o221111111111o.",
        "..oooooooooooo..",
        "................",
    ], {"o": "b0", "1": "b1", "2": "b2", "3": "b3", "4": "b4", "f": "p4", "s": "p3", "p": "p2", "b": "g2", "g": "g4"})

    # 15. bag — Stitched leather explorer satchel / money pouch with gold buckle
    bag = g([
        "................",
        ".....oooooo.....",
        "....ow3322wo....",
        ".....ooggoo.....",
        "...oow4332woo...",
        "..ow44333221wo..",
        "..ow43322211wo..",
        ".ow332oogoo11wo.",
        ".ow332og4go11wo.",
        ".ow322oogoo11wo.",
        ".ow3222221111wo.",
        ".ow2222211111wo.",
        "..ow22111111wo..",
        "...oowwwwwwwo...",
        ".....oooooo.....",
        "................",
    ], {"o": "w0", "w": "w1", "1": "w1", "2": "w2", "3": "w3", "4": "w4", "g": "g4"})

    # 16. pearl — Luminous swirling ender-teal teleport orb with crescent sheen
    pearl = g([
        "................",
        ".....oooooo.....",
        "...oo223321oo...",
        "..o2454332211o..",
        ".o245322211111o.",
        ".o343211001221o.",
        ".o332100001232o.",
        ".o232100301232o.",
        ".o221100001221o.",
        ".o121110011221o.",
        ".o112211112321o.",
        "..o1222222321o..",
        "...oo122211oo...",
        ".....oooooo.....",
        "................",
        "................",
    ], {"o": "t0", "0": "b0", "1": "t1", "2": "t2", "3": "t3", "4": "t4", "5": "i5"})

    # 17. gear — Precision beveled silver-steel cogwheel
    gear = g([
        "................",
        "......oooo......",
        "..oo..o43o..oo..",
        ".o43ooo43ooo32o.",
        ".o443333322221o.",
        "..o432oooo221o..",
        ".oo32oo..oo21oo.",
        ".o432o....o211o.",
        ".o322o....o211o.",
        ".oo21oo..oo11oo.",
        "..o321oooo111o..",
        ".o322221111111o.",
        ".o21ooo21ooo11o.",
        "..oo..o21o..oo..",
        "......oooo......",
        "................",
    ], {"o": "i0", "1": "i1", "2": "i2", "3": "i3", "4": "i4"})

    # 18. chest — Sturdy oak adventurer chest with iron bands & gold lock clasp
    chest = g([
        "................",
        "................",
        "..oooooooooooo..",
        ".ow4443333221wo.",
        ".ow3i333333i1wo.",
        ".ow3i222222i1wo.",
        ".ooooooggoooooo.",
        ".ow2i2og4goi1wo.",
        ".ow2i2og2goi1wo.",
        ".ow2i22oo21i1wo.",
        ".ow2i222111i1wo.",
        ".ow1i111111i1wo.",
        ".ow1111111111wo.",
        "..oooooooooooo..",
        "................",
        "................",
    ], {"o": "w0", "w": "w1", "1": "w1", "2": "w2", "3": "w3", "4": "w4", "i": "i2", "g": "g4"})

    # 19. home — Cozy pitched crimson-roof cottage with warm cream walls & glowing window
    home = g([
        "................",
        ".......oo.......",
        "......orRo......",
        ".....orRrro.....",
        "....orRrrddo....",
        "...orRrrrdddo...",
        "..orRrrrrddddo..",
        ".oooooooooooooo.",
        "..o4433333322o..",
        "..o43oo3oo322o..",
        "..o4owWogg321o..",
        "..o3owWogg321o..",
        "..o3owWo33221o..",
        "..o2owWo22211o..",
        "..oooooooooooo..",
        "................",
    ], {"o": "w0", "R": "r4", "r": "r2", "d": "r1", "4": "p4", "3": "p3", "2": "p2", "1": "p1", "W": "w3", "w": "w2", "g": "g4"})

    # 20. heart — Glossy faceted ruby health/friend heart
    heart = g([
        "................",
        "................",
        "..oooo....oooo..",
        ".o4433oooo3322o.",
        "o454433oo333221o",
        "o45433333332211o",
        "o44333333322211o",
        "o33333333222111o",
        ".o333333222111o.",
        "..o3333222111o..",
        "...o22222111o...",
        "....o222111o....",
        ".....o2211o.....",
        "......o11o......",
        ".......oo.......",
        "................",
    ], {"o": "r0", "1": "r1", "2": "r2", "3": "r3", "4": "r4", "5": "i5"})

    # 21. mail — Crisp cream parchment envelope with ruby wax seal
    mail = g([
        "................",
        "................",
        "................",
        ".oooooooooooooo.",
        ".o444333333222o.",
        ".o414433332212o.",
        ".o441433332122o.",
        ".o4441r4r31222o.",
        ".o3433rrr23221o.",
        ".o33313r312211o.",
        ".o331333321211o.",
        ".o222222222111o.",
        ".oooooooooooooo.",
        "................",
        "................",
        "................",
    ], {"o": "p0", "1": "p1", "2": "p2", "3": "p3", "4": "p4", "r": "r3"})

    # 22. paper — Rolled parchment scroll with dark ink lines & gold rod
    paper = g([
        "................",
        "...oooooooooo...",
        "..o444433332o...",
        "..o441111112ooo.",
        "..o444433332o2o.",
        "..o431111122ooo.",
        "..o433333222o...",
        "..o431111222o...",
        "..o333332221o...",
        "..o331111121o...",
        "..o333322211o...",
        ".oo332222111o...",
        ".o2o22221111o...",
        ".ooooooooooo....",
        "................",
        "................",
    ], {"o": "p0", "1": "p1", "2": "p2", "3": "p3", "4": "p4"})

    # 23. crown — Jeweled royal golden crown (sapphire + ruby + emerald)
    crown = g([
        "................",
        "................",
        ".......oo.......",
        ".oo...o54o...oo.",
        "o54o..o43o..o32o",
        "o43o.o4332o.o32o",
        "o432oo4322oo221o",
        "o43333332222211o",
        "o33r333bb33e211o",
        "o33r333bb33e211o",
        "o32222222221111o",
        ".o443333322211o.",
        ".o222222211111o.",
        "..oooooooooooo..",
        "................",
        "................",
    ], {"o": "g0", "1": "g1", "2": "g2", "3": "g3", "4": "g4", "5": "g5", "r": "r3", "b": "b3", "e": "e3"})

    return [
        ("star", star), ("coin", coin), ("gem", gem), ("shield", shield),
        ("flag", flag), ("sword", sword), ("pick", pick), ("vote", vote),
        ("kd", kd), ("compass", compass), ("globe", globe), ("leaf", leaf),
        ("pin", pin), ("book", book), ("user", user), ("bag", bag),
        ("pearl", pearl), ("gear", gear), ("chest", chest), ("home", home),
        ("heart", heart), ("mail", mail), ("paper", paper), ("crown", crown),
    ]


# ===========================================================================
# 4. HAND-CRAFTED 32x32 -> 64x64 PACK ICON (<= 14 indexed colors!)
# ===========================================================================

def make_pack_icon_clean(size=64):
    """Crisp original 32x32 -> NEAREST CelestiaEarth emblem (<= 14 colors)."""
    P = {
        "bg": hx("#111D3B"), "b2": hx("#111D3B"), "bd": hx("#1F3F7A"),
        "hi": hx("#59B0F5"), "o": hx("#0F1A36"), "s1": hx("#1C3D7A"),
        "s2": hx("#2D6CC0"), "s3": hx("#59B0F5"), "s4": hx("#A6E4FF"),
        "e1": hx("#1A5E40"), "e2": hx("#38A85E"), "e3": hx("#7EE683"),
        "g1": hx("#F5B942"), "g2": hx("#FFF7C2"),
    }
    im = Image.new("RGBA", (32, 32), P["bg"])
    px = im.load()
    # Clean chamfered dark obsidian frame with top-left subtle highlight
    for y in range(32):
        for x in range(32):
            if (x in (0, 31)) and (y in (0, 31)):
                px[x, y] = P["bg"]
            elif x == 0 or y == 0 or x == 31 or y == 31:
                px[x, y] = P["hi"] if (y == 0 or x == 0) else P["bd"]
            elif x == 1 or y == 1 or x == 30 or y == 30:
                px[x, y] = P["b2"]
            elif y == 2 or y == 29 or x == 2 or x == 29:
                px[x, y] = P["bg"]
    # Corner subtle brass rivets
    for rx, ry in ((3, 3), (28, 3), (3, 28), (28, 28)):
        px[rx, ry] = P["hi"]
    # Center 16x16 hand-crafted Earth globe framed by subtle recessed ring
    globe = dict(make_icons_16())["globe"]
    im.alpha_composite(globe, (8, 9))
    # Crisp 4-point golden North Star crest above globe
    _star_cross(px, 32, 32, 15, 5, P["g2"], P["g1"])
    px[16, 5] = P["g1"]
    px[15, 3] = P["hi"]
    # Reuse exact globe sapphire/mint ramp shades on frame stars (keeps pack.png <= 12 colors)
    for sx, sy, ck in ((6, 8, "g1"), (25, 9, "g1"), (9, 6, "hi"), (22, 6, "hi"), (6, 22, "hi"), (25, 21, "hi")):
        px[sx, sy] = P[ck]
    return im.resize((size, size), Image.Resampling.NEAREST)
