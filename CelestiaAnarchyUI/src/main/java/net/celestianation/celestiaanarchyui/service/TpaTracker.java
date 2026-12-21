package net.celestianation.celestiaanarchyui.service;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.celestianation.celestiaanarchyui.config.AnarchyConfig;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks pending /tpa & /tpahere requests across DonutCore / Essentials / custom TPA plugins
 * so Bedrock players get an automatic native Cumulus ModalForm popup (TERIMA / TOLAK) without
 * clicking chat text, and both Java + Bedrock get a unified /tpamenu + Utilitas quick bar.
 */
public final class TpaTracker {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    public enum RequestType {
        TPA,
        TPAHERE
    }

    public record PendingRequest(
            UUID senderUuid,
            String senderName,
            UUID targetUuid,
            String targetName,
            RequestType type,
            long createdAtMs
    ) {}

    private final CelestiaAnarchyUIPlugin plugin;
    private final Map<UUID, PendingRequest> incomingByTarget = new ConcurrentHashMap<>();
    private final Map<UUID, PendingRequest> outgoingBySender = new ConcurrentHashMap<>();

    public TpaTracker(CelestiaAnarchyUIPlugin plugin) {
        this.plugin = plugin;
    }

    public PendingRequest recordRequest(Player sender, Player target, RequestType type) {
        long now = System.currentTimeMillis();
        // Clear any previous outgoing request from the same sender
        PendingRequest prevOut = outgoingBySender.remove(sender.getUniqueId());
        if (prevOut != null) {
            PendingRequest prevTargetIn = incomingByTarget.get(prevOut.targetUuid());
            if (prevTargetIn != null && prevTargetIn.senderUuid().equals(sender.getUniqueId())) {
                incomingByTarget.remove(prevOut.targetUuid());
            }
        }
        PendingRequest req = new PendingRequest(
                sender.getUniqueId(), sender.getName(),
                target.getUniqueId(), target.getName(),
                type, now
        );
        incomingByTarget.put(target.getUniqueId(), req);
        outgoingBySender.put(sender.getUniqueId(), req);
        return req;
    }

    public PendingRequest latestIncoming(UUID targetUuid) {
        PendingRequest req = incomingByTarget.get(targetUuid);
        if (req == null) {
            return null;
        }
        if (isExpired(req)) {
            removeExact(req);
            return null;
        }
        return req;
    }

    public PendingRequest latestOutgoing(UUID senderUuid) {
        PendingRequest req = outgoingBySender.get(senderUuid);
        if (req == null) {
            return null;
        }
        if (isExpired(req)) {
            removeExact(req);
            return null;
        }
        return req;
    }

    public void clearIncoming(UUID targetUuid) {
        PendingRequest req = incomingByTarget.remove(targetUuid);
        if (req != null) {
            outgoingBySender.remove(req.senderUuid(), req);
        }
    }

    public void clearOutgoing(UUID senderUuid) {
        PendingRequest req = outgoingBySender.remove(senderUuid);
        if (req != null) {
            incomingByTarget.remove(req.targetUuid(), req);
        }
    }

    public void clearForPlayer(UUID uuid) {
        clearIncoming(uuid);
        clearOutgoing(uuid);
    }

    public void clearAll() {
        incomingByTarget.clear();
        outgoingBySender.clear();
    }

    public int remainingSeconds(PendingRequest req) {
        if (req == null) {
            return 0;
        }
        long expireMs = plugin.anarchyConfig().tpaExpireSeconds() * 1000L;
        long left = expireMs - (System.currentTimeMillis() - req.createdAtMs());
        return left <= 0 ? 0 : (int) Math.ceil(left / 1000.0);
    }

    private boolean isExpired(PendingRequest req) {
        long expireMs = plugin.anarchyConfig().tpaExpireSeconds() * 1000L;
        return System.currentTimeMillis() - req.createdAtMs() > expireMs;
    }

    private void removeExact(PendingRequest req) {
        incomingByTarget.remove(req.targetUuid(), req);
        outgoingBySender.remove(req.senderUuid(), req);
    }

