package net.celestianation.celestiahubui;

import net.celestianation.celestiahubui.command.AdminCommand;
import net.celestianation.celestiahubui.command.ChubCommand;
import net.celestianation.celestiahubui.config.HubConfig;
import net.celestianation.celestiahubui.config.StatusBadge;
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

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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

    /**
     * Update a realm's status-badge in config.yml (preserving comments when possible)
     * and immediately reload HubConfig in memory.
     */
    public String setGameStatusBadge(String realmInput, StatusBadge badge) {
        String key = switch (realmInput.trim().toLowerCase(Locale.ROOT)) {
            case "earth", "celestiaearth", "celestia-earth" -> "survival";
            case "unknown", "secret" -> "skyblock";
            case "anarchy", "celestiaanarchy", "celestia-anarchy" -> "kitpvp";
            default -> realmInput.trim().toLowerCase(Locale.ROOT);
        };
        HubConfig current = hubConfig();
        String matchedId = null;
        for (var card : current.games()) {
            if (card.id().equalsIgnoreCase(key) || card.name().equalsIgnoreCase(realmInput.trim())) {
                matchedId = card.id();
                break;
            }
        }
        if (matchedId == null) {
            return null;
        }
        if (!patchStatusBadgeInFile(matchedId, badge.configKey())) {
            List<Map<?, ?>> rawList = getConfig().getMapList("games");
            List<Map<String, Object>> updated = new ArrayList<>();
            for (Map<?, ?> raw : rawList) {
                Map<String, Object> copy = new LinkedHashMap<>();
                for (Map.Entry<?, ?> e : raw.entrySet()) {
                    copy.put(String.valueOf(e.getKey()), e.getValue());
                }
                if (matchedId.equalsIgnoreCase(String.valueOf(copy.get("id")))) {
                    copy.put("status-badge", badge.configKey());
                }
                updated.add(copy);
            }
            getConfig().set("games", updated);
            saveConfig();
        }
        reloadHubConfig();
        return matchedId;
    }

    private boolean patchStatusBadgeInFile(String gameId, String badgeValue) {
        File cfgFile = new File(getDataFolder(), "config.yml");
        if (!cfgFile.exists()) {
            return false;
        }
        try {
            String content = Files.readString(cfgFile.toPath(), StandardCharsets.UTF_8);
            String[] lines = content.split("\n", -1);
            Pattern idPat = Pattern.compile("^(\\s*)-\\s+id:\\s*\"?" + Pattern.quote(gameId) + "\"?\\s*$");
            Pattern badgePat = Pattern.compile("^(\\s*)status-badge:\\s*.*$");
            int idLine = -1;
            String baseIndent = "";
            for (int i = 0; i < lines.length; i++) {
                Matcher m = idPat.matcher(lines[i].replace("\r", ""));
                if (m.matches()) {
                    idLine = i;
                    baseIndent = m.group(1) + "  ";
                    break;
                }
            }
            if (idLine < 0) {
                return false;
            }
            int nextEntry = lines.length;
            for (int i = idLine + 1; i < lines.length; i++) {
                String clean = lines[i].replace("\r", "");
                if (clean.matches("^\\s*-\\s+id:.*$") || (clean.matches("^[a-zA-Z].*"))) {
                    nextEntry = i;
                    break;
                }
            }
            int badgeLine = -1;
            for (int i = idLine + 1; i < nextEntry; i++) {
                Matcher m = badgePat.matcher(lines[i].replace("\r", ""));
                if (m.matches()) {
                    badgeLine = i;
                    baseIndent = m.group(1);
                    break;
                }
            }
            String cr = content.contains("\r\n") ? "\r" : "";
            String newLine = baseIndent + "status-badge: \"" + badgeValue + "\"" + cr;
            List<String> out = new ArrayList<>(List.of(lines));
            if (badgeLine >= 0) {
                out.set(badgeLine, newLine);
            } else {
                out.add(idLine + 1, newLine);
            }
            Files.writeString(cfgFile.toPath(), String.join("\n", out), StandardCharsets.UTF_8);
            return true;
        } catch (IOException ex) {
            getLogger().log(Level.WARNING, "Could not patch status-badge in config.yml directly; falling back to saveConfig().", ex);
            return false;
        }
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
