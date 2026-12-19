package net.celestianation.celestiahubui;

import net.celestianation.celestiahubui.command.AdminCommand;
import net.celestianation.celestiahubui.command.ChubCommand;
import net.celestianation.celestiahubui.config.HubConfig;
import net.celestianation.celestiahubui.hook.BedrockBridge;
import net.celestianation.celestiahubui.hook.FloodgateBedrockBridge;
import net.celestianation.celestiahubui.hook.NoOpBedrockBridge;
import net.celestianation.celestiahubui.hook.PlaceholderBridge;
import net.celestianation.celestiahubui.hook.PlaceholderImpl;
import net.celestianation.celestiahubui.listener.PlayerSessionListener;
import net.celestianation.celestiahubui.service.ActionDispatcher;
import net.celestianation.celestiahubui.service.BedrockFormRenderer;
import net.celestianation.celestiahubui.service.HubUiService;
import net.celestianation.celestiahubui.service.JavaCanvasScreenRenderer;
import net.celestianation.celestiahubui.service.ServerStatusTracker;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class CelestiaHubUIPlugin extends JavaPlugin {
    private volatile HubConfig hubConfig;
    private BedrockBridge bedrockBridge = new NoOpBedrockBridge();
    private PlaceholderBridge placeholderBridge = PlaceholderBridge.none();
    private ActionDispatcher actionDispatcher;
    private ServerStatusTracker statusTracker;
    private HubUiService uiService;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadHubConfig();

        getServer().getMessenger().registerOutgoingPluginChannel(this, ActionDispatcher.BUNGEECORD_CHANNEL);
        statusTracker = new ServerStatusTracker(this);
        getServer().getMessenger().registerIncomingPluginChannel(this, ActionDispatcher.BUNGEECORD_CHANNEL, statusTracker);
        statusTracker.start();

        if (Bukkit.getPluginManager().isPluginEnabled("floodgate")) {
            bedrockBridge = new FloodgateBedrockBridge(this);
            getLogger().info("Floodgate detected: Bedrock SimpleForm renderer enabled.");
        } else {
            bedrockBridge = new NoOpBedrockBridge();
            if (hubConfig.warnIfFloodgateMissing()) {
                getLogger().warning("Floodgate plugin is NOT installed on this Hub server. "
                        + "If Geyser+Floodgate run on your Velocity proxy, install Floodgate on Hub too "
                        + "(with the proxy key.pem copied and send-floodgate-data: true) so Bedrock forms work.");
            }
        }

        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            placeholderBridge = new PlaceholderImpl();
            getLogger().info("PlaceholderAPI detected: optional placeholders enabled.");
        } else {
            placeholderBridge = PlaceholderBridge.none();
        }

        if (Bukkit.getPluginManager().isPluginEnabled("DeluxeHub")) {
            getLogger().info("DeluxeHub detected: primary command registered as /chub (no /hub override).");
        }
        if (Bukkit.getPluginManager().isPluginEnabled("CommandWhitelist")) {
            getLogger().info("CommandWhitelist detected: add 'chub', 'hubui', 'gameselector' to your whitelist for non-OP players.");
        }

        if (hubConfig.packSendOnJoin() && !hubConfig.hasValidPackConfig()) {
            getLogger().warning("resource-pack.send-on-join is true, but url or 40-hex sha1 is missing/invalid. "
                    + "Java pack will NOT be pushed until both are set.");
        }

        actionDispatcher = new ActionDispatcher(this);
        JavaCanvasScreenRenderer javaRenderer = new JavaCanvasScreenRenderer(this, actionDispatcher);
        BedrockFormRenderer bedrockRenderer = new BedrockFormRenderer(this, bedrockBridge, actionDispatcher);
        uiService = new HubUiService(this, bedrockBridge, javaRenderer, bedrockRenderer, actionDispatcher);

        getServer().getPluginManager().registerEvents(new PlayerSessionListener(this, uiService), this);

        PluginCommand chubCmd = getCommand("chub");
        if (chubCmd != null) {
            ChubCommand executor = new ChubCommand(this, uiService, actionDispatcher);
            chubCmd.setExecutor(executor);
            chubCmd.setTabCompleter(executor);
        } else {
            getLogger().severe("Failed to register command 'chub' from plugin.yml.");
        }

        PluginCommand adminCmd = getCommand("celestiahub");
        if (adminCmd != null) {
            AdminCommand executor = new AdminCommand(this, uiService);
            adminCmd.setExecutor(executor);
            adminCmd.setTabCompleter(executor);
        } else {
            getLogger().severe("Failed to register command 'celestiahub' from plugin.yml.");
        }

        getLogger().info("CelestiaHubUI v" + getPluginMeta().getVersion() + " enabled (Hub-only, non-inventory).");
    }

    @Override
    public void onDisable() {
        if (statusTracker != null) {
            statusTracker.stop();
        }
        if (uiService != null) {
            uiService.shutdown();
        }
        getServer().getMessenger().unregisterIncomingPluginChannel(this, ActionDispatcher.BUNGEECORD_CHANNEL);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this, ActionDispatcher.BUNGEECORD_CHANNEL);
        getLogger().info("CelestiaHubUI disabled.");
    }

    public void reloadHubConfig() {
        reloadConfig();
        hubConfig = HubConfig.from(getConfig());
    }

    public HubConfig hubConfig() {
        return hubConfig;
    }

    public BedrockBridge bedrockBridge() {
        return bedrockBridge;
    }

    public PlaceholderBridge placeholders() {
        return placeholderBridge;
    }

    public ServerStatusTracker statusTracker() {
        return statusTracker;
    }
}
