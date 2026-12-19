package net.celestianation.celestiahubui.service;

import net.celestianation.celestiahubui.CelestiaHubUIPlugin;
import net.celestianation.celestiahubui.config.GameCard;
import net.celestianation.celestiahubui.config.HubConfig;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.scheduler.BukkitTask;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Lightweight Velocity / BungeeCord "PlayerCount" poller for live realm badges.
 *
 * Uses the standard BungeeCord plugin messaging channel (already registered by Velocity
 * when modern forwarding / bungee messaging is enabled). Zero external dependencies.
 * Stale readings (>45s old) fall back cleanly to "ONLINE" without showing outdated counts.
 */
public final class ServerStatusTracker implements PluginMessageListener {
    private static final long REFRESH_INTERVAL_TICKS = 200L; // 10 seconds
    private static final long STALE_AFTER_MS = 45_000L;

    private static final TextColor COL_LIVE = TextColor.color(0x5CEE90);
    private static final TextColor COL_SOON_VIOLET = TextColor.color(0xC4A8FF);
    private static final TextColor COL_SOON_AMBER = TextColor.color(0xFABE56);
    private static final TextColor COL_OFFLINE = TextColor.color(0xF26870);

    private final CelestiaHubUIPlugin plugin;
    private final Map<String, Integer> onlineCounts = new ConcurrentHashMap<>();
    private final Map<String, Long> lastUpdatedAt = new ConcurrentHashMap<>();
    private BukkitTask pollTask;

    public ServerStatusTracker(CelestiaHubUIPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        pollTask = Bukkit.getScheduler().runTaskTimer(plugin, this::pollAll, 40L, REFRESH_INTERVAL_TICKS);
    }

    public void stop() {
        if (pollTask != null) {
            pollTask.cancel();
            pollTask = null;
        }
    }

    public void pollAll() {
        Collection<? extends Player> players = Bukkit.getOnlinePlayers();
        if (players.isEmpty()) {
            return;
        }
        Player carrier = players.iterator().next();
        if (!carrier.isOnline()) {
            return;
        }
        HubConfig cfg = plugin.hubConfig();
        for (GameCard card : cfg.enabledGames()) {
            if (card.actionType() != GameCard.ActionType.CONNECT) {
                continue;
            }
            String server = card.targetServer();
            if (server == null || server.isBlank()) {
                continue;
            }
            requestPlayerCount(carrier, server.trim());
        }
    }

    private void requestPlayerCount(Player carrier, String serverName) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeUTF("PlayerCount");
            out.writeUTF(serverName);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.FINE, "Failed to encode PlayerCount request for " + serverName, ex);
            return;
        }
        carrier.sendPluginMessage(plugin, ActionDispatcher.BUNGEECORD_CHANNEL, bytes.toByteArray());
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!ActionDispatcher.BUNGEECORD_CHANNEL.equals(channel) || message == null || message.length == 0) {
            return;
        }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(message))) {
            String subChannel = in.readUTF();
            if (!"PlayerCount".equals(subChannel)) {
                return;
            }
            String server = in.readUTF();
            int count = in.readInt();
            if (server != null && !server.isBlank() && count >= 0) {
                String key = server.trim().toLowerCase(Locale.ROOT);
                onlineCounts.put(key, count);
                lastUpdatedAt.put(key, System.currentTimeMillis());
            }
        } catch (IOException ignored) {
            // Ignore malformed or unrelated BungeeCord payloads
        }
    }

    /** Returns live player count for serverName, or -1 if unknown or stale. */
    public int getOnlineCount(String serverName) {
        if (serverName == null || serverName.isBlank()) {
            return -1;
        }
        String key = serverName.trim().toLowerCase(Locale.ROOT);
        Long ts = lastUpdatedAt.get(key);
        Integer count = onlineCounts.get(key);
        if (ts == null || count == null || (System.currentTimeMillis() - ts) > STALE_AFTER_MS) {
            return -1;
        }
        return count;
    }

    public boolean isLiveRealm(GameCard card) {
        return card != null
                && card.enabled()
                && card.actionType() == GameCard.ActionType.CONNECT
                && card.targetServer() != null
                && !card.targetServer().isBlank();
    }

    public String formatStatusPlain(GameCard card) {
        if (card == null || !card.enabled()) {
            return "OFFLINE";
        }
        if (!isLiveRealm(card)) {
            return "COMING SOON";
        }
        int count = getOnlineCount(card.targetServer());
        return count >= 0 ? count + " ONLINE" : "ONLINE";
    }

    public String formatBedrockLivePill(GameCard card) {
        if (!isLiveRealm(card)) {
            return "";
        }
        int count = getOnlineCount(card.targetServer());
        return count >= 0 ? "§a" + count + " ONLINE" : "";
    }

    public String formatStatusBedrock(GameCard card) {
        if (card == null || !card.enabled()) {
            return "§cOFFLINE";
        }
        if (!isLiveRealm(card)) {
            boolean violet = "skyblock".equalsIgnoreCase(card.id());
            return (violet ? "§d" : "§6") + "COMING SOON";
        }
        int count = getOnlineCount(card.targetServer());
        return count >= 0 ? "§a" + count + " ONLINE" : "§aONLINE";
    }

    public Component formatStatusJava(GameCard card) {
        if (card == null || !card.enabled()) {
            return Component.text("● OFFLINE", COL_OFFLINE);
        }
        if (!isLiveRealm(card)) {
            boolean violet = "skyblock".equalsIgnoreCase(card.id());
            return Component.text("● COMING SOON", violet ? COL_SOON_VIOLET : COL_SOON_AMBER);
        }
        int count = getOnlineCount(card.targetServer());
        return Component.text(count >= 0 ? "● " + count + " ONLINE" : "● ONLINE", COL_LIVE);
    }

    public String formatHeaderSuffix(GameCard active) {
        if (!isLiveRealm(active)) {
            return "";
        }
        int count = getOnlineCount(active.targetServer());
        return count >= 0 ? "  ·  " + active.name() + ": " + count + " online" : "";
    }
}
