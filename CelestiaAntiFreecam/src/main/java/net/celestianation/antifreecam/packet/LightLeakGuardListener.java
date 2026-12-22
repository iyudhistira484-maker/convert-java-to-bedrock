package net.celestianation.antifreecam.packet;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateLight;
import net.celestianation.antifreecam.CelestiaAntiFreecamPlugin;
import net.celestianation.antifreecam.config.MaskConfig;
import net.celestianation.antifreecam.masking.LightMasker;
import net.celestianation.antifreecam.player.PlayerMaskState;
import net.celestianation.antifreecam.player.PlayerStateManager;
import net.celestianation.antifreecam.util.ChunkKeys;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * UPDATE_LIGHT adalah jalur kedua light sampai ke client (chunk data yang pertama).
 * Kalau tidak difilter, satu update dari torch/lava di area mask tetap mengirim
 * cahaya asli dan mod Light Debug bisa melihatnya.
 */
public final class LightLeakGuardListener extends PacketListenerAbstract {

    private final CelestiaAntiFreecamPlugin plugin;
    private final PlayerStateManager stateManager;

    public LightLeakGuardListener(CelestiaAntiFreecamPlugin plugin, PlayerStateManager stateManager) {
        super(PacketListenerPriority.NORMAL);
        this.plugin = plugin;
        this.stateManager = stateManager;
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (event.getPacketType() != PacketType.Play.Server.UPDATE_LIGHT) return;
        try {
            handle(event);
        } catch (Throwable t) {
            // FAIL-CLOSED: exception berarti light ASLI ikut terkirim.
            event.setCancelled(true);
            plugin.metrics().failClosedDrops.incrementAndGet();
            PlayerResolver.logFailure(plugin.getLogger(), "UPDATE_LIGHT", t);
        }
    }

    private void handle(PacketSendEvent event) {
        MaskConfig cfg = plugin.configManager().get();
        if (!cfg.enabled || !cfg.maskingEnabled || !cfg.maskLight) return;

        Player player = PlayerResolver.resolve(event);
        if (player == null) {
            // Join/relog: light dikirim lewat chunk data (sudah di-mask). Update terpisah dibuang.
            if (PlayerResolver.isJoining(event)) event.setCancelled(true);
            return;
        }
        if (stateManager.isExempt(player)) return;
        World world = player.getWorld();
        if (stateManager.isDisabledWorld(world, cfg)) return;

        PlayerMaskState st = stateManager.state(player);
        WrapperPlayServerUpdateLight wrapper = new WrapperPlayServerUpdateLight(event);
        int sectionCount = (world.getMaxHeight() - world.getMinHeight()) >> 4;
        int minSectionY = world.getMinHeight() >> 4;
        boolean changed = false;

        long chunkKey = ChunkKeys.key(wrapper.getX(), wrapper.getZ());
        boolean unmasked = st.isChunkUnmasked(chunkKey);
        PlayerMaskState.Band band = st.getBand(); // satu snapshot, bukan dua volatile terpisah
        int bandMin = unmasked ? band.minSec() : 1;
        int bandMax = unmasked ? band.maxSec() : 0;
        if (!(unmasked && band.minSec() == Integer.MIN_VALUE)) {
            LightMasker.maskSections(wrapper.getLightData(), sectionCount, minSectionY, cfg.hideBelowY, bandMin, bandMax);
            changed = true;
        }
        // Rongga tertutup: blok di dalamnya sudah fake, jadi light yang menyala di sana
        // (torch/lampu/redstone) juga harus digelapkan - maskSections sengaja melewati band asli.
        java.util.Set<Long> enclosed = st.getEnclosedCells(chunkKey);
        if (enclosed != null && !enclosed.isEmpty()) {
            LightMasker.maskCells(wrapper.getLightData(), sectionCount, minSectionY, enclosed);
            changed = true;
        }
        // Mask ATAS: viewer underground, block light di atas upperStartY ikut digelapkan.
        if (cfg.upperEnabled && cfg.maskUpperLight && st.getZone() == PlayerMaskState.Zone.UNDERGROUND) {
            LightMasker.maskBlockLightAbove(wrapper.getLightData(), sectionCount, minSectionY, cfg.upperStartY());
            changed = true;
        }
        if (changed) {
            plugin.metrics().lightPacketsMasked.incrementAndGet();
            event.markForReEncode(true);
        }
    }
}
