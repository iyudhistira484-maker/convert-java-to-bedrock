# CelestiaHubUI — Installation & Configuration Guide

> **No server configs were modified automatically.** Every network-specific value (proxy server names, pack hosting URL, social links, Geyser/Floodgate deployment) is marked `<OWNER_SUPPLIED_...>` for you to fill in.

## 1. Hub Plugin Integration Matrix (Matched to Your Exact `pl` Output)

Your Hub runs **20 plugins**: Paper (`FancyHolograms`, `FancyNpcs`, `MiniMOTD`) and Bukkit (`AdvancedHunt`, `ajParkour`, `CommandWhitelist`, `CyberLevels`, `CyberLevelsAddon`, `DeluxeHub`, `FastAsyncWorldEdit`, `HubPVP`, `LPC`, `LuckPerms`, `NBTAPI`, `PlaceholderAPI`, `UltraCosmetics`, `Vault`, `ViaBackwards`, `ViaVersion`, `VoidGen`).

| Hub Plugin | Integration in `CelestiaHubUI` | Required Owner Action |
| --- | --- | --- |
| **`UltraCosmetics`** | Top-right **`WARDROBE`** pill pre-wired to **`uc menu`** (`tabs.info.command: "uc menu"`) | Grant `ultracosmetics.command.menu` via `LuckPerms` if not already set; allow `uc` in `CommandWhitelist`. |
| **`CyberLevels` + `CyberLevelsAddon`** | Top-right **`LEVELS`** pill pre-wired to **`clv`** (`tabs.links.command: "clv"`) | Allow `clv` / `levels` in `CommandWhitelist`. |
| **`ajParkour`** | Top-right **`PARKOUR`** pill pre-wired to **`ajparkour start`** (`tabs.parkour.command: "ajparkour start"`) | Grant `ajparkour.start` via `LuckPerms`; allow `ajparkour` / `ajpk` in `CommandWhitelist`. Set area name if needed (e.g. `ajparkour start spawn`). |
| **`PlaceholderAPI`** | Header auto-displays **`LVL %clv_player_level%`** left of `WARDROBE` when resolved (auto-hides if missing) | None — detected automatically via `softdepend`. |
| **`CommandWhitelist`** | Clicks on the Java `ItemDisplay` board execute actions directly without `/paper callback` | Add `chub`, `hubui`, `gameselector`, `uc`, `clv`, `levels`, `ajparkour`, `ajpk` to your player group allowlist. |
| **`DeluxeHub`** | `command-override.enabled` stays `false` so nothing conflicts | Bind your selector hotbar compass to `"[PLAYER] chub"` (or leave as-is). |
| **`FancyNpcs` / `FancyHolograms`** | Clean NPC/hologram trigger support | Optional NPC action: `player_command chub`. |
| **`ViaVersion` + `ViaBackwards`** | Clients `< 1.19.4` (proto `< 762`) automatically receive clickable chat fallback | None — handled automatically. |
| **`Floodgate` / `Geyser-Spigot`** | **⚠️ MISSING from your Hub `pl` output** | Install **`floodgate-spigot.jar`** on Hub backend with your Velocity proxy's `key.pem` (`send-floodgate-data: true`) so Bedrock players receive the `SimpleForm` UI! |
| **`ItemsAdder` / `Nexo` / `Oraxen`** | None installed — zero resource-pack namespace conflict | Host `dist/CelestiaHubUI-Java-RP-v1.0.0.zip` (`~1.9 MB`) directly via HTTPS and paste its SHA-1 into `config.yml`. |

*(Optional future buttons: `ajParkour`, `AdvancedHunt`, and `HubPVP` are also on your Hub — if you want a lobby button for any of them in the header or sub-menu, just tell me the exact command you configured.)*

## 2. Obtain the Build Artifacts

Run the GitHub Actions workflow `.github/workflows/build-celestiahubui.yml` (or build locally with JDK 21 + Gradle 8.12+) and download:

1. `CelestiaHubUI-1.0.0.jar`
2. `CelestiaHubUI-Java-RP-v1.0.0.zip`
3. `CelestiaHubUI-Bedrock-RP-v1.0.0.mcpack`
4. `CHECKSUMS.txt`

*(If you regenerate packs after editing colors/tags, always update `resource-pack.sha1` from the new `CHECKSUMS.txt`.)*

## 3. Install the Plugin on Paper Hub

1. Ensure the Hub runs **Paper 1.21.7 – 1.21.11** (Java 21). *(Older ViaVersion clients ≤ 1.21.6 automatically receive a clickable chat fallback.)*
2. Place `CelestiaHubUI-1.0.0.jar` in `<hub>/plugins/`.
3. Restart the Hub once to generate `<hub>/plugins/CelestiaHubUI/config.yml`.
4. Confirm Velocity has `bungee-plugin-message-channel = true` in `velocity.toml` if your `PLAY` buttons use `action.type: CONNECT`.

## 4. Configure `config.yml` (Owner-Supplied Values)

Edit `<hub>/plugins/CelestiaHubUI/config.yml`:

```yaml
resource-pack:
  send-on-join: true
  required: false
  # <OWNER_SUPPLIED_HTTPS_URL> pointing directly to CelestiaHubUI-Java-RP-v1.0.0.zip
  url: ""
  # 40-hex SHA-1 from dist/CHECKSUMS.txt (required when url is set)
  sha1: ""

games:
  - id: survival
    action:
      type: "connect"
      target-server: "<OWNER_SUPPLIED_VELOCITY_SURVIVAL_SERVER_NAME>"
  - id: skyblock
    action:
      type: "connect"
      target-server: "<OWNER_SUPPLIED_VELOCITY_SKYBLOCK_SERVER_NAME>"
  - id: kitpvp
    action:
      type: "connect"
      target-server: "<OWNER_SUPPLIED_VELOCITY_KITPVP_SERVER_NAME>"

tabs:
  info:
    label: "Wardrobe"
    # Optional player command (no leading "/") e.g. from your cosmetics plugin
    command: ""
  links:
    label: "Skills"
    # Optional player command (no leading "/") e.g. from your skills/levels plugin
    command: ""
    items:
      - label: "Discord"
        url: "<OWNER_SUPPLIED_DISCORD_URL>"
      - label: "Store"
        url: "<OWNER_SUPPLIED_STORE_URL>"
      - label: "Website"
        url: "<OWNER_SUPPLIED_WEBSITE_URL>"
```

