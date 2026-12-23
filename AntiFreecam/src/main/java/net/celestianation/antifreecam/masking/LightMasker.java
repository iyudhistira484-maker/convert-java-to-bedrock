package net.celestianation.antifreecam.masking;

import com.github.retrooper.packetevents.protocol.world.chunk.LightData;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

/**
 * Menyaring light payload (sky & block light) di paket CHUNK_DATA / UPDATE_LIGHT.
 *
 * Kenapa perlu: block state dan light dikirim terpisah. ChunkSectionMasker mengganti
 * blok jadi stone/deepslate palsu, tapi array light tetap berasal dari dunia asli -
 * jadi torch, lava, chest, spawner, atau cahaya langit di base bawah tanah masih
 * "kelihatan" lewat mod seperti Light Debug / Player Bypass (mereka membaca light
 * engine client, bukan blok).
 *
 * Hasil filter sengaja meniru kondisi alami:
 *   - section yang seluruhnya di-mask -> masuk empty mask (gelap total), BUKAN
 *     payload nol semua: payload nol yang tetap hadir justru fingerprint yang
 *     dicari mod bypass ("ZEROED_PRESENT").
 *   - section batas (sebagian di bawah garis mask) -> hanya nibble di bawah garis
 *     yang digelapkan; bagian asli di atasnya tetap terang.
 */
public final class LightMasker {

    private LightMasker() {
    }

    /**
     * Berapa layer blok (0..16) dari dasar section yang harus digelapkan.
     * 0 = section seluruhnya di atas garis mask, jangan disentuh.
     */
    public static int darkLayers(int sectionIndex, int minSectionY, int hideBelowY) {
        int sectionBaseY = (minSectionY + sectionIndex) * 16;
        if (sectionBaseY >= hideBelowY) return 0;
        return Math.min(16, hideBelowY - sectionBaseY);
    }

    /**
     * Mask sky light + block light; section yang index dunianya ada di [bandMin, bandMax] (layer unmask
     * asli) tidak disentuh. bandMin > bandMax = tidak ada layer asli (semuanya di-mask).
     */
    public static void maskSections(LightData light, int sectionCount, int minSectionY, int hideBelowY,
                                    int bandMin, int bandMax) {
        if (light == null || sectionCount <= 0) return;
        rewrite(light, true, sectionCount, minSectionY, hideBelowY, bandMin, bandMax);
        rewrite(light, false, sectionCount, minSectionY, hideBelowY, bandMin, bandMax);
    }

    /**
     * Gelapkan HANYA sel-sel tertentu (rongga tertutup yang sudah di-fill fake di layer asli).
     * Key sama seperti MaskResult: ((worldY+2048)<<8) | (localX<<4) | localZ.
     * Section yang payload-nya jadi nol semua dipindah ke empty mask (bukan ZEROED_PRESENT).
     */
    public static void maskCells(LightData light, int sectionCount, int minSectionY,
                                 java.util.Set<Long> cells) {
        if (light == null || sectionCount <= 0 || cells == null || cells.isEmpty()) return;
        java.util.Map<Integer, List<int[]>> bySection = new java.util.HashMap<>();
        for (long k : cells) {
            int wy = (int) (k >> 8) - 2048;
            int bit = (wy >> 4) - minSectionY + 1;
            if (bit < 1 || bit > sectionCount) continue;
            bySection.computeIfAbsent(bit, b -> new ArrayList<>())
                    .add(new int[]{(int) ((k >> 4) & 0xF), (int) (k & 0xF), wy & 15});
        }
        if (bySection.isEmpty()) return;
        maskCellsTrack(light, true, bySection);
        maskCellsTrack(light, false, bySection);
    }

