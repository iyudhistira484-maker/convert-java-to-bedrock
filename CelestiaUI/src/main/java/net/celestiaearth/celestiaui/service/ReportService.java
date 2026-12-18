package net.celestiaearth.celestiaui.service;

import net.celestiaearth.celestiaui.config.ConfigManager;
import net.celestiaearth.celestiaui.util.InputValidator;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Handles player/bug report submissions: anti-spam cooldown (persists across relog
 * in memory until expired), synchronized async file logging, and optional async
 * Discord webhook forwarding with strict URL validation and disabled mentions.
 */
public final class ReportService {
    private static final int MAX_COOLDOWN_ENTRIES = 4096;
    private static final DateTimeFormatter TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'").withZone(ZoneOffset.UTC);

    private final Plugin plugin;
    private final ConfigManager config;
    private final Map<UUID, Long> lastReportMs = new ConcurrentHashMap<>();
    private final AtomicInteger counter = new AtomicInteger(1);
    private final Object fileLock = new Object();
    private final HttpClient httpClient;

    public ReportService(Plugin plugin, ConfigManager config) {
        this.plugin = plugin;
        this.config = config;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(8))
                .build();
    }

    /**
     * Returns remaining cooldown seconds, or 0 if allowed.
     */
    public long remainingCooldownSeconds(UUID uuid) {
        long cooldownMs = config.reportCooldownSeconds() * 1000L;
        if (cooldownMs <= 0L) {
            return 0L;
        }
        Long prev = lastReportMs.get(uuid);
        if (prev == null) {
            return 0L;
        }
        long elapsed = System.currentTimeMillis() - prev;
        if (elapsed >= cooldownMs) {
            lastReportMs.remove(uuid, prev);
            return 0L;
        }
        return (cooldownMs - elapsed + 999L) / 1000L;
    }

    public void recordSubmission(UUID uuid) {
        long now = System.currentTimeMillis();
        long cooldownMs = Math.max(1000L, config.reportCooldownSeconds() * 1000L);
        if (lastReportMs.size() >= MAX_COOLDOWN_ENTRIES) {
            lastReportMs.entrySet().removeIf(e -> (now - e.getValue()) >= cooldownMs);
            if (lastReportMs.size() >= MAX_COOLDOWN_ENTRIES) {
                lastReportMs.clear();
            }
        }
        lastReportMs.put(uuid, now);
    }

    public String nextReportId() {
        int seq = counter.getAndIncrement() & 0xFFFF;
        long sec = Instant.now().getEpochSecond() & 0xFFFFFFL;
        return String.format(Locale.ROOT, "RPT-%04X%02X", (int) (sec & 0xFFFFL), seq & 0xFF);
    }

    public void dispatchAsync(String reportId, Player reporter, String category, String target, String detail) {
        String reporterName = reporter.getName();
        String reporterUuid = reporter.getUniqueId().toString();
        Location loc = reporter.getLocation();
        String world = loc.getWorld() == null ? "world" : loc.getWorld().getName();
        String locStr = world + " (" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ() + ")";
        String timestamp = TS_FMT.format(Instant.now());
        String displayTarget = (target == null || target.isBlank()) ? "-" : target;

        boolean webhookEnabled = config.bool("report.discord_webhook.enabled", false);
        String webhookUrl = config.string("report.discord_webhook.url", "").trim();
        String webhookUsername = config.string("report.discord_webhook.username", "CelestiaUI Laporan");
        String serverName = config.serverName();
        Path logFile = plugin.getDataFolder().toPath().resolve("reports.log");

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            appendLog(logFile, timestamp, reportId, reporterName, reporterUuid, category, displayTarget, locStr, detail);
            if (webhookEnabled && !webhookUrl.isEmpty()) {
                sendWebhook(webhookUrl, webhookUsername, serverName, reportId, reporterName, category, displayTarget, locStr, detail, timestamp);
            }
        });
    }

    private void appendLog(
            Path logFile,
            String timestamp,
            String reportId,
            String reporterName,
            String reporterUuid,
            String category,
            String target,
            String locStr,
            String detail
    ) {
        String line = "[" + timestamp + "] [" + reportId + "] "
                + "pelapor=" + reporterName + " (" + reporterUuid + ") | "
                + "kategori=" + category + " | "
                + "target=" + target + " | "
                + "lokasi=" + locStr + " | "
                + "detail=" + detail + System.lineSeparator();
        synchronized (fileLock) {
            try {
                Path parent = logFile.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                Files.writeString(logFile, line, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                plugin.getLogger().warning("Gagal menulis reports.log: " + e.getMessage());
            }
        }
    }

    private void sendWebhook(
            String url,
            String username,
            String serverName,
            String reportId,
            String reporterName,
            String category,
            String target,
            String locStr,
            String detail,
            String timestamp
    ) {
        if (!InputValidator.isDiscordWebhookUrl(url)) {
            plugin.getLogger().warning("URL webhook Discord laporan tidak valid (harus https://discord.com/api/webhooks/...).");
            return;
        }
        String payload = "{"
                + "\"username\":\"" + jsonEscape(username) + "\","
                + "\"allowed_mentions\":{\"parse\":[]},"
                + "\"embeds\":[{"
                + "\"title\":\"Laporan Baru [" + jsonEscape(reportId) + "]\","
                + "\"color\":7136711,"
                + "\"fields\":["
                + "{\"name\":\"Pelapor\",\"value\":\"" + jsonEscape(reporterName) + "\",\"inline\":true},"
                + "{\"name\":\"Kategori\",\"value\":\"" + jsonEscape(category) + "\",\"inline\":true},"
                + "{\"name\":\"Target / Lokasi\",\"value\":\"" + jsonEscape(target) + "\",\"inline\":true},"
                + "{\"name\":\"Posisi Pelapor\",\"value\":\"" + jsonEscape(locStr) + "\",\"inline\":false},"
                + "{\"name\":\"Kronologi / Detail\",\"value\":\"" + jsonEscape(detail) + "\",\"inline\":false}"
                + "],"
                + "\"footer\":{\"text\":\"" + jsonEscape(serverName + " • " + timestamp) + "\"}"
                + "}]}";
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .header("User-Agent", "CelestiaUI-PaperPlugin/1.2.0")
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                plugin.getLogger().warning("Webhook Discord laporan gagal (HTTP " + response.statusCode() + ").");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            plugin.getLogger().warning("Gagal mengirim webhook Discord laporan: " + e.getMessage());
        }
    }

    private static String jsonEscape(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length() + 16);
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }

    public void shutdown() {
        lastReportMs.clear();
        try {
            httpClient.shutdownNow();
        } catch (Exception ignored) {
        }
    }
}
