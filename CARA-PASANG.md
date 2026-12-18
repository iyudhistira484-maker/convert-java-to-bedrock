# Panduan Pemasangan & Konfigurasi CelestiaUI

**CelestiaUI** adalah suite UI **100% non-inventory** (tanpa chest GUI / `Bukkit.createInventory`) untuk server **CelestiaEarth** (**Paper `1.21.11`**, Java 21):
- **Java Edition (`1.21.11`):** Paper Dialog API — teks **100% Bahasa Indonesia**, tanpa mod & tanpa core shader, memakai **font piksel proporsional terisolasi (`celestiaearth:text` & `text_bold`)** saat `java_custom_font: true` (tanpa menimpa `minecraft:default`, sehingga badge rank & ikon pack server tetap utuh; bisa dimatikan ke `false`). Saat `CelestiaUI-Java-RP.zip` aktif via **ForcePack** (`use_ui_sprite_icons: true`, `java_canvas_ui: true`), 16 layar menu/info/konfirmasi dirender sebagai **Obsidian Card-Canvas** (lembaran penuh obsidian, kartu 3 kolom ber-banner, 4 tab pil klik + `[×]`, *split dashboard*, & modal konfirmasi) — otomatis kembali ke tombol datar native (`20px`) jika pack belum aktif.
- **Bedrock Edition:** Floodgate `SimpleForm` / `CustomForm` + addon `.mcpack` (`ui/server_form.json`, manifest `2.1.0`) terisolasi, tetap memakai **font bawaan *Mojangles***.
- **Tema:** *Obsidian Multi — Modern Dark* (kanvas Obsidian `#0B1018`, border tipis `#222E40`, aksen multi-warna per kartu: Emerald `#4ADE80`, Sky Blue `#60A5FA`, Amber `#F59E0B`, Slate `#94A3B8` — terinspirasi komposisi menu modern dark, **100% aset & kode orisinal CelestiaEarth**).
- **Aman untuk aset lama:** Tidak menimpa `TAB` scoreboard, 26 chest GUI lama, `font/default.json`, `items/player_head.json`, `items/paper.json`, `boss_bar/white_*`, `container/slot_highlight_*`, maupun `ui/{hud_screen,scoreboards,chest_screen,data_driven_container_screen}.json`.

---

## 1. Daftar File Deliverable

| File | Fungsi | Wajib? |
|---|---|---|
| `CelestiaUI/` | Source code plugin (Gradle Kotlin DSL, Java 21, Paper `1.21.11`) | Wajib (di-build jadi `.jar`) |
| `.github/workflows/build-celestiaui.yml` | Workflow GitHub Actions untuk compile `.jar` otomatis | Opsional (sangat disarankan) |
| `dist/CelestiaUI-Bedrock.mcpack` | Skin JSON UI `ui/server_form.json` (`2.1.0`) — kartu 3 kolom + 4 banner + banner aurora *indexed pixel art* `≤14` warna orisinal + 4 tab pil klik + `[×]` + *split dashboard* + `CustomForm` + konfirmasi (`71` entri, `43` PNG, `36.728 B`, SHA-1: `05a8d2fb71e118911b5d6e427b90db6bd9912252`) | Sangat disarankan untuk Bedrock |
| `dist/CelestiaUI-Java-RP.zip` | Pack MC `1.21.11` (format `75`) berisi engine **Obsidian Card-Canvas** (`celestiaearth:canvas` + `celestiaearth:space`), 24 ikon mikro `9×9` + 24 ikon `16×16` sel-out 1:1 orisinal, 4 kartu banner, tombol datar obsidian `1px`, input field, ikon `!` `dialog/warning_button*`, & 15 ikon `celestiaearth:ui` (`125` entri, `110` PNG, + font bitmap `celestiaearth:text` & `text_bold`, `67.839 B`, SHA-1: `acc8d24c071070155eb6c21006fc98dc1e6b08c7`) | **Wajib via ForcePack** untuk mode Card-Canvas (opsional jika pakai mode tombol datar fallback) |
| `dist/CelestiaUI-Java-QuickActions-DP.zip` | Datapack opsional Java `1.21.9–1.21.11` (format `88–94`) untuk pintasan **`3×3` tombol `G` (Quick Actions)** & **Pause Screen** (`5` entri, `2.253 B`, SHA-1: `0de4a9a6c27ea86ae6fa40505cb989fd517ae8ff`) | Opsional (khusus Java `1.21.9+`) |
| `tools/build_celestia_packs.py` | Script Python (Pillow) untuk mem-build ulang semua `.mcpack`/`.zip` pack & preview | Untuk developer/admin |
| `celestiaui-preview.png` | Mockup ilustratif `1920×1080` (bukan screenshot server) | Referensi visual |
| `celestiaui-preview-realistic.png` | Simulasi 1:1 memakai PNG asli pack (bukan screenshot server) | Referensi visual |

