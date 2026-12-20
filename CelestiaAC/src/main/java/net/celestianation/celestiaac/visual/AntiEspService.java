package net.celestianation.celestiaac.visual;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.wrappers.EnumWrappers;
import com.comphenix.protocol.wrappers.Pair;
import com.comphenix.protocol.wrappers.WrappedDataValue;
import net.celestianation.celestiaac.config.ACConfig;
import net.celestianation.celestiaac.data.PlayerState;
import net.celestianation.celestiaac.data.PlayerStateManager;
import net.celestianation.celestiaac.util.VoxelRaycaster;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Real server-side Anti-ESP powered by ProtocolLib + Paper BlockChange:
 *  1) Player Occlusion Culling (hides distant players behind solid walls via ENTITY_DESTROY + packet suppression,
 *     restoring natively with ProtocolManager.updateEntity — never removes players from TAB!).
 *  2) Equipment & Health Metadata Spoofing (strips exact enchantment levels, durability, stack counts & health
 *     from other players while keeping enchantment glint visible).
 *  3) Underground Container/TileEntity ESP Hiding (masks occluded chests, barrels, shulkers, hoppers & spawners
 *     below max-y until the player comes close or gains line-of-sight).
 */
public final class AntiEspService {
    private static final BlockData FAKE_STONE = Material.STONE.createBlockData();
    private static final BlockData FAKE_DEEPSLATE = Material.DEEPSLATE.createBlockData();

    private final Plugin plugin;
    private final ACConfig config;
    private final PlayerStateManager states;
    private final boolean protocolLibReady;
    private ProtocolManager protocolManager;

    // viewerUUID -> set of currently hidden target entity IDs
    private final Map<UUID, Set<Integer>> hiddenPlayers = new ConcurrentHashMap<>();
    // viewerUUID -> targetUUID -> consecutive occluded scan count
    private final Map<UUID, Map<UUID, Integer>> occlusionCounters = new ConcurrentHashMap<>();
    // viewerUUID -> set of currently masked container Locations (block coords only)
    private final Map<UUID, Map<BlockKey, Material>> hiddenContainers = new ConcurrentHashMap<>();

    private BukkitTask playerScanTask;
    private BukkitTask containerScanTask;

    public record BlockKey(UUID worldId, int x, int y, int z) {}

    public AntiEspService(Plugin plugin, ACConfig config, PlayerStateManager states, boolean protocolLibReady) {
        this.plugin = plugin;
        this.config = config;
        this.states = states;
        this.protocolLibReady = protocolLibReady;
        if (protocolLibReady) {
            this.protocolManager = ProtocolLibrary.getProtocolManager();
        }
    }

