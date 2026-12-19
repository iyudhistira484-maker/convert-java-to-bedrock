#!/usr/bin/env python3
"""
Crisp geometric Minecraft-style small-caps pixel font inspired by the user's reference (image-3.png).

Exports:
  1. draw_mc_text() for preview PNG rendering (pixel-perfect nearest-neighbor, hard drop shadow)
  2. build_java_font_sheet() -> (sheet_png, providers_json) for assets/celestiahub/font/ui.json
     (strictly inside celestiahub:* namespace — ZERO override of assets/minecraft/font/default.json!)
"""

from __future__ import annotations

from typing import Dict, List, Tuple
from PIL import Image, ImageDraw

RGBA = Tuple[int, int, int, int]

# 7-row geometric blocky glyphs matched closely to image-3.png (sharp notched corners, clean bars)
GLYPHS: Dict[str, List[str]] = {
    "A": [".####.", "#....#", "#....#", "######", "#....#", "#....#", "#....#"],
    "B": ["#####.", "#....#", "#....#", "#####.", "#....#", "#....#", "#####."],
    "C": [".#####", "#.....", "#.....", "#.....", "#.....", "#.....", ".#####"],
    "D": ["#####.", "#....#", "#....#", "#....#", "#....#", "#....#", "#####."],
    "E": ["######", "#.....", "#.....", "#####.", "#.....", "#.....", "######"],
    "F": ["######", "#.....", "#.....", "#####.", "#.....", "#.....", "#....."],
    "G": [".#####", "#.....", "#.....", "#..###", "#....#", "#....#", ".####."],
    "H": ["#....#", "#....#", "#....#", "######", "#....#", "#....#", "#....#"],
    "I": ["#####", "..#..", "..#..", "..#..", "..#..", "..#..", "#####"],
    "J": ["..####", "...#..", "...#..", "...#..", "#..#..", "#..#..", ".##..."],
    "K": ["#....#", "#...#.", "#..#..", "###...", "#..#..", "#...#.", "#....#"],
    "L": ["#.....", "#.....", "#.....", "#.....", "#.....", "#.....", "######"],
    "M": ["#....#", "##..##", "#.##.#", "#.##.#", "#....#", "#....#", "#....#"],
    "N": ["#....#", "##...#", "#.#..#", "#..#.#", "#...##", "#....#", "#....#"],
    "O": [".####.", "#....#", "#....#", "#....#", "#....#", "#....#", ".####."],
    "P": ["#####.", "#....#", "#....#", "#####.", "#.....", "#.....", "#....."],
    "Q": [".####.", "#....#", "#....#", "#....#", "#..#.#", "#...#.", ".###.#"],
    "R": ["#####.", "#....#", "#....#", "#####.", "#...#.", "#....#", "#....#"],
    "S": [".#####", "#.....", "#.....", ".####.", ".....#", ".....#", "#####."],
    "T": ["#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."],
    "U": ["#....#", "#....#", "#....#", "#....#", "#....#", "#....#", ".####."],
    "V": ["#....#", "#....#", "#....#", "#....#", ".#..#.", ".#..#.", "..##.."],
    "W": ["#....#", "#....#", "#....#", "#.##.#", "#.##.#", "##..##", "#....#"],
    "X": ["#....#", ".#..#.", "..##..", "..##..", ".#..#.", "#....#", "#....#"],
    "Y": ["#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."],
    "Z": ["######", "....#.", "...#..", "..#...", ".#....", "#.....", "######"],
    "0": [".####.", "#...##", "#..#.#", "#.#..#", "##...#", "#....#", ".####."],
    "1": ["..#.", ".##.", "..#.", "..#.", "..#.", "..#.", ".###"],
    "2": [".####.", "#....#", ".....#", ".####.", "#.....", "#.....", "######"],
    "3": ["#####.", ".....#", ".....#", ".####.", ".....#", ".....#", "#####."],
    "4": ["#....#", "#....#", "#....#", "######", ".....#", ".....#", ".....#"],
    "5": ["######", "#.....", "#####.", ".....#", ".....#", "#....#", ".####."],
    "6": [".####.", "#.....", "#####.", "#....#", "#....#", "#....#", ".####."],
    "7": ["######", ".....#", "....#.", "...#..", "..#...", "..#...", "..#..."],
    "8": [".####.", "#....#", "#....#", ".####.", "#....#", "#....#", ".####."],
    "9": [".####.", "#....#", "#....#", ".#####", ".....#", ".....#", ".####."],
    " ": ["..."],
    ".": ["..", "..", "..", "..", "..", "..", "##"],
    ",": ["..", "..", "..", "..", "..", ".#", "#."],
    ":": ["..", "##", "..", "..", "..", "##", ".."],
    "-": ["....", "....", "....", "####", "....", "....", "...."],
    "/": ["...#", "...#", "..#.", "..#.", ".#..", "#...", "#..."],
    "·": ["..", "..", "..", ".#", "..", "..", ".."],
    "×": [".....", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "....."],
    "!": ["#", "#", "#", "#", "#", ".", "#"],
    "&": [".##..", "#..#.", ".##..", "#.#.#", "#..#.", "#..#.", ".##.#"],
    "'": ["#", "#", ".", ".", ".", ".", "."],
    "+": [".....", "..#..", "..#..", "#####", "..#..", "..#..", "....."],
    "(": [".#", "#.", "#.", "#.", "#.", "#.", ".#"],
    ")": ["#.", ".#", ".#", ".#", ".#", ".#", "#."],
    "_": ["......", "......", "......", "......", "......", "......", "######"],
}


