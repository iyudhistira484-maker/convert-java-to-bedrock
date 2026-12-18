---
name: paper-plugin-builder
description: Build clean, exploit-resistant, production-ready PaperMC 1.21.7+ Java 21 plugins with Gradle Kotlin DSL, Adventure MiniMessage, Paper Dialog API, Floodgate, PlaceholderAPI, and GitHub Actions auto-build.
---

# Skill: PaperMC Plugin Builder (1.21.7+ / Java 21)

## 1. Project & Build Setup
- Use **Gradle Kotlin DSL** (`build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`) with Java toolchain **21** (`JavaLanguageVersion.of(21)`).
- Do **not** commit fake/empty `gradle-wrapper.jar`. In GitHub Actions, install Gradle via `gradle/actions/setup-gradle@v4` with an explicit `gradle-version` (e.g. `8.12.1`) and run `gradle build --no-daemon`.
- Declare server APIs as **`compileOnly`** (never shade `paper-api`, `floodgate`, or `placeholderapi`):
  - PaperMC repo: `https://repo.papermc.io/repository/maven-public/` → `io.papermc.paper:paper-api:<version>`
  - OpenCollab repo: `https://repo.opencollab.dev/main/` → `org.geysermc.floodgate:api:<version>`
  - PlaceholderAPI repo: `https://repo.extendedclip.com/content/repositories/placeholderapi/` → `me.clip:placeholderapi:<version>`
- Verify exact artifact versions and Paper Dialog API signatures against official docs (`docs.papermc.io`, `jd.papermc.io`) before finalizing.

## 2. `plugin.yml` vs `paper-plugin.yml`
- Prefer **`plugin.yml`** with `api-version: '1.21.7'` (or `'1.21'` + runtime version check) when registering standard `CommandExecutor` / `TabCompleter` commands via `getCommand(...)` — `paper-plugin.yml` does **not** support the `commands:` block or `JavaPlugin#getCommand()`.
- List all optional integrations in `softdepend` (e.g. `[PlaceholderAPI, floodgate, SkinsRestorer, Vault]`).
- Isolate every optional plugin API import inside its own **hook/bridge class** loaded only after `Bukkit.getPluginManager().isPluginEnabled("...")` so a missing plugin never throws `NoClassDefFoundError`.
- Note: Paper Dialog API is marked `@Experimental` in 1.21.x; annotate usage cleanly (`@SuppressWarnings("UnstableApiUsage")`) rather than disabling checks globally.

## 3. Command & Security Hygiene
- **Anti-injection on user inputs** (e.g. `DialogInput` / `CustomForm` for `/pay` or `/msg`):
  - Strip control characters (`\r`, `\n`, `\0`, `\t`) and leading `/` from user input values.
  - Validate money amounts as finite positive `BigDecimal` (`> 0`, `<= configured max`, reject `NaN`, `Infinity`, scientific notation, negative values).
  - Validate player names allowing Floodgate prefixes (e.g. `^[A-Za-z0-9_.*]{1,20}$` — read Floodgate prefix dynamically if hooked) and resolve via `Bukkit.getPlayerExact` / `OfflinePlayer`.
  - Cap free-text message length (e.g. `<= 200` chars) and reject blank strings.
- **Anti-spam & leak safety:**
  - Add per-player cooldown (`>= 500ms`) on commands/actions that trigger dialogs, forms, or economy commands.
  - Use `ConcurrentHashMap` / `HashMap` on main thread only, and remove entries on `PlayerQuitEvent`.
- **Thread safety:**
  - Never perform file/network I/O on the main server thread.
  - Always schedule Bukkit/Paper UI & command dispatch back on the main thread (or player entity scheduler if targeting Folia).
- **Command conflict protection:**
  - Avoid colliding with `Essentials`, `SuperbVote`, or `DeluxeMenus` (`/menu`, `/rules`, `/vote`). Register safe primary names (e.g. `/cmenu`, `/crules`, `/cvote`) and expose opt-in `PlayerCommandPreprocessEvent` / alias overrides in `config.yml` defaulting to `false`.

## 4. Paper Dialog API (Non-Inventory) Rules
- Never call `Bukkit.createInventory` or use `Inventory` for non-inventory menus.
- Use `Dialog.create(builder -> builder.empty().base(...).type(...))` and `viewer.showDialog(dialog)`.
- Use `DialogBody.item(head, DialogBody.plainMessage(...), ...)` for player head + formatted text; leave `PLAYER_HEAD` without `CustomModelData` when the server pack scales custom-model heads.
- Use `DialogAction.staticAction(ClickEvent.openUrl(...))` for URLs (only after checking `https://` or `http://`), `ClickEvent.suggestCommand(...)` or `DialogAction.customClick(...)` + `DialogInput` for parameterized commands, and `DialogType.confirmation(...)` for TPA/destructive actions.
- Include graceful placeholder fallback (if PAPI returns `%...%` or blank, replace with configured default such as `-` or `None`).

## 5. Verification & CI
- Include `.github/workflows/build-<plugin>.yml` using `actions/checkout@v4`, `actions/setup-java@v4` (temurin 21), `gradle/actions/setup-gradle@v4`, and `actions/upload-artifact@v4`.
- If `javac` / `gradle` is available in the sandbox, run the build and fix all errors. If unavailable, state so honestly and audit all imports, method signatures, `plugin.yml`, and `config.yml` manually.
