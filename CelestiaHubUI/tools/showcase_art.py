#!/usr/bin/env python3
"""
Asset composer for CelestiaHubUI v6 — Celestia Console Showcase.

Transforms the 5 studio pixel-art key illustrations in tools/hero_raw/ into:
  - Crisp rounded obsidian glass outer frame (880x496 @ 2x)
  - Bold golden-amber shaded block wordmark ("CELESTIA")
  - 5 wide rounded Hero Stage banners (640x188) with smooth dark-left readability scrim
  - 5 rounded thumbnail carousel cards (152x116) in 3 states: default, hover, active
  - Sleek golden rounded pill CTA button (208x48 @ 2x) + subtle rounded close chip (40x40 @ 2x)
"""

from __future__ import annotations

from pathlib import Path
from typing import Dict, Tuple

from PIL import Image, ImageDraw, ImageEnhance, ImageFilter

RGBA = Tuple[int, int, int, int]
RAW_DIR = Path(__file__).resolve().parent / "hero_raw"

HERO_IDS = ("survival", "skyblock", "kitpvp", "wardrobe", "skills")

PALETTE = {
    "bg": (10, 13, 20, 255),          # #0A0D14 deep console obsidian-navy
    "rim": (34, 42, 58, 255),         # #222A3A subtle 1px hairline border
    "rim_inner": (18, 23, 33, 255),   # #121721 soft inner bevel
    "gold_hi": (255, 224, 125, 255),  # #FFE07D warm sunlit highlight
    "gold": (245, 197, 66, 255),      # #F5C542 signature accent
    "gold_mid": (223, 155, 36, 255),  # #DF9B24 amber body
    "gold_dark": (146, 86, 16, 255),  # #925610 crisp hard drop bevel
    "chip_bg": (22, 27, 38, 255),     # #161B26 close chip fill
    "chip_rim": (42, 51, 70, 255),    # #2A3346 close chip rim
    "chip_hov": (48, 30, 38, 255),
    "chip_hov_rim": (214, 96, 96, 255),
    "text": (245, 247, 251, 255),
    "muted": (154, 165, 184, 255),
    "subtle": (110, 122, 143, 255),
    "dark_ink": (20, 16, 10, 255),
}

# Custom bold block display glyphs for the golden "CELESTIA" header wordmark
WORDMARK_GLYPHS = {
    "C": [".#####", "##....", "##....", "##....", "##....", ".#####"],
    "E": ["######", "##....", "#####.", "##....", "##....", "######"],
    "L": ["##....", "##....", "##....", "##....", "##....", "######"],
    "S": [".#####", "##....", ".####.", "....##", "....##", "#####."],
    "T": ["######", "..##..", "..##..", "..##..", "..##..", "..##.."],
    "I": ["##", "##", "##", "##", "##", "##"],
    "A": [".####.", "##..##", "######", "##..##", "##..##", "##..##"],
}


def rounded_mask(w: int, h: int, radius: int) -> Image.Image:
    """Smooth 4x supersampled rounded-rectangle alpha mask (crisp console corners!)."""
    ss = 4
    m = Image.new("L", (w * ss, h * ss), 0)
    d = ImageDraw.Draw(m)
    d.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1], radius=radius * ss, fill=255)
    return m.resize((w, h), Image.Resampling.LANCZOS)


def cover_crop(img: Image.Image, target_w: int, target_h: int, focus_x: float = 0.5, focus_y: float = 0.5) -> Image.Image:
    """Aspect-fill crop preserving sharp pixel-art detail without stretching."""
    src_w, src_h = img.size
    target_ratio = target_w / target_h
    src_ratio = src_w / src_h
    if src_ratio > target_ratio:
        crop_h = src_h
        crop_w = int(round(src_h * target_ratio))
    else:
        crop_w = src_w
        crop_h = int(round(src_w / target_ratio))
    x0 = int(round((src_w - crop_w) * max(0.0, min(1.0, focus_x))))
    y0 = int(round((src_h - crop_h) * max(0.0, min(1.0, focus_y))))
    return img.crop((x0, y0, x0 + crop_w, y0 + crop_h)).resize((target_w, target_h), Image.Resampling.LANCZOS)