    public void start() {
        stop();
        if (!protocolLibReady) {
            return;
        }
        int interval = config.antiEspIntervalTicks();
        this.playerScanTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickPlayerOcclusion, 20L, interval);
        this.containerScanTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickContainerHiding, 40L, Math.max(16, interval * 2));
    }

    public void stop() {
        if (playerScanTask != null) {
            playerScanTask.cancel();
            playerScanTask = null;
        }
        if (containerScanTask != null) {
            containerScanTask.cancel();
            containerScanTask = null;
        }
        revealAll();
    }

    public void revealAll() {
        if (protocolLibReady && protocolManager != null) {
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                revealAllPlayersFor(viewer);
                revealAllContainersFor(viewer);
            }
        }
        hiddenPlayers.clear();
        occlusionCounters.clear();
        hiddenContainers.clear();
    }

    public void handleQuit(UUID uuid) {
        hiddenPlayers.remove(uuid);
        occlusionCounters.remove(uuid);
        hiddenContainers.remove(uuid);
        // Also remove this quitting player's entityId from other viewers' hidden maps
        Player quitting = Bukkit.getPlayer(uuid);
        int entityId = quitting != null ? quitting.getEntityId() : -1;
        if (entityId != -1) {
            for (Set<Integer> set : hiddenPlayers.values()) {
                set.remove(entityId);
            }
        }
    }

    public boolean isEntityHiddenFor(UUID viewerId, int entityId) {
        Set<Integer> set = hiddenPlayers.get(viewerId);
        return set != null && set.contains(entityId);
    }

    public int totalHiddenPairs() {
        int sum = 0;
        for (Set<Integer> set : hiddenPlayers.values()) {
            sum += set.size();
        }
        return sum;
    }

    public int totalHiddenContainers() {
        int sum = 0;
        for (Map<BlockKey, Material> map : hiddenContainers.values()) {
            sum += map.size();
        }
        return sum;
    }

    public void revealBlockIfHidden(World world, Block block) {
        if (world == null || block == null) return;
        BlockKey key = new BlockKey(world.getUID(), block.getX(), block.getY(), block.getZ());
        BlockData real = block.getBlockData();
        for (Map.Entry<UUID, Map<BlockKey, Material>> e : hiddenContainers.entrySet()) {
            if (e.getValue().remove(key) != null) {
                Player viewer = Bukkit.getPlayer(e.getKey());
                if (viewer != null && viewer.isOnline() && viewer.getWorld().equals(world)) {
                    viewer.sendBlockChange(block.getLocation(), real);
                }
            }
        }
    }

    public void sanitizeEquipmentPacket(Player viewer, PacketContainer packet) {
        if (!config.antiEspSpoofEquipment()) return;
        int entityId = packet.getIntegers().read(0);
        if (entityId == viewer.getEntityId()) return;
        try {
            List<Pair<EnumWrappers.ItemSlot, ItemStack>> pairs = packet.getSlotStackPairLists().read(0);
            if (pairs == null || pairs.isEmpty()) return;
            List<Pair<EnumWrappers.ItemSlot, ItemStack>> spoofed = new ArrayList<>(pairs.size());
            boolean changed = false;
            for (Pair<EnumWrappers.ItemSlot, ItemStack> pair : pairs) {
                ItemStack orig = pair.getSecond();
                if (orig == null || orig.getType().isAir()) {
                    spoofed.add(pair);
                    continue;
                }
                ItemStack copy = orig.clone();
                if (copy.getAmount() > 1) {
                    copy.setAmount(1);
                    changed = true;
                }
                ItemMeta meta = copy.getItemMeta();
                if (meta != null) {
                    if (meta.hasEnchants()) {
                        for (Enchantment ench : new ArrayList<>(meta.getEnchants().keySet())) {
                            meta.removeEnchant(ench);
                        }
                        try {
                            meta.setEnchantmentGlintOverride(Boolean.TRUE);
                        } catch (Throwable ignored) {
                        }
                        changed = true;
                    }
                    if (meta instanceof Damageable dmg && dmg.hasDamage()) {
                        dmg.setDamage(0);
                        changed = true;
                    }
                    copy.setItemMeta(meta);
                }
                spoofed.add(new Pair<>(pair.getFirst(), copy));
            }
            if (changed) {
                packet.getSlotStackPairLists().write(0, spoofed);
            }
        } catch (Throwable ignored) {
        }
    }

    public void sanitizeMetadataPacket(Player viewer, PacketContainer packet) {
        if (!config.antiEspSpoofHealth()) return;
        int entityId = packet.getIntegers().read(0);
        if (entityId == viewer.getEntityId()) return;
        // Only spoof other players' health floats (leave mobs/bosses/self untouched)
        Player target = findPlayerByEntityId(viewer.getWorld(), entityId);
        if (target == null) return;
        int healthIdx = config.antiEspHealthMetadataIndex();
        try {
            List<WrappedDataValue> values = packet.getDataValueCollectionModifier().read(0);
            if (values == null || values.isEmpty()) return;
            for (WrappedDataValue val : values) {
                if (val.getIndex() == healthIdx && val.getValue() instanceof Float f && f > 0.0f) {
                    val.setValue(20.0f);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void tickPlayerOcclusion() {
        if (!config.antiEspPlayerOcclusion()) {
            if (!hiddenPlayers.isEmpty()) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    revealAllPlayersFor(p);
                }
            }
            return;
        }
        double minDist = config.antiEspPlayerMinDistance();
        double maxDist = config.antiEspPlayerMaxDistance();
        double minDistSq = minDist * minDist;
        double maxDistSq = maxDist * maxDist;
        int cyclesNeeded = config.antiEspPlayerHideAfterCycles();
        boolean applyBedrock = config.antiEspHideForBedrock();

        List<? extends Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        for (Player viewer : online) {
            if (!viewer.isOnline()) continue;
            PlayerState vs = states.getOrCreate(viewer);
            if (viewer.getGameMode() == GameMode.SPECTATOR
                    || viewer.hasPermission("celestiaac.admin")
                    || (vs.isBedrock() && !applyBedrock)) {
                revealAllPlayersFor(viewer);
                continue;
            }
            Location eye = viewer.getEyeLocation();
            World world = viewer.getWorld();
            Set<Integer> hidden = hiddenPlayers.computeIfAbsent(viewer.getUniqueId(), k -> ConcurrentHashMap.newKeySet());
            Map<UUID, Integer> counters = occlusionCounters.computeIfAbsent(viewer.getUniqueId(), k -> new HashMap<>());

            for (Player target : online) {
                if (target == viewer || !target.isOnline()) continue;
                int eid = target.getEntityId();
                if (!target.getWorld().equals(world)) {
                    hidden.remove(eid);
                    counters.remove(target.getUniqueId());
                    continue;
                }
                if (!viewer.canSee(target)) continue;

                double distSq = eye.distanceSquared(target.getLocation());
                PlayerState ts = states.getOrCreate(target);
                boolean inPvp = vs.inRecentCombat(4500L) && ts.inRecentCombat(4500L);
                boolean shouldNeverHide = distSq < minDistSq || distSq > maxDistSq || inPvp;

                if (shouldNeverHide) {
                    counters.remove(target.getUniqueId());
                    if (hidden.remove(eid)) {
                        respawnPlayerFor(viewer, target);
                    }
                    continue;
                }

                // Sample chest + head of target to avoid popping out when peeking around corners
                Location targetBody = target.getLocation().add(0, 1.0, 0);
                Location targetHead = target.getEyeLocation();
                boolean occluded = VoxelRaycaster.isOccluded(world, eye, targetBody, false)
                        && VoxelRaycaster.isOccluded(world, eye, targetHead, false);

                if (occluded) {
                    int next = counters.merge(target.getUniqueId(), 1, Integer::sum);
                    if (next >= cyclesNeeded && hidden.add(eid)) {
                        sendDestroy(viewer, eid);
                    }
                } else {
                    counters.remove(target.getUniqueId());
                    if (hidden.remove(eid)) {
                        respawnPlayerFor(viewer, target);
                    }
                }
            }
        }
    }

    private void tickContainerHiding() {
        if (!config.antiEspContainers()) {
            if (!hiddenContainers.isEmpty()) {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    revealAllContainersFor(p);
                }
            }
            return;
        }
        int maxY = config.antiEspContainerMaxY();
        double revealDist = config.antiEspContainerRevealDistance();
        double revealDistSq = revealDist * revealDist;
        double scanRadius = config.antiEspContainerScanRadius();
        double scanRadiusSq = scanRadius * scanRadius;
        int chunkRadius = Math.max(1, (int) Math.ceil(scanRadius / 16.0));

        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (!viewer.isOnline()) continue;
            if (viewer.getGameMode() == GameMode.CREATIVE
                    || viewer.getGameMode() == GameMode.SPECTATOR
                    || viewer.hasPermission("celestiaac.admin")) {
                revealAllContainersFor(viewer);
                continue;
            }
            World world = viewer.getWorld();
            Location eye = viewer.getEyeLocation();
            int baseCx = eye.getBlockX() >> 4;
            int baseCz = eye.getBlockZ() >> 4;
            Map<BlockKey, Material> masked = hiddenContainers.computeIfAbsent(viewer.getUniqueId(), k -> new HashMap<>());

            // 1. Reveal any previously hidden containers that are now close, visible, or in another world
            masked.entrySet().removeIf(entry -> {
                BlockKey key = entry.getKey();
                if (!key.worldId().equals(world.getUID())) {
                    return true;
                }
                if (!world.isChunkLoaded(key.x() >> 4, key.z() >> 4)) {
                    return true;
                }
                Block block = world.getBlockAt(key.x(), key.y(), key.z());
                if (block.getType() != entry.getValue()) {
                    viewer.sendBlockChange(block.getLocation(), block.getBlockData());
                    return true;
                }
                double dSq = eye.distanceSquared(block.getLocation().add(0.5, 0.5, 0.5));
                if (dSq <= revealDistSq || dSq > scanRadiusSq * 1.4 || !VoxelRaycaster.isOccludedToBlock(world, eye, block)) {
                    viewer.sendBlockChange(block.getLocation(), block.getBlockData());
                    return true;
                }
                return false;
            });

            // 2. Scan nearby loaded chunks for underground storage/spawner tile entities
            for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
                for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
                    if (!world.isChunkLoaded(baseCx + dx, baseCz + dz)) continue;
                    Chunk chunk = world.getChunkAt(baseCx + dx, baseCz + dz);
                    for (BlockState tile : chunk.getTileEntities()) {
                        Block block = tile.getBlock();
                        if (block.getY() > maxY) continue;
                        Material mat = block.getType();
                        if (!isSensitiveContainer(mat)) continue;
                        BlockKey key = new BlockKey(world.getUID(), block.getX(), block.getY(), block.getZ());
                        if (masked.containsKey(key)) continue;

                        double dSq = eye.distanceSquared(block.getLocation().add(0.5, 0.5, 0.5));
                        if (dSq <= revealDistSq || dSq > scanRadiusSq) continue;
                        if (VoxelRaycaster.isOccludedToBlock(world, eye, block)) {
                            masked.put(key, mat);
                            viewer.sendBlockChange(block.getLocation(), block.getY() < 0 ? FAKE_DEEPSLATE : FAKE_STONE);
                        }
                    }
                }
            }
        }
    }

    private static boolean isSensitiveContainer(Material mat) {
        if (mat == null) return false;
        return switch (mat) {
            case CHEST, TRAPPED_CHEST, BARREL, ENDER_CHEST, HOPPER, DISPENSER, DROPPER,
                 FURNACE, BLAST_FURNACE, SMOKER, SPAWNER, BREWING_STAND -> true;
            default -> mat.name().endsWith("SHULKER_BOX");
        };
    }

    private void revealAllPlayersFor(Player viewer) {
        Set<Integer> hidden = hiddenPlayers.remove(viewer.getUniqueId());
        occlusionCounters.remove(viewer.getUniqueId());
        if (hidden == null || hidden.isEmpty()) return;
        for (Player target : viewer.getWorld().getPlayers()) {
            if (hidden.contains(target.getEntityId())) {
                respawnPlayerFor(viewer, target);
            }
        }
    }

    private void revealAllContainersFor(Player viewer) {
        Map<BlockKey, Material> masked = hiddenContainers.remove(viewer.getUniqueId());
        if (masked == null || masked.isEmpty()) return;
        World world = viewer.getWorld();
        for (BlockKey key : masked.keySet()) {
            if (key.worldId().equals(world.getUID()) && world.isChunkLoaded(key.x() >> 4, key.z() >> 4)) {
                Block block = world.getBlockAt(key.x(), key.y(), key.z());
                viewer.sendBlockChange(block.getLocation(), block.getBlockData());
            }
        }
    }

    private void sendDestroy(Player viewer, int entityId) {
        if (protocolManager == null) return;
        try {
            PacketContainer destroy = protocolManager.createPacket(PacketType.Play.Server.ENTITY_DESTROY);
            destroy.getIntLists().write(0, List.of(entityId));
            protocolManager.sendServerPacket(viewer, destroy);
        } catch (Throwable ignored) {
        }
    }

    private void respawnPlayerFor(Player viewer, Player target) {
        if (protocolManager == null) return;
        try {
            protocolManager.updateEntity(target, List.of(viewer));
        } catch (Throwable ignored) {
        }
    }

    private Player findPlayerByEntityId(World world, int entityId) {
        if (world == null) return null;
        for (Player p : world.getPlayers()) {
            if (p.getEntityId() == entityId) {
                return p;
            }
        }
        return null;
    }
}
