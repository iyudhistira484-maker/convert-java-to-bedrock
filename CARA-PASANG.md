# Panduan Pemasangan & Konfigurasi CelestiaUI (`v2.0.1`)

**CelestiaUI** adalah suite UI **100% non-inventory** (tanpa chest GUI / `Bukkit.createInventory`) untuk server **CelestiaEarth** (**Paper `1.21.11`**, Java 21):
- **Tema `v2.0.0` (*Warm Charcoal & Brass*):** Overhaul visual total — dasar charcoal-obsidian hangat `#11100E`, header `#151311`, kartu `#181613`, border tipis seragam `#2E2923` (tanpa border neon pelangi), teks ivory `#F3EFE8`, muted `#9A9184`, dan **satu** aksen brass/emas lembut `#B8863B`/`#DDA654` khusus tab aktif, kartu unggulan, & CTA utama. Dilengkapi 5 banner pixel-art desaturasi 1:1 (`slate`, `blue`, `green`, `amber`, & peta dunia `earth`) yang menyatu mulus ke `#181613`.
- **Java Edition (`1.21.11`):** Paper Dialog API — teks **100% Bahasa Indonesia**, tanpa mod & tanpa core shader, memakai **font piksel proporsional terisolasi (`celestiaearth:text` & `text_bold`)** saat `java_custom_font: true` (tanpa menimpa `minecraft:default`, sehingga badge rank, bendera negara, & ikon pack server tetap utuh). Saat `CelestiaUI-Java-RP.zip` aktif via **ForcePack** (`use_ui_sprite_icons: true`, `java_canvas_ui: true`), 17 layar menu/info/konfirmasi dirender sebagai **Card-Canvas lebar `576px`** (di-tile `≤256×256`, kartu `170×96`, *split dashboard* 24 baris, paspor `/profile` 8 KPI + 6 aksi *flush*, modal konfirmasi `408×148`) — otomatis kembali ke tombol datar native jika pack belum aktif.
- **Bedrock Edition:** Floodgate `SimpleForm` / `CustomForm` + addon `.mcpack` (`ui/server_form.json`, manifest `2.2.0`) terisolasi dan diperlebar (`max_size [540, 316]`, kartu `158×106`, banner `150×46`), tetap memakai **font bawaan *Mojangles***.
- **Modul Baru — Earth RTP Native (`/cearthrtp`):** Menggantikan kartu RTP di `/cmenu` — Halaman 1 berisi 6 benua (`northamerica`, `southamerica`, `europe`, `africa`, `asia`, `australia`) via `betterrtp location <id>` + cooldown LuckPerms `1m` (`lp user <uuid> permission settemp rtp.<id> true 1m`) sesuai `earthrtp.yml`; Halaman 2 berisi `Mining World`, `The Nether`, `The End`, serta pintasan ke GUI asli `/earthrtp` & `/rtp`.
- **Aman untuk aset lama:** Tidak memuat `blockstates/`, `models/`, `textures/block/`, atau `atlases/` sama sekali; tidak menimpa `TAB` scoreboard, chest GUI lama, `ItemsAdder`, `font/default.json`, `items/player_head.json`, `items/paper.json`, `boss_bar/white_*`, `container/slot_highlight_*`, maupun `ui/{hud_screen,scoreboards,chest_screen,data_driven_container_screen,popup_dialog}.json`.

---

## 1. Daftar File Deliverable (`v2.0.1`)

