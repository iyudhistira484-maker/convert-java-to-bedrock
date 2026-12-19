#!/usr/bin/env python3
"""
Asset composer for CelestiaHubUI v7 — Celestia Console Showcase (3-mode widescreen layout).

  - Rounded matte obsidian glass window (880x496 @ 2x)
  - Bold golden geometric wordmark ("CELESTIA") matching image-3.png pixel font geometry
  - Compact top-right nav pill chips (WARDROBE, PARKOUR, STORE, DISCORD) + rounded close chip (x)
  - Wide rounded Hero Stage banners (808x232 @ 2x) for the 3 realms (Survival, Skyblock, KitPvP)
    + sleek sub-page header banners for Wardrobe & Skills
  - 3 generous wide landscape carousel cards (260x128 @ 2x -> 130x64 logical!) in default/hover/active
  - Sleek golden pill CTA button (216x48 @ 2x)
"""

from __future__ import annotations

from pathlib import Path
from typing import Dict, Tuple

from PIL import Image, ImageDraw, ImageEnhance, ImageFilter

from mc_font import draw_mc_text, measure_mc_text

RGBA = Tuple[int, int, int, int]
RAW_DIR = Path(__file__).resolve().parent / "hero_raw"

MODE_IDS = ("survival", "skyblock", "kitpvp")
SUB_IDS = ("wardrobe", "skills")

PALETTE = {
    "bg": (10, 13, 20, 255),          # #0A0D14 matte console obsidian-navy
    "rim": (34, 42, 58, 255),         # #222A3A subtle 1px hairline border
    "gold_hi": (255, 226, 128, 255),  # #FFE280 bright gold text face (matches image-3.png!)
    "gold": (245, 197, 66, 255),      # #F5C542 signature accent
    "gold_sh": (108, 78, 16, 255),    # #6C4E10 hard dark olive-amber pixel shadow
    "chip_bg": (22, 27, 38, 255),     # #161B26 header pill chip fill
    "chip_rim": (46, 56, 78, 255),    # #2E384E header pill rim
    "chip_hov": (32, 38, 52, 255),
    "chip_hov_rim": (245, 197, 66, 255),
    "close_hov": (52, 28, 36, 255),
    "close_hov_rim": (214, 96, 96, 255),
    "text": (245, 247, 251, 255),
    "text_sh": (20, 24, 34, 255),
    "muted": (176, 186, 204, 255),
    "subtle": (118, 130, 152, 255),
    "dark_ink": (20, 16, 10, 255),
}


def rounded_mask(w: int, h: int, radius: int) -> Image.Image:
    ss = 4
    m = Image.new("L", (w * ss, h * ss), 0)
    d = ImageDraw.Draw(m)
    d.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1], radius=radius * ss, fill=255)
    return m.resize((w, h), Image.Resampling.LANCZOS)


def cover_crop(img: Image.Image, target_w: int, target_h: int, focus_x: float = 0.5, focus_y: float = 0.5) -> Image.Image:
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
    d.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1], radius=r * ss, fill=PALETTE["rim"])
    d.rounded_rectangle([2 * ss, 2 * ss, w * ss - 1 - 2 * ss, h * ss - 1 - 2 * ss],
                        radius=(r - 2) * ss, fill=PALETTE["bg"])
    img = hi.resize((w, h), Image.Resampling.LANCZOS)

    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse([-140, -190, 560, 170], fill=(245, 197, 66, 14))
    glow = glow.filter(ImageFilter.GaussianBlur(48))
    mask = rounded_mask(w - 4, h - 4, r - 2)
    clipped = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    clipped.paste(glow, (0, 0))
    clip_mask = Image.new("L", (w, h), 0)
    clip_mask.paste(mask, (2, 2))
    clipped.putalpha(Image.composite(glow.getchannel("A"), Image.new("L", (w, h), 0), clip_mask))
    img.alpha_composite(clipped)
    return img


def build_wordmark(text: str = "CELESTIA") -> Image.Image:
    """Crisp gold pixel-font wordmark matching image-3.png with hard dark shadow."""
    scale = 4
    w = measure_mc_text(text, scale=scale, tracking=1) + scale * 2
    h = 9 * scale
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    draw_mc_text(img, 0, 0, text, PALETTE["gold_hi"], scale=scale, shadow=PALETTE["gold_sh"], shadow_offset=(0, 1), tracking=1)
    return img