> **Catatan tampilan Java vs Bedrock (`v1.5.0`):** Di **Bedrock**, `ui/server_form.json` (`2.1.0`) merender lembaran penuh obsidian (`94% × 90%`, maks `412×224`, min `284×172`), judul/subjudul kiri atas, **4 tab pil klik** (`Menu | Profil | Peta | Atur`) + tombol `[×]` kanan atas, dan **grid kartu 3 kolom** (otomatis 2 kolom di layar HP sempit) dengan 4 banner pemandangan pixel-art orisinal, aksen warna per kartu (Emerald/Sky/Amber/Slate), tombol `BUKA`, & bilah info bawah untuk layar menu/peta (`§b§c§e§m`/`§b§c§e§w`); sementara layar baca/statistik (`/profile`, `/crules`, `/changelog`, `/cguide` topik, `/ctop`, `/crank` detail, `/ctpa` daftar) memakai **split dashboard** (`56%` teks kiri + daftar aksi beraksen kanan, `§b§c§e§p`). Di **Java `1.21.11`**, alih-alih terbatas pada tombol `multi_action` `20px`, mode **Obsidian Card-Canvas** (`DialogBody.plainMessage` + font bitmap `celestiaearth:canvas` + spasi negatif `celestiaearth:space`, **tanpa shader/mod**) kini menghadirkan tata letak **setara 1:1** dengan Bedrock pada 16 layar (7 grid kartu 3 kolom + pagination `< 1/3 >`, 1 **Paspor `/profile`** dengan hero banner aurora, kepala pemain `8×8`, 8 tile KPI berikon, & kartu aksi banner 2×3, 7 *split dashboard*, & 1 modal konfirmasi TPA), lengkap dengan klik seluruh area kartu, kursor tangan, & tooltip hover `1.21.11`! Perbedaan kecil bawaan Java Dialog yang tetap ada: (1) bilah judul tipis + tombol info `!` (`dialog/warning_button*`) di atas & tombol `Tutup` di bawah tetap ditampilkan oleh `DialogScreen` vanilla, (2) hover menampilkan kursor tangan + tooltip (bukan ganti warna border kartu, karena tidak memakai core shader), dan (3) 5 layar input (`/pay`, `/msg`, tambah titik, `/csettings`, `/creport`) memakai widget `DialogInput` native bergaya obsidian datar. Jika `CelestiaUI-Java-RP.zip` belum aktif (`use_ui_sprite_icons: false` atau `java_canvas_ui: false`), Java otomatis kembali ke tombol datar native (`20px`) + bilah tab teks.

---

## 2. Langkah 1 — Build & Pasang Plugin (`CelestiaUI-1.5.0.jar`)

### Opsi A: Lewat GitHub Actions (Otomatis)
1. Buka tab **Actions** di repository GitHub ini.
2. Pilih workflow **Build CelestiaUI** → klik **Run workflow** (atau otomatis jalan saat push ke `CelestiaUI/**` / `dist/**`).
3. Setelah selesai (centang hijau), unduh:
   - **`CelestiaUI-jar`** (hanya `CelestiaUI-1.5.0.jar`), atau
   - **`CelestiaUI-bundle`** (paket lengkap berisi `.jar`, `.mcpack`, `Java-RP.zip`, `Java-QuickActions-DP.zip`, `CARA-PASANG.md`, dan `SHA1SUMS.txt`).

### Opsi B: Compile Lokal (Butuh Java 21 + Gradle 8.12.1+)
```bash
cd CelestiaUI
gradle build
```
File hasil build berada di: `CelestiaUI/build/libs/CelestiaUI-1.5.0.jar`.

