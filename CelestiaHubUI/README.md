# CelestiaHubUI

Original crossplay Hub game-selector plugin for **Celestia Nation**, built as the **v7 Celestia Console Showcase** — sleek matte dark-obsidian rounded glass launcher with crisp Minecraft-style small-caps pixel typography baked into 2× PNGs, top-right menu pill buttons (`WARDROBE`, `PARKOUR`, `STORE`, `DISCORD`, `×`), wide dynamic Hero Stage over 3 generous landscape mode cards (**Survival**, **Skyblock**, **KitPvP**), zero inventory/chest GUIs, and **zero gray vanilla menu/card buttons**.

## Design & Architecture (v7 — 3-Mode Widescreen Showcase)

- **Console Showcase Frame (`440×248` logical px):** Matte dark obsidian-navy rounded window (`#0A0D14`, hairline `#222A3A` rim, subtle warm ambient sheen).
- **Header:** Shaded golden pixel wordmark (**`CELESTIA`**) on the left; sleek dark rounded pill buttons (**`WARDROBE`** → `/uc menu` on **UltraCosmetics**, **`PARKOUR`** → `/ajparkour start` on **ajParkour**, **`STORE`** → clickable Store link, **`DISCORD`** → clickable Discord link) and close chip (**`×`**) in the **top-right corner**.
- **Hero Stage (`404×116`):** Displays the active realm (`SURVIVAL` / `SKYBLOCK` / `KITPVP`) with bespoke pixel-art key art, smooth dark-left scrim, small-caps pixel eyebrow, big golden title, crisp 2-line description, and golden pill CTA (**`PLAY`** on both Java & Bedrock).
- **3-Mode Widescreen Strip (`130×64` each, `7px` gap):** Only the 3 main realms (**`SURVIVAL`**, **`SKYBLOCK`**, **`KITPVP`**) in balanced wide rounded cards. Active card illuminates with a `#F5C542` gold border.
- **Isolated Custom Fonts:** Java RP bundles `celestiahub:canvas` + `celestiahub:space` (`U+E800..E91A`, tiles `<= 256×256`) and `celestiahub:ui` (`80×64` ASCII bitmap font) — zero `assets/minecraft/` overrides and zero overlap with `celestiaearth:*`.

## Crossplay Renderers (Flat 2D On-Screen Overlay)

| Edition | Renderer Used | Controls & Interaction |
| --- | --- | --- |
| **Java Edition (`1.21.7–1.21.11`)** | **Flat 2D on-screen Paper Dialog bitmap-canvas overlay** (`JavaCanvasScreenRenderer` — blurred world background + mouse cursor, **NOT** floating in 3D world space!) using `celestiahub:canvas` + `celestiahub:space` and an opaque `#0A0D14` backdrop mask hiding `FocusableTextWidget`'s faint outline | Click any card to preview on the Hero Stage, click **`PLAY`** (or active card) to enter, click **`WARDROBE`**, **`PARKOUR`**, **`STORE`**, **`DISCORD`**, or **`×`** (all 9 hitboxes carry hover tooltips). Press **`ESC`** or **`Tutup`** to close. |
| **Bedrock Edition** | Floodgate/Cumulus `SimpleForm` + isolated `.mcpack` JSON UI (`ui/server_form.json`) | Exact same `440×248` Showcase layout (`0..2` mode cards, `3` `WARDROBE`, `4` `PARKOUR`, `5` `STORE`, `6` `DISCORD`, `7` active Hero Stage button). Tap an inactive tile to swap the live Hero Stage banner; tap again or tap `PLAY` to enter. |
| **Legacy Java (`< 1.21.7` / proto `< 771`)** | Clickable chat fallback (via optional ViaVersion reflection) | Plain clickable chat links when Paper Dialog API is unavailable. |

> **Preview parity:** `CelestiaHubUI/preview/celestiahub-preview.png` is composed purely from the exact same 2× PNG sprites bundled in both resource packs (`panel_showcase`, `wordmark_celestia`, `hero_*`, `card_*`, `btn_nav_*`, `btn_close_x`, `btn_cta_java`/`btn_cta_bedrock`, `hint_java`/`hint_bedrock`). All typography on the main showcase screen is baked directly into those sprites so Java, Bedrock, and Preview share identical pixels (`PLAY` CTA on both editions!).

## Commands & Permissions

| Command | Aliases | Permission | Description |
| --- | --- | --- | --- |
| `/chub [realms\|games\|wardrobe\|parkour\|store\|discord\|info\|links\|play <id>\|close]` | `/hubui`, `/gameselector` | `celestiahub.use` (default: `true`) | Open the Console Showcase, run Wardrobe/Parkour, print Store/Discord link, run a realm action directly, or close the floating showcase. |
| `/celestiahub reload` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Reload `config.yml`. |
| `/celestiahub status` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Show detected hooks, pack config state, and enabled realms. |
| `/celestiahub packinfo` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Print pack UUID, URL state, and SHA-1 check. |
| `/celestiahub open [player] [tab]` | `/chubadmin` | `celestiahub.admin` (default: `op`) | Open the showcase for yourself or an online player. |

## Building & Validation

```bash
python3 CelestiaHubUI/tools/generate_assets.py
python3 CelestiaHubUI/tools/validate_all.py
cd CelestiaHubUI && gradle --no-daemon clean build
```

Output JAR: `CelestiaHubUI/build/libs/CelestiaHubUI-1.0.0.jar` (built via GitHub Actions `.github/workflows/build-celestiahubui.yml`).

## Validation Status & Untested Limits

- **Validated in sandbox:** `showcase_art.py` + `generate_assets.py`, archive CRC, ASCII filenames, `<= 1024px` texture bounds, Java `items/*.json` + `models/item/*.json` + `textures/item/*.png` integrity, Bedrock UUID v4s & `ui/server_form.json` structure (button indices `0..2` cards, `3` `WARDROBE`, `4` `PARKOUR`, `5` `STORE`, `6` `DISCORD`, `7` Hero Stage CTA), zero `showDialog()` / `io.papermc.paper.dialog` / `createInventory` / `assets/minecraft/` overrides, and SHA-1/SHA-256 checksums.
- **Validated in GitHub Actions CI:** Temurin Java 21 + Gradle 8.12.1 `clean build` against `paper-api:1.21.11-R0.1-SNAPSHOT` (including `PlayerInputEvent` / `org.bukkit.Input`).
- **NOT validated live in Minecraft:** In-game orientation/scale/offset of `ItemDisplay` `FIXED` quads and `TextDisplay` line metrics, live `A`/`D`/`SPACE` feel via `PlayerInputEvent`, live Geyser/Floodgate touch/controller layout, and Velocity `BungeeCord` `Connect` routing.
