package net.celestianation.celestiaac.config;

import net.celestianation.celestiaac.check.CheckType;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ACConfig {
    public record CheckSettings(
            boolean enabled,
            int maxVl,
            boolean cancel,
            boolean setback,
            double bufferThreshold,
            double vlDecayPerMinute,
            boolean alertOnly
    ) {}

    public record EscalationStep(int strike, String action, String duration, String reason) {}

    private final JavaPlugin plugin;
    private FileConfiguration cfg;
    private final Map<CheckType, CheckSettings> checkSettings = new EnumMap<>(CheckType.class);
    private final List<EscalationStep> escalation = new ArrayList<>();
    private boolean liveAutoPunish;

    public ACConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        plugin.saveDefaultConfig();
        reload();
    }

    public void reload() {
        plugin.reloadConfig();
        this.cfg = plugin.getConfig();
        this.liveAutoPunish = cfg.getBoolean("punishments.auto-punish", true);

        checkSettings.clear();
        for (CheckType type : CheckType.values()) {
            String base = "checks." + type.id() + ".";
            boolean enabled = cfg.getBoolean(base + "enabled", true);
            int maxVl = Math.max(2, cfg.getInt(base + "max-vl", type.defaultMaxVl()));
            boolean cancel = cfg.getBoolean(base + "cancel", type.defaultCancel());
            boolean setback = cfg.getBoolean(base + "setback", type.defaultSetback());
            double buffer = Math.max(1.0, cfg.getDouble(base + "buffer", 3.0));
            double decay = Math.max(0.25, cfg.getDouble(base + "decay-per-minute", 1.5));
            boolean alertOnly = cfg.getBoolean(base + "alert-only", false);
            checkSettings.put(type, new CheckSettings(enabled, maxVl, cancel, setback, buffer, decay, alertOnly));
        }

        escalation.clear();
        ConfigurationSection escSec = cfg.getConfigurationSection("punishments.escalation");
        if (escSec != null) {
            for (String key : escSec.getKeys(false)) {
                int strike;
                try {
                    strike = Integer.parseInt(key.trim());
                } catch (NumberFormatException ignored) {
                    continue;
                }
                String action = escSec.getString(key + ".action", "warn").toLowerCase(Locale.ROOT);
                String duration = escSec.getString(key + ".duration", "");
                String reason = escSec.getString(key + ".reason", "Terdeteksi cheat ({check})");
                escalation.add(new EscalationStep(strike, action, duration, reason));
            }
            escalation.sort((a, b) -> Integer.compare(a.strike(), b.strike()));
        }
        if (escalation.isEmpty()) {
            escalation.add(new EscalationStep(1, "warn", "", "Peringatan: aktivitas tidak wajar ({check})"));
            escalation.add(new EscalationStep(2, "kick", "", "Dikeluarkan oleh CelestiaAC: {check}"));
            escalation.add(new EscalationStep(3, "tempban", "1h", "Cheat terdeteksi ({check})"));
            escalation.add(new EscalationStep(4, "tempban", "24h", "Pelanggaran berulang ({check})"));
            escalation.add(new EscalationStep(5, "tempban", "7d", "Pelanggaran berat berulang ({check})"));
        }
    }

    public String serverProfile() {
        return cfg.getString("server-profile", "earth");
    }

    public String serverName() {
        return cfg.getString("server-name", "Celestia Earth");
    }

    public String prefix() {
        return cfg.getString("prefix", "<#DDA654><bold>CelestiaAC</bold></#DDA654> <#635C52>»</#635C52> ");
    }

    public double minTps() {
        return cfg.getDouble("exemptions.min-tps", 17.0);
    }

    public int maxPingJava() {
        return cfg.getInt("exemptions.max-ping-java", 380);
    }

    public int maxPingBedrock() {
        return cfg.getInt("exemptions.max-ping-bedrock", 520);
    }

    public String bedrockPrefixFallback() {
        return cfg.getString("bedrock.prefix-fallback", ".");
    }

    public double bedrockReachBonus() {
        return cfg.getDouble("bedrock.reach-bonus", 0.65);
    }

    public double bedrockSpeedMultiplier() {
        return cfg.getDouble("bedrock.speed-multiplier", 1.22);
    }

    public int bedrockExtraAirTicks() {
        return cfg.getInt("bedrock.extra-air-ticks", 10);
    }

    public boolean bedrockRelaxRotationChecks() {
        return cfg.getBoolean("bedrock.relax-rotation-checks", true);
    }

    public boolean bedrockAlertOnlyCombat() {
        return cfg.getBoolean("bedrock.alert-only-rotation-and-kb", true);
    }

    public CheckSettings check(CheckType type) {
        return checkSettings.get(type);
    }

    public void setCheckEnabled(CheckType type, boolean enabled) {
        CheckSettings cur = checkSettings.get(type);
        if (cur != null) {
            checkSettings.put(type, new CheckSettings(
                    enabled, cur.maxVl(), cur.cancel(), cur.setback(),
                    cur.bufferThreshold(), cur.vlDecayPerMinute(), cur.alertOnly()
            ));
            cfg.set("checks." + type.id() + ".enabled", enabled);
            plugin.saveConfig();
        }
    }

    public boolean autoPunish() {
        return liveAutoPunish;
    }

    public void setAutoPunish(boolean value) {
        this.liveAutoPunish = value;
        cfg.set("punishments.auto-punish", value);
        plugin.saveConfig();
    }

    public String punishmentProvider() {
        return cfg.getString("punishments.provider", "builtin").toLowerCase(Locale.ROOT);
    }

    public List<EscalationStep> escalation() {
        return Collections.unmodifiableList(escalation);
    }

    public String commandTemplate(String action) {
        return cfg.getString("punishments.commands." + action, "");
    }

    public boolean webhookEnabled() {
        return cfg.getBoolean("discord.enabled", false) && !webhookUrl().isBlank();
    }

    public String webhookUrl() {
        return cfg.getString("discord.webhook-url", "").trim();
    }

    public String webhookUsername() {
        return cfg.getString("discord.username", "CelestiaAC");
    }

    public int webhookAlertCooldownSeconds() {
        return Math.max(2, cfg.getInt("discord.alert-cooldown-seconds", 8));
    }

    public boolean webhookSendAlerts() {
        return cfg.getBoolean("discord.send-alerts", true);
    }

    public boolean webhookSendPunishments() {
        return cfg.getBoolean("discord.send-punishments", true);
    }

    public int webhookMinVlForAlert() {
        return Math.max(1, cfg.getInt("discord.min-vl-for-alert", 3));
    }

    public boolean alertsSound() {
        return cfg.getBoolean("alerts.sound", true);
    }

    public int alertCooldownMs() {
        return Math.max(300, cfg.getInt("alerts.cooldown-ms", 1200));
    }

    public boolean antiEspPlayerOcclusion() {
        return cfg.getBoolean("anti-esp.player-occlusion.enabled", true);
    }

    public void setAntiEspPlayerOcclusion(boolean val) {
        cfg.set("anti-esp.player-occlusion.enabled", val);
        plugin.saveConfig();
    }

    public double antiEspPlayerMinDistance() {
        return cfg.getDouble("anti-esp.player-occlusion.min-distance", 14.0);
    }

    public double antiEspPlayerMaxDistance() {
        return cfg.getDouble("anti-esp.player-occlusion.max-distance", 72.0);
    }

    public int antiEspPlayerHideAfterCycles() {
        return Math.max(1, cfg.getInt("anti-esp.player-occlusion.hide-after-cycles", 2));
    }

    public int antiEspIntervalTicks() {
        return Math.max(4, cfg.getInt("anti-esp.player-occlusion.interval-ticks", 8));
    }

    public boolean antiEspHideForBedrock() {
        return cfg.getBoolean("anti-esp.player-occlusion.apply-to-bedrock-viewers", false);
    }

    public boolean antiEspSpoofEquipment() {
        return cfg.getBoolean("anti-esp.equipment-spoof.enabled", true);
    }

    public boolean antiEspSpoofHealth() {
        return cfg.getBoolean("anti-esp.health-spoof.enabled", true);
    }

    public int antiEspHealthMetadataIndex() {
        return cfg.getInt("anti-esp.health-spoof.metadata-index", 9);
    }

    public boolean antiEspContainers() {
        return cfg.getBoolean("anti-esp.container-hiding.enabled", true);
    }

    public void setAntiEspContainers(boolean val) {
        cfg.set("anti-esp.container-hiding.enabled", val);
        plugin.saveConfig();
    }

    public int antiEspContainerMaxY() {
        return cfg.getInt("anti-esp.container-hiding.max-y", 50);
    }

    public double antiEspContainerRevealDistance() {
        return cfg.getDouble("anti-esp.container-hiding.reveal-distance", 10.0);
    }

    public double antiEspContainerScanRadius() {
        return Math.min(48.0, cfg.getDouble("anti-esp.container-hiding.scan-radius", 28.0));
    }

    public boolean ensureCommandSuggestions() {
        return cfg.getBoolean("general.ensure-command-suggestions", true);
    }

    public int autoTotemMinEquipMsJava() {
        return Math.max(50, cfg.getInt("checks.autototem.min-equip-ms-java", 180));
    }

    public int autoTotemMinEquipMsBedrock() {
        return Math.max(50, cfg.getInt("checks.autototem.min-equip-ms-bedrock", 140));
    }

    public int timerMaxPacketsPerSecond() {
        return Math.max(22, cfg.getInt("checks.timer.max-packets-per-second", 26));
    }

    public double freecamReachBonus() {
        return cfg.getDouble("checks.freecam.reach-bonus", 1.15);
    }

    public boolean bool(String path, boolean def) {
        return cfg.getBoolean(path, def);
    }

    public double dbl(String path, double def) {
        return cfg.getDouble(path, def);
    }

    public int integer(String path, int def) {
        return cfg.getInt(path, def);
    }
}
