package net.celestianation.antifreecam.command;

import net.celestianation.antifreecam.CelestiaAntiFreecamPlugin;
import net.celestianation.antifreecam.config.MaskConfig;
import net.celestianation.antifreecam.player.PlayerMaskState;
import net.celestianation.antifreecam.util.BedrockHelper;
import net.celestianation.antifreecam.util.Metrics;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class CelestiaAntiFreecamCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = List.of(
            "reload", "bypass", "mask", "status", "stats", "resync", "unhideall"
    );

    private final CelestiaAntiFreecamPlugin plugin;

    public CelestiaAntiFreecamCommand(CelestiaAntiFreecamPlugin plugin) {
        this.plugin = plugin;
    }

    private Component prefix() {
        return Component.text("[", NamedTextColor.DARK_GRAY)
                .append(Component.text("Celestia", NamedTextColor.AQUA))
                .append(Component.text("AntiFreecam", NamedTextColor.WHITE))
                .append(Component.text("] ", NamedTextColor.DARK_GRAY));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(usage(label));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                if (!hasAdminOr(sender, "celestiaantifreecam.reload")) {
                    sender.sendMessage(noPerm());
                    return true;
                }
                plugin.configManager().reload();
                plugin.invalidateMaskerCache();
                MaskConfig cfg = plugin.configManager().get();
                int restored = 0;
                if (!cfg.enabled || !cfg.maskingEnabled || !cfg.maskPlayers) {
                    restored = plugin.entityMaskManager().unhideAllPlayers();
                } else {
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        if (plugin.playerStateManager().refreshExempt(p) && plugin.playerStateManager().isExempt(p)) {
                            plugin.entityMaskManager().unhideAllForViewer(p);
                            plugin.resyncService().queueAround(p, 8);
                        }
                    }
                }
                sender.sendMessage(prefix().append(Component.text(
                        "Config reloaded (v" + plugin.getPluginMeta().getVersion() + ")"
                                + (restored > 0 ? ", " + restored + " visibilitas player dipulihkan." : "."),
                        NamedTextColor.GREEN)));
            }
            case "bypass", "mask" -> {
                boolean isBypass = sub.equals("bypass");
                if (!hasAdminOr(sender, "celestiaantifreecam.bypass.manage")) {
                    sender.sendMessage(noPerm());
                    return true;
                }
                Player target = resolveTarget(sender, args);
                if (target == null) {
                    sender.sendMessage(prefix().append(Component.text(
                            "Usage: /" + label + " " + sub + " [player]", NamedTextColor.RED)));
                    return true;
                }
                PlayerMaskState state = plugin.playerStateManager().state(target);
                boolean now;
                if (isBypass) {
                    now = !state.isManualBypass();
                    state.setManualBypass(now);
                    if (now) state.setForceMask(false);
                } else {
                    now = !state.isForceMask();
                    state.setForceMask(now);
                    if (now) state.setManualBypass(false);
                }
                plugin.playerStateManager().refreshExempt(target);
                plugin.overrideStore().save(target.getUniqueId(), state);
                state.clearAllUnmasked();
                if (plugin.playerStateManager().isExempt(target)) {
                    plugin.entityMaskManager().unhideAllForViewer(target);
                    plugin.resyncService().queueAround(target, 8);
                } else {
                    plugin.playerStateManager().recomputeZone(target, true);
                    plugin.resyncService().queueAround(target, 8);
                }
                String reason = plugin.playerStateManager().exemptReason(target);
                sender.sendMessage(prefix().append(Component.text(
                        (isBypass ? "Manual bypass " : "Force-mask ") + target.getName() + ": " + (now ? "ON" : "OFF"),
                        NamedTextColor.YELLOW)));
                sender.sendMessage(prefix().append(Component.text(
                        reason == null ? "Status akhir: DI-MASK (blok fake aktif)"
                                : "Status akhir: TIDAK di-mask (" + reason + ")",
                        reason == null ? NamedTextColor.GREEN : NamedTextColor.RED)));
            }
            case "status" -> {
                if (!sender.hasPermission("celestiaantifreecam.admin")) {
                    sender.sendMessage(noPerm());
                    return true;
                }
                Player target = resolveTarget(sender, args);
                if (target == null) {
                    sender.sendMessage(prefix().append(Component.text(
                            "Usage: /" + label + " status [player] (player harus online)", NamedTextColor.RED)));
                    return true;
                }
                PlayerMaskState state = plugin.playerStateManager().state(target);
                plugin.playerStateManager().refreshExempt(target);
                boolean exempt = plugin.playerStateManager().isExempt(target);
                boolean bedrock = BedrockHelper.isBedrock(target);
                MaskConfig c = plugin.configManager().get();

                sender.sendMessage(prefix().append(Component.text(
                        "Status " + target.getName() + " [" + (bedrock ? "Bedrock" : "Java") + "]",
                        NamedTextColor.AQUA)));
                sender.sendMessage(Component.text(" • World: " + target.getWorld().getName()
                        + " | Y=" + target.getLocation().getBlockY()
                        + " | Zone: " + state.getZone(), NamedTextColor.GRAY));
                sender.sendMessage(Component.text(" • Batas underground Y <= " + c.enterUndergroundY()
                        + " | Mask bawah Y < " + c.hideBelowY, NamedTextColor.GRAY));
                String why = plugin.playerStateManager().exemptReason(target);
                sender.sendMessage(Component.text(" • Exempt: " + exempt + (why != null ? " (" + why + ")" : ""),
                        exempt ? NamedTextColor.YELLOW : NamedTextColor.GREEN));
                sender.sendMessage(Component.text(" • Hidden players (dari viewer ini): "
                        + plugin.entityMaskManager().hiddenCountForViewer(target.getUniqueId()), NamedTextColor.GRAY));
                sender.sendMessage(Component.text(" • Unmasked chunks: " + state.getUnmaskedChunks().size()
                        + " (radius " + c.radiusHorizontalChunks + " chunk)", NamedTextColor.GRAY));
                sender.sendMessage(Component.text(" • Override: forceMask=" + state.isForceMask()
                        + ", manualBypass=" + state.isManualBypass(), NamedTextColor.GRAY));
                sender.sendMessage(Component.text(" • Mask atas: "
                        + (c.upperEnabled ? "ON (" + c.upperMode + ") >= Y " + c.upperStartY() : "OFF")
                        + " | chunk upper: " + state.getUpperMasked().size(), NamedTextColor.GRAY));
            }
            case "stats" -> {
                if (!sender.hasPermission("celestiaantifreecam.admin")) {
                    sender.sendMessage(noPerm());
                    return true;
                }
                int online = 0, bedrock = 0, underground = 0, exempt = 0;
                for (Player p : Bukkit.getOnlinePlayers()) {
                    online++;
                    if (BedrockHelper.isBedrock(p)) bedrock++;
                    if (plugin.playerStateManager().isExempt(p)) {
                        exempt++;
                    } else if (plugin.playerStateManager().state(p).getZone() == PlayerMaskState.Zone.UNDERGROUND) {
                        underground++;
                    }
                }
                MaskConfig c = plugin.configManager().get();
                Metrics m = plugin.metrics();
                sender.sendMessage(prefix().append(Component.text(
                        "Statistik CelestiaAntiFreecam v" + plugin.getPluginMeta().getVersion(),
                        NamedTextColor.AQUA)));
                sender.sendMessage(Component.text(" • Mode: enabled=" + c.enabled
                        + " masking=" + c.maskingEnabled
                        + " entities=" + c.maskEntities
                        + " players=" + c.maskPlayers
                        + " bedrockSafe=" + c.bedrockSafeMode, NamedTextColor.GRAY));
                sender.sendMessage(Component.text(" • Players: " + online
                        + " (Java=" + (online - bedrock) + ", Bedrock=" + bedrock
                        + ", Underground=" + underground + ", Exempt=" + exempt + ")", NamedTextColor.GRAY));
                sender.sendMessage(Component.text(" • Active hidden player pairs: "
                        + plugin.entityMaskManager().hiddenPairCount()
                        + " (total hide=" + m.playersHiddenEvents.get()
                        + ", show=" + m.playersShownEvents.get() + ")", NamedTextColor.GRAY));
                sender.sendMessage(Component.text(" • Packets: chunk=" + m.chunkPacketsSeen.get()
                        + " (masked=" + m.chunkPacketsMasked.get() + ")"
                        + ", blockGuarded=" + m.blockPacketsGuarded.get()
                        + ", lightMasked=" + m.lightPacketsMasked.get()
                        + ", failClosed=" + m.failClosedDrops.get(), NamedTextColor.GRAY));
                sender.sendMessage(Component.text(" • Disabled worlds: " + c.disabledWorlds, NamedTextColor.GRAY));
            }
            case "resync" -> {
                if (!sender.hasPermission("celestiaantifreecam.admin")) {
                    sender.sendMessage(noPerm());
                    return true;
                }
                Player target = resolveTarget(sender, args);
                if (target == null) {
                    sender.sendMessage(prefix().append(Component.text(
                            "Usage: /" + label + " resync [player]", NamedTextColor.RED)));
                    return true;
                }
                plugin.entityMaskManager().unhideAllForViewer(target);
                PlayerMaskState st = plugin.playerStateManager().state(target);
                st.clearAllUnmasked();
                plugin.playerStateManager().refreshExempt(target);
                plugin.playerStateManager().recomputeZone(target, true);
                plugin.resyncService().queueAround(target, Math.max(2, Math.min(target.getViewDistance(), 10)));
                sender.sendMessage(prefix().append(Component.text(
                        "Resync chunk & visibilitas entity dijalankan untuk " + target.getName() + ".",
                        NamedTextColor.GREEN)));
            }
            case "unhideall" -> {
                if (!sender.hasPermission("celestiaantifreecam.admin")) {
                    sender.sendMessage(noPerm());
                    return true;
                }
                int count = plugin.entityMaskManager().unhideAllPlayers();
                sender.sendMessage(prefix().append(Component.text(
                        "Semua player yang disembunyikan CelestiaAntiFreecam dipulihkan (" + count + " pasangan).",
                        NamedTextColor.GREEN)));
            }
            default -> sender.sendMessage(usage(label));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("celestiaantifreecam.admin")
                && !sender.hasPermission("celestiaantifreecam.reload")
                && !sender.hasPermission("celestiaantifreecam.bypass.manage")) {
            return List.of();
        }
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (String s : SUBCOMMANDS) {
                if (s.startsWith(prefix)) out.add(s);
            }
            return out;
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("bypass") || sub.equals("mask") || sub.equals("status") || sub.equals("resync")) {
                String prefix = args[1].toLowerCase(Locale.ROOT);
                List<String> out = new ArrayList<>();
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(p.getName());
                }
                return out;
            }
        }
        return List.of();
    }

    private boolean hasAdminOr(CommandSender sender, String perm) {
        return sender.hasPermission("celestiaantifreecam.admin") || sender.hasPermission(perm);
    }

    private Player resolveTarget(CommandSender sender, String[] args) {
        if (args.length >= 2) return Bukkit.getPlayerExact(args[1]);
        return sender instanceof Player p ? p : null;
    }

    private Component usage(String label) {
        return prefix().append(Component.text(
                "Usage: /" + label + " <reload|bypass|mask|status|stats|resync|unhideall> [player]",
                NamedTextColor.RED));
    }

    private Component noPerm() {
        return prefix().append(Component.text("Kamu tidak punya izin untuk perintah ini.", NamedTextColor.RED));
    }
}