### Pemasangan ke Server
1. Unggah `CelestiaUI-1.5.0.jar` ke folder `plugins/` di server Paper `1.21.11` (hapus versi lama seperti `1.0.0`–`1.4.2` jika ada).
2. Jika upgrade dari `v1.4.2`, **perbarui `.jar`, `CelestiaUI-Java-RP.zip` (WAJIB untuk font baru `celestiaearth:text` & `text_bold`!), dan `CelestiaUI-Bedrock.mcpack` (manifest `2.1.0`)**. Jika ingin memakai daftar 18 kartu `/cmenu`, 6 papan `/ctop`, & 6 rank asli (`Member`–`King`) baru, backup `plugins/CelestiaUI/config.yml` lama lalu salin/regenerasi `config.yml` `v1.5.0` (jangan lupa set ulang `use_ui_sprite_icons: true` & link server). Jika upgrade dari `v1.2.0` atau lebih lama, perbarui ketiga pack dan salin warna hex Obsidian Multi di `config.yml`.
3. Restart server (hindari `/reload` bawaan Bukkit).
4. Pastikan log startup menampilkan baris serupa:
   ```text
   [CelestiaUI] CelestiaUI aktif! Floodgate=true, PlaceholderAPI=true
   ```
   *(Jika `Floodgate` atau `PlaceholderAPI` tidak terpasang, plugin tetap aktif tanpa crash.)*

---

## 3. Langkah 2 — Pasang Addon Resource Pack Bedrock (Geyser)

1. Salin `dist/CelestiaUI-Bedrock.mcpack` ke folder:
   ```text
   plugins/Geyser-Spigot/packs/CelestiaUI-Bedrock.mcpack
   ```
2. Biarkan `PremiumSetup-Bedrock-Nautical-v12-CoOwner.mcpack` tetap di folder yang sama (jangan dihapus/ditimpa).
3. Pastikan urutan/konfigurasi di `plugins/Geyser-Spigot/config.yml` mengaktifkan pack (default Geyser memuat semua `.mcpack` di `packs/`).
4. **Isolasi otomatis (5 tag):** `CelestiaUI-Bedrock.mcpack` **hanya** menambah `ui/server_form.json` (versi manifest `2.1.0`, `min_engine_version [1,21,70]`) tanpa menyentuh `popup_dialog.json` global (sehingga popup sistem Minecraft tetap 100% aman):
   - `§b§c§e§p§1` — *Paspor `/profile`* (hero banner malam aurora panoramik + crest + statistik terstruktur + grid kartu aksi banner 2×3; fallback ke split pada pack `2.0.0` lama)
   - `§b§c§e§p` — *Split dashboard* (`56%` teks kiri + daftar aksi beraksen kanan + 4 tab pil): `/profile`, `/crules`, `/changelog`, `/cguide` topik, `/ctop`, `/crank` detail, `/ctpa` daftar pemain, & kelola titik pribadi
   - `§b§c§e§m` — *Grid kartu 3 kolom* (+ 4 tab pil + bilah info bawah): `/cmenu`, `/welcome`, `/cvote`, `/cguide`, `/cteleport`, `/crank`
   - `§b§c§e§w` — *Grid kartu 3 kolom* (+ 4 tab pil + ringkasan koordinat bawah): `/cmap`
   - `§b§c§e§f` — `CustomForm` obsidian (Kirim Saldo, Kirim Pesan, Simpan Lokasi, `/csettings`, `/creport`, `/cbug` — tombol kirim Emerald CTA + scrollbar tipis)
   - `§b§c§e§k` — Konfirmasi ringkas obsidian + garis aksen amber atas, tanpa tab (Minta TPA)
   Form dari plugin lain tetap memakai tampilan standar.
5. Restart server / proxy Geyser, lalu uji masuk dari akun Bedrock.

---

## 4. Langkah 3 — Pasang Resource Pack Java via ForcePack (Wajib untuk Card-Canvas)

