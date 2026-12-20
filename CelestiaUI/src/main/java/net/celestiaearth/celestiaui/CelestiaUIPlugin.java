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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class CelestiaUIPlugin extends JavaPlugin {
    public record RegisteredCommand(PluginCommand command, String moduleKey) {}

    private final List<RegisteredCommand> registeredCommands = new ArrayList<>();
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
        updateOnlineCommands();

        if (Bukkit.getPluginManager().isPluginEnabled("CommandWhitelist")) {
            getLogger().info("CommandWhitelist terdeteksi: CelestiaUI menjaga saran tab untuk perintah yang diizinkan pemain "
                    + "(general.ensure_command_suggestions). Tambahkan juga 'cmenu, profile, cmap, cteleport, ctpa, cearthrtp, "
                    + "crules, cvote, cguide, ctop, crank, creport, cbug, csettings, coords, welcome, changelog' ke "
                    + "plugins/CommandWhitelist/config.yml jika plugin tersebut ikut memblokir eksekusi non-OP.");
        }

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
        updateOnlineCommands();
        getLogger().info("CelestiaUI dimuat ulang. Floodgate=" + bedrock.isAvailable()
                + ", PlaceholderAPI=" + papi.isAvailable());
    }

    public List<RegisteredCommand> registeredCommands() {
        return Collections.unmodifiableList(registeredCommands);
    }

    public void updateOnlineCommands() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.updateCommands();
        }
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
        registeredCommands.clear();
        CelestiaUICommand adminCmd = new CelestiaUICommand(this, configManager);
        bind("celestiaui", null, adminCmd, adminCmd);

        ProfileCommand profileCmd = new ProfileCommand(configManager, router);
        bind("profile", "profile", profileCmd, profileCmd);

        bind("welcome", "welcome", new ModuleCommand(configManager, router, "welcome", router::openWelcome), null);
        bind("cmenu", "quick_hub", new ModuleCommand(configManager, router, "quick_hub", router::openQuickHub), null);
        bind("crules", "rules", new ModuleCommand(configManager, router, "rules", router::openRules), null);
        bind("cvote", "vote", new ModuleCommand(configManager, router, "vote", router::openVote), null);
        bind("changelog", "changelog", new ModuleCommand(configManager, router, "changelog", router::openChangelog), null);
        bind("cmap", "map", new ModuleCommand(configManager, router, "map", router::openMap), null);
        bind("coords", "coords_bar", new ModuleCommand(configManager, router, "coords_bar", router::toggleCoords), null);
        bind("csettings", "settings", new ModuleCommand(configManager, router, "settings", router::openSettings), null);
        bind("cguide", "guide", new ModuleCommand(configManager, router, "guide", router::openGuide), null);

        TeleportCommand teleportCmd = new TeleportCommand(configManager, router);
        bind("cteleport", "teleport", teleportCmd, teleportCmd);

        ReportCommand reportCmd = new ReportCommand(configManager, router, false);
        bind("creport", "report", reportCmd, reportCmd);

        ReportCommand bugCmd = new ReportCommand(configManager, router, true);
        bind("cbug", "report", bugCmd, bugCmd);

        bind("ctop", "top", new ModuleCommand(configManager, router, "top", p -> router.openTop(p, 0)), null);
        bind("crank", "rank", new ModuleCommand(configManager, router, "rank", router::openRanks), null);
        bind("cearthrtp", "earth_rtp", new ModuleCommand(configManager, router, "earth_rtp", router::openEarthRtp), null);
    }

    private void bind(String name, String moduleKey, CommandExecutor executor, TabCompleter completer) {
        PluginCommand cmd = getCommand(name);
        if (cmd == null) {
            getLogger().warning("Perintah tidak ditemukan di plugin.yml: " + name);
            return;
        }
        cmd.setExecutor(executor);
        if (completer != null) {
            cmd.setTabCompleter(completer);
        }
        registeredCommands.add(new RegisteredCommand(cmd, moduleKey));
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
