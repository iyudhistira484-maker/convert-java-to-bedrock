package net.celestianation.celestiaanarchyui;

import net.celestianation.celestiaanarchyui.command.AdminCommand;
import net.celestianation.celestiaanarchyui.command.MenuCommand;
import net.celestianation.celestiaanarchyui.command.ProfilCommand;
import net.celestianation.celestiaanarchyui.command.TpaMenuCommand;
import net.celestianation.celestiaanarchyui.config.AnarchyConfig;
import net.celestianation.celestiaanarchyui.hook.BedrockBridge;
import net.celestianation.celestiaanarchyui.hook.FloodgateBedrockBridge;
import net.celestianation.celestiaanarchyui.hook.NoOpBedrockBridge;
import net.celestianation.celestiaanarchyui.hook.PlaceholderBridge;
import net.celestianation.celestiaanarchyui.hook.PlaceholderImpl;
import net.celestianation.celestiaanarchyui.listener.PlayerSessionListener;
import net.celestianation.celestiaanarchyui.listener.TpaCommandListener;
import net.celestianation.celestiaanarchyui.service.ActionDispatcher;
import net.celestianation.celestiaanarchyui.service.AnarchyUiService;
import net.celestianation.celestiaanarchyui.service.BedrockFormRenderer;
import net.celestianation.celestiaanarchyui.service.CombatTagTracker;
import net.celestianation.celestiaanarchyui.service.JavaCanvasRenderer;
import net.celestianation.celestiaanarchyui.service.PlayerHeadCache;
import net.celestianation.celestiaanarchyui.service.TpaTracker;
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
    private CombatTagTracker combatTracker;
    private TpaTracker tpaTracker;
    private PlayerHeadCache headCache;
    private AnarchyUiService uiService;
    private final Set<UUID> packLoaded = ConcurrentHashMap.newKeySet();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.anarchyConfig = AnarchyConfig.load(getConfig());

        if (Bukkit.getPluginManager().isPluginEnabled("floodgate")) {
            this.bedrock = new FloodgateBedrockBridge(this);
            getLogger().info("Floodgate terdeteksi: Bedrock Cumulus UI v29 aktif (§c§a§u§m/u/p/s/w/t/h/i + live_player_renderer + INFO btn + collection_details).");
        } else {
            this.bedrock = new NoOpBedrockBridge();
        }

        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            this.placeholders = new PlaceholderImpl();
            getLogger().info("PlaceholderAPI terdeteksi: live status & /profil aktif.");
        } else {
            this.placeholders = (p, s) -> s == null ? "" : s;
        }

        this.combatTracker = new CombatTagTracker(this);
        this.tpaTracker = new TpaTracker(this);
        this.headCache = new PlayerHeadCache();
        getServer().getMessenger().registerOutgoingPluginChannel(this, ActionDispatcher.BUNGEE_CHANNEL);

        ActionDispatcher actions = new ActionDispatcher(this);
        JavaCanvasRenderer javaRenderer = new JavaCanvasRenderer(this, actions);
        BedrockFormRenderer bedrockRenderer = new BedrockFormRenderer(this, bedrock, actions);
        this.uiService = new AnarchyUiService(this, bedrock, javaRenderer, bedrockRenderer);

        PluginCommand menuCmd = getCommand("menu");
        if (menuCmd != null) {
            menuCmd.setExecutor(new MenuCommand(this));
        }
        PluginCommand profilCmd = getCommand("profil");
        if (profilCmd != null) {
            profilCmd.setExecutor(new ProfilCommand(this));
        }
        PluginCommand tpaMenuCmd = getCommand("tpamenu");
        if (tpaMenuCmd != null) {
            tpaMenuCmd.setExecutor(new TpaMenuCommand(this));
        }
        PluginCommand adminCmd = getCommand("anarchyui");
        if (adminCmd != null) {
            AdminCommand exec = new AdminCommand(this);
            adminCmd.setExecutor(exec);
            adminCmd.setTabCompleter(exec);
        }

        Bukkit.getPluginManager().registerEvents(new PlayerSessionListener(this), this);
        Bukkit.getPluginManager().registerEvents(new TpaCommandListener(this), this);
        Bukkit.getPluginManager().registerEvents(combatTracker, this);
        Bukkit.getScheduler().runTaskLater(this, tpaTracker::logCommandOwners, 20L);
        getLogger().info("CelestiaAnarchyUI v" + getPluginMeta().getVersion() + " aktif! (/menu, /profil, /tpamenu, Bedrock Auto-TPA Popup, Utilitas, Combat-Guard)");
    }

    @Override
    public void onDisable() {
        getServer().getMessenger().unregisterOutgoingPluginChannel(this, ActionDispatcher.BUNGEE_CHANNEL);
        if (tpaTracker != null) {
            tpaTracker.clearAll();
        }
        if (headCache != null) {
            headCache.shutdown();
        }
        packLoaded.clear();
    }

    public void reloadPluginConfig() {
        reloadConfig();
        this.anarchyConfig = AnarchyConfig.load(getConfig());
    }

    public AnarchyConfig anarchyConfig() { return anarchyConfig; }
    public BedrockBridge bedrock() { return bedrock; }
    public PlaceholderBridge placeholders() { return placeholders; }
    public CombatTagTracker combatTracker() { return combatTracker; }
    public TpaTracker tpaTracker() { return tpaTracker; }
    public PlayerHeadCache headCache() { return headCache; }
    public AnarchyUiService uiService() { return uiService; }

    public void markPackLoaded(UUID uuid, boolean loaded) {
        if (loaded) {
            packLoaded.add(uuid);
        } else {
            packLoaded.remove(uuid);
        }
    }

    public boolean hasLoadedPack(UUID uuid) {
        if (!anarchyConfig.rpEnabled()) {
            return true;
        }
        return packLoaded.contains(uuid);
    }

    public void clearPackState(UUID uuid) {
        packLoaded.remove(uuid);
    }
}
