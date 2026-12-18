# Skill: Minecraft Crossplay GUI (Anti-AI-Slop)

Panduan aturan wajib untuk membuat UI non-inventory **Java (Paper Dialog API)** + **Bedrock (Floodgate `SimpleForm` / `CustomForm` + JSON UI `.mcpack`)** agar hasilnya terasa seperti UI Minecraft buatan studio/artist — bukan dashboard web/SaaS buatan AI.

---

## 1. Aturan Ikon & Aset Asli
- **JANGAN** menggambar ulang ikon item Minecraft standar menggunakan Python/PIL atau AI image generator.
- **Java Edition:** gunakan `ItemStack` vanilla (`Material.*`) atau referensi `assets/minecraft/textures/item/*` agar mengikuti tekstur asli (dan otomatis kompatibel dengan resource pack pemain).
- **Bedrock Edition:** gunakan path tekstur vanilla bawaan client lewat `FormImage.Type.PATH` (`textures/items/*`, `textures/blocks/*`, `textures/ui/*`) tanpa menyalin file PNG milik Mojang ke dalam `.mcpack`.
- **Verifikasi path resmi** (nama file tekstur & struktur `server_form.json`) ke repo `Mojang/bedrock-samples` sebelum menulis kode — jangan menebak nama file (beberapa item berbeda antara Java dan Bedrock, mis. compass/clock/bundle/shield).
- Hanya buat sprite pixel-art custom untuk elemen yang **tidak ada di vanilla**: panel 9-slice, tombol, frame header/ribbon, divider tipis, dan badge/crest server.
- **Wajib font asli Minecraft (in-game):** seluruh teks **Java** tetap memakai `minecraft:default` bawaan (jangan memasukkan `.ttf` font teks custom atau menimpa provider teks di `default.json`; file `assets/celestiaearth/font/ui.json` jika dibuat hanya boleh untuk sprite/ikon bitmap, bukan huruf/teks), dan seluruh teks **Bedrock** tetap memakai font bawaan *Mojangles* (tanpa `font_type` custom dan tanpa menimpa `.ttf` vanilla).

## 2. Aturan Pixel Art Strict (Sprite Custom)
- Gunakan **grid integer konsisten**: `16x16` untuk ikon custom kecil, `18x18` atau `24x24` (atau `20x20`) untuk base panel/tombol 9-slice.
- **DILARANG mixels** (mencampur ukuran pixel berbeda dalam satu sprite atau panel UI).
- **DILARANG** anti-aliasing, Gaussian blur, radial glow, atau drop shadow halus pada sprite pixel art.
- Semua scaling wajib **`NEAREST` (nearest-neighbor)** dengan kelipatan bilangan bulat (`2x`, `3x`, `4x`).
- Batasi palet **8–16 warna** per set UI dengan **hue-shifting** (shadow sedikit lebih dingin, highlight sedikit lebih hangat — hindari sekadar menurunkan brightness ke hitam/abu-abu).
- Panel & tombol wajib memakai:
  - Sudut tangga pixel (**pixel chamfer 1–2px**), bukan lengkungan halus.
  - **Outer outline** gelap `1px` tajam.
  - **Bevel `1px`** (sisi atas/kiri sedikit lebih terang, sisi bawah/kanan sedikit lebih gelap).
  - Bayangan tombol/teks keras `1px` tanpa blur (opsional).
- **Wajib 9-slice** agar tekstur tidak melar/gepeng:
  - **Bedrock:** sertakan file JSON sidecar di sebelah PNG (mis. `textures/ui/<nama>.json`) berisi `nineslice_size` dan `base_size`.
  - **Java (1.20.2+ / 1.21.x):** untuk override sprite `textures/gui/sprites/widget/button*.png`, sertakan `.png.mcmeta` dengan `gui.scaling.type = "nine_slice"` yang sesuai ukuran sprite.

## 3. Larangan Anti-AI-Slop (Khusus Minecraft)
- **DILARANG** gaya dashboard web/SaaS:
  - Sudut bulat besar (`rounded_rectangle` radius besar seperti CSS `border-radius: 16–20px`).
  - Gradient neon cyan/biru-ungu atau glow berlebihan.
  - Glassmorphism, backdrop blur buatan pada kartu, atau shadow lembut mengambang.
  - Pill badge berlebihan dan dekorasi teks emoji Unicode sembarangan.