    private static void maskCellsTrack(LightData light, boolean sky,
                                       java.util.Map<Integer, List<int[]>> bySection) {
        BitSet mask = sky ? light.getSkyLightMask() : light.getBlockLightMask();
        if (mask == null) return;
        BitSet empty = sky ? light.getEmptySkyLightMask() : light.getEmptyBlockLightMask();
        byte[][] payloads = sky ? light.getSkyLightArray() : light.getBlockLightArray();

        BitSet newMask = new BitSet();
        BitSet newEmpty = empty == null ? new BitSet() : (BitSet) empty.clone();
        List<byte[]> out = new ArrayList<>();
        boolean touched = false;

        int payloadIndex = 0;
        for (int bit = mask.nextSetBit(0); bit >= 0; bit = mask.nextSetBit(bit + 1)) {
            byte[] payload = payloads != null && payloadIndex < payloads.length ? payloads[payloadIndex] : null;
            payloadIndex++;
            List<int[]> secs = bySection.get(bit);
            if (secs == null) {
                if (payload == null) {
                    newEmpty.set(bit);
                } else {
                    newMask.set(bit);
                    newEmpty.clear(bit);
                    out.add(payload);
                }
                continue;
            }
            touched = true;
            if (payload == null || payload.length != 2048) {
                newEmpty.set(bit);
                continue;
            }
            byte[] copy = payload.clone();
            for (int[] c : secs) {
                int idx = (c[2] << 8) | (c[1] << 4) | c[0];
                int bi = idx >> 1;
                if ((idx & 1) == 0) copy[bi] &= (byte) 0xF0;
                else copy[bi] &= 0x0F;
            }
            if (allZero(copy)) {
                newEmpty.set(bit);
            } else {
                newMask.set(bit);
                newEmpty.clear(bit);
                out.add(copy);
            }
        }
        if (!touched) return;

        byte[][] arr = out.toArray(new byte[0][]);
        if (sky) {
            light.setSkyLightMask(newMask);
            light.setEmptySkyLightMask(newEmpty);
            light.setSkyLightArray(arr);
            light.setSkyLightCount(arr.length);
        } else {
            light.setBlockLightMask(newMask);
            light.setEmptyBlockLightMask(newEmpty);
            light.setBlockLightArray(arr);
            light.setBlockLightCount(arr.length);
        }
    }

    private static int darkLayersBand(int sectionIndex, int minSectionY, int hideBelowY, int bandMin, int bandMax) {
        int sec = minSectionY + sectionIndex;
        if (sec >= bandMin && sec <= bandMax) return 0;
        return darkLayers(sectionIndex, minSectionY, hideBelowY);
    }

    /**
     * MASK ATAS (viewer underground): gelapkan BLOCK light mulai dari Y = startY ke atas.
     * Sky light tidak disentuh (langit tetap terang), tapi cahaya torch/lava/lampu base di
     * permukaan tidak lagi terbaca Light ESP / Player Bypass. Section yang jadi gelap total
     * masuk empty mask (bukan payload nol), sama seperti mask bawah.
     */
    public static void maskBlockLightAbove(LightData light, int sectionCount, int minSectionY, int startY) {
        if (light == null || sectionCount <= 0) return;
        BitSet mask = light.getBlockLightMask();
        if (mask == null) return;
        BitSet empty = light.getEmptyBlockLightMask();
        byte[][] payloads = light.getBlockLightArray();

        BitSet newMask = new BitSet();
        BitSet newEmpty = empty == null ? new BitSet() : (BitSet) empty.clone();
        List<byte[]> out = new ArrayList<>();
        boolean touched = false;

        int payloadIndex = 0;
        for (int bit = mask.nextSetBit(0); bit >= 0; bit = mask.nextSetBit(bit + 1)) {
            byte[] payload = payloads != null && payloadIndex < payloads.length ? payloads[payloadIndex] : null;
            payloadIndex++;

            if (payload == null) {
                newEmpty.set(bit);
                touched = true;
                continue;
            }
            if (bit < 1 || bit > sectionCount) { // section di luar dunia: biarkan
                newMask.set(bit);
                newEmpty.clear(bit);
                out.add(payload);
                continue;
            }
            int sectionBaseY = (minSectionY + bit - 1) * 16;
            int keep = Math.max(0, Math.min(16, startY - sectionBaseY)); // layer di bawah startY dipertahankan
            if (keep >= 16 || payload.length != 2048) {
                newMask.set(bit);
                newEmpty.clear(bit);
                out.add(payload);
                continue;
            }
            touched = true;
            byte[] copy = payload.clone();
            darkenRange(copy, keep, 16);
            if (allZero(copy)) {
                newEmpty.set(bit);
            } else {
                newMask.set(bit);
                newEmpty.clear(bit);
                out.add(copy);
            }
        }
        if (!touched) return;

        byte[][] arr = out.toArray(new byte[0][]);
        light.setBlockLightMask(newMask);
        light.setEmptyBlockLightMask(newEmpty);
        light.setBlockLightArray(arr);
        light.setBlockLightCount(arr.length);
    }