def build_hero_banner(key: str, w: int = 808, h: int = 232, r: int = 16, scrim_left: bool = True) -> Image.Image:
    raw = Image.open(RAW_DIR / f"{key}.png").convert("RGBA")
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

    scrim = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px_s = scrim.load()
    for x in range(w):
        if scrim_left:
            t = x / float(w)
            if t < 0.30:
                a = 242
            elif t < 0.68:
                p = (t - 0.30) / 0.38
                a = int(round(242 * (1.0 - (1.0 - (1.0 - p) ** 2.1))))
            else:
                a = 0
        else:
            a = 130
        for y in range(h):
            by = max(0.0, (y - h * 0.72) / (h * 0.28))
            ba = int(round(82 * (by ** 1.55)))
            px_s[x, y] = (10, 14, 22, min(246, max(a, ba)))
    bg.alpha_composite(scrim)

    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    out.paste(bg, (0, 0), rounded_mask(w, h, r))

    ss = 4
    rim_hi = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    rd = ImageDraw.Draw(rim_hi)
    rd.rounded_rectangle([1, 1, w * ss - 2, h * ss - 2], radius=r * ss,
                         outline=(255, 255, 255, 36), width=2 * ss)
    out.alpha_composite(rim_hi.resize((w, h), Image.Resampling.LANCZOS))
    return out


def build_wide_card(key: str, state: str) -> Image.Image:
    """Generous 3-up landscape carousel card (260x128 @ 2x -> 130x64 logical px)."""
    w, h, r = 260, 128, 12
    raw = Image.open(RAW_DIR / f"{key}.png").convert("RGBA")
    focus_map = {
        "survival": (0.74, 0.56),
        "skyblock": (0.62, 0.44),
        "kitpvp": (0.68, 0.54),
    }
    fx, fy = focus_map[key]
    art = cover_crop(raw, w, h, focus_x=fx, focus_y=fy)

    if state == "default":
        art = ImageEnhance.Brightness(art).enhance(0.70)
        art = ImageEnhance.Color(art).enhance(0.88)
        border_col = (44, 53, 72, 255)
        border_w = 2
    elif state == "hover":
        art = ImageEnhance.Brightness(art).enhance(0.94)
        border_col = (158, 170, 194, 255)
        border_w = 2
    else:  # active
        art = ImageEnhance.Brightness(art).enhance(1.08)
        art = ImageEnhance.Color(art).enhance(1.10)
        border_col = PALETTE["gold"]
        border_w = 4

    # Smooth bottom scrim so crisp small-caps card label pops cleanly
    scrim = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ps = scrim.load()
    for y in range(h):
        if y < int(h * 0.44):
            a = 0
        else:
            p = max(0.0, (y - h * 0.44) / (h * 0.56))
            a = int(round(228 * (p ** 1.35)))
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
    """Sleek rounded amber-gold pill CTA button (224x48 @ 2x)."""
    w, h, r, ss = 224, 48, 10, 4
    if state == "default":
        top_c, bot_c, lip_c = (255, 220, 102, 255), (232, 166, 36, 255), (156, 98, 18, 255)
    elif state == "hover":
        top_c, bot_c, lip_c = (255, 236, 144, 255), (248, 190, 56, 255), (176, 114, 22, 255)
    else:
        top_c, bot_c, lip_c = (212, 148, 28, 255), (194, 132, 22, 255), (130, 78, 12, 255)

    grad = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    pg = grad.load()
    for y in range(h):
        t = y / max(1, h - 1)
        col = tuple(int(round(top_c[i] + (bot_c[i] - top_c[i]) * t)) for i in range(4))
        for x in range(w):
            pg[x, y] = col

    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    img.paste(grad, (0, 0), rounded_mask(w, h, r))

    lip = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    ld = ImageDraw.Draw(lip)
    if state != "pressed":
        ld.rounded_rectangle([2 * ss, 2 * ss, w * ss - 1 - 2 * ss, h * ss - 1 - 2 * ss],
                             radius=(r - 1) * ss, outline=(255, 245, 205, 85), width=2 * ss)
    ld.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1],
                         radius=r * ss, outline=lip_c, width=2 * ss)
    img.alpha_composite(lip.resize((w, h), Image.Resampling.LANCZOS))
    return img


