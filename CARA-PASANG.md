# Panduan Pemasangan & Konfigurasi CelestiaUI

**CelestiaUI** adalah suite UI **100% non-inventory** (tanpa chest GUI / `Bukkit.createInventory`) untuk server **CelestiaEarth** (**Paper `1.21.11`**, Java 21):
- **Java Edition:** Paper Dialog API (`1.21.7+`), teks **100% Bahasa Indonesia**, tetap memakai **font asli Minecraft (`minecraft:default`)**.
- **Bedrock Edition:** Floodgate `SimpleForm` / `CustomForm` + addon `.mcpack` (`ui/server_form.json`, manifest `2.0.0`) terisolasi, tetap memakai **font bawaan *Mojangles***.
- **Tema:** *Obsidian Multi — Modern Dark* (kanvas Obsidian `#0B1018`, border tipis `#222E40`, aksen multi-warna per kartu: Emerald `#4ADE80`, Sky Blue `#60A5FA`, Amber `#F59E0B`, Slate `#94A3B8` — terinspirasi komposisi menu modern dark, **100% aset & kode orisinal CelestiaEarth**).
- **Aman untuk aset lama:** Tidak menimpa `TAB` scoreboard, 26 chest GUI lama, `font/default.json`, `items/player_head.json`, `items/paper.json`, `boss_bar/white_*`, `container/slot_highlight_*`, maupun `ui/{hud_screen,scoreboards,chest_screen,data_driven_container_screen}.json`.

---

## 1. Daftar File Deliverable

| File | Fungsi | Wajib? |
|---|---|---|
| `CelestiaUI/` | Source code plugin (Gradle Kotlin DSL, Java 21, Paper `1.21.11`) | Wajib (di-build jadi `.jar`) |
| `.github/workflows/build-celestiaui.yml` | Workflow GitHub Actions untuk compile `.jar` otomatis | Opsional (sangat disarankan) |
| `dist/CelestiaUI-Bedrock.mcpack` | Skin JSON UI `ui/server_form.json` (`2.0.0`) — kartu 3 kolom + 4 banner pixel-art orisinal + 4 tab pil klik + `[×]` + *split dashboard* + `CustomForm` + konfirmasi (`65` entri, `37` PNG, `27.561 B`, SHA-1: `a4a736caa3c379e0de4ff94249280aec8f649521`) | Sangat disarankan untuk Bedrock |
| `dist/CelestiaUI-Java-RP.zip` | Pack opsional MC `1.21.11` (format `75`) untuk tombol datar obsidian `1px`, input field, & 15 ikon bitmap `celestiaearth:ui` (`37` entri, `12.703 B`, SHA-1: `2085c18361615b87145a3fd4fdae1be1b2492727`) | Opsional (plugin tetap jalan tanpa ini) |
| `dist/CelestiaUI-Java-QuickActions-DP.zip` | Datapack opsional Java `1.21.9–1.21.11` (format `88–94`) untuk pintasan **`3×3` tombol `G` (Quick Actions)** & **Pause Screen** (`5` entri, `2.227 B`, SHA-1: `b067204e935c3c8d24a7ed26913ec87b008e9fad`) | Opsional (khusus Java `1.21.9+`) |
| `tools/build_celestia_packs.py` | Script Python (Pillow) untuk mem-build ulang semua `.mcpack`/`.zip` pack & preview | Untuk developer/admin |
| `celestiaui-preview.png` | Mockup ilustratif `1920×1080` (bukan screenshot server) | Referensi visual |
| `celestiaui-preview-realistic.png` | Simulasi 1:1 memakai PNG asli pack (bukan screenshot server) | Referensi visual |

