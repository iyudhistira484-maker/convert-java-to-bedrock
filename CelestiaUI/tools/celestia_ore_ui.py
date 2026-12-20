"""
100% original Minecraft Ore UI Dark pixel-art assets for CelestiaUI v3.0.0.

Design principles (zero AI-slop, zero CSS/SaaS hairlines):
  - Sharp 90-degree blocky Minecraft corners (no web border-radius or chamfer pills).
  - Crisp 1px #0F0F10 obsidian outer ink outline on every window, well, tab, and button.
  - Physical 3D slab bevels: 1px bright top highlight, 1px left/right shading, 2-3px bottom lip.
  - Deep recessed inset wells (#1D1E1F) with 1px inner top-left shadow & bottom-right catchlight.
  - Zero gradients, zero blur, zero glow, zero procedural sine-wave mountain banners.
  - Purposeful Mojang color restraint: neutral dark slate + emerald green (#3C8527) ONLY for the
    single primary CTA, crisp white active-tab/hover indicator, and real Nautical v12 icons/maps
    referenced strictly by namespace path in canvas.json (never copied into this repository).
"""
from PIL import Image, ImageDraw


def rgba(hex_str, a=255):
    h = hex_str.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


CLEAR = (0, 0, 0, 0)

# ---------------------------------------------------------------------------
# Official Minecraft Ore UI Dark palette tokens
# ---------------------------------------------------------------------------
INK          = rgba("#0F0F10")
MASK_BG      = rgba("#0F0F10")

FRAME_TOP    = rgba("#6E7073")
FRAME_LEFT   = rgba("#5A5C5F")
FRAME_FACE   = rgba("#48494A")
FRAME_RIGHT  = rgba("#353639")
FRAME_LIP    = rgba("#2B2C2E")
FRAME_EDGE   = rgba("#222325")

BODY_BG      = rgba("#2B2C2E")
BODY_SHAD_T  = rgba("#1E1F21")
BODY_SHAD_S  = rgba("#222325")

FOOTER_TOP   = rgba("#505255")
FOOTER_FACE  = rgba("#36373A")

HERO_TOP     = rgba("#54565A")
HERO_LEFT    = rgba("#434549")
HERO_FACE    = rgba("#333437")
HERO_RIGHT   = rgba("#28292C")
HERO_LIP     = rgba("#202123")

WELL_BG      = rgba("#1D1E1F")
WELL_SHAD    = rgba("#111113")
WELL_HI      = rgba("#3E4044")
SLOT_BG      = rgba("#242527")
SLOT_SHAD    = rgba("#141517")
SLOT_HI      = rgba("#4E5054")
LOGO_WELL_BG = rgba("#1B2129")

TILE_TOP     = rgba("#64666A")
TILE_LEFT    = rgba("#4F5155")
TILE_FACE    = rgba("#3E3F42")
TILE_RIGHT   = rgba("#2F3033")
TILE_LIP     = rgba("#252629")

TILE_F_TOP   = rgba("#707277")
TILE_F_LEFT  = rgba("#585A5F")
TILE_F_FACE  = rgba("#46484C")
TILE_F_RIGHT = rgba("#35363A")

TILE_D_TOP   = rgba("#38393D")
TILE_D_FACE  = rgba("#2E2F32")
TILE_D_LIP   = rgba("#212224")

ROW_ACT_TOP  = rgba("#86888D")
ROW_ACT_FACE = rgba("#56585C")
ROW_ACT_LIP  = rgba("#2B2C2F")

TAB_I_TOP    = rgba("#505256")
TAB_I_FACE   = rgba("#38393C")
TAB_I_LIP    = rgba("#252629")
TAB_H_TOP    = rgba("#787A7F")
TAB_H_FACE   = rgba("#4E5054")
TAB_A_TOP    = rgba("#8C8E93")
TAB_A_FACE   = rgba("#5C5E62")
TAB_A_LIP    = rgba("#2A2B2E")

GRN_TOP      = rgba("#6CC349")
GRN_LEFT     = rgba("#52A535")
GRN_FACE     = rgba("#3C8527")
GRN_RIGHT    = rgba("#2A641C")
GRN_LIP      = rgba("#1D4D13")
GRN_H_TOP    = rgba("#84DB60")
GRN_H_FACE   = rgba("#499E30")
GRN_H_LIP    = rgba("#235E17")
GRN_NOTCH    = rgba("#52A535")
GOLD_NOTCH   = rgba("#E0A82E")

RED_TOP      = rgba("#D96259")
RED_FACE     = rgba("#B02E26")
RED_LIP      = rgba("#6E1813")
RED_PRESS    = rgba("#7D1F19")

WHITE        = rgba("#FFFFFF")
TEXT_PRI     = rgba("#E6E6E6")
TEXT_MUTED   = rgba("#A6A8AB")
TEXT_DIM     = rgba("#74767A")
CHEV_STD     = rgba("#8E9094")
CHEV_FEAT    = rgba("#D4D6DA")
CHEV_DIS     = rgba("#484A4E")


def pin_right(img):
    """Ensure col w-1 has alpha >= 1 so Minecraft bitmap advance equals w + 1."""
    out = img.copy()
    w, h = out.size
    if w > 0 and h > 0 and out.getpixel((w - 1, 0))[3] == 0:
        out.putpixel((w - 1, 0), (0, 0, 0, 1))
    return out


def make_ore_slab(
    w, h, face, top_hi=None, left_hi=None, right_sh=None,
    bot_lip=None, lip_h=3, ink=INK, bottom_bar=None, left_bar=None,
):
    """Crisp 90-degree blocky Minecraft Ore UI 3D raised slab."""
    im = Image.new("RGBA", (w, h), face)
    d = ImageDraw.Draw(im)
    if ink is not None:
        d.rectangle([0, 0, w - 1, h - 1], outline=ink)
        x0, y0, x1, y1 = 1, 1, w - 2, h - 2
    else:
        x0, y0, x1, y1 = 0, 0, w - 1, h - 1

    eff_lip = max(0, min(lip_h, max(0, y1 - y0 - 1))) if bot_lip is not None else 0
    face_y1 = y1 - eff_lip

    if eff_lip > 0 and face_y1 + 1 <= y1:
        d.rectangle([x0, face_y1 + 1, x1, y1], fill=bot_lip)
    if top_hi is not None and y0 <= face_y1:
        d.rectangle([x0, y0, x1, y0], fill=top_hi)
    if left_hi is not None and y0 + 1 <= face_y1:
        d.rectangle([x0, y0 + 1, x0, face_y1], fill=left_hi)
    if right_sh is not None and y0 + 1 <= face_y1:
        d.rectangle([x1, y0 + 1, x1, face_y1], fill=right_sh)
    if bottom_bar is not None and face_y1 >= y0:
        # 1px crisp selection bar right above the bottom lip (clean breathing room under label)
        d.rectangle([x0, face_y1, x1, face_y1], fill=bottom_bar)
    if left_bar is not None and y0 <= face_y1:
        # 2px crisp vertical accent bar on the inner left edge
        d.rectangle([x0, y0, min(x1, x0 + 1), face_y1], fill=left_bar)
    return im


