package net.celestiaearth.wings;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.util.EulerAngle;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.geysermc.floodgate.api.FloodgateApi;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.UUID;

/**
 * CelestiaWings v1.4.0 — Epic 3.5-block Mid-Back Fit + Clean Stepped Pixel-Art Animation (Java v12 + Bedrock v19 1:1):
 *  - Stepped pixel-frame cadence: 4 fps IDLE, 8 fps RUN (6 crisp frames: 0/60/120/180/240/300 deg)
 *  - Clean minimal motion ONLY (zero roll wobble, zero halo spin, zero charm sway, zero FX twist, zero clutter!)
 *  - Nested hierarchy: wing_left -> (left_tip, charm_l), wing_right -> (right_tip, charm_r), plus wing_halo & wing_fx_l/r
 *  - Only sends ItemDisplay transform packets when quantized pixel frame changes!
 *
 *  Pose-bus state channels (headPose = ZERO):
 *    bodyPose     (q.variant)        -> (ampDeg, speedDummy, sweepDeg)
 *    leftArmPose  (q.trade_tier)     -> (spreadDeg, pitchDeg, tipFlexDeg)
 *    rightArmPose (q.max_trade_tier) -> (0, bobAmp*10, charmAmpDeg)
 */
public final class ActiveWing {

    private static final float SPINE_X = 0.0f;
    private static final float HINGE_X = 28.0f / 64.0f; // 0.4375 base blocks outward from spine
    private static final float CHARM_X = HINGE_X * 0.85f;
    private static final float CHARM_Y = -0.15f;
    private static final float HALO_Y  = 0.16f;
    private static final float FX_Y    = 0.24f;

    private final CelestiaWingsPlugin plugin;
    private final UUID ownerId;
    private final WingCatalog.WingSpec spec;

    private ItemDisplay leftDisp, leftTipDisp, rightDisp, rightTipDisp;
    private ItemDisplay charmLDisp, charmRDisp, haloDisp, fxLDisp, fxRDisp;

    private ArmorStand bedrockStand;
    private final int[][] lastStandPose = new int[3][3];
    private boolean standPoseInit = false;

    private float smoothYaw;
    private float clockSec = 0f;
    private int lastStep = Integer.MIN_VALUE;
    private boolean lastMoving = false;
    private float lastScale = -1f;

    private double prevX, prevY, prevZ;
    private boolean hasPrevPos = false;
    private boolean isMovingState = false;

    private int tickCount = 0;
    private final Particle.DustOptions dust;

    public ActiveWing(CelestiaWingsPlugin plugin, Player owner, WingCatalog.WingSpec spec) {
        this.plugin = plugin;
        this.ownerId = owner.getUniqueId();
        this.spec = spec;
        this.smoothYaw = owner.getBodyYaw();
        this.dust = new Particle.DustOptions(spec.particleColor(), 0.72f);
        spawn(owner);
    }

    public WingCatalog.WingSpec spec() {
        return spec;
    }