| File | Fungsi | Wajib? |
|---|---|---|
| `CelestiaUI/` | Source code plugin (Gradle Kotlin DSL, Java 21, Paper `1.21.11`, versi `2.0.1`) | Wajib (di-build jadi `.jar`) |
| `.github/workflows/build-celestiaui.yml` | Workflow GitHub Actions untuk compile `.jar` otomatis | Opsional (sangat disarankan) |
| `dist/CelestiaUI-Bedrock.mcpack` | Skin JSON UI `ui/server_form.json` (`2.2.0`, `Warm Charcoal & Brass`, diperlebar ke `540×316`, kartu `158×106`, banner `150×46`, 4 tab pil klik + `[×]` + *split dashboard* + `CustomForm` + konfirmasi) — `71` entri, `43` PNG, `39.016 B`, SHA-1: `196c82164749b14d2e49a517017db813ba544bed` | Sangat disarankan untuk Bedrock |
| `dist/CelestiaUI-Java-RP.zip` | Pack MC `1.21.11` (format `75`) berisi engine **Card-Canvas `576px`** (tile `≤256×256`), `celestiaearth:space` (`±1..±1024`), 5 varian kartu (`170×96`) & mini-kartu (`93×65`), 24 ikon mikro `9×9` + 24 ikon `16×16` 1:1, 5 banner desaturasi (termasuk peta dunia), tombol & input *Warm Charcoal & Brass*, `dialog/warning_button*`, 15 ikon `celestiaearth:ui`, & font bitmap `celestiaearth:text{,_bold}` — `144` entri, `433` glyph canvas, `83.403 B`, SHA-1: `221557f2fdd20399efe02a6460efe144c5551567` | **Wajib via ForcePack** untuk mode Card-Canvas (opsional jika pakai mode fallback) |
| `dist/CelestiaUI-Java-QuickActions-DP.zip` | Datapack opsional Java `1.21.9–1.21.11` (format `88–94`) untuk pintasan **`3×3` tombol `G` (Quick Actions)** & **Pause Screen** (kini menyertakan **Earth RTP** `/cearthrtp`) — `5` entri, `2.385 B`, SHA-1: `05b013f303fa9c1ed1cdeec883ab71910de93e48` | Opsional (khusus Java `1.21.9+`) |
| `tools/build_celestia_packs.py` + `tools/celestia_warm_banners.py` | Script Python (Pillow) deterministik untuk mem-build ulang semua `.mcpack`/`.zip` pack & preview | Untuk developer/admin |
| `celestiaui-preview.png` | Mockup ilustratif `1920×1080` (bukan screenshot server) | Referensi visual |
| `celestiaui-preview-realistic.png` | Simulasi pixel-exact `1920×1368` memakai PNG & `canvas.json` asli `dist/CelestiaUI-Java-RP.zip` + badge Nautical v12 (bukan screenshot server) | Referensi visual |

> **Catatan ukuran & GUI Scale (`v2.0.0`):**
> - **Java `1.21.11`:** `Grid2` `576×302` (`3×2` tile `192×151`), `Grid1` `576×194` (`3×1` tile `192×194`), `Split` `576×300` (`3×2` tile `192×150`, 24 baris teks kiri `312px`), `Profile` `576×288` (`3×2` tile `192×144`), `Confirm` `408×148` (`2×1` tile `204×148`). Pada **1080p GUI Scale 2** (`960×540` scaled px), seluruh panel tampil lapang tanpa scroll; pada **GUI Scale 3** (`640×360` scaled px, area dalam `DialogScreen` `~294px`), panel `302px` hanya butuh gulir tipis `~8px`.
> - **Bedrock:** `Grid` / `Split` / `Profile` `max_size [540, 316]` (`min_size [284, 172]`, otomatis 2 kolom di layar HP sempit); `Confirm` `[360, 172]`; `CustomForm` `[440, 276]`.

---

## 2. Langkah 1 — Build & Pasang Plugin (`CelestiaUI-2.0.1.jar`)

### Opsi A: Lewat GitHub Actions (Otomatis)
1. Buka tab **Actions** di repository GitHub ini.
2. Pilih workflow **Build CelestiaUI** → klik **Run workflow** (atau otomatis jalan saat push ke `CelestiaUI/**` / `dist/**`).
3. Setelah selesai (centang hijau), unduh **`CelestiaUI-jar`** atau **`CelestiaUI-bundle`** (paket lengkap berisi `.jar`, `.mcpack`, `Java-RP.zip`, `Java-QuickActions-DP.zip`, `CARA-PASANG.md`, dan `SHA1SUMS.txt`).

### Opsi B: Compile Lokal (Butuh Java 21 + Gradle 8.12.1+)
```bash
cd CelestiaUI
gradle build
```
File hasil build berada di: `CelestiaUI/build/libs/CelestiaUI-2.0.1.jar`.

### Pemasangan & Upgrade dari `v1.5.0`
1. Unggah `CelestiaUI-2.0.1.jar` ke folder `plugins/` di server Paper `1.21.11` (hapus `CelestiaUI-1.5.0.jar` atau versi lebih lama).
2. **WAJIB perbarui ketiga pack** bersamaan karena `v2.0.0` mengubah ukuran kanvas Java dari `396px` → `576px` (tile baru `0xE100..E10E`, `0xE400..E407`) dan menaikkan manifest Bedrock ke `2.2.0`:
   - `dist/CelestiaUI-Java-RP.zip` (SHA-1 `221557f2fdd20399efe02a6460efe144c5551567`)
   - `dist/CelestiaUI-Bedrock.mcpack` (manifest `2.2.0`)
   - `dist/CelestiaUI-Java-QuickActions-DP.zip` (opsional, kini menyertakan `Earth RTP`)