def make_ore_well(w, h, fill=WELL_BG, ink=INK, top_sh=WELL_SHAD, bot_hi=WELL_HI):
    """Deep carved/recessed Ore UI cavity with 1px inner top-left shadow & bottom-right catchlight."""
    im = Image.new("RGBA", (w, h), fill)
    d = ImageDraw.Draw(im)
    if ink is not None:
        d.rectangle([0, 0, w - 1, h - 1], outline=ink)
        x0, y0, x1, y1 = 1, 1, w - 2, h - 2
    else:
        x0, y0, x1, y1 = 0, 0, w - 1, h - 1
    if x1 >= x0 and y1 >= y0:
        if bot_hi is not None:
            d.rectangle([x0, y1, x1, y1], fill=bot_hi)
            d.rectangle([x1, y0, x1, y1], fill=bot_hi)
        if top_sh is not None:
            d.rectangle([x0, y0, x1, y0], fill=top_sh)
            d.rectangle([x0, y0, x0, y1], fill=top_sh)
    return im


def make_ore_pressed(w, h, face=TILE_D_FACE, ink=INK, top_sh=WELL_SHAD, bot_hi=TILE_TOP):
    """Physically depressed Ore UI button state (no bottom extrusion lip)."""
    return make_ore_well(w, h, fill=face, ink=ink, top_sh=top_sh, bot_hi=bot_hi)


def make_ore_hover_rim(w, h, rim=WHITE, inner=rgba("#FFFFFF", 24)):
    """Sharp 90-degree Ore UI white hover outline (transparent center)."""
    im = Image.new("RGBA", (w, h), CLEAR)
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, w - 1, h - 1], outline=rim)
    if inner is not None and w > 3 and h > 3:
        d.rectangle([1, 1, w - 2, h - 2], outline=inner)
    return im


def make_ore_window(w, h, has_footer=True):
    """Ore UI Dark outer window: 26px elevated header bar, recessed #2B2C2E body, optional 26px footer."""
    im = make_ore_slab(w, h, BODY_BG, FRAME_TOP, BODY_SHAD_S, BODY_SHAD_S, FRAME_EDGE, lip_h=3, ink=INK)
    d = ImageDraw.Draw(im)

    # Header bar (y = 1..25, divider ink at y = 26)
    d.rectangle([1, 1, w - 2, 25], fill=FRAME_FACE)
    d.rectangle([1, 1, w - 2, 1], fill=FRAME_TOP)
    d.rectangle([1, 2, 1, 23], fill=FRAME_LEFT)
    d.rectangle([w - 2, 2, w - 2, 23], fill=FRAME_RIGHT)
    d.rectangle([1, 24, w - 2, 25], fill=FRAME_LIP)
    d.rectangle([0, 26, w - 1, 26], fill=INK)

    # 1px drop shadow cast by header bar onto body cavity
    d.rectangle([1, 27, w - 2, 27], fill=BODY_SHAD_T)
    d.rectangle([1, 27, 1, h - 5], fill=BODY_SHAD_S)
    d.rectangle([w - 2, 27, w - 2, h - 5], fill=BODY_SHAD_S)

    if has_footer:
        fy = h - 26
        d.rectangle([0, fy, w - 1, fy], fill=INK)
        d.rectangle([1, fy + 1, w - 2, h - 5], fill=FOOTER_FACE)
        d.rectangle([1, fy + 1, w - 2, fy + 1], fill=FOOTER_TOP)
        d.rectangle([1, h - 4, w - 2, h - 2], fill=FRAME_EDGE)
        # Subtle vertical grip/separator rule above outer lip
        d.rectangle([1, h - 5, w - 2, h - 5], fill=rgba("#2A2B2E"))
    return im


def _draw_chevron_right(im, x, y, col):
    """Crisp 3x5 symmetric right-pointing pixel chevron."""
    for ox, oy in ((0, 0), (1, 1), (2, 2), (1, 3), (0, 4)):
        if 0 <= x + ox < im.width and 0 <= y + oy < im.height:
            im.putpixel((x + ox, y + oy), col)


def _draw_chevron_left(im, x, y, col):
    for ox, oy in ((2, 0), (1, 1), (0, 2), (1, 3), (2, 4)):
        if 0 <= x + ox < im.width and 0 <= y + oy < im.height:
            im.putpixel((x + ox, y + oy), col)


def _draw_x(im, cx, cy, col, size=6):
    """Crisp 2px-thick-feeling clean pixel X centered at (cx, cy)."""
    x0 = cx - size // 2
    y0 = cy - size // 2
    for i in range(size):
        im.putpixel((x0 + i, y0 + i), col)
        im.putpixel((x0 + size - 1 - i, y0 + i), col)
        if i + 1 < size:
            im.putpixel((x0 + i + 1, y0 + i), col)
            im.putpixel((x0 + size - 2 - i, y0 + i), col)


def make_close_btn(size=16, state="default"):
    if state == "hover":
        im = make_ore_slab(size, size, RED_FACE, RED_TOP, RED_TOP, RED_LIP, RED_LIP, lip_h=2)
        xcol = WHITE
    elif state == "pressed":
        im = make_ore_pressed(size, size, RED_PRESS, top_sh=rgba("#3D0C09"), bot_hi=RED_TOP)
        xcol = rgba("#FAD4D1")
    else:
        im = make_ore_slab(size, size, TAB_I_FACE, TAB_I_TOP, None, FRAME_RIGHT, TAB_I_LIP, lip_h=2)
        xcol = TEXT_PRI
    # Draw crisp symmetric 6x6 X
    x0 = (size - 6) // 2
    y0 = (size - 6) // 2 - (0 if state == "pressed" else 1)
    for i in range(6):
        im.putpixel((x0 + i, y0 + i), xcol)
        im.putpixel((x0 + 5 - i, y0 + i), xcol)
    return im


