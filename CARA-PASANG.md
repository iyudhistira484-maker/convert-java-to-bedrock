# CelestiaUI — panduan pasang CelestiaEarth

## Status penyerahan — baca dahulu

**Build GitHub Actions berhasil pada 18 Desember 2026.** Compile Java 21, pengujian Gradle, validasi aset, dan unggah artifact semuanya sukses pada commit `a5ba14e3f69e27d78677e2032fdf12c28526bae5`.

- [Build berhasil](https://github.com/iyudhistira484-maker/convert-java-to-bedrock/actions/runs/50219339161)
- [Unduh artifact CelestiaUI berisi JAR](https://github.com/iyudhistira484-maker/convert-java-to-bedrock/actions/runs/50219339161/artifacts/17192991146) — login GitHub mungkin diperlukan; ekstrak artifact dan ambil `CelestiaUI/build/libs/CelestiaUI.jar`.

`java`, `javac`, dan `gradle` tetap tidak tersedia secara lokal. Unduhan artifact ke sandbox dibatasi jaringan, sehingga `CelestiaUI-Suite.zip` di repo **tetap paket source/pack tanpa JAR**. Ambil JAR dari artifact GitHub, bukan dari suite source. Uji live belum dilakukan.

Validasi lokal memeriksa sintaks, berkas, referensi aset, batas anti-bentrok, dan arsip. Ini **bukan** uji server Paper atau renderer Bedrock. Dua pack Nautical asli tidak tersedia dalam checkout; audit bentrok mengikuti daftar berkas yang diberikan, bukan perbandingan byte dengan pack asli.

## 1. Isi paket

| Lokasi | Kegunaan |
|---|---|
| `CelestiaUI/` | Project Gradle Kotlin DSL, Java 21, tujuh modul, bridge terisolasi, pengujian sanitasi |
| `.github/workflows/build-celestiaui.yml` | Compile dan unit test; unggah `CelestiaUI.jar` beserta pack |
| `dist/CelestiaUI-Bedrock.mcpack` | Addon form CelestiaUI untuk Geyser |
| `dist/CelestiaUI-Java-RP.zip` | Addon tombol opsional untuk ForcePack, format 75.0 |
| `celestiaui-preview.png` | Ilustrasi 1920×1080, **bukan screenshot klien** |
| `packs/` | Sumber resource pack yang dapat diedit |
| `tools/build_assets.py` | Pembuat sprite original dan preview, tanpa unduhan aset |
| `tools/validate.py` | Pemeriksaan struktur offline |
| `docs/VERIFIKASI-CELESTIAUI.md` | Sumber teknis, batas verifikasi, dan daftar uji live |

## 2. Build JAR

1. Simpan/push perubahan **branch sesi ini** ke GitHub. Workflow berjalan saat ada perubahan project, pack, atau tools; tidak perlu membuat branch lain.
2. Buka **Actions → Build CelestiaUI**. Bisa memakai **Run workflow** dan memilih branch yang berisi perubahan ini.
3. Pastikan langkah `gradle -p CelestiaUI clean build --no-daemon` dan validasi Python berhasil.
4. Unduh artifact bernama **CelestiaUI**, ekstrak, ambil `CelestiaUI.jar`.
5. Bila build gagal, **jangan lanjut ke produksi**. Baca log dependency/compile/test terlebih dahulu. Dependency Maven telah berhasil di-resolve dalam build CI di atas; resolusi lokal sandbox tetap tidak tersedia.

Build manual di mesin yang punya Java 21 dan Gradle 8.14.3:

```sh
gradle -p CelestiaUI clean build --no-daemon
# hasil: CelestiaUI/build/libs/CelestiaUI.jar
```

Tidak ada `gradle-wrapper.jar` kosong/palsu. Paper, Floodgate, Cumulus, dan PlaceholderAPI memakai `compileOnly`, tidak dibundel ke JAR.

## 3. Pasang plugin di server uji dahulu

1. Cadangkan konfigurasi dan kedua resource pack utama.
2. Hentikan server. Pakai **Paper 1.21.11 + Java 21**, bukan Spigot/Folia. Java client 1.21.11 disarankan; translasi Dialog pada versi lain melalui ViaVersion belum diuji.
3. Taruh JAR hasil build di `plugins/`.
4. Pastikan Geyser-Spigot dan Floodgate tersedia untuk jalur Bedrock. Tanpa Floodgate plugin tetap berfungsi sebagai UI Java, tetapi tidak dapat mendeteksi/form-kan pemain Bedrock dengan benar.
5. Jalankan server. Config dibuat di `plugins/CelestiaUI/config.yml`. Pembacaan/pembuatan file config dilakukan async; saat belum siap, command memberi pesan tunggu.
6. Berikan izin `celestiaui.use` bila default permission diubah. `celestiaui.admin` default hanya operator, khusus reload.
7. Edit config lalu `/celestiaui reload`; jangan memakai reload global server atau hot-unload plugin.

CelestiaUI tidak membuat chest GUI, scoreboard, bossbar, atau HUD shader. Tombol `/skills`, `/jobs`, `/quests`, `/backpack`, `/team`, `/shop`, `/crates`, `/pw`, dan `/ah` membuka plugin yang **sudah ada** dengan izin pemain yang bersangkutan. Tidak ada command yang dijalankan sebagai konsol. Sesuaikan `/guide`, `/rtp`, `/warps` dengan alias server jika berbeda.

## 4. Pack Bedrock

Letakkan **tanpa mengganti pack lama**:

```text
plugins/Geyser-Spigot/packs/
  PremiumSetup-Bedrock-Nautical-v12-CoOwner.mcpack
  CelestiaUI-Bedrock.mcpack
```

- Tidak memakai BedrockBundler.
- Mulai ulang server/Geyser, lalu masuk ulang dengan klien Bedrock. Ikuti opsi penerimaan resource pack pada konfigurasi Geyser yang sudah digunakan server; jangan menebak nama opsi lintas versi.
- Pertahankan Nautical sebagai pack utama; addon CelestiaUI harus memiliki prioritas efektif lebih tinggi **jika** ada berkas UI yang bertumpuk. Urutan efektif perlu dilihat di versi Geyser yang terpasang; nama alfabetis file saja bukan jaminan prioritas.
- Addon hanya mendefinisikan `ui/server_form.json` dan sprite miliknya. `ui/hud_screen.json`, `ui/scoreboards.json`, `ui/chest_screen.json`, `ui/data_driven_container_screen.json`, serta seluruh font tidak disentuh.
- Skin SimpleForm dipilih dengan judul bertag `§b§c§e§p` untuk profil, `§b§c§e§m` untuk layar lainnya. Panel vanilla disembunyikan **hanya saat salah satu tag cocok**. CustomForm input dan form konfirmasi tidak bertag, sehingga tetap native.
- Form plugin lain tanpa tag harus tetap vanilla: ini adalah syarat uji live sebelum produksi, bukan hasil yang sudah diuji.
- Tombol form Bedrock tidak bisa membuka browser secara langsung: tombol tautan mengirim URL ke chat untuk dibuka/disalin. Tooltip hover Java tidak punya padanan identik di SimpleForm mobile.
- Untuk update pack, naikkan `header.version` dan `modules[].version` bersama-sama; pertahankan UUID pack agar identitas addon stabil. Kedua UUID awal adalah UUID v4 berbeda.
- Jika ada blank screen, dua form sekaligus, atau kontrol tidak bisa diklik: lepas **addon saja**, reconnect untuk menghapus cache pack, dan periksa Content Log klien. CelestiaUI tetap mengirim form native saat addon dilepas.

## 5. Java RP opsional / ForcePack

- Publikasikan `dist/CelestiaUI-Java-RP.zip` pada URL HTTPS direct-download yang dapat dijangkau pemain.
- Tambahkan sebagai **pack addon terpisah** di ForcePack, dengan prioritas efektif di atas `CelestiaEarth-Java-Nautical-v12-CoOwner.zip`. Jangan ekstrak lalu overwrite pack utama.
- Ikuti schema konfigurasi **versi ForcePack yang sudah terpasang** untuk URL, identitas pack, dan SHA-1. Hash lokal dapat dibuat dengan `sha1sum dist/CelestiaUI-Java-RP.zip` setelah setiap perubahan.
- Pack memakai `min_format: [75, 0]` dan `max_format: [75, 0]` untuk 1.21.11. Tidak menambahkan `supported_formats` legacy. `pack_format` legacy tidak diperlukan untuk rentang modern-only ini.
- **PERINGATAN:** override `assets/minecraft/textures/gui/sprites/widget/button*.png` mengubah tombol vanilla secara global, termasuk menu jeda/opsi, bukan hanya CelestiaUI. Hapus addon jika tidak ingin efek ini.
- Tidak mengubah `assets/minecraft/font/default.json`. Font `celestiaearth:ui` hanya mempunyai satu sprite crest `U+E800`, bukan huruf; teks dialog tetap `minecraft:default`.
- Tidak mengubah model item, bossbar, slot highlight, atau shader. Kepala profil adalah `PLAYER_HEAD` tanpa CustomModelData; profil skin yang sudah tersedia disalin tanpa request jaringan sinkron. Tidak mengubah skin pemain atau data SkinsRestorer.
- Tanpa RP, Dialog tetap bekerja dengan tombol/font vanilla. Paper tidak menyediakan panel atlas bebas, grid kartu, atau peta live: bingkai atlas khusus diterapkan di Bedrock, bukan diklaim sebagai panel custom Java.

## 6. PlaceholderAPI dan integrasi data

Default mata uang adalah `currency: coins`. Ubah menjadi ID mata uang CoinsEngine yang sebenarnya, **tanpa tanda kurung siku**. Pembayaran memakai `/pay` milik ekonomi server (saldo Vault/Essentials), **bukan** mengurangi koin CoinsEngine sendiri.

Pasang expansion yang diperlukan:

```text
/papi ecloud download LuckPerms
/papi ecloud download Vault
/papi ecloud download GriefPrevention
/papi reload
```

BetterTeams, AuraSkills, CoinsEngine, Jobs, DeluxeTags, dan SuperbVote menyediakan placeholder melalui plugin/integrasinya; jangan mengunduh expansion acak dengan nama yang mirip. Jika versi plugin tidak mendaftarkan placeholder, periksa dokumentasi versi itu dan `/papi list` terlebih dahulu.

| Data | Default |
|---|---|
| Pangkat | `%luckperms_prefix%` |
| Gelar | `%deluxetags_tag%` |
| Saldo | `%vault_eco_balance_formatted%` |
| Koin | `%coinsengine_balance_raw_{currency}%` |
| Tim | `%betterteams_name%` |
| Blok klaim tersisa | `%griefprevention_remainingclaims%` |
| Kekuatan | `%auraskills_power%` |
| Jumlah pekerjaan | `%jobsr_user_joinedjobcount%` |
| Total vote | `%superbvote_votes%` |
| Lencana 1–24 | Kosong: isi placeholder level/badge existing server |

Uji, misalnya `/papi parse me %betterteams_name%`, `/papi parse me %coinsengine_balance_raw_coins%`. Placeholder yang kosong, gagal, atau masih mengandung `%` ditampilkan sebagai `placeholder-fallback` (default `-`). CoinsEngine pernah mengubah placeholder antarversi; template dibuat editable, jangan menganggap versi plugin di server sama dengan source terbaru.

Prefix/tag dapat mengembalikan glyph rank/nationtag/tag existing; glyph tidak disalin atau digambar ulang. Mapping badge level dan path 51 ikon tidak disertakan dalam repo, jadi tidak ditebak. `welcome.existing-logo: true` dapat memakai `U+E700` dari pack utama; default `false` memakai teks **CELESTIA EARTH** agar aman tanpa pack. Tidak menyalin file Mojang: ikon form merujuk path client yang diverifikasi, `textures/items/book_normal`.

Profil offline hanya bisa dibuka untuk nama yang sudah ada di cache server. Stat waktu main/membunuh/mati dan perangkat offline memakai fallback, tidak melakukan load file pemain offline di main thread. Nilai PAPI offline bergantung kemampuan expansion. Pemain yang disembunyikan dari viewer tidak ditampilkan sebagai target daring.

## 7. Modul dan command

| Modul | Command |
|---|---|
| Paspor | `/profile [nama]`, `/profil`, `/p` |
| Sambutan | `/welcome`, `/sambutan` |
| Menu cepat | `/cmenu` |
| Informasi | `/crules`, `/aturan`, `/cvote`, `/changelog`, `/pembaruan` |
| Input | Tombol Kirim Saldo, Kirim Pesan, Minta TPA pada profil pemain lain |
| Peta/lokasi | `/cmap`, `/lokasi`, `/waypoints` |
| Bilah koordinat | `/coords`, `/koordinat` |
| Admin | `/celestiaui reload` |

`modules` memiliki switch tersendiri untuk setiap layar, termasuk `rules`, `vote`, dan `changelog`. Semua default ON. State `/coords` default OFF dan tidak dipersistenkan; selalu OFF lagi setelah reconnect.

Untuk bentrok alias `/p`, `/profile`, atau `/changelog`, gunakan command namespaced seperti `/celestiaui:profile` dan atur alias routing server sesuai plugin yang ingin diprioritaskan.

Override opsional, awalnya semua `false`:

```yaml
intercept:
  menu: true
  rules: true
  vote: true
  map: true
```

Aktifkan hanya alias yang memang ingin dialihkan. Event yang sudah dibatalkan plugin keamanan tidak diambil alih. Mematikan modul juga menghentikan intercept modul tersebut.

Tombol profil/menu dapat diubah pada `profile.buttons` / `menu.buttons`: `label`, `tooltip`, `command`, `action_type`, `visibility`. Tipe: `run`, `suggest`, `open_url`, `dialog_pay`, `dialog_msg`, `confirm_tpa`, `open_module`. Visibility: `all`, `self`, `other`. `command` pada `open_module` adalah ID modul (`map`, `profile`, dll.); pada `open_url` adalah URL HTTP(S). `{player}` memakai nama target, `{team}` hanya diteruskan sebagai argumen bila aman; selain itu fallback `/team`. `Tutup` adalah exitAction Java dan tombol terakhir Bedrock.

Sambutan otomatis hanya untuk pemain baru, sesudah `welcome.delay-ticks` (default 160 = 8 detik). PDC menandai pending/seen; pemain yang keluar sebelum delay dapat menerima sambutan di join berikutnya. Pemain lama tidak dibanjiri sambutan ketika addon pertama kali dipasang. Delay **tidak** menjamin ForcePack selesai: naikkan bila koneksi pemain lambat. `/welcome` tetap bisa dibuka manual.

Input hanya ke pemain lain yang masih daring, dengan cooldown minimal 500 ms, callback sekali pakai, pengecekan ulang target, dan command sebagai pemain. Nominal memakai BigDecimal, harus positif, maksimal `input.max-pay`, maksimal dua desimal; `NaN`, eksponen, negatif, serta karakter kontrol ditolak. Pesan membuang karakter kontrol dan slash awal, maksimal 200 karakter (dapat diturunkan), dan tidak boleh kosong. Pesan sukses transaksi berasal dari plugin ekonomi, bukan klaim CelestiaUI bahwa pembayaran sudah terjadi.

## 8. Squaremap, lokasi, dan privasi PvP

Default `map.coordinate-link: false` hanya membuka base URL. Jika ingin membuka lokasi pemain, aktifkan `true`. Template default sesuai source squaremap:

```text
{base}/?world={world}&zoom={zoom}&x={x}&z={z}
```

`map.world-ids` memetakan nama dunia Bukkit ke ID dunia yang digunakan frontend squaremap. `world` bukan nama tampilan Multiverse secara otomatis. Jika memakai LiveAtlas atau frontend custom, sesuaikan template sendiri. Dunia di-URL-encode. Template sengaja tidak menyertakan `y`, karena frontend squaremap menggunakan bidang X/Z.

Semua titik lokasi default meneruskan command existing, tidak memberi teleport gratis. Koordinat dinamis seperti Markas Tim/daftar warp tidak ditebak. Untuk menampilkan jarak, isi koordinat yang sudah dikonfirmasi:

```yaml
map:
  waypoints:
    spawn:
      label: Spawn
      command: spawn
      world: world
      x: 100
      y: 70
      z: 200
```

Angka di atas **contoh**, bukan koordinat CelestiaEarth. Jarak dihitung 3D dan hanya antarposisi di dunia yang sama. Lokasi tanpa koordinat diberi label `Lokasi dinamis`. Bioma diterjemahkan melalui config; bioma custom yang belum dipetakan memakai `Wilayah lain`. Titik pribadi maksimal tiga adalah fitur opsional yang **tidak diimplementasikan** pada rilis ini.

Bagikan Koordinat **tidak menyiarkan lokasi**: Java menyiapkan `/msg NAMA ...`; pemain harus mengubah penerima dan menekan kirim sendiri. Bedrock mendapat teks perintah di chat untuk disalin/disunting. Untuk PvP, periksa pengaturan visibility pemain/marker pada squaremap dan izin hide sesuai versinya; jangan mempublikasikan lokasi markas sensitif. URL yang mengandung koordinat bisa muncul di riwayat browser dan log web.

## 9. ActionBar, TAB, dan pack utama

- `/coords` memakai satu task bersama, default interval 10 tick dan **OFF per pemain**.
- AuraSkills/Jobs dapat menimpa ActionBar atau ditimpa oleh koordinat. Tidak ada arbitrase otomatis antarplugin. Matikan `/coords` ketika mengganggu, atau disable `modules.coords`; jangan mencoba memperbaikinya dengan scoreboard baru.
- TAB dan trigger scoreboard Bedrock `U+E701`, HUD `U+E710`, serta ikon `U+E711`–`U+E714` tidak diubah.
- Pack Java utama dilaporkan memiliki duplikat bawaan **U+10DA** dan **U+E22C**. Dicatat saja, **tidak diperbaiki/dimodifikasi**.

## 10. Pemeriksaan sebelum produksi / rollback

Ikuti seluruh checklist di `docs/VERIFIKASI-CELESTIAUI.md`. Uji dengan pack utama + addon, resolusi ponsel, GUI scale besar, serta form plugin lain. Validasi JSON tidak memvalidasi engine Bedrock.

Rollback: hentikan server, keluarkan JAR CelestiaUI dan kedua addon, jangan hapus pack Nautical/TAB. Hapus definisi ForcePack addon, restart, reconnect klien dan bersihkan cache pack bila perlu. Config/PDC dapat ditinggal untuk pemasangan ulang.

Regenerasi dan validasi lokal:

```sh
python -m pip install pillow pyyaml
python tools/build_assets.py
python tools/validate.py
```

Preview memakai alfabet bitmap original 5×7 khusus ilustrasi; tidak memasukkan font tersebut ke resource pack. Preview telah diperiksa secara visual untuk clipping/overlap, tetapi ukuran widget dan line wrapping aktual mengikuti klien, bukan dijanjikan pixel-identik.