3. **Update `config.yml`:** Backup `plugins/CelestiaUI/config.yml` lama, lalu regenerasi/salin `config.yml` `v2.0.0` agar mendapat palet warna MiniMessage *Warm Charcoal & Brass*, kartu **Earth RTP** di `/cmenu`, dan bagian `earth_rtp:` (set ulang `use_ui_sprite_icons: true` & tautan server). *(Catatan: jika `earth_rtp.destinations` belum ada di `config.yml` lama, `/cearthrtp` tetap otomatis memuat 11 tujuan bawaan.)*
4. Restart server (hindari `/reload` bawaan Bukkit).

---

## 3. Langkah 2 — Pasang Addon Resource Pack Bedrock (Geyser)

1. Timpa `plugins/Geyser-Spigot/packs/CelestiaUI-Bedrock.mcpack` dengan versi `2.2.0` (`dist/CelestiaUI-Bedrock.mcpack`).
2. Biarkan `PremiumSetup-Bedrock-Nautical-v12-CoOwner.mcpack` tetap di folder yang sama (jangan dihapus/ditimpa).
3. **Isolasi otomatis (6 tag):** Hanya menambah `ui/server_form.json` (`min_engine_version [1,21,70]`) tanpa menyentuh `popup_dialog.json` global:
   - `§b§c§e§p§1` — Paspor `/profile`
   - `§b§c§e§p` — *Split dashboard* (`/crules`, `/changelog`, `/cguide` topik, `/ctop`, `/crank` detail, `/ctpa` daftar)
   - `§b§c§e§m` — Grid kartu 3 kolom (`/cmenu`, `/cearthrtp`, `/welcome`, `/cvote`, `/cguide`, `/cteleport`, `/crank`)
   - `§b§c§e§w` — Grid kartu 3 kolom + ringkasan koordinat (`/cmap`)
   - `§b§c§e§f` — `CustomForm` (`/pay`, `/msg`, simpan titik, `/csettings`, `/creport`, `/cbug`)
   - `§b§c§e§k` — Konfirmasi ringkas (Minta TPA)
4. Restart server / proxy Geyser.

---

## 4. Langkah 3 — Pasang Resource Pack Java via ForcePack (Wajib untuk Card-Canvas)

> ⚠️ **PERINGATAN PENTING — JANGAN TIMPA / HAPUS PACK LAMA (SEPERTI `ItemsAdder`!)**
> Saat mengedit `plugins/ForcePack/config.yml`, **TAMBAHKAN** URL & SHA-1 `CelestiaUI-Java-RP.zip` ke daftar pack yang sudah ada — **jangan** mengganti seluruh blok `urls`/`hashes` dengan contoh 2-baris jika servermu juga memuat resource pack lain (seperti **`ItemsAdder`** atau `Nautical`). Jika URL pack `ItemsAdder` (atau pack blok kustom lain) terhapus dari `ForcePack`, blok kustom di spawn akan muncul sebagai kubus **ungu-hitam (`missingno`)**!
> Jika `ItemsAdder` mengelola pack sendiri (`resource-pack.hosting`), pastikan `ForcePack` tidak menonaktifkan/menimpa pack `ItemsAdder`, atau gabungkan semua URL resmi di `ForcePack` multi-pack MC `1.20.3+`.

1. Unggah `dist/CelestiaUI-Java-RP.zip` ke host HTTPS langsung (direct download URL).
2. Hash **SHA-1** resmi `v2.0.1`:
   ```text
   221557f2fdd20399efe02a6460efe144c5551567
   ```
3. **Tambahkan** ke akhir daftar `packs.all.urls` & `packs.all.hashes` di `plugins/ForcePack/config.yml` (urutan `hashes` harus sama persis dengan `urls`):
   ```yaml
   # Contoh: PERTAHANKAN semua pack yang sudah ada sebelumnya, lalu TAMBAHKAN CelestiaUI di baris terakhir
   Server:
     packs:
       all:
         urls:
           - "https://cdn.celestiaearth.net/CelestiaEarth-Java-Nautical-v12-CoOwner.zip"
           # - "https://..."  <-- JANGAN hapus URL pack ItemsAdder / pack lain yang sudah ada!
           - "https://cdn.celestiaearth.net/CelestiaUI-Java-RP.zip"
         hashes:
           - "<SHA1_NAUTICAL>"
           # - "<SHA1_ITEMSADDER_ATAU_PACK_LAIN>"
           - "221557f2fdd20399efe02a6460efe144c5551567"
   ```
   *(Catatan: `CelestiaUI-Java-RP.zip` memakai `pack_format: 75`, `min_format: 75`, `max_format: 75` khusus Minecraft Java `1.21.11`.)*
