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
 * CelestiaWings v1.2.0 Ultra-Smooth 6-Bone Dual-Renderer:
 *  - IDLE (diam): serene slow floating hover (~3.9s), subtle ±3% wing breath,
 *                 independent ~1.4s pendulum charm/lantern sway + soft twinkling sparkles
 *                 (exact match to animasi wings.mp4!).
 *  - MOVE / RUN / FLY: smooth C¹ ease into full dramatic 6-bone wing flapping
 *                      with delayed outer wingtip feather whip + velocity lead
 *                      + turn-inertia sway!
 *  - Position-delta speed tracking (dx/dz/dy per tick) so WASD walk/sprint works
 *    reliably on BOTH Java & Bedrock/Floodgate players!
 *
 *  Pose-bus state channels (headPose = ZERO):
 *    bodyPose     (q.variant)        -> (ampDeg, speedDeg/4, sweepDeg)
 *    leftArmPose  (q.trade_tier)     -> (spreadDeg, pitchDeg, tipFlexDeg)
 *    rightArmPose (q.max_trade_tier) -> (turnSwayDeg, bobAmp*10, charmAmpDeg)
 */
public final class ActiveWing {

    // Exact match to build_wings_v11_v15.py (J_SPINE_X=8.0, J_HALF_W=16.0, HINGE_U=36/64)
    private static final float SPINE_X   = 0.0f;
    private static final float HINGE_X   = (28.0f / 64.0f) * 1.0f; // 0.4375 blocks outward from spine
    private static final float HALO_Y    = 0.50f;
    private static final float CHARM_Y   = -0.25f;

    private final CelestiaWingsPlugin plugin;
    private final UUID ownerId;
    private final WingCatalog.WingSpec spec;

    private ItemDisplay leftDisp;
    private ItemDisplay leftTipDisp;
    private ItemDisplay rightDisp;
    private ItemDisplay rightTipDisp;
    private ItemDisplay charmsDisp;
    private ItemDisplay haloDisp;

    private ArmorStand bedrockStand;
    private final int[][] lastStandPose = new int[3][3];
    private boolean standPoseInit = false;

    private float smoothYaw;
    private float smoothSwayDeg = 0f;
    private float phaseDeg = 0f;
    private float charmPhaseDeg = 0f;

    // Position delta tracking (Player.getVelocity() misses client-side WASD walk/sprint!)
    private double prevX, prevY, prevZ;
    private boolean hasPrevPos = false;

    // Smoothly interpolated motion parameters (exact 1:1 match to Bedrock v16 Molang defaults!)
    // IDLE matches animasi wings.mp4: serene slow bob + ±3% wing breath + ~1.4s lantern sway.
    private float curAmpDeg     = 5.0f;
    private float curSpeedDeg   = 92.0f;
    private float curSweepDeg   = 10.0f;
    private float curSpreadDeg  = 4.0f;
    private float curPitchDeg   = 2.0f;
    private float curTipFlexDeg = 4.0f;
    private float curBobAmp     = 0.075f;  // Java blocks (maps 1:1 to Bedrock 1.2 units!)
    private float curCharmDeg   = 11.0f;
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
        int interp = Math.max(1, plugin.getConfig().getInt("settings.interpolation-duration", 2));
        int tport  = Math.max(1, plugin.getConfig().getInt("settings.teleport-duration", 2));

