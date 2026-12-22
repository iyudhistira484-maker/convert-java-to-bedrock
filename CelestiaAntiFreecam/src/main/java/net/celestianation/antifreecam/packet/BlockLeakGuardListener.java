package net.celestianation.antifreecam.packet;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBlockChange;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBlockEntityData;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerMultiBlockChange;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerMultiBlockChange.EncodedBlock;
import net.celestianation.antifreecam.CelestiaAntiFreecamPlugin;
import net.celestianation.antifreecam.config.MaskConfig;
import net.celestianation.antifreecam.masking.BlockStateUtil;
import net.celestianation.antifreecam.masking.ChunkSectionMasker;
import net.celestianation.antifreecam.player.PlayerMaskState;
import net.celestianation.antifreecam.player.PlayerStateManager;
import net.celestianation.antifreecam.util.ChunkKeys;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Chunk data isn't the only packet that can leak underground info:
 *   - BLOCK_CHANGE / MULTI_BLOCK_CHANGE fire on every block update (mining,
 *     pistons, redstone, water flow...) and carry the REAL block state.
 *   - BLOCK_ENTITY_DATA carries chest/furnace/sign/spawner NBT.
 * If the affected column is one we're currently masking for this viewer,
 * we either cancel the packet or rewrite it to the fake block, so a masked
 * area never gets a "real" block poked into it via a side channel.
 *
 * ANTI ESP: storage/spawner (chest, shulker, spawner...) yang dekat viewer
 * dibiarkan asli supaya bisa dipakai; yang jauh ditulis ulang jadi fake
 * deepslate/stone yang sama dengan terrain mask.
 */
public final class BlockLeakGuardListener extends PacketListenerAbstract {

    private final CelestiaAntiFreecamPlugin plugin;
    private final PlayerStateManager stateManager;

    public BlockLeakGuardListener(CelestiaAntiFreecamPlugin plugin, PlayerStateManager stateManager) {
        super(PacketListenerPriority.NORMAL);
        this.plugin = plugin;
        this.stateManager = stateManager;
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        // This runs for EVERY outgoing packet - bail out on irrelevant ones first.
        var type = event.getPacketType();
        if (type != PacketType.Play.Server.BLOCK_CHANGE
                && type != PacketType.Play.Server.MULTI_BLOCK_CHANGE
                && type != PacketType.Play.Server.BLOCK_ENTITY_DATA) {
            return;
        }
        try {
            handle(event, type);
        } catch (Throwable t) {
            // FAIL-CLOSED: exception berarti PacketEvents mengirim blok/block entity ASLI.
            event.setCancelled(true);
            plugin.metrics().failClosedDrops.incrementAndGet();
            PlayerResolver.logFailure(plugin.getLogger(), "BLOCK_CHANGE/BLOCK_ENTITY", t);
        }
    }

