package net.celestianation.celestiaac.punish;

import net.celestianation.celestiaac.check.CheckType;
import net.celestianation.celestiaac.config.ACConfig;
import net.celestianation.celestiaac.data.PlayerState;
import net.celestianation.celestiaac.discord.DiscordWebhookService;
import net.celestianation.celestiaac.util.TextUtil;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Built-in persistent punishment system (warn/kick/tempban/ban/unban + strike escalation ladder),
 * with optional plug-and-play AdvancedBan / custom console command provider mode.
 */
public final class PunishmentManager {
    private final Plugin plugin;
    private final ACConfig config;
    private final DiscordWebhookService webhook;
    private final File file;
    private final List<PunishmentRecord> history = new ArrayList<>();
    private final Map<UUID, Integer> strikes = new ConcurrentHashMap<>();

    public PunishmentManager(Plugin plugin, ACConfig config, DiscordWebhookService webhook) {
        this.plugin = plugin;
        this.config = config;
        this.webhook = webhook;
        this.file = new File(plugin.getDataFolder(), "punishments.yml");
        load();
    }

    public synchronized void load() {
        history.clear();
        strikes.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection st = yml.getConfigurationSection("strikes");
        if (st != null) {
            for (String key : st.getKeys(false)) {
                try {
                    strikes.put(UUID.fromString(key), st.getInt(key, 0));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        List<Map<?, ?>> list = yml.getMapList("history");
        for (Map<?, ?> map : list) {
            long ts = map.get("ts") instanceof Number n ? n.longValue() : System.currentTimeMillis();
            String uuid = str(map.get("uuid"), "");
            String name = str(map.get("name"), "?");
            boolean bedrock = Boolean.TRUE.equals(map.get("bedrock"));
            String action = str(map.get("action"), "warn");
            String duration = str(map.get("duration"), "");
            String reason = str(map.get("reason"), "-");
            String staff = str(map.get("staff"), "CelestiaAC");
            history.add(new PunishmentRecord(ts, uuid, name, bedrock, action, duration, reason, staff));
        }
    }

    public synchronized void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (Map.Entry<UUID, Integer> e : strikes.entrySet()) {
            yml.set("strikes." + e.getKey(), e.getValue());
        }
        List<Map<String, Object>> serialized = new ArrayList<>();
        int start = Math.max(0, history.size() - 250);
        for (int i = start; i < history.size(); i++) {
            PunishmentRecord r = history.get(i);
            serialized.add(Map.of(
                    "ts", r.timestampMs(),
                    "uuid", r.uuid(),
                    "name", r.playerName(),
                    "bedrock", r.bedrock(),
                    "action", r.action(),
                    "duration", r.duration(),
                    "reason", r.reason(),
                    "staff", r.staff()
            ));
        }
        yml.set("history", serialized);
        try {
            plugin.getDataFolder().mkdirs();
            yml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("Gagal menyimpan punishments.yml: " + ex.getMessage());
        }
    }

    public void escalate(Player player, PlayerState state, CheckType check) {
        if (!config.autoPunish()) {
            return;
        }
        int nextStrike = strikes.merge(player.getUniqueId(), 1, Integer::sum);
        state.resetVl(check);

        List<ACConfig.EscalationStep> steps = config.escalation();
        ACConfig.EscalationStep chosen = steps.get(steps.size() - 1);
        for (ACConfig.EscalationStep step : steps) {
            if (step.strike() == nextStrike) {
                chosen = step;
                break;
            }
        }
        String reason = chosen.reason()
                .replace("{check}", check.displayName())
                .replace("{strike}", String.valueOf(nextStrike));
        executePunishment(player.getUniqueId(), player.getName(), state.isBedrock(),
                chosen.action(), chosen.duration(), reason, "CelestiaAC");
    }

    public void executePunishment(UUID uuid, String playerName, boolean bedrock, String actionRaw, String durationRaw, String reason, String staff) {
        String action = actionRaw == null ? "warn" : actionRaw.trim().toLowerCase(Locale.ROOT);
        String duration = durationRaw == null ? "" : durationRaw.trim();
        String safeReason = (reason == null || reason.isBlank()) ? "Pelanggaran CelestiaAC" : reason.trim();
        String provider = config.punishmentProvider();

        PunishmentRecord rec = new PunishmentRecord(
                System.currentTimeMillis(),
                uuid != null ? uuid.toString() : "",
                playerName,
                bedrock,
                action,
                duration,
                safeReason,
                staff
        );
        synchronized (this) {
            history.add(rec);
        }
        save();
        webhook.sendPunishment(playerName, bedrock, action, duration, safeReason, staff);

        Runnable run = () -> {
            if (provider.equals("advancedban") && Bukkit.getPluginManager().isPluginEnabled("AdvancedBan")) {
                if (dispatchAdvancedBan(playerName, action, duration, safeReason)) {
                    return;
                }
            } else if (provider.equals("command")) {
                if (dispatchCustomTemplate(playerName, action, duration, safeReason)) {
                    return;
                }
            }
            applyBuiltin(playerName, action, duration, safeReason);
        };
        if (Bukkit.isPrimaryThread()) {
            run.run();
        } else {
            Bukkit.getScheduler().runTask(plugin, run);
        }
    }

    private boolean dispatchAdvancedBan(String playerName, String action, String duration, String reason) {
        String cmd = switch (action) {
            case "warn" -> "warn " + playerName + " " + reason;
            case "kick" -> "kick " + playerName + " " + reason;
            case "tempban" -> "tempban " + playerName + " " + (duration.isBlank() ? "1h" : duration) + " " + reason;
            case "ban", "permban" -> "ban " + playerName + " " + reason;
            case "unban" -> "unban " + playerName;
            default -> "";
        };
        if (cmd.isEmpty()) return false;
        return Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
    }

    private boolean dispatchCustomTemplate(String playerName, String action, String duration, String reason) {
        String tpl = config.commandTemplate(action);
        if (tpl == null || tpl.isBlank()) return false;
        String cmd = tpl.replace("{player}", playerName)
                .replace("{duration}", duration)
                .replace("{reason}", reason);
        return Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
    }

    private void applyBuiltin(String playerName, String action, String duration, String reason) {
        Player online = Bukkit.getPlayerExact(playerName);
        switch (action) {
            case "warn" -> {
                if (online != null && online.isOnline()) {
                    online.sendMessage(TextUtil.mm(config.prefix()
                            + "<#F39C12><bold>PERINGATAN:</bold></#F39C12> <#F3EFE8>" + TextUtil.escape(reason)));
                }
            }
            case "kick" -> {
                if (online != null && online.isOnline()) {
                    online.kick(TextUtil.mm(
                            "<#E74C3C><bold>CELESTIAAC</bold></#E74C3C>\n\n"
                                    + "<#F3EFE8>Kamu dikeluarkan dari server.</#F3EFE8>\n"
                                    + "<#9A9184>Alasan:</#9A9184> <#DDA654>" + TextUtil.escape(reason) + "</#DDA654>"
                    ));
                }
            }
            case "tempban" -> {
                long ms = TextUtil.parseDurationMillis(duration.isBlank() ? "1h" : duration);
                Date expires = ms > 0 ? Date.from(Instant.now().plusMillis(ms)) : null;
                addProfileBan(playerName, expires, reason);
                if (online != null && online.isOnline()) {
                    online.kick(TextUtil.mm(
                            "<#E74C3C><bold>CELESTIAAC — DIBANNED SEMENTARA</bold></#E74C3C>\n\n"
                                    + "<#9A9184>Durasi:</#9A9184> <#F3EFE8>" + TextUtil.formatDuration(ms > 0 ? ms : -1) + "</#F3EFE8>\n"
                                    + "<#9A9184>Alasan:</#9A9184> <#DDA654>" + TextUtil.escape(reason) + "</#DDA654>"
                    ));
                }
            }
            case "ban", "permban" -> {
                addProfileBan(playerName, null, reason);
                if (online != null && online.isOnline()) {
                    online.kick(TextUtil.mm(
                            "<#C0392B><bold>CELESTIAAC — DIBANNED PERMANEN</bold></#C0392B>\n\n"
                                    + "<#9A9184>Alasan:</#9A9184> <#DDA654>" + TextUtil.escape(reason) + "</#DDA654>"
                    ));
                }
            }
            case "unban" -> {
                try {
                    BanList<com.destroystokyo.paper.profile.PlayerProfile> list = Bukkit.getBanList(BanList.Type.PROFILE);
                    list.pardon(Bukkit.createProfile(playerName));
                } catch (Throwable ignored) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "pardon " + playerName);
                }
            }
            default -> {
            }
        }
    }

