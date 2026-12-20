#!/usr/bin/env python3
"""
Pixel-identical asset composer for CelestiaHubUI v7 — Celestia Console Showcase.

EVERY piece of UI typography (eyebrow, 5x gold hero title, 2-line hero description,
card titles + right-aligned sub-labels, top-right nav pills, close glyph, PLAY /
SPACE TO PLAY CTAs, and bottom control hints) is baked straight into the crisp
2x PNG sprites from config.yml + mc_font.py so that:
  - Java RP (ItemDisplay quads)
  - Bedrock RP (ui/server_form.json images)
  - CelestiaHubUI/preview/celestiahub-preview.png
all composite the EXACT same pixels (zero font/kerning drift, zero missing labels!).
"""

from __future__ import annotations

from pathlib import Path
from typing import Dict, List, Tuple

from PIL import Image, ImageDraw, ImageEnhance, ImageFilter

from mc_font import draw_mc_text, measure_mc_text

RGBA = Tuple[int, int, int, int]
RAW_DIR = Path(__file__).resolve().parent / "hero_raw"

MODE_IDS = ("survival", "skyblock", "kitpvp")
SUB_IDS = ("wardrobe", "skills")

# Dynamic status badge registry — exact order MUST match StatusBadge.RENDERED in Java!
# Tuple: (sprite_key, hero_label, card_label, style_key, bedrock_tag)
BADGE_SPECS = (
    ("live",        "ONLINE",      "LIVE",  "live",        "§z§l§i§v"),
    ("soon_amber",  "COMING SOON", "SOON",  "soon_amber",  "§z§s§a§m"),
    ("soon_violet", "COMING SOON", "SOON",  "soon_violet", "§z§s§v§i"),
    ("maintenance", "MAINTENANCE", "MAINT", "maintenance", "§z§m§n§t"),
    ("offline",     "OFFLINE",     "OFF",   "offline",     "§z§o§f§f"),
    ("beta",        "BETA",        "BETA",  "beta",        "§z§b§e§t"),
    ("new",         "NEW",         "NEW",   "new",         "§z§n§e§w"),
)

PALETTE = {
    "bg": (10, 13, 20, 255),          # #0A0D14 matte console obsidian-navy
    "rim": (34, 42, 58, 255),         # #222A3A subtle 1px hairline border
    "gold_hi": (255, 226, 128, 255),  # #FFE280 bright gold text face (matches image-3.png)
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


def build_panel_showcase(w: int = 880, h: int = 496, radius: int = 0) -> Image.Image:
    """Flush matte obsidian console window (radius=0 hides FocusableTextWidget outline cleanly)."""
    if radius > 0:
        ss = 4
        hi = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
        d = ImageDraw.Draw(hi)
        d.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1], radius=radius * ss, fill=PALETTE["rim"])
        d.rounded_rectangle([2 * ss, 2 * ss, w * ss - 1 - 2 * ss, h * ss - 1 - 2 * ss],
                            radius=(radius - 2) * ss, fill=PALETTE["bg"])
        img = hi.resize((w, h), Image.Resampling.LANCZOS)
    else:
        img = Image.new("RGBA", (w, h), PALETTE["bg"])
        ImageDraw.Draw(img).rectangle([0, 0, w - 1, h - 1], outline=PALETTE["rim"], width=2)

    glow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse([-140, -190, 560, 170], fill=(245, 197, 66, 14))
    glow = glow.filter(ImageFilter.GaussianBlur(48))
    clipped = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    clipped.paste(glow, (0, 0))
    clip_mask = Image.new("L", (w, h), 0)
    if radius > 0:
        clip_mask.paste(rounded_mask(w - 4, h - 4, radius - 2), (2, 2))
    else:
        ImageDraw.Draw(clip_mask).rectangle([2, 2, w - 3, h - 3], fill=255)
    clipped.putalpha(Image.composite(glow.getchannel("A"), Image.new("L", (w, h), 0), clip_mask))
    img.alpha_composite(clipped)
    return img


def build_wordmark(text: str = "CELESTIA") -> Image.Image:
    """Crisp gold pixel-font wordmark (exact 208x34 @ 2x -> 104x17 logical px)."""
    scale = 4
    w = measure_mc_text(text, scale=scale, tracking=1) + scale * 2
    h = 9 * scale
    raw = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    draw_mc_text(raw, 0, 0, text, PALETTE["gold_hi"], scale=scale, shadow=PALETTE["gold_sh"], shadow_offset=(0, 1), tracking=1)
    target_h = 34
    target_w = int(round(w * (target_h / h)))
    return raw.resize((target_w, target_h), Image.Resampling.NEAREST)