    private static void rewrite(LightData light, boolean sky, int sectionCount, int minSectionY, int hideBelowY,
                                int bandMin, int bandMax) {
        BitSet mask = sky ? light.getSkyLightMask() : light.getBlockLightMask();
        if (mask == null) return;
        BitSet empty = sky ? light.getEmptySkyLightMask() : light.getEmptyBlockLightMask();
        byte[][] payloads = sky ? light.getSkyLightArray() : light.getBlockLightArray();

        BitSet newMask = new BitSet();
        BitSet newEmpty = empty == null ? new BitSet() : (BitSet) empty.clone();
        List<byte[]> out = new ArrayList<>();

        int payloadIndex = 0;
        for (int bit = mask.nextSetBit(0); bit >= 0; bit = mask.nextSetBit(bit + 1)) {
            byte[] payload = payloads != null && payloadIndex < payloads.length ? payloads[payloadIndex] : null;
            payloadIndex++;

            int layers = (bit >= 1 && bit <= sectionCount)
                    ? darkLayersBand(bit - 1, minSectionY, hideBelowY, bandMin, bandMax)
                    : 0;

            if (payload == null) {
                // Mask bit tanpa payload = paket rusak; empty lebih aman daripada null di array.
                newEmpty.set(bit);
                continue;
            }

            if (layers <= 0) {
                newMask.set(bit);
                newEmpty.clear(bit); // mask dan empty tidak boleh berisi bit yang sama
                out.add(payload);
                continue;
            }

            if (layers >= 16 || payload.length != 2048) {
                // Seluruh section gelap (atau payload tidak bisa diproses): pindah ke empty mask.
                newEmpty.set(bit);
                continue;
            }

            byte[] copy = payload.clone();
            darken(copy, layers);
            if (allZero(copy)) {
                // Setelah digelapkan ternyata nol semua -> empty mask, bukan payload nol.
                newEmpty.set(bit);
            } else {
                newMask.set(bit);
                out.add(copy);
            }
        }

        // Section yang di-mask tapi tidak punya payload light sama sekali: paksa empty,
        // supaya light lama (dari world asli) tidak tersisa di client.
        for (int si = 0; si < sectionCount; si++) {
            int bit = si + 1;
            if (mask.get(bit)) continue; // sudah diproses di atas
            if (darkLayersBand(si, minSectionY, hideBelowY, bandMin, bandMax) >= 16) newEmpty.set(bit);
        }

        byte[][] arr = out.toArray(new byte[0][]);
        if (sky) {
            light.setSkyLightMask(newMask);
            light.setEmptySkyLightMask(newEmpty);
            light.setSkyLightArray(arr);
            light.setSkyLightCount(arr.length);
        } else {
            light.setBlockLightMask(newMask);
            light.setEmptyBlockLightMask(newEmpty);
            light.setBlockLightArray(arr);
            light.setBlockLightCount(arr.length);
        }
    }

    /** Index nibble vanilla: (y << 8) | (z << 4) | x. Layer 0 = dasar section. */
    private static void darken(byte[] payload, int layers) {
        darkenRange(payload, 0, layers);
    }

    /** Gelapkan layer [fromLayer, toLayer) (0..16) dari satu payload nibble 2048 byte. */
    private static void darkenRange(byte[] payload, int fromLayer, int toLayer) {
        for (int y = Math.max(0, fromLayer); y < Math.min(16, toLayer); y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    int idx = (y << 8) | (z << 4) | x;
                    int bi = idx >> 1;
                    if ((idx & 1) == 0) {
                        payload[bi] &= (byte) 0xF0; // nibble rendah = 0
                    } else {
                        payload[bi] &= 0x0F;        // nibble tinggi = 0
                    }
                }
            }
        }
    }

    private static boolean allZero(byte[] data) {
        for (byte b : data) if (b != 0) return false;
        return true;
    }
}
