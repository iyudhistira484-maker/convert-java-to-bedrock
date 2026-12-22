package net.celestianation.antifreecam.player;

import net.celestianation.antifreecam.CelestiaAntiFreecamPlugin;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

/**
 * Menyimpan override per-player (/celestiaantifreecam mask & /celestiaantifreecam bypass) ke overrides.yml
 * supaya TIDAK hilang saat relog/restart. Dulu flag ini ada di memori saja dan di-reset tiap
 * join, sehingga setelah relog player yang punya permission bypass (admin/OP) otomatis
 * kembali melihat dunia asli tanpa mask.
 */
public final class OverrideStore {

    private final CelestiaAntiFreecamPlugin plugin;
    private final File file;
    private final YamlConfiguration yaml;

    public OverrideStore(CelestiaAntiFreecamPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "overrides.yml");
        this.yaml = YamlConfiguration.loadConfiguration(file);
    }

    /** Terapkan override tersimpan ke state yang baru dibuat (saat join). */
    public synchronized void apply(UUID id, PlayerMaskState state) {
        state.setForceMask(yaml.getBoolean(id + ".force", false));
        state.setManualBypass(yaml.getBoolean(id + ".bypass", false));
    }

    /** Simpan flag state saat ini. Kalau dua-duanya mati, entri dihapus. */
    public synchronized void save(UUID id, PlayerMaskState state) {
        if (!state.isForceMask() && !state.isManualBypass()) {
            yaml.set(id.toString(), null);
        } else {
            yaml.set(id + ".force", state.isForceMask());
            yaml.set(id + ".bypass", state.isManualBypass());
        }
        try {
            plugin.getDataFolder().mkdirs();
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Gagal menyimpan overrides.yml: " + ex.getMessage());
        }
    }
}
