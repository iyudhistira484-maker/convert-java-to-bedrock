# CelestiaUI (`v1.4.2`)

Plugin UI **100% non-inventory** modular untuk **CelestiaEarth** (Paper `1.21.11`, Java 21):
- **Java Edition (`1.21.11`):** Paper Dialog API — tanpa `Bukkit.createInventory`, tanpa mod, & tanpa core shader. Saat `use_ui_sprite_icons: true` + `java_canvas_ui: true` (dengan `CelestiaUI-Java-RP.zip` via **ForcePack**), 16 layar menu/info/konfirmasi dirender sebagai **Obsidian Card-Canvas** (`plain_message` + bitmap font `celestiaearth:canvas` + `celestiaearth:space`): bingkai penuh obsidian, kartu **3 kolom ber-banner pixel-art orisinal**, 4 tab pil klik + `[×]` di kanan atas, bilah info bawah + pagination, & *split dashboard* — seluruh teks tetap memakai font asli Minecraft `minecraft:default`. Jika pack belum aktif, otomatis kembali ke tombol datar native (`20px`). 5 layar input (`/pay`, `/msg`, tambah titik, `/csettings`, `/creport`) memakai widget `DialogInput` native.
- **Bedrock Edition:** Floodgate `SimpleForm` / `CustomForm` + addon `.mcpack` `ui/server_form.json` terisolasi (`2.0.2`, 5 tag, tanpa menyentuh `popup_dialog.json` global) — kartu **3 kolom ber-banner pixel-art orisinal**, 4 tab pil klik + `[×]` di kanan atas, bilah info bawah, & layout *split dashboard* — tetap memakai font bawaan *Mojangles*.
- **Tema:** *Obsidian Multi — Modern Dark* (Obsidian `#0B1018`, Border `#222E40`, aksen multi-warna per kartu: Emerald `#4ADE80`, Sky Blue `#60A5FA`, Amber `#F59E0B`, Slate `#94A3B8` — 100% aset orisinal CelestiaEarth).

## Modul & Perintah (14 Modul, 16 Perintah)
1. **Paspor Pemain** — `/profile [nama]` (`/profil`, `/p`) + `Shift + Klik Kanan` pemain
2. **Layar Sambutan** — first-join 1× + `/welcome` (`/sambutan`)
3. **Menu Cepat (`4×4`)** — `/cmenu` (`/menucepat`)
4. **Aturan, Vote & Pembaruan** — `/crules` (`/aturan`), `/cvote`, `/changelog` (`/pembaruan`)
5. **Input & Konfirmasi Cepat** — Kirim Saldo (`/pay`), Kirim Pesan (`/msg`), Minta TPA (`/tpa`)
6. **Peta Dunia (`squaremap`) & Titik Lokasi** — `/cmap` (`/lokasi`, `/waypoints`, maks 3 catatan pribadi)
7. **Bilah Koordinat Opsional** — `/coords` (`/koordinat`, default **MATI** per pemain)
8. **Pengaturan Pribadi** — `/csettings` (`/pengaturan`, `/cset` — koordinat, suara UI, privasi)
9. **Panduan & Wiki Cepat** — `/cguide` (`/panduan`, `/cwiki`, multi-topik)
10. **Hub Teleportasi & TPA** — `/cteleport [nama]` (`/ctpa`, `/tphub`, daftar pemain online berhalaman)
11. **Laporan Pemain & Bug** — `/creport [nama]` (`/lapor`), `/cbug` (`/laporbug`, log `reports.log` + opsional Discord webhook async)
12. **Papan Peringkat** — `/ctop` (`/peringkat`, `/cleaderboard`, berbasis PlaceholderAPI / `ajLeaderboards`)
13. **Daftar Rank & Keuntungan** — `/crank` (`/pangkat`, `/cranks`, 100% configurable)
14. **Admin** — `/celestiaui reload` (`/cui`)

## Build
Pastikan **Java 21** dan **Gradle 8.12.1+** terpasang:

```bash
cd CelestiaUI
gradle build
```

Hasil `.jar` berada di `CelestiaUI/build/libs/CelestiaUI-1.4.2.jar`. Workflow otomatis juga tersedia di `.github/workflows/build-celestiaui.yml` (menghasilkan artifact `CelestiaUI-jar` dan `CelestiaUI-bundle`). Panduan pemasangan lengkap ada di [`CARA-PASANG.md`](../CARA-PASANG.md).
