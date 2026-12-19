package net.celestianation.celestiahubui.service;

import net.celestianation.celestiahubui.CelestiaHubUIPlugin;
import net.celestianation.celestiahubui.config.HubConfig;
import net.celestianation.celestiahubui.hook.BedrockBridge;
import net.celestianation.celestiahubui.hook.ViaProtocolChecker;
import org.bukkit.entity.Player;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class HubUiService {
    public static final UUID HUB_PACK_UUID = UUID.nameUUIDFromBytes("celestiahub:java-resource-pack:v4".getBytes(StandardCharsets.UTF_8));

    private final CelestiaHubUIPlugin plugin;
    private final BedrockBridge bedrockBridge;
    private final JavaWorldScreenRenderer javaRenderer;
    private final BedrockFormRenderer bedrockRenderer;
    private final ActionDispatcher actions;
    private final Map<UUID, Boolean> packLoaded = new ConcurrentHashMap<>();

    public HubUiService(
            CelestiaHubUIPlugin plugin,
            BedrockBridge bedrockBridge,
            JavaWorldScreenRenderer javaRenderer,
            BedrockFormRenderer bedrockRenderer,
            ActionDispatcher actions
    ) {
        this.plugin = plugin;
        this.bedrockBridge = bedrockBridge;
        this.javaRenderer = javaRenderer;
        this.bedrockRenderer = bedrockRenderer;
        this.actions = actions;
    }

    public void open(Player player, HubTab tab) {
        HubConfig cfg = plugin.hubConfig();
        if (!actions.tryAcquireCooldown(player, cfg.cooldownMs())) {
            player.sendMessage(ActionDispatcher.parse(cfg.messages().cooldown()));
            return;
        }

        if (cfg.bedrockEnabled() && bedrockBridge.isBedrockPlayer(player)) {
            boolean sent = switch (tab) {
                case INFO -> cfg.infoTab().enabled()
                        ? bedrockRenderer.openInfo(player)
                        : bedrockRenderer.openGames(player);
                case LINKS -> cfg.linksTab().enabled()
                        ? bedrockRenderer.openLinks(player)
                        : bedrockRenderer.openGames(player);
                case GAMES -> bedrockRenderer.openGames(player);
            };
            if (!sent) {
                player.sendMessage(ActionDispatcher.parse(cfg.messages().bedrockUnavailable()));
            }
            return;
        }

        // Java path: Display entities exist from 1.19.4 (proto 762)+.
        // Ultra-legacy ViaVersion clients (< 762) fall back to clickable chat links.
        if (cfg.legacyChatFallback()) {
            int proto = ViaProtocolChecker.getPlayerProtocol(player.getUniqueId());
            if (proto > 0 && proto < 762) {
                javaRenderer.openLegacyChatFallback(player, tab);
                return;
            }
        }

        boolean useCustomPack = shouldUseBannerPack(player, cfg);
        try {
            javaRenderer.open(player, tab, useCustomPack);
        } catch (Throwable ex) {
            plugin.getLogger().warning("Java world screen UI failed for " + player.getName() + " (" + ex.getMessage()
                    + "); falling back to clickable chat selector.");
            javaRenderer.openLegacyChatFallback(player, tab);
        }
    }

    public boolean handleJavaClick(Player player) {
        return javaRenderer.handleClick(player);
    }

    public boolean handleJavaInput(Player player, org.bukkit.Input input) {
        return javaRenderer.handleInput(player, input);
    }

    public boolean hasOpenJavaScreen(UUID uuid) {
        return javaRenderer.hasOpenScreen(uuid);
    }

    public boolean isInteractionEntity(UUID entityId) {
        return javaRenderer.isInteractionEntity(entityId);
    }

    public void closeJavaScreen(UUID uuid) {
        javaRenderer.close(uuid);
    }

    public void shutdown() {
        javaRenderer.shutdown();
    }

    public boolean shouldUseBannerPack(Player player, HubConfig cfg) {
        return switch (cfg.bannerMode()) {
            case ALWAYS -> true;
            case NEVER -> false;
            case AUTO -> Boolean.TRUE.equals(packLoaded.get(player.getUniqueId()));
        };
    }

    public void setPackLoaded(UUID uuid, boolean loaded) {
        if (uuid != null) {
            packLoaded.put(uuid, loaded);
        }
    }

    public void clearPlayer(UUID uuid) {
        if (uuid != null) {
            javaRenderer.close(uuid);
            packLoaded.remove(uuid);
            actions.clearCooldown(uuid);
        }
    }

    public int countPackLoadedPlayers() {
        int count = 0;
        for (Boolean loaded : packLoaded.values()) {
            if (Boolean.TRUE.equals(loaded)) {
                count++;
            }
        }
        return count;
    }
}