    private void addProfileBan(String playerName, Date expires, String reason) {
        try {
            BanList<com.destroystokyo.paper.profile.PlayerProfile> list = Bukkit.getBanList(BanList.Type.PROFILE);
            Player online = Bukkit.getPlayerExact(playerName);
            com.destroystokyo.paper.profile.PlayerProfile profile =
                    online != null ? online.getPlayerProfile() : Bukkit.createProfile(playerName);
            list.addBan(profile, reason, expires, "CelestiaAC");
        } catch (Throwable ex) {
            plugin.getLogger().warning("Gagal menambahkan ban native untuk " + playerName + ": " + ex.getMessage());
        }
    }

    public synchronized List<PunishmentRecord> recentHistory(int limit) {
        List<PunishmentRecord> copy = new ArrayList<>(history);
        Collections.reverse(copy);
        return copy.size() > limit ? copy.subList(0, limit) : copy;
    }

    public synchronized List<PunishmentRecord> historyFor(String playerName, int limit) {
        List<PunishmentRecord> out = new ArrayList<>();
        for (int i = history.size() - 1; i >= 0 && out.size() < limit; i--) {
            PunishmentRecord r = history.get(i);
            if (r.playerName().equalsIgnoreCase(playerName)) {
                out.add(r);
            }
        }
        return out;
    }

    public int strikesOf(UUID uuid) {
        return strikes.getOrDefault(uuid, 0);
    }

    private static String str(Object o, String def) {
        return o == null ? def : String.valueOf(o);
    }
}
