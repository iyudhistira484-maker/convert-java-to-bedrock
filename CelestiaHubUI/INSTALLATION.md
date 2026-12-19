# CelestiaHubUI — Installation & Configuration Guide

> **No server configs were modified automatically.** Every network-specific value (proxy server names, pack hosting URL, social links, Geyser/Floodgate deployment) is marked `<OWNER_SUPPLIED_...>` for you to fill in.

## 1. Current Hub Plugin Snapshot (from your `pl` output)

- **Present on Hub:** `CommandWhitelist`, `DeluxeHub`, `FancyHolograms`, `FancyNpcs`, `LuckPerms`, `PlaceholderAPI`, `Vault`, `ViaBackwards`, `ViaVersion`, `VoidGen`, etc.
- **Notable observations:**
  - `Floodgate` / `Geyser-Spigot` were **not** listed on the Hub backend. If Geyser/Floodgate runs on **Velocity**, install `floodgate-spigot.jar` on the Hub backend (with the proxy's shared `key.pem` and `send-floodgate-data: true` on Velocity) so `CelestiaHubUI` can detect Bedrock players and send `SimpleForm` menus.
  - `CommandWhitelist` is installed: `CelestiaHubUI` Java buttons use **`ItemDisplay` + `Interaction` entity clicks**, NOT `/paper callback`, so clicks work without whitelisting Paper callbacks. Remember to whitelist `/chub` (and optional aliases `hubui`, `gameselector`) if players should run them directly.
  - `DeluxeHub` is installed: `command-override.enabled` defaults to `false` so nothing conflicts. You can bind a `DeluxeHub` compass item or a `FancyNpcs` NPC action to execute `/chub` (or `/celestiahub open %player_name% games` from console).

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
3. Test Java 1.21.7–1.21.11 client: `/chub` spawns the floating **v6 Celestia Console Showcase** (`440×248`) straight ahead (zero vanilla Dialog, zero chest GUI). With pack accepted, press **`A`/`D`** to cycle the 5 carousel thumbnails (`Survival`, `Skyblock`, `KitPvP`, `Wardrobe`, `Skills`) and swap the live Hero Stage banner, **`SPACE`** or click the golden **`SPACE to play`** pill / active card to launch, or **`F`** / **`×`** / walk > 4.5 blocks to close. If the pack is declined, flat dark `TextDisplay` cards still render with zero gray vanilla dialogs.
4. Test Java orientation/scale check: verify front-facing text & textures aren't mirrored in your client build (report back if `display.fixed.rotation` or `TextDisplay` offset needs a quick tweak).
5. Test Java < 1.19.4 client (via ViaVersion): `/chub` falls back to clickable chat links.
6. Test Bedrock client (phone/tablet/desktop/controller): `/chub` opens the same `440×248` **Celestia Console Showcase** (tap an inactive thumbnail card `0..4` to update the live Hero Stage banner; tap the active card or `PLAY` hero button `5` to enter); confirm unrelated plugin forms (e.g., `/warp`, Earth UI) remain untouched.

## 8. Rollback

1. Remove `<hub>/plugins/CelestiaHubUI-1.0.0.jar` and `<hub>/plugins/CelestiaHubUI/`.
2. Remove `CelestiaHubUI-Bedrock-RP-v1.0.0.mcpack` from Geyser `packs/` (or remove `textures/ui/celestiahub/` and `celestiahub_*` entries if merged).
3. Restart Hub (and Geyser if changed). No world data, player data, or Earth `CelestiaUI` files are modified.