def build_panel_showcase() -> Image.Image:
    """Sleek rounded matte obsidian console window (440x248 rendered @ 2x -> 880x496)."""
    w, h, r, ss = 880, 496, 22, 4
    hi = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(hi)
    # Soft outer rim + clean matte dark glass body
    d.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1], radius=r * ss, fill=PALETTE["rim"])
    d.rounded_rectangle([2 * ss, 2 * ss, w * ss - 1 - 2 * ss, h * ss - 1 - 2 * ss],
                        radius=(r - 2) * ss, fill=PALETTE["bg"])
    img = hi.resize((w, h), Image.Resampling.LANCZOS)

    # Very subtle warm top ambient radial sheen (matching image-2.png)
    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse([-140, -190, 560, 170], fill=(245, 197, 66, 14))
    glow = glow.filter(ImageFilter.GaussianBlur(48))
    mask = rounded_mask(w - 4, h - 4, r - 2)
    alpha = glow.getchannel("A")
    # Clip subtle glow strictly inside rounded window
    clipped = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    clipped.paste(glow, (0, 0))
    clip_mask = Image.new("L", (w, h), 0)
    clip_mask.paste(mask, (2, 2))
    clipped.putalpha(Image.composite(alpha, Image.new("L", (w, h), 0), clip_mask))
    img.alpha_composite(clipped)
    return img


