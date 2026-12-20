package net.celestianation.celestiaac.check;

import net.celestianation.celestiaac.config.ACConfig;
import net.celestianation.celestiaac.data.PlayerState;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;

/**
 * Smart exemption checks tailored to Celestia Nation's Earth (AuraSkills, ExcellentEnchants,
 * BetterRTP, Essentials, UltraCosmetics, GriefPrevention) & Anarchy (DonutCore, ZelDuels, Crystal/Mace/Elytra)
 * plugins, plus Floodgate Bedrock cross-platform tolerances.
 */
public final class CompatExemptions {
    private final ACConfig config;

    public CompatExemptions(ACConfig config) {
        this.config = config;
    }

    public boolean isGloballyExempt(Player player, PlayerState state) {
        if (player == null || !player.isOnline()) {
            return true;
        }
        GameMode gm = player.getGameMode();
        if (gm == GameMode.CREATIVE || gm == GameMode.SPECTATOR) {
            return true;
        }
        if (player.hasPermission("celestiaac.bypass")) {
            return true;
        }
        if (player.isDead() || player.isSleeping() || player.isInsideVehicle()) {
            return false; // Individual checks handle vehicle/sleep specifically (e.g. BoatFly)
        }
        double[] tps = Bukkit.getTPS();
        if (tps.length > 0 && tps[0] < config.minTps()) {
            return true;
        }
        int maxPing = state.isBedrock() ? config.maxPingBedrock() : config.maxPingJava();
        return player.getPing() > maxPing;
    }

    public boolean isMovementExempt(Player player, PlayerState state) {
        if (isGloballyExempt(player, state)) {
            return true;
        }
        if (player.getAllowFlight() || player.isFlying() || player.isInsideVehicle() || player.isSleeping()) {
            return true;
        }
        long now = System.currentTimeMillis();
        // Grace period after BetterRTP / Essentials / ZelDuels / pearl teleports
        if (now - state.lastTeleportMs() < 2800L) {
            return true;
        }
        // Grace period after knockback, explosions, Crystal/Anchor PvP, Wind Charge, or Mace launch
        if (now - state.lastVelocityMs() < 1600L || now - state.lastWindChargeMs() < 2200L) {
            return true;
        }
        return now - state.lastRiptideMs() < 2200L;
    }

    public double attrValue(Player player, Attribute attr, double fallback) {
        if (player == null || attr == null) {
            return fallback;
        }
        try {
            AttributeInstance inst = player.getAttribute(attr);
            return inst != null ? inst.getValue() : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    public double pingReachBonus(Player player, PlayerState state) {
        double pingBonus = Math.min(0.85, Math.max(0, player.getPing()) * 0.0022);
        double bedrockBonus = state.isBedrock() ? config.bedrockReachBonus() : 0.0;
        return pingBonus + bedrockBonus;
    }

    public double effectiveEntityReach(Player player, PlayerState state) {
        double base = attrValue(player, Attribute.ENTITY_INTERACTION_RANGE, 3.0);
        return base + 0.45 + pingReachBonus(player, state);
    }

    public double effectiveBlockReach(Player player, PlayerState state) {
        double base = attrValue(player, Attribute.BLOCK_INTERACTION_RANGE, 4.5);
        return base + config.freecamReachBonus() + (state.isBedrock() ? 0.85 : 0.0);
    }
}