    private void handle(PacketSendEvent event, com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon type) {
        MaskConfig cfg = plugin.configManager().get();
        if (!cfg.enabled || !cfg.maskingEnabled) return;

        Player player = PlayerResolver.resolve(event);
        if (player == null) {
            // Player sedang join/relog dan belum ter-resolve: jangan kirim blok asli lewat jalur
            // samping. Chunk resync saat join mengirim keadaan yang benar.
            if (PlayerResolver.isJoining(event)) event.setCancelled(true);
            return;
        }
        if (stateManager.isExempt(player)) return;
        World world = player.getWorld();
        if (stateManager.isDisabledWorld(world, cfg)) return;

        PlayerMaskState st = stateManager.state(player);
        ChunkSectionMasker masker = plugin.masker(world.getMinHeight());
        Location viewer = player.getLocation();

        if (type == PacketType.Play.Server.BLOCK_CHANGE) {
            WrapperPlayServerBlockChange wrapper = new WrapperPlayServerBlockChange(event);
            Vector3i pos = wrapper.getBlockPosition();
            if (mustMask(st, cfg, pos.getX() >> 4, pos.getZ() >> 4, pos.getY())) {
                Material real = BlockStateUtil.materialForGlobalId(wrapper.getBlockState().getGlobalId());
                if (isAntiEsp(cfg, real) && revealedNow(cfg, st, viewer, pos.getX(), pos.getY(), pos.getZ())) {
                    return; // dekat: biarkan asli (chest bisa dilihat/dibuka)
                }
                if (isFar(viewer, pos.getX(), pos.getY(), pos.getZ(), cfg)) {
                    // Jauh: client sudah punya blok fake yang sama. Dibuang, bukan ditulis ulang,
                    // supaya aktivitas di area mask tidak bocor sebagai block update.
                    plugin.metrics().blockPacketsGuarded.incrementAndGet();
                    event.setCancelled(true);
                    return;
                }
                Material fake = isAntiEsp(cfg, real)
                        ? masker.antiEspFakeAt(pos.getX(), pos.getY(), pos.getZ())
                        : masker.lowerMaterialAt(pos.getX(), pos.getY(), pos.getZ());
                wrapper.setBlockState(WrappedBlockState.getDefaultState(BlockStateUtil.stateTypeFor(fake)));
                plugin.metrics().blockPacketsGuarded.incrementAndGet();
                event.markForReEncode(true);
            } else if (mustMaskUpper(st, cfg, pos.getY())) {
                // Update blok di area atas saat viewer underground: jangan dikirim sama sekali
                // (kalau dikirim, ada blok "nyala/hilang" yang bocorin aktivitas di atas).
                event.setCancelled(true);
            } else {
                if (isEnclosedFar(cfg, st, viewer, pos.getX(), pos.getY(), pos.getZ())) {
                    // Rongga tertutup di layer asli: client sudah punya fake di situ. Update asli
                    // (pintu, piston, redstone, air, blok digali) akan menimpanya -> dibuang.
                    event.setCancelled(true);
                    return;
                }
                Material real = BlockStateUtil.materialForGlobalId(wrapper.getBlockState().getGlobalId());
                if (antiEspInRealLayer(cfg, st, viewer, real, pos.getX(), pos.getY(), pos.getZ())) {
                    Material fake = masker.lowerMaterialAt(pos.getX(), pos.getY(), pos.getZ());
                    wrapper.setBlockState(WrappedBlockState.getDefaultState(BlockStateUtil.stateTypeFor(fake)));
                    event.markForReEncode(true);
                }
            }
            return;
        }

        if (type == PacketType.Play.Server.MULTI_BLOCK_CHANGE) {
            WrapperPlayServerMultiBlockChange wrapper = new WrapperPlayServerMultiBlockChange(event);
            EncodedBlock[] blocks = wrapper.getBlocks();
            if (blocks == null || blocks.length == 0) return;

            ClientVersion version = BlockStateUtil.serverVersion();
            List<EncodedBlock> keep = new ArrayList<>(blocks.length);
            boolean changed = false;

            for (EncodedBlock block : blocks) {
                int x = block.getX();
                int y = block.getY();
                int z = block.getZ();

                if (mustMask(st, cfg, x >> 4, z >> 4, y)) {
                    Material real = BlockStateUtil.materialForGlobalId(block.getBlockState(version).getGlobalId());
                    if (isAntiEsp(cfg, real) && revealedNow(cfg, st, viewer, x, y, z)) {
                        keep.add(block); // dekat: asli
                        continue;
                    }
                    if (isFar(viewer, x, y, z, cfg)) {
                        changed = true; // jauh: entry dibuang (client sudah punya blok fake yang sama)
                        continue;
                    }
                    Material fake = isAntiEsp(cfg, real)
                            ? masker.antiEspFakeAt(x, y, z)
                            : masker.lowerMaterialAt(x, y, z);
                    block.setBlockState(WrappedBlockState.getDefaultState(BlockStateUtil.stateTypeFor(fake)));
                    keep.add(block);
                    changed = true;
                } else if (mustMaskUpper(st, cfg, y)) {
                    changed = true; // entry area atas dibuang
                } else {
                    if (isEnclosedFar(cfg, st, viewer, x, y, z)) {
                        changed = true; // rongga tertutup: entry dibuang, client tetap fake
                        continue;
                    }
                    Material real = BlockStateUtil.materialForGlobalId(block.getBlockState(version).getGlobalId());
                    if (antiEspInRealLayer(cfg, st, viewer, real, x, y, z)) {
                        Material fake = masker.lowerMaterialAt(x, y, z);
                        block.setBlockState(WrappedBlockState.getDefaultState(BlockStateUtil.stateTypeFor(fake)));
                        changed = true;
                    }
                    keep.add(block);
                }
            }

            if (!changed) return;
            if (keep.isEmpty()) {
                event.setCancelled(true);
                return;
            }
            wrapper.setBlocks(keep.toArray(new EncodedBlock[0]));
            plugin.metrics().blockPacketsGuarded.incrementAndGet();
            event.markForReEncode(true);
            return;
        }

        // BLOCK_ENTITY_DATA
        if (!cfg.maskBlockEntities) return;
        WrapperPlayServerBlockEntityData wrapper = new WrapperPlayServerBlockEntityData(event);
        Vector3i pos = wrapper.getPosition();
        boolean lowerMasked = mustMask(st, cfg, pos.getX() >> 4, pos.getZ() >> 4, pos.getY());
        boolean upperMasked = mustMaskUpper(st, cfg, pos.getY());
        if (!lowerMasked && !upperMasked) {
            // Layer asli: sign tidak pernah disamar di paket chunk (teksnya harus tetap ada),
            // jadi datanya diteruskan seperti semula.
            if (isSign(wrapper)) return;
            // Block entity di bawah garis mask yang jauh dari viewer dibuang (blok
            // storage/spawner-nya sudah fake di client, jangan sampai muncul block entity hantu).
            if (cfg.antiEspEnabled && pos.getY() < cfg.antiEspMaxY
                    && !revealedNow(cfg, st, viewer, pos.getX(), pos.getY(), pos.getZ())) {
                event.setCancelled(true);
            }
            return;
        }
        // Dekat viewer: kirim, tapi hanya di mask bawah dan hanya kalau bloknya juga
        // ikut asli (radius sama), supaya tidak muncul block entity "hantu" di posisi
        // deepslate. Area mask atas tidak pernah di-reveal.
        if (lowerMasked && revealedNow(cfg, st, viewer, pos.getX(), pos.getY(), pos.getZ())) return;
        event.setCancelled(true);
    }

