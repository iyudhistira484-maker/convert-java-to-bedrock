package net.celestianation.celestiaac;

import net.celestianation.celestiaac.check.CheckEngine;
import net.celestianation.celestiaac.check.CompatExemptions;
import net.celestianation.celestiaac.command.CelestiaACCommand;
import net.celestianation.celestiaac.config.ACConfig;
import net.celestianation.celestiaac.data.PlayerStateManager;
import net.celestianation.celestiaac.discord.DiscordWebhookService;
import net.celestianation.celestiaac.gui.ACMonitorGUI;
import net.celestianation.celestiaac.hook.BedrockDetector;
import net.celestianation.celestiaac.listener.CombatCheckListener;
import net.celestianation.celestiaac.listener.MovementCheckListener;
import net.celestianation.celestiaac.listener.PacketCheckListener;
import net.celestianation.celestiaac.listener.SessionListener;
import net.celestianation.celestiaac.listener.WorldAndInventoryListener;
import net.celestianation.celestiaac.punish.PunishmentManager;
import net.celestianation.celestiaac.visual.AntiEspService;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * CelestiaAC — Custom Cross-Platform Anti-Cheat for Celestia Nation (Anarchy & Earth).
 * Supports Java & Bedrock (Floodgate), ProtocolLib packet checks, Anti-Freecam, Anti-ESP,
 * AutoTotem, built-in/AdvancedBan punishments, Discord webhook alerts, and live GUI monitor.
 */
public final class CelestiaACPlugin extends JavaPlugin {
    private ACConfig acConfig;
    private BedrockDetector bedrock;
    private PlayerStateManager states;
    private DiscordWebhookService webhook;
    private PunishmentManager punishments;
    private CompatExemptions exemptions;
    private CheckEngine engine;
    private AntiEspService antiEsp;
    private PacketCheckListener packetListener;
    private ACMonitorGUI gui;
    private BukkitTask decayTask;
    private boolean protocolLibReady;

    @Override
    public void onEnable() {
        this.acConfig = new ACConfig(this);
        this.bedrock = new BedrockDetector(acConfig.bedrockPrefixFallback());
        this.states = new PlayerStateManager(acConfig, bedrock);
        this.webhook = new DiscordWebhookService(this, acConfig);
        this.punishments = new PunishmentManager(this, acConfig, webhook);
        this.exemptions = new CompatExemptions(acConfig);
        this.engine = new CheckEngine(acConfig, states, webhook, punishments);

        PluginManager pm = Bukkit.getPluginManager();
        this.protocolLibReady = pm.isPluginEnabled("ProtocolLib");
        this.antiEsp = new AntiEspService(this, acConfig, states, protocolLibReady);
        this.gui = new ACMonitorGUI(this, acConfig, states, punishments, webhook, antiEsp, bedrock);

        pm.registerEvents(new SessionListener(this, acConfig, states, antiEsp), this);
        pm.registerEvents(new MovementCheckListener(acConfig, states, engine, exemptions), this);
        pm.registerEvents(new CombatCheckListener(acConfig, states, engine, exemptions), this);
        pm.registerEvents(new WorldAndInventoryListener(acConfig, states, engine, exemptions, antiEsp), this);
        pm.registerEvents(gui, this);

        if (protocolLibReady) {
            this.packetListener = new PacketCheckListener(this, acConfig, states, engine, exemptions, antiEsp);
            this.packetListener.register();
            this.antiEsp.start();
        } else {
            getLogger().warning("ProtocolLib tidak terdeteksi! Check TIMER, BAD_PACKETS (packet), dan Anti-ESP dinonaktifkan.");
        }

        CelestiaACCommand cmdHandler = new CelestiaACCommand(this, acConfig, states, punishments, webhook, antiEsp, bedrock, gui);
        PluginCommand cmd = getCommand("celestiaac");
        if (cmd != null) {
            cmd.setExecutor(cmdHandler);
            cmd.setTabCompleter(cmdHandler);
        }

        // VL & buffer decay every 15 seconds (300 ticks)
        this.decayTask = Bukkit.getScheduler().runTaskTimer(this, states::decayAll, 300L, 300L);

        for (Player p : Bukkit.getOnlinePlayers()) {
            states.getOrCreate(p);
            p.updateCommands();
        }

        if (pm.isPluginEnabled("Themis")) {
            getLogger().warning("PERHATIAN: Plugin 'Themis' terdeteksi di server ini! Menjalankan 2 anti-cheat dengan setback bersamaan "
                    + "dapat menyebabkan false-positive. Disarankan menonaktifkan Themis atau set auto-punish: false sementara.");
        }
        if (pm.isPluginEnabled("AdvancedBan")) {
            getLogger().info("AdvancedBan terdeteksi! Provider hukuman aktif saat ini: " + acConfig.punishmentProvider().toUpperCase()
                    + " (ubah punishments.provider ke 'advancedban' jika ingin ban masuk ke riwayat AdvancedBan).");
        }

        getLogger().info("CelestiaAC v" + getPluginMeta().getVersion() + " aktif! Profil=" + acConfig.serverProfile()
                + ", ProtocolLib=" + protocolLibReady
                + ", Floodgate=" + bedrock.isAvailable()
                + ", Webhook=" + acConfig.webhookEnabled());
    }

    @Override
    public void onDisable() {
        if (decayTask != null) {
            decayTask.cancel();
        }
        if (packetListener != null) {
            packetListener.unregister();
        }
        if (antiEsp != null) {
            antiEsp.stop();
        }
        if (punishments != null) {
            punishments.save();
        }
        if (webhook != null) {
            webhook.shutdown();
        }
        if (states != null) {
            states.clear();
        }
    }

    public void reloadAll() {
        acConfig.reload();
        if (antiEsp != null) {
            antiEsp.start();
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.updateCommands();
        }
        getLogger().info("CelestiaAC dimuat ulang. Profil=" + acConfig.serverProfile());
    }

    public boolean isProtocolLibReady() {
        return protocolLibReady;
    }
}
