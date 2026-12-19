package net.celestianation.celestiahubui.listener;

import net.celestianation.celestiahubui.CelestiaHubUIPlugin;
import net.celestianation.celestiahubui.config.HubConfig;
import net.celestianation.celestiahubui.service.ActionDispatcher;
import net.celestianation.celestiahubui.service.HubTab;
import net.celestianation.celestiahubui.service.HubUiService;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

import java.net.URI;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PlayerSessionListener implements Listener {
    private final CelestiaHubUIPlugin plugin;
    private final HubUiService uiService;
    private final Set<UUID> pendingJoinOpen = ConcurrentHashMap.newKeySet();

    public PlayerSessionListener(CelestiaHubUIPlugin plugin, HubUiService uiService) {
        this.plugin = plugin;
        this.uiService = uiService;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        HubConfig cfg = plugin.hubConfig();

        boolean isBedrock = cfg.bedrockEnabled() && plugin.bedrockBridge().isBedrockPlayer(player);
        boolean sentPack = false;
        if (!isBedrock && cfg.packSendOnJoin() && cfg.hasValidPackConfig()) {
            sentPack = sendJavaPack(player, cfg);
        }

        if (shouldAutoOpenOnJoin(player, cfg)) {
            HubTab targetTab = resolveJoinTab(player, cfg);
            if (sentPack) {
                // Wait for pack SUCCESSFULLY_LOADED / decline so Java players see the full canvas UI, not the fallback
                pendingJoinOpen.add(player.getUniqueId());
            } else {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) {
                        uiService.open(player, targetTab);
                    }
                }, cfg.openOnJoinDelayTicks());
            }
        }
    }

    private boolean shouldAutoOpenOnJoin(Player player, HubConfig cfg) {
        if (!player.hasPermission("celestiahub.use")) {
            return false;
        }
        boolean wantWelcome = cfg.welcomeOnJoin() && (!cfg.welcomeFirstJoinOnly() || !player.hasPlayedBefore());
        return wantWelcome || cfg.openOnJoin();
    }

    private HubTab resolveJoinTab(Player player, HubConfig cfg) {
        if (cfg.welcomeOnJoin() && (!cfg.welcomeFirstJoinOnly() || !player.hasPlayedBefore())) {
            return HubTab.WELCOME;
        }
        return HubTab.GAMES;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPackStatus(PlayerResourcePackStatusEvent event) {
        if (!HubUiService.HUB_PACK_UUID.equals(event.getID())) {
            return;
        }
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        PlayerResourcePackStatusEvent.Status status = event.getStatus();
        boolean done = false;
        if (status == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) {
            uiService.setPackLoaded(uuid, true);
            done = true;
        } else if (status == PlayerResourcePackStatusEvent.Status.DECLINED
                || status == PlayerResourcePackStatusEvent.Status.FAILED_DOWNLOAD
                || status == PlayerResourcePackStatusEvent.Status.FAILED_RELOAD
                || status == PlayerResourcePackStatusEvent.Status.DISCARDED
                || status == PlayerResourcePackStatusEvent.Status.INVALID_URL) {
            uiService.setPackLoaded(uuid, false);
            done = true;
        }
        HubConfig cfg = plugin.hubConfig();
        if (done && pendingJoinOpen.remove(uuid) && shouldAutoOpenOnJoin(player, cfg)) {
            HubTab targetTab = resolveJoinTab(player, cfg);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    uiService.open(player, targetTab);
                }
            }, 10L);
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
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        pendingJoinOpen.remove(uuid);
        uiService.clearPlayer(uuid);
    }

    private boolean sendJavaPack(Player player, HubConfig cfg) {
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
            return true;
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("Invalid Java resource pack configuration: " + ex.getMessage());
            return false;
        }
    }
}
