# Catatan verifikasi CelestiaUI

Tanggal pengerjaan: 18 Desember 2026. Dokumen ini membedakan pemeriksaan source/struktur dari pengujian runtime. **Build JAR sudah berhasil di GitHub Actions; uji klien/server live belum dilakukan.**

## Hasil CI lanjutan

Run [50219339161](https://github.com/iyudhistira484-maker/convert-java-to-bedrock/actions/runs/50219339161) pada commit `a5ba14e3f69e27d78677e2032fdf12c28526bae5`, selesai 18 Desember 2026 pukul 03:44:52 UTC:

- `gradle -p CelestiaUI clean build --no-daemon`: sukses (compile dan test task).
- `python tools/validate.py`: sukses.
- `actions/upload-artifact@v4`: sukses; artifact `CelestiaUI`, ID `17192991146`, 70.103 byte.
- [Unduh artifact](https://github.com/iyudhistira484-maker/convert-java-to-bedrock/actions/runs/50219339161/artifacts/17192991146).

Status step/run dan metadata artifact diperiksa melalui GitHub API. Isi artifact dan log mentah belum diunduh ke sandbox karena endpoint penyimpanannya terhalang pembatasan jaringan. Karena itu tidak diklaim inspeksi byte JAR lokal atau jumlah test dari laporan XML. Suite ZIP lokal berisi source/pack, bukan JAR CI.

Catatan runner: action versi v4 yang diminta memberi peringatan deprecation Node/setup-java; ini tidak menggagalkan build.

## Yang sudah dilakukan

- Membaca penuh tiga skill lokal; tidak menginstal/mengeksekusi skill pihak ketiga dari internet.
- Memasang Pillow dan PyYAML di `/tmp/pydeps` (bukan dependency plugin).
- Memeriksa `which java javac gradle`: ketiganya tidak tersedia.
- Menghasilkan source, sprite original, preview 1920×1080, dan dua arsip resource pack.
- Menjalankan `tools/validate.py`: lulus 15 JSON/metadata, 3 YAML, 12 PNG pack, 2 arsip, dan 11 referensi tekstur dalam JSON UI. Preview diperiksa terpisah.
- Mem-parsing 16 berkas `.java` dengan tree-sitter-java tanpa syntax error. Ini **bukan kompilasi atau verifikasi tipe Java**. Parser tambahan hanya dipasang di `/tmp/pydeps`, bukan dependency project.
- Memeriksa preview secara visual dan mengganti font preview dengan alfabet bitmap original 5×7. Tidak ada font Mojang diunduh/disalin ke pack.
- Memeriksa tidak ada berkas font vanilla, HUD, scoreboard, model item, shader, atau slot highlight yang dilarang. Kedua pack utama belum tersedia sehingga pemeriksaan tidak mengaudit isinya.

## Sumber teknis yang diperiksa

### Paper 1.21.11

Dokumentasi dialog resmi dan Javadoc versi tepat:

- [1](https://docs.papermc.io/paper/dev/dialogs/)
- [2](https://jd.papermc.io/paper/1.21.11/io/papermc/paper/registry/data/dialog/type/DialogType.html)
- [3](https://jd.papermc.io/paper/1.21.11/io/papermc/paper/registry/data/dialog/action/DialogAction.html)

Pemeriksaan source menggunakan branch `ver/1.21.11`, commit `55000b168182ade302b22cdcd118e8d11547fb89`, dari `PaperMC/Paper`. File di `paper-api/src/main/java/` yang diaudit:

- `io/papermc/paper/dialog/Dialog.java`, `DialogResponseView.java`.
- `io/papermc/paper/registry/data/dialog/{DialogBase,ActionButton}.java`.
- `body/DialogBody.java`, `input/DialogInput.java`, `type/DialogType.java`, `action/DialogAction.java`, `action/DialogActionCallback.java`.
- `org/bukkit/Bukkit.java`, `org/bukkit/entity/Player.java`, `org/bukkit/inventory/meta/SkullMeta.java`.

Signature yang dipakai: `Dialog.create(Consumer)`, builder `.empty().base(...).type(...)`, `DialogBody.item(ItemStack, PlainMessageDialogBody, boolean, boolean, int, int)`, `DialogBody.plainMessage(Component, int)`, `DialogInput.text(String, Component).maxLength(...).build()`, `DialogType.multiAction(List<ActionButton>, ActionButton, int)`, `DialogType.confirmation(ActionButton, ActionButton)`, `DialogAction.staticAction(ClickEvent)`, dan callback `customClick(DialogActionCallback, ClickCallback.Options)`. Callback menerima `(DialogResponseView, Audience)`; input dibaca dengan `getText(key)`.

**Hasil lanjutan:** dependency Maven, kompilasi bersama artifact aktual, dan task test berhasil di CI. API Dialog eksperimental; pengujian live tetap merupakan gerbang berikutnya.

### Format Java resource pack

Rilis resmi Minecraft menyatakan resource pack **75.0** untuk 1.21.11. [4](https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-11)

Schema modern `pack.mcmeta` memakai `min_format` dan `max_format`. Pack ini hanya menargetkan `[75,0]`, tidak mencampur `supported_formats` legacy. [5](https://minecraft.wiki/w/Pack.mcmeta)

Metadata sprite memakai `gui.scaling.type: nine_slice`, `width: 24`, `height: 24`, `border: 4`. Root Java tetap memiliki `pack.mcmeta`; tidak ada font teks custom/default override.

### Bedrock JSON UI / Floodgate

Source resmi `Mojang/bedrock-samples`, commit `8f675ac1018d3c170a8cc1027421275c7867ad2b`:

- `resource_pack/ui/server_form.json`: `main_screen_content`, `server_form_factory`, `long_form`, `custom_form`, `form_buttons`, `#form_button_contents`, `#form_button_text`, `#form_button_texture`, `#form_button_texture_file_system`, dan `button.form_button_click` diperiksa.
- `resource_pack/ui/ui_template_buttons.json`: namespace `common_buttons`, kontrol `light_text_button` dan variabel tekstur default/hover/pressed/locked diperiksa.
- `resource_pack/textures/items/book_normal.png`: **path saja** digunakan dalam `FormImage.Type.PATH`. PNG Mojang tidak disalin.

Rujukan source: <https://github.com/Mojang/bedrock-samples/tree/8f675ac1018d3c170a8cc1027421275c7867ad2b/resource_pack>.

`FloodgateApi.getPlayerPrefix()`, `isFloodgatePlayer(UUID)`, dan `sendForm(UUID, Form/FormBuilder)` diperiksa pada `GeyserMC/Floodgate`, commit `822957f856c8321a8dd53c6a2902db9b17286a31`. Source build Floodgate menyebut Cumulus `1.1.2`. `SimpleForm`, `CustomForm`, response handler, dan form-image API turut diperiksa melalui source `GeyserMC/Cumulus`.

**Batas penting:** bedrock-samples yang tersedia adalah snapshot upstream pada tanggal audit, bukan jaminan semua versi klien terpasang identik. JSON UI tidak mempunyai validator engine lengkap dalam project ini. Factory tambahan, filter judul, ukuran scroll, fokus gamepad, dua kontrol tombol normal/primer, penanganan tag warna, serta fallback form plugin lain wajib diuji di klien nyata. Verifikasi file/path bukan bukti skin sudah tampil benar.

### Squaremap

`jpenilla/squaremap`, commit `878f88dbc6515358ad0e48cbce0ea2425830166a`, file `web/src/js/Squaremap.js`, metode `getUrlFromView()` menghasilkan:

```text
?world=<world-name>&zoom=<zoom>&x=<x>&z=<z>
```

Rujukan: <https://github.com/jpenilla/squaremap/blob/878f88dbc6515358ad0e48cbce0ea2425830166a/web/src/js/Squaremap.js>.

Tidak ada panggilan API internal squaremap, minimap, live drag/zoom, atau publikasi marker otomatis. Integrasi menggunakan link dan command lokasi existing. Base URL server berasal dari permintaan, tidak dites konektivitasnya. Query world harus cocok dengan frontend aktual, terutama bila diganti LiveAtlas.

### Placeholder

- BetterTeams `%betterteams_name%`, native tanpa ecloud. [6](https://github.com/booksaw/BetterTeams/wiki/PlaceholderAPI)
- AuraSkills `%auraskills_power%`, native tanpa ecloud. [7](https://wiki.aurelium.dev/auraskills/placeholders)
- LuckPerms `%luckperms_prefix%`, expansion LuckPerms. [8](https://luckperms.net/wiki/Placeholders)
- Vault `%vault_eco_balance_formatted%`, GriefPrevention `%griefprevention_remainingclaims%`, Jobs `%jobsr_user_joinedjobcount%`, DeluxeTags `%deluxetags_tag%`, dan SuperbVote `%superbvote_votes%` dicocokkan dengan `Placeholders.md` dari repo wiki resmi PlaceholderAPI, bukan dibuat-buat. Daftar wiki bersifat community-maintained dan bisa tertinggal versi plugin. [9](https://github.com/PlaceholderAPI/PlaceholderAPI/wiki/Placeholders)
- CoinsEngine: source upstream kini berada di `nulli0n/ExcellentEconomy`. `currency/placeholder/PlayerBalancePlaceholders.java` mendaftarkan `balance_raw` dengan resolver mata uang. Template `%coinsengine_balance_raw_{currency}%` dipilih agar tidak memasukkan markup format currency ke teks. Prefix dan perubahan namespace pada versi plugin baru harus diverifikasi lewat `/papi parse` di server. Source: <https://github.com/nulli0n/ExcellentEconomy>. Perubahan placeholder antarversi CoinsEngine juga dicatat pada changelog. [10](https://www.spigotmc.org/resources/coinsengine-economy-and-virtual-currencies.84121/updates)

Placeholder dipanggil melalui bridge PAPI terisolasi. Integrasi Vault/Essentials, LuckPerms, tim, klaim, pekerjaan, dan vote tidak menambahkan dependensi API langsung atau logic ekonomi sendiri. Badge 1–24 kosong karena placeholder level khusus server tidak disebutkan. Nama tim/gelar adalah konten pemain/server dan tidak diterjemahkan otomatis.

## Pengujian otomatis yang dijalankan melalui CI

`CelestiaUI/src/test/java/net/celestiaearth/ui/SafetyTest.java` mencakup:

- Nominal sah; penolakan nol, negatif, NaN, Infinity, notasi ilmiah, melebihi batas, karakter kontrol, dan presisi lebih dari dua desimal.
- Sanitasi pesan, batas panjang, input kosong, command multibaris.
- Nama dengan prefix Floodgate, nama tidak sah.
- URL non-HTTP(S)/userinfo tidak sah.
- Arah yaw utama dan rotasi 360°.

Gradle `clean build` dengan JUnit berhasil pada run di atas. Jumlah test persis belum diverifikasi dari laporan XML; tidak ada klaim uji integrasi Bukkit/klien.

## Checklist penerimaan — build lulus, runtime masih belum diuji

- [x] GitHub Actions build hijau, artifact JAR berhasil diunggah.
- [ ] JAR dapat dimuat pada server nyata Paper 1.21.11 / Java 21.
- [ ] Tanpa PAPI/Floodgate plugin tetap enable tanpa NoClassDefFoundError; fallback teks muncul.
- [ ] Jalur Bedrock terdeteksi; native SimpleForm, CustomForm, konfirmasi dapat ditutup dan dikirim.
- [ ] Addon Bedrock menampilkan satu form saja, tombol cocok indeks, scroll bekerja pada ponsel/gamepad.
- [ ] Form plugin lain tetap vanilla; CustomForm/confirmation CelestiaUI tidak terskin secara tidak sengaja.
- [ ] TAB, HUD `U+E710`, scoreboard `U+E701`, chest, bossbar, dan font server tidak berubah.
- [ ] Java Dialog tanpa RP dan dengan RP sama-sama dapat dipakai; kepala tidak membesar 3,4×.
- [ ] Profil sendiri/orang lain/offline/vanished; data PAPI diuji per plugin termasuk CoinsEngine versi aktual.
- [ ] Semua tombol menuju command existing, tanpa bypass permission atau combat restriction.
- [ ] `/pay` hanya memanggil plugin ekonomi sekali; jumlah valid; NaN/eksponen/kontrol ditolak.
- [ ] `/msg` menjaga satu command; TPA batal tidak mengirim permintaan.
- [ ] Target keluar saat form terbuka; respons duplikat; spam tombol; module dimatikan saat form terbuka.
- [ ] Sambutan hanya pemain baru, delay tidak bertabrakan ForcePack; reconnect sebelum delay aman.
- [ ] Semua module OFF mencegah pembukaan layar; intercept default tidak mencuri command.
- [ ] `/coords` OFF setelah join, ON/OFF bekerja, konflik ActionBar AuraSkills/Jobs diperiksa.
- [ ] URL squaremap menunjuk world/zoom yang tepat; jarak lintas dunia tidak dihitung.
- [ ] Bagikan koordinat tidak broadcast otomatis; URL web dan chat tidak membocorkan lokasi tanpa tindakan pemain.
- [ ] Tidak ada Content Log error missing control/texture; pack stack dan cache diuji setelah update.

## Asumsi / batas sengaja

- Default uang `coins`; `/pay` untuk ekonomi utama; jumlah maksimum 1.000.000 dan dua desimal.
- Pemain offline hanya cache; statistik offline tidak dimuat dari disk. Target transaksi wajib daring.
- Tidak menebak koordinat Spawn/Markas Tim; lokasi dinamis diberi label, jarak aktif setelah koordinat diisi.
- Tidak membuat waypoint pribadi (opsional), GUI pengganti plugin existing, atau integrasi skin yang menimpa SkinsRestorer.
- Berkas aset rank/logo/tag utama tidak tersedia; hanya memakai referensi glyph existing yang dikembalikan config/PAPI.
- Preview menunjukkan prinsip layout, data contoh, dan tema. Bukan janji pixel-identik: font in-game native dan layout Java dibatasi API.
