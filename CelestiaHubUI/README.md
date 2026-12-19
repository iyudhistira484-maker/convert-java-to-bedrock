# CelestiaHubUI

Original crossplay game-selector UI plugin for **Celestia Nation Hub**, completely separate from Earth (`CelestiaUI`).

- **Visual Theme:** Original *Sleek Deepslate* pixel UI (matte dark stone surfaces, subtle 1px hairline bevels, Minecraft emerald primary CTA, active-tab emerald underline) paired with three `128×80` isometric 3D voxel diorama banners (3-plane lighting, ambient occlusion, warm point lights, crisp zero-AA pixel art, zero AI imagery). Visually inspired by LocoUI's clean fullscreen game-selector layout with 100% original code, assets, and branding.
- **No Inventory GUIs:** Zero `Bukkit.createInventory` / chest screens anywhere in the plugin.
- **No LocoUI Dependency:** Inspired conceptually by LocoUI's separation of Hub menu logic, resource pack delivery, and Bedrock form fallback. Contains zero LocoUI code, textures, branding, or proprietary assets.

## Honest Edition Comparison

| Edition | Renderer Used | Visual Fidelity vs. Freeform Fullscreen (LocoUI) |
| --- | --- | --- |
| **Bedrock Edition** | Floodgate/Cumulus `SimpleForm` + isolated `.mcpack` JSON UI (`ui/server_form.json`) | Full custom 3-card layout (**Survival**, **Skyblock**, **KitPvP**), pixel-art banners, top-right tabs (**Games / Info / Links**), **Play** buttons, mouse/touch/controller support, native *Mojangles* font. |
| **Java Edition (1.21.7+)** | Native Paper **Dialog API** (`DialogType.multiAction`) + isolated `celestiahub:ui` bitmap font RP | **Native Minecraft Dialog frame** (not a custom shader-positioned freeform cursor screen like LocoUI). Shows **Choose your game**, crest, three `128×80` isometric voxel banners (aligned above `128px` **Play** buttons), names & descriptions, **Games / Info / Links** tabs, and **Close**. Falls back cleanly to vanilla item icons when RP is declined or `banner-mode: never`. |
| **Java Edition (≤ 1.21.6)** | Clickable chat fallback (detected via optional ViaVersion reflection) | Plain clickable chat links (Paper Dialog API was introduced in 1.21.7 / protocol `772`). |

> **Preview notice:** `CelestiaHubUI/preview/celestiahub-preview.png` is an **illustrative representation** built directly from `config.yml` strings and the actual generated PNG assets. It is **not** a live Minecraft client screenshot.

## Commands & Permissions

| Command | Aliases | Permission | Description |
| --- | --- | --- | --- |
| `/chub [games\|info\|links\|play <id>]` | `/hubui`, `/gameselector` | `celestiahub.use` (default: `true`) | Open the game selector, switch tabs, or run a game card action directly. |
| `/celestiahub reload` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Reload `config.yml`. |
| `/celestiahub status` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Show detected hooks (Floodgate, PlaceholderAPI, DeluxeHub, CommandWhitelist), pack config state, and enabled games. |
| `/celestiahub packinfo` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Print the deterministic pack UUID, URL state, and SHA-1 check. |
| `/celestiahub open [player] [tab]` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Open the menu for yourself or another online player (great for `FancyNpcs` / `DeluxeHub` actions). |

## Repository Layout

- `CelestiaHubUI/` — Gradle Kotlin DSL + Java 21 Paper plugin (`api-version: '1.21.7'`, `compileOnly` `paper-api:1.21.11-R0.1-SNAPSHOT`, optional `floodgate-api:2.2.3-SNAPSHOT`, optional `placeholderapi:2.11.6`).
- `CelestiaHubUI/tools/generate_assets.py` — Deterministic pixel-art, 9-slice, Java RP `.zip`, Bedrock `.mcpack`, merge snippet, `CHECKSUMS.txt`, and illustrative preview generator.
- `CelestiaHubUI/tools/validate_all.py` — Automated YAML, JSON, archive, pixel-art palette, Bedrock UI structure, font, checksum, and Java guardrail validator.
- `CelestiaHubUI/merge-snippets/server_form_merge_snippet.json` — Non-destructive merge reference when another pack already provides `ui/server_form.json`.
- `dist/CelestiaHubUI-Java-RP-v1.0.0.zip` — Java resource pack (isolated namespace `celestiahub`, `pack_format: 64`, `supported_formats: [64, 75]`, `min_format: [64, 0]`, `max_format: [75, 0]`).
- `dist/CelestiaHubUI-Bedrock-RP-v1.0.0.mcpack` — Bedrock resource pack (`format_version: 2`, valid UUID v4 header/module, tag-isolated `ui/server_form.json`).
- `dist/CHECKSUMS.txt` — Size, SHA-1, and SHA-256 checksums for both packs.
- `.github/workflows/build-celestiahubui.yml` — GitHub Actions CI workflow (Python asset generation + validation + Gradle 8.12.1 Java 21 compile + artifact upload).

## Building Locally

```bash
# 1. Regenerate assets, packs, checksums, and preview
python3 CelestiaHubUI/tools/generate_assets.py

# 2. Run static/asset validation
python3 CelestiaHubUI/tools/validate_all.py

# 3. Compile plugin JAR (requires JDK 21 + Gradle 8.12+)
cd CelestiaHubUI
gradle --no-daemon clean build
```

Output JAR: `CelestiaHubUI/build/libs/CelestiaHubUI-1.0.0.jar`.

## Safety & Isolation from Earth (`CelestiaUI`)

- Separate package/namespace (`net.celestianation.celestiahubui`, `celestiahub:ui`).
- Never touches `assets/minecraft/font/default.json`, `player_head.json`, `paper.json`, boss bars, or slot highlights.
- Never touches Bedrock `hud_screen.json`, `scoreboards.json`, `chest_screen.json`, or `data_driven_container_screen.json`.
- Uses Unicode Private Use Area `U+E901..U+E903`, `U+E910`, `U+E920..U+E928` (disjoint from Earth glyph ranges).
- Bedrock `ui/server_form.json` uses non-destructive `modifications` (`insert_back`) gated by invisible title tags (`§c§h§u§b` and `§c§h§u§i`), leaving every other plugin's forms untouched.

## Validation Status & Untested Limits

- **Validated in sandbox:** Python asset generation (`voxel_banners.py` + `generate_assets.py`), archive CRC, ASCII filenames, `<= 16`-color UI sprite cap & `<= 48`-color voxel banner cap, zero anti-aliasing, Java bitmap glyph bounds, Bedrock `manifest.json` UUID v4s, Bedrock `ui/server_form.json` `modifications` & `collection_index` rules, `Mojang/bedrock-samples` texture & template checks (`Black.png`, `common.close_button`), YAML/JSON syntax, Java source guardrails (no inventory GUI, isolated softdeps, no deprecated `setResourcePack`), and SHA-1/SHA-256 checksums.
- **NOT validated in sandbox:** Java compilation (`javac`/`gradle` are absent from the sandbox — run via GitHub Actions workflow `.github/workflows/build-celestiahubui.yml`), live Paper/Velocity server runtime, live Java Dialog bitmap glyph alignment/line-spacing, live Bedrock Geyser/Floodgate touch/controller/mobile layout, and proxy `BungeeCord` `Connect` routing.