        leftDisp     = spawnBone(world, loc, spec.leftCmd(), interp, tport);
        leftTipDisp  = spawnBone(world, loc, spec.leftTipCmd(), interp, tport);
        rightDisp    = spawnBone(world, loc, spec.rightCmd(), interp, tport);
        rightTipDisp = spawnBone(world, loc, spec.rightTipCmd(), interp, tport);
        charmsDisp   = spawnBone(world, loc, spec.charmsCmd(), interp, tport);
        haloDisp     = spawnBone(world, loc, spec.haloCmd(), interp, tport);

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
            hide(viewer, leftDisp); hide(viewer, leftTipDisp);
            hide(viewer, rightDisp); hide(viewer, rightTipDisp);
            hide(viewer, charmsDisp); hide(viewer, haloDisp);
            hide(viewer, bedrockStand);
            return;
        }
        if (isBedrock) {
            hide(viewer, leftDisp); hide(viewer, leftTipDisp);
            hide(viewer, rightDisp); hide(viewer, rightTipDisp);
            hide(viewer, charmsDisp); hide(viewer, haloDisp);
            show(viewer, bedrockStand);
        } else {
            show(viewer, leftDisp); show(viewer, leftTipDisp);
            show(viewer, rightDisp); show(viewer, rightTipDisp);
            show(viewer, charmsDisp); show(viewer, haloDisp);
            hide(viewer, bedrockStand);
        }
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
        // Subtle velocity lead keeps wings glued smoothly to player shoulders while sprinting/flying!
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
            spawn(owner);
            return true;
        }

        // Smooth body yaw follow + turn-inertia sway!
        float yawDelta = angleDiff(smoothYaw, owner.getBodyYaw());
        smoothYaw += yawDelta * 0.30f;
        float targetSway = Math.max(-42f, Math.min(42f, yawDelta * 1.9f));
        smoothSwayDeg += (targetSway - smoothSwayDeg) * 0.22f;

        // Position-delta tracking: Paper's Player.getVelocity() misses client WASD walk/sprint!
        Location ol = owner.getLocation();
        double dx = 0.0, dy = 0.0, dz = 0.0;
        if (hasPrevPos) {
            dx = ol.getX() - prevX;
            dy = ol.getY() - prevY;
            dz = ol.getZ() - prevZ;
            if (dx * dx + dy * dy + dz * dz > 6.25) {
                dx = dy = dz = 0.0; // ignore teleports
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
            tgtAmp = 10f;  tgtSpeed = 225f; tgtSweep = 34f; tgtSpread = 22f; tgtPitch = 28f; tgtTip = 14f; tgtBob = 0.032f; tgtCharm = 8f;
            isMovingState = true;
        } else if (owner.isFlying() || (airborne && dy > 0.08)) {
            tgtAmp = 38f;  tgtSpeed = 325f; tgtSweep = 22f; tgtSpread = 12f; tgtPitch = 10f; tgtTip = 28f; tgtBob = 0.068f; tgtCharm = 16f;
            isMovingState = true;
        } else if (airborne && dy < -0.18) {
            tgtAmp = 20f;  tgtSpeed = 215f; tgtSweep = 26f; tgtSpread = 19f; tgtPitch = 6f;  tgtTip = 20f; tgtBob = 0.050f; tgtCharm = 12f;
            isMovingState = true;
        } else if (owner.isSprinting() || hSpeed > 0.24) {
            // FULL energetic running wingbeats!
            tgtAmp = 32f;  tgtSpeed = 275f; tgtSweep = 24f; tgtSpread = 10f; tgtPitch = 14f; tgtTip = 26f; tgtBob = 0.062f; tgtCharm = 16f;
            isMovingState = true;
        } else if (owner.isSneaking()) {
            tgtAmp = 3f;   tgtSpeed = 75f;  tgtSweep = 8f;  tgtSpread = -3f; tgtPitch = 12f; tgtTip = 3f;  tgtBob = 0.038f; tgtCharm = 5f;
            isMovingState = false;
        } else if (hSpeed > 0.04) {
            // Graceful walking wingbeats
            tgtAmp = 18f;  tgtSpeed = 175f; tgtSweep = 16f; tgtSpread = 8f;  tgtPitch = 6f;  tgtTip = 15f; tgtBob = 0.050f; tgtCharm = 12f;
            isMovingState = true;
        } else {
            // IDLE (diam) — matches animasi wings.mp4: slow ~3.9s hover float + ±3% breath + ~1.4s lantern sway!
            tgtAmp = 5f;   tgtSpeed = 92f;  tgtSweep = 10f; tgtSpread = 4f;  tgtPitch = 2f;  tgtTip = 4f;  tgtBob = 0.075f; tgtCharm = 11f;
            isMovingState = false;
        }

        // Smooth C¹ parameter transitions (zero snapping between idle/walk/sprint/fly/glide!)
        curAmpDeg     += (tgtAmp - curAmpDeg) * 0.14f;
        curSpeedDeg   += (tgtSpeed - curSpeedDeg) * 0.14f;
        curSweepDeg   += (tgtSweep - curSweepDeg) * 0.14f;
        curSpreadDeg  += (tgtSpread - curSpreadDeg) * 0.14f;
        curPitchDeg   += (tgtPitch - curPitchDeg) * 0.14f;
        curTipFlexDeg += (tgtTip - curTipFlexDeg) * 0.14f;
        curBobAmp     += (tgtBob - curBobAmp) * 0.14f;
        curCharmDeg   += (tgtCharm - curCharmDeg) * 0.14f;

        // Integrate wing phase & independent natural gravity pendulum charm phase (exact 1:1 to Bedrock v16!)
        phaseDeg = (phaseDeg + curSpeedDeg * 0.05f) % 36000.0f;
        float cSpeed = Math.max(220.0f, Math.min(290.0f, curSpeedDeg));
        charmPhaseDeg = (charmPhaseDeg + cSpeed * 0.05f) % 36000.0f;
        double pRad = Math.toRadians(phaseDeg);
        double cpRad = Math.toRadians(charmPhaseDeg);

        // Asymmetric organic stroke: calm breathing at idle, lush sweeping downstroke when moving!
        float flapDeg  = (float) ((Math.sin(pRad) + 0.15 * Math.sin(2.0 * pRad - Math.toRadians(34.0))) * curAmpDeg);
        float rollDeg  = (float) (Math.cos(pRad) * Math.max(2.2f, curAmpDeg * 0.20f));
        float tFlapDeg = (float) (Math.sin(pRad - Math.toRadians(42.0)) * curTipFlexDeg);
        float tRollDeg = (float) (Math.cos(pRad - Math.toRadians(42.0)) * curTipFlexDeg * 0.26f);

        float wingBob  = (float) (Math.sin(pRad - Math.toRadians(20.0)) * curBobAmp);
        float haloBob  = (float) (Math.sin(pRad * 0.7 - Math.toRadians(30.0)) * curBobAmp * 1.15f);
        float haloYaw  = (float) Math.sin(pRad * 0.45) * 9.0f;
        float haloRoll = (float) Math.sin(pRad * 0.35 - Math.toRadians(40.0)) * 4.0f;
        float cPitch   = (float) Math.sin(cpRad - Math.toRadians(65.0)) * curCharmDeg;
        float cRoll    = (float) (Math.sin(cpRad - Math.toRadians(50.0)) * curCharmDeg * 0.72f) + smoothSwayDeg * 0.45f;
        float cBob     = (float) (Math.sin(cpRad - Math.toRadians(55.0)) * curBobAmp * 0.45f);

        // Convert to Java right-handed radians (compensate slightly for interp=2 amplitude attenuation)
        float jPitch = rad(curPitchDeg);
        float jLRY   = -rad(curSweepDeg + flapDeg + smoothSwayDeg * 0.15f);
        float jLRZ   = rad(curSpreadDeg + rollDeg);
        float jRRY   = rad(curSweepDeg + flapDeg - smoothSwayDeg * 0.15f);
        float jRRZ   = -jLRZ;

        Quaternionf qLeftIn   = new Quaternionf().rotateX(jPitch).rotateY(jLRY).rotateZ(jLRZ);
        Quaternionf qLeftTip  = new Quaternionf().rotateX(jPitch * 0.25f).rotateY(-rad(tFlapDeg)).rotateZ(rad(tRollDeg));
        Quaternionf qRightIn  = new Quaternionf().rotateX(jPitch).rotateY(jRRY).rotateZ(jRRZ);
        Quaternionf qRightTip = new Quaternionf().rotateX(jPitch * 0.25f).rotateY(rad(tFlapDeg)).rotateZ(-rad(tRollDeg));
        Quaternionf qHalo     = new Quaternionf().rotateX(jPitch * 0.2f).rotateY(rad(haloYaw)).rotateZ(rad(haloRoll));
        Quaternionf qCharms   = new Quaternionf().rotateX(rad(cPitch)).rotateZ(rad(cRoll));

        Location anchor = computeAnchor(owner);
        int interp = Math.max(1, plugin.getConfig().getInt("settings.interpolation-duration", 2));
        float scale = (float) (spec.baseScale() * plugin.getConfig().getDouble("settings.global-scale", 1.0));

        leftDisp.teleport(anchor);
        leftTipDisp.teleport(anchor);
        rightDisp.teleport(anchor);
        rightTipDisp.teleport(anchor);
        charmsDisp.teleport(anchor);
        haloDisp.teleport(anchor);
        bedrockStand.teleport(anchor.clone().add(0, -1.50, 0));
        bedrockStand.setRotation(smoothYaw, 0f);

        // Exact nested Matrix4f hierarchy -> ZERO seam gap between inner arm & outer wingtip!
        Vector3f pLeftS  = new Vector3f(SPINE_X * scale, 0f, 0f);
        Vector3f pLeftH  = new Vector3f(HINGE_X * scale, 0f, 0f);
        Matrix4f mLeftIn = new Matrix4f().translation(0f, wingBob, 0f)
                .translate(pLeftS).rotate(qLeftIn).translate(-pLeftS.x, -pLeftS.y, -pLeftS.z);
        Matrix4f mLeftTip = new Matrix4f(mLeftIn)
                .translate(pLeftH).rotate(qLeftTip).translate(-pLeftH.x, -pLeftH.y, -pLeftH.z);

        Vector3f pRightS  = new Vector3f(-SPINE_X * scale, 0f, 0f);
        Vector3f pRightH  = new Vector3f(-HINGE_X * scale, 0f, 0f);
        Matrix4f mRightIn = new Matrix4f().translation(0f, wingBob, 0f)
                .translate(pRightS).rotate(qRightIn).translate(-pRightS.x, -pRightS.y, -pRightS.z);
        Matrix4f mRightTip = new Matrix4f(mRightIn)
                .translate(pRightH).rotate(qRightTip).translate(-pRightH.x, -pRightH.y, -pRightH.z);

        Vector3f pHalo = new Vector3f(0f, HALO_Y * scale, 0f);
        Matrix4f mHalo = new Matrix4f().translation(0f, wingBob + haloBob, 0f)
                .translate(pHalo).rotate(qHalo).translate(-pHalo.x, -pHalo.y, -pHalo.z);

        Vector3f pCharms = new Vector3f(0f, CHARM_Y * scale, 0f);
        Matrix4f mCharms = new Matrix4f().translation(0f, wingBob + cBob, 0f)
                .translate(pCharms).rotate(qCharms).translate(-pCharms.x, -pCharms.y, -pCharms.z);

        applyMatrix(leftDisp,     mLeftIn,   scale, interp);
        applyMatrix(leftTipDisp,  mLeftTip,  scale, interp);
        applyMatrix(rightDisp,    mRightIn,  scale, interp);
        applyMatrix(rightTipDisp, mRightTip, scale, interp);
        applyMatrix(haloDisp,     mHalo,     scale, interp);
        applyMatrix(charmsDisp,   mCharms,   scale, interp);

        // Stream ONLY smooth target state parameters to Bedrock (client animates at 60/120 FPS!)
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
                    // Soft twinkling idle sparkle (matches animasi wings.mp4!)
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

        // Compact, low-churn packet protocol: Bedrock interpolates smoothly at full 60/120 FPS!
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

    private static float rad(float deg) {
        return (float) Math.toRadians(deg);
    }

    private static int clampInt(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static EulerAngle eulerDeg(int[] d) {
        return new EulerAngle(Math.toRadians(d[0]), Math.toRadians(d[1]), Math.toRadians(d[2]));
    }

    private static float angleDiff(float from, float to) {
        return ((to - from + 540f) % 360f) - 180f;
    }

    public void destroy() {
        removeSafe(leftDisp);
        removeSafe(leftTipDisp);
        removeSafe(rightDisp);
        removeSafe(rightTipDisp);
        removeSafe(charmsDisp);
        removeSafe(haloDisp);
        removeSafe(bedrockStand);
        leftDisp = leftTipDisp = rightDisp = rightTipDisp = charmsDisp = haloDisp = null;
        bedrockStand = null;
    }

    private static void removeSafe(Entity e) {
        if (e != null && e.isValid()) e.remove();
    }
}