def draw_status_badge(canvas: Image.Image, right_x: int, y: int, label: str, style: str, scale: int = 1) -> None:
    """Crisp rounded status pill with glowing status dot + small-caps label (right-aligned)."""
    styles = {
        "live":        ((8, 22, 16, 220),  (52, 178, 108, 255),  (92, 238, 144, 255),  (174, 250, 200, 255)),
        "soon_violet": ((20, 14, 34, 226), (138, 108, 224, 255), (196, 168, 255, 255), (232, 220, 255, 255)),
        "soon_amber":  ((28, 20, 10, 224), (206, 148, 56, 255),  (250, 190, 86, 255),  (255, 228, 162, 255)),
        "maintenance": ((34, 20, 10, 226), (224, 123, 57, 255),  (255, 166, 77, 255),  (255, 226, 186, 255)),
        "offline":     ((32, 14, 18, 226), (196, 78, 86, 255),   (242, 104, 112, 255), (255, 196, 200, 255)),
        "beta":        ((10, 22, 34, 226), (58, 160, 216, 255),  (108, 212, 255, 255), (200, 240, 255, 255)),
        "new":         ((14, 28, 12, 226), (88, 196, 74, 255),   (155, 255, 114, 255), (218, 255, 196, 255)),
    }
    fill_c, rim_c, dot_c, txt_c = styles.get(style, styles["soon_violet"])
    txt = label.upper()
    tw = measure_mc_text(txt, scale=scale)
    pad_x = 12 if scale >= 2 else 8
    dot_d = 8 if scale >= 2 else 6
    gap = 7 if scale >= 2 else 5
    h = 28 if scale >= 2 else 18
    w = pad_x + dot_d + gap + tw + pad_x
    r = h // 2
    ss = 4

    pill = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(pill)
    d.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1], radius=r * ss, fill=rim_c)
    d.rounded_rectangle([ss, ss, w * ss - 1 - ss, h * ss - 1 - ss], radius=(r - 1) * ss, fill=fill_c)
    dx0 = pad_x * ss
    dy0 = ((h - dot_d) // 2) * ss
    d.ellipse([dx0, dy0, dx0 + dot_d * ss, dy0 + dot_d * ss], fill=dot_c)
    rendered = pill.resize((w, h), Image.Resampling.LANCZOS)

    ty = (h - 7 * scale) // 2
    draw_mc_text(rendered, pad_x + dot_d + gap, ty, txt, txt_c, scale=scale,
                 shadow=(10, 12, 18, 255), shadow_offset=(0, 1))
    canvas.alpha_composite(rendered, (right_x - w, y))


def build_badge_sprite(label: str, style: str, canvas_w: int, canvas_h: int = 18) -> Image.Image:
    """Right-aligned standalone rounded status badge sprite for dynamic Java + Bedrock overlays."""
    sprite = Image.new("RGBA", (canvas_w, canvas_h), (0, 0, 0, 0))
    draw_status_badge(sprite, canvas_w, 0, label, style, scale=1)
    return sprite


def build_hero_banner(
    key: str,
    w: int = 808,
    h: int = 232,
    r: int = 16,
    scrim_left: bool = True,
    eyebrow: str | None = None,
    title: str | None = None,
    desc: str | None = None,
    status_label: str | None = None,
    status_style: str = "live",
) -> Image.Image:
    raw = Image.open(RAW_DIR / f"{key}.png").convert("RGBA")
    focus_map = {
        "survival": (0.62, 0.48),
        "skyblock": (0.58, 0.44),
        "kitpvp": (0.58, 0.48),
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

    # Bake exact pixel small-caps hero typography so Java, Bedrock & Preview match 100%!
    if eyebrow:
        eye_col = (196, 178, 240, 255) if key == "skyblock" else (224, 198, 134, 255)
        draw_mc_text(out, 34, 26, eyebrow, eye_col,
                     scale=2, shadow=(16, 18, 26, 255), shadow_offset=(0, 1))
    if title:
        t_up = title.upper()
        # Keep hero title crisp and clear of the right-side focal art across long names
        t_scale = 5
        for cand in (5, 4, 3):
            if measure_mc_text(t_up, cand) <= 372:
                t_scale = cand
                break
        t_col = (224, 212, 255, 255) if key == "skyblock" else PALETTE["gold_hi"]
        t_sh = (58, 42, 92, 255) if key == "skyblock" else PALETTE["gold_sh"]
        t_y = 52 if t_scale >= 4 else 56
        draw_mc_text(out, 34, t_y, t_up, t_col,
                     scale=t_scale, shadow=t_sh, shadow_offset=(0, 1))
        desc_y = max(100, t_y + t_scale * 7 + 16)
    else:
        desc_y = 102
    if desc:
        dy = desc_y
        for dl in desc.split("\n")[:2]:
            draw_mc_text(out, 34, dy, dl.strip(), (224, 232, 244, 255),
                         scale=2, shadow=(14, 16, 24, 255), shadow_offset=(0, 1))
            dy += 20
    if status_label:
        draw_status_badge(out, w - 24, 22, status_label, status_style, scale=1)
    return out


def build_wide_card(
    key: str,
    state: str,
    title: str = "",
    eyebrow: str = "",
    status_label: str | None = None,
    status_style: str = "live",
) -> Image.Image:
    """Generous 3-up landscape carousel card (260x128 @ 2x -> 130x64 logical px) with baked text."""
    w, h, r = 260, 128, 12
    raw = Image.open(RAW_DIR / f"{key}.png").convert("RGBA")
    # Shift small-card crop right past the hero's dark left scrim so art fills the card cleanly
    focus_map = {
        "survival": (0.98, 0.50),
        "skyblock": (0.98, 0.44),
        "kitpvp": (0.98, 0.48),
    }
    fx, fy = focus_map[key]
    art = cover_crop(raw, w, h, focus_x=fx, focus_y=fy)
    is_secret = (key == "skyblock")

    if state == "default":
        art = ImageEnhance.Brightness(art).enhance(0.58 if is_secret else 0.72)
        art = ImageEnhance.Color(art).enhance(0.84 if is_secret else 0.90)
        border_col = (56, 48, 82, 255) if is_secret else (44, 53, 72, 255)
        border_w = 2
    elif state == "hover":
        art = ImageEnhance.Brightness(art).enhance(0.82 if is_secret else 0.96)
        border_col = (166, 148, 224, 255) if is_secret else (158, 170, 194, 255)
        border_w = 2
    else:  # active
        art = ImageEnhance.Brightness(art).enhance(0.92 if is_secret else 1.10)
        art = ImageEnhance.Color(art).enhance(1.06 if is_secret else 1.12)
        border_col = (167, 139, 250, 255) if is_secret else PALETTE["gold"]
        border_w = 4

    # Smooth bottom scrim so crisp small-caps card label pops cleanly
    scrim = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ps = scrim.load()
    for y in range(h):
        if y < int(h * 0.36):
            a = 0
        else:
            p = max(0.0, (y - h * 0.36) / (h * 0.64))
            a = int(round(234 * (p ** 1.35)))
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

    # Unified 2-line card stack (eyebrow y=80, bold title y=94) so all 3 cards share one clean grid
    t_up = title.upper() if title else ""
    sub_lbl = eyebrow.upper() if eyebrow else ""
    t_col = ((224, 212, 255, 255) if is_secret else PALETTE["gold_hi"]) if state == "active" else PALETTE["text"]
    t_sh = ((58, 42, 92, 255) if is_secret else PALETTE["gold_sh"]) if state == "active" else PALETTE["text_sh"]
    sub_col = (182, 166, 224, 255) if is_secret else PALETTE["muted"]
    if sub_lbl:
        draw_mc_text(out, 18, 80, sub_lbl, sub_col, scale=1, shadow=PALETTE["text_sh"], shadow_offset=(0, 1))
    if t_up:
        if measure_mc_text(t_up, 2, tracking=1) <= 224:
            draw_mc_text(out, 18, 94, t_up, t_col, scale=2, shadow=t_sh, shadow_offset=(0, 1), tracking=1)
        elif measure_mc_text(t_up, 2, tracking=0) <= 224:
            tw = measure_mc_text(t_up, 2, tracking=0)
            draw_mc_text(out, 18 if tw <= 222 else (w - tw) // 2, 94,
                         t_up, t_col, scale=2, shadow=t_sh, shadow_offset=(0, 1), tracking=0)
        else:
            draw_mc_text(out, 18, 98, t_up, t_col, scale=1, shadow=t_sh, shadow_offset=(0, 1))
    if status_label:
        draw_status_badge(out, w - 14, 14, status_label, status_style, scale=1)
    return out


def build_cta_soon(state: str, label: str = "COMING SOON") -> Image.Image:
    """Muted slate-violet rounded pill CTA button for unreleased/soon realms (224x48 @ 2x)."""
    w, h, r, ss = 224, 48, 10, 4
    if state == "default":
        top_c, bot_c, rim_c = (54, 44, 78, 255), (36, 29, 54, 255), (140, 114, 214, 255)
        txt_c = (232, 222, 255, 255)
    elif state == "hover":
        top_c, bot_c, rim_c = (68, 56, 98, 255), (46, 38, 68, 255), (186, 162, 255, 255)
        txt_c = (246, 240, 255, 255)
    else:
        top_c, bot_c, rim_c = (34, 28, 48, 255), (26, 22, 38, 255), (112, 90, 174, 255)
        txt_c = (196, 182, 232, 255)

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
                             radius=(r - 1) * ss, outline=(218, 200, 255, 58), width=2 * ss)
    ld.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1],
                         radius=r * ss, outline=rim_c, width=2 * ss)
    img.alpha_composite(lip.resize((w, h), Image.Resampling.LANCZOS))

    lbl = label.upper()
    py = 17 + (1 if state == "pressed" else 0)
    sc = 2 if measure_mc_text(lbl, 2) <= 198 else 1
    if sc == 1:
        py = 20 + (1 if state == "pressed" else 0)
    draw_mc_text(img, w // 2 - measure_mc_text(lbl, sc) // 2, py, lbl, txt_c,
                 scale=sc, shadow=(16, 12, 28, 255), shadow_offset=(0, 1))
    return img


