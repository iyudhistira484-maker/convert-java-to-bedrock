#!/usr/bin/env python3
"""
Modern Minecraft Ore-UI tactile pixel-sprite builder for CelestiaHubUI v5.

Design principles:
- Modern, calm, engineered Minecraft hardware (Mojang Bedrock Ore-UI aesthetic).
- Subtle 2-shade pixel stone micro-grain on surfaces (NEVER flat dead rectangles).
- Authentic crisp 1px top specular highlight + 2px hard bottom bevel lip + 1px dark outline.
- Iconic Minecraft Realms emerald green (#3C8527) ONLY on the primary CTA & hover focus.
- ZERO Python-drawn landscape clipart, ZERO baked text/wordmarks, ZERO neon glow,
  ZERO SaaS sidebar/pills/status dots, ZERO LocoUI similarity.
- Strict <= 16 hue-shifted opaque colors across every single sprite.
"""

from __future__ import annotations

from pathlib import Path
from typing import Dict, Tuple

from PIL import Image

RGBA = Tuple[int, int, int, int]


def hx(s: str, a: int = 255) -> RGBA:
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


# Cool graphite-slate neutral ramp + authentic Mojang Realms emerald (14 total colors!)
C = {
    "trans": (0, 0, 0, 0),
    "out": hx("#0E1014"),       # crisp 1px outer frame
    "lip_dk": hx("#14171D"),    # 2px bottom bevel shadow
    "slot": hx("#161920"),      # recessed icon slot fill
    "bg_dk": hx("#1B1F27"),     # chassis grain dark
    "bg": hx("#1E222B"),        # chassis primary fill
    "bg_hi": hx("#222732"),     # chassis grain light
    "row": hx("#272C36"),       # row / card stone body
    "row_hov": hx("#2F3541"),   # row hover lift
    "row_hi": hx("#3B4251"),    # 1px top specular bevel
    "btn": hx("#323845"),       # secondary graphite button
    "btn_hov": hx("#3F4757"),   # secondary hover
    "btn_hi": hx("#505A6E"),    # secondary top lip
    "text": hx("#F2F4F7"),      # crisp off-white
    "em_dk": hx("#235417"),     # Ore green 2px bottom bevel
    "em": hx("#3C8527"),        # Mojang Realms emerald
    "em_hov": hx("#47992F"),    # emerald hover
    "em_hi": hx("#66BD4B"),     # emerald 1px top specular
    "red_dk": hx("#662323"),    # close hover bottom bevel
    "red": hx("#A33838"),       # close hover fill
    "red_hi": hx("#CC5E5E"),    # close hover top lip
}


def _hash(x: int, y: int, seed: int) -> int:
    v = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    v = ((v ^ (v >> 13)) * 1274126177) & 0xFFFFFFFF
    return (v ^ (v >> 16)) & 0xFF


def new_img(w: int, h: int, fill: RGBA = (0, 0, 0, 0)) -> Image.Image:
    return Image.new("RGBA", (w, h), fill)


def px(img: Image.Image, x: int, y: int, col: RGBA) -> None:
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((x, y), col)


def rect(img: Image.Image, x0: int, y0: int, x1: int, y1: int, col: RGBA) -> None:
    for y in range(max(0, y0), min(img.height, y1 + 1)):
        for x in range(max(0, x0), min(img.width, x1 + 1)):
            img.putpixel((x, y), col)


def hline(img: Image.Image, x0: int, x1: int, y: int, col: RGBA) -> None:
    rect(img, x0, y, x1, y, col)


def vline(img: Image.Image, x: int, y0: int, y1: int, col: RGBA) -> None:
    rect(img, x, y0, x, y1, col)


