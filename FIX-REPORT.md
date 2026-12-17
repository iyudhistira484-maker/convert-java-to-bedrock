# FIX-REPORT.md — Perbaikan Pack WeaponsLegends (Java → Bedrock / Geyser)
Tanggal: 17 Desember 2026 · Branch: `arena/b966e568-convert-java-to-bedrock`

## 1. Ringkasan
Pack sumber (Java, pack_format 75, `generated (13).zip`) sudah dikonversi jadi
resource pack Bedrock + mapping Geyser pada sesi sebelumnya. Laporan "semuanya ga
muncul" ditelusuri: **isi pack konsisten dan valid** (audit 2146 attachable,
2146 geo/animasi, 2168 icon, mapping vs pack Java: 0 mismatch). Penyebab
munculnya tidak muncul di game paling mungkin: **deploy/config Geyser** (pack
lama tertinggal di server, `enable-custom-content` belum aktif, mapping belum
terganti, versi manifest yang membuat update tidak terpasang).

Perbaikan isi yang benar-benar ditemukan & dikerjakan: **20 item
MythicMobs/MMOItems yang di-spawn dengan CMD yang TIDAK ADA di pack lama**
(itulah yang di game terlihat "tidak pernah muncul untuk item tertentu").

## 2. Akar masalah per item (20 fix baru)

### 2.1 michael angel_dashes — drift CMD (10 item)
- Pack lama memetakan CMD `…76` (contoh `22235776`) → `wl:michael_angel_dashes_N`.
- `MythicMobs/Items/michael.yml` (archive 16 Des 16:36) memakai `Model: …77`
  (`22235777`, `22245777`, …) → **tidak ada di mapping → item tetap paper polos**.
- Fix: 10 entri mapping baru (`_mm`) + clone attachable + item BP + lang,
  geo/animasi/texture di-share dengan base.

### 2.2 flamos_scythe_shiny — CMD 2 (MythicMobs) vs 34 (pack)
- `flamos.yml` spawn `stone_sword:2`; pack hanya punya CMD 34 (item Java).
- Fix: entri `stone_sword CMD 2` → clone `wl:flamos_scythe_shiny_mm`.

### 2.3 scythe_reaper (reaper) — konversi model 3D penuh (2 item)
- `reaper.yml` spawn `stone_sword:2049/2050`; tidak ada model/attachable.
- Sumber model ADA: `generated/assets/reaper/models/reaper_model/scythe_reaper{,_shiny}.json`
  (31 elemen, texture `scythe_reaper.png` 64×64).
- Konversi dikerjakan ulang dengan aturan yang diverifikasi terhadap pack lama:
  origin bedrock = java_from − [8,8,8]; size = |to−from| (nol → 0.011);
  UV px = uv × (png / texture_size); rotasi sumbu/angle identik (origin rotasi
  di sekitar pusat kubus — keterbatasan format geo Bedrock).
- Hasil: `geometry.reaper_scythe_reaper` (31 bone), items3d, attachable,
  animasi identitas, icon = texture model.

### 2.4 null armor — item/generated (4 item)
- `null.yml` spawn `leather_helmet/chestplate/leggings/boots:2007`.
- Model Java = `item/generated` (icon 2D), texture per bagian 16×16
  (`null_armor/textures/null_*.png`) → di-pack jadi **icon flat** +
  entri mapping + item BP (icon tampil di inventory; dipakai = armor leather
  biasa berwarna, normal untuk item generated).

### 2.5 ENVY — Crossbow of Envious Whisper (MMOItems)
- `MMOItems/item/stick.yml` → `Model: 456789`; item Java-nya
  `sɪɴs ᴏғ ᴇɴᴠʏ ᴇᴠᴏ` (model multi-element, texture `ia:647-650` TIDAK ADA di
  pack sumber manapun → konversi 3D tidak mungkin).
- Fix: mapping `stick 456789` → `wl:crossbow_of_envious_whisper` **icon flat**
  memakai icon yang sudah ada: `minecraft_crossbow_of_envious_evo`
  (dengan `display_handheld:true, creative_category:equipment` seperti entri 9011).

### 2.6 monk_gauntlet_shiny / artificer_blaster_shiny (2 item)
- `stone_sword:2061/2063` ada di pack Java tapi TIDAK di mapping; model Java
  kedua item ini **tidak ada** (hanya model base).
- Fix: clone attachable base → `wl:monk_gauntlet_shiny`,
  `wl:artificer_blaster_shiny` (menampilkan tampilan base; texture shiny
  aslinya 64×64 sedangkan geo base 512×512 — swap texture akan merusak UV).

## 3. Perbaikan sistemik
- **Manifest versi RP & BP: `1.0.0` → `1.1.0`** — kalau versi tidak berubah,
  Minecraft/Geyser menganggap pack sudah terpasang dan mengabaikan file baru.
- **Geyser mcpack v3 tanpa `sounds/` + `textures/java/`** (17 MB lebih ringan;
  sounds hanya untuk bedrock client, `textures/java` tidak dipakai Geyser).
- Mapping final: **2194 entri** (dari 2174).

## 4. Tidak dikerjakan (dokumentasi supaya tidak hilang)
- **PS_EC shulker_shell (5) & LavaLord gold_nugget (2):** `Model:` ada di
  MythicMobs tapi model Java-nya tidak ada di pack sumber, di archive ItemsAdder
  (`archive-…163546Z`) juga tidak ada. Butuh pack sumber item asli.
- **flamos leather armor (3):** `assets/flamos/models/item/leather_*.json`
  tidak ada di pack sumber (hanya stone_sword).
- **wrath paper 551084/551085:** `Item-Model` tidak ada (nama item pakai `ia:3`).
- **ENVY 3D & lostassets 84/85 & model `*_icon_*` (123 coal CMD):** texture
  sumber tidak ditemukan di pack manapun.
- **UV geos lama:** ditemukan pola mencurigakan (north face menunjuk strip v=0
  di texture) pada 3 sampel — konfirmasi butuh test render in-game; TIDAK diubah
  agar tidak merusak 2152 model yang sudah bekerja (audit tersedia di
  `tools/` bila perlu iterasi lanjutan).
- **Auto-bake pose:** tidak dikerjakan; 2152 animasi terkonversi identitas dan
  pose awal sudah benar (kalibrasi kosong). `docs/java_display_transforms.json`
  tersedia bila pose perlu disesuaikan per item.

## 5. Verifikasi otomatis (jalankan `python3 tools/fix_pack.py`)
- 2194 entri mapping: icon ada di `item_texture.json` + file PNG ada ✓
- Setiap mapping punya item BP `wl:*` ✓
- Attachable punya geo (`geometry.*` ada) + `textures/items3d` PNG ada ✓
- 3 arsip zip diuji integritas (`testzip` OK) ✓

## 6. File hasil
| File | Isi |
|---|---|
| `WeaponsLegends_Geyser_v3.mcpack` | RP untuk server Geyser (10.816 file, tanpa sounds/java) |
| `WeaponsLegends_RP_v2.mcpack` | RP Bedrock penuh (13.729 file, dengan sounds) |
| `WeaponsLegends_v2.mcaddon` | RP + BP (15.928 file) |
| `weaponslegends_v2.json` | mapping Geyser 2194 entri |
| `CARA-PASANG-FIX.txt` | instruksi pasang (baca ini dulu) |
| `tools/fix_pack.py` | script rebuild (repo) |
