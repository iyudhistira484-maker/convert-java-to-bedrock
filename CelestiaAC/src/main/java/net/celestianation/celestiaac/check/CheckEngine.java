package net.celestianation.celestiaac.check;

import net.celestianation.celestiaac.config.ACConfig;
import net.celestianation.celestiaac.data.FlagEntry;
import net.celestianation.celestiaac.data.PlayerState;
import net.celestianation.celestiaac.data.PlayerStateManager;
import net.celestianation.celestiaac.discord.DiscordWebhookService;
import net.celestianation.celestiaac.punish.PunishmentManager;
import net.celestianation.celestiaac.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.Locale;

/**
 * Central flagging, buffering, setback, alert broadcasting, Discord dispatch, and punishment trigger.
 */
public final class CheckEngine {
    private final ACConfig config;
    private final PlayerStateManager states;
    private final DiscordWebhookService webhook;
    private final PunishmentManager punishments;

    public CheckEngine(ACConfig config, PlayerStateManager states, DiscordWebhookService webhook, PunishmentManager punishments) {
        this.config = config;
        this.states = states;
        this.webhook = webhook;
        this.punishments = punishments;
    }

    /**
     * Records a violation suspicion. Returns true if the check should cancel the triggering action.
     */
    public boolean flag(Player player, PlayerState state, CheckType check, double bufferInc, double vlInc, String detail) {
        ACConfig.CheckSettings cs = config.check(check);
        if (cs == null || !cs.enabled()) {
            return false;
        }
        double buf = state.addBuffer(check, bufferInc);
        if (buf < cs.bufferThreshold()) {
            return false;
        }
        state.setBuffer(check, cs.bufferThreshold() * 0.35);

        double newVl = state.addVl(check, vlInc);
        double tps = states.currentTps();
        boolean bedrockCombatAlertOnly = state.isBedrock() && config.bedrockAlertOnlyCombat()
                && (check == CheckType.KILLAURA_ROTATION || check == CheckType.VELOCITY);
        boolean alertOnly = cs.alertOnly() || bedrockCombatAlertOnly;

        String action = alertOnly ? "Alert" : (cs.setback() ? "Setback" : (cs.cancel() ? "Cancel" : "Alert"));
        Location loc = player.getLocation();
        String locText = (loc.getWorld() != null ? loc.getWorld().getName() : "?")
                + " " + loc.getBlockX() + "," + loc.getBlockY() + "," + loc.getBlockZ();

        state.recordFlag(new FlagEntry(System.currentTimeMillis(), check, newVl, detail, action, player.getPing(), locText));

        broadcastAlert(player, state, check, newVl, cs.maxVl(), detail, tps, action);
        webhook.sendAlert(player, state, check, newVl, cs.maxVl(), action, detail, tps);

        if (!alertOnly && cs.setback()) {
            setback(player, state);
        }

        if (!alertOnly && newVl >= cs.maxVl()) {
            punishments.escalate(player, state, check);
        }

        return !alertOnly && cs.cancel();
    }

    public void rewardPass(PlayerState state, CheckType check, double amount) {
        state.decayBuffer(check, amount);
    }

    public void setback(Player player, PlayerState state) {
        Location safe = state.lastSafeLocation();
        if (safe == null || safe.getWorld() == null || !safe.getWorld().equals(player.getWorld())) {
            return;
        }
        // Keep current yaw/pitch so rubberbanding doesn't violently snap camera.
        Location target = safe.clone();
        target.setYaw(player.getLocation().getYaw());
        target.setPitch(player.getLocation().getPitch());
        player.teleport(target);
    }

    private void broadcastAlert(
            Player suspect,
            PlayerState state,
            CheckType check,
            double vl,
            int maxVl,
            String detail,
            double tps,
            String action
    ) {
        long now = System.currentTimeMillis();
        if (now - state.lastAlertMs(check) < config.alertCooldownMs()) {
            return;
        }
        state.markAlertSent(check, now);

        String platBadge = state.isBedrock() ? "<#2ECC71>[BE]" : "<#5DADE2>[JE]";
        String vlFmt = String.format(Locale.ROOT, "%.1f", vl);
        String msg = config.prefix()
                + platBadge + " <#F3EFE8><bold>" + TextUtil.escape(suspect.getName()) + "</bold> "
                + "<#635C52>gagal " + check.category().colorTag() + TextUtil.escape(check.displayName())
                + " <#635C52>(<#E74C3C>" + vlFmt + "<#635C52>/" + maxVl + ") "
                + "<#9A9184>" + suspect.getPing() + "ms";

        Component alertComp = TextUtil.mm(msg)
                .hoverEvent(HoverEvent.showText(TextUtil.mm(
                        "<#DDA654><bold>" + TextUtil.escape(check.displayName()) + "</bold>\n"
                                + "<#9A9184>Detail: <#F3EFE8>" + TextUtil.escape(detail) + "\n"
                                + "<#9A9184>Aksi: <#F3EFE8>" + TextUtil.escape(action) + "\n"
                                + "<#9A9184>Client: <#F3EFE8>" + TextUtil.escape(state.deviceLabel()) + "\n"
                                + "<#9A9184>TPS: <#F3EFE8>" + String.format(Locale.ROOT, "%.1f", tps) + "\n\n"
                                + "<#82B088>Klik untuk buka /ac inspect " + TextUtil.escape(suspect.getName())
                )))
                .clickEvent(ClickEvent.runCommand("/ac inspect " + suspect.getName()));

        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (!staff.hasPermission("celestiaac.alerts")) {
                continue;
            }
            PlayerState ss = states.getOrCreate(staff);
            if (!ss.alertsEnabled()) {
                continue;
            }
            staff.sendMessage(alertComp);
            if (config.alertsSound()) {
                staff.playSound(staff.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.35f, 1.35f);
            }
        }
        Bukkit.getConsoleSender().sendMessage(alertComp);
    }
}
