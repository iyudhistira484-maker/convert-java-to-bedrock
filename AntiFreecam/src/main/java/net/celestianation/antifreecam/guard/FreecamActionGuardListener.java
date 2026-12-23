package net.celestianation.antifreecam.guard;

import net.celestianation.antifreecam.AntiFreecamPlugin;
import net.celestianation.antifreecam.config.MaskConfig;
import net.celestianation.antifreecam.masking.BlockStateUtil;
import net.celestianation.antifreecam.util.BedrockHelper;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Freecam Action Guard — blocks cheating actions impossible for a legitimate player:
 *   1. Opening/using interactable blocks (chest, shulker, barrel, furnace, hopper,
 *      lever, button, door, etc.) beyond reach or through solid walls.
 *   2. Breaking/placing blocks beyond reach or completely behind solid walls.
 *   3. Attacking entities/players beyond reach or completely behind solid walls.
 *
 * Uses multi-point LOS raycasting (center + face offsets) and Bedrock ping tolerance
 * to avoid false positives on partial-view corners or Geyser players. Never auto-bans.
 */
public final class FreecamActionGuardListener implements Listener {

    private static final double[][] BLOCK_SAMPLE_POINTS = {
            {0.5, 0.5, 0.5},
            {0.5, 0.92, 0.5},
            {0.5, 0.08, 0.5},
            {0.08, 0.5, 0.5},
            {0.92, 0.5, 0.5},
            {0.5, 0.5, 0.08},
            {0.5, 0.5, 0.92}
    };

    private final AntiFreecamPlugin plugin;
    private final Set<UUID> mutedAlerts = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> lastAlertMs = new ConcurrentHashMap<>();

