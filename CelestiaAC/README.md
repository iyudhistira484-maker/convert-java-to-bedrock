# CelestiaAC

Plugin anti-cheat pribadi **Celestia Nation** untuk **Paper 1.21.11** (mendukung pemain **Java** & **Bedrock / Floodgate**) yang dirancang khusus untuk server **Celestia Anarchy** dan **Celestia Earth**.

- **Versi saat ini:** `1.0.1` (commit `5cd02a9`)
- **Build terbaru:** [GitHub Actions — Build CelestiaAC #50743496907](https://github.com/iyudhistira484-maker/convert-java-to-bedrock/actions/runs/50743496907)
- **Target platform:** Paper `1.21.11-R0.1-SNAPSHOT` • Java `21` • ProtocolLib `5.4.0` • Floodgate `2.2.3-SNAPSHOT`

---

## Ringkasan Fitur

- **Cross-Platform Java & Bedrock (`Floodgate`):** otomatis mendeteksi pemain Bedrock lewat API Floodgate (fallback prefix `.`), lengkap dengan toleransi *reach*, *speed*, *air-ticks*, serta mode *alert-only* untuk `killaura_rotation` dan `velocity`.
- **24 Modul Check:** terbagi dalam 6 kategori (`Combat`, `Movement`, `World`, `Inventory`, `Exploit`, `Visual`).
- **Anti-Freecam / GhostHand:** raycast voxel 3D DDA (cek titik dalam + 6 muka luar blok terbuka) untuk mencegah serangan, buka container, dan break blok menembus dinding padat.
- **Anti-ESP (ProtocolLib):**
  - *Player Occlusion Culling* — menyembunyikan pemain di balik dinding padat (`14–72` blok) tanpa menghapus dari TAB; otomatis tampil kembali saat mendekat atau PvP.
  - *Equipment & Health Spoof* — menyamarkan level enchant asli, durability, stack item (glint ungu tetap terlihat), dan darah asli pemain lain.
  - *Container Hiding* — menyamarkan chest, barrel, shulker box, hopper, furnace, dan spawner bawah tanah di balik dinding padat; otomatis terbuka saat didekati (`< 10` blok) atau berinteraksi.
  - Dilengkapi template **`profiles/paper-world-defaults-anti-xray.yml`** untuk proteksi Ore/Chest X-Ray di level chunk.
- **Discord Webhook (Async):** mengirim embed untuk alert deteksi & hukuman, lengkap dengan cooldown anti-spam dan penanganan rate-limit HTTP `429`.
- **Sistem Hukuman Bawaan + Opsional `AdvancedBan`:** default `provider: "builtin"` langsung berjalan tanpa plugin tambahan (Paper `BanList` + riwayat `plugins/CelestiaAC/punishments.yml`). Dapat diubah ke `"advancedban"` atau `"command"`.
- **GUI Monitor `/ac`:** menu 54-slot untuk staf Java (Suspects, toggle 24 check live, History, Inspect: TP/Spectate/Freeze/Reset VL/Warn/Kick/TempBan/Ban) dan menu `SimpleForm` native untuk staf Bedrock.

---

## Daftar 24 Check & Profil Bawaan

| Kategori | Check ID | Anarchy (`config-anarchy.yml`) | Earth (`config-earth.yml`) | Catatan |
| :--- | :--- | :--- | :--- | :--- |
| **Combat** | `killaura_angle` | `max-vl: 10` (Cancel) | `max-vl: 9` (Cancel) | Cek sudut serang |
| **Combat** | `killaura_multi` | `max-vl: 6` (Setback) | `max-vl: 5` (Setback) | Multi-target dalam 1 tick |
| **Combat** | `killaura_rotation` | `max-vl: 14` (Alert-only) | `max-vl: 10` (Alert-only: off) | Deteksi pola rotasi |
| **Combat** | `reach` | `max-vl: 10` (Cancel) | `max-vl: 9` (Cancel) | Jarak AABB + kompensasi ping & Bedrock |
| **Combat** | `autoclicker` | `max-cps`: `22` JE / `24` BE (Alert) | `max-cps`: `19` JE / `22` BE (Cancel) | CPS + deteksi interval datar (macro) |
| **Combat** | `criticals` | `max-vl: 10` (Cancel) | `max-vl: 9` (Cancel) | Critical ilegal |
| **Combat** | `velocity` | `max-vl: 16` (Alert) | `max-vl: 12` (Alert) | Anti-knockback vertikal |
| **Movement** | `flight` | `max-vl: 10` (Setback) | `max-vl: 8` (Setback) | Terbang ilegal |
| **Movement** | `speed` | `max-vl: 12`, `+0.10` (Setback) | `max-vl: 10`, `+0.08` (Setback) | Membaca `Attribute.MOVEMENT_SPEED` dinamis |
| **Movement** | `jesus` | `max-vl: 10` (Setback) | `max-vl: 8` (Setback) | Berjalan di atas cairan |
| **Movement** | `nofall` | `max-vl: 10` (Cancel) | `max-vl: 8` (Cancel) | Spoof status `onGround` |
| **Movement** | `step` | `max-vl: 9` (Setback) | `max-vl: 8` (Setback) | Membaca `Attribute.STEP_HEIGHT` dinamis |
| **Movement** | `spider` | `max-vl: 10` (Setback) | `max-vl: 8` (Setback) | Memanjat dinding |
| **Movement** | `elytra_flight` | `max-vl: 12`, `max-h: 2.85` | `max-vl: 10`, `max-h: 2.35` | Toleransi firework rocket |
| **Movement** | `boat_fly` | `max-vl: 8` (Setback) | `max-vl: 7` (Setback) | Terbang memakai boat |
| **World** | `fastbreak` | `obsidian-min-ms: 900` | `obsidian-min-ms: 900` | Aman untuk Eff V + Haste II |
| **World** | `nuker` | `max-breaks-per-500ms: 13` | `max-breaks-per-500ms: 15` | Bonus dinamis Haste / instamine |
| **World** | `scaffold` | `max-vl: 12` (Cancel) | `max-vl: 10` (Cancel) | Bridge tidak wajar |
| **World** | `phase` | `max-vl: 8` (Setback) | `max-vl: 7` (Setback) | Tembus blok padat |
| **Inventory** | `autototem` | `max-vl: 6`, `185ms` JE / `145ms` BE | `max-vl: 7`, `180ms` JE / `140ms` BE | Ketat di Anarchy; log diagnostik `slot/click/act/inv` |
| **Inventory** | `inventory_move` | `max-vl: 12` (Alert) | `max-vl: 10` (Cancel) | Klik inventori sambil sprint |
| **Exploit** | `timer` | `max-vl: 12`, `27` pkt/dtk | `max-vl: 10`, `26` pkt/dtk | Grace setelah teleport/join |
| **Exploit** | `bad_packets` | `max-vl: 6` (Setback) | `max-vl: 5` (Setback) | NaN pos, pitch > 90, flood, BookBan |
| **Visual** | `freecam` | `max-vl: 6` (Cancel) | `max-vl: 6` (Cancel) | Wall-hit, GhostHand, reach blok |

> **Anti-ESP Container Hiding:** `max-y: 55` (Anarchy) dan `max-y: 45` (Earth), `reveal-distance: 10.0`. `apply-to-bedrock-viewers: false` secara default agar tracking entitas Geyser/Bedrock tetap mulus.

---

## Kompatibilitas & Catatan Penting

- **Dependensi yang dipakai (sudah terpasang di kedua server):** `ProtocolLib` dan `floodgate`.
- **Kompatibel otomatis dengan:** `AuraSkills` (atribut gerak & jangkauan), `ExcellentEnchants` (toleransi burst Nuker/Veinminer), `BetterRTP` (grace teleport `2.8s`), `Essentials /fly` (`allowFlight`), `GriefPrevention`, `CombatLogX`, `ZelDuels` / `DonutCore` (grace knockback/pearl/crystal/mace/riptide).
- **⚠️ Server Earth (`Themis`):** jangan jalankan dua anti-cheat dengan setback bersamaan. Nonaktifkan `Themis` saat beralih ke `CelestiaAC`, atau set `punishments.auto-punish: false` selama masa uji coba.
- **⚠️ Anarchy (`Pl-Hide-Free`) & Earth (`EasyCommandBlocker`):**
  - `CelestiaAC` menjaga tab-complete `/ac`, `/celestiaac`, `/cac` lewat `PlayerCommandSendEvent` (`HIGHEST`), tetapi **blokir eksekusi command** tetap diatur oleh plugin command-blocker masing-masing.
  - Jika muncul `This command does not exist.` di dalam game (bahkan sebagai OP), beri akses grup bypass di `Pl-Hide-Free` (`lp user <nama> permission set plhide.group.bypass true`) atau whitelist `celestiaac`, `ac`, `cac` pada grup staf di `plugins/Pl-Hide-Free/config.yml`.
- **⚠️ Bentrok alias `/ac` di Earth:** jika console Earth membalas `/ac` saja saat menjalankan `/ac autopunish off`, gunakan **`/cac`** atau **`/celestiaac`** (atau **`/celestiaac:ac`**). Untuk memaksa `/ac` mengarah ke `CelestiaAC`, tambahkan di `commands.yml` server Earth:
  ```yaml
  aliases:
    ac:
    - celestiaac:ac $1-
  ```

---

## Instalasi Cepat

Panduan lengkap tersedia di [`INSTALLATION.md`](INSTALLATION.md).

1. Unduh **`CelestiaAC-bundle`** dari [GitHub Actions #50743496907](https://github.com/iyudhistira484-maker/convert-java-to-bedrock/actions/runs/50743496907).
2. Di server **Earth**, nonaktifkan `Themis` (`plugins/Themis-*.jar.disabled`).
3. Upload **`CelestiaAC-1.0.1.jar`** ke folder `plugins/` di Anarchy dan Earth, jalankan server sekali lalu stop.
4. Salin profil yang sesuai menjadi `plugins/CelestiaAC/config.yml`:
   - Anarchy: `config-anarchy.yml` → `plugins/CelestiaAC/config.yml`
   - Earth: `config-earth.yml` → `plugins/CelestiaAC/config.yml`
5. Isi **`discord.webhook-url`** di `config.yml` (opsional ubah `punishments.provider: "advancedban"` jika ingin masuk riwayat `AdvancedBan`).
6. *(Opsional)* Salin isi `paper-world-defaults-anti-xray.yml` ke `config/paper-world-defaults.yml` lalu restart untuk proteksi Ore/X-Ray level chunk.
7. Start server, jalankan `/ac status` (`/cac status` di Earth) dan `/ac testwebhook`.

---

## Perintah

Alias: **`/celestiaac`**, **`/ac`**, **`/cac`**

| Perintah | Fungsi | Izin |
| :--- | :--- | :--- |
| `/ac` / `/ac gui` | Buka GUI Monitor (Java 54-slot / Bedrock `SimpleForm`) | `celestiaac.staff` |
| `/ac alerts` | Nyalakan/matikan alert di chat untuk diri sendiri | `celestiaac.staff` |
| `/ac inspect <pemain>` | Panel inspeksi pemain (TP, Spectate, Freeze, Reset VL, Hukum) | `celestiaac.staff` |
| `/ac top` | Lihat daftar pemain dengan VL tertinggi | `celestiaac.staff` |
| `/ac checks` | Lihat/toggle status 24 check | `celestiaac.staff` |
| `/ac toggle <id_check>` | Aktifkan/nonaktifkan 1 check secara live | `celestiaac.admin` |
| `/ac autopunish [on\|off]` | Ubah mode auto-punish / monitor saja | `celestiaac.admin` |
| `/ac freeze <pemain>` | Bekukan/lepas pemain | `celestiaac.staff` |
| `/ac resetvl <pemain>` | Reset seluruh VL pemain | `celestiaac.staff` |
| `/ac history [pemain]` | Lihat riwayat hukuman | `celestiaac.staff` |
| `/ac warn <pemain> [alasan]` | Beri peringatan | `celestiaac.staff` |
| `/ac kick <pemain> [alasan]` | Keluarkan pemain | `celestiaac.staff` |
| `/ac tempban <pemain> <durasi> [alasan]` | Temp-ban pemain | `celestiaac.punish` |
| `/ac ban <pemain> [alasan]` | Ban permanen | `celestiaac.punish` |
| `/ac unban <pemain>` | Cabut ban | `celestiaac.punish` |
| `/ac testwebhook` | Kirim embed tes ke Discord webhook | `celestiaac.admin` |
| `/ac status` | Cek profil server, jumlah check, Anti-ESP, webhook | `celestiaac.staff` |
| `/ac reload` | Muat ulang konfigurasi | `celestiaac.admin` |

---

## Permission

| Permission | Default | Keterangan |
| :--- | :--- | :--- |
| `celestiaac.admin` | `op` | Akses penuh (reload, toggle check, auto-punish, webhook, pengecualian Anti-ESP staf) |
| `celestiaac.staff` | `op` | GUI monitor, inspect, alerts, freeze, warn, kick |
| `celestiaac.alerts` | `op` | Menerima alert deteksi secara langsung |
| `celestiaac.punish` | `op` | Perintah `tempban`, `ban`, `unban` |
| `celestiaac.bypass` | **`false`** | Melewati semua check *(sengaja `false` agar admin tetap bisa mengetes; hati-hati bila akun punya wildcard `*` di LuckPerms)* |

---

## Tips Pengujian

- Jalankan **`/ac autopunish off`** selama masa uji coba.
- Untuk menguji deteksi cheat, gunakan mode **Survival (`/gms`)**, matikan `/fly`, dan pastikan akun tidak punya permission `celestiaac.bypass` (atau `*` di LuckPerms).
- Untuk menguji **Anti-ESP** (occlusion pemain, container bawah tanah, spoof HP/enchant), **wajib gunakan akun non-OP** sebagai penonton karena pemegang `celestiaac.admin` dikecualikan agar staf tetap bisa memantau.

---

## Build dari Source

Membutuhkan **Java 21** dan **Gradle 8.12.1** (otomatis juga dijalankan oleh `.github/workflows/build-celestiaac.yml`).

```bash
cd CelestiaAC
gradle build --no-daemon
```

Output JAR berada di `CelestiaAC/build/libs/CelestiaAC-<versi>.jar`.

---

## Struktur Direktori

```text
CelestiaAC/
├── build.gradle.kts
├── gradle.properties
├── settings.gradle.kts
├── INSTALLATION.md
├── README.md
├── profiles/
│   ├── config-anarchy.yml
│   ├── config-earth.yml
│   └── paper-world-defaults-anti-xray.yml
└── src/main/
    ├── resources/
    │   ├── config.yml
    │   └── plugin.yml
    └── java/net/celestianation/celestiaac/
        ├── CelestiaACPlugin.java
        ├── check/      (CheckCategory, CheckType, CheckEngine, CompatExemptions)
        ├── command/    (CelestiaACCommand)
        ├── config/     (ACConfig)
        ├── data/       (FlagEntry, PlayerState, PlayerStateManager)
        ├── discord/    (DiscordWebhookService)
        ├── gui/        (ACMonitorGUI — Java 54-slot & Bedrock SimpleForm)
        ├── hook/       (BedrockDetector)
        ├── listener/   (Packet, Movement, Combat, WorldAndInventory, Session)
        ├── punish/     (PunishmentManager, PunishmentRecord)
        ├── util/       (TextUtil, VoxelRaycaster)
        └── visual/     (AntiEspService)
```

---

## Changelog

### `v1.0.1` (`5cd02a9`)
- **Fix `BreakThroughWall STONE` saat instamine:** `VoxelRaycaster.isOccludedToBlock` kini ikut mengecek 6 titik muka luar blok yang terbuka, dan `WorldAndInventoryListener` melewati pengecekan dinding untuk blok biasa (`hardness <= 2.5`) selama instamine beruntun (tetap ketat untuk chest/shulker/spawner/obsidian/Freecam).
- **Fix `Nuker` saat Haste + Efficiency V:** `max-breaks-per-500ms` dinaikkan menjadi `13` (Anarchy) dan `15` (Earth) ditambah bonus dinamis dari efek `Haste` / `Block#getBreakSpeed(Player) >= 1.0f`.
- **Perbaikan & diagnostik `AutoTotem`:** tidak memicu alert bila offhand sudah berisi `TOTEM_OF_UNDYING`, serta menambahkan detail `slot=... click=... act=... inv=...` pada alert Discord.

### `v1.0.0` (`90df8dd`)
- Rilis perdana `CelestiaAC`: 24 check Java + Bedrock (`Floodgate`), Anti-Freecam, Anti-ESP (`ProtocolLib`), Discord webhook async, sistem hukuman built-in & opsional `AdvancedBan`, GUI Monitor Java/Bedrock, profil Anarchy & Earth, serta template Paper Anti-Xray.
- Perbaikan false-positive awal pada `BLOCK_DIG` (abaikan `DROP_ITEM`/`SWAP`/`RELEASE`), swap totem saat inventory terbuka, dan batas `obsidian-min-ms: 900` untuk Efficiency V + Haste II.
