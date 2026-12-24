package net.celestiaearth.wings;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CelestiaWingsPlugin extends JavaPlugin implements Listener {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final Map<UUID, ActiveWing> activeWings = new ConcurrentHashMap<>();
    private BukkitTask tickTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);

        WingCommand cmd = new WingCommand(this);
        PluginCommand pc = getCommand("cwings");
        if (pc != null) {
            pc.setExecutor(cmd);
            pc.setTabCompleter(cmd);
        }

        tickTask = Bukkit.getScheduler().runTaskTimer(this, this::tickAll, 1L, 1L);
        getLogger().info("CelestiaWings v" + getPluginMeta().getVersion()
                + " enabled with " + WingCatalog.all().size() + " epic 3.5b clean pixel-animated wings!");
    }

    @Override
    public void onDisable() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        for (ActiveWing w : activeWings.values()) {
            w.destroy();
        }
        activeWings.clear();
    }

    private void tickAll() {
        Iterator<Map.Entry<UUID, ActiveWing>> it = activeWings.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, ActiveWing> entry = it.next();
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p == null || !p.isOnline()) {
                entry.getValue().destroy();
                it.remove();
                continue;
            }
            if (!entry.getValue().tick(p)) {
                entry.getValue().destroy();
                it.remove();
            }
        }
    }

    public void equip(Player player, WingCatalog.WingSpec spec) {
        remove(player);
        activeWings.put(player.getUniqueId(), new ActiveWing(this, player, spec));
    }

    public void toggle(Player player, WingCatalog.WingSpec spec) {
        ActiveWing cur = activeWings.get(player.getUniqueId());
        if (cur != null && cur.spec().id().equals(spec.id())) {
            remove(player);
            sendMsg(player, getConfig().getString("messages.removed", "Sayap dilepas."));
        } else {
            equip(player, spec);
            String m = getConfig().getString("messages.equipped", "Sayap <wing> dipasang!")
                    .replace("<wing>", spec.displayName());
            sendMsg(player, m);
        }
    }

    public boolean remove(Player player) {
        ActiveWing w = activeWings.remove(player.getUniqueId());
        if (w != null) {
            w.destroy();
            return true;
        }
        return false;
    }

    public ActiveWing getActive(Player player) {
        return activeWings.get(player.getUniqueId());
    }

    public void sendMsg(Player p, String body) {
        String pre = getConfig().getString("messages.prefix", "");
        p.sendMessage(MM.deserialize(pre + body));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player viewer = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!viewer.isOnline()) return;
            for (ActiveWing w : activeWings.values()) {
                w.applyVisibility(viewer);
            }
        }, 5L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        remove(event.getPlayer());
    }
}