def build_wordmark(text: str = "CELESTIA") -> Image.Image:
    """Bold golden-amber shaded block display wordmark (crisp console branding!)."""
    cell = 5
    gap_px = 5
    total_w = sum(len(WORDMARK_GLYPHS[ch][0]) * cell + gap_px for ch in text) - gap_px
    h = 6 * cell + 5  # extra space for crisp 3D drop bevel
    img = Image.new("RGBA", (total_w + 2, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    row_grad = [
        (255, 232, 145, 255),
        (255, 214, 96, 255),
        (246, 189, 58, 255),
        (232, 159, 36, 255),
        (210, 128, 24, 255),
        (178, 98, 16, 255),
    ]
    cx = 0
    for ch in text:
        rows = WORDMARK_GLYPHS[ch]
        # Hard dark amber 3D bevel underneath
        for ry, row in enumerate(rows):
            for rx, bit in enumerate(row):
                if bit == "#":
                    x0, y0 = cx + rx * cell, ry * cell
                    d.rectangle([x0, y0 + 4, x0 + cell - 1, y0 + cell + 3], fill=(92, 48, 8, 255))
        # Crisp warm gold gradient face
        for ry, row in enumerate(rows):
            for rx, bit in enumerate(row):
                if bit == "#":
                    x0, y0 = cx + rx * cell, ry * cell
                    d.rectangle([x0, y0, x0 + cell - 1, y0 + cell - 1], fill=row_grad[ry])
                    if ry == 0:
                        d.rectangle([x0, y0, x0 + cell - 1, y0 + 1], fill=(255, 245, 198, 255))
        cx += len(rows[0]) * cell + gap_px
    return img


def build_hero_banner(key: str) -> Image.Image:
    """Wide rounded Hero Stage banner (808x236 @ 2x) with crisp dark-left readability scrim."""
    w, h, r = 808, 236, 16
    raw = Image.open(RAW_DIR / f"{key}.png").convert("RGBA")

    # Frame each realm thoughtfully so its hero subject shines cleanly on the right
    focus_map = {
        "survival": (0.72, 0.56),
        "skyblock": (0.62, 0.44),
        "kitpvp": (0.64, 0.56),
        "wardrobe": (0.60, 0.48),
        "skills": (0.58, 0.48),
    }
    fx, fy = focus_map[key]
    bg = cover_crop(raw, w, h, focus_x=fx, focus_y=fy)
    bg = ImageEnhance.Contrast(bg).enhance(1.06)
    bg = ImageEnhance.Color(bg).enhance(1.08)

    # Smooth dark-left to transparent gradient scrim so overlaid title/desc/button pop effortlessly
    scrim = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px_s = scrim.load()
    for x in range(w):
        t = x / float(w)
        if t < 0.28:
            a = 240
        elif t < 0.66:
            p = (t - 0.28) / 0.38
            # Smooth cubic ease-out falloff
            e = 1.0 - (1.0 - p) ** 2.1
            a = int(round(240 * (1.0 - e)))
        else:
            a = 0
        # Slight bottom vignette across entire width for premium grounding
        for y in range(h):
            by = max(0.0, (y - h * 0.72) / (h * 0.28))
            ba = int(round(75 * (by ** 1.6)))
            px_s[x, y] = (10, 14, 22, min(245, max(a, ba)))
    bg.alpha_composite(scrim)

    # Very subtle top-edge sheen + rounded corner alpha mask + crisp 1px inner border
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    mask = rounded_mask(w, h, r)
    out.paste(bg, (0, 0), mask)

    ss = 4
    rim_hi = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    rd = ImageDraw.Draw(rim_hi)
    rd.rounded_rectangle([1, 1, w * ss - 2, h * ss - 2], radius=r * ss,
                         outline=(255, 255, 255, 34), width=2 * ss)
    out.alpha_composite(rim_hi.resize((w, h), Image.Resampling.LANCZOS))
    return out


def build_thumb_card(key: str, state: str) -> Image.Image:
    """Rounded carousel thumbnail card (152x116 @ 2x) — default / hover / active."""
    w, h, r = 152, 116, 12
    raw = Image.open(RAW_DIR / f"{key}.png").convert("RGBA")
    focus_map = {
        "survival": (0.76, 0.56),
        "skyblock": (0.64, 0.44),
        "kitpvp": (0.72, 0.54),
        "wardrobe": (0.68, 0.46),
        "skills": (0.68, 0.46),
    }
    fx, fy = focus_map[key]
    art = cover_crop(raw, w, h, focus_x=fx, focus_y=fy)

    if state == "default":
        dim = 0.84 if key == "wardrobe" else (0.82 if key == "skills" else 0.72)
        art = ImageEnhance.Brightness(art).enhance(dim)
        art = ImageEnhance.Color(art).enhance(0.90)
        border_col = (44, 53, 72, 255)
        border_w = 2
    elif state == "hover":
        art = ImageEnhance.Brightness(art).enhance(0.92)
        border_col = (142, 152, 174, 255)
        border_w = 2
    else:  # active
        art = ImageEnhance.Brightness(art).enhance(1.06)
        art = ImageEnhance.Color(art).enhance(1.10)
        border_col = PALETTE["gold"]
        border_w = 4

    # Bottom gradient scrim so crisp card title sits cleanly inside the thumbnail
    scrim = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ps = scrim.load()
    for y in range(h):
        if y < int(h * 0.52):
            a = 0
        else:
            p = max(0.0, (y - h * 0.52) / (h * 0.48))
            a = int(round(220 * (p ** 1.35)))
        for x in range(w):
            ps[x, y] = (8, 11, 18, a)
    art.alpha_composite(scrim)

    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    out.paste(art, (0, 0), rounded_mask(w, h, r))

    ss = 4
    rim_hi = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    rd = ImageDraw.Draw(rim_hi)
    rd.rounded_rectangle([border_w * ss // 2, border_w * ss // 2,
                          w * ss - 1 - border_w * ss // 2, h * ss - 1 - border_w * ss // 2],
                         radius=r * ss, outline=border_col, width=border_w * ss)
    out.alpha_composite(rim_hi.resize((w, h), Image.Resampling.LANCZOS))
    return out


def build_cta_gold(state: str) -> Image.Image:
    """Sleek rounded amber-gold pill CTA button (208x48 @ 2x)."""
    w, h, r, ss = 208, 48, 10, 4
    if state == "default":
        top_c = (255, 214, 92, 255)
        bot_c = (229, 162, 34, 255)
        lip_c = (158, 96, 16, 255)
    elif state == "hover":
        top_c = (255, 232, 134, 255)
        bot_c = (245, 186, 52, 255)
        lip_c = (176, 110, 20, 255)
    else:  # pressed
        top_c = (212, 148, 28, 255)
        bot_c = (194, 132, 22, 255)
        lip_c = (130, 78, 12, 255)

    # Vertical smooth gradient inside rounded pill
    grad = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    pg = grad.load()
    for y in range(h):
        t = y / max(1, h - 1)
        col = tuple(int(round(top_c[i] + (bot_c[i] - top_c[i]) * t)) for i in range(4))
        for x in range(w):
            pg[x, y] = col

    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    img.paste(grad, (0, 0), rounded_mask(w, h, r))

    # Subtle bottom lip & crisp highlight line
    lip = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    ld = ImageDraw.Draw(lip)
    if state != "pressed":
        ld.rounded_rectangle([2 * ss, 2 * ss, w * ss - 1 - 2 * ss, h * ss - 1 - 2 * ss],
                             radius=(r - 1) * ss, outline=(255, 245, 205, 85), width=2 * ss)
    ld.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1],
                         radius=r * ss, outline=lip_c, width=2 * ss)
    img.alpha_composite(lip.resize((w, h), Image.Resampling.LANCZOS))
    return img


def build_close_x(state: str) -> Image.Image:
    """Sleek rounded close chip (40x40 @ 2x)."""
    w, h, r, ss = 40, 40, 8, 4
    bg = PALETTE["chip_bg"]
    rim = PALETTE["chip_rim"]
    if state == "hover":
        bg = PALETTE["chip_hov"]
        rim = PALETTE["chip_hov_rim"]
    elif state == "pressed":
        bg = (30, 20, 26, 255)
        rim = (176, 76, 76, 255)

    hi = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(hi)
    d.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1], radius=r * ss, fill=rim)
    d.rounded_rectangle([2 * ss, 2 * ss, w * ss - 1 - 2 * ss, h * ss - 1 - 2 * ss],
                        radius=(r - 2) * ss, fill=bg)
    return hi.resize((w, h), Image.Resampling.LANCZOS)


