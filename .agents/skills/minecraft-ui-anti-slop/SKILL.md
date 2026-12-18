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
- **Tema aktif dikonfirmasi pemilik (`Minecraft Ore UI Dark`, v3.0.0+):** Tema `Obsidian Multi` (v1.3–v1.5) dan `Warm Charcoal & Brass` (v2.0.x, ditolak karena terasa seperti kotak SaaS datar/"AI slop" dengan grid 3×2 + 5 tombol `BUKA` + banner gunung prosedural berulang + font tipis) digantikan oleh **Minecraft Ore UI Dark** (`tools/celestia_ore_ui.py`), bergaya resmi Mojang / The Hive: bingkai bevel 3D batu gelap (`#0F0F10` ink, `#2B2C2E` canvas, `#313233` header/footer, `#3B3D40` tile dengan *top highlight* & *bottom lip* 3px, `#202123` *recessed well*), **satu** tombol CTA utama emerald Mojang `#3C8527` per layar (tanpa bar `BUKA` berulang atau banner gunung prosedural), tata letak **asymmetric hub** (`1` kartu hero kiri + `2×4` tile horizontal kanan) untuk `/cmenu` & `/cearthrtp`, grid 2 kolom lebar `256×48` untuk layar kartu lain, serta **font native `minecraft:default` (Mojangles)** di Java & Bedrock. Pada Java `canvas.json`, `28` ikon `guis/icons/*.png`, `logo.png`, `earthrtp.png`, `earthminingnetherend.png`, dan mikro-ikon direferensikan langsung via path `"minecraft:..."` (**tanpa pernah menyalin PNG berbayar Nautical v12 ke repo publik!**), dipadukan dengan `10` ikon orisinal `16×16` bergaris tepi `#000000` (`ic16_{user,gear,crown,nether,cont_na..au}`). Masking *backdrop* `#0F0F10` baris-0 (`width + 18`, `ascent: 11`) dipertahankan untuk menyembunyikan outline putih `FocusableTextWidget`. **DILARANG keras menyalin aset, kode, tekstur, atau branding pack/plugin komersial secara verbatim.**
