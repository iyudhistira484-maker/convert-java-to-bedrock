# Versi **Geyser** (untuk server Java + Geyser/Floodgate)

Kalau pack ini mau dipasang **di server** dan dipakai pemain Bedrock yang masuk lewat
**Geyser**, maka yang dipakai **bukan** `.mcaddon`/behavior pack, tapi:

| File | Taruh di |
|---|---|
| `dist/geyser/packs/WeaponsLegends_Geyser.mcpack` | `plugins/Geyser-Spigot/packs/` |
| `dist/geyser/custom_mappings/weaponslegends.json` | `plugins/Geyser-Spigot/custom_mappings/` |

Sekalian, `dist/WeaponsLegends_Geyser.zip` sudah berisi keduanya + panduan teks, tinggal ekstrak.

> Kenapa bukan `.mcaddon`? Geyser **tidak menerima behavior pack** — Geyser mendaftarkan item
> custom-nya sendiri lewat file `custom_mappings`. Jadi untuk server cukup **resource pack**
> (isi visual) + **mapping** (yang memberi tahu Geyser: item Java material X dengan
> `custom_model_data` N = item Bedrock `wl:...`).

---

## Langkah pasang (Paper/Spigot)

1. **Resource pack**
   ```
   plugins/Geyser-Spigot/packs/WeaponsLegends_Geyser.mcpack
   ```
   Penting: Geyser **hanya membaca file** `.zip`/`.mcpack` di folder `packs`.
   Kalau diekstrak jadi folder, Geyser mengabaikannya.

2. **Mapping**
   ```
   plugins/Geyser-Spigot/custom_mappings/weaponslegends.json
   ```
   Folder `custom_mappings` dibuat Geyser sendiri waktu pertama kali dijalankan.

3. **Aktifkan custom content** di `plugins/Geyser-Spigot/config.yml`
   ```yaml
   enable-custom-content: true      # di config baru ada di bawah bagian gameplay:
   ```

4. **Restart server** (mapping hanya dibaca saat Geyser start, tidak bisa reload).

5. Pemain Bedrock **relog**. Item yang mereka terima dari MMOItems / MythicMobs sekarang tampil
   sebagai item Bedrock `wl:<nama_item>` lengkap dengan ikon + model 3D di tangan.

Lokasi folder untuk platform lain:
* Velocity → `plugins/Geyser-Velocity/packs` + `custom_mappings`
* Fabric/NeoForge → `config/Geyser-Fabric/packs` + `config/Geyser-Fabric/custom_mappings`
* Standalone → `packs/` + `custom_mappings/` di samping `Geyser-Standalone.jar`

Kalau server pakai proxy (Velocity/BungeeCord), pasang di **proxy**, bukan di backend.

---

## Isinya

| Bagian | Jumlah |
|---|---|
| Resource pack Geyser | 11,2 MB (ikon + atlas + geometry + attachable, tanpa tekstur mentah Java & suara → ringan buat download pemain) |
| Item yang dimapping | **2.174** item `wl:*` |
| Model 3D (attachable) | **2.152** |
| Basis Java | 28 jenis base item (`leather_horse_armor`, `paper`, `coal`, `stone_sword`, `stick`, …) |

Contoh isi mapping:

```json
{
  "format_version": 2,
  "items": {
    "minecraft:diamond_axe": [
      {
        "type": "legacy",
        "custom_model_data": 1,
        "bedrock_identifier": "wl:wrath",
        "display_name": "ᴅᴏᴏᴍʙʀɪɴɢᴇʀ ᴀхᴇ",
        "bedrock_options": { "icon": "wrath", "display_handheld": true, "creative_category": "equipment" }
      }
    ]
  }
}
```

* `display_handheld: true` untuk senjata/tool → Bedrock memegangnya seperti pedang/kapak.
* `creative_category: "equipment"` hanya untuk senjata supaya menu creative tidak berat.
* `icon` = key di `textures/item_texture.json` di dalam pack.

---

## Geyser versi lama (di bawah 2.9.3 / build < 1062)

Geyser lama belum mengenal `format_version: 2`. Pakai file pengganti:

```
dist/geyser/opsional/weaponslegends_v1_geyser_lama.json
```

Caranya: **pindahkan** file itu ke `custom_mappings/` lalu **hapus/rename**
`weaponslegends.json` supaya tidak dobel. Isi item-nya sama (2.174 item).

---

## Yang perlu diketahui (batas Geyser/Bedrock)

