package net.celestiaearth.ui.module;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.celestiaearth.ui.*;
public final class CoordinatesModule {
    private final CelestiaUI plugin;
    private final Set<UUID> active = new HashSet<>();
    private BukkitTask task;
    public CoordinatesModule(CelestiaUI plugin) { this.plugin = plugin; }
    public void start() {
        stop();
        if (!plugin.enabled("coords")) { active.clear(); return; }
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID uuid : active) {
                Player p = Bukkit.getPlayer(uuid); if (p == null) continue;
                var l = p.getLocation();
                String text = plugin.c().getString("coords.format", "X {x} · Y {y} · Z {z} ◇ {direction}")
                    .replace("{x}", "" + l.getBlockX()).replace("{y}", "" + l.getBlockY()).replace("{z}", "" + l.getBlockZ()).replace("{direction}", Safety.direction(l.getYaw()));
                p.sendActionBar(MiniMessage.miniMessage().deserialize(text));
            }
        }, 10, Math.max(10, plugin.c().getLong("coords.interval-ticks", 10)));
    }
    public void toggle(Player p) {
        if (active.remove(p.getUniqueId())) p.sendMessage("Bilah koordinat dinonaktifkan.");
        else { active.add(p.getUniqueId()); p.sendMessage("Bilah koordinat diaktifkan. Ketik /coords untuk mematikan."); }
    }
    public void quit(Player p) { active.remove(p.getUniqueId()); }
    public void stop() { if (task != null) { task.cancel(); task = null; } }
}