> **Catatan penting:** `CelestiaUI-Java-RP.zip` **tidak** menyertakan `.ttf`/`.otf`, **tidak** memakai core shader, dan **tidak** mengubah `font/default.json`, sehingga font teks asli Minecraft (`minecraft:default`) dan semua glyph pack utama (`U+E100..U+F8FF`) tetap utuh. Seluruh aset Card-Canvas disimpan terpisah di namespace `assets/celestiaearth/font/{ui,space,canvas,text,text_bold}.json` (NOL bentrok dengan pack Nautical v12).

1. Unggah `dist/CelestiaUI-Java-RP.zip` ke host HTTPS langsung (direct download URL) yang sama dengan pack utama `CelestiaEarth-Java-Nautical-v12-CoOwner.zip`.
2. Gunakan hash **SHA-1** berikut (atau verifikasi ulang dengan `sha1sum dist/CelestiaUI-Java-RP.zip`):
   ```text
   acc8d24c071070155eb6c21006fc98dc1e6b08c7
   ```
3. Pada `plugins/ForcePack/config.yml`, tambahkan sebagai **pack tambahan wajib** (di atas pack utama agar `widget/button*` & `dialog/warning_button*` aktif — atau gunakan `packs:` / multi-pack MC `1.20.3+`):
   ```yaml
   # Contoh potongan konfigurasi ForcePack (format resmi packs.all.urls & hashes untuk multi-pack MC 1.20.3+)
   Server:
     packs:
       all:
         urls:
           - "https://cdn.celestiaearth.net/CelestiaEarth-Java-Nautical-v12-CoOwner.zip"
           - "https://cdn.celestiaearth.net/CelestiaUI-Java-RP.zip"
         hashes:
           - "<SHA1_PACK_UTAMA>"
           - "acc8d24c071070155eb6c21006fc98dc1e6b08c7"
   ```
   *(Catatan: `CelestiaUI-Java-RP.zip` memakai `pack_format: 75`, `min_format: 75`, `max_format: 75` khusus Minecraft Java `1.21.11`.)*
4. Setelah pack aktif di ForcePack (dan diwajibkan untuk pemain Java), buka `plugins/CelestiaUI/config.yml`, ubah `general.use_ui_sprite_icons: true` (biarkan `general.java_canvas_ui: true` default), lalu jalankan `/celestiaui reload` agar **Obsidian Card-Canvas** + 24 ikon mikro `9×9` + 24 ikon `16×16` sel-out 1:1 orisinal + 15 sprite `celestiaearth:ui` langsung aktif di Java Dialog! *(Jika sewaktu-waktu ingin kembali ke tombol datar native `20px` tanpa melepas pack, cukup ubah `general.java_canvas_ui: false` lalu `/celestiaui reload`.)*
5. Reload ForcePack (atau restart server) lalu cek di klien Java `1.21.11` bahwa `/cmenu` & `/profile` tampil sebagai Obsidian Card-Canvas penuh.

### 4b. Pasang Datapack Tombol `G` & Pause Screen Java (Opsional)
Agar pemain Java `1.21.11` bisa membuka pintasan `CelestiaEarth` lewat tombol **`G` (Quick Actions)** atau **Pause Screen**:
1. Salin `dist/CelestiaUI-Java-QuickActions-DP.zip` ke folder datapack dunia utama server (misal `playworld/datapacks/`).
2. Restart server (atau jalankan `/minecraft:reload`).
3. Datapack ini memakai `"replace": false` pada `#minecraft:quick_actions` dan `#minecraft:pause_screen_additions`, jadi tidak menimpa datapack/plugin lain. Grid `3×3` di dalamnya langsung menjalankan `/cmenu`, `/profile`, `/cmap`, `/ctpa`, `/cguide`, `/ctop`, `/crank`, `/creport`, dan `/csettings`.

---

## 5. Langkah 4 — Ekspansi PlaceholderAPI & `config.yml`

### Ekspansi PlaceholderAPI
Jalankan perintah berikut di console jika belum terpasang:
```text
papi ecloud download Vault
papi ecloud download LuckPerms
papi ecloud download GriefPrevention
papi ecloud download Statistic
papi ecloud download DeluxeTags
papi ecloud download SuperbVote
papi reload
```
*(Plugin yang sudah menyediakan placeholder **bawaan tanpa eCloud**: `AuraSkills` (`%auraskills_power%`), `CoinsEngine` (`%coinsengine_balance_<currency>%`), `BetterTeams` (`%betterTeams_name%`), dan `Jobs` (`%jobsr_user_jobs%`). Jika salah satu belum aktif, CelestiaUI otomatis menampilkan `-`.)*

