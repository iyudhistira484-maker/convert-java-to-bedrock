package net.celestianation.celestiaac.data;

import net.celestianation.celestiaac.check.CheckType;
import org.bukkit.Location;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class PlayerState {
    private static final int MAX_HISTORY = 24;

    private final UUID uuid;
    private final String name;
    private final boolean bedrock;
    private final String deviceLabel;
    private final long joinTimeMs;

    private final Map<CheckType, Double> vls = new EnumMap<>(CheckType.class);
    private final Map<CheckType, Double> buffers = new EnumMap<>(CheckType.class);
    private final Map<CheckType, Long> lastFlagMs = new EnumMap<>(CheckType.class);
    private final Map<CheckType, Long> lastAlertMs = new EnumMap<>(CheckType.class);
    private final Deque<FlagEntry> recentFlags = new ArrayDeque<>(MAX_HISTORY);

    // Movement & teleport tracking
    private Location lastSafeLocation;
    private Location lastLocation;
    private boolean lastOnGround = true;
    private int airTicks;
    private int iceTicks;
    private int liquidTicks;
    private int climbableTicks;
    private int slimeTicks;
    private int webTicks;
    private int elytraTicks;
    private int flightGraceTicks;
    private int vehicleAirTicks;
    private long lastVelocityMs;
    private double lastVelocityY;
    private double lastVelocityH;
    private long lastTeleportMs;
    private long lastDamageMs;
    private long lastFireworkMs;
    private long lastRiptideMs;
    private long lastWindChargeMs;
    private double fallDistanceTracked;

    // Combat tracking
    private long lastAttackMs;
    private int lastAttackTick = -1;
    private UUID lastAttackTarget;
    private float lastYaw;
    private float lastPitch;
    private float lastDeltaYaw;
    private float lastDeltaPitch;
    private int rotationSuspicionStreak;
    private final Deque<Long> clickTimestamps = new ArrayDeque<>(40);
    private final Deque<Long> blockBreakTimestamps = new ArrayDeque<>(24);

    // Velocity check tracking
    private long pendingVelocityCheckMs;
    private double expectedVelocityY;

    // AutoTotem & Inventory tracking
    private long lastTotemPopMs;
    private long lastTotemClickMs;
    private long lastInvClickMs;
    private int invMoveStreak;
    private boolean inventoryOpen;

    // Packet / Timer tracking
    private long timerWindowStartMs = System.currentTimeMillis();
    private int timerPacketsInWindow;
    private int packetFloodInSecond;
    private long packetFloodWindowMs = System.currentTimeMillis();
    private int lastMovePacketCount;

    // FastBreak tracking
    private long blockDamageStartMs;
    private Location blockDamageLoc;

    // Staff / moderation flags
    private boolean alertsEnabled = true;
    private boolean frozen;
    private String frozenBy = "";
    private int totalFlags;
    private long lastCombatMs;

    public PlayerState(UUID uuid, String name, boolean bedrock, String deviceLabel) {
        this.uuid = uuid;
        this.name = name;
        this.bedrock = bedrock;
        this.deviceLabel = deviceLabel;
        this.joinTimeMs = System.currentTimeMillis();
    }

    public UUID uuid() { return uuid; }
    public String name() { return name; }
    public boolean isBedrock() { return bedrock; }
    public String deviceLabel() { return deviceLabel; }
    public long joinTimeMs() { return joinTimeMs; }

    public synchronized double getVl(CheckType type) {
        return vls.getOrDefault(type, 0.0);
    }

    public synchronized double addVl(CheckType type, double amount) {
        double next = Math.max(0.0, getVl(type) + amount);
        vls.put(type, next);
        lastFlagMs.put(type, System.currentTimeMillis());
        totalFlags++;
        return next;
    }

    public synchronized void resetVl(CheckType type) {
        vls.remove(type);
        buffers.remove(type);
    }

    public synchronized void resetAllVl() {
        vls.clear();
        buffers.clear();
        totalFlags = 0;
    }

    public synchronized double totalVl() {
        double sum = 0.0;
        for (double v : vls.values()) {
            sum += v;
        }
        return sum;
    }

    public synchronized int totalFlags() {
        return totalFlags;
    }

    public synchronized double addBuffer(CheckType type, double amount) {
        double next = Math.max(0.0, buffers.getOrDefault(type, 0.0) + amount);
        buffers.put(type, next);
        return next;
    }

    public synchronized void decayBuffer(CheckType type, double amount) {
        double cur = buffers.getOrDefault(type, 0.0);
        if (cur <= 0.0) return;
        double next = Math.max(0.0, cur - amount);
        if (next == 0.0) buffers.remove(type);
        else buffers.put(type, next);
    }

    public synchronized void setBuffer(CheckType type, double val) {
        if (val <= 0.0) buffers.remove(type);
        else buffers.put(type, val);
    }

    public synchronized void decayVls(CheckType type, double amount) {
        double cur = vls.getOrDefault(type, 0.0);
        if (cur <= 0.0) return;
        double next = Math.max(0.0, cur - amount);
        if (next <= 0.05) vls.remove(type);
        else vls.put(type, next);
    }

    public synchronized long lastAlertMs(CheckType type) {
        return lastAlertMs.getOrDefault(type, 0L);
    }

    public synchronized void markAlertSent(CheckType type, long now) {
        lastAlertMs.put(type, now);
    }

    public synchronized void recordFlag(FlagEntry entry) {
        if (recentFlags.size() >= MAX_HISTORY) {
            recentFlags.removeFirst();
        }
        recentFlags.addLast(entry);
    }

    public synchronized List<FlagEntry> recentFlags() {
        return new ArrayList<>(recentFlags);
    }

    public synchronized Map<CheckType, Double> vlSnapshot() {
        return new EnumMap<>(vls);
    }

    public Location lastSafeLocation() { return lastSafeLocation; }
    public void setLastSafeLocation(Location loc) { this.lastSafeLocation = loc == null ? null : loc.clone(); }
    public Location lastLocation() { return lastLocation; }
    public void setLastLocation(Location loc) { this.lastLocation = loc == null ? null : loc.clone(); }
    public boolean lastOnGround() { return lastOnGround; }
    public void setLastOnGround(boolean v) { this.lastOnGround = v; }
    public int airTicks() { return airTicks; }
    public void setAirTicks(int v) { this.airTicks = Math.max(0, v); }
    public int iceTicks() { return iceTicks; }
    public void setIceTicks(int v) { this.iceTicks = Math.max(0, v); }
    public int liquidTicks() { return liquidTicks; }
    public void setLiquidTicks(int v) { this.liquidTicks = Math.max(0, v); }
    public int climbableTicks() { return climbableTicks; }
    public void setClimbableTicks(int v) { this.climbableTicks = Math.max(0, v); }
    public int slimeTicks() { return slimeTicks; }
    public void setSlimeTicks(int v) { this.slimeTicks = Math.max(0, v); }
    public int webTicks() { return webTicks; }
    public void setWebTicks(int v) { this.webTicks = Math.max(0, v); }
    public int elytraTicks() { return elytraTicks; }
    public void setElytraTicks(int v) { this.elytraTicks = Math.max(0, v); }
    public int flightGraceTicks() { return flightGraceTicks; }
    public void setFlightGraceTicks(int v) { this.flightGraceTicks = Math.max(0, v); }
    public int vehicleAirTicks() { return vehicleAirTicks; }
    public void setVehicleAirTicks(int v) { this.vehicleAirTicks = Math.max(0, v); }

    public long lastVelocityMs() { return lastVelocityMs; }
    public double lastVelocityY() { return lastVelocityY; }
    public double lastVelocityH() { return lastVelocityH; }
    public void recordVelocity(double h, double y) {
        this.lastVelocityMs = System.currentTimeMillis();
        this.lastVelocityH = h;
        this.lastVelocityY = y;
    }

    public long lastTeleportMs() { return lastTeleportMs; }
    public void markTeleport() { this.lastTeleportMs = System.currentTimeMillis(); }
    public long lastDamageMs() { return lastDamageMs; }
    public void markDamage() { this.lastDamageMs = System.currentTimeMillis(); }
    public long lastFireworkMs() { return lastFireworkMs; }
    public void markFirework() { this.lastFireworkMs = System.currentTimeMillis(); }
    public long lastRiptideMs() { return lastRiptideMs; }
    public void markRiptide() { this.lastRiptideMs = System.currentTimeMillis(); }
    public long lastWindChargeMs() { return lastWindChargeMs; }
    public void markWindCharge() { this.lastWindChargeMs = System.currentTimeMillis(); }
    public double fallDistanceTracked() { return fallDistanceTracked; }
    public void setFallDistanceTracked(double d) { this.fallDistanceTracked = Math.max(0.0, d); }

    public long lastAttackMs() { return lastAttackMs; }
    public int lastAttackTick() { return lastAttackTick; }
    public UUID lastAttackTarget() { return lastAttackTarget; }
    public void recordAttack(int tick, UUID target) {
        this.lastAttackMs = System.currentTimeMillis();
        this.lastAttackTick = tick;
        this.lastAttackTarget = target;
        this.lastCombatMs = this.lastAttackMs;
    }

    public float lastYaw() { return lastYaw; }
    public float lastPitch() { return lastPitch; }
    public float lastDeltaYaw() { return lastDeltaYaw; }
    public float lastDeltaPitch() { return lastDeltaPitch; }
    public void updateRotation(float yaw, float pitch, float dy, float dp) {
        this.lastYaw = yaw;
        this.lastPitch = pitch;
        this.lastDeltaYaw = dy;
        this.lastDeltaPitch = dp;
    }

    public int rotationSuspicionStreak() { return rotationSuspicionStreak; }
    public void setRotationSuspicionStreak(int v) { this.rotationSuspicionStreak = Math.max(0, v); }

    public synchronized List<Long> pushClickAndSnapshot(long now) {
        clickTimestamps.addLast(now);
        while (!clickTimestamps.isEmpty() && now - clickTimestamps.peekFirst() > 1500L) {
            clickTimestamps.removeFirst();
        }
        return new ArrayList<>(clickTimestamps);
    }

    public synchronized int pushBlockBreak(long now, long windowMs) {
        blockBreakTimestamps.addLast(now);
        while (!blockBreakTimestamps.isEmpty() && now - blockBreakTimestamps.peekFirst() > windowMs) {
            blockBreakTimestamps.removeFirst();
        }
        return blockBreakTimestamps.size();
    }

    public long pendingVelocityCheckMs() { return pendingVelocityCheckMs; }
    public double expectedVelocityY() { return expectedVelocityY; }
    public void setPendingVelocityCheck(long now, double expY) {
        this.pendingVelocityCheckMs = now;
        this.expectedVelocityY = expY;
    }

    public long lastTotemPopMs() { return lastTotemPopMs; }
    public void markTotemPop() { this.lastTotemPopMs = System.currentTimeMillis(); }
    public long lastTotemClickMs() { return lastTotemClickMs; }
    public void markTotemClick() { this.lastTotemClickMs = System.currentTimeMillis(); }
    public long lastInvClickMs() { return lastInvClickMs; }
    public void markInvClick() { this.lastInvClickMs = System.currentTimeMillis(); }
    public int invMoveStreak() { return invMoveStreak; }
    public void setInvMoveStreak(int v) { this.invMoveStreak = Math.max(0, v); }
    public boolean isInventoryOpen() { return inventoryOpen; }
    public void setInventoryOpen(boolean v) { this.inventoryOpen = v; }

    public synchronized int incrementTimerPacket(long now) {
        if (now - timerWindowStartMs >= 1000L) {
            lastMovePacketCount = timerPacketsInWindow;
            timerWindowStartMs = now;
            timerPacketsInWindow = 0;
        }
        timerPacketsInWindow++;
        return timerPacketsInWindow;
    }

    public synchronized int lastMovePacketCount() {
        return lastMovePacketCount;
    }

    public synchronized int incrementFloodPacket(long now) {
        if (now - packetFloodWindowMs >= 1000L) {
            packetFloodWindowMs = now;
            packetFloodInSecond = 0;
        }
        packetFloodInSecond++;
        return packetFloodInSecond;
    }

    public long blockDamageStartMs() { return blockDamageStartMs; }
    public Location blockDamageLoc() { return blockDamageLoc; }
    public void startBlockDamage(Location loc) {
        this.blockDamageStartMs = System.currentTimeMillis();
        this.blockDamageLoc = loc == null ? null : loc.clone();
    }

    public boolean alertsEnabled() { return alertsEnabled; }
    public void setAlertsEnabled(boolean v) { this.alertsEnabled = v; }
    public boolean isFrozen() { return frozen; }
    public String frozenBy() { return frozenBy; }
    public void setFrozen(boolean frozen, String by) {
        this.frozen = frozen;
        this.frozenBy = by == null ? "" : by;
    }

    public long lastCombatMs() { return lastCombatMs; }
    public void markCombat() { this.lastCombatMs = System.currentTimeMillis(); }
    public boolean inRecentCombat(long windowMs) {
        return System.currentTimeMillis() - Math.max(lastCombatMs, lastDamageMs) < windowMs;
    }
}
