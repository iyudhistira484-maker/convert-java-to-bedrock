# Panduan Pemasangan & Konfigurasi CelestiaUI (`v3.0.14`)

**CelestiaUI** adalah suite UI **100% non-inventory** (tanpa chest GUI / `Bukkit.createInventory`) untuk server **CelestiaEarth** (**Paper `1.21.11`**, Java 21):
- **Tema (`v3.0.0`–`v3.0.14`, *Minecraft Ore UI Dark*):** Basis UI resmi Mojang / The Hive — bingkai & tile 3D *beveled* batu gelap (`#0F0F10` ink, `#2B2C2E` canvas, `#313233` header/footer, `#3B3D40` tile dengan *lip* 3px, `#202123` *well*), **satu** tombol CTA emerald `#3C8527` per layar (tanpa bar `BUKA` berulang atau banner gunung prosedural), tata letak **asymmetric hub** (`1` kartu hero kiri + `2×4` tile horizontal kanan) untuk `/cmenu` & `/cearthrtp`, daftar kartu Bedrock satu kolom responsif dengan kartu lebar penuh agar tidak terpotong pada viewport form, serta **font native `minecraft:default` (Mojangles)** di Java & Bedrock. `v3.0.14` khususnya memoles responsivitas dan keterbacaan layar Bedrock.
- **Java Edition (`1.21.11`):** Paper Dialog API — teks **100% Bahasa Indonesia**, tanpa mod & tanpa core shader, memakai **font native `minecraft:default` (Mojangles)** (tanpa menimpa `default.json`, sehingga badge rank, bendera negara, & ikon pack Nautical tetap utuh). Saat `CelestiaUI-Java-RP.zip` aktif via **ForcePack** (`use_ui_sprite_icons: true`, `java_canvas_ui: true`), 17 layar dirender sebagai **Ore UI Canvas `576px`** (di-tile `≤256×256`, `638` glyph canvas, masking *backdrop* `#0F0F10` baris-0 untuk menyembunyikan outline putih `FocusableTextWidget`, serta hitbox penuh per baris tile). `28` ikon, `logo.png`, `earthrtp.png`, `earthminingnetherend.png`, dan mikro-ikon Nautical v12 direferensikan langsung via path font `"minecraft:..."` (tanpa menyalin PNG berbayar ke repo), dipadukan `10` ikon orisinal `16×16` bergaris tepi `#000000` (termasuk 6 ikon benua unik).
- **Bedrock Edition:** Floodgate `SimpleForm` / `CustomForm` + addon `.mcpack` (`ui/server_form.json`, manifest `3.0.14`) terisolasi (*Ore UI Dark*, daftar kartu satu kolom responsif dengan ikon & chevron, tanpa bar `BUKA` atau banner gunung), memakai **font bawaan *Mojangles***. `v3.0.14` mengganti grid kartu form Bedrock menjadi daftar vertikal satu kolom responsif dengan kartu lebar penuh agar kartu kanan tidak terpotong pada ukuran GUI/viewport yang sempit; Paspor tetap menata aksi satu kolom.
- **Modul Baru — Earth RTP Native (`/cearthrtp`):** Menggantikan kartu RTP di `/cmenu` — Halaman 1 berisi 6 benua (`northamerica`, `southamerica`, `europe`, `africa`, `asia`, `australia`) via `betterrtp location <id>` + cooldown LuckPerms `1m` (`lp user <uuid> permission settemp rtp.<id> true 1m`) sesuai `earthrtp.yml`; Halaman 2 berisi `Mining World`, `The Nether`, `The End`, serta pintasan ke GUI asli `/earthrtp` & `/rtp`.
- **Aman untuk aset lama:** Tidak memuat `blockstates/`, `models/`, `textures/block/`, atau `atlases/` sama sekali; tidak menimpa `TAB` scoreboard, chest GUI lama, `ItemsAdder`, `font/default.json`, `items/player_head.json`, `items/paper.json`, `boss_bar/white_*`, `container/slot_highlight_*`, maupun `ui/{hud_screen,scoreboards,chest_screen,data_driven_container_screen,popup_dialog}.json`.

