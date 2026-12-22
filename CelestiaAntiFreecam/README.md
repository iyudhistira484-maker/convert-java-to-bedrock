# CelestiaAntiFreecam v2.0.0

Plugin resmi **Celestia Nation** (`net.celestianation.antifreecam`) untuk menyamarkan terrain, cahaya, block entity, entity, dan (opsional) player secara server-side per-player menggunakan **PacketEvents** guna menggagalkan **Freecam**, **Storage ESP**, **Light Debug**, dan **relog peek** — tanpa menyentuh dunia asli.

Dikembangkan & di-refactor dari basis `AntiFreecam` (`v7-fixed-10`) agar aman untuk **Java 1.21.11 + Bedrock (Geyser/Floodgate)** serta plugin lain yang berbagi PacketEvents (`Vulcan`, `TAB`, `SkinsRestorer`, `RaycastedAntiESP`).

## Apa yang Baru di v2.0.0
1. **Rebrand Penuh Celestia Nation**
   - Artifact: `CelestiaAntiFreecam-2.0.0.jar`
   - Package: `net.celestianation.antifreecam`
   - Command: `/celestiaantifreecam` (alias: `/cafc`, `/afc`, `/antifreecam`) + **Tab Completer** lengkap
   - Website: `https://celestianation.xyz`
2. **Fix Permanen Bug "Player Hilang Sampai Relog Walau `/tp`"**
   - `EntityMaskManager` tidak lagi membatalkan `PlayerTrackEntityEvent` untuk entity `Player` (sebelumnya meninggalkan `viewer.canSee(target) == true`, sehingga `/tp` tidak memicu re-track dan `showEntity()` tidak pernah dipanggil).
   - Melacak pasangan tersembunyi di `hiddenPlayers` (per viewer) — hanya memanggil `showEntity()` untuk player yang disembunyikan oleh plugin ini (plugin vanish tetap aman).
   - Sweep seluruh player di world yang sama (`viewer.getWorld().getPlayers()`), bukan terbatas `entitySweepRadius` 96 blok.
   - Langsung memulihkan semua player saat viewer berubah world, menjadi exempt/bypass/spectator/creative, reload dengan `maskPlayers: false`, atau saat plugin dimatikan.
3. **Fix Lifecycle PacketEvents Bersama**
   - Menghapus `PacketEvents.getAPI().load()`, `.init()`, dan `.terminate()` yang sebelumnya mematikan PacketEvents untuk plugin lain (`Vulcan`, `TAB`, `RaycastedAntiESP`) saat disable/reload.
   - Menyimpan handle `PacketListenerCommon` dan melepasnya secara bersih saat `onDisable()`.
4. **Dukungan Java + Bedrock (Geyser/Floodgate) Native**
   - `BedrockHelper` otomatis mendeteksi player Bedrock lewat refleksi `FloodgateApi` (tanpa compile dependency) + fallback prefix UUID `00000000-0000-0000-0009-...`.
   - Opsi config terpisah:
     - `masking.maskEntities: true` (mob/item/armor stand/minecart)
     - `masking.maskPlayers: true` (toggle khusus player)
     - `masking.relistPlayersInTab: true`
     - `masking.bedrock.safeMode: true` (lewati injeksi raw `ADD_PLAYER` ke/dari client Bedrock agar skin & tab list tetap sinkron)
     - `masking.bedrock.skipHidingPlayers: false`
5. **Fix Memori `onTeleport` & Permission**
   - Menambahkan cek `if (!p.isOnline()) return;` pada delayed task `onTeleport`.
   - Memisahkan permission `celestiaantifreecam.bypass` (hanya melewati mask) dari `celestiaantifreecam.bypass.manage` (toggle bypass/mask player lain).
6. **Command & Monitoring Baru**
   - `/cafc stats` — ringkasan Java/Bedrock online, jumlah underground, hidden player pairs, paket chunk/block/light yang di-mask, dan fail-closed drops.
   - `/cafc status [player]` — cek status detail termasuk label `[Java]`/`[Bedrock]`, world, zona, Y, dan jumlah hidden players dari viewer.
   - `/cafc resync [player]` — paksa resync chunk & visibilitas entity.
   - `/cafc unhideall` — tombol darurat untuk memulihkan semua visibilitas player.
7. **Profile Siap Pakai**
   - `profiles/config-anarchy.yml` — mode ketat Anarchy (`maskPlayers: true`, `hideBelowY: 50`, `spawn`/`lobby`/`hub` disabled).
   - `profiles/config-earth.yml` — mode ringan Earth/SMP (`maskPlayers: false`, `hideBelowY: 40`, `spawn`/`lobby`/`hub` disabled).

## Kebutuhan
- Paper / Purpur **1.21.11** (Java 21)
- Plugin **PacketEvents** (`>= 2.11.x`) wajib terpasang

## Build
```bash
cd CelestiaAntiFreecam
mvn -B -DskipTests package
# Hasil: target/CelestiaAntiFreecam-2.0.0.jar
```

## Cara Pasang
1. **Hapus** jar lama `AntiFreecam-*.jar` (jika sebelumnya terpasang) agar tidak bentrok.
2. Upload **`CelestiaAntiFreecam-2.0.0.jar`** ke folder `plugins/`.
3. Salin profile sesuai server ke `plugins/CelestiaAntiFreecam/config.yml` (sesuaikan `disable.worlds` jika nama world spawn berbeda).
4. **Restart** server.
5. Verifikasi dengan `/cafc stats` dan `/cafc status <player>`.

## Permissions
| Permission | Default | Fungsi |
|---|---|---|
| `celestiaantifreecam.admin` | `op` | Semua command admin |
| `celestiaantifreecam.reload` | `op` | `/cafc reload` |
| `celestiaantifreecam.bypass.manage` | `op` | Toggle `/cafc bypass` & `/cafc mask` |
| `celestiaantifreecam.bypass` | `false` | Melewati seluruh masking (tidak bisa mengubah player lain) |
