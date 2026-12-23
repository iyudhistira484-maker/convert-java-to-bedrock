package net.celestianation.antifreecam.util;

/**
 * Pack satu posisi blok (x, y, z) ke long: x 26 bit, z 26 bit, y 12 bit.
 * Cukup untuk koordinat dunia Minecraft (x/z +/- 30 juta, y -2048..2047)
 * dan dipakai untuk set kecil posisi storage yang sedang di-reveal.
 */
public final class BlockPosKey {

    private BlockPosKey() {
    }

    public static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38)
                | ((long) (z & 0x3FFFFFF) << 12)
                | (y & 0xFFF);
    }

    public static int x(long key) {
        return signExtend26((int) (key >>> 38));
    }

    public static int z(long key) {
        return signExtend26((int) ((key >>> 12) & 0x3FFFFFF));
    }

    public static int y(long key) {
        int v = (int) (key & 0xFFF);
        return (v << 20) >> 20; // sign-extend 12 bit
    }

    private static int signExtend26(int v) {
        return (v << 6) >> 6;
    }
}
