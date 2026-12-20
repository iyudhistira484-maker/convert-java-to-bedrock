package net.celestianation.celestiaanarchyui.service;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight PvP combat-tag tracker mirroring DonutCore/Combat duration (default 15s).
 * Prevents teleport buttons (/spawn, /rtp, /home, /warp, /hub) from failing silently during combat.
 */
public final class CombatTagTracker implements Listener {
    private final CelestiaAnarchyUIPlugin plugin;
    private final Map<UUID, Long> combatUntil = new ConcurrentHashMap<>();

    public CombatTagTracker(CelestiaAnarchyUIPlugin plugin) {
        this.plugin = plugin;
    }

    public int remainingSeconds(UUID uuid) {
        if (!plugin.anarchyConfig().combatGuardEnabled()) {
            return 0;
        }
        Long until = combatUntil.get(uuid);
        if (until == null) {
            return 0;
        }
        long diffMs = until - System.currentTimeMillis();
        if (diffMs <= 0L) {
            combatUntil.remove(uuid);
            return 0;
        }
        return (int) Math.ceil(diffMs / 1000.0);
    }

    public boolean isInCombat(UUID uuid) {
        return remainingSeconds(uuid) > 0;
    }

    public void clear(UUID uuid) {
        combatUntil.remove(uuid);
    }

    private void tag(Player p) {
        int secs = plugin.anarchyConfig().combatDurationSeconds();
        if (secs > 0) {
            combatUntil.put(p.getUniqueId(), System.currentTimeMillis() + secs * 1000L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPvpDamage(EntityDamageByEntityEvent event) {
        if (!plugin.anarchyConfig().combatGuardEnabled()) {
            return;
        }
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = null;
        if (event.getDamager() instanceof Player p) {
            attacker = p;
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player shooter) {
            attacker = shooter;
        }
        if (attacker == null || attacker.getUniqueId().equals(victim.getUniqueId())) {
            return;
        }
        if (event.getFinalDamage() <= 0.0) {
            return;
        }
        tag(victim);
        tag(attacker);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        clear(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        clear(event.getPlayer().getUniqueId());
    }
}
