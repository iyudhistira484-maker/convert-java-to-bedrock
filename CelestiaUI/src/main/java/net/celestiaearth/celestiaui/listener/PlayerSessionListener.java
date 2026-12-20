package net.celestiaearth.celestiaui.listener;

import net.celestiaearth.celestiaui.CelestiaUIPlugin;
import net.celestiaearth.celestiaui.config.ConfigManager;
import net.celestiaearth.celestiaui.data.PlayerDataStore;
import net.celestiaearth.celestiaui.service.CoordsBarTask;
import net.celestiaearth.celestiaui.service.UIRouter;
import net.celestiaearth.celestiaui.util.CooldownManager;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.Collection;
import java.util.Locale;

public final class PlayerSessionListener implements Listener {
    private final CelestiaUIPlugin plugin;
    private final ConfigManager config;
    private final PlayerDataStore dataStore;
    private final CooldownManager cooldowns;
    private final CoordsBarTask coordsBarTask;
    private final UIRouter router;

    public PlayerSessionListener(
            CelestiaUIPlugin plugin,
            ConfigManager config,
            PlayerDataStore dataStore,
            CooldownManager cooldowns,
            CoordsBarTask coordsBarTask,
            UIRouter router
    ) {
        this.plugin = plugin;
        this.config = config;
        this.dataStore = dataStore;
        this.cooldowns = cooldowns;
        this.coordsBarTask = coordsBarTask;
        this.router = router;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // Restore explicit per-player coords bar opt-in (default OFF)
        if (config.isModuleEnabled("coords_bar") && dataStore.isCoordsEnabled(player)) {
            coordsBarTask.setEnabled(player.getUniqueId(), true);
        }

        // First-join welcome screen (once per player, delayed to avoid ForcePack prompt overlap)
        if (config.isModuleEnabled("welcome")
                && config.bool("welcome.show_on_first_join", true)
                && !dataStore.hasBeenWelcomed(player)) {
            long delay = Math.max(20L, config.integer("welcome.first_join_delay_ticks", 80));
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline() && !dataStore.hasBeenWelcomed(player)) {
                    dataStore.markWelcomed(player);
                    router.openWelcome(player);
                }
            }, delay);
        }

        // Re-sync client command tree briefly after join so async LuckPerms permission loads don't leave commands red
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                player.updateCommands();
            }
        }, 20L);
    }

    /**
     * Prevents anti-tab / CommandWhitelist (EventPriority.NORMAL) from stripping CelestiaUI commands
     * that the player genuinely has permission to run and whose module is enabled.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommandSend(PlayerCommandSendEvent event) {
        if (!config.bool("general.ensure_command_suggestions", true)) {
            return;
        }
        Player player = event.getPlayer();
        Collection<String> commands = event.getCommands();
        for (CelestiaUIPlugin.RegisteredCommand entry : plugin.registeredCommands()) {
            String moduleKey = entry.moduleKey();
            if (moduleKey != null && !config.isModuleEnabled(moduleKey)) {
                continue;
            }
            PluginCommand cmd = entry.command();
            if (!cmd.testPermissionSilent(player)) {
                continue;
            }
            commands.add(cmd.getName().toLowerCase(Locale.ROOT));
            for (String alias : cmd.getAliases()) {
                commands.add(alias.toLowerCase(Locale.ROOT));
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cooldowns.remove(event.getPlayer().getUniqueId());
        coordsBarTask.remove(event.getPlayer().getUniqueId());
    }

    /**
     * Shift + Right-Click another online non-NPC player to inspect their /profile.
     * Respects profile.shift_right_click_inspect, cooldown, permission, and target privacy.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (!(event.getRightClicked() instanceof Player target)) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.isSneaking()
                || player.getUniqueId().equals(target.getUniqueId())
                || target.hasMetadata("NPC")) {
            return;
        }
        if (!config.isModuleEnabled("profile")
                || !config.bool("profile.shift_right_click_inspect", true)
                || !player.hasPermission("celestiaui.profile.others")) {
            return;
        }
        event.setCancelled(true);
        if (router.checkModuleAndCooldown(player, "profile")) {
            router.openProfile(player, target);
        }
    }

    /**
     * Opt-in intercept for /menu, /rules, /vote, /map (all default FALSE in config.yml).
     * Never overrides commands with arguments (e.g. /map fullrender).
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        String msg = event.getMessage().trim();
        if (!msg.startsWith("/") || msg.contains(" ")) {
            return;
        }
        String cmd = msg.substring(1).toLowerCase(Locale.ROOT);
        Player player = event.getPlayer();

        switch (cmd) {
            case "menu" -> {
                if (config.isCommandOverrideEnabled("menu") && player.hasPermission("celestiaui.menu")) {
                    event.setCancelled(true);
                    if (router.checkModuleAndCooldown(player, "quick_hub")) {
                        router.openQuickHub(player);
                    }
                }
            }
            case "rules" -> {
                if (config.isCommandOverrideEnabled("rules") && player.hasPermission("celestiaui.rules")) {
                    event.setCancelled(true);
                    if (router.checkModuleAndCooldown(player, "rules")) {
                        router.openRules(player);
                    }
                }
            }
            case "vote" -> {
                if (config.isCommandOverrideEnabled("vote") && player.hasPermission("celestiaui.vote")) {
                    event.setCancelled(true);
                    if (router.checkModuleAndCooldown(player, "vote")) {
                        router.openVote(player);
                    }
                }
            }
            case "map" -> {
                if (config.isCommandOverrideEnabled("map") && player.hasPermission("celestiaui.map")) {
                    event.setCancelled(true);
                    if (router.checkModuleAndCooldown(player, "map")) {
                        router.openMap(player);
                    }
                }
            }
            case "guide" -> {
                if (config.isCommandOverrideEnabled("guide") && player.hasPermission("celestiaui.guide")) {
                    event.setCancelled(true);
                    if (router.checkModuleAndCooldown(player, "guide")) {
                        router.openGuide(player);
                    }
                }
            }
            case "report" -> {
                if (config.isCommandOverrideEnabled("report") && player.hasPermission("celestiaui.report")) {
                    event.setCancelled(true);
                    if (router.checkModuleAndCooldown(player, "report")) {
                        router.openReportForm(player, false, "");
                    }
                }
            }
            case "ranks" -> {
                if (config.isCommandOverrideEnabled("ranks") && player.hasPermission("celestiaui.rank")) {
                    event.setCancelled(true);
                    if (router.checkModuleAndCooldown(player, "rank")) {
                        router.openRanks(player);
                    }
                }
            }
            default -> {
            }
        }
    }
}