---

## 1. Daftar File Deliverable (`v3.0.14`)

| File | Fungsi | Wajib? |
|---|---|---|
| `CelestiaUI/` | Source code plugin (Gradle Kotlin DSL, Java 21, Paper `1.21.11`, versi `3.0.14`) | Wajib (di-build jadi `.jar`) |
| `.github/workflows/build-celestiaui.yml` | Workflow GitHub Actions untuk compile `.jar` otomatis | Opsional (sangat disarankan) |
| `dist/CelestiaUI-Bedrock.mcpack` | Skin JSON UI `ui/server_form.json` (`3.0.14`, *Minecraft Ore UI Dark*, kartu grid responsif lebar penuh + chevron, header/footer band 3D, tanpa bar `BUKA` / banner gunung, 4 tab klik + `[×]` + *split dashboard* + `CustomForm` + konfirmasi) — `68` entri, `38` PNG, `26.271 B`, SHA-1: `6d93f5c0ede47f12d0db97e53f06de430270dafe` | Sangat disarankan untuk Bedrock |
| `dist/CelestiaUI-Java-RP.zip` | Pack MC `1.21.11` (format `75`) berisi engine **Ore UI Dark Canvas `576px`** (tile `≤256×256`), `celestiaearth:space` (`±1..±1024`), 7 sheet (`hub_map`, `hub_logo`, `grid2`, `grid1`, `split`, `profile`, `confirm`), 3 mask `#0F0F10`, 8 hitbox inline penuh, 10 ikon orisinal `16×16` bergaris tepi `#000000` (termasuk 6 ikon benua), referensi path langsung ke aset Nautical v12 (`28` ikon, peta, logo, mikro-ikon), serta override `widget/*` & `dialog/warning_button*` Ore UI — `122` entri, `638` glyph canvas, `53.196 B`, SHA-1: `811924374343071b90b3c7183aef40672a46bbba` | **Wajib via ForcePack** untuk mode Canvas (opsional jika pakai mode fallback) |
| `dist/CelestiaUI-Java-QuickActions-DP.zip` | Datapack opsional Java `1.21.9–1.21.11` (format `88–94`) untuk pintasan **`3×3` tombol `G` (Quick Actions)** & **Pause Screen** (kini menyertakan **Earth RTP** `/cearthrtp`) — `5` entri, `2.385 B`, SHA-1: `05b013f303fa9c1ed1cdeec883ab71910de93e48` | Opsional (khusus Java `1.21.9+`) |
| `tools/build_celestia_packs.py` + `tools/celestia_ore_ui.py` | Script Python (Pillow) deterministik untuk mem-build ulang semua `.mcpack`/`.zip` pack & preview | Untuk developer/admin |
| `celestiaui-preview.png` | Preview design-system `1280×760` 100% aset orisinal (bukan screenshot server) | Referensi visual |
| `celestiaui-preview-realistic.png` | Preview komponen & ikon orisinal `1280×760` (tanpa menyalin PNG Nautical v12 ke repo publik) | Referensi visual |