    /** Mask ATAS: viewer sedang UNDERGROUND dan blok ada di/atas upperStartY. */
    private boolean mustMaskUpper(PlayerMaskState st, MaskConfig cfg, int y) {
        return cfg.upperEnabled
                && y >= cfg.upperStartY()
                && st.getZone() == PlayerMaskState.Zone.UNDERGROUND;
    }

    /** Mask BAWAH: di bawah hideBelowY dan chunk ini belum di-unmask untuk player. */
    private boolean mustMask(PlayerMaskState st, MaskConfig cfg, int chunkX, int chunkZ, int y) {
        if (y >= cfg.hideBelowY) return false;
        // Belum di-unmask, atau di luar layer vertikal yang asli.
        return !st.isChunkUnmasked(ChunkKeys.key(chunkX, chunkZ)) || !st.isRealY(y);
    }

    /**
     * Layer asli tapi blok ini storage/spawner yang jauh dari viewer: di chunk paket client
     * punya fake, jadi perubahan blok ini harus ikut ditulis ulang jadi fake (bukan asli).
     */
    private boolean antiEspInRealLayer(MaskConfig cfg, PlayerMaskState st, Location viewer, Material real,
                                       int x, int y, int z) {
        return y < cfg.antiEspMaxY && isAntiEsp(cfg, real)
                && !revealedNow(cfg, st, viewer, x, y, z);
    }

    /**
     * Apakah storage/spawner di posisi ini sedang ditampilkan asli ke viewer. Mode lineOfSight:
     * hanya yang sedang ada di daftar reveal (dekat DAN kelihatan, dihitung thread utama).
     * Tanpa lineOfSight: cukup jarak.
     */
    private boolean revealedNow(MaskConfig cfg, PlayerMaskState st, Location viewer, int x, int y, int z) {
        if (cfg.antiEspLineOfSight) {
            return st.getRevealedStorage().contains(net.celestianation.antifreecam.util.BlockPosKey.key(x, y, z));
        }
        return within(viewer, x, y, z, cfg.antiEspRevealRadius);
    }

    /** Sign (papan nama): id block entity-nya berakhiran "sign" (sign / hanging_sign). */
    private static boolean isSign(WrapperPlayServerBlockEntityData wrapper) {
        try {
            var nbt = wrapper.getNBT();
            String id = nbt == null ? null : nbt.getStringTagValueOrNull("id");
            return id != null && id.endsWith("sign");
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Blok di rongga tertutup yang JAUH dari viewer: client sudah punya fake di situ, jadi
     * update aslinya harus dibuang. Dekat viewer dibiarkan supaya mining/redstone di sekitar
     * player tidak macet (chunk-nya juga akan dikirim ulang oleh releaseEnclosedNearby).
     */
    private static boolean isEnclosedFar(MaskConfig cfg, PlayerMaskState st, Location viewer, int x, int y, int z) {
        if (!cfg.enclosedEnabled) return false;
        if (within(viewer, x, y, z, cfg.antiEspRevealRadius)) return false;
        return st.isEnclosedCell(x, y, z);
    }

    private static boolean isAntiEsp(MaskConfig cfg, Material material) {
        return cfg.antiEspEnabled && material != null && cfg.antiEspBlocks.contains(material);
    }

    /** True kalau blok lebih jauh dari farBlockCancelDistance dari viewer (0 = fitur mati). */
    private static boolean isFar(Location viewer, int x, int y, int z, MaskConfig cfg) {
        if (cfg.farBlockCancelDistance <= 0) return false;
        return !within(viewer, x, y, z, cfg.farBlockCancelDistance);
    }

    /** Jarak ke tengah blok, bukan ke sudut chunk. */
    private static boolean within(Location viewer, int x, int y, int z, double radius) {
        if (radius <= 0) return false;
        double dx = viewer.getX() - (x + 0.5);
        double dy = viewer.getY() - (y + 0.5);
        double dz = viewer.getZ() - (z + 0.5);
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }
}
