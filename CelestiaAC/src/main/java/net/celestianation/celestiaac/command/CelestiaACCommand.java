package net.celestianation.celestiaac.command;

import net.celestianation.celestiaac.CelestiaACPlugin;
import net.celestianation.celestiaac.check.CheckType;
import net.celestianation.celestiaac.config.ACConfig;
import net.celestianation.celestiaac.data.PlayerState;
import net.celestianation.celestiaac.data.PlayerStateManager;
import net.celestianation.celestiaac.discord.DiscordWebhookService;
import net.celestianation.celestiaac.gui.ACMonitorGUI;
import net.celestianation.celestiaac.hook.BedrockDetector;
import net.celestianation.celestiaac.punish.PunishmentManager;
import net.celestianation.celestiaac.punish.PunishmentRecord;
import net.celestianation.celestiaac.util.TextUtil;
import net.celestianation.celestiaac.visual.AntiEspService;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class CelestiaACCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBS = List.of(
            "gui", "alerts", "inspect", "top", "checks", "toggle", "autopunish",
            "freeze", "history", "warn", "kick", "tempban", "ban", "unban",
            "resetvl", "testwebhook", "status", "reload"
    );

    private final CelestiaACPlugin plugin;
    private final ACConfig config;
    private final PlayerStateManager states;
    private final PunishmentManager punishments;
    private final DiscordWebhookService webhook;
    private final AntiEspService antiEsp;
    private final BedrockDetector bedrock;
    private final ACMonitorGUI gui;

    public CelestiaACCommand(
            CelestiaACPlugin plugin,
            ACConfig config,
            PlayerStateManager states,
            PunishmentManager punishments,
            DiscordWebhookService webhook,
            AntiEspService antiEsp,
            BedrockDetector bedrock,
            ACMonitorGUI gui
    ) {
        this.plugin = plugin;
        this.config = config;
        this.states = states;
        this.punishments = punishments;
        this.webhook = webhook;
        this.antiEsp = antiEsp;
        this.bedrock = bedrock;
        this.gui = gui;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("celestiaac.staff")) {
            sender.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Kamu tidak memiliki izin untuk perintah ini."));
            return true;
        }
        String sub = args.length == 0 ? "gui" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "gui", "menu" -> {
                if (!(sender instanceof Player p)) {
                    sendStatus(sender);
                    return true;
                }
                gui.openMain(p);
            }
            case "alerts" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage("Khusus pemain.");
                    return true;
                }
                PlayerState s = states.getOrCreate(p);
                s.setAlertsEnabled(!s.alertsEnabled());
                p.sendMessage(TextUtil.mm(config.prefix() + "Alert staf: " + (s.alertsEnabled() ? "<#2ECC71>AKTIF" : "<#E74C3C>NONAKTIF")));
            }
            case "inspect" -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage("Khusus pemain.");
                    return true;
                }
                if (args.length < 2) {
                    gui.openSuspects(p);
                    return true;
                }
                Player t = Bukkit.getPlayer(args[1]);
                if (t == null) {
                    p.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Pemain tidak online."));
                    return true;
                }
                gui.openInspect(p, t);
            }
            case "top" -> {
                if (sender instanceof Player p) {
                    gui.openSuspects(p);
                } else {
                    for (PlayerState s : states.topSuspects(10)) {
                        sender.sendMessage("- " + s.name() + " (" + s.deviceLabel() + ") VL=" + String.format(Locale.ROOT, "%.1f", s.totalVl()));
                    }
                }
            }
            case "checks" -> {
                if (sender instanceof Player p) {
                    gui.openChecks(p);
                } else {
                    for (CheckType t : CheckType.values()) {
                        sender.sendMessage("- " + t.id() + ": " + (config.check(t).enabled() ? "ON" : "OFF"));
                    }
                }
            }
            case "toggle" -> {
                if (!sender.hasPermission("celestiaac.admin")) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Butuh permission celestiaac.admin."));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#9A9184>Gunakan: /ac toggle <id_check>"));
                    return true;
                }
                CheckType t = CheckType.byId(args[1]);
                if (t == null) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Check tidak ditemukan: " + TextUtil.escape(args[1])));
                    return true;
                }
                boolean next = !config.check(t).enabled();
                config.setCheckEnabled(t, next);
                sender.sendMessage(TextUtil.mm(config.prefix() + t.displayName() + " → " + (next ? "<#2ECC71>AKTIF" : "<#E74C3C>NONAKTIF")));
            }
            case "autopunish" -> {
                if (!sender.hasPermission("celestiaac.admin")) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Butuh permission celestiaac.admin."));
                    return true;
                }
                boolean next = args.length >= 2 ? args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("true") : !config.autoPunish();
                config.setAutoPunish(next);
                sender.sendMessage(TextUtil.mm(config.prefix() + "Auto-Punish: " + (next ? "<#E74C3C>AKTIF" : "<#F39C12>MONITOR SAJA")));
            }
            case "freeze" -> {
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#9A9184>Gunakan: /ac freeze <pemain>"));
                    return true;
                }
                Player t = Bukkit.getPlayer(args[1]);
                if (t == null) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Pemain tidak online."));
                    return true;
                }
                PlayerState ts = states.getOrCreate(t);
                boolean next = !ts.isFrozen();
                ts.setFrozen(next, next ? sender.getName() : "");
                sender.sendMessage(TextUtil.mm(config.prefix() + t.getName() + (next ? " <#3498DB>DIBEKUKAN." : " <#2ECC71>DILEPAS.")));
                t.sendMessage(TextUtil.mm(config.prefix() + (next ? "<#E74C3C>Kamu dibekukan staf! Jangan logout." : "<#2ECC71>Freeze telah dilepas.")));
            }
            case "resetvl" -> {
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#9A9184>Gunakan: /ac resetvl <pemain>"));
                    return true;
                }
                Player t = Bukkit.getPlayer(args[1]);
                if (t == null) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Pemain tidak online."));
                    return true;
                }
                states.getOrCreate(t).resetAllVl();
                sender.sendMessage(TextUtil.mm(config.prefix() + "<#2ECC71>Semua VL " + t.getName() + " direset."));
            }
            case "history" -> {
                if (args.length < 2 && sender instanceof Player p) {
                    gui.openHistory(p);
                    return true;
                }
                List<PunishmentRecord> list = args.length >= 2
                        ? punishments.historyFor(args[1], 10)
                        : punishments.recentHistory(10);
                if (list.isEmpty()) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#9A9184>Belum ada riwayat hukuman."));
                    return true;
                }
                for (PunishmentRecord r : list) {
                    sender.sendMessage(TextUtil.mm("<#635C52>• <#E74C3C>" + r.action().toUpperCase(Locale.ROOT)
                            + " <#F3EFE8>" + TextUtil.escape(r.playerName())
                            + (r.duration().isBlank() ? "" : " (" + r.duration() + ")")
                            + " <#9A9184>— " + TextUtil.escape(r.reason())));
                }
            }
            case "warn", "kick" -> {
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#9A9184>Gunakan: /ac " + sub + " <pemain> [alasan]"));
                    return true;
                }
                String targetName = args[1];
                String reason = args.length >= 3 ? String.join(" ", Arrays.copyOfRange(args, 2, args.length)) : "Pelanggaran CelestiaAC";
                Player t = Bukkit.getPlayerExact(targetName);
                boolean isBe = bedrock.isBedrock(t != null ? t.getUniqueId() : null, targetName);
                punishments.executePunishment(t != null ? t.getUniqueId() : null, targetName, isBe, sub, "", reason, sender.getName());
                sender.sendMessage(TextUtil.mm(config.prefix() + "<#2ECC71>" + sub.toUpperCase(Locale.ROOT) + " dikirim ke " + TextUtil.escape(targetName)));
            }
            case "tempban" -> {
                if (!sender.hasPermission("celestiaac.punish")) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Butuh permission celestiaac.punish."));
                    return true;
                }
                if (args.length < 3) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#9A9184>Gunakan: /ac tempban <pemain> <durasi: 1h/1d/7d> [alasan]"));
                    return true;
                }
                String targetName = args[1];
                String dur = args[2];
                String reason = args.length >= 4 ? String.join(" ", Arrays.copyOfRange(args, 3, args.length)) : "Terdeteksi cheat (CelestiaAC)";
                Player t = Bukkit.getPlayerExact(targetName);
                boolean isBe = bedrock.isBedrock(t != null ? t.getUniqueId() : null, targetName);
                punishments.executePunishment(t != null ? t.getUniqueId() : null, targetName, isBe, "tempban", dur, reason, sender.getName());
                sender.sendMessage(TextUtil.mm(config.prefix() + "<#2ECC71>TempBan " + dur + " diterapkan pada " + TextUtil.escape(targetName)));
            }
            case "ban" -> {
                if (!sender.hasPermission("celestiaac.punish")) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Butuh permission celestiaac.punish."));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#9A9184>Gunakan: /ac ban <pemain> [alasan]"));
                    return true;
                }
                String targetName = args[1];
                String reason = args.length >= 3 ? String.join(" ", Arrays.copyOfRange(args, 2, args.length)) : "Cheat berat (CelestiaAC)";
                Player t = Bukkit.getPlayerExact(targetName);
                boolean isBe = bedrock.isBedrock(t != null ? t.getUniqueId() : null, targetName);
                punishments.executePunishment(t != null ? t.getUniqueId() : null, targetName, isBe, "ban", "", reason, sender.getName());
                sender.sendMessage(TextUtil.mm(config.prefix() + "<#2ECC71>Ban permanen diterapkan pada " + TextUtil.escape(targetName)));
            }
            case "unban" -> {
                if (!sender.hasPermission("celestiaac.punish")) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Butuh permission celestiaac.punish."));
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#9A9184>Gunakan: /ac unban <pemain>"));
                    return true;
                }
                punishments.executePunishment(null, args[1], false, "unban", "", "Dicabut oleh " + sender.getName(), sender.getName());
                sender.sendMessage(TextUtil.mm(config.prefix() + "<#2ECC71>Unban diterapkan untuk " + TextUtil.escape(args[1])));
            }
            case "testwebhook" -> {
                if (!sender.hasPermission("celestiaac.admin")) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Butuh permission celestiaac.admin."));
                    return true;
                }
                if (!config.webhookEnabled()) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Webhook belum aktif di config.yml."));
                    return true;
                }
                webhook.sendTest(sender.getName());
                sender.sendMessage(TextUtil.mm(config.prefix() + "<#2ECC71>Embed tes dikirim ke Discord!"));
            }
            case "status" -> sendStatus(sender);
            case "reload" -> {
                if (!sender.hasPermission("celestiaac.admin")) {
                    sender.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Butuh permission celestiaac.admin."));
                    return true;
                }
                plugin.reloadAll();
                sender.sendMessage(TextUtil.mm(config.prefix() + "<#2ECC71>Konfigurasi CelestiaAC berhasil dimuat ulang!"));
            }
            default -> sender.sendMessage(TextUtil.mm(config.prefix() + "<#9A9184>Subperintah: /ac " + String.join("|", SUBS)));
        }
        return true;
    }

    private void sendStatus(CommandSender sender) {
        sender.sendMessage(TextUtil.mm(config.prefix() + "<#F3EFE8>Profil: <#DDA654>" + config.serverProfile().toUpperCase(Locale.ROOT)
                + " <#635C52>| TPS: <#2ECC71>" + String.format(Locale.ROOT, "%.2f", states.currentTps())
                + " <#635C52>| ProtocolLib: " + (plugin.isProtocolLibReady() ? "<#2ECC71>OK" : "<#E74C3C>MISSING")
                + " <#635C52>| Floodgate: " + (bedrock.isAvailable() ? "<#2ECC71>OK" : "<#F39C12>OFF")));
        sender.sendMessage(TextUtil.mm(config.prefix() + "<#9A9184>Java: <#5DADE2>" + states.countOnlineJava()
                + " <#635C52>| Bedrock: <#2ECC71>" + states.countOnlineBedrock()
                + " <#635C52>| Anti-ESP: <#9B59B6>" + antiEsp.totalHiddenPairs() + "p/" + antiEsp.totalHiddenContainers() + "c"
                + " <#635C52>| Auto-Punish: " + (config.autoPunish() ? "<#E74C3C>ON" : "<#F39C12>OFF")
                + " <#635C52>| Webhook: " + (config.webhookEnabled() ? "<#2ECC71>ON" : "<#E74C3C>OFF")));
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (!sender.hasPermission("celestiaac.staff")) {
            return List.of();
        }
        if (args.length == 1) {
            String pref = args[0].toLowerCase(Locale.ROOT);
            return SUBS.stream().filter(s -> s.startsWith(pref)).toList();
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            String pref = args[1].toLowerCase(Locale.ROOT);
            if (sub.equals("toggle")) {
                List<String> out = new ArrayList<>();
                for (CheckType t : CheckType.values()) {
                    if (t.id().startsWith(pref)) out.add(t.id());
                }
                return out;
            }
            if (sub.equals("autopunish")) {
                return List.of("on", "off");
            }
            if (List.of("inspect", "freeze", "resetvl", "warn", "kick", "tempban", "ban", "history").contains(sub)) {
                List<String> out = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getName().toLowerCase(Locale.ROOT).startsWith(pref)) out.add(p.getName());
                }
                return out;
            }
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("tempban")) {
            return List.of("30m", "1h", "6h", "24h", "7d", "30d");
        }
        return List.of();
    }
}
