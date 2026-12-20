package net.celestiaearth.celestiaui.service;

import net.celestiaearth.celestiaui.config.ConfigManager;
import net.celestiaearth.celestiaui.util.DirectionUtil;
import net.celestiaearth.celestiaui.util.TextUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Optional ActionBar coordinates task (Module 7). Default OFF per player so it does
 * not flicker with AuraSkills or Jobs ActionBar messages unless explicitly enabled.
 */
public final class CoordsBarTask {
    private final Plugin plugin;
    private final ConfigManager config;
    private final Set<UUID> enabledPlayers = ConcurrentHashMap.newKeySet();
    private BukkitTask task;

    public CoordsBarTask(Plugin plugin, ConfigManager config) {
        this.plugin = plugin;
        this.config = config;
    }

    public void start() {
        stop();
        if (!config.isModuleEnabled("coords_bar")) {
            return;
        }
        long interval = config.coordsUpdateIntervalTicks();
        this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, interval, interval);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    public void setEnabled(UUID uuid, boolean enabled) {
        if (enabled) {
            enabledPlayers.add(uuid);
        } else {
            enabledPlayers.remove(uuid);
        }
    }

    public boolean isEnabled(UUID uuid) {
        return enabledPlayers.contains(uuid);
    }

    public void remove(UUID uuid) {
        enabledPlayers.remove(uuid);
    }

    public void clearAll() {
        enabledPlayers.clear();
    }

    private void tick() {
        if (enabledPlayers.isEmpty()) {
            return;
        }
        String template = config.string(
                "coords_bar.format",
                "<#94A3B8>X</#94A3B8> <#F1F5F9>{x}</#F1F5F9> <#64748B>·</#64748B> <#94A3B8>Y</#94A3B8> <#F1F5F9>{y}</#F1F5F9> <#64748B>·</#64748B> <#94A3B8>Z</#94A3B8> <#F1F5F9>{z}</#F1F5F9> <#60A5FA>◇</#60A5FA> <#F1F5F9><bold>{facing}</bold></#F1F5F9>"
        );
        for (UUID uuid : enabledPlayers) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || !player.isOnline()) {
                enabledPlayers.remove(uuid);
                continue;
            }
            Location loc = player.getLocation();
            String formatted = template
                    .replace("{x}", String.valueOf(loc.getBlockX()))
                    .replace("{y}", String.valueOf(loc.getBlockY()))
                    .replace("{z}", String.valueOf(loc.getBlockZ()))
                    .replace("{facing}", DirectionUtil.shortFacing(loc.getYaw()))
                    .replace("{facing_full}", DirectionUtil.fullFacing(loc.getYaw()));
            Component bar = TextUtil.mm(formatted);
            player.sendActionBar(bar);
        }
    }
}
