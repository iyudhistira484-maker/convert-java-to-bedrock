package net.celestianation.celestiahubui.service;

import net.celestianation.celestiahubui.CelestiaHubUIPlugin;
import net.celestianation.celestiahubui.config.GameCard;
import net.celestianation.celestiahubui.config.HubConfig;
import net.celestianation.celestiahubui.config.StatusBadge;
import net.celestianation.celestiahubui.config.TabConfig;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public final class ActionDispatcher {
    public static final String BUNGEECORD_CHANNEL = "BungeeCord";
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final CelestiaHubUIPlugin plugin;
    private final Map<UUID, Long> lastActionAt = new ConcurrentHashMap<>();

    public ActionDispatcher(CelestiaHubUIPlugin plugin) {
        this.plugin = plugin;
    }

    public void executePlayerCommand(Player player, String command) {
        if (command == null || command.isBlank()) {
            return;
        }
        String sanitized = sanitizeCommand(command.replace("{player}", player.getName()));
        if (sanitized.isEmpty()) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> player.performCommand(sanitized));
    }

    public boolean tryAcquireCooldown(Player player, long cooldownMs) {
        if (cooldownMs <= 0L) {
            return true;
        }
        long now = System.currentTimeMillis();
        UUID uuid = player.getUniqueId();
        Long prev = lastActionAt.get(uuid);
        if (prev != null && (now - prev) < cooldownMs) {
            return false;
        }
        lastActionAt.put(uuid, now);
        return true;
    }

    public void clearCooldown(UUID uuid) {
        if (uuid != null) {
            lastActionAt.remove(uuid);
        }
    }

    public void executeGameAction(Player player, GameCard card, boolean bedrockClient) {
        HubConfig cfg = plugin.hubConfig();
        if (!tryAcquireCooldown(player, cfg.cooldownMs())) {
            player.sendMessage(parse(cfg.messages().cooldown()));
            return;
        }
        if (card == null || !card.enabled()) {
            player.sendMessage(parse(cfg.messages().actionDisabled()));
            return;
        }

        StatusBadge effectiveBadge = plugin.statusTracker().resolveBadge(card);
        if (effectiveBadge == StatusBadge.MAINTENANCE || effectiveBadge == StatusBadge.OFFLINE) {
            if (!player.hasPermission("celestiahub.admin")) {
                String statusTag = effectiveBadge == StatusBadge.MAINTENANCE
                        ? "<#FFA64D>MAINTENANCE</#FFA64D>"
                        : "<#F26870>OFFLINE</#F26870>";
                player.sendMessage(parse("<gray>[Hub]</gray> <gold>" + MM.escapeTags(card.name())
                        + "</gold> <gray>sedang</gray> " + statusTag + "<gray>. Silakan coba lagi nanti.</gray>"));
                return;
            }
            player.sendMessage(parse("<gray>[Hub]</gray> <yellow>Bypass admin aktif untuk</yellow> <white>"
                    + MM.escapeTags(card.name()) + "</white> <gray>(" + effectiveBadge.heroLabel() + ").</gray>"));
        }

        if (!card.message().isBlank()) {
            player.sendMessage(parse(applyPlaceholders(player, card.message())));
        }

        switch (card.actionType()) {
            case CONNECT -> {
                String server = sanitizeSingleLine(card.targetServer());
                if (server.isEmpty()) {
                    player.sendMessage(parse(cfg.messages().actionUnconfigured()));
                    return;
                }
                sendToProxyServer(player, server, cfg);
            }
            case PLAYER_COMMAND -> {
                String cmd = sanitizeCommand(applyPlaceholders(player, card.command()));
                if (cmd.isEmpty()) {
                    player.sendMessage(parse(cfg.messages().actionUnconfigured()));
                    return;
                }
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline()) {
                        player.performCommand(cmd);
                    }
                });
            }
            case CONSOLE_COMMAND -> {
                String template = sanitizeCommand(card.command());
                if (template.isEmpty()) {
                    player.sendMessage(parse(cfg.messages().actionUnconfigured()));
                    return;
                }
                String cmd = template
                        .replace("{player}", sanitizePlayerToken(player.getName()))
                        .replace("{uuid}", player.getUniqueId().toString());
                Bukkit.getScheduler().runTask(plugin, () ->
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd)
                );
            }
            case MESSAGE -> {
                if (card.message().isBlank()) {
                    player.sendMessage(parse(cfg.messages().actionUnconfigured()));
                }
            }
            case NONE -> {
                if (card.message().isBlank()) {
                    player.sendMessage(parse(cfg.messages().actionUnconfigured()));
                }
            }
        }
    }

    public void sendLinkToChat(Player player, TabConfig.LinkItem link, boolean bedrockClient) {
        HubConfig cfg = plugin.hubConfig();
        if (!tryAcquireCooldown(player, cfg.cooldownMs())) {
            player.sendMessage(parse(cfg.messages().cooldown()));
            return;
        }
        if (link == null || !HubConfig.isSafeHttpUrl(link.url())) {
            player.sendMessage(parse(cfg.messages().linkUnconfigured()));
            return;
        }
        String safeUrl = sanitizeSingleLine(link.url());
        String safeLabel = sanitizeSingleLine(link.label());
        if (bedrockClient) {
            String msg = cfg.messages().linkChatBedrock()
                    .replace("{label}", safeLabel)
                    .replace("{url}", safeUrl);
            player.sendMessage(Component.text(msg));
        } else {
            String raw = cfg.messages().linkChat()
                    .replace("{label}", escapeMiniMessage(safeLabel))
                    .replace("{url}", escapeMiniMessage(safeUrl));
            player.sendMessage(parse(raw));
        }
    }

    private void sendToProxyServer(Player player, String serverName, HubConfig cfg) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeUTF("Connect");
            out.writeUTF(serverName);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Failed to encode proxy Connect message for " + serverName, ex);
            player.sendMessage(parse(cfg.messages().connectError().replace("{server}", escapeMiniMessage(serverName))));
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            try {
                player.sendPluginMessage(plugin, BUNGEECORD_CHANNEL, bytes.toByteArray());
            } catch (Exception ex) {
                plugin.getLogger().log(Level.WARNING,
                        "Failed to send BungeeCord Connect plugin message to server '" + serverName + "'.", ex);
                player.sendMessage(parse(cfg.messages().connectError().replace("{server}", escapeMiniMessage(serverName))));
            }
        });
    }

    private String applyPlaceholders(Player player, String text) {
        return plugin.placeholders().apply(player, text);
    }

    public static Component parse(String miniMessage) {
        if (miniMessage == null || miniMessage.isEmpty()) {
            return Component.empty();
        }
        return MM.deserialize(miniMessage);
    }

    public static String sanitizeSingleLine(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("\r", "")
                .replace("\n", "")
                .replace("\0", "")
                .replace("\t", "")
                .trim();
    }

    public static String sanitizeCommand(String input) {
        String clean = sanitizeSingleLine(input);
        while (clean.startsWith("/")) {
            clean = clean.substring(1).trim();
        }
        return clean;
    }

    private static String sanitizePlayerToken(String name) {
        if (name == null) {
            return "";
        }
        return name.replaceAll("[^A-Za-z0-9_.*]", "");
    }

    private static String escapeMiniMessage(String input) {
        return input.replace("\\", "\\\\").replace("<", "\\<").replace(">", "\\>").replace("'", "\\'");
    }
}
