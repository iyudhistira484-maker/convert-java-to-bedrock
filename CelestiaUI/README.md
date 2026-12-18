# CelestiaUI (`v2.0.0`)

Plugin UI **100% non-inventory** modular untuk **CelestiaEarth** (Paper `1.21.11`, Java 21):
- **Tema `v2.0.0` (*Warm Charcoal & Brass*):** Overhaul visual total — dasar charcoal-obsidian hangat `#11100E`, header `#151311`, kartu `#181613`, border tipis seragam `#2E2923` (tanpa border neon pelangi), teks ivory `#F3EFE8`, muted `#9A9184`, dan **satu** aksen brass/emas lembut `#B8863B`/`#DDA654` khusus tab aktif, kartu unggulan, & CTA utama. Dilengkapi 5 banner pixel-art desaturasi 1:1 (termasuk peta dunia orisinal) yang menyatu mulus ke dasar kartu.
- **Java Edition (`1.21.11`):** Paper Dialog API — tanpa `Bukkit.createInventory`, tanpa mod, & tanpa core shader. Saat `use_ui_sprite_icons: true` + `java_canvas_ui: true` (dengan `CelestiaUI-Java-RP.zip` via **ForcePack**), seluruh layar menu/info/konfirmasi dirender sebagai **Card-Canvas lebar `576px`** (di-tile `≤256×256`, kartu `170×96`, *split dashboard* 24 baris, paspor `/profile` 8 KPI + 6 aksi *flush*, modal konfirmasi `408×148`). Memakai font bitmap piksel proporsional terisolasi `celestiaearth:text` & `text_bold` (tidak menimpa `minecraft:default`, sehingga badge rank, bendera negara, & ikon pack server tetap utuh). Jika pack belum aktif, otomatis kembali ke tombol datar native.
- **Bedrock Edition:** Floodgate `SimpleForm` / `CustomForm` + addon `.mcpack` `ui/server_form.json` terisolasi (`2.2.0`, diperlebar menjadi `max_size [540, 316]`, kartu `158×106`, tanpa menyentuh `popup_dialog.json` global) — tetap memakai font bawaan *Mojangles*.

## Modul & Perintah (15 Modul, 17 Perintah)
1. **Paspor Pemain** — `/profile [nama]` (`/profil`, `/p`) + `Shift + Klik Kanan` pemain
2. **Layar Sambutan** — first-join 1× + `/welcome` (`/sambutan`)
3. **Menu Cepat (18 Kartu / 3 Halaman)** — `/cmenu` (`/menucepat`)
4. **Aturan, Vote & Pembaruan** — `/crules` (`/aturan`), `/cvote`, `/changelog` (`/pembaruan`)
5. **Input & Konfirmasi Cepat** — Kirim Saldo (`/pay`), Kirim Pesan (`/msg`), Minta TPA (`/tpa`)
6. **Peta Dunia (`squaremap`) & Titik Lokasi** — `/cmap` (`/lokasi`, `/waypoints`, maks 3 catatan pribadi)
7. **Bilah Koordinat Opsional** — `/coords` (`/koordinat`, default **MATI** per pemain)
8. **Pengaturan Pribadi** — `/csettings` (`/pengaturan`, `/cset` — koordinat, suara UI, privasi)
9. **Panduan & Wiki Cepat** — `/cguide` (`/panduan`, `/cwiki`, multi-topik)
10. **Hub Teleportasi & TPA** — `/cteleport [nama]` (`/ctpa`, `/tphub`, daftar pemain online berhalaman)
11. **Laporan Pemain & Bug** — `/creport [nama]` (`/lapor`), `/cbug` (`/laporbug`, log `reports.log` + opsional Discord webhook async)
12. **Papan Peringkat (6 Board)** — `/ctop` (`/peringkat`, `/cleaderboard`, berbasis PlaceholderAPI / `ajLeaderboards`)
13. **Daftar Rank & Keuntungan (6 Rank Asli)** — `/crank` (`/pangkat`, `/cranks`, `Member`–`King`, `/coinshopranks` & `/store`)
14. **Earth RTP Native** — `/cearthrtp` (`/ertp`, `/earthwarp`, menggantikan kartu RTP di `/cmenu`; Hal 1: 6 benua via `betterrtp location <id>` + cooldown LuckPerms `1m`; Hal 2: Mining, Nether, The End + pintasan `/earthrtp` & `/rtp`)
15. **Admin** — `/celestiaui reload` (`/cui`)

## Build
Pastikan **Java 21** dan **Gradle 8.12.1+** terpasang:

```bash
cd CelestiaUI
gradle build
```

Hasil `.jar` berada di `CelestiaUI/build/libs/CelestiaUI-2.0.0.jar`. Workflow otomatis tersedia di `.github/workflows/build-celestiaui.yml` (menghasilkan artifact `CelestiaUI-jar` dan `CelestiaUI-bundle`). Panduan pemasangan & pemecahan masalah lengkap (termasuk `ForcePack` + `ItemsAdder`) ada di [`CARA-PASANG.md`](../CARA-PASANG.md).
