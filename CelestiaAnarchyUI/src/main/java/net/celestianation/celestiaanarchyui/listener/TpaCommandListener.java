package net.celestianation.celestiaanarchyui.listener;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.celestianation.celestiaanarchyui.config.AnarchyConfig;
import net.celestianation.celestiaanarchyui.service.TpaTracker;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Locale;

/**
 * Watches /tpa, /tpahere, /tpaccept, /tpadeny, /tpdeny, and /tpacancel commands at MONITOR
 * priority (non-intrusive — never overrides DonutCore) so pending requests are tracked and
 * Bedrock/Floodgate targets automatically receive a native Cumulus ModalForm popup.
 */
public final class TpaCommandListener implements Listener {
    private final CelestiaAnarchyUIPlugin plugin;

    public TpaCommandListener(CelestiaAnarchyUIPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        if (!cfg.tpaEnabled()) {
            return;
        }
        String raw = event.getMessage();
        if (raw == null || raw.length() < 2 || raw.charAt(0) != '/') {
            return;
        }
        String[] parts = raw.substring(1).trim().split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) {
            return;
        }
        String label = stripNamespace(parts[0]).toLowerCase(Locale.ROOT);
        Player sender = event.getPlayer();
        TpaTracker tracker = plugin.tpaTracker();

        if ("tpa".equals(label) || "etpa".equals(label) || "tpask".equals(label)) {
            if (parts.length < 2) {
                return;
            }
            handleOutgoing(sender, parts[1], TpaTracker.RequestType.TPA);
        } else if ("tpahere".equals(label) || "tphere".equals(label) || "etpahere".equals(label)) {
            if (parts.length < 2) {
                return;
            }
            handleOutgoing(sender, parts[1], TpaTracker.RequestType.TPAHERE);
        } else if ("tpaccept".equals(label) || "tpyes".equals(label) || "etpaccept".equals(label)) {
            tracker.clearIncoming(sender.getUniqueId());
        } else if ("tpadeny".equals(label) || "tpdeny".equals(label) || "tpno".equals(label) || "etpdeny".equals(label)) {
            tracker.clearIncoming(sender.getUniqueId());
        } else if ("tpacancel".equals(label) || "etpacancel".equals(label)) {
            tracker.clearOutgoing(sender.getUniqueId());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.tpaTracker().clearForPlayer(event.getPlayer().getUniqueId());
    }

    private void handleOutgoing(Player sender, String targetArg, TpaTracker.RequestType type) {
        Player target = TpaTracker.findOnlinePlayer(targetArg);
        if (target == null || target.getUniqueId().equals(sender.getUniqueId())) {
            return;
        }
        plugin.tpaTracker().trackAndNotify(sender, target, type);
    }

    private static String stripNamespace(String label) {
        int colon = label.indexOf(':');
        return colon >= 0 ? label.substring(colon + 1) : label;
    }
}
