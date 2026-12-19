# CelestiaHubUI

Original crossplay Hub game-selector plugin for **Celestia Nation**, designed under the **Astral Sea & Warm Oak Cartographer's Atlas** theme — 100% distinct from LocoUI, zero AI-slop aesthetics, zero inventory/chest GUIs, and **zero vanilla Paper Dialog API buttons on Java Edition**.

## Design & Architecture (v4)

- **Visual Theme (*Astral Sea & Warm Oak Atlas*):** Warm Oak timber noticeboard with 4 brass corner rivets & hinge studs, **left vertical oak navigation rail** (**Realms**, **Wardrobe**, **Skills**, **Close**), Deep Astral Sea-Blue chart field with faint meridian dots, aged parchment swallowtail header ribbon, brass online badge plate, and an **asymmetric layout** — wide **Survival** hero row over two compact horizontal tickets (**Skyblock** and **KitPvP**).
- **Strict Pixel Art:** Every custom sprite and realm vignette uses **<= 16 hue-shifted opaque colors**, zero anti-aliasing, zero blur, zero radial neon glow, zero mixels, and zero baked cartoon wordmarks.
- **Native Fonts Only In-Game:** Java text renders on `minecraft:default`, Bedrock text on *Mojangles*.
- **Zero Collisions with Earth (`CelestiaUI`):** Isolated namespace `celestiahub:*`, zero `assets/minecraft/` overrides (no `default.json`, no `widget/button.png`, no `shaders/core/`, no `player_head.json`, no `paper.json`), tag-isolated Bedrock `ui/server_form.json`.

## Crossplay Renderers (No Vanilla Dialog & No Chest GUIs)

| Edition | Renderer Used | Controls & Interaction |
| --- | --- | --- |
| **Java Edition (`1.21.7–1.21.11`, or any `1.19.4+` client)** | Private per-player **`ItemDisplay` + `TextDisplay` + `Interaction`** floating Atlas Board (`JavaWorldScreenRenderer`) using custom `assets/celestiahub/items/*.json` flat quad models | **100% custom beveled RPG pixel buttons** (`btn_tab`, `btn_join_emerald`, `btn_join_astral`, `btn_join_brass`, `btn_close`) with crosshair ray-plane hover texture swap + click sound. Left/right click to activate; press **`F`** (swap offhand), click **Close**, or walk > 4.5 blocks to exit. If a player declines the resource pack, renders flat colored `TextDisplay` buttons — **never** gray vanilla dialogs. |
| **Bedrock Edition** | Floodgate/Cumulus `SimpleForm` + isolated `.mcpack` JSON UI (`ui/server_form.json`) | Exact same asymmetric Atlas layout (left oak rail, Survival hero row, compact Skyblock/KitPvP horizontal tickets), mouse/touch/controller safe, *Mojangles* font. |
| **Ultra-legacy Java (`< 1.19.4` / proto `< 762`)** | Clickable chat fallback (via optional ViaVersion reflection) | Plain clickable chat links when Display entities are unavailable. |

> **Preview notice:** `CelestiaHubUI/preview/celestiahub-preview.png` is an **illustrative representation** built directly from `config.yml` and the actual generated PNG assets (`2×` nearest-neighbor). It is **not** a live Minecraft screenshot.

## Commands & Permissions

| Command | Aliases | Permission | Description |
| --- | --- | --- | --- |
| `/chub [realms\|games\|wardrobe\|skills\|info\|links\|play <id>\|close]` | `/hubui`, `/gameselector` | `celestiahub.use` (default: `true`) | Open the Atlas Board, switch tabs / trigger configured Wardrobe or Skills command, run a realm action directly, or close the floating board. |
| `/celestiahub reload` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Reload `config.yml`. |
| `/celestiahub status` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Show detected hooks, pack config state, and enabled realms. |
| `/celestiahub packinfo` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Print pack UUID, URL state, and SHA-1 check. |
| `/celestiahub open [player] [tab]` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Open the board for yourself or an online player. |

## Building & Validation

```bash
python3 CelestiaHubUI/tools/generate_assets.py
python3 CelestiaHubUI/tools/validate_all.py
cd CelestiaHubUI && gradle --no-daemon clean build
```

Output JAR: `CelestiaHubUI/build/libs/CelestiaHubUI-1.0.0.jar` (built via GitHub Actions `.github/workflows/build-celestiahubui.yml`).

## Validation Status & Untested Limits

- **Validated in sandbox:** Python asset generation (`atlas_art.py` + `generate_assets.py`), archive CRC, ASCII filenames, strict `<= 16`-color cap across **all** sprites & realm scenes, zero anti-aliasing, Java `items/*.json` + `models/item/*.json` + `textures/item/*.png` integrity, Bedrock UUID v4s & `ui/server_form.json` structure, zero `showDialog()` / `io.papermc.paper.dialog` / `createInventory` / `assets/minecraft/` overrides, and SHA-1/SHA-256 checksums.
- **Validated in GitHub Actions CI:** Temurin Java 21 + Gradle 8.12.1 `clean build` against `paper-api:1.21.11-R0.1-SNAPSHOT`.
- **NOT validated live in Minecraft:** In-game orientation/scale/offset of `ItemDisplay` `FIXED` quads and `TextDisplay` line metrics, live crosshair click feel, live Geyser/Floodgate touch/controller layout, and Velocity `BungeeCord` `Connect` routing.
