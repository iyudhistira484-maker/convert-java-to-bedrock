package id.celestia.balloons;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class BalloonInstance {
    private static final Vector3f UP = new Vector3f(0.0f, 1.0f, 0.0f);

    private final BalloonType type;
    private final int ropeCmd;
    private final float ropeThickness;
    private final float anchorH, anchorR, anchorB;
    private final float balloonH, balloonR, balloonB;
    private final float scale;
    private final float bobAmp, swayAmp, moveTiltDeg;
    private final int interpTicks, teleportTicks;
    private final float viewRange;

    private ItemDisplay bodyDisplay;
    private ItemDisplay fxDisplay;
    private ItemDisplay ropeDisplay;

    private double phase = 0.0;
    private double spinPhase = 0.0;
    private double smoothSpeed = 0.0;
    private Location lastLoc;

    public BalloonInstance(BalloonType type, CelestiaBalloonsPlugin plugin) {
        this.type = type;
        var cfg = plugin.getConfig();
        this.ropeCmd = cfg.getInt("rope.custom-model-data", 50931);
        this.ropeThickness = (float) cfg.getDouble("rope.thickness", 0.72);
        this.anchorH = (float) cfg.getDouble("offset.anchor-height", 1.32);
        this.anchorR = (float) cfg.getDouble("offset.anchor-right", 0.36);
        this.anchorB = (float) cfg.getDouble("offset.anchor-back", 0.08);
        this.balloonH = (float) cfg.getDouble("offset.balloon-height", 2.38);
        this.balloonR = (float) cfg.getDouble("offset.balloon-right", 0.78);
        this.balloonB = (float) cfg.getDouble("offset.balloon-back", 0.28);
        this.scale = (float) cfg.getDouble("offset.scale", 0.92);
        this.bobAmp = (float) cfg.getDouble("animation.bob-amplitude", 0.09);
        this.swayAmp = (float) cfg.getDouble("animation.sway-amplitude", 0.11);
        this.moveTiltDeg = (float) cfg.getDouble("animation.move-tilt-degrees", 22.0);
        this.interpTicks = Math.max(1, cfg.getInt("animation.interpolation-ticks", 2));
        this.teleportTicks = Math.max(1, cfg.getInt("animation.teleport-ticks", 2));
        this.viewRange = (float) cfg.getDouble("animation.view-range", 0.75);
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
        return world.spawn(loc, ItemDisplay.class, ent -> {
            ent.setItemStack(makeItem(cmd));
            ent.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            ent.setBillboard(Display.Billboard.FIXED);
            ent.setPersistent(false);
            ent.setInvulnerable(true);
            ent.setGravity(false);
            ent.setSilent(true);
            ent.setShadowRadius(0.0f);
            ent.setShadowStrength(0.0f);
            ent.setViewRange(viewRange);
            ent.setInterpolationDuration(interpTicks);
            ent.setTeleportDuration(teleportTicks);
            if (glow) {
                ent.setBrightness(new Display.Brightness(14, 14));
            }
        });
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
        if (lastLoc == null || !world.equals(lastLoc.getWorld()) || lastLoc.distanceSquared(pLoc) > 64.0) {
            destroy();
            lastLoc = pLoc.clone();
        }

        // Smooth horizontal speed tracker (EMA -> zero snappy transitions!)
        double dx = pLoc.getX() - lastLoc.getX();
        double dz = pLoc.getZ() - lastLoc.getZ();
        double instSpeed = Math.min(1.0, Math.sqrt(dx * dx + dz * dz) * 3.4);
        smoothSpeed += (instSpeed - smoothSpeed) * 0.22;
        lastLoc.setX(pLoc.getX());
        lastLoc.setY(pLoc.getY());
        lastLoc.setZ(pLoc.getZ());

        // Continuous phase progression (never stepped!)
        double dt = 0.05; // 1 tick = 50ms
        phase = (phase + dt * (1.7 + smoothSpeed * 2.1)) % (Math.PI * 200.0);
        spinPhase = (spinPhase + dt * (3.2 + smoothSpeed * 2.6)) % (Math.PI * 200.0);

        // Compute basis vectors from player body yaw (never snaps with tiny head jitter)
        double yawRad = Math.toRadians(pLoc.getYaw());
        double fwdX = -Math.sin(yawRad);
        double fwdZ = Math.cos(yawRad);
        double rightX = -fwdZ; // player's RIGHT in world space
        double rightZ = fwdX;

        // Player shoulder anchor point
        double ax = pLoc.getX() + rightX * anchorR - fwdX * anchorB;
        double ay = pLoc.getY() + anchorH;
        double az = pLoc.getZ() + rightZ * anchorR - fwdZ * anchorB;

        // Buoyant floating balloon knot point (slightly trailing behind when running!)
        double bobY = Math.sin(phase * 1.15) * bobAmp;
        double swaySide = Math.sin(phase * 0.72) * (swayAmp + smoothSpeed * 0.08);
        double swayFwd = Math.cos(phase * 0.58) * (swayAmp * 0.75) - smoothSpeed * 0.28;

        double bx = pLoc.getX() + rightX * (balloonR + swaySide) - fwdX * (balloonB - swayFwd);
        double by = pLoc.getY() + balloonH + bobY;
        double bz = pLoc.getZ() + rightZ * (balloonR + swaySide) - fwdZ * (balloonB - swayFwd);

        Location anchorLoc = new Location(world, ax, ay, az);
        Location knotLoc = new Location(world, bx, by, bz);

        if (!isAlive(world)) {
            destroy();
            ropeDisplay = spawnPart(world, anchorLoc, ropeCmd, false);
            bodyDisplay = spawnPart(world, knotLoc, type.bodyCmd(), type.emissive());
            fxDisplay = spawnPart(world, knotLoc, type.fxCmd(), type.emissive());
        }

        // 1. Update dynamic braided LEASH ROPE from shoulder -> knot (ZERO gap!)
        // Java ItemDisplay centers models at [8,8,8], so balloon_rope spans [-0.5, +0.5] along local +Y.
        // Placing the entity at the exact midpoint scales [-0.5*len, +0.5*len] onto [anchor -> knot]!
        Vector3f ropeVec = new Vector3f((float) (bx - ax), (float) (by - ay), (float) (bz - az));
        float ropeLen = Math.max(0.05f, ropeVec.length());
        Quaternionf ropeRot = new Quaternionf().rotationTo(UP, new Vector3f(ropeVec).normalize());
        Location midLoc = new Location(world, (ax + bx) * 0.5, (ay + by) * 0.5, (az + bz) * 0.5);
        ropeDisplay.teleport(midLoc);
        ropeDisplay.setTransformation(new Transformation(
                new Vector3f(0.0f, 0.0f, 0.0f),
                ropeRot,
                new Vector3f(ropeThickness, ropeLen, ropeThickness),
                new Quaternionf()
        ));
        ropeDisplay.setInterpolationDelay(0);

        // 2. Update BODY bone (centered at balloon knot -> bottom faces tether seamlessly!)
        // Model front is -Z; rotateY(PI - yaw) maps (0,0,-1) directly to player forward (-sin(yaw), 0, cos(yaw))!
        float bodyYaw = (float) (Math.PI - yawRad + Math.toRadians(Math.sin(phase * 0.45) * 9.0));
        float bodyPitch = (float) Math.toRadians(smoothSpeed * moveTiltDeg + Math.sin(phase * 0.85) * 5.0);
        float bodyRoll = (float) Math.toRadians(Math.cos(phase * 0.6) * (4.0 + smoothSpeed * 6.0));
        Quaternionf bodyRot = new Quaternionf().rotateYXZ(bodyYaw, bodyPitch, bodyRoll);

        bodyDisplay.teleport(knotLoc);
        bodyDisplay.setTransformation(new Transformation(
                new Vector3f(0.0f, 0.0f, 0.0f),
                bodyRot,
                new Vector3f(scale, scale, scale),
                new Quaternionf()
        ));
        bodyDisplay.setInterpolationDelay(0);

        // 3. Update articulated FX child bone around true transformed `fx_pivot`!
        Vector3f worldPivotOffset = type.fxPivot().mul(scale);
        bodyRot.transform(worldPivotOffset);
        Location fxLoc = new Location(world, bx + worldPivotOffset.x, by + worldPivotOffset.y, bz + worldPivotOffset.z);

        Quaternionf fxLocalRot = new Quaternionf();
        Vector3f fxScale = new Vector3f(scale, scale, scale);
        Vector3f fxShift = new Vector3f();

        switch (type.animKind()) {
            case PROPELLER_SPIN -> fxLocalRot.rotateZ((float) (spinPhase * 3.8));
            case BEAM_SPIN -> {
                fxLocalRot.rotateY((float) (spinPhase * 0.95));
                float pulse = 1.0f + (float) Math.sin(phase * 2.1) * 0.07f;
                fxScale.mul(pulse, 1.0f + (float) Math.sin(phase * 2.1) * 0.09f, pulse);
            }
            case ATMO_DRIFT -> {
                fxLocalRot.rotateY((float) (-spinPhase * 0.35)).rotateX((float) Math.sin(phase * 0.5) * 0.1f);
                float breathe = 1.0f + (float) Math.sin(phase * 1.2) * 0.03f;
                fxScale.mul(breathe);
            }
            case PENDULUM -> fxLocalRot.rotateX((float) Math.toRadians(Math.sin(phase * 0.9 - 1.0) * (6.0 + smoothSpeed * 9.0)))
                    .rotateZ((float) Math.toRadians(Math.cos(phase * 0.65 - 0.7) * (5.0 + smoothSpeed * 7.0)));
            case TENTACLE_SWAY -> fxLocalRot.rotateX((float) Math.toRadians(Math.sin(phase * 1.4) * (6.0 + smoothSpeed * 5.0)))
                    .rotateZ((float) Math.toRadians(Math.cos(phase * 1.1) * 4.5));
            case WIND_GLINT -> {
                fxShift.set(0.0f, (float) Math.sin(phase * 2.4) * 0.015f, (float) Math.sin(phase * 2.0) * 0.025f);
                fxScale.z *= 0.85f + (float) Math.sin(phase * 3.0) * 0.2f;
            }
            case KNOT_WOBBLE -> fxLocalRot.rotateX((float) Math.toRadians(Math.sin(phase * 1.2 - 0.6) * 4.5))
                    .rotateZ((float) Math.toRadians(Math.cos(phase * 0.9) * 4.5));
        }

        Quaternionf fxWorldRot = new Quaternionf(bodyRot).mul(fxLocalRot);
        fxDisplay.teleport(fxLoc);
        fxDisplay.setTransformation(new Transformation(fxShift, fxWorldRot, fxScale, new Quaternionf()));
        fxDisplay.setInterpolationDelay(0);
    }

    private boolean isAlive(World world) {
        return ropeDisplay != null && ropeDisplay.isValid() && world.equals(ropeDisplay.getWorld())
                && bodyDisplay != null && bodyDisplay.isValid() && world.equals(bodyDisplay.getWorld())
                && fxDisplay != null && fxDisplay.isValid() && world.equals(fxDisplay.getWorld());
    }

    public void destroy() {
        if (ropeDisplay != null) { ropeDisplay.remove(); ropeDisplay = null; }
        if (bodyDisplay != null) { bodyDisplay.remove(); bodyDisplay = null; }
        if (fxDisplay != null) { fxDisplay.remove(); fxDisplay = null; }
    }
}