def make_warning_btn(state="default"):
    if state == "highlighted":
        im = make_ore_slab(20, 20, TAB_A_FACE, TAB_A_TOP, TAB_A_TOP, FRAME_RIGHT, TAB_A_LIP, lip_h=3)
        im.alpha_composite(make_ore_hover_rim(20, 20, WHITE, inner=None))
        col = WHITE
    elif state == "disabled":
        im = make_ore_pressed(20, 20, TILE_D_FACE, top_sh=WELL_SHAD, bot_hi=TILE_D_TOP)
        col = TEXT_DIM
    else:
        im = make_ore_slab(20, 20, FRAME_FACE, FRAME_TOP, FRAME_LEFT, FRAME_RIGHT, FRAME_EDGE, lip_h=3)
        col = TEXT_PRI
    d = ImageDraw.Draw(im)
    oy = 0 if state != "disabled" else 1
    d.rectangle([9, 4 + oy, 10, 10 + oy], fill=col)
    d.rectangle([9, 12 + oy, 10, 13 + oy], fill=col)
    return im


def make_pg_btn(direction="left", enabled=True):
    """20x16 tactile Ore UI pagination button with crisp centered arrow."""
    if enabled:
        im = make_ore_slab(20, 16, TILE_FACE, TILE_TOP, TILE_LEFT, TILE_RIGHT, TILE_LIP, lip_h=2)
        col = WHITE
    else:
        im = make_ore_pressed(20, 16, TILE_D_FACE, top_sh=WELL_SHAD, bot_hi=TILE_D_TOP)
        col = TEXT_DIM
    if direction == "left":
        _draw_chevron_left(im, 8, 5, col)
    else:
        _draw_chevron_right(im, 9, 5, col)
    return pin_right(im)


def make_tab(active=False, w=50, h=18):
    if active:
        return pin_right(make_ore_slab(
            w, h, TAB_A_FACE, TAB_A_TOP, TAB_A_TOP, FRAME_RIGHT, TAB_A_LIP,
            lip_h=2, bottom_bar=WHITE,
        ))
    return pin_right(make_ore_slab(
        w, h, TAB_I_FACE, TAB_I_TOP, None, FRAME_RIGHT, TAB_I_LIP, lip_h=2,
    ))


