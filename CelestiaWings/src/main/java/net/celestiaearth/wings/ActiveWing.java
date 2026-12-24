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
 * CelestiaWings v1.3.0 — 9-Bone Multi-Part Articulated Dual-Renderer (Java v12 + Bedrock v18):
 *  - wing_left -> wing_left_tip + wing_charm_l (nested child -> cords NEVER detach when flapping!)
 *  - wing_right -> wing_right_tip + wing_charm_r (hanging lanterns, clouds, lotus, gifts, bells, ornaments!)
 *  - wing_halo (center halo / gothic arch / crown / star / center red lantern — independent -55° hover + gentle spin!)
 *  - wing_fx_l / wing_fx_r (floating petals, stars, fire orbs, runes, embers — independent -130° levitation!)
 *  - ZERO wobble, ZERO rubber shear, exact position-delta WASD walk/sprint detection!
 *
 *  Pose-bus state channels (headPose = ZERO):
 *    bodyPose     (q.variant)        -> (ampDeg, speedDeg/4, sweepDeg)
 *    leftArmPose  (q.trade_tier)     -> (spreadDeg, pitchDeg, tipFlexDeg)
 *    rightArmPose (q.max_trade_tier) -> (turnSwayDeg, bobAmp*10, charmAmpDeg)
 */
public final class ActiveWing {

    // Exact match to build_wings_v12_v18.py (J_SPINE_X=8.0, J_HALF_W=16.0, HINGE_U=36/64)
    private static final float SPINE_X   = 0.0f;
    private static final float HINGE_X   = 28.0f / 64.0f; // 0.4375 blocks outward from spine
    private static final float CHARM_X   = HINGE_X * 0.85f;
    private static final float CHARM_Y   = -0.15f;
    private static final float HALO_Y    = 0.16f;
    private static final float FX_Y      = 0.24f;

    private final CelestiaWingsPlugin plugin;
    private final UUID ownerId;
    private final WingCatalog.WingSpec spec;

    private ItemDisplay leftDisp;
    private ItemDisplay leftTipDisp;
    private ItemDisplay rightDisp;
    private ItemDisplay rightTipDisp;
    private ItemDisplay charmLDisp;
    private ItemDisplay charmRDisp;
    private ItemDisplay haloDisp;
    private ItemDisplay fxLDisp;
    private ItemDisplay fxRDisp;

    private ArmorStand bedrockStand;
    private final int[][] lastStandPose = new int[3][3];
    private boolean standPoseInit = false;

    private float smoothYaw;
    private float smoothSwayDeg = 0f;
    private float phaseDeg = 0f;

    private double prevX, prevY, prevZ;
    private boolean hasPrevPos = false;
    private boolean isMovingState = false;

    // Smoothly interpolated motion parameters (exact 1:1 match to Bedrock v18 Molang defaults!)
    private float curAmpDeg     = 3.5f;
    private float curSpeedDeg   = 92.0f;
    private float curSweepDeg   = 10.0f;
    private float curSpreadDeg  = 4.0f;
    private float curPitchDeg   = 2.0f;
    private float curTipFlexDeg = 3.0f;
    private float curBobAmp     = 0.069f;  // Java blocks (1.1 Bedrock units!)
    private float curCharmDeg   = 4.0f;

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
        int interp = Math.max(1, plugin.getConfig().getInt("settings.interpolation-duration", 2));
        int tport  = Math.max(1, plugin.getConfig().getInt("settings.teleport-duration", 2));

        leftDisp     = spawnBone(world, loc, spec.leftCmd(), interp, tport);
        leftTipDisp  = spawnBone(world, loc, spec.leftTipCmd(), interp, tport);
        rightDisp    = spawnBone(world, loc, spec.rightCmd(), interp, tport);
        rightTipDisp = spawnBone(world, loc, spec.rightTipCmd(), interp, tport);
        charmLDisp   = spawnBone(world, loc, spec.charmLCmd(), interp, tport);
        charmRDisp   = spawnBone(world, loc, spec.charmRCmd(), interp, tport);
        haloDisp     = spawnBone(world, loc, spec.haloCmd(), interp, tport);
        fxLDisp      = spawnBone(world, loc, spec.fxLCmd(), interp, tport);
        fxRDisp      = spawnBone(world, loc, spec.fxRCmd(), interp, tport);

