# CelestiaUI (`v3.0.6`)

Plugin UI **100% non-inventory** modular untuk **CelestiaEarth** (Paper `1.21.11`, Java 21):
- **Tema (`v3.0.0`–`v3.0.6`, *Minecraft Ore UI Dark*):** Basis visual bergaya resmi Mojang / The Hive — panel & tile 3D *beveled* batu gelap (`#0F0F10` ink, `#2B2C2E` canvas, `#313233` header/footer, `#3B3D40` tile dengan *lip* 3px, `#202123` *well*), **satu** tombol CTA emerald `#3C8527` per layar (tanpa tombol `BUKA` berulang atau banner gunung prosedural), tata letak **asymmetric hub** (hero kiri dengan peta asli `earthrtp.png` / logo server + `2×4` tile horizontal kanan) untuk `/cmenu` & `/cearthrtp`, serta **font native `minecraft:default` (Mojangles)** di Java & Bedrock. `v3.0.6` memperbaiki grid Bedrock dengan dimensi eksplisit tanpa memaksa ukuran kontrol; `/cmenu` dan aksi Paspor ditata menjadi dua kolom dengan ruang teks lebih baik.
- **Java Edition (`1.21.11`):** Paper Dialog API — tanpa `Bukkit.createInventory`, tanpa mod, & tanpa core shader. Saat `use_ui_sprite_icons: true` + `java_canvas_ui: true` (dengan `CelestiaUI-Java-RP.zip` via **ForcePack**), 17 layar menu/info/konfirmasi dirender sebagai **Ore UI Canvas `576px`** (di-tile `≤256×256`, `638` glyph canvas, masking *backdrop* `#0F0F10` untuk outline putih `FocusableTextWidget`, serta hitbox penuh per baris tile). Ikon & peta Nautical v12 direferensikan langsung via path font `"minecraft:..."` tanpa menyalin PNG berbayar ke repo, dipadukan `10` ikon orisinal `16×16` bergaris tepi `#000000` (termasuk 6 ikon benua unik).
- **Bedrock Edition:** Floodgate `SimpleForm` / `CustomForm` + addon `.mcpack` `ui/server_form.json` terisolasi (`3.0.6`, *Ore UI Dark* tile horizontal `166×48` dengan chevron, tanpa bar `BUKA` atau banner gunung, tanpa menyentuh `popup_dialog.json` global) — memakai font bawaan *Mojangles*. Polish `v3.0.6`: grid `/cmenu` dan aksi Paspor memakai dua kolom eksplisit; ukuran grid dibiarkan dihitung otomatis oleh Bedrock agar kolom tidak runtuh, dan kartu aksi profil diberi lebar teks tambahan.

## Modul & Perintah (15 Modul, 17 Perintah)
1. **Profil Pemain** — `/profile [nama]` (`/profil`, `/p`) + `Shift + Klik Kanan` pemain (8 KPI mikro-ikon + 6 tombol aksi horizontal)
2. **Layar Sambutan** — first-join 1× + `/welcome` (`/sambutan`)
3. **Menu Utama (18 Pintasan / 2 Halaman Asimetris `1+8`)** — `/cmenu` (`/menucepat`)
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

Hasil `.jar` berada di `CelestiaUI/build/libs/CelestiaUI-3.0.6.jar`. Workflow otomatis tersedia di `.github/workflows/build-celestiaui.yml` (menghasilkan artifact `CelestiaUI-jar` dan `CelestiaUI-bundle`). Panduan pemasangan & pemecahan masalah lengkap ada di [`CARA-PASANG.md`](../CARA-PASANG.md).
