package net.celestianation.antifreecam.util;

public final class ChunkKeys {
    private ChunkKeys() {}

    public static long key(int chunkX, int chunkZ) {
        return (((long) chunkX) & 0xFFFFFFFFL) | ((((long) chunkZ) & 0xFFFFFFFFL) << 32);
    }

    public static int x(long key) {
        return (int) (key & 0xFFFFFFFFL);
    }

    public static int z(long key) {
        return (int) (key >>> 32);
    }
}