4. Di `plugins/CelestiaUI/config.yml`, pastikan `general.use_ui_sprite_icons: true`, `general.java_canvas_ui: true`, dan `general.java_custom_font: true`, lalu jalankan `/celestiaui reload`.
5. **Restart server** (atau reload ForcePack lalu minta pemain **relog / tekan `F3 + T`** di klien Java `1.21.11`).

### 4b. Pasang Datapack Tombol `G` & Pause Screen Java (Opsional)
1. Salin `dist/CelestiaUI-Java-QuickActions-DP.zip` ke `playworld/datapacks/` (timpa versi lama).
2. Restart server (atau `/minecraft:reload`). Grid `3×3` kini memuat `/cmenu`, **`/cearthrtp`**, `/cmap`, `/profile`, `/ctpa`, `/ctop`, `/crank`, `/cguide`, dan `/csettings`.

---

## 5. Langkah 4 — Ekspansi PlaceholderAPI & `config.yml`

Ekspansi PlaceholderAPI yang dipakai: `Vault`, `LuckPerms` (wajib untuk pengecekan cooldown `/cearthrtp`!), `GriefPrevention`, `Statistic`, `DeluxeTags`, `SuperbVote`. *(Plugin `AuraSkills`, `CoinsEngine`, `BetterTeams`, `Jobs`, `ajLeaderboards` menyediakan placeholder bawaan.)*

### Konfigurasi Earth RTP (`earth_rtp:` di `config.yml`)
- `modules.earth_rtp: true` — aktif/nonaktifkan modul `/cearthrtp`.
- Setiap entri di `earth_rtp.destinations` mendukung:
  - `action_type: "rtp"` → menjalankan `betterrtp location <location>` sebagai pemain, lalu mencatat cooldown `lp user <uuid> permission settemp <cooldown_permission> true <cooldown_duration>` dari console (dan memverifikasi `%luckperms_inherits_permission_<perm>%` + `%luckperms_inherited_expiry_time_<perm>%` di sisi server sebelum teleport, identik dengan `DeluxeMenus/gui_menus/rtp/earthrtp.yml`).
  - `action_type: "run"` → menjalankan perintah GUI asli (`earthrtp` atau `rtp`).
  - `accent`: `earth` (banner peta dunia), `amber` (bingkai brass unggulan), `slate`, `blue`, `green`.

---

## 6. Daftar Perintah, Alias & Permission (15 Modul, 17 Perintah)

| Modul | Perintah | Alias | Permission | Default |
|---|---|---|---|---|
| Admin | `/celestiaui reload` | `/cui` | `celestiaui.admin` | `op` |
| 1. Paspor Pemain | `/profile [nama]` | `/profil`, `/p` | `celestiaui.profile` / `.others` | `true` |
| 2. Sambutan | `/welcome` | `/sambutan` | `celestiaui.welcome` | `true` |
| 3. Menu Cepat | `/cmenu` | `/menucepat` | `celestiaui.menu` | `true` |
| 4. Aturan | `/crules` | `/aturan` | `celestiaui.rules` | `true` |
| 4. Vote | `/cvote` | — | `celestiaui.vote` | `true` |
| 4. Pembaruan | `/changelog` | `/pembaruan` | `celestiaui.changelog` | `true` |
| 6. Peta Dunia | `/cmap` | `/lokasi`, `/waypoints` | `celestiaui.map` | `true` |
| 7. Bilah Koordinat | `/coords` | `/koordinat` | `celestiaui.coords` | `true` (status awal **MATI**) |
| 8. Pengaturan Pribadi | `/csettings` | `/pengaturan`, `/cset` | `celestiaui.settings` | `true` |
| 9. Panduan & Wiki | `/cguide` | `/panduan`, `/cwiki` | `celestiaui.guide` | `true` |
| 10. Hub Teleport & TPA | `/cteleport [nama]` | `/ctpa`, `/tphub` | `celestiaui.teleport` | `true` |
| 11. Laporan Pemain | `/creport [nama]` | `/lapor`, `/laporkan` | `celestiaui.report` (+ `.notify` `op`) | `true` |
| 11. Laporan Bug | `/cbug` | `/laporbug` | `celestiaui.report` | `true` |
| 12. Papan Peringkat | `/ctop` | `/peringkat`, `/cleaderboard` | `celestiaui.top` | `true` |
| 13. Daftar Rank | `/crank` | `/pangkat`, `/cranks` | `celestiaui.rank` | `true` |
| 14. **Earth RTP Native** | `/cearthrtp` | `/ertp`, `/earthwarp` | `celestiaui.earthrtp` | `true` |

