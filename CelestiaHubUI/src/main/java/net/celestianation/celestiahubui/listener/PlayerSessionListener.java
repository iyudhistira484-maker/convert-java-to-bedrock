package net.celestianation.celestiahubui.listener;

import net.celestianation.celestiahubui.CelestiaHubUIPlugin;
import net.celestianation.celestiahubui.config.HubConfig;
import net.celestianation.celestiahubui.service.ActionDispatcher;
import net.celestianation.celestiahubui.service.HubTab;
import net.celestianation.celestiahubui.service.HubUiService;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.net.URI;
import java.util.Locale;

public final class PlayerSessionListener implements Listener {
    private final CelestiaHubUIPlugin plugin;
    private final HubUiService uiService;

    public PlayerSessionListener(CelestiaHubUIPlugin plugin, HubUiService uiService) {
        this.plugin = plugin;
        this.uiService = uiService;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        HubConfig cfg = plugin.hubConfig();

        boolean isBedrock = cfg.bedrockEnabled() && plugin.bedrockBridge().isBedrockPlayer(player);
        if (!isBedrock && cfg.packSendOnJoin() && cfg.hasValidPackConfig()) {
            sendJavaPack(player, cfg);
        }

        if (cfg.openOnJoin() && player.hasPermission("celestiahub.use")) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    uiService.open(player, HubTab.GAMES);
                }
            }, cfg.openOnJoinDelayTicks());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPackStatus(PlayerResourcePackStatusEvent event) {
        if (!HubUiService.HUB_PACK_UUID.equals(event.getID())) {
            return;
        }
        PlayerResourcePackStatusEvent.Status status = event.getStatus();
        if (status == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) {
            uiService.setPackLoaded(event.getPlayer().getUniqueId(), true);
        } else if (status == PlayerResourcePackStatusEvent.Status.DECLINED
                || status == PlayerResourcePackStatusEvent.Status.FAILED_DOWNLOAD
                || status == PlayerResourcePackStatusEvent.Status.FAILED_RELOAD
                || status == PlayerResourcePackStatusEvent.Status.DISCARDED
                || status == PlayerResourcePackStatusEvent.Status.INVALID_URL) {
            uiService.setPackLoaded(event.getPlayer().getUniqueId(), false);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() == EquipmentSlot.OFF_HAND) {
            return;
        }
        Player player = event.getPlayer();
        if (!uiService.hasOpenJavaScreen(player.getUniqueId())) {
            return;
        }
        if (uiService.handleJavaClick(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        if (uiService.isInteractionEntity(event.getRightClicked().getUniqueId())) {
            event.setCancelled(true);
            uiService.handleJavaClick(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamageEntity(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player
                && uiService.isInteractionEntity(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
            uiService.handleJavaClick(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerInput(PlayerInputEvent event) {
        Player player = event.getPlayer();
        if (uiService.hasOpenJavaScreen(player.getUniqueId())) {
            uiService.handleJavaInput(player, event.getInput());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwapHandClose(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        if (uiService.hasOpenJavaScreen(player.getUniqueId())) {
            event.setCancelled(true);
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.3f, 0.85f);
            uiService.closeJavaScreen(player.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCommandOverride(PlayerCommandPreprocessEvent event) {
        HubConfig cfg = plugin.hubConfig();
        if (!cfg.commandOverrideEnabled() || cfg.commandOverrideNames().isEmpty()) {
            return;
        }
        String raw = event.getMessage();
        if (raw == null || raw.length() < 2 || raw.charAt(0) != '/') {
            return;
        }
        String firstToken = raw.substring(1).split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        if (cfg.commandOverrideNames().contains(firstToken)) {
            Player player = event.getPlayer();
            if (!player.hasPermission("celestiahub.use")) {
                return;
            }
            event.setCancelled(true);
            uiService.open(player, HubTab.GAMES);
        }
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        uiService.closeJavaScreen(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        uiService.clearPlayer(event.getPlayer().getUniqueId());
    }

    private void sendJavaPack(Player player, HubConfig cfg) {
        try {
            ResourcePackInfo info = ResourcePackInfo.resourcePackInfo(
                    HubUiService.HUB_PACK_UUID,
                    URI.create(cfg.packUrl()),
                    cfg.packSha1()
            );
            ResourcePackRequest request = ResourcePackRequest.resourcePackRequest()
                    .packs(info)
                    .replace(false)
                    .required(cfg.packRequired())
                    .prompt(ActionDispatcher.parse(cfg.packPrompt()))
                    .build();
            player.sendResourcePacks(request);
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("Invalid Java resource pack configuration: " + ex.getMessage());
        }
    }
}
