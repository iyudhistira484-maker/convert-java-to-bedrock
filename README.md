# Weapons Legends — Konversi Java → Bedrock (`.mcpack`)

Hasil konversi **texture pack "Weapons Legends" versi Java** (`ganerate (11).zip` / identik dengan
`generated (13).zip`) menjadi add-on **Minecraft Bedrock**, ditambah bahan plugin dari
`archive-2026-12-16T163625Z.tar.gz` (MMOItems, MythicMobs, MythicLib, ModelEngine).

Semua bahan mentah Java dipakai ulang apa adanya: tekstur asli, model 3D asli, dan file suara asli.
Tidak ada tekstur yang digambar ulang, jadi hasilnya visual sama dengan Java.

> **Mau dipasang di server (pemain Bedrock masuk lewat Geyser)?**
> Pakai **`dist/geyser/`** — bukan `.mcaddon`. Panduannya: **[GEYSER.md](GEYSER.md)**.
> Ringkasnya: `packs/WeaponsLegends_Geyser.mcpack` → `plugins/Geyser-Spigot/packs/`,
> `custom_mappings/weaponslegends.json` → `plugins/Geyser-Spigot/custom_mappings/`,
> set `enable-custom-content: true`, restart.

---

## 1. File yang dipakai (folder `dist/`)

| File | Isi | Pakai untuk |
|---|---|---|
| **`WeaponsLegends.mcaddon`** | RP + BP sekaligus | main sendiri / Realms / world Bedrock murni |
| `WeaponsLegends_BP.mcpack` | 2.174 item custom `wl:*` + fungsi `/function` | dipasangkan dengan RP |
| **`WeaponsLegends_Geyser.zip`** | pack Geyser lengkap (pack + mapping + panduan + alat kalibrasi) | **server Java + Geyser** → lihat [GEYSER.md](GEYSER.md) |
| `geyser/packs/WeaponsLegends_Geyser.mcpack` | resource pack ringan 11,2 MB | folder `packs/` Geyser (sekaligus bisa dipakai sebagai RP-only) |
| `geyser/custom_mappings/weaponslegends.json` | mapping Java CMD → item Bedrock (2.174 item) | folder `custom_mappings/` Geyser |
| `geyser/opsional/…v1…json` | mapping format lama | hanya untuk Geyser < 2.9.3 |
| `galeri_ikon.html` | galeri semua ikon + id item, ada kolom pencarian | cek visual & cari id item |
| `daftar_senjata.csv` | 144 senjata + id Bedrock + model Java asal | daftar senjata |
| `daftar_item.csv` | 2.215 item lengkap | referensi |
| `conversion_report.json` | laporan teknis per item | audit/debug |

> `.mcpack` = zip 1 pack, `.mcaddon` = zip berisi RP + BP (Minecraft langsung memasang keduanya).

---

## 2. Cara install

**Android**
1. Salin `WeaponsLegends.mcaddon` ke HP.
2. Buka file itu (pilih *Open with → Minecraft*). Minecraft otomatis mengimpor RP + BP.
3. Masuk world → **Settings → Resource Packs** aktifkan *Weapons Legends (Bedrock)*,
   lalu **Settings → Behavior Packs** aktifkan *Weapons Legends Items (Bedrock)*.
   (Untuk efek ke semua world: **Settings → Global Resources**.)

