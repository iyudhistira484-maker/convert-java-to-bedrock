---
name: minecraft-ui-anti-slop
description: Design and validate crisp, anti-AI-slop Minecraft crossplay GUI assets (vanilla icons, strict 9-slice pixel art, CelestiaEarth collision guardrails, and honest preview mockups).
---

# Skill: Minecraft UI (Pixel-Crisp & Anti-AI-Slop)

## 1. Real Vanilla Icons First
- **Do NOT** redraw standard Minecraft item icons with Python/PIL or AI image generation.
- **Java:** use vanilla `ItemStack` (`Material.*`) or `assets/minecraft/textures/item/*`.
- **Bedrock:** reference built-in client textures via `FormImage.Type.PATH` (`textures/items/*`, `textures/blocks/*`, `textures/ui/*`) without copying Mojang PNGs into the `.mcpack`. Verify exact filenames against `Mojang/bedrock-samples`.
- Only draw custom pixel-art sprites for **non-vanilla elements**: 9-slice panels, buttons, header ribbons, 1px dividers, and a small server crest/badge.
- **Native Minecraft font only (in-game):** keep **Java** text on vanilla `minecraft:default` (do **not** bundle `.ttf` text fonts or override `default.json` text providers; any `assets/celestiaearth/font/ui.json` is strictly for bitmap sprite/icon glyphs, never letters/text) and keep **Bedrock** text on the built-in *Mojangles* font (do **not** set a custom `font_type` or overwrite vanilla `.ttf` files).

## 2. Strict Pixel Art Rules (Custom Sprites)
- Integer grid only (`16x16` icons/badges; `18x18`, `20x20`, or `24x24` base for 9-slice panels/buttons).
- **No mixels** (never mix different pixel sizes inside one UI/sprite).
- **No** anti-aliasing, Gaussian blur, radial neon glow, or soft drop shadows on sprites.
- Scale exclusively with **`NEAREST` (nearest-neighbor)** using integer multipliers (`2x`, `3x`, `4x`).
- Limit palette to **8–16 hue-shifted colors** (cooler shadows, warmer highlights).
- Panels & buttons require **1–2px pixel chamfer corners**, crisp **1px dark outer outline**, and **1px inner bevel** (lighter top/left, darker bottom/right).
- Always ship **9-slice metadata**:
  - Bedrock: sidecar `textures/ui/<name>.json` with `nineslice_size` and `base_size`.
  - Java (1.20.2+ / 1.21.x): `<sprite>.png.mcmeta` with `gui.scaling.type = "nine_slice"`.

## 3. Anti-AI-Slop Prohibitions
- **No** web/SaaS dashboard aesthetics: large rounded corners (`border-radius: 16–20px`), neon cyan/purple gradients, glassmorphism, blurred floating card shadows, or excessive pill badges.
- **No** monotonous grids of identical stat boxes; establish clear hierarchy (1 focal identity header/avatar, 2–3 compact info groups, clear primary vs secondary action buttons).
- **No** fake UI elements in preview mockups that the target engine cannot render. Explicitly mark optional resource-pack enhancements (and warn when overriding `widget/button.png` because it affects vanilla Pause/Options buttons too).
- For preview mockups (`PNG`): prefer a Minecraft-like pixel font for the **PNG image only** (never copy copyrighted Mojang font files into the resource pack), label it clearly as an **illustrative mockup** (not a live client screenshot), and visually inspect it for clipping, overlaps, low contrast, or missing glyphs.

## 4. `CelestiaEarth` Collision Guardrails
Never overwrite existing files from `CelestiaEarth-Java-Nautical-v12-CoOwner.zip` or `PremiumSetup-Bedrock-Nautical-v12-CoOwner.mcpack`:
- **Java:** `assets/minecraft/font/default.json` (use a separate font `assets/celestiaearth/font/ui.json`, or if forced into `default.json` only use free `U+E800..U+F1FF`), `items/player_head.json` (`CMD >= 1` scales `3.4x` — keep Dialog `PLAYER_HEAD` without CMD), `items/paper.json` (CMD `2001..110007`), `textures/gui/sprites/boss_bar/white_{background,progress}.png`, `textures/gui/sprites/container/slot_highlight_{back,front}.png`.
- **Bedrock:** `ui/{hud_screen,scoreboards,chest_screen,data_driven_container_screen}.json`, `font/glyph_{E1..E7,F2,F4..F8}.png`. Only add `ui/server_form.json` (and use `glyph_E8..F1` if glyphs are ever needed).
- **Reuse existing assets:** logo `U+E700`/`U+E701` (`240x74`), HUD icons `U+E711`–`U+E714`, 41 rank/level prefixes (`member`, `knight`, `paladin`, `lord`, `duke`, `king`, staff, `one`–`twentyfour`), 51 `textures/guis/icons/*`, 151 `nationtags`, 101 `tags`.
- **Tema aktif dikonfirmasi pemilik (`Warm Charcoal & Brass`, v2.0.0+):** Tema `Obsidian Multi` v1.3–v1.5 ditolak pemilik karena terlalu "AI slop" (border neon multi-warna) dan terlalu sempit. CelestiaUI `v2.0.0+` memakai **Warm Charcoal & Brass** yang tenang, lapang (`576px` lebar Java canvas di-tile `<=256×256`, Bedrock `max_size` `[540, 316]`): dasar charcoal-obsidian hangat `#11100E`, header `#151311`, kartu `#181613`, border seragam tipis `#2E2923`, teks ivory `#F3EFE8`, muted `#9A9184`, dan **satu** aksen brass/emas lembut `#B8863B`/`#DDA654` (hanya untuk tab aktif, kartu unggulan, & CTA utama — tanpa border neon pelangi!). Banner pixel-art desaturasi menyatu ke `#181613` (`tools/celestia_warm_banners.py`), plus font bitmap proporsional terisolasi `celestiaearth:text{,_bold}` (`tools/celestia_pixel_font.py`, terpisah dari `minecraft:default`). **DILARANG keras menyalin aset, kode, tekstur, atau branding plugin komersial (termasuk LocoUI) secara verbatim.**
