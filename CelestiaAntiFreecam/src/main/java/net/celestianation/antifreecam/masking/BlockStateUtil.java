package net.celestianation.antifreecam.masking;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import com.github.retrooper.packetevents.protocol.world.states.type.StateType;
import com.github.retrooper.packetevents.protocol.world.states.type.StateTypes;
import org.bukkit.Material;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thin wrapper around the PacketEvents block-state API.
 *
 * NOTE ON API DRIFT: PacketEvents' exact method names on
 * WrappedBlockState/BaseChunk have shifted a little between minor
 * releases (2.x). This class exists so that if `mvn package` fails to
 * resolve a method here after you bump packetevents.version, this is the
 * ONE place you need to fix - nothing else in the plugin talks to
 * WrappedBlockState directly. Check https://javadocs.packetevents.com for
 * your exact version if that happens.
 */
public final class BlockStateUtil {

    private BlockStateUtil() {}

    private static final Map<Material, Integer> GLOBAL_ID_CACHE = new ConcurrentHashMap<>();

    /** The client version to encode/decode global block-state ids for. */
    public static ClientVersion serverVersion() {
        return PacketEvents.getAPI().getServerManager().getVersion().toClientVersion();
    }

    /** Resolves a Bukkit Material to a PacketEvents StateType (default/base state). */
    public static StateType stateTypeFor(Material material) {
        StateType type = StateTypes.getByName(material.getKey().getKey());
        if (type == null) {
            throw new IllegalArgumentException("Unknown block for PacketEvents: " + material);
        }
        return type;
    }

    /** StateType per Material, di-cache (dipakai jalur hot BLOCK_CHANGE). */
    private static final Map<Material, StateType> TYPE_CACHE = new ConcurrentHashMap<>();
    /** Global id -> Material. Diisi malas; tidak perlu diubah lagi setelah penuh. */
    private static final Map<Integer, Material> MATERIAL_BY_ID = new ConcurrentHashMap<>();

    /** StateType untuk material, atau null kalau tidak dikenal. */
    public static StateType typeOrNull(Material material) {
        return TYPE_CACHE.computeIfAbsent(material, m -> StateTypes.getByName(m.getKey().getKey()));
    }

    /** Material dari global id. Null kalau id dikenal tapi materinya bukan blok bukkit. */
    public static Material materialForGlobalId(int globalId) {
        Material m = MATERIAL_BY_ID.get(globalId);
        if (m != null) return m;
        StateType type = WrappedBlockState.getByGlobalId(globalId).getType();
        if (type == null) return null;
        m = Material.matchMaterial(type.getName().toString());
        if (m != null) MATERIAL_BY_ID.put(globalId, m);
        return m;
    }

    /** Global ids untuk AIR / CAVE_AIR / VOID_AIR (blok yang TIDAK diganti oleh mask atas). */
    public static int[] airIds() {
        return new int[]{
                WrappedBlockState.getDefaultState(StateTypes.AIR).getGlobalId(),
                WrappedBlockState.getDefaultState(StateTypes.CAVE_AIR).getGlobalId(),
                WrappedBlockState.getDefaultState(StateTypes.VOID_AIR).getGlobalId()
        };
    }

    /**
     * Baca global id blok di satu section. Kalau compile gagal di baris ini setelah ganti versi
     * PacketEvents, ini SATU-SATUNYA tempat yang perlu disesuaikan untuk mask atas
     * (alternatif: section.get(version, x, y, z).getGlobalId()).
     */
    public static int rawId(com.github.retrooper.packetevents.protocol.world.chunk.BaseChunk section, int x, int y, int z) {
        return section.getBlockId(x, y, z);
    }

    /** Global palette id for the given material's default state, on this server's version. Cached. */
    public static int globalIdFor(Material material) {
        return GLOBAL_ID_CACHE.computeIfAbsent(material, m -> {
            StateType type = stateTypeFor(m);
            WrappedBlockState state = WrappedBlockState.getDefaultState(type);
            return state.getGlobalId();
        });
    }

    /**
     * Blok yang bisa DILIHAT TEMBUS walau solid: kaca (semua warna, tinted), panel kaca, dan
     * jeruji. Dipakai flood-fill ketertutupan dan raycast anti ESP supaya ruangan di balik
     * jendela kaca tidak diisi fake deepslate dan chest di balik kaca tetap kelihatan.
     */
    public static boolean isSeeThrough(Material m) {
        if (m == null) return false;
        String n = m.name();
        return n.endsWith("GLASS") || n.endsWith("GLASS_PANE") || n.endsWith("_BARS");
    }
}