**Windows / Bedrock PC**
1. Double click `WeaponsLegends.mcaddon`, atau copy folder pack ke
   `%localappdata%\Packages\Microsoft.MinecraftUWP_8wekyb3d8bbwe\LocalState\games\com.mojang\`
   (`resource_packs` dan `behavior_packs`).
2. Aktifkan seperti langkah 3 di atas.

**iOS / iPadOS** — buka file `.mcaddon` dari Files → *Share → Minecraft*.

Kalau item muncul tapi tanpa model 3D di tangan, pastikan **BP juga aktif** (item custom ada di BP,
model 3D-nya di RP).

---

## 3. Cara memakai di dalam game

```
/function wl/senjata        # kasih semua 144 senjata ke pemain
/function wl/semua_item     # kasih semua 2.174 item (senjata + efek/kosmetik)
/give @s wl:<id>            # kasih satu item, id lihat galeri_ikon.html / daftar_senjata.csv
```

Contoh: `/give @s wl:reaper_ancient_sky_scythe 1`, `/give @s wl:archer_bow 1`.

Item juga muncul di Creative Inventory (kategori *Equipment*) dan bisa dipakai di Survival/Survival
server karena semuanya item custom resmi Bedrock (bukan reskin command).

---

## 4. Isi konversi

| Bagian | Java | Bedrock | Status |
|---|---|---|---|
| Tekstur PNG | 2.639 file | 2.620 tekstur disalin utuh (nama & isi identik, folder `textures/java/<namespace>/…`) | 100 % |
| Ikon item | dirender dari model 3D | 2.174 ikon 64×64 hasil render model asli | baru, bukan tebakan |
| Model 3D item | 2.155 model Blockbench | 2.152 geometry Bedrock + atlas UV per item | ≈ 100 % bentuk |
| Item custom | custom-model-data (CMD) | 2.174 item `wl:*` + icon + nama + durability/damage | dipetakan (client: BP item, server: Geyser mapping) |
| Suara | 292 file `.ogg` + 28 `sounds.json` | 292 ogg + 258 `sound_definitions` (`wl.<namespace>.<nama>`) | 100 % file |
| Nama item | MMOItems / nama model | 33 nama resmi dari MMOItems (`WRATH`, `GREED`, …), sisanya dari nama model | sebagian |
| Partikel, shader, animasi skill, GUI/font | ada di Java | tidak ada padanan di Bedrock | tidak bisa |

Angka diambil dari `conversion_report.json` (build terakhir lolos validator: 0 masalah).

---

## 5. Bagian yang memang tidak bisa 100 % di Bedrock

Ini batas platform, bukan batas konversi:

1. **Logika plugin.** MMOItems/MythicLib/MythicMobs (ability, cooldown, stat, skill, drop, lore MiniMessage)
   itu plugin server Java. Bedrock tidak punya custom-model-data, ability, atau stat seperti itu —
   yang dipindah adalah **tampilan**: ikon, model 3D, nama, damage, durability, dan suara.
2. **Animasi ModelEngine** (bone animation, VFX partikel, trail, beam) tidak bisa dijalankan Bedrock
   karena Bedrock hanya punya animasi bone statis di resource pack, bukan runtime seperti ModelEngine.
3. **Emissive/optifine & shader** tidak punya padanan; tekstur `_e` tetap ikut tersalin tapi tidak menyala.
4. **Ikon animasi** (Java `.mcmeta`) menjadi statis; Bedrock tidak mendukung ikon item animasi.
5. **Pose tangan.** Geometry dibuat dalam ruang model Java (terpusat di 0,0,0). Kalau sudut pegang
   suatu senjata kurang pas di tangan, edit `animations/<id>.animation.json`
   (isi `rotation` / `position` / `scale`). Nilai `display` asli dari model Java ada di
   `WeaponsLegends_RP/docs/java_display_transforms.json` supaya bisa disalin langsung.
6. **59 item tidak diikutkan** karena di Java pun hanya menunjuk model vanilla tanpa tekstur custom
   (`item/bow`, `item/coal`, dst.) — tidak ada yang perlu dikonversi.

---

## 6. Struktur resource pack hasil konversi

```
WeaponsLegends_RP/
├── manifest.json, pack_icon.png
├── attachables/<id>.json          # model 3D dipegang pemain
├── models/entity/<id>.geo.json    # geometry Bedrock hasil konversi model Java
├── animations/<id>.animation.json # pose tangan (bisa diatur)
├── render_controllers/            # 1 controller dipakai semua item
├── textures/
│   ├── items/<id>.png             # ikon inventory hasil render 3D
│   ├── items3d/<id>.png           # atlas tekstur untuk geometry
│   ├── java/<namespace>/…         # SEMUA tekstur asli Java
│   └── item_texture.json
├── sounds/ (java/… + sound_definitions.json)
├── texts/en_US.lang
└── docs/java_display_transforms.json

WeaponsLegends_BP/
├── manifest.json (dependency ke RP)
├── items/<id>.json                # 2.174 item custom
├── functions/wl_senjata.mcfunction, wl_semua_item.mcfunction
└── texts/en_US.lang
```

---

## 7. Build ulang / ubah-ubah

Butuh Python 3 + `pillow numpy pyyaml`.

```bash
pip install pillow numpy pyyaml
# ekstrak dulu generated (11).zip dan archive-...tar.gz
./tools/build.sh /tmp/java/x /tmp/arch/x dist
```

| File | Fungsi |
|---|---|
| `tools/convert.py` | pipeline utama (katalog item → ikon → geometry → pack) |
| `tools/wl_core.py` | pembaca resource pack Java (model, atlas `ia:N`, tekstur, suara) |
| `tools/pngtool.py` | pembaca PNG tahan-CRC (pack Java ini men-obfuscate CRC & Adler-32, Pillow menolak) |
| `tools/wl_render.py` | renderer software: model 3D Java → ikon inventory |
| `tools/wl_geometry.py` | konverter model Java → geometry Bedrock + pengepak atlas UV |
| `tools/wl_geo_render.py` | render geometry Bedrock untuk verifikasi visual |
| `tools/validate.py` | validator pack (JSON, ikon, geometry, sound, attachable) |

Tips: mau ikon lebih besar? `--icon-size 128` (default 64).
Mau beberapa item saja saat uji coba? Ubah `WEAPON_WORDS`/filter di `convert.py`.

---

## 8. Catatan tentang sumber

* `ganerate (11).zip` (Drive, 21,7 MB) — sama persis ukurannya dengan `generated (13).zip` di repo;
  isinya resource pack Java (`pack_format` 75, overlay ModelEngine + ItemsAdder).
* `archive-2026-12-16T163625Z.tar.gz` (upload terbaru, 26,9 MB) — `ModelEngine/`, `MMOItems/`,
  `MythicMobs/`, `MythicLib/`; dipakai untuk nama item (MMOItems), daftar material + `custom-model-data`,
  dan pengecekan model ModelEngine.
* Pack Java ini meng-obfuscate CRC32 & Adler-32 setiap PNG (proteksi pack). Isi pikselnya utuh dan
  dibaca ulang oleh `tools/pngtool.py`, jadi tekstur tetap keluar 100 % (tidak ada yang korup/bolong).
