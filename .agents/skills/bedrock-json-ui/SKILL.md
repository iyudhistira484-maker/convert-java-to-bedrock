---
name: bedrock-json-ui
description: Create valid, isolated Minecraft Bedrock Edition JSON UI resource packs (.mcpack) for Floodgate SimpleForm, CustomForm, and ModalForm without breaking other server forms or HUDs.
---

# Skill: Bedrock JSON UI (`server_form` & Floodgate)

## 1. Pack Structure & Manifest
- Every archive entry name inside `.mcpack` must be **plain ASCII** (Pterodactyl/Linux safe).
- Include valid root `manifest.json` with:
  - `"format_version": 2`
  - Unique lowercase **UUID v4** for both `header.uuid` and `modules[0].uuid` (never reuse UUIDs or `00000000-...`).
  - `modules[0].type = "resources"`.
  - Valid `version` (e.g. `[1, 0, 0]`) and `min_engine_version` (e.g. `[1, 21, 0]`).
- Place custom UI screens in `ui/server_form.json` and custom 9-slice textures in `textures/ui/<namespace>/`.

## 2. Safe `server_form.json` Isolation
- Use namespace `"server_form"`. Verify base control names against `Mojang/bedrock-samples` (`resource_pack/ui/server_form.json`).
- Use `modifications` with `"operation": "insert_back"` and `"array_name": "controls"` on `main_screen_content` + `server_form_factory` (`long_form`) — avoid wiping the entire vanilla `server_form.json`.
- Gate custom panel visibility on a **unique invisible `#title_text` tag** (e.g. `§b§c§e§p` or `§b§c§e§m`):
  - Custom panel visible: `(not ((#title_text - $tag) = #title_text))`
  - Vanilla `long_form` visible: `((#title_text - $tag) = #title_text)` (AND-chained if multiple tags exist) so all other plugin forms remain untouched.
- Every `replace` operation inside `modifications` **must** explicitly specify `"array_name": "controls"`.

## 3. Bindings & Controls
- **Never invent JSON UI bindings.**
- Every label displaying `#title_text` or `#form_text` **must** declare an explicit `bindings` array with `binding_name` (and `binding_type: "global"` or `view` when transforming `#visible` / `#text`).
- For `SimpleForm` buttons, bind inside the `form_buttons` collection (`#form_button_text`, `#form_button_texture`, `#form_button_texture_file_system`, and `button.form_button_click`).
- Keep layouts responsive across phone, tablet, and desktop using percentage/clamped sizes (`"90%"`, `max_size`, `min_size`) and `scrolling_panel` for overflowing content/buttons.
- Provide `textures/ui/<namespace>/<sprite>.json` sidecars with `nineslice_size` and `base_size` for every stretched panel/button image.
- Keep all labels on the **native Bedrock font** (*Mojangles*): do not set a custom `font_type` and do not bundle or override vanilla `.ttf` font files (do not include `font/smooth_font.ttf`, `font/default8.png`, etc.).

## 4. Floodgate Form Behavior
- `SimpleForm` for menus, profile, welcome, quick hub, rules, vote, changelog.
- `CustomForm` for parameterized inputs (e.g. `/pay` amount, `/msg` text) because Bedrock forms lack Java's `suggestCommand`.
- `ModalForm` (or 2-button `SimpleForm`) for yes/no confirmations (e.g. `/tpa`).
- For external URLs (Discord, Store, Vote, Squaremap), send the clickable/copyable link to chat when the button is clicked (`SimpleForm` cannot open a browser URL directly).

## 5. Validation
- Validate JSON syntax of `manifest.json`, `ui/server_form.json`, and every 9-slice sidecar `.json`.
- Verify every custom `textures/...` reference in `ui/server_form.json` resolves to an actual PNG inside the `.mcpack` (or a confirmed vanilla path).
- Confirm zero overlap with `ui/hud_screen.json`, `ui/scoreboards.json`, `ui/chest_screen.json`, `ui/data_driven_container_screen.json`, or `font/glyph_E1..E7,F2,F4..F8.png`.