def build_pack_crest() -> Image.Image:
    """Clean 64x64 rounded gold star crest icon for resource pack manifest."""
    w, h, r, ss = 64, 64, 14, 4
    hi = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(hi)
    d.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1], radius=r * ss, fill=PALETTE["rim"])
    d.rounded_rectangle([3 * ss, 3 * ss, w * ss - 1 - 3 * ss, h * ss - 1 - 3 * ss],
                        radius=(r - 3) * ss, fill=PALETTE["bg"])
    cx, cy = w * ss // 2, h * ss // 2
    pts = [
        (cx, cy - 19 * ss),
        (cx + 5 * ss, cy - 6 * ss),
        (cx + 19 * ss, cy),
        (cx + 5 * ss, cy + 6 * ss),
        (cx, cy + 19 * ss),
        (cx - 5 * ss, cy + 6 * ss),
        (cx - 19 * ss, cy),
        (cx - 5 * ss, cy - 6 * ss),
    ]
    d.polygon(pts, fill=PALETTE["gold"])
    d.ellipse([cx - 4 * ss, cy - 4 * ss, cx + 4 * ss, cy + 4 * ss], fill=PALETTE["gold_hi"])
    return hi.resize((w, h), Image.Resampling.LANCZOS)


def build_all_sprites() -> Dict[str, Image.Image]:
    out: Dict[str, Image.Image] = {
        "panel_showcase": build_panel_showcase(),
        "wordmark_celestia": build_wordmark("CELESTIA"),
        "btn_cta_gold": build_cta_gold("default"),
        "btn_cta_gold_hover": build_cta_gold("hover"),
        "btn_cta_gold_pressed": build_cta_gold("pressed"),
        "btn_close_x": build_close_x("default"),
        "btn_close_x_hover": build_close_x("hover"),
        "btn_close_x_pressed": build_close_x("pressed"),
        "pack_crest": build_pack_crest(),
    }
    for key in HERO_IDS:
        out[f"hero_{key}"] = build_hero_banner(key)
        out[f"thumb_{key}"] = build_thumb_card(key, "default")
        out[f"thumb_{key}_hover"] = build_thumb_card(key, "hover")
        out[f"thumb_{key}_active"] = build_thumb_card(key, "active")
    return out


if __name__ == "__main__":
    sprites = build_all_sprites()
    for name, im in sprites.items():
        print(f"{name:<28} {im.width:>4}x{im.height:<4}")