    public FreecamActionGuardListener(AntiFreecamPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean toggleAlerts(UUID staffId) {
        if (mutedAlerts.remove(staffId)) {
            return true; // alerts now ON
        }
        mutedAlerts.add(staffId);
        return false; // alerts now OFF
    }

    public boolean isAlertsEnabled(UUID staffId) {
        return !mutedAlerts.contains(staffId);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        lastAlertMs.remove(id);
        mutedAlerts.remove(id);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block clicked = event.getClickedBlock();
        if (clicked == null) return;
        Material type = clicked.getType();
        if (!isFreecamInteractTarget(type)) return;

        MaskConfig cfg = plugin.configManager().get();
        if (!cfg.enabled || !cfg.actionGuardEnabled || !cfg.actionGuardBlockInteract) return;

        Player player = event.getPlayer();
        if (isGuardExempt(player, cfg)) return;

        double maxReach = maxReachFor(player, cfg);
        double dist = distanceToBlockCenter(player.getEyeLocation(), clicked);
        if (dist > maxReach) {
            event.setCancelled(true);
            plugin.metrics().interactBlocked.incrementAndGet();
            alert(player, cfg, "interaksi " + type.name() + " luar jangkauan (" + fmt(dist) + "m)");
            return;
        }

        if (!hasBlockLineOfSight(player, clicked, maxReach + 0.5, cfg)) {
            event.setCancelled(true);
            plugin.metrics().interactBlocked.incrementAndGet();
            alert(player, cfg, "interaksi " + type.name() + " tembus tembok (" + fmt(dist) + "m)");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        MaskConfig cfg = plugin.configManager().get();
        if (!cfg.enabled || !cfg.actionGuardEnabled || !cfg.actionGuardBlockBreakPlace) return;

        Player player = event.getPlayer();
        if (isGuardExempt(player, cfg)) return;

        Block block = event.getBlock();
        double maxReach = maxReachFor(player, cfg);
        double dist = distanceToBlockCenter(player.getEyeLocation(), block);
        if (dist > maxReach) {
            event.setCancelled(true);
            plugin.metrics().breakPlaceBlocked.incrementAndGet();
            alert(player, cfg, "break " + block.getType().name() + " luar jangkauan (" + fmt(dist) + "m)");
            return;
        }

        if (!hasBlockLineOfSight(player, block, maxReach + 0.5, cfg)) {
            event.setCancelled(true);
            plugin.metrics().breakPlaceBlocked.incrementAndGet();
            alert(player, cfg, "break " + block.getType().name() + " tembus tembok (" + fmt(dist) + "m)");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        MaskConfig cfg = plugin.configManager().get();
        if (!cfg.enabled || !cfg.actionGuardEnabled || !cfg.actionGuardBlockBreakPlace) return;

        Player player = event.getPlayer();
        if (isGuardExempt(player, cfg)) return;

        Block placed = event.getBlockPlaced();
        Block against = event.getBlockAgainst();
        Location eye = player.getEyeLocation();
        double maxReach = maxReachFor(player, cfg) + 0.5;
        double distPlaced = distanceToBlockCenter(eye, placed);
        double distAgainst = distanceToBlockCenter(eye, against);
        double dist = Math.min(distPlaced, distAgainst);
        if (dist > maxReach) {
            event.setCancelled(true);
            plugin.metrics().breakPlaceBlocked.incrementAndGet();
            alert(player, cfg, "place " + placed.getType().name() + " luar jangkauan (" + fmt(dist) + "m)");
            return;
        }

        // Paper/Bukkit sudah menaruh blok baru (placed) di dunia saat BlockPlaceEvent dipanggil.
        // Kalau kita hanya raycast ke `against`, blok `placed` di lantai/tembok/langit-langit datar
        // akan menutupi muka `against` dan menyebabkan false-positive (gagal taruh blok!).
        // Untuk blok solid penuh (isOccluding), cek LOS langsung ke `placed` (sekaligus memblokir
        // penempatan di balik tembok maupun di sisi belakang pilar 1 blok). Untuk blok non-occluding
        // (torch, carpet, button, slab, stair, dll.), izinkan juga LOS ke `against` tanpa terhalang `placed`.
        double rayMax = maxReach + 0.5;
        boolean visible;
        if (placed.isPassable()) {
            visible = hasBlockLineOfSight(player, against, rayMax, cfg, placed);
        } else if (placed.getType().isOccluding()) {
            visible = hasBlockLineOfSight(player, placed, rayMax, cfg, null);
        } else {
            visible = hasBlockLineOfSight(player, placed, rayMax, cfg, null)
                    || hasBlockLineOfSight(player, against, rayMax, cfg, placed);
        }

        if (!visible) {
            event.setCancelled(true);
            plugin.metrics().breakPlaceBlocked.incrementAndGet();
            alert(player, cfg, "place " + placed.getType().name() + " tembus tembok (" + fmt(dist) + "m)");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)) return;
        MaskConfig cfg = plugin.configManager().get();
        if (!cfg.enabled || !cfg.actionGuardEnabled || !cfg.actionGuardBlockAttack) return;
        if (isGuardExempt(attacker, cfg)) return;

        Entity target = event.getEntity();
        if (!attacker.getWorld().equals(target.getWorld())) return;

        Location eye = attacker.getEyeLocation();
        BoundingBox box = target.getBoundingBox();
        double maxReach = maxReachFor(attacker, cfg);
        double dist = distanceToBox(eye, box);
        if (dist > maxReach) {
            event.setCancelled(true);
            plugin.metrics().attackBlocked.incrementAndGet();
            alert(attacker, cfg, "hit " + target.getName() + " luar jangkauan (" + fmt(dist) + "m)");
            return;
        }

        if (!hasEntityLineOfSight(eye, target, box, maxReach + 0.5)) {
            event.setCancelled(true);
            plugin.metrics().attackBlocked.incrementAndGet();
            alert(attacker, cfg, "hit " + target.getName() + " tembus tembok (" + fmt(dist) + "m)");
        }
    }

    private boolean isGuardExempt(Player player, MaskConfig cfg) {
        if (plugin.playerStateManager().isDisabledWorld(player.getWorld(), cfg)) return true;
        if (player.hasPermission(cfg.bypassPermission)) return true;
        if (plugin.playerStateManager().state(player).isManualBypass()) return true;
        if (player.getGameMode() == GameMode.SPECTATOR) return true;
        return cfg.bypassCreative && player.getGameMode() == GameMode.CREATIVE;
    }

    private double maxReachFor(Player player, MaskConfig cfg) {
        double base = player.getGameMode() == GameMode.CREATIVE
                ? cfg.actionGuardMaxReachCreative
                : cfg.actionGuardMaxReachSurvival;
        return BedrockHelper.isBedrock(player) ? base + cfg.actionGuardBedrockMargin : base;
    }

    private boolean hasBlockLineOfSight(Player player, Block target, double maxDist, MaskConfig cfg) {
        return hasBlockLineOfSight(player, target, maxDist, cfg, null);
    }

    private boolean hasBlockLineOfSight(Player player, Block target, double maxDist, MaskConfig cfg, Block ignored) {
        Location eye = player.getEyeLocation();
        World world = eye.getWorld();
        if (world == null || !world.equals(target.getWorld())) return true;

        // Player head/feet directly adjacent or overlapping block: always allow.
        if (distanceToBlockCenter(eye, target) <= 1.65) return true;

        int tx = target.getX();
        int ty = target.getY();
        int tz = target.getZ();

        for (double[] offset : BLOCK_SAMPLE_POINTS) {
            double px = tx + offset[0];
            double py = ty + offset[1];
            double pz = tz + offset[2];
            if (canRayReachBlock(world, eye, px, py, pz, tx, ty, tz, maxDist, cfg, ignored)) {
                return true;
            }
        }
        return false;
    }

    private boolean canRayReachBlock(World world, Location eye, double px, double py, double pz,
                                     int tx, int ty, int tz, double maxDist, MaskConfig cfg, Block ignored) {
        double dx = px - eye.getX();
        double dy = py - eye.getY();
        double dz = pz - eye.getZ();
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.05) return true;

        Vector dir = new Vector(dx / len, dy / len, dz / len);
        RayTraceResult hit = world.rayTraceBlocks(
                eye, dir, Math.min(maxDist, len + 0.25), FluidCollisionMode.NEVER, true);
        if (hit == null || hit.getHitBlock() == null) return true;
        Block hb = hit.getHitBlock();
        if (hb.getX() == tx && hb.getY() == ty && hb.getZ() == tz) return true;
        if (ignored != null && hb.getX() == ignored.getX() && hb.getY() == ignored.getY() && hb.getZ() == ignored.getZ()) {
            return true;
        }
        if (hb.isPassable()) return true;
        return cfg.glassSeeThrough && BlockStateUtil.isSeeThrough(hb.getType());
    }

    /** Only guard blocks where freecam interaction actually yields an advantage (avoids stairs/slab noise). */
    private static boolean isFreecamInteractTarget(Material type) {
        String name = type.name();
        if (name.endsWith("_SHULKER_BOX") || name.endsWith("_DOOR")
                || name.endsWith("_TRAPDOOR") || name.endsWith("_FENCE_GATE")
                || name.endsWith("_BUTTON")) {
            return true;
        }
        return switch (type) {
            case CHEST, TRAPPED_CHEST, ENDER_CHEST, BARREL, SHULKER_BOX,
                 HOPPER, DROPPER, DISPENSER, FURNACE, BLAST_FURNACE, SMOKER,
                 BREWING_STAND, LECTERN, CRAFTING_TABLE, ANVIL, CHIPPED_ANVIL,
                 DAMAGED_ANVIL, ENCHANTING_TABLE, GRINDSTONE, STONECUTTER,
                 LOOM, CARTOGRAPHY_TABLE, SMITHING_TABLE, BEACON, LEVER,
                 BELL, JUKEBOX, DECORATED_POT, CHISELED_BOOKSHELF, CRAFTER,
                 REPEATER, COMPARATOR, DAYLIGHT_DETECTOR, NOTE_BLOCK -> true;
            default -> false;
        };
    }

    private boolean hasEntityLineOfSight(Location eye, Entity target, BoundingBox box, double maxDist) {
        World world = eye.getWorld();
        if (world == null) return true;
        double cx = box.getCenterX();
        double cz = box.getCenterZ();
        double[] ys = { box.getMinY() + 0.2, box.getCenterY(), Math.max(box.getMinY() + 0.2, box.getMaxY() - 0.15) };

        for (double ty : ys) {
            double dx = cx - eye.getX();
            double dy = ty - eye.getY();
            double dz = cz - eye.getZ();
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 0.05) return true;

            Vector dir = new Vector(dx / len, dy / len, dz / len);
            RayTraceResult hit = world.rayTraceBlocks(
                    eye, dir, Math.min(maxDist, len), FluidCollisionMode.NEVER, true);
            if (hit == null || hit.getHitBlock() == null || hit.getHitBlock().isPassable()) {
                return true;
            }
        }
        return false;
    }