def measure_mc_text(text: str, scale: int = 1, tracking: int = 1) -> int:
    t = text.upper()
    if not t:
        return 0
    total = 0
    for ch in t:
        rows = GLYPHS.get(ch, GLYPHS[" "])
        total += (len(rows[0]) + tracking) * scale
    return max(0, total - tracking * scale)


def draw_mc_text(
    img: Image.Image,
    x: int,
    y: int,
    text: str,
    fill: RGBA,
    scale: int = 1,
    shadow: RGBA | None = None,
    shadow_offset: Tuple[int, int] = (0, 1),
    tracking: int = 1,
) -> None:
    """Draw crisp geometric Minecraft-style small-caps pixel text (supports both upper & lower mapped to clean caps!)."""
    d = ImageDraw.Draw(img)
    cx = x
    sx, sy = shadow_offset
    for ch in text.upper():
        rows = GLYPHS.get(ch, GLYPHS[" "])
        gw = len(rows[0])
        if shadow is not None:
            for ry, row in enumerate(rows):
                for rx, bit in enumerate(row):
                    if bit == "#":
                        x0 = cx + rx * scale + sx * scale
                        y0 = y + ry * scale + sy * scale
                        d.rectangle([x0, y0, x0 + scale - 1, y0 + scale - 1], fill=shadow)
        for ry, row in enumerate(rows):
            for rx, bit in enumerate(row):
                if bit == "#":
                    x0 = cx + rx * scale
                    y0 = y + ry * scale
                    d.rectangle([x0, y0, x0 + scale - 1, y0 + scale - 1], fill=fill)
        cx += (gw + tracking) * scale


def build_java_font_sheet() -> Tuple[Image.Image, dict]:
    """
    Build a crisp 80x64 bitmap font sheet strictly under celestiahub:ui (ASCII only, zero PUA collision!).
    Single bitmap provider with exact row-count parity (8 rows x 8px = 64px) mapping both
    uppercase AND lowercase directly to crisp geometric small-caps glyphs matching image-3.png.
    """
    chars_ordered = [
        "ABCDEFGHIJ",
        "KLMNOPQRST",
        "UVWXYZ0123",
        "456789.,:-",
        "/!·×&'+()_",
        "abcdefghij",
        "klmnopqrst",
        "uvwxyz    ",
    ]
    cell_w, cell_h = 8, 8
    cols, rows_n = 10, len(chars_ordered)
    sheet = Image.new("RGBA", (cols * cell_w, rows_n * cell_h), (0, 0, 0, 0))
    d = ImageDraw.Draw(sheet)

    for r_idx, line in enumerate(chars_ordered):
        for c_idx, ch in enumerate(line):
            if ch == " ":
                continue
            glyph = GLYPHS.get(ch.upper())
            if not glyph:
                continue
            ox = c_idx * cell_w
            oy = r_idx * cell_h
            for gy, grow in enumerate(glyph):
                for gx, bit in enumerate(grow):
                    if bit == "#":
                        d.point((ox + gx, oy + gy), fill=(255, 255, 255, 255))

    font_json = {
        "providers": [
            {
                "type": "space",
                "advances": {" ": 4},
            },
            {
                "type": "bitmap",
                "file": "celestiahub:font/mc_small.png",
                "ascent": 7,
                "height": 8,
                "chars": chars_ordered,
            },
        ]
    }
    return sheet, font_json
