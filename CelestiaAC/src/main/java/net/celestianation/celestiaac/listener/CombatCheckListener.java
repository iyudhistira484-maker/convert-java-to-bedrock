package net.celestianation.celestiaac.listener;

import net.celestianation.celestiaac.check.CheckEngine;
import net.celestianation.celestiaac.check.CheckType;
import net.celestianation.celestiaac.check.CompatExemptions;
import net.celestianation.celestiaac.config.ACConfig;
import net.celestianation.celestiaac.data.PlayerState;
import net.celestianation.celestiaac.data.PlayerStateManager;
import net.celestianation.celestiaac.util.VoxelRaycaster;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.Locale;

/**
 * Combat checks using true AABB hitbox ray/distance math (no naive center-to-center bugs!),
 * ping lag compensation, and Bedrock touch/controller tolerances:
 * KILLAURA_ANGLE, KILLAURA_MULTI, KILLAURA_ROTATION, REACH, AUTOCLICKER, CRITICALS,
 * plus Freecam/wall-hit blocking through solid opaque blocks.
 */
public final class CombatCheckListener implements Listener {
    private final ACConfig config;
    private final PlayerStateManager states;
    private final CheckEngine engine;
    private final CompatExemptions exemptions;

    public CombatCheckListener(ACConfig config, PlayerStateManager states, CheckEngine engine, CompatExemptions exemptions) {
        this.config = config;
        this.states = states;
        this.engine = engine;
        this.exemptions = exemptions;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmSwing(PlayerAnimationEvent event) {
        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) return;
        Player player = event.getPlayer();
        PlayerState state = states.getOrCreate(player);
        if (exemptions.isGloballyExempt(player, state)) return;

        long now = System.currentTimeMillis();
        List<Long> clicks = state.pushClickAndSnapshot(now);
        // Count clicks inside last 1000ms
        int cps = 0;
        for (long ts : clicks) {
            if (now - ts <= 1000L) cps++;
        }
        int maxCps = state.isBedrock()
                ? config.integer("checks.autoclicker.max-cps-bedrock", 22)
                : config.integer("checks.autoclicker.max-cps-java", 20);
        if (cps > maxCps) {
            engine.flag(player, state, CheckType.AUTOCLICKER, 1.2, 1.0, "CPS=" + cps + " > " + maxCps);
        } else if (clicks.size() >= 14) {
            // Standard-deviation check on click intervals to catch flat macro/auto-clickers
            double sum = 0.0;
            int n = clicks.size() - 1;
            double[] diffs = new double[n];
            for (int i = 0; i < n; i++) {
                diffs[i] = clicks.get(i + 1) - clicks.get(i);
                sum += diffs[i];
            }
            double mean = sum / n;
            if (mean < 95.0 && cps >= 12) {
                double var = 0.0;
                for (double d : diffs) var += (d - mean) * (d - mean);
                double std = Math.sqrt(var / n);
                if (std < 3.2) {
                    engine.flag(player, state, CheckType.AUTOCLICKER, 1.0, 0.9,
                            String.format(Locale.ROOT, "FlatMacro cps=%d std=%.1fms", cps, std));
                } else {
                    engine.rewardPass(state, CheckType.AUTOCLICKER, 0.06);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        Entity victim = event.getEntity();
        if (!(victim instanceof LivingEntity)) return;

        PlayerState state = states.getOrCreate(attacker);
        state.markCombat();
        if (victim instanceof Player vp) {
            states.getOrCreate(vp).markCombat();
        }
        if (exemptions.isGloballyExempt(attacker, state)) return;

        int curTick = Bukkit.getCurrentTick();
        // 1. KILLAURA_MULTI: hitting >1 distinct living entity in the exact same tick
        if (state.lastAttackTick() == curTick
                && state.lastAttackTarget() != null
                && !state.lastAttackTarget().equals(victim.getUniqueId())) {
            boolean cancel = engine.flag(attacker, state, CheckType.KILLAURA_MULTI, 1.5, 2.0,
                    "MultiHit same tick=" + curTick);
            if (cancel) {
                event.setCancelled(true);
                return;
            }
        }
        state.recordAttack(curTick, victim.getUniqueId());

        // 2. REACH (true eye-to-nearest-AABB-point distance)
        Location eye = attacker.getEyeLocation();
        BoundingBox box = victim.getBoundingBox().expand(0.15);
        double dist = distanceToBox(eye, box);
        double maxReach = exemptions.effectiveEntityReach(attacker, state);
        if (dist > maxReach) {
            boolean cancel = engine.flag(attacker, state, CheckType.REACH, 1.5, 1.5,
                    String.format(Locale.ROOT, "Reach=%.2f > %.2f (ping=%dms)", dist, maxReach, attacker.getPing()));
            if (cancel) {
                event.setCancelled(true);
                return;
            }
        } else {
            engine.rewardPass(state, CheckType.REACH, 0.12);
        }

        // 3. FREECAM / Wall-Hit Check (prevent attacking entities through solid opaque walls)
        Location victimCenter = victim.getLocation().add(0, victim.getHeight() * 0.55, 0);
        if (dist > 1.8 && VoxelRaycaster.isOccluded(attacker.getWorld(), eye, victimCenter, false)
                && VoxelRaycaster.isOccluded(attacker.getWorld(), eye, victim.getLocation().add(0, victim.getHeight() * 0.9, 0), false)) {
            boolean cancel = engine.flag(attacker, state, CheckType.FREECAM, 1.5, 1.5,
                    "WallHit " + victim.getType().name() + " d=" + String.format(Locale.ROOT, "%.2f", dist));
            if (cancel) {
                event.setCancelled(true);
                return;
            }
        }

        // 4. KILLAURA_ANGLE (FOV cone check; widened generously for Bedrock touch controls!)
        Vector look = eye.getDirection().normalize();
        Vector toTarget = victimCenter.toVector().subtract(eye.toVector());
        if (toTarget.lengthSquared() > 1.2) {
            double angleDeg = Math.toDegrees(look.angle(toTarget.normalize()));
            double maxAngle = state.isBedrock() ? 102.0 : 78.0;
            if (angleDeg > maxAngle && dist > 1.6) {
                boolean cancel = engine.flag(attacker, state, CheckType.KILLAURA_ANGLE, 1.4, 1.25,
                        String.format(Locale.ROOT, "Angle=%.1f° > %.0f°", angleDeg, maxAngle));
                if (cancel) {
                    event.setCancelled(true);
                    return;
                }
            } else {
                engine.rewardPass(state, CheckType.KILLAURA_ANGLE, 0.1);
            }
        }

        // 5. KILLAURA_ROTATION (inhuman snap + flat pitch delta; relaxed on Bedrock)
        if (!state.isBedrock() || !config.bedrockRelaxRotationChecks()) {
            float dYaw = state.lastDeltaYaw();
            float dPitch = state.lastDeltaPitch();
            if (dYaw > 38.0f && dPitch < 0.05f && dist > 2.0) {
                int streak = state.rotationSuspicionStreak() + 1;
                state.setRotationSuspicionStreak(streak);
                if (streak >= 4) {
                    engine.flag(attacker, state, CheckType.KILLAURA_ROTATION, 1.2, 1.0,
                            String.format(Locale.ROOT, "SnapYaw=%.1f dPitch=%.3f streak=%d", dYaw, dPitch, streak));
                    state.setRotationSuspicionStreak(0);
                }
            } else {
                state.setRotationSuspicionStreak(Math.max(0, state.rotationSuspicionStreak() - 1));
                engine.rewardPass(state, CheckType.KILLAURA_ROTATION, 0.08);
            }
        }

        // 6. CRITICALS (spoofed mini-hop crits on ground)
        if (attacker.getFallDistance() > 0.0f && attacker.getFallDistance() < 0.11f
                && state.airTicks() == 0 && !attacker.isInWater() && !attacker.isInsideVehicle()
                && !attacker.hasPotionEffect(org.bukkit.potion.PotionEffectType.BLINDNESS)) {
            boolean cancel = engine.flag(attacker, state, CheckType.CRITICALS, 1.3, 1.0,
                    String.format(Locale.ROOT, "FakeCrit fall=%.3f air=%d", attacker.getFallDistance(), state.airTicks()));
            if (cancel) {
                event.setCancelled(true);
            }
        } else {
            engine.rewardPass(state, CheckType.CRITICALS, 0.08);
        }
    }

    private static double distanceToBox(Location point, BoundingBox box) {
        double cx = clamp(point.getX(), box.getMinX(), box.getMaxX());
        double cy = clamp(point.getY(), box.getMinY(), box.getMaxY());
        double cz = clamp(point.getZ(), box.getMinZ(), box.getMaxZ());
        double dx = point.getX() - cx;
        double dy = point.getY() - cy;
        double dz = point.getZ() - cz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