def build_cta_gold(state: str, label: str = "") -> Image.Image:
    """Sleek rounded amber-gold pill CTA button (224x48 @ 2x) with optional baked pixel label."""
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

    if label:
        lbl = label.upper()
        py = 17 + (1 if state == "pressed" else 0)
        draw_mc_text(img, w // 2 - measure_mc_text(lbl, 2) // 2, py, lbl, PALETTE["dark_ink"], scale=2)
    return img


def build_nav_chip(w: int, h: int, r: int, state: str, close_style: bool = False, label: str = "") -> Image.Image:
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
    img = hi.resize((w, h), Image.Resampling.LANCZOS)

    if label:
        lbl = label.upper()
        if close_style:
            col = (255, 224, 228, 255) if state == "hover" else ((214, 96, 96, 255) if state == "pressed" else PALETTE["muted"])
            sh = None
        else:
            col = PALETTE["gold_hi"] if state == "hover" else (PALETTE["gold"] if state == "pressed" else PALETTE["text"])
            sh = None if state == "pressed" else PALETTE["text_sh"]
        py = 12 + (1 if state == "pressed" else 0)
        draw_mc_text(img, w // 2 - measure_mc_text(lbl, 2) // 2, py,
                     lbl, col, scale=2, shadow=sh, shadow_offset=(0, 1))
    return img


def build_hint_strip(text: str, w: int = 808, h: int = 24) -> Image.Image:
    """Crisp centered bottom control-hint strip (404x12 logical px @ 2x)."""
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    draw_mc_text(img, w // 2 - measure_mc_text(text, 1) // 2, 7, text, PALETTE["subtle"], scale=1)
    return img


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


def build_welcome_hero(w: int = 808, h: int = 296, r: int = 18) -> Image.Image:
    """Sunlit floating Celestia citadel Welcome banner (404x148 logical @ 2x)."""
    raw = Image.open(RAW_DIR / "welcome.png").convert("RGBA")
    bg = cover_crop(raw, w, h, focus_x=0.60, focus_y=0.45)
    bg = ImageEnhance.Contrast(bg).enhance(1.06)
    bg = ImageEnhance.Color(bg).enhance(1.08)

    scrim = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ps = scrim.load()
    for x in range(w):
        t = x / float(w)
        if t < 0.34:
            a = 236
        elif t < 0.66:
            p = (t - 0.34) / 0.32
            a = int(round(236 * ((1.0 - p) ** 1.8)))
        else:
            a = 0
        for y in range(h):
            by = max(0.0, (y - h * 0.76) / (h * 0.24))
            ba = int(round(90 * (by ** 1.5)))
            ps[x, y] = (10, 14, 22, min(244, max(a, ba)))
    bg.alpha_composite(scrim)

    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    out.paste(bg, (0, 0), rounded_mask(w, h, r))
    ss = 4
    rh = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    ImageDraw.Draw(rh).rounded_rectangle(
        [1, 1, w * ss - 2, h * ss - 2], radius=r * ss,
        outline=(255, 255, 255, 42), width=2 * ss)
    out.alpha_composite(rh.resize((w, h), Image.Resampling.LANCZOS))

    draw_mc_text(out, 40, 42, "CELESTIA NATION HUB", (224, 198, 134, 255),
                 scale=2, shadow=(16, 18, 26, 255), shadow_offset=(0, 1))
    draw_mc_text(out, 40, 72, "WELCOME", PALETTE["gold_hi"],
                 scale=5, shadow=PALETTE["gold_sh"], shadow_offset=(0, 1))
    draw_mc_text(out, 40, 130, "YOUR NEXT ADVENTURE STARTS HERE.", (236, 240, 248, 255),
                 scale=2, shadow=(14, 16, 24, 255), shadow_offset=(0, 1))
    draw_mc_text(out, 40, 152, "PICK A REALM OR EXPLORE THE HUB.", (196, 206, 222, 255),
                 scale=2, shadow=(14, 16, 24, 255), shadow_offset=(0, 1))
    return out


def build_welcome_explore_btn(state: str, label: str = "EXPLORE HUB") -> Image.Image:
    """Sleek dark rounded secondary button (196x48 @ 2x -> 98x24 logical px)."""
    img = build_nav_chip(196, 48, 10, state, False, "")
    lbl = label.upper()
    if state == "hover":
        col, sh = PALETTE["gold_hi"], PALETTE["text_sh"]
    elif state == "pressed":
        col, sh = PALETTE["gold"], None
    else:
        col, sh = PALETTE["text"], PALETTE["text_sh"]
    py = 17 + (1 if state == "pressed" else 0)
    draw_mc_text(img, 196 // 2 - measure_mc_text(lbl, 2) // 2, py, lbl, col, scale=2, shadow=sh, shadow_offset=(0, 1))
    return img


def build_welcome_chip(sub: str, name: str, accent: RGBA, state: str = "default") -> Image.Image:
    """Compact realm highlight pill for Welcome screen (260x60 @ 2x -> 130x30 logical px)."""
    w, h, r, ss = 260, 60, 10, 4
    bg = (24, 31, 46, 255) if state == "hover" else ((14, 18, 28, 255) if state == "pressed" else (18, 23, 34, 255))
    rim = accent if state == "hover" else (40, 50, 70, 255)
    hi = Image.new("RGBA", (w * ss, h * ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(hi)
    d.rounded_rectangle([0, 0, w * ss - 1, h * ss - 1], radius=r * ss, fill=rim)
    d.rounded_rectangle([2 * ss, 2 * ss, w * ss - 1 - 2 * ss, h * ss - 1 - 2 * ss],
                        radius=(r - 2) * ss, fill=bg)
    d.rounded_rectangle([14 * ss, 16 * ss, 19 * ss, 44 * ss], radius=2 * ss, fill=accent)
    img = hi.resize((w, h), Image.Resampling.LANCZOS)
    draw_mc_text(img, 30, 15, sub.upper(), (158, 170, 192, 255), scale=1)
    n_up = name.upper()
    tr = 1 if measure_mc_text(n_up, 2, tracking=1) <= 214 else 0
    draw_mc_text(img, 30, 31, n_up, PALETTE["gold_hi"] if state == "hover" else PALETTE["text"],
                 scale=2, shadow=PALETTE["text_sh"], shadow_offset=(0, 1), tracking=tr)
    return img


def build_all_sprites(cfg: dict | None = None) -> Dict[str, Image.Image]:
    if cfg is not None:
        title_text = str(cfg["ui"].get("title", "CELESTIA")).upper()
        java_cta = str(cfg["ui"].get("play-button-label", "PLAY")).upper()
        bedrock_cta = str(cfg["ui"].get("bedrock-play-label", "PLAY")).upper()
        link_map = {str(it["id"]).lower(): str(it["label"]) for it in cfg["tabs"]["links"]["items"]}
        wardrobe_lbl = str(cfg["tabs"]["info"]["label"])
        parkour_lbl = str(cfg["tabs"]["parkour"]["label"])
        store_lbl = link_map.get("store", "Store")
        discord_lbl = link_map.get("discord", "Discord")
        mode_meta: Dict[str, Dict[str, str]] = {}
        for g in cfg["games"][:3]:
            gid = str(g["id"])
            act_type = str(g.get("action", {}).get("type", "none")).strip().lower()
            is_live = act_type == "connect" and bool(str(g.get("action", {}).get("target-server", "")).strip())
            if is_live:
                hero_st, card_st, st_style = "ONLINE", "LIVE", "live"
            elif gid == "skyblock":
                hero_st, card_st, st_style = "COMING SOON", "SOON", "soon_violet"
            else:
                hero_st, card_st, st_style = "COMING SOON", "SOON", "soon_amber"
            mode_meta[gid] = {
                "title": str(g["name"]),
                "eyebrow": str(g.get("features") or "REALM"),
                "desc": str(g["description"]),
                "hero_status": hero_st,
                "card_status": card_st,
                "status_style": st_style,
                "is_live": is_live,
            }
    else:
        title_text = "CELESTIA"
        java_cta = "PLAY"
        bedrock_cta = "PLAY"
        wardrobe_lbl, parkour_lbl, store_lbl, discord_lbl = "Wardrobe", "Parkour", "Store", "Discord"
        mode_meta = {
            "survival": {"title": "SURVIVAL", "eyebrow": "REALM", "desc": "", "hero_status": "ONLINE", "card_status": "LIVE", "status_style": "live", "is_live": True},
            "skyblock": {"title": "UNKNOWN", "eyebrow": "COMING SOON", "desc": "", "hero_status": "COMING SOON", "card_status": "SOON", "status_style": "soon_violet", "is_live": False},
            "kitpvp":   {"title": "ANARCHY", "eyebrow": "ANARCHY PVP", "desc": "", "hero_status": "COMING SOON", "card_status": "SOON", "status_style": "soon_amber", "is_live": False},
        }

    out: Dict[str, Image.Image] = {
        "panel_showcase": build_panel_showcase(880, 496, radius=22),
        "panel_showcase_java": build_panel_showcase(928, 544, radius=24),
        "wordmark_celestia": build_wordmark(title_text),
        # Blank gold pill for variable sub-screen buttons (BACK / OPEN)
        "btn_cta_gold": build_cta_gold("default"),
        "btn_cta_gold_hover": build_cta_gold("hover"),
        "btn_cta_gold_pressed": build_cta_gold("pressed"),
        # Baked pixel-font Hero Stage CTAs (exact match to preview!)
        "btn_cta_java": build_cta_gold("default", java_cta),
        "btn_cta_java_hover": build_cta_gold("hover", java_cta),
        "btn_cta_java_pressed": build_cta_gold("pressed", java_cta),
        "btn_cta_bedrock": build_cta_gold("default", bedrock_cta),
        "btn_cta_bedrock_hover": build_cta_gold("hover", bedrock_cta),
        "btn_cta_bedrock_pressed": build_cta_gold("pressed", bedrock_cta),
        "btn_cta_soon": build_cta_soon("default", "COMING SOON"),
        "btn_cta_soon_hover": build_cta_soon("hover", "COMING SOON"),
        "btn_cta_soon_pressed": build_cta_soon("pressed", "COMING SOON"),
        # Baked pixel-font header pills + close chip
        "btn_nav_pill": build_nav_chip(136, 38, 8, "default", False, wardrobe_lbl),
        "btn_nav_pill_hover": build_nav_chip(136, 38, 8, "hover", False, wardrobe_lbl),
        "btn_nav_pill_pressed": build_nav_chip(136, 38, 8, "pressed", False, wardrobe_lbl),
        "btn_nav_md": build_nav_chip(120, 38, 8, "default", False, parkour_lbl),
        "btn_nav_md_hover": build_nav_chip(120, 38, 8, "hover", False, parkour_lbl),
        "btn_nav_md_pressed": build_nav_chip(120, 38, 8, "pressed", False, parkour_lbl),
        "btn_nav_xs": build_nav_chip(92, 38, 8, "default", False, store_lbl),
        "btn_nav_xs_hover": build_nav_chip(92, 38, 8, "hover", False, store_lbl),
        "btn_nav_xs_pressed": build_nav_chip(92, 38, 8, "pressed", False, store_lbl),
        "btn_nav_sm": build_nav_chip(116, 38, 8, "default", False, discord_lbl),
        "btn_nav_sm_hover": build_nav_chip(116, 38, 8, "hover", False, discord_lbl),
        "btn_nav_sm_pressed": build_nav_chip(116, 38, 8, "pressed", False, discord_lbl),
        "btn_close_x": build_nav_chip(38, 38, 8, "default", True, "×"),
        "btn_close_x_hover": build_nav_chip(38, 38, 8, "hover", True, "×"),
        "btn_close_x_pressed": build_nav_chip(38, 38, 8, "pressed", True, "×"),
        # Baked pixel-font bottom hint strips (404x12 logical @ 2x)
        "hint_java": build_hint_strip("CLICK CARD TO PREVIEW  ·  PLAY TO ENTER  ·  ESC CLOSE"),
        "hint_bedrock": build_hint_strip("TAP CARD TO PREVIEW  ·  TAP AGAIN OR PLAY TO ENTER"),
        # Dedicated Welcome Join screen sprites
        "welcome_hero": build_welcome_hero(808, 296, 18),
        "btn_welcome_cta": build_cta_gold("default", "CHOOSE REALM"),
        "btn_welcome_cta_hover": build_cta_gold("hover", "CHOOSE REALM"),
        "btn_welcome_cta_pressed": build_cta_gold("pressed", "CHOOSE REALM"),
        "btn_welcome_explore": build_welcome_explore_btn("default", "EXPLORE HUB"),
        "btn_welcome_explore_hover": build_welcome_explore_btn("hover", "EXPLORE HUB"),
        "btn_welcome_explore_pressed": build_welcome_explore_btn("pressed", "EXPLORE HUB"),
        "hint_welcome": build_hint_strip("CHOOSE REALM OPENS SELECTOR  ·  EXPLORE HUB OR ESC TO DISMISS"),
        "pack_crest": build_pack_crest(),
    }
    chip_accents = ((245, 197, 66, 255), (167, 139, 250, 255), (245, 158, 66, 255))
    for i, key in enumerate(MODE_IDS):
        meta = mode_meta[key]
        out[f"chip_welcome_{i}"] = build_welcome_chip(meta["eyebrow"], meta["title"], chip_accents[i], "default")
        out[f"chip_welcome_{i}_hover"] = build_welcome_chip(meta["eyebrow"], meta["title"], chip_accents[i], "hover")
        out[f"chip_welcome_{i}_pressed"] = build_welcome_chip(meta["eyebrow"], meta["title"], chip_accents[i], "pressed")
    for key in MODE_IDS:
        meta = mode_meta[key]
        # Dynamic badge sprites are overlaid at runtime (Java canvas U+E8A0/E8B0, Bedrock #visible)
        out[f"hero_{key}"] = build_hero_banner(
            key, w=808, h=232, r=16, scrim_left=True,
            eyebrow=meta["eyebrow"], title=meta["title"], desc=meta["desc"],
            status_label=None, status_style=meta["status_style"],
        )
        out[f"card_{key}"] = build_wide_card(
            key, "default", meta["title"], meta["eyebrow"],
            status_label=None, status_style=meta["status_style"],
        )
        out[f"card_{key}_hover"] = build_wide_card(
            key, "hover", meta["title"], meta["eyebrow"],
            status_label=None, status_style=meta["status_style"],
        )
        out[f"card_{key}_active"] = build_wide_card(
            key, "active", meta["title"], meta["eyebrow"],
            status_label=None, status_style=meta["status_style"],
        )
    for b_key, hero_lbl, card_lbl, st_key, _tag in BADGE_SPECS:
        out[f"badge_hero_{b_key}"] = build_badge_sprite(hero_lbl, st_key, 112, 18)
        out[f"badge_card_{b_key}"] = build_badge_sprite(card_lbl, st_key, 68, 18)
    for key in SUB_IDS:
        out[f"sub_{key}"] = build_hero_banner(key, w=808, h=116, r=14, scrim_left=True)
    return out


if __name__ == "__main__":
    sp = build_all_sprites()
    for name, im in sp.items():
        print(f"{name:<28} {im.width:>4}x{im.height:<4}")