def grained_rect(img: Image.Image, x0: int, y0: int, x1: int, y1: int,
                 base: RGBA, dk: RGBA, hi: RGBA, seed: int, freq: int = 2) -> None:
    """Subtle Minecraft-authentic 2px-clustered stone micro-grain (never flat/noisy!)."""
    for y in range(max(0, y0), min(img.height, y1 + 1)):
        for x in range(max(0, x0), min(img.width, x1 + 1)):
            h = _hash(x // freq, y // freq, seed)
            if h < 34:
                img.putpixel((x, y), dk)
            elif h > 224:
                img.putpixel((x, y), hi)
            else:
                img.putpixel((x, y), base)


def bevel_box(w: int, h: int, fill: RGBA, hi: RGBA, lip: RGBA, out: RGBA,
              lip_h: int = 2, grain_dk: RGBA | None = None, grain_hi: RGBA | None = None,
              seed: int = 1) -> Image.Image:
    """Tactile Ore-UI button/surface with crisp 1px outline, 1px top highlight, hard bottom lip."""
    img = new_img(w, h)
    rect(img, 0, 0, w - 1, h - 1, out)
    if grain_dk is not None and grain_hi is not None:
        grained_rect(img, 1, 1, w - 2, h - 2, fill, grain_dk, grain_hi, seed, freq=2)
    else:
        rect(img, 1, 1, w - 2, h - 2, fill)
    # 1px top/left specular highlight (crisp engineered edge)
    hline(img, 1, w - 2, 1, hi)
    vline(img, 1, 1, h - 2 - lip_h, hi)
    # Hard Ore-UI bottom lip (physical push depth!)
    for ly in range(h - 1 - lip_h, h - 1):
        hline(img, 1, w - 2, ly, lip)
    # Outer crisp 1px border (sharp engineered square — NO SaaS pill rounding!)
    hline(img, 0, w - 1, 0, out)
    hline(img, 0, w - 1, h - 1, out)
    vline(img, 0, 0, h - 1, out)
    vline(img, w - 1, 0, h - 1, out)
    return img


def pressed_box(w: int, h: int, fill: RGBA, lip: RGBA, out: RGBA) -> Image.Image:
    img = new_img(w, h)
    rect(img, 0, 0, w - 1, h - 1, out)
    rect(img, 1, 1, w - 2, h - 2, fill)
    hline(img, 1, w - 2, 1, lip)
    hline(img, 1, w - 2, 2, lip)
    hline(img, 0, w - 1, 0, out)
    hline(img, 0, w - 1, h - 1, out)
    vline(img, 0, 0, h - 1, out)
    vline(img, w - 1, 0, h - 1, out)
    return img


def build_ore_panel() -> Image.Image:
    """
    380x210 compact modern Ore-UI selector chassis.
    Subtle stone grain + single crisp hairline divider under header.
    """
    W, H = 380, 210
    img = bevel_box(W, H, C["bg"], C["row_hi"], C["lip_dk"], C["out"],
                    lip_h=2, grain_dk=C["bg_dk"], grain_hi=C["bg_hi"], seed=7)
    # Single crisp structural hairline separating header from mode list
    hline(img, 16, W - 17, 41, C["out"])
    hline(img, 16, W - 17, 42, C["row"])
    return img


def build_ore_row(hover: bool = False) -> Image.Image:
    """348x36 horizontal list row with recessed left 28x28 vanilla-icon slot."""
    W, H = 348, 36
    fill = C["row_hov"] if hover else C["row"]
    hi = C["btn_hi"] if hover else C["row_hi"]
    img = bevel_box(W, H, fill, hi, C["lip_dk"], C["out"], lip_h=2)
    # Recessed left icon well (x=5..32, y=4..31 -> 28x28 exact!)
    rect(img, 5, 4, 32, 31, C["out"])
    rect(img, 6, 5, 31, 30, C["slot"])
    hline(img, 6, 31, 5, C["bg_dk"])
    vline(img, 6, 5, 30, C["bg_dk"])
    hline(img, 6, 31, 30, C["row_hi"])
    vline(img, 31, 5, 30, C["row_hi"])
    return img


def build_ore_row_9s(hover: bool = False) -> Image.Image:
    fill = C["row_hov"] if hover else C["row"]
    hi = C["btn_hi"] if hover else C["row_hi"]
    return bevel_box(24, 24, fill, hi, C["lip_dk"], C["out"], lip_h=2)


def build_slot_box() -> Image.Image:
    img = new_img(24, 24)
    rect(img, 0, 0, 23, 23, C["out"])
    rect(img, 1, 1, 22, 22, C["slot"])
    hline(img, 1, 22, 1, C["bg_dk"])
    vline(img, 1, 1, 22, C["bg_dk"])
    hline(img, 1, 22, 22, C["row_hi"])
    vline(img, 22, 1, 22, C["row_hi"])
    return img


def build_all_sprites() -> Dict[str, Image.Image]:
    return {
        "panel_ore": build_ore_panel(),
        "panel_ore_9s": bevel_box(24, 24, C["bg"], C["row_hi"], C["lip_dk"], C["out"], lip_h=2),
        "row_ore": build_ore_row(hover=False),
        "row_ore_hover": build_ore_row(hover=True),
        "row_ore_9s": build_ore_row_9s(hover=False),
        "row_ore_9s_hover": build_ore_row_9s(hover=True),
        "slot_well": build_slot_box(),
        # Primary Minecraft Realms / Ore-UI Emerald CTA
        "btn_play_primary": bevel_box(62, 22, C["em"], C["em_hi"], C["em_dk"], C["out"], lip_h=2),
        "btn_play_primary_hover": bevel_box(62, 22, C["em_hov"], hx("#8AD470"), C["em_dk"], C["out"], lip_h=2),
        "btn_play_primary_pressed": pressed_box(62, 22, C["em_dk"], C["out"], C["out"]),
        # Secondary Graphite CTA (lifts to emerald on hover or crisp slate)
        "btn_play_secondary": bevel_box(62, 22, C["btn"], C["btn_hi"], C["lip_dk"], C["out"], lip_h=2),
        "btn_play_secondary_hover": bevel_box(62, 22, C["em"], C["em_hi"], C["em_dk"], C["out"], lip_h=2),
        "btn_play_secondary_pressed": pressed_box(62, 22, C["bg_dk"], C["out"], C["out"]),
        # Utility bottom buttons (Wardrobe / Skills)
        "btn_util": bevel_box(171, 21, C["row"], C["row_hi"], C["lip_dk"], C["out"], lip_h=2),
        "btn_util_hover": bevel_box(171, 21, C["btn_hov"], C["btn_hi"], C["lip_dk"], C["out"], lip_h=2),
        "btn_util_pressed": pressed_box(171, 21, C["bg_dk"], C["out"], C["out"]),
        # Square header close button
        "btn_close": bevel_box(22, 22, C["btn"], C["btn_hi"], C["lip_dk"], C["out"], lip_h=2),
        "btn_close_hover": bevel_box(22, 22, C["red"], C["red_hi"], C["red_dk"], C["out"], lip_h=2),
        "btn_close_pressed": pressed_box(22, 22, C["red_dk"], C["out"], C["out"]),
        # Minimal 16x16 pack icon (clean emerald block glyph — zero fake SaaS logo!)
        "pack_crest": _build_pack_crest(),
    }


def _build_pack_crest() -> Image.Image:
    """16x16 minimal geometric Ore-UI mark (strict <= 16 colors)."""
    img = new_img(16, 16, C["bg"])
    art = [
        "................",
        "..OOOOOOOOOOOO..",
        ".OEEEEEEEEEEEEO.",
        ".OEHHHHHHHHHHEO.",
        ".OEHDDDDDDDDHEO.",
        ".OEHDWWWWWWdHEO.",
        ".OEHDWeeeeWdHEO.",
        ".OEHDWeHHWeDHEO.",
        ".OEHDWeHHWeDHEO.",
        ".OEHDWeeeeWdHEO.",
        ".OEHDWWWWWWdHEO.",
        ".OEHddddddddHEO.",
        ".OEDDDDDDDDDDEO.",
        "..OOOOOOOOOOOO..",
        "................",
        "................",
    ]
    cmap = {
        ".": C["bg"],
        "O": C["out"],
        "E": C["em"],
        "H": C["em_hi"],
        "D": C["em_dk"],
        "d": C["em_dk"],
        "W": C["text"],
        "e": C["bg_dk"],
    }
    for y, row in enumerate(art):
        for x, ch in enumerate(row):
            px(img, x, y, cmap[ch])
    return img


def _count_colors(img: Image.Image) -> int:
    pixels = img.get_flattened_data() if hasattr(img, "get_flattened_data") else img.getdata()
    return len({(r, g, b) for r, g, b, a in pixels if a > 0})


if __name__ == "__main__":
    for name, im in build_all_sprites().items():
        print(f"{name:26s} {im.width:3d}x{im.height:3d}  colors={_count_colors(im)}")
