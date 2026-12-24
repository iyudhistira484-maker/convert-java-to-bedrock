package id.celestia.balloons;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class BalloonInstance {
    private static final Vector3f UP = new Vector3f(0.0f, 1.0f, 0.0f);

    private final BalloonType type;
    private final CelestiaBalloonsPlugin plugin;
    private final boolean useLeashMode;
    private final int ropeCmd;
    private final float ropeThickness;
    private final float anchorH, anchorR, anchorB;
    private final float balloonH, balloonR, balloonB;
    private final float scale;
    private final float stiffness, damping, maxDist;
    private final float bobAmp, swayAmp, moveTiltDeg;
    private final int interpTicks, teleportTicks;
    private final float viewRange;

    private ItemDisplay bodyDisplay;
    private ItemDisplay fxDisplay;
    private ItemDisplay ropeDisplay; // fallback only if leash spawn is blocked or mode=display
    private Chicken leashMob;        // invisible baby chicken holding native curved Minecraft Lead!
    private boolean leashBlocked = false;

    // Real world-space spring-damper state -> natural buoyant lag, swing & bounce!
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
        this.useLeashMode = !cfg.getString("rope.mode", "leash").equalsIgnoreCase("display");
        this.ropeCmd = cfg.getInt("rope.custom-model-data", 50931);
        this.ropeThickness = (float) cfg.getDouble("rope.thickness", 0.20);
        this.anchorH = (float) cfg.getDouble("offset.anchor-height", 1.32);
        this.anchorR = (float) cfg.getDouble("offset.anchor-right", 0.36);
        this.anchorB = (float) cfg.getDouble("offset.anchor-back", 0.08);
        this.balloonH = (float) cfg.getDouble("offset.balloon-height", 3.45);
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
                ent.setInvisible(true);
                ent.setInvulnerable(true);
                ent.setCollidable(false);
                ent.setPersistent(false);
                ent.setRemoveWhenFarAway(true);
                ent.setCanPickupItems(false);
                ent.setAware(false);
            });
            if (!c.isValid()) {
                leashBlocked = true;
                return null;
            }
            plugin.trackEntity(c.getUniqueId());
            c.setLeashHolder(holder);
            return c;
        } catch (Throwable ex) {
            leashBlocked = true;
            return null;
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

        // Handle world change or long teleport cleanly (avoids vanilla 10-block leash snap!)
        double targetYawRad = Math.toRadians(pLoc.getYaw());
        if (!hasYaw) {
            smoothYawRad = targetYawRad;
            hasYaw = true;
        } else {
            // Smoothly follow body turn so balloon lazily arcs around corners!
            smoothYawRad += shortestAngleDelta(smoothYawRad, targetYawRad) * 0.14;
        }

        double fwdX = -Math.sin(smoothYawRad);
        double fwdZ = Math.cos(smoothYawRad);
        double rightX = -fwdZ; // player's RIGHT side in world space
        double rightZ = fwdX;

        if (lastWorld == null || !world.equals(lastWorld)) {
            destroy();
            lastWorld = world;
            hasPos = false;
            leashBlocked = false;
        }

        // Continuous organic idle sway & buoyancy phase
        double speedH = Math.sqrt(velX * velX + velZ * velZ);
        double dt = 0.05;
        phase = (phase + dt * (1.65 + Math.min(1.5, speedH * 3.8))) % (Math.PI * 200.0);
        spinPhase = (spinPhase + dt * (3.1 + Math.min(2.4, speedH * 5.0))) % (Math.PI * 200.0);

        // Resting floating target cleanly ABOVE head & rank nametag!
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
                // Far teleport (e.g. /spawn, warp, pearl) -> snap smoothly behind player
                destroy();
                posX = tgtX; posY = tgtY; posZ = tgtZ;
                velX = 0.0; velY = 0.0; velZ = 0.0;
            }
        }

        // Spring-damper physics step (underdamped buoyancy -> swings & settles gracefully!)
        velX = (velX + (tgtX - posX) * stiffness) * damping;
        velY = (velY + (tgtY - posY) * (stiffness * 0.85)) * damping;
        velZ = (velZ + (tgtZ - posZ) * stiffness) * damping;
        posX += velX;
        posY += velY;
        posZ += velZ;

        // Hard spherical tether constraint around player shoulder (string NEVER overstretches or snaps!)
        double shX = pLoc.getX();
        double shY = pLoc.getY() + 1.15;
        double shZ = pLoc.getZ();
        double rx = posX - shX, ry = posY - shY, rz = posZ - shZ;
        double rLen = Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (rLen > maxDist) {
            double k = maxDist / rLen;
            posX = shX + rx * k;
            posY = shY + ry * k;
            posZ = shZ + rz * k;
            // Bleed outward radial velocity like a real taut string!
            double nx = rx / rLen, ny = ry / rLen, nz = rz / rLen;
            double vDot = velX * nx + velY * ny + velZ * nz;
            if (vDot > 0.0) {
                velX -= vDot * nx * 0.85;
                velY -= vDot * ny * 0.85;
                velZ -= vDot * nz * 0.85;
            }
        }
        // Keep balloon floating above player's eye level
        if (posY < pLoc.getY() + 2.1) {
            posY = pLoc.getY() + 2.1;
            if (velY < 0) velY *= -0.2;
        }

        Location knotLoc = new Location(world, posX, posY, posZ);
        Location leashLoc = new Location(world, posX, posY - 0.14, posZ);

        boolean wantLeash = useLeashMode && !leashBlocked;
        if (!isCoreAlive(world)) {
            destroy();
            bodyDisplay = spawnPart(world, knotLoc, type.bodyCmd(), type.emissive());
            fxDisplay = spawnPart(world, knotLoc, type.fxCmd(), type.emissive());
        }

        // 1. Native flexible curved Minecraft LEASH (0ms lag on sprint, never breaks/floats!)
        if (wantLeash) {
            if (leashMob == null || !leashMob.isValid() || !world.equals(leashMob.getWorld())) {
                if (leashMob != null) {
                    plugin.untrackEntity(leashMob.getUniqueId());
                    leashMob.setLeashHolder(null);
                    leashMob.remove();
                    leashMob = null;
                }
                leashMob = spawnLeashAnchor(world, leashLoc, player);
            }
            if (leashMob != null && leashMob.isValid()) {
                // Keep vanilla leash permanently attached (guards against edge-case plugin events!)
                if (!leashMob.isLeashed() || !player.equals(leashMob.getLeashHolder())) {
                    leashMob.setLeashHolder(player);
                }
                leashMob.teleport(leashLoc);
                if (ropeDisplay != null) {
                    plugin.untrackEntity(ropeDisplay.getUniqueId());
                    ropeDisplay.remove();
                    ropeDisplay = null;
                }
            } else {
                wantLeash = false; // Region plugin blocked Chicken spawn -> seamless thin rope fallback
            }
        }

        if (!wantLeash) {
            double ax = pLoc.getX() + rightX * anchorR - fwdX * anchorB;
            double ay = pLoc.getY() + anchorH;
            double az = pLoc.getZ() + rightZ * anchorR - fwdZ * anchorB;
            if (ropeDisplay == null || !ropeDisplay.isValid() || !world.equals(ropeDisplay.getWorld())) {
                ropeDisplay = spawnPart(world, knotLoc, ropeCmd, false);
            }
            Vector3f ropeVec = new Vector3f((float) (posX - ax), (float) (posY - ay), (float) (posZ - az));
            float ropeLen = Math.max(0.05f, ropeVec.length());
            Quaternionf ropeRot = new Quaternionf().rotationTo(UP, new Vector3f(ropeVec).normalize());
            ropeDisplay.teleport(new Location(world, (ax + posX) * 0.5, (ay + posY) * 0.5, (az + posZ) * 0.5));
            ropeDisplay.setTransformation(new Transformation(
                    new Vector3f(), ropeRot, new Vector3f(ropeThickness, ropeLen, ropeThickness), new Quaternionf()
            ));
            ropeDisplay.setInterpolationDelay(0);
        }

        // 2. FIXED orientation + aerodynamic velocity tilt!
        // Java ItemDisplayTransform.NONE automatically rotates model by 180° Y (model -Z faces +Z at rotY=0!).
        // Therefore rotY(-smoothYawRad) aligns front (-Z in model, e.g. Pilot Ghast goggles & Biplane nose)
        // straight forward along player look direction (-sin(yaw), 0, cos(yaw))!
        double lagX = tgtX - posX;
        double lagZ = tgtZ - posZ;
        double lagFwd = lagX * fwdX + lagZ * fwdZ;     // >0 when player runs forward ahead of balloon
        double lagRight = lagX * rightX + lagZ * rightZ;

        double tiltPitchDeg = clamp(-lagFwd * moveTiltDeg * 1.45, -30.0, 20.0) + Math.sin(phase * 0.85) * 5.0;
        double tiltRollDeg = clamp(lagRight * moveTiltDeg * 1.25, -24.0, 24.0) + Math.cos(phase * 0.62) * 4.5;
        double swayYawDeg = Math.sin(phase * 0.45) * 9.0;

        float bodyYaw = (float) (-smoothYawRad + Math.toRadians(swayYawDeg));
        float bodyPitch = (float) Math.toRadians(tiltPitchDeg);
        float bodyRoll = (float) Math.toRadians(tiltRollDeg);
        Quaternionf bodyRot = new Quaternionf().rotateYXZ(bodyYaw, bodyPitch, bodyRoll);

        bodyDisplay.teleport(knotLoc);
        bodyDisplay.setTransformation(new Transformation(
                new Vector3f(), bodyRot, new Vector3f(scale, scale, scale), new Quaternionf()
        ));
        bodyDisplay.setInterpolationDelay(0);

        // 3. Articulated FX bone rotated around TRUE ItemDisplay-flipped pivot (-p.x, p.y, -p.z)!
        Vector3f rawPivot = type.fxPivot();
        Vector3f worldPivotOffset = new Vector3f(-rawPivot.x * scale, rawPivot.y * scale, -rawPivot.z * scale);
        bodyRot.transform(worldPivotOffset);
        Location fxLoc = new Location(world, posX + worldPivotOffset.x, posY + worldPivotOffset.y, posZ + worldPivotOffset.z);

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

        Quaternionf fxWorldRot = new Quaternionf(bodyRot).mul(fxLocalRot);
        fxDisplay.teleport(fxLoc);
        fxDisplay.setTransformation(new Transformation(fxShift, fxWorldRot, fxScale, new Quaternionf()));
        fxDisplay.setInterpolationDelay(0);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private boolean isCoreAlive(World world) {
        return bodyDisplay != null && bodyDisplay.isValid() && world.equals(bodyDisplay.getWorld())
                && fxDisplay != null && fxDisplay.isValid() && world.equals(fxDisplay.getWorld());
    }

    public void destroy() {
        if (leashMob != null) {
            plugin.untrackEntity(leashMob.getUniqueId());
            try { leashMob.setLeashHolder(null); } catch (Throwable ignored) {}
            leashMob.remove();
            leashMob = null;
        }
        if (ropeDisplay != null) {
            plugin.untrackEntity(ropeDisplay.getUniqueId());
            ropeDisplay.remove();
            ropeDisplay = null;
        }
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
    }
}
