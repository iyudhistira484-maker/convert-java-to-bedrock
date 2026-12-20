package net.celestiaearth.celestiaui.util;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CooldownManager {
    private final Map<UUID, Long> lastActionMs = new ConcurrentHashMap<>();

    public boolean tryAcquire(UUID uuid, long cooldownMs) {
        long now = System.currentTimeMillis();
        Long prev = lastActionMs.get(uuid);
        if (prev != null && (now - prev) < cooldownMs) {
            return false;
        }
        lastActionMs.put(uuid, now);
        return true;
    }

    public void remove(UUID uuid) {
        lastActionMs.remove(uuid);
    }

    public void clear() {
        lastActionMs.clear();
    }
}
