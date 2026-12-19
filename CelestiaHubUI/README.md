# CelestiaHubUI

Original crossplay Hub game-selector plugin for **Celestia Nation**, built as the **v7 Celestia Console Showcase** — sleek matte dark-obsidian rounded glass launcher with crisp Minecraft-style small-caps pixel typography (`celestiahub:ui`), top-right menu pill buttons (`WARDROBE`, `PARKOUR`, `STORE`, `DISCORD`, `×`), wide dynamic Hero Stage over 3 generous landscape mode cards (**Survival**, **Skyblock**, **KitPvP**), zero inventory/chest GUIs, and **zero vanilla Paper Dialog API buttons on Java Edition**.

## Design & Architecture (v7 — 3-Mode Widescreen Showcase)

- **Console Showcase Frame (`440×248` logical px):** Matte dark obsidian-navy rounded window (`#0A0D14`, hairline `#222A3A` rim, subtle warm ambient sheen).
- **Header:** Shaded golden pixel wordmark (**`CELESTIA`**) on the left; sleek dark rounded pill buttons (**`WARDROBE`** → `/uc menu` on **UltraCosmetics**, **`PARKOUR`** → `/ajparkour start` on **ajParkour**, **`STORE`** → clickable Store chat link, **`DISCORD`** → clickable Discord chat link) and close chip (**`×`**) in the **top-right corner** (hover highlights border & label in gold `#F5C542`).
- **Hero Stage (`404×116`):** Displays the active realm (`SURVIVAL` / `SKYBLOCK` / `KITPVP`) with bespoke pixel-art key art, smooth dark-left scrim, small-caps pixel eyebrow, big golden title, crisp 2-line description, and golden pill CTA (**`SPACE TO PLAY`** on Java / **`PLAY`** on Bedrock).
- **3-Mode Widescreen Strip (`130×64` each, `7px` gap):** Only the 3 main realms (**`SURVIVAL`**, **`SKYBLOCK`**, **`KITPVP`**) in balanced wide rounded cards. Active card illuminates with a `#F5C542` gold border.
- **Custom Small-Caps Pixel Font (`celestiahub:ui`):** Java RP bundles an isolated `80×64` ASCII bitmap font (`assets/celestiahub/font/ui.json` — zero `assets/minecraft/font/default.json` override, zero PUA collision with `CelestiaEarth`). Bedrock uses native *Mojangles* in matching uppercase small-caps style.

## Crossplay Renderers (No Vanilla Dialog & No Chest GUIs)

| Edition | Renderer Used | Controls & Interaction |
| --- | --- | --- |
| **Java Edition (`1.21.7–1.21.11`, or any `1.19.4+` client)** | Private per-player **`ItemDisplay` + `TextDisplay` + `Interaction`** floating showcase (`JavaWorldScreenRenderer`) using `assets/celestiahub/items/*.json` flat quad models | **`A` / `D`** cycles the 3-card carousel (Paper 1.21+ `PlayerInputEvent`); **`SPACE`** or clicking the golden pill/active card launches it; clicking any inactive card switches the Hero Stage immediately; **`F`**, **`×`**, or walking > 4.5 blocks closes. Resource-pack-declined fallback stays dark rounded `TextDisplay` — **never** gray vanilla dialogs. |
| **Bedrock Edition** | Floodgate/Cumulus `SimpleForm` + isolated `.mcpack` JSON UI (`ui/server_form.json`) | Exact same `440×248` Showcase layout (`0..2` mode cards, `3` `WARDROBE`, `4` `PARKOUR`, `5` `STORE`, `6` `DISCORD`, `7` active Hero Stage button). Tap an inactive tile to swap the live Hero Stage banner; tap again or tap `PLAY` to enter. Touch/controller safe, *Mojangles* font. |
| **Ultra-legacy Java (`< 1.19.4` / proto `< 762`)** | Clickable chat fallback (via optional ViaVersion reflection) | Plain clickable chat links when Display entities are unavailable. |

> **Preview parity:** `CelestiaHubUI/preview/celestiahub-preview.png` is composed purely from the exact same 2× PNG sprites bundled in both resource packs (`panel_showcase`, `wordmark_celestia`, `hero_*`, `card_*`, `btn_nav_*`, `btn_close_x`, `btn_cta_java`/`btn_cta_bedrock`, `hint_java`/`hint_bedrock`). All typography on the main showcase screen is baked directly into those sprites so Java, Bedrock, and Preview share identical pixels (zero `TextDisplay` kerning drift and zero *Mojangles* mismatch on the showcase screen).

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
