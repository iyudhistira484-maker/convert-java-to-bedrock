# CelestiaUI

Plugin UI **100% non-inventory** modular untuk **CelestiaEarth** (Paper `1.21.11`, Java 21):
- **Java Edition:** Paper Dialog API (`1.21.7+`) — tanpa `Bukkit.createInventory`, tetap memakai font asli Minecraft `minecraft:default`.
- **Bedrock Edition:** Floodgate `SimpleForm` / `CustomForm` / `ModalForm` + addon `.mcpack` `ui/server_form.json` terisolasi — tetap memakai font bawaan *Mojangles*.
- **Tema:** *Deep Jade & Cedar Atlas* (Deep Jade `#0E241E`, Cedar `#6B3F2E`, Warm Cream `#F3ECDC`, Sage-Brass `#C9BC9C`, Mint-Aqua `#6CE5C7`, Emerald CTA `#48C76E`).

## Modul
1. **Paspor Pemain** (`/profile [nama]`, `/profil`, `/p`)
2. **Layar Sambutan** (first-join 1x + `/welcome`, `/sambutan`)
3. **Menu Cepat** (`/cmenu`, `/menucepat`)
4. **Aturan, Vote & Pembaruan** (`/crules`, `/cvote`, `/changelog`)
5. **Input & Konfirmasi Cepat** (`/pay`, `/msg`, `/tpa`)
6. **Peta Dunia (`squaremap`) & Titik Lokasi** (`/cmap`, `/lokasi`, `/waypoints`)
7. **Bilah Koordinat Opsional** (`/coords`, `/koordinat`, default OFF per pemain)

## Build
Pastikan **Java 21** dan **Gradle 8.12.1+** terpasang:

```bash
cd CelestiaUI
gradle build
```

Hasil `.jar` berada di `CelestiaUI/build/libs/CelestiaUI-1.0.0.jar`. Workflow otomatis juga tersedia di `.github/workflows/build-celestiaui.yml`.
