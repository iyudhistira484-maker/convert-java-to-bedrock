package net.celestianation.celestiaac.listener;

import net.celestianation.celestiaac.config.ACConfig;
import net.celestianation.celestiaac.data.PlayerStateManager;
import net.celestianation.celestiaac.visual.AntiEspService;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.Collection;

public final class SessionListener implements Listener {
    private final Plugin plugin;
    private final ACConfig config;
    private final PlayerStateManager states;
    private final AntiEspService antiEsp;

    public SessionListener(Plugin plugin, ACConfig config, PlayerStateManager states, AntiEspService antiEsp) {
        this.plugin = plugin;
        this.config = config;
        this.states = states;
        this.antiEsp = antiEsp;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        states.getOrCreate(player);
        // Sync Brigadier command tree after async LuckPerms hydration
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                player.updateCommands();
            }
        }, 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        antiEsp.handleQuit(event.getPlayer().getUniqueId());
        states.remove(event.getPlayer().getUniqueId());
    }

    /**
     * Prevents Pl-Hide-Free / EasyCommandBlocker / CommandWhitelist from hiding /ac from authorized staff.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommandSend(PlayerCommandSendEvent event) {
        if (!config.ensureCommandSuggestions()) return;
        Player player = event.getPlayer();
        if (!player.hasPermission("celestiaac.staff")) return;
        Collection<String> cmds = event.getCommands();
        cmds.add("celestiaac");
        cmds.add("ac");
        cmds.add("cac");
    }
}