### Asumsi Default yang Perlu Disesuaikan di `plugins/CelestiaUI/config.yml`
- `general.coins_currency: "coins"` — ubah jika nama file mata uang CoinsEngine berbeda (misal `gems` atau `tokens`).
- `links.squaremap`: `https://map.celestiaearth.net` — ganti dengan alamat web **Squaremap** servermu (tanpa garis miring di akhir). Format tautan otomatis memakai `?world={world}&zoom={zoom}&x={x}&z={z}` (diverifikasi dari source `jpenilla/squaremap`).
- `links.discord`, `links.store`, `links.vote`: ganti dengan tautan asli server.
- `map.world_mapping`: jika nama dunia di Squaremap berbeda dari nama folder Bukkit (misal `minecraft_overworld`), ubah pemetaannya di sini.
- `general.use_ui_sprite_icons: false` — sengaja default `false` agar pemain Java **tanpa** `CelestiaUI-Java-RP.zip` tidak melihat kotak kosong (`□`). Ubah ke `true` setelah pack Java aktif & diwajibkan di `ForcePack`.
- `general.java_canvas_ui: true` — mengaktifkan mode **Obsidian Card-Canvas** saat `use_ui_sprite_icons: true`. Ubah ke `false` untuk kembali ke tombol datar native `20px`.
- `general.java_custom_font: true` — mengaktifkan font piksel proporsional terisolasi (`celestiaearth:text` & `text_bold` dengan *drop shadow* halus) pada menu Java `1.21.11` (membutuhkan `CelestiaUI-Java-RP.zip` `v1.5.0`). Badge rank, bendera negara, & ikon koin (`U+E000..U+F8FF`) tetap memakai `minecraft:default` dengan warna asli dan pengukuran lebar Nautical v12 yang presisi.
- `general.use_server_pack_logo: false` — ubah ke `true` jika ingin menampilkan glyph logo `U+E700` milik pack utama `CelestiaEarth-Java-Nautical-v12-CoOwner.zip` di layar sambutan Java.
- `general.bedrock_tags` (`profile`, `menu`, `map`, `form`, `confirm` → `§b§c§e§p/m/w/f/k`): penanda isolasi `ui/server_form.json` (biarkan default kecuali diubah bersamaan di `.mcpack`).
- `profile.shift_right_click_inspect: true` — izinkan pemain `Shift + Klik Kanan` pemain lain untuk membuka `/profile` mereka (tetap patuh toggle privasi di `/csettings`; NPC diabaikan; `celestiaui.admin` bypass).
- `sounds.*` — aktif/nonaktifkan efek suara vanilla halus (`open`, `click`, `success`, `deny`, `toggle_on`, `toggle_off`) secara global; pemain tetap bisa mematikan sendiri di `/csettings`.
- `command_overrides` (`menu`, `rules`, `vote`, `map`, `guide`, `report`, `ranks`): **semua default `false`** agar tidak bentrok dengan Essentials, SuperbVote, DeluxeMenus, LuckPerms, atau `squaremap`. (Sekalipun diaktifkan, perintah berargumen seperti `/map fullrender` tetap diteruskan.)
- `report.discord_webhook`: default `enabled: false`. Jika diaktifkan, masukkan URL resmi `https://discord.com/api/webhooks/...` (dikirim secara **async** dengan `allowed_mentions` dimatikan agar tidak bisa ping `@everyone`). Semua laporan juga selalu dicatat di `plugins/CelestiaUI/reports.log` dan dikirim ke staf online ber-permission `celestiaui.report.notify` / `celestiaui.admin`.
- `top.boards`: default memakai placeholder **`ajLeaderboards`** (`%ajlb_lb_...%`). Jika plugin leaderboard belum terpasang atau berbeda, `/ctop` tidak crash — cukup ganti placeholder di `config.yml` (atau matikan `modules.top: false`).
- `rank.tiers` & `guide.topics`: sesuaikan nama tier, harga, keuntungan, dan isi panduan dengan grup LuckPerms & toko servermu.
- `modules.*`: setiap modul (14 modul) bisa dimatikan/nyalakan satu per satu.