> **Catatan tampilan Java vs Bedrock:** Di **Bedrock**, `ui/server_form.json` (`2.0.0`) merender lembaran penuh obsidian (`94% × 90%`, maks `412×224`, min `284×172`), judul/subjudul kiri atas, **4 tab pil klik** (`Menu | Profil | Peta | Atur`) + tombol `[×]` kanan atas, dan **grid kartu 3 kolom** (otomatis 2 kolom di layar HP sempit) dengan 4 banner pemandangan pixel-art orisinal, aksen warna per kartu (Emerald/Sky/Amber/Slate), tombol `BUKA`, & bilah info bawah untuk layar menu/peta (`§b§c§e§m`/`§b§c§e§w`); sementara layar baca/statistik (`/profile`, `/crules`, `/changelog`, `/cguide` topik, `/ctop`, `/crank` detail, `/ctpa` daftar) memakai **split dashboard** (`56%` teks kiri + daftar aksi beraksen kanan, `§b§c§e§p`). Di **Java `1.21.11`**, Paper Dialog API tetap memakai latar blur vanilla (tanpa bingkai kotak luar, tinggi tombol tetap `20px`, tanpa kartu banner tinggi atau kursor bebas); `CelestiaUI` menambahkan **bilah tab navigasi klik** (`Menu | Profil | Peta | Atur`) di atas dialog, palet MiniMessage multi-warna, serta tombol datar obsidian `1px` (`widget/button*`), kolom teks (`widget/text_field*`), dan **15 ikon sprite bitmap** opsional (`assets/celestiaearth/font/ui.json`, `U+E801..U+E80F`) lewat `CelestiaUI-Java-RP.zip`.

---

## 2. Langkah 1 — Build & Pasang Plugin (`CelestiaUI-1.3.0.jar`)

### Opsi A: Lewat GitHub Actions (Otomatis)
1. Buka tab **Actions** di repository GitHub ini.
2. Pilih workflow **Build CelestiaUI** → klik **Run workflow** (atau otomatis jalan saat push ke `CelestiaUI/**` / `dist/**`).
3. Setelah selesai (centang hijau), unduh:
   - **`CelestiaUI-jar`** (hanya `CelestiaUI-1.3.0.jar`), atau
   - **`CelestiaUI-bundle`** (paket lengkap berisi `.jar`, `.mcpack`, `Java-RP.zip`, `Java-QuickActions-DP.zip`, `CARA-PASANG.md`, dan `SHA1SUMS.txt`).

### Opsi B: Compile Lokal (Butuh Java 21 + Gradle 8.12.1+)
```bash
cd CelestiaUI
gradle build
```
File hasil build berada di: `CelestiaUI/build/libs/CelestiaUI-1.3.0.jar`.

### Pemasangan ke Server
1. Unggah `CelestiaUI-1.3.0.jar` ke folder `plugins/` di server Paper `1.21.11` (hapus versi lama seperti `1.0.0`–`1.2.0` jika ada).
2. Jika upgrade dari `v1.2.0`, **perbarui juga ketiga file pack** (`CelestiaUI-Bedrock.mcpack`, `CelestiaUI-Java-RP.zip`, `CelestiaUI-Java-QuickActions-DP.zip`) karena tema & SHA-1 berubah (manifest Bedrock naik ke `2.0.0` agar klien otomatis unduh ulang). Backup `plugins/CelestiaUI/config.yml` lalu regen/perbarui warna hex ke palet Obsidian Multi (dan salin URL/opsi servermu).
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
4. **Isolasi otomatis (5 tag):** `CelestiaUI-Bedrock.mcpack` **hanya** menambah `ui/server_form.json` (versi manifest `2.0.0`, `min_engine_version [1,21,70]`) tanpa menyentuh `popup_dialog.json` global (sehingga popup sistem Minecraft tetap 100% aman):
   - `§b§c§e§p` — *Split dashboard* (`56%` teks kiri + daftar aksi beraksen kanan + 4 tab pil): `/profile`, `/crules`, `/changelog`, `/cguide` topik, `/ctop`, `/crank` detail, `/ctpa` daftar pemain, & kelola titik pribadi
   - `§b§c§e§m` — *Grid kartu 3 kolom* (+ 4 tab pil + bilah info bawah): `/cmenu`, `/welcome`, `/cvote`, `/cguide`, `/cteleport`, `/crank`
   - `§b§c§e§w` — *Grid kartu 3 kolom* (+ 4 tab pil + ringkasan koordinat bawah): `/cmap`
   - `§b§c§e§f` — `CustomForm` obsidian (Kirim Saldo, Kirim Pesan, Simpan Lokasi, `/csettings`, `/creport`, `/cbug` — tombol kirim Emerald CTA + scrollbar tipis)
   - `§b§c§e§k` — Konfirmasi ringkas obsidian + garis aksen amber atas, tanpa tab (Minta TPA)
   Form dari plugin lain tetap memakai tampilan standar.
