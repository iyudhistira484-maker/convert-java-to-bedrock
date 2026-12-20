# Panduan Pemasangan CelestiaAC v1.0.0 (Anarchy & Earth)

Plugin anti-cheat pribadi **Celestia Nation** untuk **Paper 1.21.11 + ProtocolLib + Floodgate** (mendukung pemain **Java & Bedrock**).
Tidak memerlukan plugin tambahan apa pun (dependensi `ProtocolLib` dan `floodgate` sudah terpasang di kedua server).

## 1. Pemasangan File
1. Salin **`CelestiaAC-1.0.0.jar`** ke folder `plugins/` di server **Anarchy** dan **Earth**.
2. Jalankan server sekali (atau buat folder `plugins/CelestiaAC/`), lalu pasang config sesuai server:
   - **Anarchy:** salin `config-anarchy.yml` → `plugins/CelestiaAC/config.yml`
   - **Earth:** salin `config-earth.yml` → `plugins/CelestiaAC/config.yml`
3. **PENTING untuk server Earth (`Themis`):** Di daftar `/pl` Earth kamu saat ini sudah terpasang **`Themis`**. **Jangan** menjalankan dua anti-cheat dengan setback bersamaan (rawan rubberband/false-positive). Nonaktifkan/hapus `Themis` saat beralih ke `CelestiaAC`, atau set `punishments.auto-punish: false` selama masa uji coba.
4. **Opsional — Anti-Xray / Ore-ESP maksimal:** Salin bagian `anticheat.anti-xray` dari `paper-world-defaults-anti-xray.yml` ke `config/paper-world-defaults.yml` di kedua server (lalu restart) untuk menyembunyikan seluruh ore dan peti bawah tanah di level chunk.

## 2. Pengaturan Discord Webhook (Wajib)
Buka `plugins/CelestiaAC/config.yml` di masing-masing server, isi:
```yaml
discord:
  enabled: true
  webhook-url: "https://discord.com/api/webhooks/ISI_URL_KAMU"
```
Lalu jalankan `/ac reload` dan `/ac testwebhook` (atau klik tombol **Tes Discord Webhook** di `/ac gui`).

## 3. Sistem Hukuman (Built-in vs AdvancedBan)
- Default `punishments.provider: "builtin"` — langsung berfungsi memakai `BanList` Paper + riwayat permanen `plugins/CelestiaAC/punishments.yml` (tanpa perlu plugin tambahan).
- Di kedua server kamu ternyata sudah terpasang **`AdvancedBan`**! Jika ingin semua hukuman otomatis masuk ke riwayat `AdvancedBan`, cukup ubah `punishments.provider: "advancedban"` di `config.yml`, lalu `/ac reload`.

## 4. Permission LuckPerms (Staf)
- `celestiaac.admin` — akses penuh (reload, toggle check, auto-punish, anti-esp, test webhook)
- `celestiaac.staff` — buka `/ac gui`, inspect, alerts, freeze, warn, kick
- `celestiaac.alerts` — menerima alert deteksi langsung di chat
- `celestiaac.punish` — `/ac tempban`, `/ac ban`, `/ac unban`
- `celestiaac.bypass` — lewati semua check *(default `false` agar admin tetap bisa mengetes pada diri sendiri!)*

## 5. Daftar Fitur Utama
- **24 Check:** `KillAura (Angle/Multi/Rotation)`, `Reach` (AABB hitbox + kompensasi ping & Bedrock), `AutoClicker` (CPS + std-dev macro), `Criticals`, `Velocity`, `Flight`, `Speed`, `Jesus`, `NoFall`, `Step`, `Spider`, `Elytra+`, `BoatFly`, `FastBreak`, `Nuker`, `Scaffold`, `Phase`, **`AutoTotem` (ketat di Anarchy!)**, `InvMove`, `Timer`, `BadPackets/BookBan`, dan **`Freecam/GhostHand`**.
- **Anti-ESP (ProtocolLib):**
  - *Player Occlusion Culling* (sembunyikan pemain di balik dinding padat `> 14` blok tanpa menghapus dari TAB, otomatis muncul saat mendekat/PvP!).
  - *Equipment & Health Spoof* (sembunyikan level enchant asli, durability, stack, dan darah asli pemain lain; glint ungu tetap tampak!).
  - *Container Hiding* (sembunyikan chest/shulker/barrel/hopper/spawner bawah tanah di balik dinding padat).
- **GUI Monitor `/ac`:** Dashboard 54-slot untuk staf Java + menu `SimpleForm` native untuk staf Bedrock!
- **Kompatibel Plugin Server:** `AuraSkills` (`Attribute` gerak & break dinamis), `ExcellentEnchants` (toleransi burst Nuker/Veinminer), `BetterRTP` & `Essentials /fly` (grace teleport & allowFlight), `ZelDuels`/`DonutCore` (grace knockback/pearl/crystal/mace), `Floodgate`/`Geyser` (toleransi reach, speed, air ticks & rotasi khusus Bedrock).