def build_nav_chip(w: int, h: int, r: int, state: str, close_style: bool = False) -> Image.Image:
    ss = 4
    bg = PALETTE["chip_bg"]
    rim = PALETTE["chip_rim"]
    if state == "hover":
        bg = PALETTE["close_hov"] if close_style else PALETTE["chip_hov"]
        rim = PALETTE["close_hov_rim"] if close_style else PALETTE["chip_hov_rim"]
    elif state == "pressed":
        bg = (30, 20, 26, 255) if close_style else (18, 22, 30, 255)
        rim = (176, 76, 76, 255) if close_style else (200, 156, 44, 255)

    hi = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(hi)
    d.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1], radius=r * ss, fill=rim)
    d.rounded_rectangle([2 * ss, 2 * ss, w * ss - 1 - 2 * ss, h * ss - 1 - 2 * ss],
                        radius=(r - 2) * ss, fill=bg)
    return hi.resize((w, h), Image.Resampling.LANCZOS)


def build_pack_crest() -> Image.Image:
    w, h, r, ss = 64, 64, 14, 4
    hi = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(hi)
    d.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1], radius=r * ss, fill=PALETTE["rim"])
    d.rounded_rectangle([3 * ss, 3 * ss, w * ss - 1 - 3 * ss, h * ss - 1 - 3 * ss],
                        radius=(r - 3) * ss, fill=PALETTE["bg"])
    cx, cy = w * ss // 2, h * ss // 2
    pts = [
        (cx, cy - 19 * ss), (cx + 5 * ss, cy - 6 * ss),
        (cx + 19 * ss, cy), (cx + 5 * ss, cy + 6 * ss),
        (cx, cy + 19 * ss), (cx - 5 * ss, cy + 6 * ss),
        (cx - 19 * ss, cy), (cx - 5 * ss, cy - 6 * ss),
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
        "btn_nav_pill": build_nav_chip(136, 38, 8, "default", False),
        "btn_nav_pill_hover": build_nav_chip(136, 38, 8, "hover", False),
        "btn_nav_pill_pressed": build_nav_chip(136, 38, 8, "pressed", False),
        "btn_nav_md": build_nav_chip(120, 38, 8, "default", False),
        "btn_nav_md_hover": build_nav_chip(120, 38, 8, "hover", False),
        "btn_nav_md_pressed": build_nav_chip(120, 38, 8, "pressed", False),
        "btn_nav_xs": build_nav_chip(92, 38, 8, "default", False),
        "btn_nav_xs_hover": build_nav_chip(92, 38, 8, "hover", False),
        "btn_nav_xs_pressed": build_nav_chip(92, 38, 8, "pressed", False),
        "btn_nav_sm": build_nav_chip(116, 38, 8, "default", False),
        "btn_nav_sm_hover": build_nav_chip(116, 38, 8, "hover", False),
        "btn_nav_sm_pressed": build_nav_chip(116, 38, 8, "pressed", False),
        "btn_close_x": build_nav_chip(38, 38, 8, "default", True),
        "btn_close_x_hover": build_nav_chip(38, 38, 8, "hover", True),
        "btn_close_x_pressed": build_nav_chip(38, 38, 8, "pressed", True),
        "pack_crest": build_pack_crest(),
    }
    for key in MODE_IDS:
        out[f"hero_{key}"] = build_hero_banner(key, w=808, h=232, r=16, scrim_left=True)
        out[f"card_{key}"] = build_wide_card(key, "default")
        out[f"card_{key}_hover"] = build_wide_card(key, "hover")
        out[f"card_{key}_active"] = build_wide_card(key, "active")
    # Sub-view header strips for Wardrobe / Skills pages
    for key in SUB_IDS:
        out[f"sub_{key}"] = build_hero_banner(key, w=808, h=116, r=14, scrim_left=True)
    return out


if __name__ == "__main__":
    sp = build_all_sprites()
    for name, im in sp.items():
        print(f"{name:<28} {im.width:>4}x{im.height:<4}")
