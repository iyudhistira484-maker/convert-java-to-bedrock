# CelestiaUI

Suite non-inventory modular untuk **CelestiaEarth**, Paper **1.21.11**, **Java 21**, dengan Dialog Paper dan form Floodgate. Bahasa UI Indonesia, tema **Astral Sea & Warm Oak Atlas**.

> Status: [build GitHub Actions berhasil](https://github.com/iyudhistira484-maker/convert-java-to-bedrock/actions/runs/50219339161) — compile, pengujian Gradle, dan validasi aset lulus. [Unduh artifact JAR](https://github.com/iyudhistira484-maker/convert-java-to-bedrock/actions/runs/50219339161/artifacts/17192991146). Java/javac/Gradle tidak tersedia di sandbox; suite ZIP lokal tetap source/pack tanpa JAR. Belum diuji live: gunakan server staging sebelum produksi.

## Build

```sh
gradle clean build --no-daemon
```

Hasil: `build/libs/CelestiaUI.jar`. Workflow repo: `.github/workflows/build-celestiaui.yml` (Gradle 8.14.3, Temurin 21). API server `compileOnly`, tanpa shading.

## Struktur

```text
net.celestiaearth.ui
  CelestiaUI             lifecycle, config async, command, routing, cooldown
  Safety                 validasi murni angka/pesan/nama/URL/arah
  Screen                 data layar dan tombol
  bridge/
    JavaDialogs          renderer Dialog Paper + callback input
    BedrockBridge        kontrak tanpa class optional
    FloodgateBridge      satu-satunya import Floodgate/Cumulus
    PlaceholderBridge    kontrak placeholder
    PapiBridge           satu-satunya import PlaceholderAPI
  module/
    ProfileModule        profil sendiri/orang lain
    WelcomeModule        sambutan dengan PDC pending/seen
    QuickMenuModule      delapan pintasan configurable
    InformationModule    aturan, vote, pembaruan
    InputModule          pay/msg/TPA, validasi ulang saat submit
    MapModule            posisi, jarak, link squaremap, saran berbagi
    CoordinatesModule    ActionBar opt-in, satu task bersama
```

Semua UI/command dispatch kembali ke main thread. Config dibaca di executor single-thread dan ditukar di main thread setelah validasi dasar; task diperbarui saat reload. State cooldown/task dibersihkan pada quit; task Bukkit dibatalkan ketika plugin disable. Tidak ada file/network lookup eksplisit untuk profil offline atau skin di main thread.

API opsional diisolasi dan hanya bridge plugin aktif yang dibuat. Data ekonomi/rank/tim/klaim/progres memakai PlaceholderAPI dan fallback, bukan penulisan data pihak ketiga. SkinsRestorer tetap berwenang atas skin; renderer hanya mengambil profil yang sudah tersedia pada pemain daring.

## Aturan keamanan

- Tidak ada inventory, scoreboard, shader, atau bypass permission konsol.
- Nama target harus ada di cache server; transaksi hanya ke pemain lain yang daring dan terlihat.
- Prefix Floodgate dibaca dari API.
- Nominal memakai BigDecimal dan batas config; tidak menerima NaN/eksponen/negatif/kontrol.
- Pesan bersih, terbatas panjang, tidak kosong; command tidak multibaris.
- Cooldown minimal 500 ms, callback sekali pakai; Java callback berlaku 2 menit.
- PAPI/pesan pemain tidak di-deserialize sebagai MiniMessage. MiniMessage hanya untuk format ActionBar milik admin.
- Intercept `/menu`, `/rules`, `/vote`, `/map` default OFF.

## Dokumen dan pack

Baca [`../CARA-PASANG.md`](../CARA-PASANG.md) untuk instalasi, config, PAPI, ForcePack, Geyser, privasi squaremap, dan rollback.

Baca [`../docs/VERIFIKASI-CELESTIAUI.md`](../docs/VERIFIKASI-CELESTIAUI.md) untuk bukti pemeriksaan source, batas runtime, dan checklist penerimaan.

- Bedrock: `../dist/CelestiaUI-Bedrock.mcpack`
- Java opsional: `../dist/CelestiaUI-Java-RP.zip`
- Preview ilustratif: `../celestiaui-preview.png`

**Peringatan Java RP:** override widget/button mengubah tombol menu vanilla juga. Font teks Minecraft tidak diubah oleh kedua pack.

## Validasi aset

Dari root repo:

```sh
python -m pip install pillow pyyaml
python tools/build_assets.py
python tools/validate.py
```

Generator memakai grid integer, sprite original 24×24 / crest 16×16, palette terbatas, metadata nine-slice, dan NEAREST. Preview memakai alfabet bitmap original khusus PNG; tidak ada file font custom dalam pack.

Pengujian `SafetyTest` adalah JUnit untuk validator murni. JSON/YAML/PNG/ZIP validation bukan pengganti build Gradle atau uji renderer klien.