        Location standLoc = loc.clone().add(0, -1.50, 0);
        bedrockStand = world.spawn(standLoc, ArmorStand.class, stand -> {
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
            disp.setViewRange(0.95f);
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
        double backOff = plugin.getConfig().getDouble("settings.back-offset", 0.24);
        double shHeight = plugin.getConfig().getDouble("settings.shoulder-height", 1.18);
        if (owner.isSneaking()) {
            shHeight -= plugin.getConfig().getDouble("settings.sneak-drop", 0.28);
            backOff += 0.08;
        }
        if (owner.isGliding()) {
            shHeight -= 0.42;
            backOff -= 0.08;
        }
        double yawRad = Math.toRadians(smoothYaw);
        double fwdX = -Math.sin(yawRad);
        double fwdZ = Math.cos(yawRad);
        Vector vel = owner.getVelocity();
        double lead = plugin.getConfig().getDouble("settings.velocity-lead", 0.42);
        return new Location(
                ol.getWorld(),
                ol.getX() - fwdX * backOff + vel.getX() * lead,
                ol.getY() + shHeight + Math.max(-0.25, Math.min(0.25, vel.getY() * lead * 0.6)),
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

        float yawDelta = angleDiff(smoothYaw, owner.getBodyYaw());
        smoothYaw += yawDelta * 0.30f;
        float targetSway = Math.max(-42f, Math.min(42f, yawDelta * 1.9f));
        smoothSwayDeg += (targetSway - smoothSwayDeg) * 0.22f;

        // Position-delta speed tracking (catches client WASD walk/sprint on Java & Bedrock!)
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
        prevX = ol.getX();
        prevY = ol.getY();
        prevZ = ol.getZ();
        hasPrevPos = true;

        double hSpeed = Math.hypot(dx, dz);
        boolean airborne = owner.isFlying() || owner.isGliding() || Math.abs(dy) > 0.14;

        float tgtAmp, tgtSpeed, tgtSweep, tgtSpread, tgtPitch, tgtTip, tgtBob, tgtCharm;
        if (owner.isGliding()) {
            tgtAmp = 9f;   tgtSpeed = 215f; tgtSweep = 34f; tgtSpread = 22f; tgtPitch = 26f; tgtTip = 12f; tgtBob = 0.025f; tgtCharm = 6f;
            isMovingState = true;
        } else if (owner.isFlying() || (airborne && dy > 0.08)) {
            tgtAmp = 36f;  tgtSpeed = 305f; tgtSweep = 22f; tgtSpread = 12f; tgtPitch = 10f; tgtTip = 24f; tgtBob = 0.056f; tgtCharm = 12f;
            isMovingState = true;
        } else if (airborne && dy < -0.18) {
            tgtAmp = 18f;  tgtSpeed = 200f; tgtSweep = 26f; tgtSpread = 18f; tgtPitch = 6f;  tgtTip = 16f; tgtBob = 0.044f; tgtCharm = 8f;
            isMovingState = true;
        } else if (owner.isSprinting() || hSpeed > 0.24) {
            tgtAmp = 28f;  tgtSpeed = 250f; tgtSweep = 24f; tgtSpread = 10f; tgtPitch = 13f; tgtTip = 20f; tgtBob = 0.050f; tgtCharm = 10f;
            isMovingState = true;
        } else if (owner.isSneaking()) {
            tgtAmp = 2f;   tgtSpeed = 75f;  tgtSweep = 8f;  tgtSpread = -3f; tgtPitch = 12f; tgtTip = 2f;  tgtBob = 0.032f; tgtCharm = 2f;
            isMovingState = false;
        } else if (hSpeed > 0.04) {
            tgtAmp = 16f;  tgtSpeed = 168f; tgtSweep = 16f; tgtSpread = 8f;  tgtPitch = 6f;  tgtTip = 12f; tgtBob = 0.044f; tgtCharm = 6f;
            isMovingState = true;
        } else {
            tgtAmp = 3.5f; tgtSpeed = 92f;  tgtSweep = 10f; tgtSpread = 4f;  tgtPitch = 2f;  tgtTip = 3f;  tgtBob = 0.069f; tgtCharm = 4f;
            isMovingState = false;
        }

        curAmpDeg     += (tgtAmp - curAmpDeg) * 0.14f;
        curSpeedDeg   += (tgtSpeed - curSpeedDeg) * 0.14f;
        curSweepDeg   += (tgtSweep - curSweepDeg) * 0.14f;
        curSpreadDeg  += (tgtSpread - curSpreadDeg) * 0.14f;
        curPitchDeg   += (tgtPitch - curPitchDeg) * 0.14f;
        curTipFlexDeg += (tgtTip - curTipFlexDeg) * 0.14f;
        curBobAmp     += (tgtBob - curBobAmp) * 0.14f;
        curCharmDeg   += (tgtCharm - curCharmDeg) * 0.14f;

        // Single clean phase accumulator — ZERO beat-frequency wobble!
        // Each bone lags gracefully behind the wing body (-38°, -55°, -85°, -130°).
        phaseDeg = (phaseDeg + curSpeedDeg * 0.05f) % 36000.0f;
        double pRad = Math.toRadians(phaseDeg);

        float flapDeg  = (float) ((Math.sin(pRad) + 0.10 * Math.sin(2.0 * pRad - Math.toRadians(32.0))) * curAmpDeg);
        float rollDeg  = (float) (Math.cos(pRad) * (curAmpDeg * 0.10f));
        float tFlapDeg = (float) (Math.sin(pRad - Math.toRadians(38.0)) * curTipFlexDeg);
        float tRollDeg = (float) (Math.cos(pRad - Math.toRadians(38.0)) * (curTipFlexDeg * 0.10f));

        float wingBob  = (float) (Math.sin(pRad) * curBobAmp);
        float haloBob  = (float) (Math.sin(pRad - Math.toRadians(55.0)) * curBobAmp * 1.15f);
        float haloYaw  = (float) Math.sin(pRad * 0.5) * 4.5f;
        float cPitch   = (float) Math.sin(pRad - Math.toRadians(85.0)) * curCharmDeg;
        float cRoll    = smoothSwayDeg * 0.25f;
        float cBob     = (float) (Math.sin(pRad - Math.toRadians(85.0)) * curBobAmp * 0.55f);
        float fxBob    = (float) (Math.sin(pRad - Math.toRadians(130.0)) * curBobAmp * 1.35f);
        float fxRot    = (float) Math.sin(pRad * 0.5) * 6.0f;
        float fxYaw    = (curSweepDeg + flapDeg) * 0.45f;

        // Java right-handed rotations (exact 1:1 parity with Bedrock v18!)
        float jPitch = rad(curPitchDeg);
        float jLRY   = -rad(curSweepDeg + flapDeg + smoothSwayDeg * 0.12f);
        float jLRZ   = rad(curSpreadDeg + rollDeg);
        float jRRY   = rad(curSweepDeg + flapDeg - smoothSwayDeg * 0.12f);
        float jRRZ   = -jLRZ;

        Quaternionf qLeftIn   = new Quaternionf().rotateX(jPitch).rotateY(jLRY).rotateZ(jLRZ);
        Quaternionf qLeftTip  = new Quaternionf().rotateX(jPitch * 0.25f).rotateY(-rad(tFlapDeg)).rotateZ(rad(tRollDeg));
        Quaternionf qRightIn  = new Quaternionf().rotateX(jPitch).rotateY(jRRY).rotateZ(jRRZ);
        Quaternionf qRightTip = new Quaternionf().rotateX(jPitch * 0.25f).rotateY(rad(tFlapDeg)).rotateZ(-rad(tRollDeg));
        Quaternionf qCharm    = new Quaternionf().rotateX(rad(cPitch)).rotateZ(rad(cRoll));
        Quaternionf qHalo     = new Quaternionf().rotateX(jPitch * 0.15f).rotateY(rad(haloYaw));
        Quaternionf qFxL      = new Quaternionf().rotateX(jPitch * 0.25f).rotateY(-rad(fxYaw)).rotateZ(rad(fxRot));
        Quaternionf qFxR      = new Quaternionf().rotateX(jPitch * 0.25f).rotateY(rad(fxYaw)).rotateZ(-rad(fxRot));

        Location anchor = computeAnchor(owner);
        int interp = Math.max(1, plugin.getConfig().getInt("settings.interpolation-duration", 2));
        float scale = (float) (spec.baseScale() * plugin.getConfig().getDouble("settings.global-scale", 1.0));

        leftDisp.teleport(anchor);
        leftTipDisp.teleport(anchor);
        rightDisp.teleport(anchor);
        rightTipDisp.teleport(anchor);
        charmLDisp.teleport(anchor);
        charmRDisp.teleport(anchor);
        haloDisp.teleport(anchor);
        fxLDisp.teleport(anchor);
        fxRDisp.teleport(anchor);
        bedrockStand.teleport(anchor.clone().add(0, -1.50, 0));
        bedrockStand.setRotation(smoothYaw, 0f);

        // Nested Matrix4f hierarchy -> wingtip + hanging charms stay 100% locked to their cords!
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

        // Independent floating halo/center lantern & floating FX (petals/stars/orbs/runes)!
        Vector3f pHalo = new Vector3f(0f, HALO_Y * scale, 0f);
        Matrix4f mHalo = new Matrix4f().translation(0f, haloBob, 0f)
                .translate(pHalo).rotate(qHalo).translate(-pHalo.x, -pHalo.y, -pHalo.z);

        Vector3f pFxL = new Vector3f(HINGE_X * scale, FX_Y * scale, 0f);
        Matrix4f mFxL = new Matrix4f().translation(0f, fxBob, 0f)
                .translate(pFxL).rotate(qFxL).translate(-pFxL.x, -pFxL.y, -pFxL.z);

        Vector3f pFxR = new Vector3f(-HINGE_X * scale, FX_Y * scale, 0f);
        Matrix4f mFxR = new Matrix4f().translation(0f, fxBob, 0f)
                .translate(pFxR).rotate(qFxR).translate(-pFxR.x, -pFxR.y, -pFxR.z);

        applyMatrix(leftDisp,     mLeftIn,   scale, interp);
        applyMatrix(leftTipDisp,  mLeftTip,  scale, interp);
        applyMatrix(rightDisp,    mRightIn,  scale, interp);
        applyMatrix(rightTipDisp, mRightTip, scale, interp);
        applyMatrix(charmLDisp,   mCharmL,   scale, interp);
        applyMatrix(charmRDisp,   mCharmR,   scale, interp);
        applyMatrix(haloDisp,     mHalo,     scale, interp);
        applyMatrix(fxLDisp,      mFxL,      scale, interp);
        applyMatrix(fxRDisp,      mFxR,      scale, interp);

        syncBedrockState(
                curAmpDeg, curSpeedDeg, curSweepDeg,
                curSpreadDeg, curPitchDeg, curTipFlexDeg,
                smoothSwayDeg, curBobAmp * 16.0f, curCharmDeg
        );

        tickCount++;
        if (plugin.getConfig().getBoolean("settings.particles", true)) {
            int pInt = Math.max(2, plugin.getConfig().getInt("settings.particle-interval-ticks", 5));
            int effInt = isMovingState ? Math.max(2, pInt - 2) : (pInt + 4);
            if (tickCount % effInt == 0) {
                double yawRad = Math.toRadians(smoothYaw);
                double rightX = -Math.cos(yawRad);
                double rightZ = -Math.sin(yawRad);
                double spreadDist = 0.55 + (Math.random() * 0.55);
                double side = (tickCount % (effInt * 2) == 0) ? 1.0 : -1.0;
                Location pLoc = anchor.clone().add(
                        rightX * spreadDist * side,
                        (Math.random() - 0.35) * 0.72,
                        rightZ * spreadDist * side
                );
                anchor.getWorld().spawnParticle(Particle.DUST, pLoc, 1, 0.08, 0.08, 0.08, 0.0, dust);
                if (!isMovingState && (tickCount % (effInt * 2) == 0)) {
                    anchor.getWorld().spawnParticle(Particle.END_ROD, pLoc, 1, 0.06, 0.08, 0.06, 0.005);
                }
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

    private void syncBedrockState(
            float ampDeg, float speedDeg, float sweepDeg,
            float spreadDeg, float pitchDeg, float tipFlexDeg,
            float turnSwayDeg, float bobUnits, float charmDeg) {
        if (bedrockStand == null || !bedrockStand.isValid()) return;

        int[] p0 = {
                clampInt(Math.round(ampDeg), -90, 90),
                clampInt(Math.round(speedDeg / 4.0f), 10, 99),
                clampInt(Math.round(sweepDeg), -90, 90)
        };
        int[] p1 = {
                clampInt(Math.round(spreadDeg), -45, 70),
                clampInt(Math.round(pitchDeg), -45, 70),
                clampInt(Math.round(tipFlexDeg), 0, 70)
        };
        int[] p2 = {
                clampInt(Math.round(turnSwayDeg), -60, 60),
                clampInt(Math.round(bobUnits * 10.0f), 2, 22),
                clampInt(Math.round(charmDeg), 0, 60)
        };

        if (!standPoseInit || changed(0, p0)) { bedrockStand.setBodyPose(eulerDeg(p0));     save(0, p0); }
        if (!standPoseInit || changed(1, p1)) { bedrockStand.setLeftArmPose(eulerDeg(p1));  save(1, p1); }
        if (!standPoseInit || changed(2, p2)) { bedrockStand.setRightArmPose(eulerDeg(p2)); save(2, p2); }
        standPoseInit = true;
    }

    private boolean changed(int idx, int[] v) {
        return lastStandPose[idx][0] != v[0] || lastStandPose[idx][1] != v[1] || lastStandPose[idx][2] != v[2];
    }

    private void save(int idx, int[] v) {
        lastStandPose[idx][0] = v[0];
        lastStandPose[idx][1] = v[1];
        lastStandPose[idx][2] = v[2];
    }

    private static float rad(float deg) { return (float) Math.toRadians(deg); }
    private static int clampInt(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    private static EulerAngle eulerDeg(int[] d) { return new EulerAngle(Math.toRadians(d[0]), Math.toRadians(d[1]), Math.toRadians(d[2])); }
    private static float angleDiff(float from, float to) { return ((to - from + 540f) % 360f) - 180f; }

    public void destroy() {
        removeSafe(leftDisp);
        removeSafe(leftTipDisp);
        removeSafe(rightDisp);
        removeSafe(rightTipDisp);
        removeSafe(charmLDisp);
        removeSafe(charmRDisp);
        removeSafe(haloDisp);
        removeSafe(fxLDisp);
        removeSafe(fxRDisp);
        removeSafe(bedrockStand);
        leftDisp = leftTipDisp = rightDisp = rightTipDisp = charmLDisp = charmRDisp = haloDisp = fxLDisp = fxRDisp = null;
        bedrockStand = null;
    }

    private static void removeSafe(Entity e) {
        if (e != null && e.isValid()) e.remove();
    }
}
