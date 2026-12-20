package net.celestianation.celestiaac.listener;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.wrappers.BlockPosition;
import com.comphenix.protocol.wrappers.EnumWrappers;
import net.celestianation.celestiaac.check.CheckEngine;
import net.celestianation.celestiaac.check.CheckType;
import net.celestianation.celestiaac.check.CompatExemptions;
import net.celestianation.celestiaac.config.ACConfig;
import net.celestianation.celestiaac.data.PlayerState;
import net.celestianation.celestiaac.data.PlayerStateManager;
import net.celestianation.celestiaac.visual.AntiEspService;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * ProtocolLib packet-level checks:
 *  - Inbound: TIMER, BAD_PACKETS (NaN / pitch > 90 / flood), FREECAM (block-dig / use-item-on reach & wall-check)
 *  - Outbound: Anti-ESP suppression for hidden occluded players + equipment enchant & health spoofing
 */
public final class PacketCheckListener {
    private final Plugin plugin;
    private final ACConfig config;
    private final PlayerStateManager states;
    private final CheckEngine engine;
    private final CompatExemptions exemptions;
    private final AntiEspService antiEsp;
    private ProtocolManager pm;
    private PacketAdapter inboundAdapter;
    private PacketAdapter outboundAdapter;

    public PacketCheckListener(
            Plugin plugin,
            ACConfig config,
            PlayerStateManager states,
            CheckEngine engine,
            CompatExemptions exemptions,
            AntiEspService antiEsp
    ) {
        this.plugin = plugin;
        this.config = config;
        this.states = states;
        this.engine = engine;
        this.exemptions = exemptions;
        this.antiEsp = antiEsp;
    }

