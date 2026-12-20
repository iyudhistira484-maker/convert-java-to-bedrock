package net.celestiaearth.celestiaui.service;

import net.celestiaearth.celestiaui.config.ConfigManager;
import net.celestiaearth.celestiaui.util.TextUtil;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Transfers players back to the Velocity Hub server via BungeeCord "Connect" plugin message,
 * matching CelestiaAnarchyUI's ActionDispatcher#connectHub with PvP combat-guard protection.
 */
public final class HubTransferService {
    public static final String BUNGEE_CHANNEL = "BungeeCord";

    private final Plugin plugin;
    private final ConfigManager config;
    private final CombatTagTracker combatTracker;

    public HubTransferService(Plugin plugin, ConfigManager config, CombatTagTracker combatTracker) {
        this.plugin = plugin;
        this.config = config;
        this.combatTracker = combatTracker;
    }

    public int remainingCombatSeconds(Player player) {
        return player == null ? 0 : combatTracker.remainingSeconds(player.getUniqueId());
    }

    public void connectHub(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        if (!config.hubEnabled()) {
            player.sendMessage(TextUtil.mm(config.chatPrefix() + "<#9A9184>Tombol Kembali ke Hub sedang dinonaktifkan.</#9A9184>"));
            return;
        }
        int rem = combatTracker.remainingSeconds(player.getUniqueId());
        if (rem > 0) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.55f, 1.0f);
            player.sendMessage(TextUtil.mm(config.chatPrefix()
                    + "<#DC5CEB>Tidak bisa memakai <white>HUB<#DC5CEB> saat sedang combat! <dark_gray>(<#C6DEFF>Sisa "
                    + rem + "s<dark_gray>)"));
            return;
        }
        String target = config.hubServer();
        if (target == null || target.isBlank()) {
            player.sendMessage(TextUtil.mm(config.chatPrefix() + "<red>Server Hub belum dikonfigurasi.</red>"));
            return;
        }
        player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.45f, 1.25f);
        player.sendMessage(TextUtil.mm(config.chatPrefix()
                + "<white>Menghubungkan ke <#94BCFC>" + TextUtil.escapeTags(target) + "<white>..."));
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeUTF("Connect");
            out.writeUTF(target);
            player.sendPluginMessage(plugin, BUNGEE_CHANNEL, bytes.toByteArray());
        } catch (IOException ex) {
            plugin.getLogger().warning("Gagal mengirim pesan BungeeCord Connect ke " + target + ": " + ex.getMessage());
        }
    }
}