- Supported `action.type` values: `CONNECT`, `PLAYER_COMMAND`, `CONSOLE_COMMAND`, `MESSAGE`, `NONE`.
- Keep `resource-pack.url` empty if you merge/host packs externally via another pack manager; with `banner-mode: auto`, Java clients without the pack automatically fall back to vanilla item icons (grass block, oak sapling, diamond sword).
- Note: `CelestiaHubUI` uses Adventure `Audience#sendResourcePacks` with `replace(false)` and a dedicated UUID, so it **adds** the Hub pack instead of wiping another server pack. (If you want *one* combined Java pack on Velocity, merge `assets/celestiahub/` into your proxy pack — it does not touch `assets/minecraft/`.)

## 5. Java Resource Pack Hosting

Host `dist/CelestiaHubUI-Java-RP-v1.0.0.zip` at a direct HTTPS download URL (returns raw `.zip` bytes, `Content-Type: application/zip`, no HTML redirect page), paste that URL into `resource-pack.url`, and paste the matching 40-character SHA-1 from `dist/CHECKSUMS.txt` into `resource-pack.sha1`. Then run `/celestiahub reload` and check `/celestiahub packinfo`.

## 6. Bedrock Edition (Geyser + Floodgate) Setup

### Case A — No other pack defines `ui/server_form.json`
1. Copy `dist/CelestiaHubUI-Bedrock-RP-v1.0.0.mcpack` into your Geyser `packs/` folder:
   - Velocity proxy: `<velocity>/plugins/Geyser-Velocity/packs/`
   - Or standalone Paper backend: `<hub>/plugins/Geyser-Spigot/packs/`
2. Ensure Floodgate is installed on **both** the proxy and the Hub backend (with the proxy's `key.pem` copied to `<hub>/plugins/floodgate/key.pem` — never share `key.pem` publicly).
3. Restart Geyser so it serves the `.mcpack` to Bedrock clients.

### Case B — Another pack already defines `ui/server_form.json` (e.g., Earth `CelestiaUI`)
**Do NOT overwrite the existing `ui/server_form.json`!**
1. Copy `textures/ui/celestiahub/` (including `banners/` and all `.json` 9-slice sidecars) from `CelestiaHubUI-Bedrock-RP-v1.0.0.mcpack` into your merged Geyser pack.
2. Open `CelestiaHubUI/merge-snippets/server_form_merge_snippet.json` and merge:
   - Append `main_screen_content_modification_to_append` into your existing `main_screen_content.modifications`.
   - AND-chain `((#title_text - '§c§h§u§b' - '§c§h§u§i') = #title_text)` onto your existing `long_form` visibility binding (never delete the other pack's guard expression!).
   - Copy every `celestiahub_*` root control into `ui/server_form.json`.
   - Ensure `server_form_factory.control_ids.long_form` maps to a router that displays the matching pack's control by `#title_text` tag.
3. Validate JSON syntax before restarting Geyser (`python3 -m json.tool ui/server_form.json > /dev/null`).

## 7. Quick Verification Checklist (After Installing on a Test Server)

1. Run `/celestiahub status` — confirm `Floodgate`, `PlaceholderAPI`, `CommandWhitelist`, `DeluxeHub`, and game count.
2. Run `/celestiahub packinfo` — confirm pack URL + 40-hex SHA-1 state match `dist/CHECKSUMS.txt`.
3. Test Java 1.21.7–1.21.11 client: `/chub` spawns the floating **v7 Celestia Console Showcase** (`440×248`) with crisp `celestiahub:ui` small-caps pixel text, top-right **`WARDROBE`**, **`SKILLS`**, and **`×`** pills, wide Hero Stage, and 3 wide mode cards (**`SURVIVAL`**, **`SKYBLOCK`**, **`KITPVP`**). Press **`A`/`D`** to cycle the 3 modes, **`SPACE`** or click the gold CTA / active card to connect, or **`F`** / **`×`** / walk > 4.5 blocks to close.
4. Test Java orientation/scale check: verify front-facing text & textures aren't mirrored in your client build (report back if `display.fixed.rotation` or `TextDisplay` offset needs a quick tweak).
5. Test Java < 1.19.4 client (via ViaVersion): `/chub` falls back to clickable chat links.
6. Test Bedrock client (phone/tablet/desktop/controller): `/chub` opens the same `440×248` **v7 Showcase** (`0..2` = 3 mode cards, `3` = `WARDROBE`, `4` = `LEVELS`, `5` = `PARKOUR`, `6` = live Hero Stage `PLAY` button); confirm unrelated plugin forms (e.g., `/warp`, Earth UI) remain untouched.

## 8. Rollback

1. Remove `<hub>/plugins/CelestiaHubUI-1.0.0.jar` and `<hub>/plugins/CelestiaHubUI/`.
2. Remove `CelestiaHubUI-Bedrock-RP-v1.0.0.mcpack` from Geyser `packs/` (or remove `textures/ui/celestiahub/` and `celestiahub_*` entries if merged).
3. Restart Hub (and Geyser if changed). No world data, player data, or Earth `CelestiaUI` files are modified.