    public void acceptLatest(Player player) {
        PendingRequest req = latestIncoming(player.getUniqueId());
        String senderName = req != null ? req.senderName() : null;
        if (req != null) {
            removeExact(req);
        }
        String cmd = resolveTpaCommand("tpaccept", senderName);
        runRawCommand(player, cmd, Sound.ENTITY_EXPERIENCE_ORB_PICKUP);
    }

    public void acceptSpecific(Player player, PendingRequest req) {
        if (req != null) {
            removeExact(req);
        }
        String senderName = req != null ? req.senderName() : null;
        String cmd = resolveTpaCommand("tpaccept", senderName);
        runRawCommand(player, cmd, Sound.ENTITY_EXPERIENCE_ORB_PICKUP);
    }

    public void denyLatest(Player player) {
        PendingRequest req = latestIncoming(player.getUniqueId());
        String senderName = req != null ? req.senderName() : null;
        if (req != null) {
            removeExact(req);
        }
        String cmd = resolveTpaCommand("tpdeny", senderName);
        runRawCommand(player, cmd, Sound.UI_BUTTON_CLICK);
    }

    public void denySpecific(Player player, PendingRequest req) {
        if (req != null) {
            removeExact(req);
        }
        String senderName = req != null ? req.senderName() : null;
        String cmd = resolveTpaCommand("tpdeny", senderName);
        runRawCommand(player, cmd, Sound.UI_BUTTON_CLICK);
    }

    public void cancelOutgoing(Player player) {
        clearOutgoing(player.getUniqueId());
        String cmd = resolveTpaCommand("tpacancel", null);
        runRawCommand(player, cmd, Sound.UI_BUTTON_CLICK);
    }

