package net.celestianation.antifreecam.packet;

import com.github.retrooper.packetevents.event.PacketSendEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Logger;

/**
 * Resolve pemilik paket jadi Player Bukkit yang SUNGGUHAN, dengan aman.
 *
 * Saat join/relog PacketEvents bisa memberi objek "temporary" yang lolos `instanceof Player`
 * tapi melempar exception di getWorld()/getLocation(). Dulu itu bikin listener error dan paket
 * ASLI (tanpa mask) ikut terkirim. Di sini semua kasus seperti itu dianggap "belum ter-resolve"
 * (null) supaya pemanggil bisa fail-closed.
 */
final class PlayerResolver {

    private static final AtomicLong LAST_LOG = new AtomicLong();

    private PlayerResolver() {
    }

    static UUID uuidOf(PacketSendEvent event) {
        try {
            return event.getUser() != null ? event.getUser().getUUID() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Player online yang valid, atau null kalau belum bisa di-resolve (join/relog). */
    static Player resolve(PacketSendEvent event) {
        UUID uuid = uuidOf(event);
        Player p = uuid != null ? Bukkit.getPlayer(uuid) : null;
        if (p == null) {
            Object raw = event.getPlayer();
            if (raw instanceof Player rp && !isTemporary(rp)) p = rp;
        }
        if (p == null) return null;
        try {
            if (!p.isOnline()) return null;
            p.getWorld(); // objek temporary melempar di sini
            return p;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * True kalau pemilik paket jelas-jelas player yang sedang join/relog (UUID diketahui tapi
     * belum ada Player online-nya). Paket sensitif ke player seperti ini dibuang: chunk
     * resync saat join mengirim keadaan yang benar.
     */
    static boolean isJoining(PacketSendEvent event) {
        UUID uuid = uuidOf(event);
        return uuid != null && Bukkit.getPlayer(uuid) == null;
    }

    /** Log error listener maksimal sekali per 10 detik supaya console tidak banjir. */
    static void logFailure(Logger log, String where, Throwable t) {
        long now = System.currentTimeMillis();
        long last = LAST_LOG.get();
        if (now - last < 10_000L || !LAST_LOG.compareAndSet(last, now)) return;
        log.warning("[fail-closed] " + where + ": " + t + " - paket dibuang, bukan dikirim asli.");
    }

    private static boolean isTemporary(Object o) {
        return o.getClass().getSimpleName().contains("Temporary");
    }
}
