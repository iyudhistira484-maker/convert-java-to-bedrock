package net.celestiaearth.ui.module;
import java.util.*;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import net.celestiaearth.ui.*;
public final class WelcomeModule {
    private final CelestiaUI plugin;
    private final Map<UUID, BukkitTask> pending = new HashMap<>();
    public WelcomeModule(CelestiaUI plugin) { this.plugin = plugin; }
    public void join(Player p) {
        NamespacedKey key = new NamespacedKey(plugin, "welcome-seen");
        NamespacedKey eligible = new NamespacedKey(plugin, "welcome-pending");
        if (!plugin.enabled("welcome") || p.getPersistentDataContainer().has(key)) return;
        if (!p.hasPlayedBefore()) p.getPersistentDataContainer().set(eligible, PersistentDataType.BYTE, (byte)1);
        if (!p.getPersistentDataContainer().has(eligible)) return;
        quit(p);
        pending.put(p.getUniqueId(), plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            pending.remove(p.getUniqueId());
            if (!p.isOnline() || !plugin.enabled("welcome")) return;
            open(p); p.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte)1); p.getPersistentDataContainer().remove(eligible);
        }, Math.max(20, plugin.c().getLong("welcome.delay-ticks", 160))));
    }
    public void quit(Player p) { BukkitTask task = pending.remove(p.getUniqueId()); if (task != null) task.cancel(); }
    public void open(Player p) {
        String logo = plugin.c().getBoolean("welcome.existing-logo", false) ? "\uE700\n" : "CELESTIA EARTH\n";
        plugin.show(p, new Screen("welcome", "SELAMAT DATANG", logo + plugin.c().getString("welcome.text", "Jelajahi bumi, bangun rumah, dan temukan teman."), p,
            List.of(Screen.Button.run("Teleport Acak", "rtp"), Screen.Button.run("Panduan Server", "guide"), Screen.Button.module("Peta Dunia", "map"),
                Screen.Button.url("Discord", plugin.c().getString("links.discord")), new Screen.Button("Mulai Main", "Tutup dan mulai bermain", "close", ""))));
    }
}