- **DILARANG** mengisi layout dengan grid kartu stat identik yang monoton; bangun **hierarki visual jelas**: 1 focal area (header + avatar/identitas), kelompok data ringkas (maks. 2–3 grup), serta pembedaan jelas antara tombol aksi primer dan sekunder.
- **DILARANG** menggambar elemen palsu di mockup preview yang tidak benar-benar bisa dirender oleh engine target (Paper Dialog API / Bedrock `server_form`). Jika elemen visual membutuhkan resource pack opsional (mis. tombol gelap Java atau kotak card via bitmap font), tandai secara eksplisit dan tetap sediakan tampilan fallback tanpa RP.
- **Mockup preview (`PNG`):**
  - Khusus untuk **gambar preview PNG**, gunakan font pixel yang menyerupai font Minecraft (jika tersedia) tanpa menyalin/menyertakan file font berhak cipta Mojang ke dalam resource pack, dan nyatakan dengan jelas bahwa gambar adalah **mockup ilustratif**, bukan screenshot live client.
  - Tampilkan perbandingan jujur **Java vs Bedrock** (tanpa menyembunyikan struktur vertikal Paper Dialog atau keterbatasan layout).
  - Selalu periksa visual hasil render akhir untuk memastikan tidak ada teks terpotong, tumpang tindih, kontras rendah, atau glyph kotak.

## 4. Aturan Teknis Engine
- **Java (Paper Dialog API, 1.21.7+):**
  - 100% non-inventory — **dilarang** memakai `Bukkit.createInventory` / `Inventory`.
  - Verifikasi signature API resmi dari `docs.papermc.io` / `jd.papermc.io` (`Dialog.create`, `DialogBase`, `DialogBody.item`, `DialogBody.plainMessage`, `DialogType.multiAction`, `ActionButton`, `DialogAction.staticAction`, `Audience#showDialog`).
  - Tombol yang membutuhkan argumen dari pemain (seperti `/pay <nama> <nominal>` dan `/msg <nama> <pesan>`) wajib memakai `ClickEvent.suggestCommand` (atau `DialogInput`), **bukan** `runCommand` tanpa argumen.
  - Cantumkan peringatan jelas bila menyertakan override `widget/button.png` karena sprite tersebut juga mengubah tombol menu vanilla (Pause/Options) saat resource pack aktif.
- **Bedrock (Floodgate + JSON UI `server_form.json`):**
  - Isolasi skin hanya pada form bertag `#title_text` unik tak terlihat (mis. `§6§a§p§f`); form Bedrock dari plugin lain wajib tetap tampil vanilla.
  - Gunakan `modifications` (`insert_back`) pada `main_screen_content.controls` + `server_form_factory` (`long_form`), dan sembunyikan panel vanilla `long_form` hanya saat tag cocok.
  - Setiap kontrol/label yang membaca `#title_text` atau `#form_text` **wajib** memiliki `bindings` eksplisit.
  - Setiap operasi `replace` di `modifications` **wajib** menyertakan `"array_name": "controls"`.
  - Jangan mengarang binding JSON UI yang tidak ada; untuk aksi yang butuh input (`/pay`, `/msg`) di Bedrock, buka `CustomForm` singkat.
  - `manifest.json` wajib `format_version: 2` dengan UUID v4 unik yang valid.

## 5. Validasi Wajib Sebelum Selesai
- Semua nama file/folder di dalam ZIP & `.mcpack` wajib **plain ASCII** (aman untuk Pterodactyl/Linux).
- Validasi sintaks semua file `JSON`, `YAML`, `PNG` (dimensi, mode RGBA/RGB, non-corrupt), dan isi arsip `ZIP`/`.mcpack`.
- Pastikan setiap path tekstur yang direferensikan di JSON UI benar-benar ada di dalam `.mcpack` (atau merupakan path vanilla valid).
- Jika `javac`/Gradle tersedia, compile dan pastikan sukses; jika tidak tersedia, nyatakan jujur dan sertakan workflow GitHub Actions yang siap build `.jar`.

## 6. Guardrails Anti-Bentrok Khusus `CelestiaEarth`
Berdasarkan audit pack server (`CelestiaEarth-Java-Nautical-v12-CoOwner.zip` & `PremiumSetup-Bedrock-Nautical-v12-CoOwner.mcpack`):

