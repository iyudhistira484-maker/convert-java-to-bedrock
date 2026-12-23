# AntiFreecam v1.0.0 — Celestia Nation

Plugin khusus **Anti-Freecam** (`AntiFreecam-1.0.0.jar`) untuk server Paper `1.21.11` (Java + Bedrock/Floodgate), dirancang untuk berpasangan bersih dengan **`RaycastedAntiESP`**.

## Kenapa Dipisah?
- **Anti-ESP** (chest/shulker/item/player) 100% ditangani **`RaycastedAntiESP`**.
- **AntiFreecam** 100% fokus melawan **Freecam** — tanpa menyembunyikan entity/player (zero konflik visibilitas Bedrock) dan tanpa mengubah chest permukaan jadi stone.

## Fitur Utama
1. **Chunk, Light & Enclosed Masking (PacketEvents shared-safe)**
   - Menyamarkan bawah tanah (`Y < 50`) untuk player di permukaan (stone/deepslate natural + varian).
   - Menyamarkan permukaan (`Y >= 72`) menjadi bukit rumput palsu untuk player di bawah tanah.
   - Mengisi rongga tertutup (`enclosed`) & menggelapkan cahaya (`CHUNK_DATA` + `UPDATE_LIGHT`) agar Light Debug / Freecam tidak melihat base.
   - Anti-relog lock (`relog.lockSeconds: 20`, `initialRadius: 1`).
   - Tidak memanggil `PacketEvents.terminate()` — aman berdampingan dengan `RaycastedAntiESP`, `Vulcan`, `TAB`, `SkinsRestorer`.
2. **Freecam Action Guard (BARU!)**
   - Memblokir **buka chest/barrel/shulker/furnace/hopper/lever/button/door/trapdoor/anvil** di balik tembok padat atau luar jangkauan.
   - Memblokir **break / place blok** di balik tembok padat atau luar jangkauan.
   - Memblokir **hit entity / player** di balik tembok padat atau luar jangkauan.
   - Raycast **7 titik** pada blok + melewati kaca/passable + toleransi ekstra **`+0.8m`** khusus player **Bedrock/Geyser** agar tidak false positive.
   - **Zero auto-ban:** hanya membatalkan aksi curang + mengirim alert live ke staff (`/af alerts`, rate-limited).
3. **Command Lengkap (`/antifreecam`, alias: `/af`, `/afc`, `/cafc`) + Tab Completer**
   - `/af reload` — reload config
   - `/af alerts` — nyalakan/matikan alert staff
   - `/af stats` — lihat statistik masking, jumlah aksi freecam diblokir, Java/Bedrock online, dan `failClosed`
   - `/af status [player]` — cek status detail (`[Java]`/`[Bedrock]`, world, Y, zona, exempt)
   - `/af bypass [player]` / `/af mask [player]` — override permanen di `overrides.yml`
   - `/af resync [player]` — resync chunk sekitar player

## Cara Pasang
1. **Hapus** `CelestiaAntiFreecam-*.jar` / `AntiFreecam-*.jar` lama di `plugins/` (hanya pasang satu agar tidak bentrok command/listener).
2. Upload **`AntiFreecam-1.0.0.jar`** ke `plugins/`.
3. Pastikan **`RaycastedAntiESP`** + **`PacketEvents`** terpasang.
4. **Restart** server, lalu cek `/af stats`.

## Permissions
- `antifreecam.admin` (`op`) — semua command admin
- `antifreecam.reload` (`op`) — reload config
- `antifreecam.alerts` (`op`) — terima alert Freecam Action Guard
- `antifreecam.bypass.manage` (`op`) — toggle bypass/mask player
- `antifreecam.bypass` (`false`) — melewati masking & action guard