> **Catatan ukuran & GUI Scale (`v3.0.14`):**
> - **Java `1.21.11`:** `Hub` / `Grid2` / `Split` / `Profile` `576×296` (`3×2` tile `192×148`), `Grid1` `576×188` (`3×1` tile `192×188`), `Confirm` `408×148` (`2×1` tile `204×148`). Lebar `plain_message` adalah `width + 18` (`594` / `426`) agar mask `#0F0F10` baris-0 menutup outline putih `FocusableTextWidget`.
> - **Bedrock:** ``Grid` / `Split` / `Profile` `max_size [540, 316]` (`min_size [284, 172]`, grid kartu lebar penuh satu kolom responsif); Paspor memakai daftar aksi satu kolom; `Confirm` `[360, 172]`; `CustomForm` `[440, 276]`.

---

## 2. Langkah 1 — Build & Pasang Plugin (`CelestiaUI-3.0.14.jar`)

### Opsi A: Lewat GitHub Actions (Otomatis)
1. Buka tab **Actions** di repository GitHub ini.
2. Pilih workflow **Build CelestiaUI** → klik **Run workflow** (atau otomatis jalan saat push ke `CelestiaUI/**` / `dist/**`).
3. Setelah selesai (centang hijau), unduh **`CelestiaUI-jar`** atau **`CelestiaUI-bundle`** (paket lengkap berisi `.jar`, `.mcpack`, `Java-RP.zip`, `Java-QuickActions-DP.zip`, `CARA-PASANG.md`, dan `SHA1SUMS.txt`).

### Opsi B: Compile Lokal (Butuh Java 21 + Gradle 8.12.1+)
```bash
cd CelestiaUI
gradle build
```
File hasil build berada di: `CelestiaUI/build/libs/CelestiaUI-3.0.14.jar`.

### Pemasangan & Upgrade dari `v2.0.x`
1. Unggah `CelestiaUI-3.0.14.jar` ke folder `plugins/` di server Paper `1.21.11` (hapus `.jar` versi lama).
2. **Perbarui `.jar` + Java RP + Bedrock `.mcpack` bersamaan** agar plugin/config dan kedua pack selaras: `v3.0.14` membawa perapian layout Bedrock serta manifest pack Bedrock `3.0.14`; Java RP hanya menerima metadata versi/deskripsi baru (datapack tetap tidak berubah).
   - `dist/CelestiaUI-Java-RP.zip` (SHA-1 `811924374343071b90b3c7183aef40672a46bbba`)
   - `dist/CelestiaUI-Bedrock.mcpack` (manifest `3.0.14`, SHA-1 `6d93f5c0ede47f12d0db97e53f06de430270dafe`)
   - **`dist/CelestiaUI-Java-QuickActions-DP.zip` TIDAK BERUBAH** (`05b013f303fa9c1ed1cdeec883ab71910de93e48`) — tidak perlu diganti!
3. **`config.yml` lama tetap kompatibel:** Biarkan `use_ui_sprite_icons: true` & `java_canvas_ui: true` tetap aktif. Opsi lama `java_custom_font: true` otomatis diabaikan di `v3.0.14` karena Java selalu memakai font native `minecraft:default` (Mojangles).
4. **Pastikan pack `Nautical v12` tetap terpasang di ForcePack** bersama `CelestiaUI-Java-RP.zip` karena `v3.0.14` mereferensikan ikon & peta Nautical langsung via path `"minecraft:..."`.
5. Restart server (hindari `/reload` bawaan Bukkit).

---

## 3. Langkah 2 — Pasang Addon Resource Pack Bedrock (Geyser)

1. Timpa `plugins/Geyser-Spigot/packs/CelestiaUI-Bedrock.mcpack` dengan versi `3.0.14` (`dist/CelestiaUI-Bedrock.mcpack`).
2. Biarkan `PremiumSetup-Bedrock-Nautical-v12-CoOwner.mcpack` tetap di folder yang sama (jangan dihapus/ditimpa).
3. **Isolasi otomatis (6 tag):** Hanya menambah `ui/server_form.json` (`min_engine_version [1,21,70]`) tanpa menyentuh `popup_dialog.json` global:
   - `§b§c§e§p§1` — Paspor `/profile`
   - `§b§c§e§p` — *Split dashboard* (`/crules`, `/changelog`, `/cguide` topik, `/ctop`, `/crank` detail, `/ctpa` daftar)
   - `§b§c§e§m` — Daftar kartu vertikal responsif (`/cmenu`, `/cearthrtp`, `/welcome`, `/cvote`, `/cguide`, `/cteleport`, `/crank`)
   - `§b§c§e§w` — Daftar kartu vertikal responsif + ringkasan koordinat (`/cmap`)
   - `§b§c§e§f` — `CustomForm` (`/pay`, `/msg`, simpan titik, `/csettings`, `/creport`, `/cbug`)
   - `§b§c§e§k` — Konfirmasi ringkas (Minta TPA)
4. Restart server / proxy Geyser.

---

## 4. Langkah 3 — Pasang Resource Pack Java via ForcePack (Wajib untuk Card-Canvas)

> ⚠️ **PERINGATAN PENTING — JANGAN TIMPA / HAPUS PACK LAMA (SEPERTI `ItemsAdder`!)**
> Saat mengedit `plugins/ForcePack/config.yml`, **TAMBAHKAN** URL & SHA-1 `CelestiaUI-Java-RP.zip` ke daftar pack yang sudah ada — **jangan** mengganti seluruh blok `urls`/`hashes` dengan contoh 2-baris jika servermu juga memuat resource pack lain (seperti **`ItemsAdder`** atau `Nautical`). Jika URL pack `ItemsAdder` (atau pack blok kustom lain) terhapus dari `ForcePack`, blok kustom di spawn akan muncul sebagai kubus **ungu-hitam (`missingno`)**!
> Jika `ItemsAdder` mengelola pack sendiri (`resource-pack.hosting`), pastikan `ForcePack` tidak menonaktifkan/menimpa pack `ItemsAdder`, atau gabungkan semua URL resmi di `ForcePack` multi-pack MC `1.20.3+`.

1. Unggah `dist/CelestiaUI-Java-RP.zip` ke host HTTPS langsung (direct download URL).
2. Hash **SHA-1** resmi `v3.0.14`:
   ```text
   811924374343071b90b3c7183aef40672a46bbba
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
           - "811924374343071b90b3c7183aef40672a46bbba"
   ```
   *(Catatan: `CelestiaUI-Java-RP.zip` memakai `pack_format: 75`, `min_format: 75`, `max_format: 75` khusus Minecraft Java `1.21.11`.)*
4. Di `plugins/CelestiaUI/config.yml`, pastikan `general.use_ui_sprite_icons: true`, dan `general.java_canvas_ui: true` (`java_custom_font` default `false` — selalu pakai Mojangles native), lalu jalankan `/celestiaui reload`.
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
- **Muncul kotak `□` atau layout terpotong/bergeser di Java:** Pastikan `CelestiaUI-3.0.14.jar` dipasangkan dengan `CelestiaUI-Java-RP.zip` `v3.0.14` (SHA-1 `811924374343071b90b3c7183aef40672a46bbba`). Jangan mencampur `.jar` `v3.0.14` dengan `Java-RP.zip` `v2.0.x` atau lebih lama!
- **Bedrock masih menampilkan skin/ukuran lama:** Pastikan `plugins/Geyser-Spigot/packs/CelestiaUI-Bedrock.mcpack` sudah ditimpa versi `3.0.14` (`SHA-1 6d93f5c0ede47f12d0db97e53f06de430270dafe`), restart Geyser/Paper, dan hapus cache pack di Storage Minecraft Bedrock jika perlu.
- **Cooldown `/cearthrtp` tidak tampil:** Pastikan ekspansi PlaceholderAPI **`LuckPerms`** terpasang (`/papi ecloud download LuckPerms` → `/papi reload`) dan plugin `BetterRTP` aktif.
- **Rollback penuh:** Hapus `plugins/CelestiaUI-3.0.14.jar`, `plugins/Geyser-Spigot/packs/CelestiaUI-Bedrock.mcpack`, `playworld/datapacks/CelestiaUI-Java-QuickActions-DP.zip`, dan hapus baris `CelestiaUI-Java-RP.zip` saja (sisakan pack lama!) dari `ForcePack/config.yml`, lalu restart server.