1. **Armor tidak bisa dipakai di badan.** Di pack Java, armor custom memakai
   `leather_horse_armor` + `custom_model_data`. Bedrock tidak bisa "menempel" model ke armor
   dari item legacy; player Bedrock hanya melihat item + ikonnya di tangan.
   (Armor Bedrock butuh komponen `minecraft:equippable` / item model 1.21.4+, sedangkan data
   MMOItems kamu masih format `custom_model_data` lama.)
2. **Suara custom tidak ikut terpicu.** Geyser tidak menerjemahkan event suara custom plugin
   Java; pemain Bedrock dengar suara vanilla. (File suara tetap ada di versi `.mcaddon`.)
3. **Ability/skill/stat tetap Java.** MMOItems/MythicMobs/MythicLib jalan di server — pemain
   Bedrock tetap dapat efeknya, karena efeknya dihitung server.
4. **Item efek/VFX** (2.152-an model ModelEngine) tetap dimapping supaya ikonnya benar kalau
   dipakai sebagai item, tapi efek partikel/animasi runtime-nya tidak jalan di Bedrock.
5. **Pack harus cocok versi.** Kalau Bedrock pemain jauh lebih lama dari pack, Geyser bisa
   menolak/kosong. Pastikan app Bedrock versi terbaru.
6. Ukuran 11 MB diunduh sekali per pemain waktu join; kalau terasa berat, bisa dipisah
   per-namespace (mis. hanya `wrath`, `reaper`, `paladin`) — bilang saja, nanti saya buatkan
   versi ringkasnya.

---

## Kalau item masih salah posisi di tangan

Model 3D di Bedrock **tidak** memakai `display` transform Java — Bedrock punya ruang
tangan sendiri (bone `rightItem`), dan offset-nya tidak didokumentasikan. Karena itu
pack ini punya alat kalibrasi kecil:

1. `dist/kalibrasi/WeaponsLegends_KALIBRASI.mcpack` → `plugins/Geyser-Spigot/packs/`
2. `dist/kalibrasi/kalibrasi.json` → `plugins/Geyser-Spigot/custom_mappings/`
3. Restart, lalu:
   ```bash
   # Java 1.20.5+
   /give <nama> paper[minecraft:custom_model_data=9990]   # penanda sumbu, tanpa animasi
   /give <nama> paper[minecraft:custom_model_data=9991]   # penanda + pose hasil konversi
   # Java lama
   /give <nama> paper{CustomModelData:9990}
   ```
4. Screenshot sambil memegang keduanya di **F5** (orang ke-3) dan **F1** (kamera tangan).

Penanda itu artinya: kotak **putih** = titik asal bone (tangan), batang **merah** = sumbu +X,
**hijau** = +Y, **biru** = +Z, panjang 7 px (7/16 blok) — jadi arah dan skala ruang tangan
kelihatan langsung dari gambar. Dari situ angka `tools/hold_pose.json` disetel
(`rot`, `pos`, `scale` per first/third person) dan seluruh 2.174 item ikut berubah,
tanpa perlu ubah kode.

### Cek struktur otomatis

```bash
python tools/verify_bedrock.py /tmp/wlgeyser /tmp/wlbuild
```
Yang diperiksa: geometry (format, identifier unik, `binding` di bone root, cube & UV
di dalam atlas), attachable (material/tekstur/geometry/animasi/render-controller
benar-benar ada di pack), animasi (nama bone cocok dengan geometry, rotation/position/scale
valid & finite), item_texture (semua ikon ada filenya), mapping Geyser (identifier unik,
tidak dobel, ikon ada), manifest, dan integritas zip.

Status sekarang: pose memakai nilai awal dari converter lain
(third person `rot [90,0,0] pos [0,6,-10]`, first person `rot [-60,123,170] pos [-8,7.5,-5]`)
dan **belum diverifikasi di client**.

---

## Build ulang versi Geyser

```bash
./tools/build.sh /tmp/java/x /tmp/arch/x /tmp/wlgeyser geyser
# hasil: /tmp/wlgeyser/geyser/{packs,custom_mappings,opsional}
```

Untuk versi client (`.mcaddon` biasa, tanpa Geyser):

```bash
./tools/build.sh /tmp/java/x /tmp/arch/x /tmp/wlbuild bedrock
```

Opsi tambahan kalau mau pack Geyser ikut memuat tekstur mentah/suara:
`--keep-source-textures` dan `--keep-sounds`.