---

## 7. Catatan Temuan Pack Utama (Jangan Diedit di Pack CelestiaUI)

Saat audit pack utama `CelestiaEarth-Java-Nautical-v12-CoOwner.zip`, ditemukan **2 codepoint duplikat bawaan** di `assets/minecraft/font/default.json`: `U+10DA` (`coinshopclaimblocks` / `coinshopflytime`) dan `U+E22C` (`toolskins` / `trophy`). Selain itu `items/player_head.json` memperbesar `PLAYER_HEAD` `3.4×` jika `CustomModelData >= 1` — CelestiaUI sengaja tidak memasang `CustomModelData`.

---

## 8. Pemecahan Masalah & Rollback

### A. Muncul kubus tekstur hilang ungu-hitam (`missingno`) setelah update ForcePack
Audit isi `CelestiaUI-Java-RP.zip` (0 file `blockstates/`, `models/`, `textures/block/`, `atlases/`) dan `Nautical v12` (0 `blockstates/`/`models/block/`/`atlases/`, 0 `#missing`, 0 model campuran `block/`+`item/`) membuktikan keduanya **tidak** mengubah model blok apa pun. Jika kubus ungu-hitam muncul di spawn setelah mengganti konfigurasi `ForcePack`:
1. **Cek `F3` (`Targeted Block`):** Arahkan crosshair ke kubus ungu-hitam dan tekan `F3` (serta `F3+I` jika punya akses). Jika ID-nya `note_block`, `brown_mushroom_block`, `red_mushroom_block`, atau `tripwire` (atau `spawner` / `barrier` dengan *item display*), itu adalah **blok kustom `ItemsAdder`** yang pack-nya tidak termuat.
2. **Periksa `plugins/ForcePack/config.yml`:** Pastikan URL & hash pack **`ItemsAdder`** (atau pack blok kustom lain) **tidak terhapus** saat menambahkan `CelestiaUI-Java-RP.zip`. Di `1.20.3+`, gunakan daftar `urls` & `hashes` multi-pack yang menyertakan semua pack secara berurutan.
3. **Refresh atlas & cache klien Java `1.21.11`:** Tekan **`F3 + T`** atau relog (Minecraft `1.21.11` / `25w45a` memisahkan atlas `items.png` & `blocks.png`, dan `/forcepack reload` kadang membuat atlas klien belum ter-refresh). Jika perlu, hapus cache `downloads/` atau `server-resource-packs/` klien lalu join ulang.
4. **Cek log klien (`latest.log`):** Cari baris `Unable to resolve texture reference` atau `#MISSING` (Minecraft `1.21.11` menolak tekstur `#MISSING` pada model lama dan mewajibkan satu atlas per model).
5. **Uji `ItemsAdder` secara terpisah:** Jalankan `/iazip` bila pack `ItemsAdder` baru diubah, pastikan hosting pack `ItemsAdder` bisa diunduh klien, dan pastikan `ForcePack` tidak menimpa/menolak pack yang dikirim `ItemsAdder`.

### B. Masalah lain
- **Muncul kotak `□` atau layout terpotong/bergeser di Java:** Pastikan `CelestiaUI-2.0.1.jar` dipasangkan dengan `CelestiaUI-Java-RP.zip` `v2.0.1` (SHA-1 `221557f2fdd20399efe02a6460efe144c5551567`). Jangan mencampur `.jar` `v2.0.0` dengan `Java-RP.zip` `v1.5.0`!
- **Bedrock masih menampilkan skin/ukuran lama:** Pastikan `plugins/Geyser-Spigot/packs/CelestiaUI-Bedrock.mcpack` sudah ditimpa versi `2.2.0` (`SHA-1 196c82164749b14d2e49a517017db813ba544bed`), restart Geyser/Paper, dan hapus cache pack di Storage Minecraft Bedrock jika perlu.
- **Cooldown `/cearthrtp` tidak tampil:** Pastikan ekspansi PlaceholderAPI **`LuckPerms`** terpasang (`/papi ecloud download LuckPerms` → `/papi reload`) dan plugin `BetterRTP` aktif.
- **Rollback penuh:** Hapus `plugins/CelestiaUI-2.0.1.jar`, `plugins/Geyser-Spigot/packs/CelestiaUI-Bedrock.mcpack`, `playworld/datapacks/CelestiaUI-Java-QuickActions-DP.zip`, dan hapus baris `CelestiaUI-Java-RP.zip` saja (sisakan pack lama!) dari `ForcePack/config.yml`, lalu restart server.
