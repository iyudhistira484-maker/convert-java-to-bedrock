# CelestiaUI (`v1.2.0`)

Plugin UI **100% non-inventory** modular untuk **CelestiaEarth** (Paper `1.21.11`, Java 21):
- **Java Edition:** Paper Dialog API (`1.21.7+`) — tanpa `Bukkit.createInventory`, tetap memakai font asli Minecraft `minecraft:default`.
- **Bedrock Edition:** Floodgate `SimpleForm` / `CustomForm` + addon `.mcpack` `ui/server_form.json` terisolasi (5 tag, tanpa menyentuh `popup_dialog.json` global) — tetap memakai font bawaan *Mojangles*.
- **Tema:** *Deep Jade & Cedar Atlas* (Deep Jade `#0E241E`, Cedar `#6B3F2E`, Warm Cream `#F3ECDC`, Sage-Brass `#C9BC9C`, Mint-Aqua `#6CE5C7`, Emerald CTA `#48C76E`).

## Modul & Perintah (14 Modul, 16 Perintah)
1. **Paspor Pemain** — `/profile [nama]` (`/profil`, `/p`) + `Shift + Klik Kanan` pemain
2. **Layar Sambutan** — first-join 1× + `/welcome` (`/sambutan`)
3. **Menu Cepat (`4×4`)** — `/cmenu` (`/menucepat`)
4. **Aturan, Vote & Pembaruan** — `/crules` (`/aturan`), `/cvote`, `/changelog` (`/pembaruan`)
5. **Input & Konfirmasi Cepat** — Kirim Saldo (`/pay`), Kirim Pesan (`/msg`), Minta TPA (`/tpa`)
6. **Peta Dunia (`squaremap`) & Titik Lokasi** — `/cmap` (`/lokasi`, `/waypoints`, maks 3 catatan pribadi)
7. **Bilah Koordinat Opsional** — `/coords` (`/koordinat`, default **MATI** per pemain)
8. **Pengaturan Pribadi** — `/csettings` (`/pengaturan`, `/cset` — koordinat, suara Atlas, privasi)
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

Hasil `.jar` berada di `CelestiaUI/build/libs/CelestiaUI-1.2.0.jar`. Workflow otomatis juga tersedia di `.github/workflows/build-celestiaui.yml` (menghasilkan artifact `CelestiaUI-jar` dan `CelestiaUI-bundle`). Panduan pemasangan lengkap ada di [`CARA-PASANG.md`](../CARA-PASANG.md).