def make_tile(w=174, h=48, variant="std"):
    """Tactile 3D beveled Ore UI horizontal tile (left 28x28 recessed icon well, right chevron)."""
    if variant == "dis":
        im = make_ore_slab(w, h, TILE_D_FACE, TILE_D_TOP, None, None, TILE_D_LIP, lip_h=1)
        well = make_ore_well(28, 28, fill=WELL_BG, top_sh=WELL_SHAD, bot_hi=rgba("#36373B"))
        chev = CHEV_DIS
    elif variant == "feat":
        im = make_ore_slab(
            w, h, TILE_F_FACE, TILE_F_TOP, TILE_F_LEFT, TILE_F_RIGHT, TILE_LIP,
            lip_h=3, left_bar=GOLD_NOTCH,
        )
        well = make_ore_well(28, 28, fill=SLOT_BG, top_sh=SLOT_SHAD, bot_hi=SLOT_HI)
        chev = CHEV_FEAT
    elif variant == "ready":
        im = make_ore_slab(
            w, h, TILE_FACE, TILE_TOP, TILE_LEFT, TILE_RIGHT, TILE_LIP,
            lip_h=3, left_bar=GRN_NOTCH,
        )
        well = make_ore_well(28, 28, fill=SLOT_BG, top_sh=SLOT_SHAD, bot_hi=SLOT_HI)
        chev = CHEV_STD
    else:
        im = make_ore_slab(w, h, TILE_FACE, TILE_TOP, TILE_LEFT, TILE_RIGHT, TILE_LIP, lip_h=3)
        well = make_ore_well(28, 28, fill=SLOT_BG, top_sh=SLOT_SHAD, bot_hi=SLOT_HI)
        chev = CHEV_STD
    im.alpha_composite(well, (8, 8))
    _draw_chevron_right(im, w - 12, (h - 5) // 2 - 1, chev)
    return pin_right(im)


def make_profile_action_btn(w=192, h=32):
    """Compact 3D Ore UI horizontal action button for /profile right column."""
    im = make_ore_slab(w, h, TILE_FACE, TILE_TOP, TILE_LEFT, TILE_RIGHT, TILE_LIP, lip_h=2)
    well = make_ore_well(22, 22, fill=SLOT_BG, top_sh=SLOT_SHAD, bot_hi=SLOT_HI)
    im.alpha_composite(well, (6, 4))
    _draw_chevron_right(im, w - 11, (h - 5) // 2 - 1, CHEV_STD)
    return pin_right(im)


def make_split_row(w=192, h=23, active=False):
    if active:
        return pin_right(make_ore_slab(
            w, h, ROW_ACT_FACE, ROW_ACT_TOP, None, FRAME_RIGHT, ROW_ACT_LIP,
            lip_h=2, left_bar=GRN_NOTCH,
        ))
    return pin_right(make_ore_slab(
        w, h, TILE_FACE, TILE_TOP, TILE_LEFT, TILE_RIGHT, TILE_LIP, lip_h=2,
    ))


def make_cta_green(w=160, h=30):
    return pin_right(make_ore_slab(
        w, h, GRN_FACE, GRN_TOP, GRN_LEFT, GRN_RIGHT, GRN_LIP, lip_h=3,
    ))


def make_cta_slate(w=160, h=30):
    return pin_right(make_ore_slab(
        w, h, FRAME_FACE, FRAME_TOP, FRAME_LEFT, FRAME_RIGHT, FRAME_EDGE, lip_h=3,
    ))


def make_status_dot(online=True):
    """4x4 crisp blocky status square with 1px dark shadow pixel."""
    im = Image.new("RGBA", (4, 4), CLEAR)
    d = ImageDraw.Draw(im)
    if online:
        d.rectangle([0, 0, 3, 3], fill=GRN_FACE)
        d.rectangle([0, 0, 2, 2], fill=GRN_TOP)
    else:
        d.rectangle([0, 0, 3, 3], fill=rgba("#4E5054"))
        d.rectangle([0, 0, 2, 2], fill=TEXT_DIM)
    return pin_right(im)


def make_hit_rect(w, h=9):
    """Invisible clickable glyph (single alpha=1 pixel in col w-1) so whole tiles register clicks."""
    assert 1 <= w <= 256 and 1 <= h <= 256
    im = Image.new("RGBA", (w, h), CLEAR)
    im.putpixel((w - 1, 0), (0, 0, 0, 1))
    return im


def make_mask(pw, ph):
    """100% opaque #0F0F10 line-0 backdrop mask (integer-scaled in canvas.json) covering focus outline."""
    assert 1 <= pw <= 256 and 1 <= ph <= 256
    return Image.new("RGBA", (pw, ph), MASK_BG)


def make_pack_icon(size=64):
    """Original 16x16 blocky Ore UI Earth compass emblem upscaled nearest-neighbor to 64x64."""
    base = make_ore_slab(16, 16, FRAME_FACE, FRAME_TOP, FRAME_LEFT, FRAME_RIGHT, FRAME_EDGE, lip_h=2)
    well = make_ore_well(12, 10, fill=LOGO_WELL_BG, top_sh=WELL_SHAD, bot_hi=WELL_HI)
    base.alpha_composite(well, (2, 2))
    # Crisp tiny 8x6 stylized emerald-and-ocean pixel globe in center
    pat = [
        "..bbbb..",
        ".bgGbbb.",
        "bbggGbbb",
        "bbbGgggb",
        ".bbbbgb.",
        "..bbbb..",
    ]
    pal = {
        "b": rgba("#2A6CA8"),
        "g": rgba("#3C8527"),
        "G": rgba("#6CC349"),
    }
    for y, row in enumerate(pat):
        for x, ch in enumerate(row):
            if ch in pal:
                base.putpixel((4 + x, 4 + y), pal[ch])
    return base.resize((size, size), Image.NEAREST) if size != 16 else base


# ---------------------------------------------------------------------------
# 4 crisp 16x16 Nautical-matched bold-black-outline icons (for slots absent
# from Nautical v12's guis/icons/: explorer profile, iron gear, crown, nether)
# ---------------------------------------------------------------------------
def _grid_icon(rows, pal):
    h = len(rows)
    w = len(rows[0])
    im = Image.new("RGBA", (w, h), CLEAR)
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in pal:
                im.putpixel((x, y), pal[ch])
    return pin_right(im)


def make_extra_nautical_icons():
    """Return 4 original 16x16 icons with #000000 outer outline matching Nautical v12's icon set."""
    K = rgba("#000000")
    icons = {}

    # 1. Explorer/Player bust (for Profil Saya)
    icons["ic16_user"] = _grid_icon([
        "................",
        "....kkkkkkkk....",
        "...kHHHHHHHHk...",
        "...kHHhhhhHHk...",
        "...kHssssssHk...",
        "...kswbssbwsk...",
        "...ksssnnnssk...",
        "...ksssmmmssk...",
        "....kssssssk....",
        "..kkkbbBBbbkkk..",
        ".kbbbBBBBBBbbbk.",
        ".kbbBBBBBBBBbbk.",
        ".kbbBBgGGgBBbbk.",
        ".kdddBBBBBBdddk.",
        "..kkkkkkkkkkkk..",
        "................",
    ], {
        "k": K,
        "H": rgba("#4A2F1D"), "h": rgba("#6B442A"),
        "s": rgba("#E2B08A"), "w": rgba("#FFFFFF"), "b": rgba("#2D6EA3"),
        "n": rgba("#C48A64"), "m": rgba("#8C553A"),
        "B": rgba("#3E92CC"), "d": rgba("#1E4B70"),
        "g": rgba("#C48C23"), "G": rgba("#F7D354"),
    })

    # 2. Iron mechanical gear (for Pengaturan)
    icons["ic16_gear"] = _grid_icon([
        "......kkkk......",
        ".....kLLLLk.....",
        "..kk.kLmmlk.kk..",
        ".kLLkklmmllkLLk.",
        ".kLmlllllmllmLk.",
        "..kllmmLLmmllk..",
        "kkklmLkkkkLmlkkk",
        "kLLlmk....kmlLLk",
        "klmlmk....kmlmlk",
        "kkkdmLkkkkLmdkkk",
        "..kddmmLLmmddk..",
        ".kdmdddddddmmdk.",
        ".kddkkdmmddkddk.",
        "..kk.kdmmdd.kk..",
        ".....kddddk.....",
        "......kkkk......",
    ], {
        "k": K,
        "L": rgba("#DCE0E6"), "l": rgba("#AEB4BC"),
        "m": rgba("#7C828C"), "d": rgba("#4E535C"),
    })

    # 3. Jeweled gold crown (for Daftar Rank / King)
    icons["ic16_crown"] = _grid_icon([
        "................",
        ".......kk.......",
        ".kk...kYYk...kk.",
        "kYYk..kYyk..kYYk",
        "kYyk.kYGGYk.kYyk",
        "kYGGkkYGGYkkGGYk",
        "kYGGYYGGGGYYGGYk",
        "kYGGGGGGGGGGGGYk",
        "kYGrrGGbbGGrrGYk",
        "kYGrrGGbbGGrrGYk",
        "kYGGGGGGGGGGGGYk",
        "kYooooooooooooYk",
        "kYYYYYYYYYYYYYYk",
        ".kddddddddddddk.",
        "..kkkkkkkkkkkk..",
        "................",
    ], {
        "k": K,
        "Y": rgba("#FFE875"), "y": rgba("#FFF6BD"),
        "G": rgba("#F0B429"), "o": rgba("#C47F17"), "d": rgba("#7D4B0C"),
        "r": rgba("#E03E36"), "b": rgba("#3B9EFF"),
    })

    # 4. Nether blaze flame (for The Nether)
    icons["ic16_nether"] = _grid_icon([
        ".......kk.......",
        "......kYYk......",
        ".....kYOOYk.....",
        "....kYOrrOYk....",
        "....kOrrrrOk.kk.",
        "..kkkOrYOrOkkOk.",
        ".kOrrOrYYrOrrOk.",
        ".kOrrOYYYYOrrOk.",
        ".kOrrYYWWYYrrOk.",
        ".krrrYYWWYYrrrk.",
        ".kddrOYYYYOrddk.",
        "..kddOOYYOOddk..",
        "..kdddOOOOdddk..",
        "...kddddddddk...",
        "....kkkkkkkk....",
        "................",
    ], {
        "k": K,
        "W": rgba("#FFFDE0"), "Y": rgba("#FFE047"),
        "O": rgba("#FF8C24"), "r": rgba("#D9381E"), "d": rgba("#7A190E"),
    })


    # 5. Amerika Utara — snowy mountain peak & spruce pine (original, Nautical-matched ink)
    icons["ic16_cont_na"] = _grid_icon([
        "................",
        ".......kk.......",
        "......kWWk......",
        ".....kWWSWk.....",
        "....kWSWSSWk....",
        "...kggSmmSSgk...",
        "..kGGgmmmmSSGk..",
        "..kGgmmmmmmGGk..",
        ".kGGgmmddmmkGGk.",
        ".kGgmmddddmmkGk.",
        "kGGgmmddddmmgGGk",
        "kGggmddddddmggGk",
        ".kkkddddddddkkk.",
        "..kppppppppppk..",
        "..kkkkkkkkkkkk..",
        "................",
    ], {
        "k": K, "W": rgba("#F2F7FA"), "S": rgba("#BDD3E3"),
        "m": rgba("#6E7B87"), "d": rgba("#48525C"),
        "g": rgba("#3F8F54"), "G": rgba("#286138"), "p": rgba("#3A7D34"),
    })

    # 6. Amerika Selatan — lush emerald jungle canopy tree
    icons["ic16_cont_sa"] = _grid_icon([
        "................",
        ".....kkkkkk.....",
        "...kkLLGGLLkk...",
        "..kLLGGGGGGLLk..",
        ".kLGGGGGGGGddLk.",
        ".kGGGLLGGGGdddk.",
        ".kGGLLLLGGGdddk.",
        ".kGGGGGGddGdddk.",
        "..kkddddddddkk..",
        "....kkBBBBkk....",
        "......kBbk......",
        "......kBbk......",
        ".....kBBbbk.....",
        "....kGGGGGGk....",
        "....kkkkkkkk....",
        "................",
    ], {
        "k": K, "L": rgba("#7EE052"), "G": rgba("#3CA832"), "d": rgba("#216622"),
        "B": rgba("#8C5A32"), "b": rgba("#59371D"),
    })

    # 7. Eropa — medieval stone castle tower with blue pennant
    icons["ic16_cont_eu"] = _grid_icon([
        "................",
        ".......kk.......",
        ".......kBBk.....",
        ".......kBbk.....",
        "...kk.kkkk.kk...",
        "...kLkLLLLkLk...",
        "...kLLLLLLSLk...",
        "...kLLSSSSSSk...",
        "...kLLkSSkSSk...",
        "...kLLSSSSSSk...",
        "...kLLkddkSSk...",
        "..kLLSkddkSSSk..",
        "..kLSSkddkSSSk..",
        "..kSSSkddkSSSk..",
        "..kkkkkkkkkkkk..",
        "................",
    ], {
        "k": K, "L": rgba("#C4CAD1"), "S": rgba("#8A929C"),
        "d": rgba("#2B2F36"), "B": rgba("#4D9BE6"), "b": rgba("#2C64A8"),
    })

    # 8. Afrika — golden desert sandstone pyramid & warm sun
    icons["ic16_cont_af"] = _grid_icon([
        "................",
        "..........kkk...",
        ".........kYYYk..",
        "......kk.kYYYk..",
        ".....kLLk.kkk...",
        "....kLLSSk......",
        "...kLLLSSSk.....",
        "..kLLLLSSSSk....",
        "..kLLLSSSSSk....",
        ".kLLLLSSSSSSk...",
        ".kLLLSSkSSddk...",
        "kLLLLSSkSSdddk..",
        "kLLLLSSSSSdddk..",
        "kGGGGGGGGGGGGk..",
        ".kkkkkkkkkkkk...",
        "................",
    ], {
        "k": K, "L": rgba("#F2D078"), "S": rgba("#CC9B43"), "d": rgba("#996C26"),
        "Y": rgba("#FFE85C"), "G": rgba("#E0B354"),
    })

    # 9. Asia — iconic crimson torii gate
    icons["ic16_cont_as"] = _grid_icon([
        "................",
        ".kk..........kk.",
        "kddkkkkkkkkkkddk",
        ".kRRRRRRRRRRRRk.",
        "..kkRRkkkkRRkk..",
        "....kRkRRkRk....",
        "..kkRRRRRRRRkk..",
        "..krrRrrrrRrrk..",
        "....kRk..kRk....",
        "....kRk..kRk....",
        "....krk..krk....",
        "....krk..krk....",
        "...kssk..kssk...",
        "...kssk..kssk...",
        "...kkkk..kkkk...",
        "................",
    ], {
        "k": K, "R": rgba("#E63935"), "r": rgba("#A31D1A"),
        "d": rgba("#2E2A2A"), "s": rgba("#4A4C52"),
    })

    # 10. Australia — red-rock Uluru & bright teal coral ocean
    icons["ic16_cont_au"] = _grid_icon([
        "................",
        "................",
        "...........kk...",
        "..........kYYk..",
        "...........kk...",
        "....kkkkkkkk....",
        "...kOOORROOOk...",
        "..kORRRRRRRddk..",
        ".kORRRdRRRRdddk.",
        ".kRRRddRRRddddk.",
        "kGGGGGGGGGGGGGGk",
        "kTTCCCTTTTCCCTTk",
        "kCCBBBBBBBBBBCCk",
        "kBBBBBBBBBBBBBBk",
        ".kkkkkkkkkkkkkk.",
        "................",
    ], {
        "k": K, "O": rgba("#E87A3E"), "R": rgba("#C94E2A"), "d": rgba("#8C2F18"),
        "G": rgba("#E0A858"), "Y": rgba("#FFE85C"),
        "T": rgba("#5CE1E6"), "C": rgba("#38A3C7"), "B": rgba("#20638F"),
    })

    return icons


# ---------------------------------------------------------------------------
# Full 576px / 408px Java Dialog Ore UI sheets (tiled <= 256x256 in builder)
# ---------------------------------------------------------------------------
def make_hub_sheet(transparent_viewport=True):
    """576x296 Asymmetric Ore UI Hub: left 184x224 hero panel + right 2x4 tile zone."""
    im = make_ore_window(576, 296, has_footer=True)
    # Left Hero Panel (184x224 at x=12, y=36..259)
    hero = make_ore_slab(184, 224, HERO_FACE, HERO_TOP, HERO_LEFT, HERO_RIGHT, HERO_LIP, lip_h=3)
    # Recessed 160x81 viewport frame at hero-local (12, 10) -> canvas (24, 46..126)
    vframe = make_ore_well(160, 81, fill=LOGO_WELL_BG, ink=INK, top_sh=WELL_SHAD, bot_hi=rgba("#4C4E52"))
    hero.alpha_composite(vframe, (12, 10))
    # Subtle carved horizontal divider above the emerald CTA button (hero y=164..165 -> canvas y=200..201)
    hd = ImageDraw.Draw(hero)
    hd.rectangle([12, 165, 171, 165], fill=rgba("#1D1E20"))
    hd.rectangle([12, 166, 171, 166], fill=rgba("#46484C"))
    im.alpha_composite(hero, (12, 36))

    if transparent_viewport:
        # Cut exact 156x77 transparent hole at canvas x=26..181, y=48..124 so earthrtp.png /
        # earthminingnetherend.png (drawn before this sheet) shines cleanly through!
        d = ImageDraw.Draw(im)
        d.rectangle([26, 48, 181, 124], fill=CLEAR)
    return im


def make_grid_sheet(two_page_tall=True):
    """576x296 (up to 8 wide 256x48 tiles) or 576x188 (up to 4 wide 256x48 tiles)."""
    h = 296 if two_page_tall else 188
    im = make_ore_window(576, h, has_footer=True)
    return im


def make_split_sheet():
    """576x296 Split view: left 348x224 recessed well + right action stack."""
    im = make_ore_window(576, 296, has_footer=True)
    well = make_ore_well(348, 224, fill=WELL_BG, ink=INK, top_sh=WELL_SHAD, bot_hi=WELL_HI)
    im.alpha_composite(well, (12, 36))
    return im


def make_profile_sheet():
    """576x296 Player Passport: identity card + 2x4 recessed KPI wells + right action buttons."""
    im = make_ore_window(576, 296, has_footer=True)

    # Top Identity Card (348x60 at x=12, y=36..95)
    ident = make_ore_slab(348, 60, HERO_FACE, HERO_TOP, HERO_LEFT, HERO_RIGHT, HERO_LIP, lip_h=2)
    # Lower recessed status strip (ident y=40..56 -> canvas y=76..92; row 9 y=81..87 centered)
    id_d = ImageDraw.Draw(ident)
    id_d.rectangle([1, 39, 346, 39], fill=INK)
    id_d.rectangle([1, 40, 346, 56], fill=rgba("#242528"))
    id_d.rectangle([1, 40, 346, 40], fill=rgba("#18191B"))
    # Snug 18x18 recessed avatar frame at ident (10, 12) -> canvas (22, 48..65)
    # Surrounds live 8x8 playerHead at canvas (27, 54) (row 6)
    av = make_ore_well(18, 18, fill=WELL_BG, ink=INK, top_sh=WELL_SHAD, bot_hi=SLOT_HI)
    ident.alpha_composite(av, (10, 12))
    im.alpha_composite(ident, (12, 36))

    # 8 recessed KPI Stat Wells (170x28 each; y=102+36r centers row 12/13 text y=108..123 with 6px top & bot)
    for row in range(4):
        for col in range(2):
            tx = 12 + col * 178
            ty = 102 + row * 36
            tile = make_ore_well(170, 28, fill=WELL_BG, ink=INK, top_sh=WELL_SHAD, bot_hi=WELL_HI)
            slot = make_ore_well(17, 17, fill=rgba("#151618"), ink=INK, top_sh=rgba("#0B0B0C"), bot_hi=rgba("#34363A"))
            tile.alpha_composite(slot, (7, 5))
            im.alpha_composite(tile, (tx, ty))
    return im


def make_confirm_sheet():
    """408x148 Confirmation modal: header + 384x56 recessed message well + space for 2 3D buttons."""
    im = make_ore_window(408, 148, has_footer=False)
    well = make_ore_well(384, 56, fill=WELL_BG, ink=INK, top_sh=WELL_SHAD, bot_hi=WELL_HI)
    im.alpha_composite(well, (12, 36))
    return im


# ---------------------------------------------------------------------------
# Bedrock 9-slice & plain sprite bundle (same Ore UI Dark visual system)
# ---------------------------------------------------------------------------
def build_shared_ore_sprites():
    """Return dict matching all keys expected by build_bedrock_mcpack & build_java_rp."""
    # Bedrock 9-slice panel: 24x24 with border=4 (captures 1px ink + 1px hi + 3px bottom lip cleanly)
    sheet = make_ore_slab(24, 24, BODY_BG, FRAME_TOP, BODY_SHAD_S, BODY_SHAD_S, FRAME_EDGE, lip_h=3)
    surface = make_ore_well(16, 16, fill=WELL_BG, top_sh=WELL_SHAD, bot_hi=WELL_HI)
    card_std = make_ore_slab(16, 16, TILE_FACE, TILE_TOP, TILE_LEFT, TILE_RIGHT, TILE_LIP, lip_h=3)
    card_feat = make_ore_slab(16, 16, TILE_F_FACE, TILE_F_TOP, TILE_F_LEFT, TILE_F_RIGHT, TILE_LIP, lip_h=3, left_bar=GOLD_NOTCH)
    card_ready = make_ore_slab(16, 16, TILE_FACE, TILE_TOP, TILE_LEFT, TILE_RIGHT, TILE_LIP, lip_h=3, left_bar=GRN_NOTCH)

    # Sharp 90-degree Ore UI white hover rim + subtle dark press wash
    hover_rim = make_ore_hover_rim(16, 16, WHITE, inner=rgba("#FFFFFF", 28))
    press_rim = Image.new("RGBA", (16, 16), rgba("#000000", 52))
    ImageDraw.Draw(press_rim).rectangle([0, 0, 15, 15], outline=rgba("#A6A8AB"))

    btn_def = make_ore_slab(24, 24, FRAME_FACE, FRAME_TOP, FRAME_LEFT, FRAME_RIGHT, FRAME_EDGE, lip_h=3)
    btn_hi = make_ore_slab(24, 24, TAB_A_FACE, TAB_A_TOP, TAB_A_TOP, FRAME_RIGHT, TAB_A_LIP, lip_h=3)
    btn_hi.alpha_composite(make_ore_hover_rim(24, 24, WHITE, inner=None))
    btn_dn = make_ore_pressed(24, 24, TILE_D_FACE, top_sh=WELL_SHAD, bot_hi=TILE_TOP)
    btn_dis = make_ore_pressed(24, 24, rgba("#2A2B2E"), top_sh=WELL_SHAD, bot_hi=TILE_D_TOP)

    btn_cta = make_ore_slab(24, 24, GRN_FACE, GRN_TOP, GRN_LEFT, GRN_RIGHT, GRN_LIP, lip_h=3)
    btn_cta_hi = make_ore_slab(24, 24, GRN_H_FACE, GRN_H_TOP, GRN_H_TOP, GRN_RIGHT, GRN_H_LIP, lip_h=3)
    btn_cta_hi.alpha_composite(make_ore_hover_rim(24, 24, WHITE, inner=None))

    tf_def = make_ore_well(24, 24, fill=rgba("#18191B"), top_sh=rgba("#0C0C0D"), bot_hi=rgba("#46484C"))
    tf_hi = make_ore_well(24, 24, fill=rgba("#1E1F22"), ink=WHITE, top_sh=rgba("#101112"), bot_hi=rgba("#5C5E62"))

    tab_idle = make_ore_slab(16, 16, TAB_I_FACE, TAB_I_TOP, None, FRAME_RIGHT, TAB_I_LIP, lip_h=2)
    tab_hover = make_ore_slab(16, 16, TAB_H_FACE, TAB_H_TOP, None, FRAME_RIGHT, TAB_A_LIP, lip_h=2)
    tab_hover.alpha_composite(make_ore_hover_rim(16, 16, WHITE, inner=None))
    tab_active = make_ore_slab(16, 16, TAB_A_FACE, TAB_A_TOP, TAB_A_TOP, FRAME_RIGHT, TAB_A_LIP, lip_h=2, bottom_bar=WHITE)

    icon_slot = make_ore_well(28, 28, fill=SLOT_BG, top_sh=SLOT_SHAD, bot_hi=SLOT_HI)
    # Clean Ore UI solid dark header strip for Bedrock /profile passport (no sine-wave mountains!)
    prof_hdr = make_ore_slab(280, 44, HERO_FACE, HERO_TOP, HERO_LEFT, HERO_RIGHT, HERO_LIP, lip_h=2, ink=None)
    ImageDraw.Draw(prof_hdr).rectangle([0, 43, 279, 43], fill=INK)

    # Clean Ore UI header band strip (9-sliceable)
    hdr_band = make_ore_slab(24, 24, FRAME_FACE, FRAME_TOP, FRAME_LEFT, FRAME_RIGHT, FRAME_LIP, lip_h=2)
    footer_band = make_ore_slab(24, 20, FOOTER_FACE, FOOTER_TOP, None, None, FRAME_EDGE, lip_h=3)

    # 3x5 chevron sprite for Bedrock tiles (5x7 padded)
    chev_img = Image.new("RGBA", (5, 7), CLEAR)
    _draw_chevron_right(chev_img, 1, 1, CHEV_STD)

    scroll_track = make_ore_well(4, 12, fill=rgba("#18191B"), ink=INK, top_sh=None, bot_hi=None)
    scroll_box = make_ore_slab(4, 12, rgba("#5A5C60"), rgba("#7C7E83"), None, None, rgba("#36373A"), lip_h=1, ink=INK)

    divider = Image.new("RGBA", (160, 2), CLEAR)
    dd = ImageDraw.Draw(divider)
    dd.rectangle([0, 0, 159, 0], fill=rgba("#18191B", 230))
    dd.rectangle([0, 1, 159, 1], fill=rgba("#4A4C50", 180))

    return {
        "sheet_obsidian": sheet,
        "surface_dark": surface,
        "header_band": hdr_band,
        "footer_band": footer_band,
        "card_slate": card_std,
        "card_green": card_ready,
        "card_blue": card_std,
        "card_amber": card_feat,
        "card_hover_rim_slate": hover_rim,
        "card_hover_rim_green": hover_rim,
        "card_hover_rim_blue": hover_rim,
        "card_hover_rim_amber": hover_rim,
        "card_press_rim_slate": press_rim,
        "card_press_rim_green": press_rim,
        "card_press_rim_blue": press_rim,
        "card_press_rim_amber": press_rim,
        "bar_slate": btn_def,
        "bar_green": btn_cta,
        "bar_blue": btn_def,
        "bar_amber": btn_cta,
        "tab_idle": tab_idle,
        "tab_hover": tab_hover,
        "tab_active": tab_active,
        "banner_profile": prof_hdr,
        "icon_disc": icon_slot,
        "chevron_right": chev_img,
        "btn_default": btn_def,
        "btn_hover": btn_hi,
        "btn_pressed": btn_dn,
        "btn_disabled": btn_dis,
        "btn_cta": btn_cta,
        "btn_cta_hover": btn_cta_hi,
        "text_field": tf_def,
        "text_field_hi": tf_hi,
        "icon_frame": make_ore_well(20, 20, fill=SLOT_BG, top_sh=SLOT_SHAD, bot_hi=SLOT_HI),
        "btn_close_default": make_close_btn(16, "default"),
        "btn_close_hover": make_close_btn(16, "hover"),
        "btn_close_pressed": make_close_btn(16, "pressed"),
        "accent_line_amber": Image.new("RGBA", (4, 1), GRN_TOP),
        "divider_line": divider,
        "scroll_track": scroll_track,
        "scroll_box": scroll_box,
        "dim_backdrop": Image.new("RGBA", (2, 2), INK),
        "pack_icon": make_pack_icon(64),
    }


# ---------------------------------------------------------------------------
# 32 Java 16x16 icon specs (28 referenced directly from Nautical v12 by path,
# 4 original Nautical-matched bold-outlined icons bundled in CelestiaUI-Java-RP).
# Tuple: (index, font_file_ref, adv, dx_offset)
# ---------------------------------------------------------------------------
JAVA_ICONS_16 = [
    (0,  "minecraft:guis/icons/levels.png",         16,  0),  # IC_STAR
    (1,  "minecraft:guis/icons/coinshop.png",       16,  0),  # IC_COIN
    (2,  "minecraft:guis/icons/bigmedal.png",       11,  3),  # IC_GEM
    (3,  "minecraft:guis/icons/teams.png",          16,  0),  # IC_SHIELD
    (4,  "minecraft:guis/icons/tags.png",           17,  0),  # IC_FLAG
    (5,  "minecraft:guis/icons/skills.png",         17,  0),  # IC_SWORD
    (6,  "minecraft:guis/icons/jobs.png",           16,  0),  # IC_PICK
    (7,  "minecraft:guis/icons/dailyrewards.png",   16,  0),  # IC_VOTE
    (8,  "minecraft:guis/icons/weaponskins.png",    17,  0),  # IC_KD
    (9,  "minecraft:guis/icons/warps.png",          16,  0),  # IC_COMPASS
    (10, "minecraft:guis/icons/rtp.png",            16,  0),  # IC_GLOBE
    (11, "minecraft:guis/icons/farming.png",        17,  0),  # IC_LEAF
    (12, "minecraft:guis/icons/dungeon.png",        15,  0),  # IC_PIN
    (13, "minecraft:guis/icons/quests.png",         16,  0),  # IC_BOOK
    (14, "celestiaearth:font/canvas/ic16_user.png", 17,  0),  # IC_USER
    (15, "minecraft:guis/icons/deliveries.png",     16,  0),  # IC_BAG
    (16, "minecraft:guis/icons/pw.png",             17,  0),  # IC_PEARL
    (17, "celestiaearth:font/canvas/ic16_gear.png", 17,  0),  # IC_GEAR
    (18, "minecraft:guis/icons/rewards.png",        17,  0),  # IC_CHEST
    (19, "minecraft:guis/icons/plot.png",           17,  0),  # IC_HOME
    (20, "minecraft:guis/icons/kits.png",           16,  0),  # IC_HEART
    (21, "minecraft:guis/icons/npc.png",            17,  0),  # IC_MAIL
    (22, "minecraft:guis/icons/help.png",           17,  0),  # IC_PAPER
    (23, "celestiaearth:font/canvas/ic16_crown.png",17,  0),  # IC_CROWN
    (24, "minecraft:guis/icons/shop.png",           17,  0),  # IC_SHOP
    (25, "minecraft:guis/icons/auction.png",        17,  0),  # IC_AUCTION
    (26, "minecraft:guis/icons/leaderboards.png",   17,  0),  # IC_TOP
    (27, "minecraft:guis/icons/enchantedbook.png",  17,  0),  # IC_RULES
    (28, "minecraft:guis/icons/mines.png",          18, -1),  # IC_MINES (17x16)
    (29, "minecraft:guis/icons/store.png",          17,  0),  # IC_STORE
    (30, "minecraft:guis/icons/weekendgrinder.png", 16,  0),  # IC_VOTE_REAL
    (31, "celestiaearth:font/canvas/ic16_nether.png",17, 0),  # IC_NETHER
    (32, "celestiaearth:font/canvas/ic16_cont_na.png",17, 0), # IC_CONT_NA
    (33, "celestiaearth:font/canvas/ic16_cont_sa.png",17, 0), # IC_CONT_SA
    (34, "celestiaearth:font/canvas/ic16_cont_eu.png",17, 0), # IC_CONT_EU
    (35, "celestiaearth:font/canvas/ic16_cont_af.png",17, 0), # IC_CONT_AF
    (36, "celestiaearth:font/canvas/ic16_cont_as.png",17, 0), # IC_CONT_AS
    (37, "celestiaearth:font/canvas/ic16_cont_au.png",17, 0), # IC_CONT_AU
]

# 8 Nautical 7x7 micro-icons for /profile KPI wells (drawn at y_slot = ty + 12, x_slot = tx + 12)
JAVA_KPI_MICRO_8 = [
    ("money",    "minecraft:guis/icons/money.png",    8, 7),
    ("coin",     "minecraft:guis/icons/coin.png",     8, 7),
    ("castle",   "minecraft:guis/icons/castle.png",   7, 7),
    ("claim",    "minecraft:guis/icons/claim.png",    8, 7),
    ("sword",    "minecraft:guis/icons/sword.png",    8, 7),
    ("medal",    "minecraft:guis/icons/medal.png",    8, 7),
    ("votes",    "minecraft:guis/icons/votes.png",    8, 7),
    ("skull",    "minecraft:guis/icons/skull.png",    8, 7),
]

# 16 Nautical 7x7/8x8 micro-icons for split-view right action rows (indexed via row.icon() % 16)
JAVA_SPLIT_MICRO_16 = [
    ("trophy",   "minecraft:guis/icons/trophy.png",   8, 7),
    ("money",    "minecraft:guis/icons/money.png",    8, 7),
    ("coin",     "minecraft:guis/icons/coin.png",     8, 7),
    ("castle",   "minecraft:guis/icons/castle.png",   7, 7),
    ("claim",    "minecraft:guis/icons/claim.png",    8, 7),
    ("sword",    "minecraft:guis/icons/sword.png",    8, 7),
    ("medal",    "minecraft:guis/icons/medal.png",    8, 7),
    ("votes",    "minecraft:guis/icons/votes.png",    8, 7),
    ("skull",    "minecraft:guis/icons/skull.png",    8, 7),
    ("clock",    "minecraft:guis/icons/clock.png",    8, 7),
    ("worlds",   "minecraft:guis/icons/worlds.png",   8, 7),
    ("house",    "minecraft:guis/icons/house.png",    7, 7),
    ("feather",  "minecraft:guis/icons/feather.png",  7, 7),
    ("staricon", "minecraft:guis/icons/staricon.png", 8, 7),
    ("token",    "minecraft:guis/icons/token.png",    8, 7),
    ("heart",    "minecraft:guis/icons/heart.png",    9, 8),
]
