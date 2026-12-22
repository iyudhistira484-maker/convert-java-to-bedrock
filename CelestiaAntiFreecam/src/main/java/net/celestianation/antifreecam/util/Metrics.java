package net.celestianation.antifreecam.util;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Lightweight lock-free counters exposed via /cafc stats.
 */
public final class Metrics {

    public final AtomicLong chunkPacketsSeen = new AtomicLong();
    public final AtomicLong chunkPacketsMasked = new AtomicLong();
    public final AtomicLong blockPacketsGuarded = new AtomicLong();
    public final AtomicLong lightPacketsMasked = new AtomicLong();
    public final AtomicLong failClosedDrops = new AtomicLong();
    public final AtomicLong playersHiddenEvents = new AtomicLong();
    public final AtomicLong playersShownEvents = new AtomicLong();

    public void reset() {
        chunkPacketsSeen.set(0);
        chunkPacketsMasked.set(0);
        blockPacketsGuarded.set(0);
        lightPacketsMasked.set(0);
        failClosedDrops.set(0);
        playersHiddenEvents.set(0);
        playersShownEvents.set(0);
    }
}