5. Restart server / proxy Geyser, lalu uji masuk dari akun Bedrock.

---

## 4. Langkah 3 — Pasang Resource Pack Java via ForcePack (Opsional)

> **Catatan penting:** `CelestiaUI-Java-RP.zip` bersifat **opsional** dan **tidak** menyertakan `.ttf`/`.otf` atau mengubah `font/default.json`, sehingga font teks asli Minecraft (`minecraft:default`) dan semua glyph pack utama (`U+E100..U+F8FF`) tetap utuh. Ikon pixel-art disimpan terpisah di namespace `assets/celestiaearth/font/ui.json` (khusus sprite bitmap `U+E801..U+E80F`, celah kosong tanpa bentrok).

1. Unggah `dist/CelestiaUI-Java-RP.zip` ke host HTTPS langsung (direct download URL) yang sama dengan pack utama `CelestiaEarth-Java-Nautical-v12-CoOwner.zip`.
2. Gunakan hash **SHA-1** berikut (atau verifikasi ulang dengan `sha1sum dist/CelestiaUI-Java-RP.zip`):
   ```text
   2085c18361615b87145a3fd4fdae1be1b2492727
   ```
3. Pada `plugins/ForcePack/config.yml`, tambahkan sebagai **pack tambahan** (di atas pack utama agar `widget/button*` aktif — atau gunakan `packs:` / multi-pack MC `1.20.3+`):
   ```yaml
   # Contoh potongan konfigurasi ForcePack (sesuaikan format config ForcePack versi servermu)
   Server:
     packs:
       - url: "https://cdn.celestiaearth.net/CelestiaEarth-Java-Nautical-v12-CoOwner.zip"
         hash: "<SHA1_PACK_UTAMA>"
       - url: "https://cdn.celestiaearth.net/CelestiaUI-Java-RP.zip"
         hash: "2085c18361615b87145a3fd4fdae1be1b2492727"
   ```
   *(Catatan: `CelestiaUI-Java-RP.zip` memakai `pack_format: 75`, `min_format: 75`, `max_format: 75` khusus Minecraft Java `1.21.11`.)*
4. Setelah pack aktif di ForcePack (dan diwajibkan untuk pemain Java), buka `plugins/CelestiaUI/config.yml`, ubah `general.use_ui_sprite_icons: true`, lalu jalankan `/celestiaui reload` agar 14 ikon pixel-art + pembatas garis halus bitmap (`U+E801..U+E80F`) muncul di Java Dialog.
5. Reload ForcePack (atau restart server) lalu cek di klien Java `1.21.11` bahwa tombol dialog berubah menjadi gaya *Obsidian Multi (Modern Dark)*.

