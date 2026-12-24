package id.celestia.balloons;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.EulerAngle;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class BalloonInstance {
    private static final Vector3f UP = new Vector3f(0.0f, 1.0f, 0.0f);
    private static final Vector3f ZERO = new Vector3f(0.0f, 0.0f, 0.0f);
    private static final Quaternionf ID_Q = new Quaternionf();

    private final BalloonType type;
    private final CelestiaBalloonsPlugin plugin;
    private final boolean useBedrockDisplayMode;
    private final boolean useLeashMode;
    private final int ropeCmd;
    private final int javaSegCount;
    private final float javaSag;
    private final int ropeSegCount;
    private final float ropeWidth;
    private final float ropeSag;
    private final float ropeThickness;
    private final float anchorH, anchorR, anchorB;
    private final float balloonH, balloonR, balloonB;
    private final float scale;
    private final float stiffness, damping, maxDist;
    private final float bobAmp, swayAmp, moveTiltDeg;
    private final int interpTicks, teleportTicks;
    private final float viewRange;

    // Shared real ItemDisplay balloon (visible to BOTH Java & Bedrock via GeyserDisplayEntity!)
    private ItemDisplay bodyDisplay;
    private ItemDisplay fxDisplay;

    // Java Edition rope: curved 12-segment ItemDisplay catenary by default (immune to mob-spawn blocks & 1.21.11 lead quirks!)
    // Optional Chicken Lead only when config-version >= 5 AND rope.mode = "leash"
    private Chicken leashMob;
    private ItemDisplay[] javaRopeSegs;
    private boolean leashBlocked = false;
    private int leashTicksAlive = 0;

    // Bedrock Edition live physics catenary rope beads (28 zero-rotation ItemDisplays!)
    private ItemDisplay[] bedrockRopeSegs;

    // Legacy fallback ArmorStand (only when bedrock.mode = "armorstand")
    private ArmorStand bedrockStand;

    private final Set<UUID> syncedJavaViewers = new HashSet<>();
    private final Set<UUID> syncedBedrockViewers = new HashSet<>();

    // Spring-damper physics state (shared across Java & Bedrock!)
    private boolean hasPos = false;
    private double posX, posY, posZ;
    private double velX, velY, velZ;
    private double smoothYawRad = 0.0;
    private boolean hasYaw = false;
    private double phase = 0.0;
    private double spinPhase = 0.0;
    private World lastWorld;

    public BalloonInstance(BalloonType type, CelestiaBalloonsPlugin plugin) {
        this.type = type;
        this.plugin = plugin;
        var cfg = plugin.getConfig();
        this.useBedrockDisplayMode = !cfg.getString("bedrock.mode", "display").equalsIgnoreCase("armorstand");
        int cfgVer = cfg.getInt("config-version", 1);
        boolean freshCfg = cfgVer >= 4;
        boolean freshJavaRope = cfgVer >= 5;
        this.useLeashMode = freshJavaRope && cfg.getString("rope.mode", "display").equalsIgnoreCase("leash");
        this.ropeCmd = cfg.getInt("rope.custom-model-data", 50931);
        this.javaSegCount = freshJavaRope ? Math.max(1, Math.min(20, cfg.getInt("rope.java-segments", 12))) : 12;
        this.javaSag = freshJavaRope ? (float) Math.max(0.0, Math.min(1.2, cfg.getDouble("rope.java-sag", 0.34))) : 0.34f;
        this.ropeSegCount = freshCfg ? Math.max(12, Math.min(32, cfg.getInt("rope.bedrock-segments", 28))) : 28;
        this.ropeWidth = freshCfg ? (float) Math.max(0.5, Math.min(2.0, cfg.getDouble("rope.bedrock-width", 1.0))) : 1.0f;
        this.ropeSag = freshCfg ? (float) Math.max(0.0, Math.min(1.2, cfg.getDouble("rope.bedrock-sag", 0.38))) : 0.38f;
        this.ropeThickness = freshJavaRope ? (float) Math.max(0.25, Math.min(2.0, cfg.getDouble("rope.thickness", 0.85))) : 0.85f;
        this.anchorH = freshCfg ? (float) cfg.getDouble("offset.anchor-height", 1.38) : 1.38f;
        this.anchorR = freshCfg ? (float) cfg.getDouble("offset.anchor-right", 0.28) : 0.28f;
        this.anchorB = freshCfg ? (float) cfg.getDouble("offset.anchor-back", 0.05) : 0.05f;
        this.balloonH = freshCfg ? (float) cfg.getDouble("offset.balloon-height", 3.45) : 3.45f;
        this.balloonR = (float) cfg.getDouble("offset.balloon-right", 0.92);
        this.balloonB = (float) cfg.getDouble("offset.balloon-back", 0.72);
        this.scale = (float) cfg.getDouble("offset.scale", 0.96);
        this.stiffness = (float) Math.max(0.03, Math.min(0.6, cfg.getDouble("physics.spring-stiffness", 0.14)));
        this.damping = (float) Math.max(0.35, Math.min(0.92, cfg.getDouble("physics.spring-damping", 0.72)));
        this.maxDist = (float) Math.max(2.5, Math.min(7.5, cfg.getDouble("physics.max-distance", 4.8)));
        this.bobAmp = (float) cfg.getDouble("animation.bob-amplitude", 0.13);
        this.swayAmp = (float) cfg.getDouble("animation.sway-amplitude", 0.16);
        this.moveTiltDeg = (float) cfg.getDouble("animation.move-tilt-degrees", 26.0);
        this.interpTicks = Math.max(1, cfg.getInt("animation.interpolation-ticks", 2));
        this.teleportTicks = Math.max(1, cfg.getInt("animation.teleport-ticks", 2));
        this.viewRange = (float) cfg.getDouble("animation.view-range", 0.9);
    }

    public BalloonType type() {
        return type;
    }

    void invalidateViewer(UUID id) {
        syncedJavaViewers.remove(id);
        syncedBedrockViewers.remove(id);
    }

    private void resetViewerCache() {
        syncedJavaViewers.clear();
        syncedBedrockViewers.clear();
    }

    private ItemStack makeItem(int cmd) {
        ItemStack stack = new ItemStack(Material.PAPER);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setCustomModelData(cmd);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private ItemDisplay spawnPart(World world, Location loc, int cmd, boolean glow) {
        ItemDisplay ent = world.spawn(loc, ItemDisplay.class, d -> {
            d.setItemStack(makeItem(cmd));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setBillboard(Display.Billboard.FIXED);
            d.setPersistent(false);
            d.setInvulnerable(true);
            d.setGravity(false);
            d.setSilent(true);
            d.setShadowRadius(0.0f);
            d.setShadowStrength(0.0f);
            d.setViewRange(viewRange);
            d.setInterpolationDuration(interpTicks);
            d.setTeleportDuration(teleportTicks);
            if (glow) {
                d.setBrightness(new Display.Brightness(14, 14));
            }
        });
        plugin.trackEntity(ent.getUniqueId());
        resetViewerCache();
        return ent;
    }

    private Chicken spawnLeashAnchor(World world, Location loc, Player holder) {
        try {
            Chicken c = world.spawn(loc, Chicken.class, CreatureSpawnEvent.SpawnReason.CUSTOM, ent -> {
                ent.setBaby();
                ent.setAgeLock(true);
                ent.setAI(false);
                ent.setGravity(false);
                ent.setSilent(true);
                ent.setInvulnerable(true);
                ent.setCollidable(false);
                ent.setPersistent(false);
                ent.setRemoveWhenFarAway(true);
                ent.setCanPickupItems(false);
                ent.setAware(false);
                boolean scaledTiny = false;
                try {
                    var scaleAttrType = Registry.ATTRIBUTE.get(NamespacedKey.minecraft("scale"));
                    if (scaleAttrType != null) {
                        var scaleAttr = ent.getAttribute(scaleAttrType);
                        if (scaleAttr != null) {
                            scaleAttr.setBaseValue(0.0625);
                            scaledTiny = true;
                        }
                    }
                } catch (Throwable ignored) {
                }
                ent.setInvisible(!scaledTiny);
            });
            if (!c.isValid()) {
                plugin.getLogger().warning("Leash anchor Chicken was blocked/removed in world " + world.getName());
                leashBlocked = true;
                return null;
            }
            plugin.trackEntity(c.getUniqueId());
            boolean leashed = c.setLeashHolder(holder);
            if (!leashed || !c.isLeashed()) {
                plugin.getLogger().warning("Leash holder attach failed in world " + world.getName() + " — falling back to curved ItemDisplay rope.");
                plugin.untrackEntity(c.getUniqueId());
                try { c.remove(); } catch (Throwable ignored) {}
                leashBlocked = true;
                return null;
            }
            leashTicksAlive = 0;
            resetViewerCache();
            return c;
        } catch (Throwable ex) {
            plugin.getLogger().warning("Failed to spawn leash anchor Chicken: " + ex.getMessage());
            leashBlocked = true;
            return null;
        }
    }

    private ArmorStand spawnBedrockStand(World world, Location loc) {
        try {
            ArmorStand stand = world.spawn(loc, ArmorStand.class, CreatureSpawnEvent.SpawnReason.CUSTOM, ent -> {
                ent.setInvisible(true);
                ent.setGravity(false);
                ent.setBasePlate(false);
                ent.setArms(false);
                ent.setSmall(false);
                ent.setInvulnerable(true);
                ent.setSilent(true);
                ent.setCollidable(false);
                ent.setPersistent(false);
                ent.setCanPickupItems(false);
                ent.setHeadPose(EulerAngle.ZERO);
                for (EquipmentSlot slot : new EquipmentSlot[]{
                        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                        EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND}) {
                    ent.addEquipmentLock(slot, ArmorStand.LockType.REMOVING_OR_CHANGING);
                }
                if (ent.getEquipment() != null) {
                    ent.getEquipment().setHelmet(makeItem(type.iconCmd()), true);
                }
            });
            if (!stand.isValid()) return null;
            plugin.trackEntity(stand.getUniqueId());
            resetViewerCache();
            return stand;
        } catch (Throwable ex) {
            return null;
        }
    }

    private void ensureJavaRope(World world, Location loc) {
        if (javaRopeSegs != null) {
            boolean allOk = javaRopeSegs.length == javaSegCount;
            if (allOk) {
                for (ItemDisplay seg : javaRopeSegs) {
                    if (seg == null || !seg.isValid() || !world.equals(seg.getWorld())) {
                        allOk = false;
                        break;
                    }
                }
            }
            if (allOk) return;
            destroyJavaRope();
        }
        javaRopeSegs = new ItemDisplay[javaSegCount];
        for (int i = 0; i < javaSegCount; i++) {
            javaRopeSegs[i] = spawnPart(world, loc, ropeCmd, false);
        }
    }

    private void destroyJavaRope() {
        if (javaRopeSegs != null) {
            for (ItemDisplay seg : javaRopeSegs) {
                if (seg != null) {
                    plugin.untrackEntity(seg.getUniqueId());
                    seg.remove();
                }
            }
            javaRopeSegs = null;
        }
    }

    private void ensureBedrockRope(World world, Location loc) {
        if (bedrockRopeSegs != null) {
            boolean allOk = bedrockRopeSegs.length == ropeSegCount;
            if (allOk) {
                for (ItemDisplay seg : bedrockRopeSegs) {
                    if (seg == null || !seg.isValid() || !world.equals(seg.getWorld())) {
                        allOk = false;
                        break;
                    }
                }
            }
            if (allOk) return;
            destroyBedrockRope();
        }
        bedrockRopeSegs = new ItemDisplay[ropeSegCount];
        for (int i = 0; i < ropeSegCount; i++) {
            bedrockRopeSegs[i] = spawnPart(world, loc, ropeCmd, false);
        }
    }

    private void destroyBedrockRope() {
        if (bedrockRopeSegs != null) {
            for (ItemDisplay seg : bedrockRopeSegs) {
                if (seg != null) {
                    plugin.untrackEntity(seg.getUniqueId());
                    seg.remove();
                }
            }
            bedrockRopeSegs = null;
        }
    }

    private void syncVisibility() {
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            UUID id = viewer.getUniqueId();
            boolean bedrock = plugin.isBedrockPlayer(viewer);
            if (bedrock) {
                if (syncedBedrockViewers.contains(id)) continue;
                syncedJavaViewers.remove(id);
                syncedBedrockViewers.add(id);
                if (useBedrockDisplayMode) {
                    // TRUE JAVA PARITY: Bedrock sees the EXACT same ItemDisplay body + fx + 28-bead live cord!
                    showSafe(viewer, bodyDisplay);
                    showSafe(viewer, fxDisplay);
                    hideSafe(viewer, leashMob);
                    if (javaRopeSegs != null) {
                        for (ItemDisplay seg : javaRopeSegs) hideSafe(viewer, seg);
                    }
                    if (bedrockRopeSegs != null) {
                        for (ItemDisplay seg : bedrockRopeSegs) showSafe(viewer, seg);
                    }
                    hideSafe(viewer, bedrockStand);
                } else {
                    hideSafe(viewer, bodyDisplay);
                    hideSafe(viewer, fxDisplay);
                    hideSafe(viewer, leashMob);
                    if (javaRopeSegs != null) {
                        for (ItemDisplay seg : javaRopeSegs) hideSafe(viewer, seg);
                    }
                    if (bedrockRopeSegs != null) {
                        for (ItemDisplay seg : bedrockRopeSegs) hideSafe(viewer, seg);
                    }
                    showSafe(viewer, bedrockStand);
                }
            } else {
                if (syncedJavaViewers.contains(id)) continue;
                syncedBedrockViewers.remove(id);
                syncedJavaViewers.add(id);
                showSafe(viewer, bodyDisplay);
                showSafe(viewer, fxDisplay);
                showSafe(viewer, leashMob);
                if (javaRopeSegs != null) {
                    for (ItemDisplay seg : javaRopeSegs) showSafe(viewer, seg);
                }
                if (bedrockRopeSegs != null) {
                    for (ItemDisplay seg : bedrockRopeSegs) hideSafe(viewer, seg);
                }
                hideSafe(viewer, bedrockStand);
            }
        }
    }

    private void hideSafe(Player viewer, Entity ent) {
        if (ent != null && ent.isValid()) {
            viewer.hideEntity(plugin, ent);
        }
    }

    private void showSafe(Player viewer, Entity ent) {
        if (ent != null && ent.isValid()) {
            viewer.showEntity(plugin, ent);
        }
    }

    private static double shortestAngleDelta(double from, double to) {
        double d = (to - from) % (Math.PI * 2.0);
        if (d > Math.PI) d -= Math.PI * 2.0;
        if (d < -Math.PI) d += Math.PI * 2.0;
        return d;
    }

    public void tick(Player player) {
        if (!player.isOnline() || player.isDead() || player.getGameMode() == org.bukkit.GameMode.SPECTATOR) {
            destroy();
            return;
        }
        Location pLoc = player.getLocation();
        World world = pLoc.getWorld();
        if (world == null) {
            destroy();
            return;
        }

        double targetYawRad = Math.toRadians(pLoc.getYaw());
        if (!hasYaw) {
            smoothYawRad = targetYawRad;
            hasYaw = true;
        } else {
            smoothYawRad += shortestAngleDelta(smoothYawRad, targetYawRad) * 0.14;
        }

        double fwdX = -Math.sin(smoothYawRad);
        double fwdZ = Math.cos(smoothYawRad);
        double rightX = -fwdZ;
        double rightZ = fwdX;

        if (lastWorld == null || !world.equals(lastWorld)) {
            destroy();
            lastWorld = world;
            hasPos = false;
            leashBlocked = false;
        }

        double speedH = Math.sqrt(velX * velX + velZ * velZ);
        double dt = 0.05;
        phase = (phase + dt * (1.65 + Math.min(1.5, speedH * 3.8))) % (Math.PI * 200.0);
        spinPhase = (spinPhase + dt * (3.1 + Math.min(2.4, speedH * 5.0))) % (Math.PI * 200.0);

        double bobY = Math.sin(phase * 1.15) * bobAmp + Math.cos(phase * 0.55) * (bobAmp * 0.35);
        double swaySide = Math.sin(phase * 0.72) * swayAmp;
        double swayBack = Math.cos(phase * 0.52) * (swayAmp * 0.65);

        double tgtX = pLoc.getX() + rightX * (balloonR + swaySide) - fwdX * (balloonB + swayBack);
        double tgtY = pLoc.getY() + balloonH + bobY;
        double tgtZ = pLoc.getZ() + rightZ * (balloonR + swaySide) - fwdZ * (balloonB + swayBack);

        if (!hasPos) {
            posX = tgtX; posY = tgtY; posZ = tgtZ;
            velX = 0.0; velY = 0.0; velZ = 0.0;
            hasPos = true;
        } else {
            double dxP = posX - pLoc.getX();
            double dyP = posY - (pLoc.getY() + 1.2);
            double dzP = posZ - pLoc.getZ();
            if (dxP * dxP + dyP * dyP + dzP * dzP > 42.0) {
                destroy();
                posX = tgtX; posY = tgtY; posZ = tgtZ;
                velX = 0.0; velY = 0.0; velZ = 0.0;
            }
        }

        // Spring-damper buoyancy step (identical physics on Java & Bedrock!)
        velX = (velX + (tgtX - posX) * stiffness) * damping;
        velY = (velY + (tgtY - posY) * (stiffness * 0.85)) * damping;
        velZ = (velZ + (tgtZ - posZ) * stiffness) * damping;
        posX += velX;
        posY += velY;
        posZ += velZ;

        // Hard spherical tether constraint
        double shX = pLoc.getX(), shY = pLoc.getY() + 1.15, shZ = pLoc.getZ();
        double rx = posX - shX, ry = posY - shY, rz = posZ - shZ;
        double rLen = Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (rLen > maxDist) {
            double k = maxDist / rLen;
            posX = shX + rx * k;
            posY = shY + ry * k;
            posZ = shZ + rz * k;
            double nx = rx / rLen, ny = ry / rLen, nz = rz / rLen;
            double vDot = velX * nx + velY * ny + velZ * nz;
            if (vDot > 0.0) {
                velX -= vDot * nx * 0.85;
                velY -= vDot * ny * 0.85;
                velZ -= vDot * nz * 0.85;
            }
        }
        if (posY < pLoc.getY() + 2.1) {
            posY = pLoc.getY() + 2.1;
            if (velY < 0) velY *= -0.2;
        }

        double ax = pLoc.getX() + rightX * anchorR - fwdX * anchorB;
        double ay = pLoc.getY() + anchorH;
        double az = pLoc.getZ() + rightZ * anchorR - fwdZ * anchorB;

        // Fixed forward orientation + aerodynamic velocity tilt
        double lagX = tgtX - posX;
        double lagZ = tgtZ - posZ;
        double lagFwd = lagX * fwdX + lagZ * fwdZ;
        double lagRight = lagX * rightX + lagZ * rightZ;

        double tiltPitchDeg = clamp(-lagFwd * moveTiltDeg * 1.45, -30.0, 20.0) + Math.sin(phase * 0.85) * 5.0;
        double tiltRollDeg = clamp(lagRight * moveTiltDeg * 1.25, -24.0, 24.0) + Math.cos(phase * 0.62) * 4.5;
        double swayYawDeg = Math.sin(phase * 0.45) * 9.0;

        // Put heading yaw on entity.yaw so GeyserDisplayEntity avoids gimbal lock / double-yaw!
        float bodyYawDeg = (float) (Math.toDegrees(smoothYawRad) - swayYawDeg);
        float bodyPitch = (float) Math.toRadians(tiltPitchDeg);
        float bodyRoll = (float) Math.toRadians(tiltRollDeg);
        Quaternionf tiltRot = new Quaternionf().rotateX(bodyPitch).rotateZ(bodyRoll);
        Quaternionf fullBodyRot = new Quaternionf().rotateY((float) (-smoothYawRad + Math.toRadians(swayYawDeg))).mul(tiltRot);

        Location knotLoc = new Location(world, posX, posY, posZ, bodyYawDeg, 0.0f);
        Location leashLoc = new Location(world, posX, posY + 0.04, posZ);

        // ---- A. Shared ItemDisplay balloon body + animated FX (Java + Bedrock!) ----
        if (!isCoreAlive(world)) {
            destroyJavaCore();
            bodyDisplay = spawnPart(world, knotLoc, type.bodyCmd(), type.emissive());
            fxDisplay = spawnPart(world, knotLoc, type.fxCmd(), type.emissive());
        }

        bodyDisplay.teleport(knotLoc);
        bodyDisplay.setTransformation(new Transformation(ZERO, tiltRot, new Vector3f(scale, scale, scale), ID_Q));
        bodyDisplay.setInterpolationDelay(0);

        Vector3f rawPivot = type.fxPivot();
        Vector3f worldPivotOffset = new Vector3f(-rawPivot.x * scale, rawPivot.y * scale, -rawPivot.z * scale);
        fullBodyRot.transform(worldPivotOffset);
        Location fxLoc = new Location(world, posX + worldPivotOffset.x, posY + worldPivotOffset.y, posZ + worldPivotOffset.z, bodyYawDeg, 0.0f);

        Quaternionf fxLocalRot = new Quaternionf();
        Vector3f fxScale = new Vector3f(scale, scale, scale);
        Vector3f fxShift = new Vector3f();
        double speedNorm = Math.min(1.0, speedH * 3.5);

        switch (type.animKind()) {
            case PROPELLER_SPIN -> fxLocalRot.rotateZ((float) (spinPhase * 4.2));
            case BEAM_SPIN -> {
                fxLocalRot.rotateY((float) (spinPhase * 0.95));
                float pulse = 1.0f + (float) Math.sin(phase * 2.1) * 0.07f;
                fxScale.mul(pulse, 1.0f + (float) Math.sin(phase * 2.1) * 0.09f, pulse);
            }
            case ATMO_DRIFT -> {
                fxLocalRot.rotateY((float) (-spinPhase * 0.35)).rotateX((float) Math.sin(phase * 0.5) * 0.1f);
                fxScale.mul(1.0f + (float) Math.sin(phase * 1.2) * 0.03f);
            }
            case PENDULUM -> fxLocalRot
                    .rotateX((float) Math.toRadians(Math.sin(phase * 0.95 - 1.0) * (7.0 + speedNorm * 10.0) - lagFwd * 12.0))
                    .rotateZ((float) Math.toRadians(Math.cos(phase * 0.68 - 0.7) * (6.0 + speedNorm * 8.0)));
            case TENTACLE_SWAY -> fxLocalRot
                    .rotateX((float) Math.toRadians(Math.sin(phase * 1.55) * (7.5 + speedNorm * 7.0) - lagFwd * 10.0))
                    .rotateZ((float) Math.toRadians(Math.cos(phase * 1.15) * 5.5));
            case WIND_GLINT -> {
                fxShift.set(0.0f, (float) Math.sin(phase * 2.4) * 0.015f, (float) Math.sin(phase * 2.0) * 0.025f);
                fxScale.z *= 0.85f + (float) Math.sin(phase * 3.0) * 0.22f;
            }
            case KNOT_WOBBLE -> fxLocalRot
                    .rotateX((float) Math.toRadians(Math.sin(phase * 1.2 - 0.6) * 5.0))
                    .rotateZ((float) Math.toRadians(Math.cos(phase * 0.9) * 5.0));
        }

        Quaternionf fxTiltRot = new Quaternionf(tiltRot).mul(fxLocalRot);
        fxDisplay.teleport(fxLoc);
        fxDisplay.setTransformation(new Transformation(fxShift, fxTiltRot, fxScale, ID_Q));
        fxDisplay.setInterpolationDelay(0);

        // ---- B. Java Edition rope: 12-segment curved ItemDisplay catenary (or optional Chicken Lead) ----
        boolean wantLeash = useLeashMode && !leashBlocked;
        if (wantLeash) {
            if (leashMob == null || !leashMob.isValid() || !world.equals(leashMob.getWorld())) {
                if (leashMob != null) {
                    plugin.untrackEntity(leashMob.getUniqueId());
                    try { leashMob.setLeashHolder(null); } catch (Throwable ignored) {}
                    leashMob.remove();
                    leashMob = null;
                }
                leashMob = spawnLeashAnchor(world, leashLoc, player);
            }
            if (leashMob != null && leashMob.isValid()) {
                leashTicksAlive++;
                if (leashTicksAlive == 3 || leashTicksAlive == 10 || !leashMob.isLeashed() || !player.equals(leashMob.getLeashHolder())) {
                    try { leashMob.setLeashHolder(null); } catch (Throwable ignored) {}
                    if (!leashMob.setLeashHolder(player)) {
                        plugin.untrackEntity(leashMob.getUniqueId());
                        leashMob.remove();
                        leashMob = null;
                        leashBlocked = true;
                        wantLeash = false;
                    }
                }
                if (wantLeash && leashMob != null) {
                    leashMob.teleport(leashLoc);
                    destroyJavaRope();
                }
            } else {
                wantLeash = false;
            }
        }
        if (!wantLeash) {
            ensureJavaRope(world, new Location(world, ax, ay, az));
            double endX = posX;
            double endY = posY + 0.04;
            double endZ = posZ;
            double span = Math.sqrt((endX - ax) * (endX - ax) + (endY - ay) * (endY - ay) + (endZ - az) * (endZ - az));
            double dynSag = Math.max(0.05, javaSag - Math.max(0.0, span - 2.3) * 0.20);
            double prevX = ax, prevY = ay, prevZ = az;
            for (int i = 1; i <= javaSegCount; i++) {
                double t = (double) i / javaSegCount;
                double drop = javaSegCount > 1 ? Math.sin(Math.PI * t) * dynSag : 0.0;
                double nx = ax + (endX - ax) * t;
                double ny = ay + (endY - ay) * t - drop;
                double nz = az + (endZ - az) * t;

                Vector3f segVec = new Vector3f((float) (nx - prevX), (float) (ny - prevY), (float) (nz - prevZ));
                float segLen = Math.max(0.02f, segVec.length());
                Quaternionf segRot = new Quaternionf().rotationTo(UP, new Vector3f(segVec).normalize());
                float thick = (i % 2 == 0) ? ropeThickness : (ropeThickness * 0.992f);

                ItemDisplay seg = javaRopeSegs[i - 1];
                seg.teleport(new Location(world, (prevX + nx) * 0.5, (prevY + ny) * 0.5, (prevZ + nz) * 0.5));
                seg.setTransformation(new Transformation(ZERO, segRot, new Vector3f(thick, segLen * 1.08f, thick), ID_Q));
                seg.setInterpolationDelay(0);

                prevX = nx; prevY = ny; prevZ = nz;
            }
        }

        // ---- C. Bedrock Edition rope (22 zero-rotation dark catenary cord links!) ----
        // Zero rotation = 100% immune to geyser:r_x / molang / YAML rotation bugs on any Bedrock client!
        if (useBedrockDisplayMode) {
            boolean anyBedrock = false;
            for (Player v : Bukkit.getOnlinePlayers()) {
                if (plugin.isBedrockPlayer(v)) { anyBedrock = true; break; }
            }
            if (anyBedrock) {
                ensureBedrockRope(world, new Location(world, ax, ay, az));
                double endX = posX;
                double endY = posY + 0.04;
                double endZ = posZ;
                double span = Math.sqrt((endX - ax) * (endX - ax) + (endY - ay) * (endY - ay) + (endZ - az) * (endZ - az));
                double dynSag = Math.max(0.05, ropeSag - Math.max(0.0, span - 2.3) * 0.20);
                double prevX = ax, prevY = ay, prevZ = az;
                for (int i = 1; i <= ropeSegCount; i++) {
                    double t = (double) i / ropeSegCount;
                    double drop = Math.sin(Math.PI * t) * dynSag;
                    double nx = ax + (endX - ax) * t;
                    double ny = ay + (endY - ay) * t - drop;
                    double nz = az + (endZ - az) * t;

                    // Bedrock RP v35 bead = 0.85x2.05x0.85 px centered at (0,0,0), unit scale (1,1,1)!
                    // Works identically whether GeyserDisplayEntity applies geyser:s_*/r_* or ignores them!
                    double mx = (prevX + nx) * 0.5;
                    double my = (prevY + ny) * 0.5;
                    double mz = (prevZ + nz) * 0.5;

                    ItemDisplay seg = bedrockRopeSegs[i - 1];
                    seg.teleport(new Location(world, mx, my, mz, 0.0f, 0.0f));
                    seg.setTransformation(new Transformation(ZERO, ID_Q, new Vector3f(ropeWidth, ropeWidth, ropeWidth), ID_Q));
                    seg.setInterpolationDelay(0);

                    prevX = nx; prevY = ny; prevZ = nz;
                }
            } else {
                destroyBedrockRope();
            }
            if (bedrockStand != null) {
                plugin.untrackEntity(bedrockStand.getUniqueId());
                try { bedrockStand.leaveVehicle(); } catch (Throwable ignored) {}
                bedrockStand.remove();
                bedrockStand = null;
            }
        } else {
            destroyBedrockRope();
            Location standLoc = new Location(world, pLoc.getX(), pLoc.getY(), pLoc.getZ(), pLoc.getYaw(), 0.0f);
            if (bedrockStand == null || !bedrockStand.isValid() || !world.equals(bedrockStand.getWorld())) {
                if (bedrockStand != null) {
                    plugin.untrackEntity(bedrockStand.getUniqueId());
                    try { player.removePassenger(bedrockStand); } catch (Throwable ignored) {}
                    bedrockStand.remove();
                    bedrockStand = null;
                }
                bedrockStand = spawnBedrockStand(world, standLoc);
                if (bedrockStand != null && bedrockStand.isValid()) {
                    player.addPassenger(bedrockStand);
                }
            }
            if (bedrockStand != null && bedrockStand.isValid()) {
                if (!player.getPassengers().contains(bedrockStand)) player.addPassenger(bedrockStand);
                bedrockStand.setRotation(pLoc.getYaw(), 0.0f);
                bedrockStand.setHeadPose(EulerAngle.ZERO);
            }
        }

        syncVisibility();
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private boolean isCoreAlive(World world) {
        return bodyDisplay != null && bodyDisplay.isValid() && world.equals(bodyDisplay.getWorld())
                && fxDisplay != null && fxDisplay.isValid() && world.equals(fxDisplay.getWorld());
    }

    private void destroyJavaCore() {
        if (leashMob != null) {
            plugin.untrackEntity(leashMob.getUniqueId());
            try { leashMob.setLeashHolder(null); } catch (Throwable ignored) {}
            leashMob.remove();
            leashMob = null;
        }
        destroyJavaRope();
        if (bodyDisplay != null) {
            plugin.untrackEntity(bodyDisplay.getUniqueId());
            bodyDisplay.remove();
            bodyDisplay = null;
        }
        if (fxDisplay != null) {
            plugin.untrackEntity(fxDisplay.getUniqueId());
            fxDisplay.remove();
            fxDisplay = null;
        }
        resetViewerCache();
    }

    public void destroy() {
        destroyJavaCore();
        destroyBedrockRope();
        if (bedrockStand != null) {
            plugin.untrackEntity(bedrockStand.getUniqueId());
            try { bedrockStand.leaveVehicle(); } catch (Throwable ignored) {}
            bedrockStand.remove();
            bedrockStand = null;
        }
        resetViewerCache();
    }
}
