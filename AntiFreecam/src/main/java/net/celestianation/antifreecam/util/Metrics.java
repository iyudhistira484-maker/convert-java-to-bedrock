package net.celestianation.antifreecam.util;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Lock-free runtime counters exposed via /af stats.
 */
public final class Metrics {

    public final AtomicLong chunkPacketsSeen = new AtomicLong();
    public final AtomicLong chunkPacketsMasked = new AtomicLong();
    public final AtomicLong blockPacketsGuarded = new AtomicLong();
    public final AtomicLong lightPacketsMasked = new AtomicLong();
    public final AtomicLong failClosedDrops = new AtomicLong();
    public final AtomicLong interactBlocked = new AtomicLong();
    public final AtomicLong breakPlaceBlocked = new AtomicLong();
    public final AtomicLong attackBlocked = new AtomicLong();

    public long totalActionsBlocked() {
        return interactBlocked.get() + breakPlaceBlocked.get() + attackBlocked.get();
    }
}