    private ItemStack createModelItem(int cmd) {
        ItemStack stack = new ItemStack(Material.PAPER);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            CustomModelDataComponent cmdComp = meta.getCustomModelDataComponent();
            cmdComp.setFloats(List.of((float) cmd));
            meta.setCustomModelDataComponent(cmdComp);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private void spawn(Player owner) {
        World world = owner.getWorld();
        Location loc = computeAnchor(owner);
        int interp = Math.max(0, plugin.getConfig().getInt("settings.interpolation-duration", 0));
        int tport  = Math.max(0, plugin.getConfig().getInt("settings.teleport-duration", 1));

        leftDisp     = spawnBone(world, loc, spec.leftCmd(), interp, tport);
        leftTipDisp  = spawnBone(world, loc, spec.leftTipCmd(), interp, tport);
        rightDisp    = spawnBone(world, loc, spec.rightCmd(), interp, tport);
        rightTipDisp = spawnBone(world, loc, spec.rightTipCmd(), interp, tport);
        charmLDisp   = spawnBone(world, loc, spec.charmLCmd(), interp, tport);
        charmRDisp   = spawnBone(world, loc, spec.charmRCmd(), interp, tport);
        haloDisp     = spawnBone(world, loc, spec.haloCmd(), interp, tport);
        fxLDisp      = spawnBone(world, loc, spec.fxLCmd(), interp, tport);
        fxRDisp      = spawnBone(world, loc, spec.fxRCmd(), interp, tport);

        bedrockStand = world.spawn(loc.clone().add(0, -1.50, 0), ArmorStand.class, stand -> {
            stand.setPersistent(false);
            stand.setInvisible(true);
            stand.setInvulnerable(true);
            stand.setGravity(false);
            stand.setMarker(true);
            stand.setBasePlate(false);
            stand.setArms(false);
            stand.setSmall(false);
            stand.setSilent(true);
            stand.setCanPickupItems(false);
            stand.setHeadPose(EulerAngle.ZERO);
            stand.setBodyPose(EulerAngle.ZERO);
            stand.setLeftArmPose(EulerAngle.ZERO);
            stand.setRightArmPose(EulerAngle.ZERO);
            stand.setLeftLegPose(EulerAngle.ZERO);
            stand.setRightLegPose(EulerAngle.ZERO);
            stand.getEquipment().setHelmet(createModelItem(spec.fullCmd()));
        });
        standPoseInit = false;
        lastStep = Integer.MIN_VALUE;

        for (Player viewer : Bukkit.getOnlinePlayers()) {
            applyVisibility(viewer);
        }
        tick(owner);
    }

    private ItemDisplay spawnBone(World world, Location loc, int cmd, int interp, int tport) {
        return world.spawn(loc, ItemDisplay.class, disp -> {
            disp.setPersistent(false);
            disp.setItemStack(createModelItem(cmd));
            disp.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            disp.setBillboard(Display.Billboard.FIXED);
            disp.setTeleportDuration(tport);
            disp.setInterpolationDuration(interp);
            disp.setInterpolationDelay(0);
            disp.setBrightness(new Display.Brightness(15, 15));
            disp.setViewRange(1.25f);
        });
    }

    public void applyVisibility(Player viewer) {
        boolean isBedrock = false;
        if (Bukkit.getPluginManager().isPluginEnabled("floodgate")) {
            try {
                isBedrock = FloodgateApi.getInstance().isFloodgatePlayer(viewer.getUniqueId());
            } catch (Throwable ignored) {}
        }
        boolean hideSelf = plugin.getConfig().getBoolean("settings.hide-self-in-first-person", false)
                && viewer.getUniqueId().equals(ownerId);
        if (hideSelf) {
            hideAllJava(viewer);
            hide(viewer, bedrockStand);
            return;
        }
        if (isBedrock) {
            hideAllJava(viewer);
            show(viewer, bedrockStand);
        } else {
            show(viewer, leftDisp); show(viewer, leftTipDisp);
            show(viewer, rightDisp); show(viewer, rightTipDisp);
            show(viewer, charmLDisp); show(viewer, charmRDisp);
            show(viewer, haloDisp);
            show(viewer, fxLDisp); show(viewer, fxRDisp);
            hide(viewer, bedrockStand);
        }
    }

    private void hideAllJava(Player viewer) {
        hide(viewer, leftDisp); hide(viewer, leftTipDisp);
        hide(viewer, rightDisp); hide(viewer, rightTipDisp);
        hide(viewer, charmLDisp); hide(viewer, charmRDisp);
        hide(viewer, haloDisp);
        hide(viewer, fxLDisp); hide(viewer, fxRDisp);
    }

    private void hide(Player p, Entity e) {
        if (e != null && e.isValid()) p.hideEntity(plugin, e);
    }

    private void show(Player p, Entity e) {
        if (e != null && e.isValid()) p.showEntity(plugin, e);
    }

    private Location computeAnchor(Player owner) {
        Location ol = owner.getLocation();
        double backOff = plugin.getConfig().getDouble("settings.back-offset", 0.28);
        double shHeight = plugin.getConfig().getDouble("settings.shoulder-height", 1.18);
        if (owner.isSneaking()) {
            shHeight -= plugin.getConfig().getDouble("settings.sneak-drop", 0.10);
            backOff += 0.06;
        }
        if (owner.isGliding()) {
            shHeight -= 0.35;
            backOff -= 0.06;
        }
        double yawRad = Math.toRadians(smoothYaw);
        double fwdX = -Math.sin(yawRad);
        double fwdZ = Math.cos(yawRad);
        Vector vel = owner.getVelocity();
        double lead = plugin.getConfig().getDouble("settings.velocity-lead", 0.22);
        return new Location(
                ol.getWorld(),
                ol.getX() - fwdX * backOff + vel.getX() * lead,
                ol.getY() + shHeight + Math.max(-0.20, Math.min(0.20, vel.getY() * lead * 0.5)),
                ol.getZ() - fwdZ * backOff + vel.getZ() * lead,
                smoothYaw,
                0f
        );
    }

    public boolean tick(Player owner) {
        if (owner == null || !owner.isOnline() || owner.isDead()) return false;
        if (leftDisp == null || !leftDisp.isValid() || bedrockStand == null || !bedrockStand.isValid()) {
            return false;
        }
        if (!owner.getWorld().equals(leftDisp.getWorld())) {
            destroy();
            smoothYaw = owner.getBodyYaw();
            hasPrevPos = false;
            spawn(owner);
            return true;
        }

        // Smooth facing follow (rigid attachment, ZERO sway wobble!)
        float yawDelta = angleDiff(smoothYaw, owner.getBodyYaw());
        smoothYaw += yawDelta * 0.36f;

        Location ol = owner.getLocation();
        double dx = 0.0, dy = 0.0, dz = 0.0;
        if (hasPrevPos) {
            dx = ol.getX() - prevX;
            dy = ol.getY() - prevY;
            dz = ol.getZ() - prevZ;
            if (dx * dx + dy * dy + dz * dz > 6.25) {
                dx = dy = dz = 0.0;
            }
        }
        prevX = ol.getX(); prevY = ol.getY(); prevZ = ol.getZ();
        hasPrevPos = true;

        double hSpeed = Math.hypot(dx, dz);
        boolean airborne = owner.isFlying() || owner.isGliding() || Math.abs(dy) > 0.14;

        // Clean minimal pixel states (matching Bedrock v19 1:1!)
        float ampDeg, sweepDeg, spreadDeg, pitchDeg, tipDeg, bobUnits, charmDeg;
        if (owner.isGliding()) {
            ampDeg = 6f;  sweepDeg = 28f; spreadDeg = 14f; pitchDeg = 18f; tipDeg = 8f;  bobUnits = 0.4f; charmDeg = 4f;
            isMovingState = true;
        } else if (owner.isFlying() || (airborne && dy > 0.08)) {
            ampDeg = 22f; sweepDeg = 18f; spreadDeg = 6f;  pitchDeg = 8f;  tipDeg = 14f; bobUnits = 0.8f; charmDeg = 8f;
            isMovingState = true;
        } else if (owner.isSprinting() || hSpeed > 0.24) {
            ampDeg = 18f; sweepDeg = 18f; spreadDeg = 4f;  pitchDeg = 8f;  tipDeg = 12f; bobUnits = 0.7f; charmDeg = 6f;
            isMovingState = true;
        } else if (owner.isSneaking()) {
            ampDeg = 1.5f; sweepDeg = 6f; spreadDeg = -2f; pitchDeg = 8f;  tipDeg = 1f;  bobUnits = 0.5f; charmDeg = 1f;
            isMovingState = false;
        } else if (hSpeed > 0.04) {
            ampDeg = 10f; sweepDeg = 12f; spreadDeg = 3f;  pitchDeg = 4f;  tipDeg = 7f;  bobUnits = 0.7f; charmDeg = 4f;
            isMovingState = true;
        } else {
            ampDeg = 2.5f; sweepDeg = 8f; spreadDeg = 2f;  pitchDeg = 1f;  tipDeg = 2f;  bobUnits = 0.8f; charmDeg = 2f;
            isMovingState = false;
        }

        // Always keep anchor locked snugly to the player's back every tick!
        Location anchor = computeAnchor(owner);
        leftDisp.teleport(anchor); leftTipDisp.teleport(anchor);
        rightDisp.teleport(anchor); rightTipDisp.teleport(anchor);
        charmLDisp.teleport(anchor); charmRDisp.teleport(anchor);
        haloDisp.teleport(anchor);
        fxLDisp.teleport(anchor); fxRDisp.teleport(anchor);
        bedrockStand.teleport(anchor.clone().add(0, -1.50, 0));
        bedrockStand.setRotation(smoothYaw, 0f);

        // Clean stepped PIXEL-ART animation (4 fps IDLE, 8 fps RUN; 6 crisp frames!)
        clockSec = (clockSec + 0.05f) % 3600.0f;
        float rateHz = (ampDeg > 8.0f) ? 8.0f : 4.0f;
        int qstep = (int) Math.floor(clockSec * rateHz);
        float scale = (float) (spec.baseScale() * plugin.getConfig().getDouble("settings.global-scale", 1.75));
        int interp = Math.max(0, plugin.getConfig().getInt("settings.interpolation-duration", 0));

        if (qstep != lastStep || isMovingState != lastMoving || Math.abs(scale - lastScale) > 0.001f) {
            lastStep = qstep;
            lastMoving = isMovingState;
            lastScale = scale;

            double pRad = Math.toRadians(qstep * 60.0);
            float flapDeg  = (float) (Math.sin(pRad) * ampDeg);
            float tFlapDeg = (float) (Math.sin(pRad - Math.toRadians(60.0)) * tipDeg);
            float bobAmpB  = bobUnits / 16.0f; // blocks!
            float wingBob  = (float) (Math.sin(pRad) * bobAmpB);
            float haloBob  = (float) (Math.sin(pRad - Math.toRadians(60.0)) * bobAmpB * 1.15f);
            float cBob     = (float) (Math.sin(pRad - Math.toRadians(120.0)) * bobAmpB * 0.50f);
            float cPitch   = (float) (Math.sin(pRad - Math.toRadians(120.0)) * charmDeg);
            float fxBob    = (float) (Math.sin(pRad - Math.toRadians(120.0)) * bobAmpB * 1.25f);

            // Clean rotations: NO roll wobble, NO halo spin, NO charm sway, NO FX twist!
            float jPitch = rad(pitchDeg);
            float jSpread = rad(spreadDeg);
            Quaternionf qLeftIn   = new Quaternionf().rotateX(jPitch).rotateY(-rad(sweepDeg + flapDeg)).rotateZ(jSpread);
            Quaternionf qLeftTip  = new Quaternionf().rotateY(-rad(tFlapDeg));
            Quaternionf qRightIn  = new Quaternionf().rotateX(jPitch).rotateY(rad(sweepDeg + flapDeg)).rotateZ(-jSpread);
            Quaternionf qRightTip = new Quaternionf().rotateY(rad(tFlapDeg));
            Quaternionf qCharm    = new Quaternionf().rotateX(rad(cPitch));

            Vector3f pLeftS  = new Vector3f(SPINE_X * scale, 0f, 0f);
            Vector3f pLeftH  = new Vector3f(HINGE_X * scale, 0f, 0f);
            Vector3f pCharmL = new Vector3f(CHARM_X * scale, CHARM_Y * scale, 0f);
            Matrix4f mLeftIn = new Matrix4f().translation(0f, wingBob, 0f)
                    .translate(pLeftS).rotate(qLeftIn).translate(-pLeftS.x, -pLeftS.y, -pLeftS.z);
            Matrix4f mLeftTip = new Matrix4f(mLeftIn)
                    .translate(pLeftH).rotate(qLeftTip).translate(-pLeftH.x, -pLeftH.y, -pLeftH.z);
            Matrix4f mCharmL = new Matrix4f(mLeftIn).translate(0f, cBob, 0f)
                    .translate(pCharmL).rotate(qCharm).translate(-pCharmL.x, -pCharmL.y, -pCharmL.z);

            Vector3f pRightS = new Vector3f(-SPINE_X * scale, 0f, 0f);
            Vector3f pRightH = new Vector3f(-HINGE_X * scale, 0f, 0f);
            Vector3f pCharmR = new Vector3f(-CHARM_X * scale, CHARM_Y * scale, 0f);
            Matrix4f mRightIn = new Matrix4f().translation(0f, wingBob, 0f)
                    .translate(pRightS).rotate(qRightIn).translate(-pRightS.x, -pRightS.y, -pRightS.z);
            Matrix4f mRightTip = new Matrix4f(mRightIn)
                    .translate(pRightH).rotate(qRightTip).translate(-pRightH.x, -pRightH.y, -pRightH.z);
            Matrix4f mCharmR = new Matrix4f(mRightIn).translate(0f, cBob, 0f)
                    .translate(pCharmR).rotate(qCharm).translate(-pCharmR.x, -pCharmR.y, -pCharmR.z);

            Matrix4f mHalo = new Matrix4f().translation(0f, haloBob, 0f);
            Matrix4f mFx   = new Matrix4f().translation(0f, fxBob, 0f);

            applyMatrix(leftDisp,     mLeftIn,   scale, interp);
            applyMatrix(leftTipDisp,  mLeftTip,  scale, interp);
            applyMatrix(rightDisp,    mRightIn,  scale, interp);
            applyMatrix(rightTipDisp, mRightTip, scale, interp);
            applyMatrix(charmLDisp,   mCharmL,   scale, interp);
            applyMatrix(charmRDisp,   mCharmR,   scale, interp);
            applyMatrix(haloDisp,     mHalo,     scale, interp);
            applyMatrix(fxLDisp,      mFx,       scale, interp);
            applyMatrix(fxRDisp,      mFx,       scale, interp);
        }

        syncBedrockState(ampDeg, sweepDeg, spreadDeg, pitchDeg, tipDeg, bobUnits, charmDeg);

        tickCount++;
        if (plugin.getConfig().getBoolean("settings.particles", false)) {
            int pInt = Math.max(4, plugin.getConfig().getInt("settings.particle-interval-ticks", 10));
            if (tickCount % pInt == 0) {
                double yawRad = Math.toRadians(smoothYaw);
                double rightX = -Math.cos(yawRad);
                double rightZ = -Math.sin(yawRad);
                double side = (tickCount % (pInt * 2) == 0) ? 1.0 : -1.0;
                Location pLoc = anchor.clone().add(rightX * 1.15 * side, (Math.random() - 0.35) * 0.85, rightZ * 1.15 * side);
                anchor.getWorld().spawnParticle(Particle.DUST, pLoc, 1, 0.08, 0.08, 0.08, 0.0, dust);
            }
        }
        return true;
    }

    private void applyMatrix(ItemDisplay disp, Matrix4f mat, float s, int interp) {
        if (disp == null || !disp.isValid()) return;
        Vector3f trans = mat.getTranslation(new Vector3f());
        Quaternionf rot = mat.getUnnormalizedRotation(new Quaternionf()).normalize();
        Transformation tr = new Transformation(trans, rot, new Vector3f(s, s, s), new Quaternionf());
        disp.setInterpolationDelay(0);
        disp.setInterpolationDuration(interp);
        disp.setTransformation(tr);
    }

    private void syncBedrockState(float ampDeg, float sweepDeg, float spreadDeg,
                                  float pitchDeg, float tipDeg, float bobUnits, float charmDeg) {
        if (bedrockStand == null || !bedrockStand.isValid()) return;

        int[] p0 = {clampInt(Math.round(ampDeg), -90, 90), 20, clampInt(Math.round(sweepDeg), -90, 90)};
        int[] p1 = {clampInt(Math.round(spreadDeg), -45, 70), clampInt(Math.round(pitchDeg), -45, 70), clampInt(Math.round(tipDeg), 0, 70)};
        int[] p2 = {0, clampInt(Math.round(bobUnits * 10.0f), 2, 22), clampInt(Math.round(charmDeg), 0, 60)};

        if (!standPoseInit || changed(0, p0)) { bedrockStand.setBodyPose(eulerDeg(p0));     save(0, p0); }
        if (!standPoseInit || changed(1, p1)) { bedrockStand.setLeftArmPose(eulerDeg(p1));  save(1, p1); }
        if (!standPoseInit || changed(2, p2)) { bedrockStand.setRightArmPose(eulerDeg(p2)); save(2, p2); }
        standPoseInit = true;
    }

    private boolean changed(int idx, int[] v) {
        return lastStandPose[idx][0] != v[0] || lastStandPose[idx][1] != v[1] || lastStandPose[idx][2] != v[2];
    }
    private void save(int idx, int[] v) {
        lastStandPose[idx][0] = v[0]; lastStandPose[idx][1] = v[1]; lastStandPose[idx][2] = v[2];
    }
    private static float rad(float deg) { return (float) Math.toRadians(deg); }
    private static int clampInt(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    private static EulerAngle eulerDeg(int[] d) { return new EulerAngle(Math.toRadians(d[0]), Math.toRadians(d[1]), Math.toRadians(d[2])); }
    private static float angleDiff(float from, float to) { return ((to - from + 540f) % 360f) - 180f; }

    public void destroy() {
        removeSafe(leftDisp); removeSafe(leftTipDisp);
        removeSafe(rightDisp); removeSafe(rightTipDisp);
        removeSafe(charmLDisp); removeSafe(charmRDisp);
        removeSafe(haloDisp);
        removeSafe(fxLDisp); removeSafe(fxRDisp);
        removeSafe(bedrockStand);
        leftDisp = leftTipDisp = rightDisp = rightTipDisp = charmLDisp = charmRDisp = haloDisp = fxLDisp = fxRDisp = null;
        bedrockStand = null;
    }

    private static void removeSafe(Entity e) {
        if (e != null && e.isValid()) e.remove();
    }
}
