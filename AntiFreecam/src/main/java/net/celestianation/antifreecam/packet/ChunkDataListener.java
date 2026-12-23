package net.celestianation.antifreecam.packet;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChunkData;
import net.celestianation.antifreecam.AntiFreecamPlugin;
import net.celestianation.antifreecam.config.MaskConfig;
import net.celestianation.antifreecam.masking.ChunkSectionMasker;
import net.celestianation.antifreecam.player.PlayerMaskState;
import net.celestianation.antifreecam.player.PlayerStateManager;
import net.celestianation.antifreecam.util.ChunkKeys;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * Intercepts every outgoing CHUNK_DATA packet. This is the ONLY place
 * blocks are actually rewritten. Whether a given chunk column is masked or
 * not for a given viewer is decided purely from PlayerMaskState (set by
 * PlayerStateManager from the player's real, server-side location) - never
 * from anything the client claims.
 *
 * FAIL-CLOSED: kalau pemilik packet belum bisa di-resolve jadi Player (paket chunk pertama
 * saat join/relog, PacketEvents belum meng-asosiasikan Player-nya), packet tetap di-mask
 * sebagai SURFACE. Dulu kasus ini lolos tanpa mask -> habis relog dunia asli kelihatan.
 * PlayerStateManager#onJoin mengirim ulang chunk-nya begitu zone player sudah diketahui.
 */
public final class ChunkDataListener extends PacketListenerAbstract {

    private final AntiFreecamPlugin plugin;
    private final PlayerStateManager stateManager;

    public ChunkDataListener(AntiFreecamPlugin plugin, PlayerStateManager stateManager) {
        super(PacketListenerPriority.NORMAL);
        this.plugin = plugin;
        this.stateManager = stateManager;
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (event.getPacketType() != PacketType.Play.Server.CHUNK_DATA) return;
        try {
            handle(event);
        } catch (Throwable t) {
            // FAIL-CLOSED: exception di listener berarti PacketEvents mengirim paket ASLI.
            // Untuk anti ESP itu kebocoran, jadi paket dibuang dan errornya dicatat.
            event.setCancelled(true);
            plugin.metrics().failClosedDrops.incrementAndGet();
            PlayerResolver.logFailure(plugin.getLogger(), "CHUNK_DATA", t);
        }
    }

    private void handle(PacketSendEvent event) {
        MaskConfig cfg = plugin.configManager().get();
        if (!cfg.enabled || !cfg.maskingEnabled) return;
        plugin.metrics().chunkPacketsSeen.incrementAndGet();

        Player player = PlayerResolver.resolve(event);
        UUID uuid = PlayerResolver.uuidOf(event);

        WrapperPlayServerChunkData chunkData;
        PlayerMaskState st;
        int minY;
        if (player != null) {
            st = stateManager.state(player);
            World world = player.getWorld();
            // Check live world FIRST so spawn -> world /rtp packets are NEVER leaked
            // by a stale cached exempt flag from the previous disabled world.
            if (stateManager.isDisabledWorld(world, cfg)) { st.clearSent(); return; }
            if (stateManager.isPlayerExempt(player)) { st.clearSent(); return; }
            minY = world.getMinHeight();
            // Parse packet only AFTER fast-path disabled-world/exempt checks pass.
            chunkData = new WrapperPlayServerChunkData(event);
        } else {
            // Belum ada Player: perlakukan sebagai SURFACE (fail-closed) dan catat untuk resync saat join.
            st = uuid == null ? null : stateManager.peekState(uuid);
            if (st == null) {
                st = new PlayerMaskState();
                if (uuid != null) stateManager.noteEarlyPacket(uuid);
            } else if (st.isPlayerExemptCached()) {
                return;
            }
            chunkData = new WrapperPlayServerChunkData(event);
            // Dunia tujuan belum diketahui: cocokkan dari jumlah section paket (tinggi dunia),
            // supaya minY tidak salah kalau world pertama punya tinggi berbeda.
            int sectionCount = chunkData.getColumn().getChunks() != null
                    ? chunkData.getColumn().getChunks().length : -1;
            World guess = null;
            boolean matchedDisabled = false;
            for (World w : Bukkit.getWorlds()) {
                if (((w.getMaxHeight() - w.getMinHeight()) >> 4) != sectionCount) continue;
                if (stateManager.isDisabledWorld(w, cfg)) {
                    matchedDisabled = true;
                    continue;
                }
                if (guess == null) guess = w;
            }
            if (guess == null && matchedDisabled) return; // hanya world nonaktif (Nether/End) yang cocok
            if (guess == null && !Bukkit.getWorlds().isEmpty()) guess = Bukkit.getWorlds().get(0);
            minY = guess != null ? guess.getMinHeight() : -64;
        }

        int chunkX = chunkData.getColumn().getX();
        int chunkZ = chunkData.getColumn().getZ();
        long key = ChunkKeys.key(chunkX, chunkZ);

        // Satu-satunya sumber kebenaran: set chunk yang sudah di-unmask untuk player ini
        // (set ini dikosongkan saat balik ke SURFACE, diisi saat UNDERGROUND).
        boolean shouldBeUnmasked = st.isChunkUnmasked(key);

        // Mask ATAS hanya berlaku selama player UNDERGROUND (berlaku juga untuk chunk jauh
        // yang di luar radius unmask, karena chunk itu tetap kelihatan dari freecam).
        boolean maskUpper = cfg.upperEnabled && st.getZone() == PlayerMaskState.Zone.UNDERGROUND;

        // LAYER UNMASK: chunk asli hanya asli di layer vertikal sekitar player. Chunk yang belum
        // di-unmask tidak punya layer asli (bandMin > bandMax). Band dibaca sebagai SATU snapshot
        // supaya tidak pernah dapat min band baru dengan max band lama saat band bergeser.
        PlayerMaskState.Band band = st.getBand();
        int bandMin = shouldBeUnmasked ? band.minSec() : 1;
        int bandMax = shouldBeUnmasked ? band.maxSec() : 0;
        boolean fullyReal = shouldBeUnmasked && band.minSec() == Integer.MIN_VALUE;
        boolean espOn = cfg.antiEspEnabled && !cfg.antiEspBlocks.isEmpty();

        // Catat apa yang dikirim ke client (dipakai rekonsiliasi untuk menangkap chunk yang nyangkut fake).
        if (player != null) {
            st.recordSent(key, new PlayerMaskState.Sig(shouldBeUnmasked, maskUpper,
                    shouldBeUnmasked ? band.minSec() : 1, shouldBeUnmasked ? band.maxSec() : 0));
        }

        if (fullyReal && !espOn && !maskUpper) {
            // Real terrain - do not touch the packet.
            if (player != null) st.setEnclosedCells(key, null);
            return;
        }

        ChunkSectionMasker m = plugin.masker(minY);
        double vx = Double.NaN, vy = Double.NaN, vz = Double.NaN;
        if (player != null) {
            org.bukkit.Location loc = player.getLocation();
            vx = loc.getX(); vy = loc.getY(); vz = loc.getZ();
        }
        java.util.Set<Long> espReplaced = java.util.Collections.emptySet();
        java.util.Set<Long> enclosedCells = java.util.Collections.emptySet();
        if (!fullyReal || espOn) {
            // mask bawah di luar layer asli + anti ESP storage/spawner yang jauh (juga di layer asli)
            // + rongga ketutup tembok di layer asli tetap di-fill fake.
            ChunkSectionMasker.MaskResult res = m.maskColumn(chunkData, vx, vy, vz, bandMin, bandMax);
            espReplaced = res.espReplaced;
            enclosedCells = res.enclosedCells;
            if (!fullyReal) m.maskLight(chunkData, bandMin, bandMax); // light payload ikut, jangan bocor
            if (!enclosedCells.isEmpty()) m.maskEnclosedLight(chunkData, enclosedCells);
        }
        // Catat rongga tertutup yang di-fill fake di paket ini (kosong = hapus catatan lama), supaya
        // thread utama bisa tahu kapan player sudah tersambung ke rongga itu dan chunk-nya dibuka.
        if (player != null) st.setEnclosedCells(key, enclosedCells);
        if (espOn && player != null && !Double.isNaN(vx)) {
            // Storage di chunk ini kembali fake di client: reveal lama tidak berlaku lagi, dan
            // thread utama diminta menghitung ulang mana yang kelihatan/dekat.
            st.clearRevealedInChunk(chunkX, chunkZ);
            stateManager.requestReveal(player);
        }
        if (maskUpper) {
            m.maskUpper(chunkData);                       // mask atas (blok >= upperStartY)
            m.maskUpperLight(chunkData);                  // block light di atas ikut digelapkan
            st.markUpperMasked(key);
        }
        // Block entity ikut menempel di paket chunk (chest/spawner/sign), bukan cuma di
        // BLOCK_ENTITY_DATA yang sudah di-cancel listener lain.
        m.maskBlockEntities(chunkData, true, maskUpper, vx, vy, vz, bandMin, bandMax, espReplaced, enclosedCells);
        plugin.metrics().chunkPacketsMasked.incrementAndGet();
        event.markForReEncode(true); // make PacketEvents re-write the modified packet
    }
}
