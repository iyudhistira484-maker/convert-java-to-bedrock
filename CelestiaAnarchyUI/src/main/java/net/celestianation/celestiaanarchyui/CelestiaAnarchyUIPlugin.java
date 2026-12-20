package net.celestianation.celestiaanarchyui;

import net.celestianation.celestiaanarchyui.command.AdminCommand;
import net.celestianation.celestiaanarchyui.command.MenuCommand;
import net.celestianation.celestiaanarchyui.config.AnarchyConfig;
import net.celestianation.celestiaanarchyui.hook.BedrockBridge;
import net.celestianation.celestiaanarchyui.hook.FloodgateBedrockBridge;
import net.celestianation.celestiaanarchyui.hook.NoOpBedrockBridge;
import net.celestianation.celestiaanarchyui.hook.PlaceholderBridge;
import net.celestianation.celestiaanarchyui.hook.PlaceholderImpl;
import net.celestianation.celestiaanarchyui.listener.PlayerSessionListener;
import net.celestianation.celestiaanarchyui.service.ActionDispatcher;
import net.celestianation.celestiaanarchyui.service.AnarchyUiService;
import net.celestianation.celestiaanarchyui.service.BedrockFormRenderer;
import net.celestianation.celestiaanarchyui.service.JavaCanvasRenderer;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CelestiaAnarchyUIPlugin extends JavaPlugin {
    private AnarchyConfig anarchyConfig;
    private BedrockBridge bedrock;
    private PlaceholderBridge placeholders;
    private AnarchyUiService uiService;
    private final Set<UUID> packLoaded = ConcurrentHashMap.newKeySet();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.anarchyConfig = AnarchyConfig.load(getConfig());

        if (Bukkit.getPluginManager().isPluginEnabled("floodgate")) {
            this.bedrock = new FloodgateBedrockBridge(this);
            getLogger().info("Floodgate terdeteksi: mode Bedrock Cumulus Form aktif (§c§a§u§m / §c§a§u§i).");
        } else {
            this.bedrock = new NoOpBedrockBridge();
        }

        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            this.placeholders = new PlaceholderImpl();
            getLogger().info("PlaceholderAPI terdeteksi: placeholder /menu stats aktif.");
        } else {
            this.placeholders = (p, s) -> s == null ? "" : s;
        }

        getServer().getMessenger().registerOutgoingPluginChannel(this, ActionDispatcher.BUNGEE_CHANNEL);

        ActionDispatcher actions = new ActionDispatcher(this);
        JavaCanvasRenderer javaRenderer = new JavaCanvasRenderer(this, actions);
        BedrockFormRenderer bedrockRenderer = new BedrockFormRenderer(this, bedrock, actions);
        this.uiService = new AnarchyUiService(this, bedrock, javaRenderer, bedrockRenderer);

        PluginCommand menuCmd = getCommand("menu");
        if (menuCmd != null) {
            menuCmd.setExecutor(new MenuCommand(this));
        }
        PluginCommand adminCmd = getCommand("anarchyui");
        if (adminCmd != null) {
            AdminCommand exec = new AdminCommand(this);
            adminCmd.setExecutor(exec);
            adminCmd.setTabCompleter(exec);
        }

        Bukkit.getPluginManager().registerEvents(new PlayerSessionListener(this), this);
        getLogger().info("CelestiaAnarchyUI v" + getPluginMeta().getVersion() + " aktif! (/menu, tanpa item hotbar)");
    }

    @Override
    public void onDisable() {
        getServer().getMessenger().unregisterOutgoingPluginChannel(this, ActionDispatcher.BUNGEE_CHANNEL);
        packLoaded.clear();
    }

    public void reloadPluginConfig() {
        reloadConfig();
        this.anarchyConfig = AnarchyConfig.load(getConfig());
    }

    public AnarchyConfig anarchyConfig() { return anarchyConfig; }
    public BedrockBridge bedrock() { return bedrock; }
    public PlaceholderBridge placeholders() { return placeholders; }
    public AnarchyUiService uiService() { return uiService; }

    public void markPackLoaded(UUID uuid, boolean loaded) {
        if (loaded) {
            packLoaded.add(uuid);
        } else {
            packLoaded.remove(uuid);
        }
    }

    public boolean hasLoadedPack(UUID uuid) {
        // When RP pushing is managed externally (proxy/client), allow canvas via fallback?
        // Only treat explicitly loaded packs as canvas-ready; if rpEnabled=false we still
        // check whether user wants canvas or fallback — safest default is: fallback ONLY if
        // rpEnabled=true and declined; if rpEnabled=false, assume server/proxy handles RP.
        if (!anarchyConfig.rpEnabled()) {
            return true;
        }
        return packLoaded.contains(uuid);
    }

    public void clearPackState(UUID uuid) {
        packLoaded.remove(uuid);
    }
}
