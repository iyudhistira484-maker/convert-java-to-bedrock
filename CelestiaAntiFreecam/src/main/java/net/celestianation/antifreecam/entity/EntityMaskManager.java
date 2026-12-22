package net.celestianation.antifreecam.entity;

import com.destroystokyo.paper.profile.ProfileProperty;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.player.TextureProperty;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import io.papermc.paper.event.player.PlayerTrackEntityEvent;
import net.celestianation.antifreecam.CelestiaAntiFreecamPlugin;
import net.celestianation.antifreecam.config.MaskConfig;
import net.celestianation.antifreecam.player.PlayerMaskState;
import net.celestianation.antifreecam.player.PlayerStateManager;
import net.celestianation.antifreecam.util.BedrockHelper;
import net.celestianation.antifreecam.util.ChunkKeys;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hides underground entities and (optionally) players from viewers who should not see them.
 *
 * Key guarantees in CelestiaAntiFreecam v2.0.0:
 *  1. NEVER cancels PlayerTrackEntityEvent for Player entities: cancelling leaves
 *     viewer.canSee(target) == true and prevents re-tracking on /tp until relog.
 *     Player entities are hidden on the next tick via hideEntity() instead.
 *  2. Tracks exact viewer -> target pairs in hiddenPlayers so we ONLY ever call
 *     showEntity() for players hidden by CelestiaAntiFreecam (vanish plugins stay safe).
 *  3. Sweeps ALL players in viewer.getWorld().getPlayers(), not just within entitySweepRadius,
 *     so players returning via /tp from >96 blocks are always restored.
 *  4. Immediately restores visibility when viewer becomes exempt, changes world,
 *     masking/maskPlayers is disabled, /cafc unhideall is run, or the plugin stops.
 *  5. Bedrock/Floodgate safe mode skips raw ADD_PLAYER tab-list packet injection for
 *     Bedrock viewers/targets to avoid Geyser/TAB/SkinsRestorer desync.
 */
public final class EntityMaskManager implements Listener {

    private final CelestiaAntiFreecamPlugin plugin;
    private final PlayerStateManager stateManager;
    private BukkitTask task;
    private long counter = 0;
    /** Scratch Location for hot paths. Main thread only. */
    private final Location scratch = new Location(null, 0, 0, 0);
    /** Viewer UUID -> target player UUIDs hidden specifically by CelestiaAntiFreecam. */
    private final Map<UUID, Set<UUID>> hiddenPlayers = new ConcurrentHashMap<>();

    public EntityMaskManager(CelestiaAntiFreecamPlugin plugin, PlayerStateManager stateManager) {
        this.plugin = plugin;
        this.stateManager = stateManager;
    }