    public void sendTpa(Player sender, String targetName, boolean here) {
        if (sender == null || !sender.isOnline() || targetName == null || targetName.isBlank()) {
            return;
        }
        String cmd = resolveTpaCommand(here ? "tpahere" : "tpa", targetName);
        if (cmd == null || cmd.isBlank()) {
            sender.sendMessage(MM.deserialize(plugin.anarchyConfig().prefix() + "<red>Command TPA belum dikonfigurasi."));
            return;
        }
        RequestType type = here ? RequestType.TPAHERE : RequestType.TPA;
        sender.playSound(sender.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 0.45f, 1.15f);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!sender.isOnline()) {
                return;
            }
            boolean handled = sender.performCommand(cmd);
            // Player#performCommand() does NOT fire PlayerCommandPreprocessEvent, so GUI-initiated
            // /tpa and /tpahere must be recorded & trigger the Bedrock popup explicitly here.
            if (handled) {
                Player target = findOnlinePlayer(targetName);
                if (target != null && !target.getUniqueId().equals(sender.getUniqueId())) {
                    trackAndNotify(sender, target, type);
                }
            }
        });
    }

    /**
     * Records a pending TPA/TPAHERE request and schedules the Bedrock auto-popup (if target is Bedrock).
     * Shared by both chat commands (TpaCommandListener) and GUI buttons (sendTpa).
     */
    public PendingRequest trackAndNotify(Player sender, Player target, RequestType type) {
        PendingRequest req = recordRequest(sender, target, type);
        AnarchyConfig cfg = plugin.anarchyConfig();
        boolean isBedrock = plugin.bedrock().isAvailable() && plugin.bedrock().isBedrockPlayer(target);
        plugin.getLogger().info("[TPA] Tracked " + type + " " + sender.getName() + " -> " + target.getName()
                + " (targetBedrock=" + isBedrock + ", autoPopup=" + cfg.tpaBedrockAutoPopup() + ")");
        if (!cfg.tpaBedrockAutoPopup() || !isBedrock) {
            return req;
        }
        long delayTicks = Math.max(1L, cfg.tpaPopupDelayTicks());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!target.isOnline() || !sender.isOnline()) {
                return;
            }
            PendingRequest current = latestIncoming(target.getUniqueId());
            if (current == null || current.createdAtMs() != req.createdAtMs()
                    || !current.senderUuid().equals(req.senderUuid())) {
                return;
            }
            plugin.uiService().openTpaPopup(target, current);
        }, delayTicks);
        return req;
    }

    public static Player findOnlinePlayer(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String trimmed = name.trim();
        Player exact = Bukkit.getPlayerExact(trimmed);
        if (exact != null) {
            return exact;
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            String pn = p.getName();
            if (pn.equalsIgnoreCase(trimmed)
                    || (!trimmed.startsWith(".") && pn.equalsIgnoreCase("." + trimmed))) {
                return p;
            }
        }
        return Bukkit.getPlayer(trimmed);
    }

    public void runToggle(Player player, String key) {
        String cmd = resolveTpaCommand(key, null);
        runRawCommand(player, cmd, Sound.UI_BUTTON_CLICK);
    }

    /**
     * Resolves the configured TPA command template, strips {player} if absent, and automatically
     * falls back between tpadeny/tpdeny (DrChurros DonutCore vs Atomatrix DonutCore/Essentials).
     */
    public String resolveTpaCommand(String key, String targetPlayer) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        String template = cfg.tpaCommand(key);
        if ("tpdeny".equalsIgnoreCase(key)) {
            String primaryLabel = firstWord(template);
            if (!isCommandRegistered(primaryLabel)) {
                String altTemplate = cfg.tpaCommand("tpdeny-alt");
                String altLabel = firstWord(altTemplate);
                if (isCommandRegistered(altLabel)) {
                    template = altTemplate;
                }
            }
        }
        if ("tpaccept".equalsIgnoreCase(key)) {
            String primaryLabel = firstWord(template);
            if (!isCommandRegistered(primaryLabel)) {
                String plainTemplate = cfg.tpaCommand("tpaccept-plain");
                if (isCommandRegistered(firstWord(plainTemplate))) {
                    template = plainTemplate;
                }
            }
        }
        String resolved;
        if (targetPlayer != null && !targetPlayer.isBlank()) {
            resolved = template.replace("{player}", targetPlayer.trim());
        } else {
            resolved = template.replace("{player}", "").trim().replaceAll("\\s{2,}", " ");
        }
        return resolved.startsWith("/") ? resolved.substring(1) : resolved;
    }

    private void runRawCommand(Player player, String cmd, Sound sound) {
        if (player == null || !player.isOnline()) {
            return;
        }
        if (cmd == null || cmd.isBlank()) {
            player.sendMessage(MM.deserialize(plugin.anarchyConfig().prefix() + "<red>Command TPA belum dikonfigurasi."));
            return;
        }
        player.playSound(player.getLocation(), sound, 0.45f, 1.15f);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                player.performCommand(cmd);
            }
        });
    }

    public boolean isCommandRegistered(String label) {
        if (label == null || label.isBlank()) {
            return false;
        }
        CommandMap map = Bukkit.getCommandMap();
        return map.getCommand(label.toLowerCase(Locale.ROOT)) != null;
    }

    public void logCommandOwners() {
        CommandMap map = Bukkit.getCommandMap();
        String[] probe = {"tpa", "tpahere", "tpaccept", "tpadeny", "tpdeny", "tpacancel", "tpatoggle", "tpaheretoggle", "tpaauto"};
        StringBuilder sb = new StringBuilder("[TPA] Command owners:");
        for (String name : probe) {
            Command cmd = map.getCommand(name);
            String owner;
            if (cmd == null) {
                owner = "TIDAK_ADA";
            } else if (cmd instanceof PluginIdentifiableCommand pic) {
                owner = pic.getPlugin().getName();
            } else {
                owner = cmd.getClass().getSimpleName();
            }
            sb.append(' ').append(name).append('=').append(owner);
        }
        plugin.getLogger().info(sb.toString());
    }

    private static String firstWord(String s) {
        if (s == null) {
            return "";
        }
        String trimmed = s.trim();
        if (trimmed.startsWith("/")) {
            trimmed = trimmed.substring(1);
        }
        int sp = trimmed.indexOf(' ');
        return (sp >= 0 ? trimmed.substring(0, sp) : trimmed).toLowerCase(Locale.ROOT);
    }
}
