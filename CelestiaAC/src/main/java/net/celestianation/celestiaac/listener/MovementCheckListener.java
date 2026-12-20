package net.celestianation.celestiaac.listener;

import net.celestianation.celestiaac.check.CheckEngine;
import net.celestianation.celestiaac.check.CheckType;
import net.celestianation.celestiaac.check.CompatExemptions;
import net.celestianation.celestiaac.config.ACConfig;
import net.celestianation.celestiaac.data.PlayerState;
import net.celestianation.celestiaac.data.PlayerStateManager;
import net.celestianation.celestiaac.util.TextUtil;
import net.celestianation.celestiaac.util.VoxelRaycaster;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Player;
import org.bukkit.entity.WindCharge;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerRiptideEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.Locale;

/**
 * Handles all Movement checks (FLIGHT, SPEED, JESUS, NOFALL, STEP, SPIDER, ELYTRA_FLIGHT, BOAT_FLY, PHASE)
 * with dynamic Attribute/Potion/Plugin grace compatibility (AuraSkills, ExcellentEnchants, BetterRTP,
 * Essentials, Mace/WindCharge, Crystal/Anchor knockback) and Floodgate Bedrock tolerances.
 */
public final class MovementCheckListener implements Listener {
    private final ACConfig config;
    private final PlayerStateManager states;
    private final CheckEngine engine;
    private final CompatExemptions exemptions;

    public MovementCheckListener(ACConfig config, PlayerStateManager states, CheckEngine engine, CompatExemptions exemptions) {
        this.config = config;
        this.states = states;
        this.engine = engine;
        this.exemptions = exemptions;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        PlayerState state = states.getOrCreate(player);
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || from.getWorld() != to.getWorld()) {
            return;
        }