Setelah mengedit `config.yml`, jalankan:
```text
/celestiaui reload
```

---

## 6. Daftar Perintah, Alias & Permission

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
| 7. Bilah Koordinat | `/coords` | `/koordinat` | `celestiaui.coords` | `true` (status per-pemain **MATI**) |
| 8. Pengaturan Pribadi | `/csettings` | `/pengaturan`, `/cset` | `celestiaui.settings` | `true` |
| 9. Panduan & Wiki | `/cguide` | `/panduan`, `/cwiki` | `celestiaui.guide` | `true` |
| 10. Hub Teleport & TPA | `/cteleport [nama]` | `/ctpa`, `/tphub` | `celestiaui.teleport` | `true` |
| 11. Laporan Pemain | `/creport [nama]` | `/lapor`, `/laporkan` | `celestiaui.report` (+ `.notify` `op`) | `true` |
| 11. Laporan Bug | `/cbug` | `/laporbug` | `celestiaui.report` | `true` |
| 12. Papan Peringkat | `/ctop` | `/peringkat`, `/cleaderboard` | `celestiaui.top` | `true` |
| 13. Daftar Rank | `/crank` | `/pangkat`, `/cranks` | `celestiaui.rank` | `true` |

---

## 7. Catatan Temuan Pack Utama (Jangan Diedit di Pack CelestiaUI)

Saat audit pack utama `CelestiaEarth-Java-Nautical-v12-CoOwner.zip`, ditemukan **2 codepoint duplikat bawaan** di `assets/minecraft/font/default.json` (biarkan saja atau rapikan terpisah di pack utama, CelestiaUI tidak menyentuhnya):
1. `U+10DA` (`coinshopclaimblocks` / `coinshopflytime`)
2. `U+E22C` (`toolskins` / `trophy`)

Selain itu, `items/player_head.json` di pack utama memperbesar `PLAYER_HEAD` sebesar `3.4×` jika memiliki `CustomModelData >= 1`. **CelestiaUI sengaja tidak memasang `CustomModelData`** pada `PLAYER_HEAD` di `/profile` agar kepala pemain tampil normal.

---

## 8. Checklist Uji Coba di Server

