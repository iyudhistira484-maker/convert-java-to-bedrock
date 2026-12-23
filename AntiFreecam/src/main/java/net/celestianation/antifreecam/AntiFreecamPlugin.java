package net.celestianation.antifreecam;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import net.celestianation.antifreecam.command.AntiFreecamCommand;
import net.celestianation.antifreecam.config.ConfigManager;
import net.celestianation.antifreecam.guard.FreecamActionGuardListener;
import net.celestianation.antifreecam.masking.ChunkResyncService;
import net.celestianation.antifreecam.masking.ChunkSectionMasker;
import net.celestianation.antifreecam.packet.BlockLeakGuardListener;
import net.celestianation.antifreecam.packet.ChunkDataListener;
import net.celestianation.antifreecam.packet.LightLeakGuardListener;
import net.celestianation.antifreecam.player.OverrideStore;
import net.celestianation.antifreecam.player.PlayerStateManager;
import net.celestianation.antifreecam.util.Metrics;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AntiFreecam — dedicated Celestia Nation Anti-Freecam plugin.
 *
 * Focuses 100% on stopping Freecam (terrain/light/enclosed masking + server-side
 * action reach/LOS guard). Intentionally does NOT hide entities or players and
 * leaves surface Anti-ESP to RaycastedAntiESP — zero Bedrock invisibility conflict,
 * zero double-masking, and never terminates the shared PacketEvents API.
 */
public final class AntiFreecamPlugin extends JavaPlugin {

    private ConfigManager configManager;
    private PlayerStateManager playerStateManager;
    private ChunkResyncService resyncService;
    private FreecamActionGuardListener actionGuard;
    private OverrideStore overrideStore;
    private Metrics metrics;

    private final List<PacketListenerCommon> packetListeners = new ArrayList<>();
    private final ConcurrentHashMap<Integer, ChunkSectionMasker> maskers = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();

        if (PacketEvents.getAPI() == null) {
            getLogger().severe("PacketEvents API tidak tersedia! Pastikan plugin packetevents terpasang.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        if (!PacketEvents.getAPI().isInitialized()) {
            getLogger().warning("PacketEvents belum diinisialisasi plugin standalone; memanggil init() fallback.");
            PacketEvents.getAPI().init();
        }

        this.metrics = new Metrics();
        this.configManager = new ConfigManager(this);
        this.overrideStore = new OverrideStore(this);
        this.resyncService = new ChunkResyncService(this);
        this.playerStateManager = new PlayerStateManager(this, resyncService, overrideStore);
        this.actionGuard = new FreecamActionGuardListener(this);

        resyncService.start();
        playerStateManager.startExemptRefresher();

        var pm = getServer().getPluginManager();
        pm.registerEvents(playerStateManager, this);
        pm.registerEvents(actionGuard, this);

        var eventManager = PacketEvents.getAPI().getEventManager();
        packetListeners.add(eventManager.registerListener(new ChunkDataListener(this, playerStateManager)));
        packetListeners.add(eventManager.registerListener(new BlockLeakGuardListener(this, playerStateManager)));
        packetListeners.add(eventManager.registerListener(new LightLeakGuardListener(this, playerStateManager)));

        AntiFreecamCommand cmdExecutor = new AntiFreecamCommand(this);
        var cmd = getCommand("antifreecam");
        if (cmd != null) {
            cmd.setExecutor(cmdExecutor);
            cmd.setTabCompleter(cmdExecutor);
        }

        getLogger().info("AntiFreecam v" + getPluginMeta().getVersion()
                + " aktif (Celestia Nation | Masking + Action Guard | Pairing aman dengan RaycastedAntiESP).");
    }

    @Override
    public void onDisable() {
        if (resyncService != null) {
            resyncService.stop();
        }
        if (PacketEvents.getAPI() != null && !packetListeners.isEmpty()) {
            var eventManager = PacketEvents.getAPI().getEventManager();
            for (PacketListenerCommon listener : packetListeners) {
                try {
                    eventManager.unregisterListener(listener);
                } catch (Throwable t) {
                    getLogger().warning("Gagal melepas listener PacketEvents: " + t.getMessage());
                }
            }
            packetListeners.clear();
        }
        maskers.clear();
        getLogger().info("AntiFreecam dinonaktifkan (PacketEvents shared API tetap hidup).");
    }

    public ConfigManager configManager() {
        return configManager;
    }

    public PlayerStateManager playerStateManager() {
        return playerStateManager;
    }

    public ChunkResyncService resyncService() {
        return resyncService;
    }

    public FreecamActionGuardListener actionGuard() {
        return actionGuard;
    }

    public OverrideStore overrideStore() {
        return overrideStore;
    }

    public Metrics metrics() {
        return metrics;
    }

    public ChunkSectionMasker masker(int worldMinY) {
        return maskers.computeIfAbsent(worldMinY, y -> new ChunkSectionMasker(configManager.get(), y));
    }

    public void invalidateMaskerCache() {
        maskers.clear();
    }
}