        // Freeze enforcement
        if (state.isFrozen()) {
            if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
                Location locked = from.clone();
                locked.setYaw(to.getYaw());
                locked.setPitch(to.getPitch());
                event.setTo(locked);
                player.sendActionBar(TextUtil.mm("<#E74C3C><bold>KAMU DIBEKUKAN</bold> <#9A9184>oleh staf — tunggu pemeriksaan!"));
            }
            return;
        }

        double dx = to.getX() - from.getX();
        double dy = to.getY() - from.getY();
        double dz = to.getZ() - from.getZ();
        double horiz = Math.hypot(dx, dz);

        // Update rotation deltas for Combat Rotation / KillAura checks
        float yaw = to.getYaw();
        float pitch = to.getPitch();
        float dYaw = Math.abs(wrapAngle(yaw - state.lastYaw()));
        float dPitch = Math.abs(pitch - state.lastPitch());
        state.updateRotation(yaw, pitch, dYaw, dPitch);

        // Track BoatFly separately while inside a boat
        if (player.getVehicle() instanceof Boat boat) {
            checkBoatFly(player, state, boat, dy, horiz);
            state.setLastLocation(to);
            return;
        }
        state.setVehicleAirTicks(0);

        if (exemptions.isMovementExempt(player, state)) {
            state.setAirTicks(0);
            state.setFallDistanceTracked(0.0);
            state.setLastSafeLocation(to);
            state.setLastLocation(to);
            return;
        }

        World world = to.getWorld();
        Block feet = world.getBlockAt(to);
        Block below = world.getBlockAt(to.getBlockX(), floor(to.getY() - 0.15), to.getBlockZ());
        Block belowDeep = world.getBlockAt(to.getBlockX(), floor(to.getY() - 0.65), to.getBlockZ());
        Block head = world.getBlockAt(to.getBlockX(), floor(to.getY() + 1.65), to.getBlockZ());

        boolean inLiquid = isLiquid(feet) || isLiquid(world.getBlockAt(to.getBlockX(), floor(to.getY() + 0.5), to.getBlockZ()));
        boolean onClimbable = isClimbable(feet) || isClimbable(head);
        boolean onIce = isIce(below) || isIce(belowDeep);
        boolean onSlime = below.getType() == Material.SLIME_BLOCK || belowDeep.getType() == Material.SLIME_BLOCK;
        boolean inWeb = feet.getType() == Material.COBWEB || head.getType() == Material.COBWEB;
        boolean groundNear = isSolidSupportNear(world, to);

        if (groundNear) {
            state.setAirTicks(0);
            state.setLastOnGround(true);
            if (!inLiquid && dy <= 0.05 && dy >= -0.3 && isSafeStanding(below)) {
                state.setLastSafeLocation(to);
            }
        } else {
            state.setAirTicks(state.airTicks() + 1);
            state.setLastOnGround(false);
        }

        state.setIceTicks(onIce ? 20 : Math.max(0, state.iceTicks() - 1));
        state.setLiquidTicks(inLiquid ? 14 : Math.max(0, state.liquidTicks() - 1));
        state.setClimbableTicks(onClimbable ? 12 : Math.max(0, state.climbableTicks() - 1));
        state.setSlimeTicks(onSlime ? 28 : Math.max(0, state.slimeTicks() - 1));
        state.setWebTicks(inWeb ? 10 : Math.max(0, state.webTicks() - 1));

        // Track fall distance for NoFall
        if (!groundNear && !inLiquid && !onClimbable && dy < 0.0 && !player.isGliding()) {
            state.setFallDistanceTracked(state.fallDistanceTracked() - dy);
        } else if (inLiquid || onClimbable || onSlime || player.hasPotionEffect(PotionEffectType.SLOW_FALLING)) {
            state.setFallDistanceTracked(0.0);
        }

        // Velocity verification for anti-KB check
        long now = System.currentTimeMillis();
        if (state.pendingVelocityCheckMs() > 0 && now - state.pendingVelocityCheckMs() > 120L && now - state.pendingVelocityCheckMs() < 600L) {
            double expY = state.expectedVelocityY();
            if (expY > 0.25 && dy > 0.04) {
                state.setPendingVelocityCheck(0, 0);
                engine.rewardPass(state, CheckType.VELOCITY, 0.5);
            }
        } else if (state.pendingVelocityCheckMs() > 0 && now - state.pendingVelocityCheckMs() >= 600L) {
            if (!head.getType().isSolid() && !inWeb && !inLiquid) {
                engine.flag(player, state, CheckType.VELOCITY, 1.0, 1.0,
                        String.format(Locale.ROOT, "NoVerticalKB expY=%.2f actualY=%.2f", state.expectedVelocityY(), dy));
            }
            state.setPendingVelocityCheck(0, 0);
        }

        // --- CHECK: ELYTRA_FLIGHT ---
        if (player.isGliding()) {
            state.setElytraTicks(state.elytraTicks() + 1);
            checkElytra(player, state, horiz, dy);
            state.setLastLocation(to);
            return;
        } else if (state.elytraTicks() > 0) {
            state.setElytraTicks(0);
            state.setFlightGraceTicks(14);
        }
        if (state.flightGraceTicks() > 0) {
            state.setFlightGraceTicks(state.flightGraceTicks() - 1);
        }

        // --- CHECK: PHASE (NoClip through solid opaque cube) ---
        if (horiz > 0.08 && VoxelRaycaster.isFullOccluder(feet.getType()) && VoxelRaycaster.isFullOccluder(head.getType())) {
            if (!world.getBlockAt(from).getType().isSolid() && !isDoorOrPistonNear(world, to)) {
                engine.flag(player, state, CheckType.PHASE, 1.5, 2.0, "Inside=" + feet.getType().name());
            }
        }

        // --- CHECK: STEP ---
        double maxStep = exemptions.attrValue(player, Attribute.STEP_HEIGHT, 0.6)
                + (state.isBedrock() ? 0.35 : 0.12)
                + jumpBoostBonus(player)
                + (state.slimeTicks() > 0 ? 0.85 : 0.0);
        if (state.lastOnGround() && dy > maxStep + 0.05 && dy < 2.2
                && !onClimbable && !inLiquid && !hasPistonOrStairs(below, feet)
                && state.flightGraceTicks() == 0) {
            // Note: normal jumping starts at ~0.42/tick so anything > ~0.78 on flat ground without jump boost flags
            if (dy > 0.72 + jumpBoostBonus(player) + (state.isBedrock() ? 0.28 : 0.08)) {
                engine.flag(player, state, CheckType.STEP, 1.5, 1.25,
                        String.format(Locale.ROOT, "dy=%.2f > max=%.2f", dy, maxStep));
            }
        }

        // --- CHECK: FLIGHT & SPIDER ---
        if (!groundNear && state.liquidTicks() == 0 && state.climbableTicks() == 0
                && state.slimeTicks() == 0 && state.flightGraceTicks() == 0
                && !player.hasPotionEffect(PotionEffectType.LEVITATION)
                && !player.hasPotionEffect(PotionEffectType.SLOW_FALLING)) {
            int airLimit = (state.isBedrock() ? 14 + config.bedrockExtraAirTicks() : 12);
            if (state.airTicks() > airLimit && dy >= -0.02) {
                if (isTouchingSolidWall(world, to) && dy > 0.05 && dy < 0.45) {
                    engine.flag(player, state, CheckType.SPIDER, 1.2, 1.0,
                            String.format(Locale.ROOT, "air=%d dy=%.2f (wall)", state.airTicks(), dy));
                } else {
                    engine.flag(player, state, CheckType.FLIGHT, 1.2, 1.5,
                            String.format(Locale.ROOT, "air=%d dy=%.2f", state.airTicks(), dy));
                }
            } else {
                engine.rewardPass(state, CheckType.FLIGHT, 0.05);
            }
        } else {
            engine.rewardPass(state, CheckType.FLIGHT, 0.15);
            engine.rewardPass(state, CheckType.SPIDER, 0.15);
        }

        // --- CHECK: JESUS (WaterWalk / LavaWalk) ---
        if (!inLiquid && isLiquid(below) && !isSolidSupportNear(world, to)
                && !hasFrostWalker(player) && state.airTicks() > 4
                && Math.abs(dy) < 0.035 && horiz > 0.14
                && state.flightGraceTicks() == 0) {
            engine.flag(player, state, CheckType.JESUS, 1.3, 1.2,
                    String.format(Locale.ROOT, "hover=%s h=%.2f", below.getType().name(), horiz));
        } else {
            engine.rewardPass(state, CheckType.JESUS, 0.1);
        }

        // --- CHECK: SPEED ---
        if (horiz > 0.25 && state.webTicks() == 0) {
            double maxHoriz = computeMaxHorizontalSpeed(player, state, onIce, inLiquid, groundNear);
            if (horiz > maxHoriz) {
                engine.flag(player, state, CheckType.SPEED, 1.2, 1.1,
                        String.format(Locale.ROOT, "h=%.2f > max=%.2f", horiz, maxHoriz));
            } else {
                engine.rewardPass(state, CheckType.SPEED, 0.08);
            }
        }

        // --- CHECK: NOFALL (ground claim spoof on steep drop) ---
        if (state.fallDistanceTracked() > 4.2 && player.isOnGround() && !groundNear) {
            engine.flag(player, state, CheckType.NOFALL, 1.5, 1.5,
                    String.format(Locale.ROOT, "SpoofGround fall=%.1f", state.fallDistanceTracked()));
        }

        state.setLastLocation(to);
    }

    private void checkElytra(Player player, PlayerState state, double horiz, double dy) {
        long now = System.currentTimeMillis();
        boolean boosted = now - state.lastFireworkMs() < 3200L;
        if (boosted) {
            return;
        }
        double maxH = config.dbl("checks.elytra_flight.max-horizontal", 2.35)
                * (state.isBedrock() ? 1.15 : 1.0);
        if (horiz > maxH) {
            engine.flag(player, state, CheckType.ELYTRA_FLIGHT, 1.5, 1.2,
                    String.format(Locale.ROOT, "ElytraSpeed h=%.2f > %.2f", horiz, maxH));
        } else if (state.elytraTicks() > 30 && dy > 0.45 && horiz > 0.7) {
            engine.flag(player, state, CheckType.ELYTRA_FLIGHT, 1.2, 1.0,
                    String.format(Locale.ROOT, "ElytraBoostlessAscend dy=%.2f", dy));
        } else {
            engine.rewardPass(state, CheckType.ELYTRA_FLIGHT, 0.1);
        }
    }

    private void checkBoatFly(Player player, PlayerState state, Boat boat, double dy, double horiz) {
        if (exemptions.isGloballyExempt(player, state)) return;
        World w = boat.getWorld();
        Block below = w.getBlockAt(boat.getLocation().clone().add(0, -0.45, 0));
        Block at = w.getBlockAt(boat.getLocation());
        if (isLiquid(below) || isLiquid(at) || isIce(below) || below.getType().isSolid()
                || below.getType() == Material.BUBBLE_COLUMN) {
            state.setVehicleAirTicks(0);
            return;
        }
        int air = state.vehicleAirTicks() + 1;
        state.setVehicleAirTicks(air);
        if (air > (state.isBedrock() ? 18 : 12) && dy >= -0.01) {
            engine.flag(player, state, CheckType.BOAT_FLY, 1.5, 1.5,
                    String.format(Locale.ROOT, "BoatAir=%d dy=%.2f h=%.2f", air, dy, horiz));
        }
    }

    private double computeMaxHorizontalSpeed(Player player, PlayerState state, boolean onIce, boolean inLiquid, boolean groundNear) {
        // Base attribute speed (AuraSkills / custom rank buffs modify MOVEMENT_SPEED dynamically!)
        double attrSpeed = exemptions.attrValue(player, Attribute.MOVEMENT_SPEED, 0.10);
        double scale = Math.max(1.0, attrSpeed / 0.10);
        double base = (groundNear ? 0.36 : 0.41) * scale;

        if (player.isSprinting()) base += 0.12 * scale;
        if (onIce || state.iceTicks() > 0) base += 0.42;
        if (state.slimeTicks() > 0) base += 0.20;
        if (inLiquid || state.liquidTicks() > 0) {
            base += hasDepthStrider(player) ? 0.26 : 0.08;
            if (player.hasPotionEffect(PotionEffectType.DOLPHINS_GRACE)) base += 0.48;
        }
        PotionEffect speedEff = player.getPotionEffect(PotionEffectType.SPEED);
        if (speedEff != null) {
            base *= 1.0 + 0.20 * (speedEff.getAmplifier() + 1);
        }
        if (hasSoulSpeed(player)) {
            base += 0.22;
        }
        if (state.flightGraceTicks() > 0) {
            base += 0.45;
        }
        if (state.isBedrock()) {
            base *= config.bedrockSpeedMultiplier();
        }
        return base + config.dbl("checks.speed.extra-allowance", 0.08);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        PlayerState state = states.getOrCreate(player);
        state.markDamage();
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
            state.setFallDistanceTracked(0.0);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVelocity(PlayerVelocityEvent event) {
        Player player = event.getPlayer();
        PlayerState state = states.getOrCreate(player);
        Vector v = event.getVelocity();
        double h = Math.hypot(v.getX(), v.getZ());
        state.recordVelocity(h, v.getY());
        if (v.getY() > 0.28 && h > 0.15 && !exemptions.isMovementExempt(player, state)) {
            state.setPendingVelocityCheck(System.currentTimeMillis(), v.getY());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        PlayerState state = states.getOrCreate(event.getPlayer());
        state.markTeleport();
        state.setFallDistanceTracked(0.0);
        state.setAirTicks(0);
        state.setLastSafeLocation(event.getTo());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        PlayerState state = states.getOrCreate(event.getPlayer());
        state.markTeleport();
        state.setFallDistanceTracked(0.0);
        state.setAirTicks(0);
        state.setLastSafeLocation(event.getRespawnLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRiptide(PlayerRiptideEvent event) {
        states.getOrCreate(event.getPlayer()).markRiptide();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFirework(PlayerInteractEvent event) {
        ItemStack item = event.getItem();
        if (item != null && item.getType() == Material.FIREWORK_ROCKET && event.getPlayer().isGliding()) {
            states.getOrCreate(event.getPlayer()).markFirework();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWindCharge(ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof WindCharge && event.getEntity().getShooter() instanceof Player p) {
            states.getOrCreate(p).markWindCharge();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        Location loc = event.getLocation();
        if (loc.getWorld() == null) return;
        for (Player p : loc.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(loc) <= 100.0) {
                states.getOrCreate(p).recordVelocity(0.8, 0.6);
            }
        }
    }

    private static double jumpBoostBonus(Player p) {
        PotionEffect eff = p.getPotionEffect(PotionEffectType.JUMP_BOOST);
        return eff != null ? (eff.getAmplifier() + 1) * 0.22 : 0.0;
    }

    private static boolean hasFrostWalker(Player p) {
        ItemStack boots = p.getInventory().getBoots();
        return boots != null && boots.getEnchantmentLevel(Enchantment.FROST_WALKER) > 0;
    }

    private static boolean hasDepthStrider(Player p) {
        ItemStack boots = p.getInventory().getBoots();
        return boots != null && boots.getEnchantmentLevel(Enchantment.DEPTH_STRIDER) > 0;
    }

    private static boolean hasSoulSpeed(Player p) {
        ItemStack boots = p.getInventory().getBoots();
        return boots != null && boots.getEnchantmentLevel(Enchantment.SOUL_SPEED) > 0;
    }

    private static boolean isLiquid(Block b) {
        Material m = b.getType();
        return m == Material.WATER || m == Material.LAVA || m == Material.BUBBLE_COLUMN;
    }

    private static boolean isIce(Block b) {
        Material m = b.getType();
        return m == Material.ICE || m == Material.PACKED_ICE || m == Material.BLUE_ICE || m == Material.FROSTED_ICE;
    }

    private static boolean isClimbable(Block b) {
        Material m = b.getType();
        return m == Material.LADDER || m == Material.VINE || m == Material.TWISTING_VINES
                || m == Material.WEEPING_VINES || m == Material.TWISTING_VINES_PLANT
                || m == Material.WEEPING_VINES_PLANT || m == Material.CAVE_VINES
                || m == Material.CAVE_VINES_PLANT || m == Material.SCAFFOLDING;
    }

    private static boolean isSafeStanding(Block below) {
        Material m = below.getType();
        return m.isSolid() && m != Material.MAGMA_BLOCK && m != Material.CAMPFIRE && m != Material.SOUL_CAMPFIRE;
    }

    private static boolean isSolidSupportNear(World w, Location loc) {
        double y = loc.getY() - 0.12;
        for (double ox = -0.32; ox <= 0.32; ox += 0.32) {
            for (double oz = -0.32; oz <= 0.32; oz += 0.32) {
                Block b = w.getBlockAt(floor(loc.getX() + ox), floor(y), floor(loc.getZ() + oz));
                Material m = b.getType();
                if (!m.isAir() && !isLiquid(b) && m.isSolid()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isTouchingSolidWall(World w, Location loc) {
        int y1 = floor(loc.getY() + 0.1);
        int y2 = floor(loc.getY() + 1.1);
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            Block b1 = w.getBlockAt(floor(loc.getX() + d[0] * 0.45), y1, floor(loc.getZ() + d[1] * 0.45));
            Block b2 = w.getBlockAt(floor(loc.getX() + d[0] * 0.45), y2, floor(loc.getZ() + d[1] * 0.45));
            if (b1.getType().isSolid() || b2.getType().isSolid()) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasPistonOrStairs(Block below, Block feet) {
        String n1 = below.getType().name();
        String n2 = feet.getType().name();
        return n1.contains("STAIRS") || n1.contains("SLAB") || n1.contains("PISTON")
                || n2.contains("STAIRS") || n2.contains("SLAB") || n2.contains("SNOW")
                || n2.contains("CARPET") || n1.contains("BED");
    }

    private static boolean isDoorOrPistonNear(World w, Location loc) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                String n = w.getBlockAt(loc.getBlockX() + dx, loc.getBlockY(), loc.getBlockZ() + dz).getType().name();
                if (n.contains("DOOR") || n.contains("PISTON") || n.contains("GATE") || n.contains("TRAPDOOR")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static float wrapAngle(float deg) {
        deg %= 360.0f;
        if (deg >= 180.0f) deg -= 360.0f;
        if (deg < -180.0f) deg += 360.0f;
        return deg;
    }

    private static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }
}