    public void start() {
        stop();
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::sweep, 20L, 1L);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        unhideAllPlayers();
    }

    public int hiddenPairCount() {
        int total = 0;
        for (Set<UUID> set : hiddenPlayers.values()) {
            total += set.size();
        }
        return total;
    }

    public int hiddenCountForViewer(UUID viewerId) {
        Set<UUID> set = hiddenPlayers.get(viewerId);
        return set == null ? 0 : set.size();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID quitId = event.getPlayer().getUniqueId();
        hiddenPlayers.remove(quitId);
        for (Set<UUID> targets : hiddenPlayers.values()) {
            targets.remove(quitId);
        }
    }

    /** Layer 1: stop tracking hidden non-player entities; hide players cleanly next tick. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTrack(PlayerTrackEntityEvent event) {
        MaskConfig cfg = plugin.configManager().get();
        if (!cfg.enabled || !cfg.maskingEnabled) return;

        Entity target = event.getEntity();
        boolean isPlayer = target instanceof Player;
        if (isPlayer) {
            if (!cfg.maskPlayers) return;
        } else {
            if (!cfg.maskEntities) return;
        }

        Player viewer = event.getPlayer();
        if (stateManager.isExempt(viewer)) return;
        PlayerMaskState st = stateManager.state(viewer);

        if (isPlayer) {
            Player targetPlayer = (Player) target;
            if (viewer.equals(targetPlayer)) return;
            if (cfg.bedrockSkipHidingPlayers && BedrockHelper.isBedrock(targetPlayer)) return;
            if (!shouldHide(cfg, st, targetPlayer)) return;

            // Do NOT cancel PlayerTrackEntityEvent for Players: cancelling keeps
            // viewer.canSee(target) == true and blocks /tp re-tracking until relog.
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!viewer.isOnline() || !targetPlayer.isOnline()) return;
                if (viewer.equals(targetPlayer)) return;
                if (!viewer.getWorld().equals(targetPlayer.getWorld())) return;
                MaskConfig nowCfg = plugin.configManager().get();
                if (!nowCfg.enabled || !nowCfg.maskingEnabled || !nowCfg.maskPlayers) return;
                if (nowCfg.bedrockSkipHidingPlayers && BedrockHelper.isBedrock(targetPlayer)) return;
                if (stateManager.isExempt(viewer)) return;
                PlayerMaskState nowSt = stateManager.state(viewer);
                if (shouldHide(nowCfg, nowSt, targetPlayer)) {
                    hidePlayerSafely(nowCfg, viewer, targetPlayer);
                }
            });
            return;
        }

        if (!shouldHide(cfg, st, target)) return;
        event.setCancelled(true);
    }

    /**
     * Layer 2: reconcile visibility periodically across entitySweepIntervalTicks buckets.
     */
    private void sweep() {
        MaskConfig cfg = plugin.configManager().get();
        if (!cfg.enabled || !cfg.maskingEnabled || (!cfg.maskEntities && !cfg.maskPlayers)) {
            if (!hiddenPlayers.isEmpty()) unhideAllPlayers();
            return;
        }
        if (!cfg.maskPlayers && !hiddenPlayers.isEmpty()) {
            unhideAllPlayers();
        }

        int interval = cfg.entitySweepIntervalTicks;
        int bucket = (int) (counter++ % interval);
        double horizontal = cfg.entitySweepRadius;

        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (Math.floorMod(viewer.getEntityId(), interval) != bucket) continue;

            if (stateManager.isExempt(viewer)) {
                unhideAllForViewer(viewer);
                continue;
            }

            PlayerMaskState st = stateManager.state(viewer);
            boolean viewerUnderground = st.getZone() == PlayerMaskState.Zone.UNDERGROUND;

            boolean hidAnyPlayer = false;
            if (cfg.maskPlayers) {
                for (Player other : viewer.getWorld().getPlayers()) {
                    if (viewer.equals(other)) continue;
                    boolean skipBedrock = cfg.bedrockSkipHidingPlayers && BedrockHelper.isBedrock(other);
                    if (!skipBedrock && shouldHide(cfg, st, other)) {
                        hidAnyPlayer = true;
                        hidePlayerSafely(cfg, viewer, other);
                    } else {
                        showPlayerIfHiddenByUs(viewer, other);
                    }
                }
            }

            if (!cfg.maskEntities) {
                st.setEntitiesHidden(hidAnyPlayer);
                continue;
            }

            if (viewerUnderground && !cfg.upperEnabled && !cfg.enclosedEnabled && !st.isEntitiesHidden()) {
                st.setEntitiesHidden(hidAnyPlayer);
                continue;
            }

            double viewerY = viewer.getLocation(scratch).getY();
            double down = Math.max(16.0, viewerY - viewer.getWorld().getMinHeight() + 16.0);
            double up = Math.max(16.0, viewer.getWorld().getMaxHeight() - viewerY + 16.0);
            double vertical = viewerUnderground ? Math.max(down, up) : down;

            boolean hidAny = hidAnyPlayer;
            for (Entity other : viewer.getNearbyEntities(horizontal, vertical, horizontal)) {
                if (other instanceof Player) continue;
                if (shouldHide(cfg, st, other)) {
                    hidAny = true;
                    if (viewer.canSee(other)) {
                        viewer.hideEntity(plugin, other);
                    }
                } else if (!viewer.canSee(other)) {
                    viewer.showEntity(plugin, other);
                }
            }
            st.setEntitiesHidden(hidAny);
        }
    }

    private boolean shouldHide(MaskConfig cfg, PlayerMaskState st, Entity target) {
        Location loc = target.getLocation(scratch);
        int ty = loc.getBlockY();
        if (st.getZone() == PlayerMaskState.Zone.SURFACE) {
            return ty < cfg.hideBelowY;
        }
        if (cfg.upperEnabled && ty >= cfg.upperStartY()) {
            return true;
        }
        return isHiddenInMask(cfg, st, loc.getBlockX(), ty, loc.getBlockZ());
    }

    private void hidePlayerSafely(MaskConfig cfg, Player viewer, Player target) {
        if (!viewer.canSee(target)) return;
        viewer.hideEntity(plugin, target);
        hiddenPlayers.computeIfAbsent(viewer.getUniqueId(), id -> ConcurrentHashMap.newKeySet())
                .add(target.getUniqueId());
        plugin.metrics().playersHiddenEvents.incrementAndGet();

        if (!cfg.relistPlayersInTab) return;
        if (cfg.bedrockSafeMode && (BedrockHelper.isBedrock(viewer) || BedrockHelper.isBedrock(target))) {
            // Avoid raw ADD_PLAYER override fighting Geyser / Floodgate / SkinsRestorer / TAB.
            return;
        }
        relistInTab(viewer, target);
    }

    private void showPlayerIfHiddenByUs(Player viewer, Player target) {
        Set<UUID> set = hiddenPlayers.get(viewer.getUniqueId());
        if (set == null) return;
        if (!set.remove(target.getUniqueId())) return;
        if (set.isEmpty()) hiddenPlayers.remove(viewer.getUniqueId());
        if (!viewer.canSee(target)) {
            viewer.showEntity(plugin, target);
            plugin.metrics().playersShownEvents.incrementAndGet();
        }
    }

    public void unhideAllForViewer(Player viewer) {
        if (viewer == null) return;
        Set<UUID> set = hiddenPlayers.remove(viewer.getUniqueId());
        if (set == null || set.isEmpty()) return;
        for (UUID targetId : new HashSet<>(set)) {
            Player target = Bukkit.getPlayer(targetId);
            if (target != null && target.isOnline() && !viewer.canSee(target)) {
                viewer.showEntity(plugin, target);
                plugin.metrics().playersShownEvents.incrementAndGet();
            }
        }
    }

    public int unhideAllPlayers() {
        int restored = 0;
        for (Map.Entry<UUID, Set<UUID>> entry : hiddenPlayers.entrySet()) {
            Player viewer = Bukkit.getPlayer(entry.getKey());
            if (viewer == null || !viewer.isOnline()) continue;
            for (UUID targetId : new HashSet<>(entry.getValue())) {
                Player target = Bukkit.getPlayer(targetId);
                if (target != null && target.isOnline() && !viewer.canSee(target)) {
                    viewer.showEntity(plugin, target);
                    plugin.metrics().playersShownEvents.incrementAndGet();
                    restored++;
                }
            }
        }
        hiddenPlayers.clear();
        return restored;
    }

    /**
     * Re-adds {@code target} to Java {@code viewer}'s tab list after hideEntity() sends
     * PlayerInfoRemove, while keeping the 3D entity hidden.
     */
    private void relistInTab(Player viewer, Player target) {
        try {
            if (!viewer.isOnline() || !target.isOnline()) return;

            List<TextureProperty> props = new ArrayList<>();
            for (ProfileProperty pp : target.getPlayerProfile().getProperties()) {
                props.add(new TextureProperty(pp.getName(), pp.getValue(), pp.getSignature()));
            }
            UserProfile profile = new UserProfile(target.getUniqueId(), target.getName(), props);

            WrapperPlayServerPlayerInfoUpdate.PlayerInfo info =
                    new WrapperPlayServerPlayerInfoUpdate.PlayerInfo(
                            profile,
                            true,
                            Math.max(0, target.getPing()),
                            SpigotConversionUtil.fromBukkitGameMode(target.getGameMode()),
                            null,
                            null);

            WrapperPlayServerPlayerInfoUpdate packet = new WrapperPlayServerPlayerInfoUpdate(
                    EnumSet.of(
                            WrapperPlayServerPlayerInfoUpdate.Action.ADD_PLAYER,
                            WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LISTED,
                            WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_LATENCY,
                            WrapperPlayServerPlayerInfoUpdate.Action.UPDATE_GAME_MODE),
                    List.of(info));

            PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, packet);
        } catch (Throwable t) {
            plugin.getLogger().warning("Gagal memulihkan tab untuk " + target.getName() + ": " + t.getMessage());
        }
    }

    private boolean isHiddenInMask(MaskConfig cfg, PlayerMaskState st, int x, int y, int z) {
        if (y >= cfg.hideBelowY) return false;
        long chunkKey = ChunkKeys.key(x >> 4, z >> 4);
        if (!st.isChunkUnmasked(chunkKey)) return true;
        if (!st.isRealY(y)) return true;
        return cfg.enclosedEnabled && st.isEnclosedCell(x, y, z);
    }
}