- **Jangan timpa file Java berikut:**
  - `assets/minecraft/font/default.json` (959 provider, 957 codepoint unik). Gunakan font terpisah (mis. `assets/celestiaearth/font/ui.json`). Jika terpaksa menambah ke `default.json`, hanya gunakan blok kosong `U+E800..U+F1FF` (di dalam celah `U+E715..U+F272`).
  - `assets/minecraft/items/player_head.json` — `CustomModelData >= 1` sudah dipakai untuk skala kepala `3,4x` (`models/player_head_1.json`). Di Paper Dialog API, pakai `PLAYER_HEAD` **tanpa `CustomModelData`** agar menggunakan `fallback` kepala normal.
  - `assets/minecraft/items/paper.json` (271 entry, threshold `2001..110007`). Jika terpaksa menambah, mulai `> 120000`.
  - `assets/minecraft/textures/gui/sprites/boss_bar/white_background.png` & `white_progress.png` (dipakai HUD boss bar atas).
  - `assets/minecraft/textures/gui/sprites/container/slot_highlight_back.png` & `slot_highlight_front.png`.
- **Jangan timpa file Bedrock berikut:**
  - `ui/hud_screen.json` (trigger `U+E710`), `ui/scoreboards.json` (trigger `U+E701`), `ui/chest_screen.json`, `ui/data_driven_container_screen.json`.
  - `font/glyph_E1.png`–`glyph_E7.png`, `glyph_F2.png`, `glyph_F4.png`–`glyph_F8.png`. Jika butuh glyph baru, pakai `glyph_E8`–`EF` atau `glyph_F0`–`F1`.
  - Pack baru cukup menambahkan **`ui/server_form.json`** (belum ada di pack server) dengan tag `#title_text` unik (mis. `§b§c§e§p` / `§b§c§e§m`).
- **Pakai ulang aset existing (jangan gambar ulang/salin ulang):**
  - Logo `CELESTIA EARTH` (`U+E700` / `U+E701`, `240x74`), ikon HUD `U+E711`–`U+E714` (`world`, `claim`, `clock`, `separator`), 41 prefix rank/level (`member`, `knight`, `paladin`, `lord`, `duke`, `king`, staff, `one`–`twentyfour`), 51 `textures/guis/icons/*`, 151 `nationtags`, 101 `tags`.
- **Jangan menduplikasi chest GUI yang sudah ada:**
  - `Shop`, `Auction`, `Coinshop`, `Minepacks`, `Crates`, `Kits`, `Jobs`, `Codex`, `Tags`, `Nationtags`, `Settings`, `Ranks`, `Skills`, `Quests`, `DailyQuests`, `Teams`, `ServerGuide`, `EarthRTP`, `Warps`, `PlayerWarps`, `Leaderboards`, `Lottery`, `Rewards`, `Cosmetics`, `Toolskins`, `Weaponskins`.
- **Hindari bentrok command:**
  - Semua command opsional (`/menu`, `/rules`, `/vote`, `/changelog`) wajib bisa di-enable/disable dan diubah aliasnya di `config.yml` agar tidak menabrak `Essentials`, `SuperbVote`, atau `DeluxeMenus`.
- **Catatan tema aktif `CelestiaEarth` (`Obsidian Multi — Modern Dark`, v1.3.0+):**
  - Atas konfirmasi eksplisit pemilik server, tema aktif memakai gaya *modern dark*: kanvas obsidian `#0B1018`, border tipis `#222E40`, aksen multi-warna per kartu (Emerald `#4ADE80`, Sky Blue `#60A5FA`, Amber `#F59E0B`, Slate `#94A3B8`), kartu 3 kolom dengan 4 banner pixel-art orisinal di Bedrock, tab pil kanan atas + `[×]`, dan tombol datar obsidian `1px` + bilah tab klik di Java.
  - **Aturan orisinalitas:** Terinspirasi komposisi layout modern dark diperbolehkan, tetapi **DILARANG** menyalin aset, tekstur, kode, atau branding plugin komersial mana pun (termasuk LocoUI) secara verbatim. Tetap gunakan font bawaan Minecraft (`minecraft:default` / *Mojangles*).

