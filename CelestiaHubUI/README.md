# CelestiaHubUI

Original crossplay Hub game-selector plugin for **Celestia Nation**, styled after **modern Minecraft Ore-UI** — compact single-column horizontal rows, real vanilla Minecraft block/item icons, zero AI clipart, zero SaaS sidebar/pills, zero inventory/chest GUIs, and **zero vanilla Paper Dialog API buttons on Java Edition**.

## Design & Architecture (v5 — Modern Ore-UI Minimal Stack)

- **Layout (`380×210` logical px):**
  - Clean header: `Celestia Hub` (left), quiet plain `{online} online` count + square `22×22` `×` close button (right), hairline divider.
  - **3 stacked horizontal mode rows** (`348×36`, `6px` gap, `28×28` recessed slot well): **Survival** (`GRASS_BLOCK`, `Claims · Shops`, primary Mojang Realms emerald `#3C8527` **Play**), **Skyblock** (`OAK_SAPLING`, `Co-op islands`, secondary slate **Play**), **KitPvP** (`IRON_SWORD`, `Arena duels`, secondary slate **Play**).
  - **2-up bottom utility strip** (`171×21` each): **Wardrobe** (`LEATHER_CHESTPLATE`) & **Skills** (`ENCHANTED_BOOK`) — owner-configurable commands via `tabs.info.command` / `tabs.links.command` (empty default).
- **Tactile Ore-UI Surfaces:** Subtle 2px-clustered stone micro-grain (`#1E222B`), 1px top specular highlight, 2px hard bottom bevel lip, sharp square `1px` dark outline (`#0E1014`). **2–7 opaque colors per sprite** (strict `<= 16`), zero blur/glow/anti-aliasing, zero mixels, zero Python-drawn scenery.
- **Real Vanilla Icons & Fonts Only:** Zero baked logos or fake banner paintings. Java renders text on `minecraft:default` + real `GRASS_BLOCK`/`OAK_SAPLING`/`IRON_SWORD`/`LEATHER_CHESTPLATE`/`ENCHANTED_BOOK` items; Bedrock uses *Mojangles* + real client textures.
- **Zero Collisions with Earth (`CelestiaUI`):** Isolated namespace `celestiahub:*`, zero `assets/minecraft/` overrides, tag-isolated Bedrock `ui/server_form.json`.

## Crossplay Renderers (No Vanilla Dialog & No Chest GUIs)

| Edition | Renderer Used | Controls & Interaction |
| --- | --- | --- |
| **Java Edition (`1.21.7–1.21.11`, or any `1.19.4+` client)** | Private per-player **`ItemDisplay` + `TextDisplay` + `Interaction`** floating Ore-UI panel (`JavaWorldScreenRenderer`) using custom `assets/celestiahub/items/*.json` flat quad models | **100% custom beveled Ore-UI buttons** (`btn_play_primary`, `btn_play_secondary`, `btn_util`, `btn_close`). Whole row is clickable and highlights row + button on crosshair hover with click sound. Press **`F`**, click **`×`**, or walk > 4.5 blocks to close. If a player declines the resource pack, renders flat colored `TextDisplay` buttons — **never** gray vanilla dialogs. |
| **Bedrock Edition** | Floodgate/Cumulus `SimpleForm` + isolated `.mcpack` JSON UI (`ui/server_form.json`) | Same compact `380×210` stacked Ore-UI layout (`row_0..2` + `Wardrobe`/`Skills` bottom strip + `common.close_button` `×`), mouse/touch/controller safe, *Mojangles* font. |
| **Ultra-legacy Java (`< 1.19.4` / proto `< 762`)** | Clickable chat fallback (via optional ViaVersion reflection) | Plain clickable chat links when Display entities are unavailable. |

> **Preview notice:** `CelestiaHubUI/preview/celestiahub-preview.png` is an **illustrative preview** generated from `config.yml` and the actual PNG sprites (`2×` nearest-neighbor). The 5 miniature item icons in that PNG are schematic thumbnails only — the live game always renders real vanilla Minecraft textures.

## Commands & Permissions

| Command | Aliases | Permission | Description |
| --- | --- | --- | --- |
| `/chub [realms\|games\|wardrobe\|skills\|info\|links\|play <id>\|close]` | `/hubui`, `/gameselector` | `celestiahub.use` (default: `true`) | Open the Ore-UI selector, trigger configured Wardrobe/Skills command, run a realm action directly, or close the floating panel. |
| `/celestiahub reload` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Reload `config.yml`. |
| `/celestiahub status` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Show detected hooks, pack config state, and enabled realms. |
| `/celestiahub packinfo` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Print pack UUID, URL state, and SHA-1 check. |
| `/celestiahub open [player] [tab]` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Open the selector for yourself or an online player. |

## Building & Validation

```bash
python3 CelestiaHubUI/tools/generate_assets.py
python3 CelestiaHubUI/tools/validate_all.py
cd CelestiaHubUI && gradle --no-daemon clean build
```

Output JAR: `CelestiaHubUI/build/libs/CelestiaHubUI-1.0.0.jar` (built via GitHub Actions `.github/workflows/build-celestiahubui.yml`).

## Validation Status & Untested Limits

- **Validated in sandbox:** Python asset generation (`ore_art.py` + `generate_assets.py`), archive CRC, ASCII filenames, strict `<= 16`-color cap across all PNGs (`2–7` colors per Ore-UI sprite), zero anti-aliasing, Java `items/*.json` + `models/item/*.json` + `textures/item/*.png` integrity, Bedrock UUID v4s & `ui/server_form.json` structure, zero `showDialog()` / `io.papermc.paper.dialog` / `createInventory` / `assets/minecraft/` overrides, and SHA-1/SHA-256 checksums.
- **Validated in GitHub Actions CI:** Temurin Java 21 + Gradle 8.12.1 `clean build` against `paper-api:1.21.11-R0.1-SNAPSHOT`.
- **NOT validated live in Minecraft:** In-game orientation/scale/offset of `ItemDisplay` `FIXED` quads and `TextDisplay` line metrics, live crosshair click feel, live Geyser/Floodgate touch/controller layout, and Velocity `BungeeCord` `Connect` routing.