- [ ] **Startup:** Plugin aktif tanpa error di Paper `1.21.11`, cek `Floodgate` & `PlaceholderAPI`.
- [ ] **Java `/profile` & `/profile <pemain>`:** Kepala pemain normal (tidak raksasa `3.4×`), semua placeholder terisi (atau `-`), font asli Minecraft, tombol beda untuk diri sendiri vs pemain lain.
- [ ] **Java Modul 5:** Klik `Kirim Saldo` (uji angka negatif/huruf ditolak, angka valid kirim `/pay`), `Kirim Pesan` (uji karakter aneh disaring), `Minta TPA` (muncul konfirmasi `Ya, Kirim` / `Batal`).
- [ ] **Java `/welcome`:** Otomatis muncul 1× saat pemain baru masuk (jeda 4 detik setelah join agar aman dari prompt ForcePack), tidak muncul lagi saat relog.
- [ ] **Java `1.21.11` Card-Canvas (`v1.5.0`, dengan ForcePack + `use_ui_sprite_icons: true`):** Uji `/cmenu` (lembaran obsidian utuh tanpa celah 1px di tengah, 6 kartu ber-banner 3 kolom, 4 tab pil klik + `[×]`, pagination `< 1/3 >`, kursor tangan + tooltip saat hover, klik seluruh badan kartu), `/profile` (**Paspor**: hero banner aurora, crest kepala pemain `8×8` + titik status tanpa raksasa `3.4×`, 8 tile KPI berikon, & 6 kartu aksi banner 2×3), `/cmap`, `/welcome`, `/cvote`, `/cguide`, `/cteleport`, `/ctpa`, `/crank`, `/ctop`, `/crules`, `/changelog`, dan konfirmasi TPA (`Ya, Kirim` / `Batal`). Uji juga pada **GUI Scale 2, 3, dan 4** serta mode fallback (`java_canvas_ui: false` → tombol datar `20px`).
- [ ] **Java `/cmap`:** Koordinat, bioma, arah (`U/TL/T/TG/S/BD/B/BL`), jarak `Spawn`, `Buka Peta Web` (URL Squaremap), `Bagikan Koordinat` (suggest chat), `Simpan Lokasi Ini` (maks 3), dan `Hapus Titik Pribadi`.
- [ ] **Java & Bedrock `/coords`:** Default **MATI** saat baru masuk (tidak bentrok dengan ActionBar `AuraSkills`/`Jobs`), menyala/mati saat ketik `/coords` dan tersimpan antar login.
- [ ] **Bedrock (`v1.5.0` / pack `2.1.0`):** Buka `/cmenu`, `/cmap`, `/welcome`, `/cguide`, `/cteleport`, `/crank` — pastikan grid kartu **3 kolom** (2 kolom di HP sempit), banner pixel-art orisinal, aksen warna per kartu, **4 tab pil kanan atas (`Menu | Profil | Peta | Atur`) bisa diklik**, tombol `[×]` menutup form, dan bilah info bawah tampil rapi tanpa tab muncul ganda di dalam grid. Buka juga `/profile`, `/crules`, `/changelog`, `/ctop` (*split dashboard*), `/csettings`/`Kirim Saldo`/`Simpan Lokasi` (`CustomForm` + tombol kirim Emerald CTA), dan konfirmasi `Minta TPA` (modal ringkas tanpa tab) — pastikan font tetap *Mojangles* dan popup sistem / form plugin lain tidak berubah.
- [ ] **Interaksi & Pengaturan:** Uji `Shift + Klik Kanan` pemain lain, bilah tab klik di atas Java Dialog (`Menu | Profil | Peta | Atur`), ubah toggle di `/csettings` (koordinat, suara UI, privasi profil, pintasan TPA), serta uji tombol **`G`** / Pause Screen di Java (jika `CelestiaUI-Java-QuickActions-DP.zip` dipasang).
- [ ] **Modul lanjutan:** Uji `/cguide` (buka topik & tombol kembali), `/ctpa` (hub + pilih pemain online + `/ctpa <nama>`), `/creport` & `/cbug` (cek notifikasi staf, cooldown, `reports.log`, dan webhook Discord jika aktif), `/ctop` (pindah kategori & fallback), dan `/crank` (detail perk + tombol toko).
- [ ] **No-regression:** `TAB` scoreboard, boss bar, dan chest GUI lama tetap utuh.

---

## 9. Pemecahan Masalah & Rollback

- **Muncul kotak `□` atau spasi aneh di dialog Java:** Artinya `general.use_ui_sprite_icons` bernilai `true` tetapi pemain belum memuat `CelestiaUI-Java-RP.zip` versi terbaru. Pastikan pack aktif & diwajibkan di `ForcePack` dengan SHA-1 `acc8d24c071070155eb6c21006fc98dc1e6b08c7`, atau kembalikan `use_ui_sprite_icons: false` / `java_canvas_ui: false` lalu `/celestiaui reload`.
- **Bedrock masih menampilkan skin lama:** Pastikan `plugins/Geyser-Spigot/packs/CelestiaUI-Bedrock.mcpack` sudah ditimpa versi `2.1.0`, lalu restart Geyser/Paper (jika masih cache di klien, hapus cache pack di pengaturan Storage Minecraft Bedrock).
- **Placeholder muncul `-`:** Pastikan plugin terkait aktif dan ekspansi eCloud (Langkah 4) sudah diunduh, lalu `/papi reload`.
- **Tautan Squaremap membuka dunia yang salah:** Cek nama dunia di URL saat membuka Squaremap manual di browser, lalu sesuaikan `map.world_mapping` di `config.yml`.
- **Koin (`CoinsEngine`) muncul `-`:** Cocokkan `general.coins_currency` dengan nama file di `plugins/CoinsEngine/currencies/`.
- **Rollback penuh:** Hapus `plugins/CelestiaUI-1.5.0.jar`, `plugins/Geyser-Spigot/packs/CelestiaUI-Bedrock.mcpack`, `world/datapacks/CelestiaUI-Java-QuickActions-DP.zip` (jika dipasang), dan entri `CelestiaUI-Java-RP.zip` dari `ForcePack`, lalu restart server. Semua plugin dan pack lama langsung kembali seperti semula.
