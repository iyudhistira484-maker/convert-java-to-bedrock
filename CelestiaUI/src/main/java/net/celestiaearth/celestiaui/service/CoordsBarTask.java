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
                "<#90BFB1>X</#90BFB1> <#F3ECDC>{x}</#F3ECDC> <#C9BC9C>·</#C9BC9C> <#90BFB1>Y</#90BFB1> <#F3ECDC>{y}</#F3ECDC> <#C9BC9C>·</#C9BC9C> <#90BFB1>Z</#90BFB1> <#F3ECDC>{z}</#F3ECDC> <#6CE5C7>◇</#6CE5C7> <#F3ECDC><bold>{facing}</bold></#F3ECDC>"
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
