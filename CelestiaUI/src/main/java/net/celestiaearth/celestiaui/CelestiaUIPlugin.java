package net.celestiaearth.celestiaui;

import net.celestiaearth.celestiaui.command.CelestiaUICommand;
import net.celestiaearth.celestiaui.command.ModuleCommand;
import net.celestiaearth.celestiaui.command.ProfileCommand;
import net.celestiaearth.celestiaui.command.ReportCommand;
import net.celestiaearth.celestiaui.command.TeleportCommand;
import net.celestiaearth.celestiaui.config.ConfigManager;
import net.celestiaearth.celestiaui.data.PlayerDataStore;
import net.celestiaearth.celestiaui.hook.BedrockBridge;
import net.celestiaearth.celestiaui.hook.FloodgateBedrockBridge;
import net.celestiaearth.celestiaui.hook.NoOpBedrockBridge;
import net.celestiaearth.celestiaui.hook.PlaceholderBridge;
import net.celestiaearth.celestiaui.hook.PlaceholderImpl;
import net.celestiaearth.celestiaui.listener.PlayerSessionListener;
import net.celestiaearth.celestiaui.service.CombatTagTracker;
import net.celestiaearth.celestiaui.service.CoordsBarTask;
import net.celestiaearth.celestiaui.service.HubTransferService;
import net.celestiaearth.celestiaui.service.UIRouter;
import net.celestiaearth.celestiaui.util.CooldownManager;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class CelestiaUIPlugin extends JavaPlugin {
    private ConfigManager configManager;
    private PlayerDataStore dataStore;
    private CooldownManager cooldowns;
    private CoordsBarTask coordsBarTask;
    private CombatTagTracker combatTracker;
    private HubTransferService hubTransfer;
    private UIRouter router;

    @Override
    public void onEnable() {
        this.configManager = new ConfigManager(this);
        this.dataStore = new PlayerDataStore(this);
        this.cooldowns = new CooldownManager();
        this.coordsBarTask = new CoordsBarTask(this, configManager);
        this.combatTracker = new CombatTagTracker(configManager);
        this.hubTransfer = new HubTransferService(this, configManager, combatTracker);

        getServer().getMessenger().registerOutgoingPluginChannel(this, HubTransferService.BUNGEE_CHANNEL);

        BedrockBridge bedrock = createBedrockBridge();
        PlaceholderBridge papi = createPlaceholderBridge();
        this.router = new UIRouter(this, configManager, dataStore, cooldowns, coordsBarTask, hubTransfer, bedrock, papi);

        registerCommands();
        Bukkit.getPluginManager().registerEvents(
                new PlayerSessionListener(this, configManager, dataStore, cooldowns, coordsBarTask, router),
                this
        );
        Bukkit.getPluginManager().registerEvents(combatTracker, this);

        restoreOnlineCoordsState();
        coordsBarTask.start();

        getLogger().info("CelestiaUI aktif! Floodgate=" + bedrock.isAvailable()
                + ", PlaceholderAPI=" + papi.isAvailable());
    }

    @Override
    public void onDisable() {
        if (coordsBarTask != null) {
            coordsBarTask.stop();
            coordsBarTask.clearAll();
        }
        if (cooldowns != null) {
            cooldowns.clear();
        }
        if (router != null) {
            router.shutdown();
        }
    }

    public void reloadSuite() {
        configManager.reload();
        BedrockBridge bedrock = createBedrockBridge();
        PlaceholderBridge papi = createPlaceholderBridge();
        router.updateHooks(bedrock, papi);
        coordsBarTask.clearAll();
        restoreOnlineCoordsState();
        coordsBarTask.start();
        getLogger().info("CelestiaUI dimuat ulang. Floodgate=" + bedrock.isAvailable()
                + ", PlaceholderAPI=" + papi.isAvailable());
    }

    private void restoreOnlineCoordsState() {
        if (!configManager.isModuleEnabled("coords_bar")) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (dataStore.isCoordsEnabled(player)) {
                coordsBarTask.setEnabled(player.getUniqueId(), true);
            }
        }
    }

    private void registerCommands() {
        CelestiaUICommand adminCmd = new CelestiaUICommand(this, configManager);
        bind("celestiaui", adminCmd, adminCmd);

        ProfileCommand profileCmd = new ProfileCommand(configManager, router);
        bind("profile", profileCmd, profileCmd);

        bind("welcome", new ModuleCommand(configManager, router, "welcome", router::openWelcome), null);
        bind("cmenu", new ModuleCommand(configManager, router, "quick_hub", router::openQuickHub), null);
        bind("crules", new ModuleCommand(configManager, router, "rules", router::openRules), null);
        bind("cvote", new ModuleCommand(configManager, router, "vote", router::openVote), null);
        bind("changelog", new ModuleCommand(configManager, router, "changelog", router::openChangelog), null);
        bind("cmap", new ModuleCommand(configManager, router, "map", router::openMap), null);
        bind("coords", new ModuleCommand(configManager, router, "coords_bar", router::toggleCoords), null);
        bind("csettings", new ModuleCommand(configManager, router, "settings", router::openSettings), null);
        bind("cguide", new ModuleCommand(configManager, router, "guide", router::openGuide), null);

        TeleportCommand teleportCmd = new TeleportCommand(configManager, router);
        bind("cteleport", teleportCmd, teleportCmd);

        ReportCommand reportCmd = new ReportCommand(configManager, router, false);
        bind("creport", reportCmd, reportCmd);

        ReportCommand bugCmd = new ReportCommand(configManager, router, true);
        bind("cbug", bugCmd, bugCmd);

        bind("ctop", new ModuleCommand(configManager, router, "top", p -> router.openTop(p, 0)), null);
        bind("crank", new ModuleCommand(configManager, router, "rank", router::openRanks), null);
        bind("cearthrtp", new ModuleCommand(configManager, router, "earth_rtp", router::openEarthRtp), null);
    }

    private void bind(String name, CommandExecutor executor, TabCompleter completer) {
        PluginCommand cmd = getCommand(name);
        if (cmd == null) {
            getLogger().warning("Perintah tidak ditemukan di plugin.yml: " + name);
            return;
        }
        cmd.setExecutor(executor);
        if (completer != null) {
            cmd.setTabCompleter(completer);
        }
    }

    private BedrockBridge createBedrockBridge() {
        PluginManager pm = Bukkit.getPluginManager();
        if (pm.isPluginEnabled("floodgate")) {
            try {
                return new FloodgateBedrockBridge(this);
            } catch (Throwable t) {
                getLogger().warning("Gagal memuat bridge Floodgate: " + t.getMessage());
            }
        }
        return new NoOpBedrockBridge();
    }

    private PlaceholderBridge createPlaceholderBridge() {
        PluginManager pm = Bukkit.getPluginManager();
        if (pm.isPluginEnabled("PlaceholderAPI")) {
            try {
                return new PlaceholderImpl();
            } catch (Throwable t) {
                getLogger().warning("Gagal memuat bridge PlaceholderAPI: " + t.getMessage());
            }
        }
        return PlaceholderBridge.none();
    }
}