    private static double distanceToBlockCenter(Location eye, Block block) {
        double dx = eye.getX() - (block.getX() + 0.5);
        double dy = eye.getY() - (block.getY() + 0.5);
        double dz = eye.getZ() - (block.getZ() + 0.5);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static double distanceToBox(Location eye, BoundingBox box) {
        double cx = Math.max(box.getMinX(), Math.min(eye.getX(), box.getMaxX()));
        double cy = Math.max(box.getMinY(), Math.min(eye.getY(), box.getMaxY()));
        double cz = Math.max(box.getMinZ(), Math.min(eye.getZ(), box.getMaxZ()));
        double dx = eye.getX() - cx;
        double dy = eye.getY() - cy;
        double dz = eye.getZ() - cz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private void alert(Player player, MaskConfig cfg, String detail) {
        if (!cfg.actionGuardAlertStaff) return;
        long now = System.currentTimeMillis();
        Long prev = lastAlertMs.get(player.getUniqueId());
        if (prev != null && now - prev < cfg.actionGuardAlertCooldownMs) return;
        lastAlertMs.put(player.getUniqueId(), now);

        String tag = BedrockHelper.isBedrock(player) ? " [Bedrock]" : "";
        Component msg = Component.text("[", NamedTextColor.DARK_GRAY)
                .append(Component.text("AntiFreecam", NamedTextColor.AQUA))
                .append(Component.text("] ", NamedTextColor.DARK_GRAY))
                .append(Component.text(player.getName() + tag, NamedTextColor.YELLOW))
                .append(Component.text(" diblokir: " + detail, NamedTextColor.GRAY));

        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (!staff.hasPermission("antifreecam.alerts")) continue;
            if (!isAlertsEnabled(staff.getUniqueId())) continue;
            staff.sendMessage(msg);
        }
        if (cfg.debug) {
            plugin.getLogger().info("[Guard] " + player.getName() + tag + " diblokir: " + detail);
        }
    }

    private static String fmt(double d) {
        return String.format(java.util.Locale.ROOT, "%.1f", d);
    }
}