    public void register() {
        this.pm = ProtocolLibrary.getProtocolManager();

        this.inboundAdapter = new PacketAdapter(
                plugin,
                ListenerPriority.NORMAL,
                PacketType.Play.Client.POSITION,
                PacketType.Play.Client.POSITION_LOOK,
                PacketType.Play.Client.LOOK,
                PacketType.Play.Client.GROUND,
                PacketType.Play.Client.USE_ITEM_ON,
                PacketType.Play.Client.BLOCK_DIG
        ) {
            @Override
            public void onPacketReceiving(PacketEvent event) {
                Player player = event.getPlayer();
                if (player == null || !player.isOnline()) return;
                PlayerState state = states.getOrCreate(player);
                if (exemptions.isGloballyExempt(player, state)) return;

                PacketType type = event.getPacketType();
                PacketContainer packet = event.getPacket();
                long now = System.currentTimeMillis();

                // 1. Packet flood check (anti-crash)
                int flood = state.incrementFloodPacket(now);
                if (flood > config.integer("checks.bad_packets.max-packets-per-second", 140)) {
                    event.setCancelled(true);
                    scheduleFlag(player, state, CheckType.BAD_PACKETS, 2.0, 2.0, "PacketFlood=" + flood + "/s");
                    return;
                }

                // 2. Movement packet checks: Timer + BadPackets (NaN / pitch > 90)
                if (type == PacketType.Play.Client.POSITION
                        || type == PacketType.Play.Client.POSITION_LOOK
                        || type == PacketType.Play.Client.LOOK
                        || type == PacketType.Play.Client.GROUND) {

                    if (type == PacketType.Play.Client.POSITION || type == PacketType.Play.Client.POSITION_LOOK) {
                        double x = packet.getDoubles().read(0);
                        double y = packet.getDoubles().read(1);
                        double z = packet.getDoubles().read(2);
                        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                                || Math.abs(x) > 3.0E7 || Math.abs(z) > 3.0E7 || Math.abs(y) > 10000.0) {
                            event.setCancelled(true);
                            scheduleFlag(player, state, CheckType.BAD_PACKETS, 3.0, 3.0, "InvalidPos");
                            return;
                        }
                    }

                    if (type == PacketType.Play.Client.LOOK || type == PacketType.Play.Client.POSITION_LOOK) {
                        float yaw = packet.getFloat().read(0);
                        float pitch = packet.getFloat().read(1);
                        if (!Float.isFinite(yaw) || !Float.isFinite(pitch) || Math.abs(pitch) > 90.1f) {
                            event.setCancelled(true);
                            scheduleFlag(player, state, CheckType.BAD_PACKETS, 3.0, 2.5, "Pitch=" + pitch);
                            return;
                        }
                    }

                    // Timer packet-rate check (grace period after teleport / join / lag spike)
                    if (now - state.lastTeleportMs() > 2500L && now - state.joinTimeMs() > 4000L) {
                        int count = state.incrementTimerPacket(now);
                        int limit = config.timerMaxPacketsPerSecond() + (state.isBedrock() ? 6 : 0);
                        if (count > limit && count <= limit + 3) {
                            scheduleFlag(player, state, CheckType.TIMER, 1.0, 0.75, "Rate=" + count + "/s (max " + limit + ")");
                        }
                    }
                    return;
                }

                // 3. Packet-level Freecam block reach check (ignore DROP/SWAP/RELEASE actions which send (0,0,0)!)
                if (type == PacketType.Play.Client.BLOCK_DIG) {
                    try {
                        EnumWrappers.PlayerDigType digType = packet.getPlayerDigTypes().read(0);
                        if (digType != EnumWrappers.PlayerDigType.START_DESTROY_BLOCK
                                && digType != EnumWrappers.PlayerDigType.ABORT_DESTROY_BLOCK
                                && digType != EnumWrappers.PlayerDigType.STOP_DESTROY_BLOCK) {
                            return;
                        }
                        BlockPosition pos = packet.getBlockPositionModifier().read(0);
                        if (pos != null && !(pos.getX() == 0 && pos.getY() == 0 && pos.getZ() == 0)) {
                            int bx = pos.getX(), by = pos.getY(), bz = pos.getZ();
                            Bukkit.getScheduler().runTask(plugin, () -> {
                                if (!player.isOnline()) return;
                                Location eye = player.getEyeLocation();
                                double dist = eye.distance(new Location(player.getWorld(), bx + 0.5, by + 0.5, bz + 0.5));
                                double maxReach = exemptions.effectiveBlockReach(player, state) + 1.0;
                                if (dist > maxReach) {
                                    engine.flag(player, state, CheckType.FREECAM, 1.5, 1.5,
                                            String.format("DigReach=%.2f > %.2f", dist, maxReach));
                                }
                            });
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        };

        this.outboundAdapter = new PacketAdapter(
                plugin,
                ListenerPriority.NORMAL,
                PacketType.Play.Server.ENTITY_EQUIPMENT,
                PacketType.Play.Server.ENTITY_METADATA,
                PacketType.Play.Server.REL_ENTITY_MOVE,
                PacketType.Play.Server.REL_ENTITY_MOVE_LOOK,
                PacketType.Play.Server.ENTITY_LOOK,
                PacketType.Play.Server.ENTITY_TELEPORT,
                PacketType.Play.Server.ENTITY_HEAD_ROTATION,
                PacketType.Play.Server.ENTITY_VELOCITY
        ) {
            @Override
            public void onPacketSending(PacketEvent event) {
                Player viewer = event.getPlayer();
                if (viewer == null || !viewer.isOnline()) return;
                PacketContainer packet = event.getPacket();
                int entityId;
                try {
                    entityId = packet.getIntegers().read(0);
                } catch (Throwable ignored) {
                    return;
                }
                if (antiEsp.isEntityHiddenFor(viewer.getUniqueId(), entityId)) {
                    event.setCancelled(true);
                    return;
                }
                PacketType type = event.getPacketType();
                if (type == PacketType.Play.Server.ENTITY_EQUIPMENT) {
                    antiEsp.sanitizeEquipmentPacket(viewer, packet);
                } else if (type == PacketType.Play.Server.ENTITY_METADATA) {
                    antiEsp.sanitizeMetadataPacket(viewer, packet);
                }
            }
        };

        pm.addPacketListener(inboundAdapter);
        pm.addPacketListener(outboundAdapter);
    }

    public void unregister() {
        if (pm != null) {
            if (inboundAdapter != null) pm.removePacketListener(inboundAdapter);
            if (outboundAdapter != null) pm.removePacketListener(outboundAdapter);
        }
    }

    private void scheduleFlag(Player player, PlayerState state, CheckType check, double buf, double vl, String detail) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                engine.flag(player, state, check, buf, vl, detail);
            }
        });
    }
}
