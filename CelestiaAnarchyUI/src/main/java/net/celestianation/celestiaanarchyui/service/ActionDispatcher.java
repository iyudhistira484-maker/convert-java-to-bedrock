package net.celestianation.celestiaanarchyui.service;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;

public final class ActionDispatcher {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    public static final String BUNGEE_CHANNEL = "BungeeCord";

    private final CelestiaAnarchyUIPlugin plugin;

    public ActionDispatcher(CelestiaAnarchyUIPlugin plugin) {
        this.plugin = plugin;
    }

    public void runCommand(Player player, String featureId) {
        if (player == null || !player.isOnline()) {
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
        String target = plugin.anarchyConfig().hubServer();
        if (target == null || target.isBlank()) {
            player.sendMessage(MM.deserialize(plugin.anarchyConfig().prefix() + "<red>Server Hub belum dikonfigurasi."));
            return;
        }
        player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.45f, 1.25f);
        player.sendMessage(MM.deserialize(plugin.anarchyConfig().prefix()
                + "<white>Menghubungkan ke <#F5C542>" + MM.escapeTags(target) + "<white>..."));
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
