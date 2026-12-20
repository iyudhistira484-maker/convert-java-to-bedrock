package net.celestianation.celestiaanarchyui.listener;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.celestianation.celestiaanarchyui.config.AnarchyConfig;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Tracks Java resource pack status and optionally pushes CelestiaAnarchyUI Java RP.
 * Intentionally ZERO hotbar items and ZERO auto-popup on join (Anarchy PvP friendly!).
 */
public final class PlayerSessionListener implements Listener {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final CelestiaAnarchyUIPlugin plugin;

    public PlayerSessionListener(CelestiaAnarchyUIPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (plugin.bedrock().isBedrockPlayer(player)) {
            return;
        }
        // Pre-warm 8x8 -> 32x32 /profil face cache async (20t delay so SkinsRestorer finishes applying on join)
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                plugin.headCache().warmAsync(player);
            }
        }, 20L);
        AnarchyConfig cfg = plugin.anarchyConfig();
        if (!cfg.rpEnabled() || !AnarchyConfig.isSafeHttpUrl(cfg.rpUrl()) || !AnarchyConfig.isValidSha1(cfg.rpSha1())) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            UUID packId = UUID.nameUUIDFromBytes(cfg.rpUrl().getBytes(StandardCharsets.UTF_8));
            ResourcePackInfo info = ResourcePackInfo.resourcePackInfo()
                    .id(packId)
                    .uri(URI.create(cfg.rpUrl()))
                    .hash(cfg.rpSha1())
                    .build();
            ResourcePackRequest req = ResourcePackRequest.resourcePackRequest()
                    .packs(info)
                    .prompt(MM.deserialize(cfg.rpPrompt()))
                    .required(cfg.rpRequired())
                    .replace(true)
                    .build();
            player.sendResourcePacks(req);
        }, 20L);
    }

    @EventHandler
    public void onPackStatus(PlayerResourcePackStatusEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        switch (event.getStatus()) {
            case SUCCESSFULLY_LOADED -> plugin.markPackLoaded(uuid, true);
            case DECLINED, FAILED_DOWNLOAD, FAILED_RELOAD, INVALID_URL, DISCARDED -> plugin.markPackLoaded(uuid, false);
            default -> {}
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.clearPackState(event.getPlayer().getUniqueId());
    }
}
