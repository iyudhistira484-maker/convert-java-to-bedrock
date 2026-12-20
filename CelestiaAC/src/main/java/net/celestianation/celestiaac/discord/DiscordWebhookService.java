package net.celestianation.celestiaac.discord;

import net.celestianation.celestiaac.check.CheckType;
import net.celestianation.celestiaac.config.ACConfig;
import net.celestianation.celestiaac.data.PlayerState;
import net.celestianation.celestiaac.util.TextUtil;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class DiscordWebhookService {
    private final Plugin plugin;
    private final ACConfig config;
    private final HttpClient http;
    private final ExecutorService executor;
    private final Map<String, Long> cooldowns = new ConcurrentHashMap<>();
    private volatile long rateLimitUntilMs;

    public DiscordWebhookService(Plugin plugin, ACConfig config) {
        this.plugin = plugin;
        this.config = config;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(6))
                .build();
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "CelestiaAC-DiscordWebhook");
            t.setDaemon(true);
            return t;
        });
    }

    public void sendAlert(Player player, PlayerState state, CheckType check, double vl, int maxVl, String action, String detail, double tps) {
        if (!config.webhookEnabled() || !config.webhookSendAlerts() || vl < config.webhookMinVlForAlert()) {
            return;
        }
        String key = player.getUniqueId() + ":" + check.id();
        long now = System.currentTimeMillis();
        Long last = cooldowns.get(key);
        if (last != null && now - last < config.webhookAlertCooldownSeconds() * 1000L) {
            return;
        }
        cooldowns.put(key, now);

        int color = switch (check.category()) {
            case INVENTORY -> 0xDC5CEB;
            case VISUAL -> 0x9B59B6;
            case COMBAT -> 0xE74C3C;
            case EXPLOIT -> 0xE67E22;
            default -> 0xDDA654;
        };
        Location loc = player.getLocation();
        String coords = (loc.getWorld() != null ? loc.getWorld().getName() : "?")
                + " " + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ();
        String clientBadge = state.isBedrock() ? "BEDROCK (" + state.deviceLabel() + ")" : "JAVA";
        String title = "⚠️ Deteksi: " + check.displayName() + " [" + config.serverName() + "]";

        String payload = buildEmbed(
                title,
                color,
                "Pemain", player.getName() + " • `" + clientBadge + "`",
                "Check", "`" + check.id() + "` (" + check.category().label() + ")",
                "VL", String.format(Locale.ROOT, "%.1f / %d", vl, maxVl),
                "Aksi", action,
                "Ping / TPS", player.getPing() + "ms / " + String.format(Locale.ROOT, "%.1f", tps),
                "Lokasi", "`" + coords + "`",
                "Detail", detail == null || detail.isBlank() ? "-" : detail
        );
        dispatchAsync(payload);
    }

    public void sendPunishment(String playerName, boolean bedrock, String action, String duration, String reason, String staff) {
        if (!config.webhookEnabled() || !config.webhookSendPunishments()) {
            return;
        }
        int color = switch (action.toLowerCase(Locale.ROOT)) {
            case "ban", "permban" -> 0xA93226;
            case "tempban" -> 0xC0392B;
            case "kick" -> 0xE74C3C;
            default -> 0xF39C12;
        };
        String title = "🔨 Hukuman: " + action.toUpperCase(Locale.ROOT) + " [" + config.serverName() + "]";
        String payload = buildEmbed(
                title,
                color,
                "Pemain", playerName + " • `" + (bedrock ? "BEDROCK" : "JAVA") + "`",
                "Aksi", action.toUpperCase(Locale.ROOT),
                "Durasi", (duration == null || duration.isBlank()) ? "N/A" : duration,
                "Oleh", staff,
                "Server", config.serverProfile().toUpperCase(Locale.ROOT),
                "Alasan", reason == null ? "-" : reason,
                "Waktu", Instant.now().toString()
        );
        dispatchAsync(payload);
    }

    public void sendTest(String senderName) {
        if (!config.webhookEnabled()) {
            return;
        }
        String payload = buildEmbed(
                "✅ Tes Webhook CelestiaAC [" + config.serverName() + "]",
                0x2ECC71,
                "Status", "Terhubung & siap mengirim alert anti-cheat!",
                "Profil", config.serverProfile().toUpperCase(Locale.ROOT),
                "Diuji Oleh", senderName,
                "Anti-ESP", config.antiEspPlayerOcclusion() ? "Aktif" : "Nonaktif",
                "Container-ESP", config.antiEspContainers() ? "Aktif" : "Nonaktif",
                "Auto-Punish", config.autoPunish() ? "Aktif" : "Monitor Only",
                "Provider Ban", config.punishmentProvider().toUpperCase(Locale.ROOT)
        );
        dispatchAsync(payload);
    }

    private String buildEmbed(String title, int color, String... kvPairs) {
        StringBuilder fields = new StringBuilder("[");
        for (int i = 0; i + 1 < kvPairs.length; i += 2) {
            if (i > 0) fields.append(',');
            boolean inline = i < kvPairs.length - 2;
            fields.append("{\"name\":\"").append(TextUtil.jsonEscape(kvPairs[i]))
                    .append("\",\"value\":\"").append(TextUtil.jsonEscape(kvPairs[i + 1]))
                    .append("\",\"inline\":").append(inline).append('}');
        }
        fields.append(']');

        return "{\"username\":\"" + TextUtil.jsonEscape(config.webhookUsername()) + "\","
                + "\"allowed_mentions\":{\"parse\":[]},"
                + "\"embeds\":[{\"title\":\"" + TextUtil.jsonEscape(title) + "\","
                + "\"color\":" + color + ","
                + "\"fields\":" + fields + ","
                + "\"footer\":{\"text\":\"CelestiaAC • Celestia Nation Anti-Cheat\"},"
                + "\"timestamp\":\"" + Instant.now() + "\"}]}";
    }

    private void dispatchAsync(String jsonPayload) {
        long now = System.currentTimeMillis();
        if (now < rateLimitUntilMs) {
            return;
        }
        String url = config.webhookUrl();
        if (!url.startsWith("https://")) {
            return;
        }
        executor.execute(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                        .timeout(Duration.ofSeconds(8))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
                        .build();
                HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() == 429) {
                    rateLimitUntilMs = System.currentTimeMillis() + 5000L;
                    plugin.getLogger().warning("Discord webhook rate-limited (429), cooldown 5s.");
                } else if (resp.statusCode() >= 400) {
                    plugin.getLogger().warning("Discord webhook gagal HTTP " + resp.statusCode());
                }
            } catch (Throwable ex) {
                plugin.getLogger().warning("Discord webhook error: " + ex.getMessage());
            }
        });
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}
