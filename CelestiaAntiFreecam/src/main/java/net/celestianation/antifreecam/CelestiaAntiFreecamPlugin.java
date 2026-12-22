package net.celestianation.antifreecam;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import net.celestianation.antifreecam.command.CelestiaAntiFreecamCommand;
import net.celestianation.antifreecam.config.ConfigManager;
import net.celestianation.antifreecam.entity.EntityMaskManager;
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
 * CelestiaAntiFreecam — Celestia Nation's server-side per-player terrain, light,
 * block-entity, and entity masking plugin (powered by standalone PacketEvents).
 *
 * Lifecycle note: PacketEvents is declared as a required standalone plugin
 * (depend: [ packetevents ], scope: provided). We MUST NOT call load(), init(),
 * or terminate() on the shared API — doing so breaks other plugins such as
 * Vulcan, RaycastedAntiESP, and TAB. We only register/unregister our own listeners.
 */
public final class CelestiaAntiFreecamPlugin extends JavaPlugin {

    private ConfigManager configManager;
    private PlayerStateManager playerStateManager;
    private ChunkResyncService resyncService;
    private EntityMaskManager entityMaskManager;
    private OverrideStore overrideStore;
    private Metrics metrics;

    private final List<PacketListenerCommon> packetListeners = new ArrayList<>();
    /** One masker per world min-height; cleared on /cafc reload. */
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
            getLogger().warning("PacketEvents belum ter-inisialisasi oleh plugin standalone; memanggil init() sebagai fallback.");
            PacketEvents.getAPI().init();
        }

        this.metrics = new Metrics();
        this.configManager = new ConfigManager(this);
        this.overrideStore = new OverrideStore(this);
        this.resyncService = new ChunkResyncService(this);
        this.playerStateManager = new PlayerStateManager(this, resyncService, overrideStore);
        this.entityMaskManager = new EntityMaskManager(this, playerStateManager);
        this.playerStateManager.setEntityMaskManager(entityMaskManager);

        resyncService.start();
        playerStateManager.startExemptRefresher();

        getServer().getPluginManager().registerEvents(playerStateManager, this);
        getServer().getPluginManager().registerEvents(entityMaskManager, this);

        var eventManager = PacketEvents.getAPI().getEventManager();
        packetListeners.add(eventManager.registerListener(new ChunkDataListener(this, playerStateManager)));
        packetListeners.add(eventManager.registerListener(new BlockLeakGuardListener(this, playerStateManager)));
        packetListeners.add(eventManager.registerListener(new LightLeakGuardListener(this, playerStateManager)));

        entityMaskManager.start();

        CelestiaAntiFreecamCommand commandExecutor = new CelestiaAntiFreecamCommand(this);
        var cmd = getCommand("celestiaantifreecam");
        if (cmd != null) {
            cmd.setExecutor(commandExecutor);
            cmd.setTabCompleter(commandExecutor);
        }

        getLogger().info("CelestiaAntiFreecam v" + getPluginMeta().getVersion()
                + " aktif (Celestia Nation | PacketEvents shared listener mode | Bedrock-safe).");
    }

    @Override
    public void onDisable() {
        if (entityMaskManager != null) {
            entityMaskManager.stop();
        }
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
        getLogger().info("CelestiaAntiFreecam dinonaktifkan (PacketEvents shared API tetap hidup).");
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

    public EntityMaskManager entityMaskManager() {
        return entityMaskManager;
    }

    public OverrideStore overrideStore() {
        return overrideStore;
    }

    public Metrics metrics() {
        return metrics;
    }

    /** Masker for a world min-height (shared between ChunkDataListener & BlockLeakGuardListener). */
    public ChunkSectionMasker masker(int worldMinY) {
        return maskers.computeIfAbsent(worldMinY, y -> new ChunkSectionMasker(configManager.get(), y));
    }

    public void invalidateMaskerCache() {
        maskers.clear();
    }
}
