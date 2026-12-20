package net.celestianation.celestiaanarchyui.service;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Locale;

public final class ActionDispatcher {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    public static final String BUNGEE_CHANNEL = "BungeeCord";

    private final CelestiaAnarchyUIPlugin plugin;

    public ActionDispatcher(CelestiaAnarchyUIPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean checkCombatGuard(Player player, String featureId) {
        if (!plugin.anarchyConfig().isCombatBlocked(featureId)) {
            return false;
        }
        int rem = plugin.combatTracker().remainingSeconds(player.getUniqueId());
        if (rem > 0) {
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.55f, 1.0f);
            player.sendMessage(MM.deserialize(plugin.anarchyConfig().prefix()
                    + "<#DC5CEB>Tidak bisa memakai <white>" + featureId.toUpperCase(Locale.ROOT)
                    + "<#DC5CEB> saat sedang combat! <dark_gray>(<#C6DEFF>Sisa " + rem + "s<dark_gray>)"));
            return true;
        }
        return false;
    }

    public void runCommand(Player player, String featureId) {
        if (player == null || !player.isOnline()) {
            return;
        }
        if (checkCombatGuard(player, featureId)) {
            return;
        }
        String cmd = plugin.anarchyConfig().commandFor(featureId);
        if (cmd.isBlank()) {
            player.sendMessage(MM.deserialize(plugin.anarchyConfig().prefix() + "<red>Fitur ini belum dikonfigurasi."));
            return;
        }
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.45f, 1.15f);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                player.performCommand(cmd);
            }
        });
    }

    public void connectHub(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        if (checkCombatGuard(player, "hub")) {
            return;
        }
        String target = plugin.anarchyConfig().hubServer();
        if (target == null || target.isBlank()) {
            player.sendMessage(MM.deserialize(plugin.anarchyConfig().prefix() + "<red>Server Hub belum dikonfigurasi."));
            return;
        }
        player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.45f, 1.25f);
        player.sendMessage(MM.deserialize(plugin.anarchyConfig().prefix()
                + "<white>Menghubungkan ke <#94BCFC>" + MM.escapeTags(target) + "<white>..."));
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