### 4b. Pasang Datapack Tombol `G` & Pause Screen Java (Opsional)
Agar pemain Java `1.21.11` bisa membuka pintasan `CelestiaEarth` lewat tombol **`G` (Quick Actions)** atau **Pause Screen**:
1. Salin `dist/CelestiaUI-Java-QuickActions-DP.zip` ke folder datapack dunia utama server (biasanya `world/datapacks/`).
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
- `general.use_ui_sprite_icons: false` — sengaja default `false` agar pemain Java **tanpa** `CelestiaUI-Java-RP.zip` tidak melihat kotak kosong (`□`). Ubah ke `true` setelah pack Java aktif di `ForcePack`.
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
- [ ] **Java `/cmenu`, `/crules`, `/cvote`, `/changelog`:** Semua tombol membuka menu lama (`/skills`, `/jobs`, `/shop`, dll.) atau tautan HTTPS dengan benar.
- [ ] **Java `/cmap`:** Koordinat, bioma, arah (`U/TL/T/TG/S/BD/B/BL`), jarak `Spawn`, `Buka Peta Web` (URL Squaremap), `Bagikan Koordinat` (suggest chat), `Simpan Lokasi Ini` (maks 3), dan `Hapus Titik Pribadi`.
- [ ] **Java & Bedrock `/coords`:** Default **MATI** saat baru masuk (tidak bentrok dengan ActionBar `AuraSkills`/`Jobs`), menyala/mati saat ketik `/coords` dan tersimpan antar login.
- [ ] **Bedrock (`v1.3.0` / pack `2.0.0`):** Buka `/cmenu`, `/cmap`, `/welcome`, `/cguide`, `/cteleport`, `/crank` — pastikan grid kartu **3 kolom** (2 kolom di HP sempit), banner pixel-art orisinal, aksen warna per kartu, **4 tab pil kanan atas (`Menu | Profil | Peta | Atur`) bisa diklik**, tombol `[×]` menutup form, dan bilah info bawah tampil rapi tanpa tab muncul ganda di dalam grid. Buka juga `/profile`, `/crules`, `/changelog`, `/ctop` (*split dashboard*), `/csettings`/`Kirim Saldo`/`Simpan Lokasi` (`CustomForm` + tombol kirim Emerald CTA), dan konfirmasi `Minta TPA` (modal ringkas tanpa tab) — pastikan font tetap *Mojangles* dan popup sistem / form plugin lain tidak berubah.
- [ ] **Interaksi & Pengaturan:** Uji `Shift + Klik Kanan` pemain lain, bilah tab klik di atas Java Dialog (`Menu | Profil | Peta | Atur`), ubah toggle di `/csettings` (koordinat, suara UI, privasi profil, pintasan TPA), serta uji tombol **`G`** / Pause Screen di Java (jika `CelestiaUI-Java-QuickActions-DP.zip` dipasang).
- [ ] **Modul lanjutan:** Uji `/cguide` (buka topik & tombol kembali), `/ctpa` (hub + pilih pemain online + `/ctpa <nama>`), `/creport` & `/cbug` (cek notifikasi staf, cooldown, `reports.log`, dan webhook Discord jika aktif), `/ctop` (pindah kategori & fallback), dan `/crank` (detail perk + tombol toko).
- [ ] **No-regression:** `TAB` scoreboard, boss bar, dan chest GUI lama tetap utuh.

---

## 9. Pemecahan Masalah & Rollback

- **Muncul kotak `□` di dialog Java:** Artinya `general.use_ui_sprite_icons` bernilai `true` tetapi pemain belum memuat `CelestiaUI-Java-RP.zip`. Pastikan pack aktif di `ForcePack` dengan SHA-1 terbaru, atau kembalikan `use_ui_sprite_icons: false` lalu `/celestiaui reload`.
- **Bedrock masih menampilkan skin lama:** Pastikan `plugins/Geyser-Spigot/packs/CelestiaUI-Bedrock.mcpack` sudah ditimpa versi `2.0.0`, lalu restart Geyser/Paper (jika masih cache di klien, hapus cache pack di pengaturan Storage Minecraft Bedrock).
- **Placeholder muncul `-`:** Pastikan plugin terkait aktif dan ekspansi eCloud (Langkah 4) sudah diunduh, lalu `/papi reload`.
- **Tautan Squaremap membuka dunia yang salah:** Cek nama dunia di URL saat membuka Squaremap manual di browser, lalu sesuaikan `map.world_mapping` di `config.yml`.
- **Koin (`CoinsEngine`) muncul `-`:** Cocokkan `general.coins_currency` dengan nama file di `plugins/CoinsEngine/currencies/`.
- **Rollback penuh:** Hapus `plugins/CelestiaUI-1.3.0.jar`, `plugins/Geyser-Spigot/packs/CelestiaUI-Bedrock.mcpack`, `world/datapacks/CelestiaUI-Java-QuickActions-DP.zip` (jika dipasang), dan entri `CelestiaUI-Java-RP.zip` dari `ForcePack`, lalu restart server. Semua plugin dan pack lama langsung kembali seperti semula.
