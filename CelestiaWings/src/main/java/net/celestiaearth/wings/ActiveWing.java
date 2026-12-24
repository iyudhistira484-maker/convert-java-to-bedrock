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
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.UUID;

/**
 * CelestiaWings v1.0.0 Dual-Renderer (100% 1:1 smooth Java<->Bedrock 4-bone sync):
 *  - Java:    4-bone ItemDisplay rig (FIXED, interpolationDuration=1..2, brightness=15,15)
 *  - Bedrock: Invisible ArmorStand helmet wearing celestia_wing:<slug>
 *             streaming real-time flap angles via Geyser's native ArmorStand pose bus
 *             with smooth v11+ pre_animation lerp in the resource pack!
 *
 *  Channels (headPose = ZERO):
 *    bodyPose     (q.variant)        -> wing_left   (rx, ry, rz)
 *    leftArmPose  (q.trade_tier)     -> wing_right  (rx, ry, rz)
 *    rightArmPose (q.max_trade_tier) -> wing_charms (rx, ry, rz)
 *    leftLegPose  (q.skin_id)        -> wing_halo   (rx, ry, rz)
 *    rightLegPose (q.hurt_direction) -> (haloBob*100, charmsBob*100, wholeWingBob*100)
 */
public final class ActiveWing {

    private static final float LEFT_PIVOT_X = 0.095f;
    private static final float RIGHT_PIVOT_X = -0.095f;
    private static final float HALO_PIVOT_Y = 0.375f;

    private final CelestiaWingsPlugin plugin;
    private final UUID ownerId;
    private final WingCatalog.WingSpec spec;

    private ItemDisplay leftDisp;
    private ItemDisplay rightDisp;
    private ItemDisplay charmsDisp;
    private ItemDisplay haloDisp;

    private ArmorStand bedrockStand;
    private final int[][] lastStandPose = new int[5][3];
    private boolean standPoseInit = false;

    private float smoothYaw;
    private float phase = 0f;
    private float curFlapAmp = 0.24f;
    private float curFlapSpeed = 0.09f;
    private float curSweep = 0.24f;
    private float curSpread = 0.14f;
    private float curPitch = 0.04f;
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
        int interp = Math.max(1, plugin.getConfig().getInt("settings.animation-interval-ticks", 1));

        leftDisp   = spawnBone(world, loc, spec.leftCmd(), interp);
        rightDisp  = spawnBone(world, loc, spec.rightCmd(), interp);
        charmsDisp = spawnBone(world, loc, spec.charmsCmd(), interp);
        haloDisp   = spawnBone(world, loc, spec.haloCmd(), interp);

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

    private ItemDisplay spawnBone(World world, Location loc, int cmd, int interp) {
        return world.spawn(loc, ItemDisplay.class, disp -> {
            disp.setPersistent(false);
            disp.setItemStack(createModelItem(cmd));
            disp.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            disp.setBillboard(Display.Billboard.FIXED);
            disp.setTeleportDuration(Math.max(1, interp));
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
            hide(viewer, leftDisp);
            hide(viewer, rightDisp);
            hide(viewer, charmsDisp);
            hide(viewer, haloDisp);
            hide(viewer, bedrockStand);
            return;
        }
        if (isBedrock) {
            hide(viewer, leftDisp);
            hide(viewer, rightDisp);
            hide(viewer, charmsDisp);
            hide(viewer, haloDisp);
            show(viewer, bedrockStand);
        } else {
            show(viewer, leftDisp);
            show(viewer, rightDisp);
            show(viewer, charmsDisp);
            show(viewer, haloDisp);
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
        return new Location(
                ol.getWorld(),
                ol.getX() - fwdX * backOff,
                ol.getY() + shHeight,
                ol.getZ() - fwdZ * backOff,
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

        // Smooth body yaw follow so wings whip gracefully when turning!
        smoothYaw = lerpAngle(smoothYaw, owner.getBodyYaw(), 0.34f);

        Vector vel = owner.getVelocity();
        double hSpeed = Math.hypot(vel.getX(), vel.getZ());
        boolean onGround = !owner.isFlying() && Math.abs(vel.getY()) < 0.14 && !owner.isGliding();

        float tgtAmp, tgtSpeed, tgtSweep, tgtSpread, tgtPitch;
        if (owner.isGliding()) {
            tgtAmp = 0.14f;  tgtSpeed = 0.34f; tgtSweep = 0.56f; tgtSpread = 0.36f; tgtPitch = 0.48f;
        } else if (owner.isFlying() || (!onGround && vel.getY() > 0.08)) {
            tgtAmp = 0.66f;  tgtSpeed = 0.31f; tgtSweep = 0.34f; tgtSpread = 0.18f; tgtPitch = 0.18f;
        } else if (!onGround && vel.getY() < -0.18) {
            tgtAmp = 0.30f;  tgtSpeed = 0.24f; tgtSweep = 0.42f; tgtSpread = 0.32f; tgtPitch = 0.12f;
        } else if (owner.isSprinting()) {
            tgtAmp = 0.52f;  tgtSpeed = 0.27f; tgtSweep = 0.38f; tgtSpread = 0.16f; tgtPitch = 0.26f;
        } else if (owner.isSneaking()) {
            tgtAmp = 0.12f;  tgtSpeed = 0.08f; tgtSweep = 0.18f; tgtSpread = -0.06f; tgtPitch = 0.24f;
        } else if (hSpeed > 0.06) {
            tgtAmp = 0.38f;  tgtSpeed = 0.18f; tgtSweep = 0.28f; tgtSpread = 0.14f; tgtPitch = 0.12f;
        } else {
            // Calm majestic idle breathing flap!
            tgtAmp = 0.22f;  tgtSpeed = 0.085f; tgtSweep = 0.22f; tgtSpread = 0.12f; tgtPitch = 0.04f;
        }

        curFlapAmp   += (tgtAmp - curFlapAmp) * 0.18f;
        curFlapSpeed += (tgtSpeed - curFlapSpeed) * 0.18f;
        curSweep     += (tgtSweep - curSweep) * 0.16f;
        curSpread    += (tgtSpread - curSpread) * 0.16f;
        curPitch     += (tgtPitch - curPitch) * 0.16f;

        phase += curFlapSpeed;
        float flap = (float) Math.sin(phase) * curFlapAmp;
        float wingBob = (float) Math.sin(phase - 0.35f) * 0.045f;

        // Wing rotations (right-handed Java radians):
        //   left  wing (+X) flaps backward (+Z) via -ry!
        //   right wing (-X) mirrors via +ry!
        float lRx = curPitch;
        float lRy = -(curSweep + flap);
        float lRz = curSpread * 0.55f + (float) Math.cos(phase) * curFlapAmp * 0.16f;

        float rRx = curPitch;
        float rRy = (curSweep + flap);
        float rRz = -lRz;

        // Charms trailing secondary follow-through sway!
        float cRx = curPitch * 0.5f + (float) Math.sin(phase - 0.9f) * 0.08f;
        float cRy = 0f;
        float cRz = (float) Math.sin(phase * 0.7f - 1.0f) * 0.06f;
        float charmBob = (float) Math.sin(phase - 0.95f) * 0.055f;

        // Halo gentle hovering bob & micro-tilt!
        float hRx = curPitch * 0.3f;
        float hRy = (float) Math.sin(phase * 0.5f) * 0.18f;
        float hRz = (float) Math.sin(phase * 0.4f - 0.6f) * 0.07f;
        float haloBob = (float) Math.sin(phase * 0.85f - 0.5f) * 0.075f;

        Location anchor = computeAnchor(owner);
        int interp = Math.max(1, plugin.getConfig().getInt("settings.animation-interval-ticks", 1));
        float scale = (float) (spec.baseScale() * plugin.getConfig().getDouble("settings.global-scale", 1.0));

        leftDisp.teleport(anchor);
        rightDisp.teleport(anchor);
        charmsDisp.teleport(anchor);
        haloDisp.teleport(anchor);
        bedrockStand.teleport(anchor.clone().add(0, -1.50, 0));
        bedrockStand.setRotation(smoothYaw, 0f);

        setPivotedTransform(leftDisp,
                new Vector3f(LEFT_PIVOT_X, 0f, 0f),
                new Quaternionf().rotateX(lRx).rotateY(lRy).rotateZ(lRz),
                new Vector3f(0f, wingBob, 0f), scale, interp);

        setPivotedTransform(rightDisp,
                new Vector3f(RIGHT_PIVOT_X, 0f, 0f),
                new Quaternionf().rotateX(rRx).rotateY(rRy).rotateZ(rRz),
                new Vector3f(0f, wingBob, 0f), scale, interp);

        setPivotedTransform(charmsDisp,
                new Vector3f(0f, 0f, 0.03f),
                new Quaternionf().rotateX(cRx).rotateY(cRy).rotateZ(cRz),
                new Vector3f(0f, wingBob + charmBob, 0f), scale, interp);

        setPivotedTransform(haloDisp,
                new Vector3f(0f, HALO_PIVOT_Y, 0.01f),
                new Quaternionf().rotateX(hRx).rotateY(hRy).rotateZ(hRz),
                new Vector3f(0f, wingBob + haloBob, 0f), scale, interp);

        // Stream 1:1 synced pose to Bedrock via Geyser ArmorStand pose bus!
        syncBedrockPose(
                lRx, lRy, lRz,
                rRx, rRy, rRz,
                cRx, cRy, cRz,
                hRx, hRy, hRz,
                haloBob, charmBob, wingBob
        );

        // Subtle magical sparkle particles around wing tips!
        tickCount++;
        if (plugin.getConfig().getBoolean("settings.particles", true)) {
            int pInt = Math.max(2, plugin.getConfig().getInt("settings.particle-interval-ticks", 5));
            if (tickCount % pInt == 0) {
                double yawRad = Math.toRadians(smoothYaw);
                double rightX = -Math.cos(yawRad);
                double rightZ = -Math.sin(yawRad);
                double spreadDist = 0.65 + (Math.random() * 0.45);
                double side = (tickCount % (pInt * 2) == 0) ? 1.0 : -1.0;
                Location pLoc = anchor.clone().add(
                        rightX * spreadDist * side,
                        (Math.random() - 0.35) * 0.75,
                        rightZ * spreadDist * side
                );
                anchor.getWorld().spawnParticle(Particle.DUST, pLoc, 1, 0.08, 0.08, 0.08, 0.0, dust);
            }
        }
        return true;
    }

    private void setPivotedTransform(ItemDisplay disp, Vector3f pivot, Quaternionf rot, Vector3f trans, float s, int interp) {
        if (disp == null || !disp.isValid()) return;
        Vector3f scaledPiv = new Vector3f(pivot).mul(s);
        Vector3f rotatedPiv = new Vector3f(scaledPiv).rotate(rot);
        Vector3f finalTrans = new Vector3f(scaledPiv).sub(rotatedPiv).add(trans);
        Transformation tr = new Transformation(
                finalTrans,
                rot,
                new Vector3f(s, s, s),
                new Quaternionf()
        );
        disp.setInterpolationDelay(0);
        disp.setInterpolationDuration(interp);
        disp.setTransformation(tr);
    }

    private void syncBedrockPose(
            float lRx, float lRy, float lRz,
            float rRx, float rRy, float rRz,
            float cRx, float cRy, float cRz,
            float hRx, float hRy, float hRz,
            float haloBob, float charmBob, float wingBob) {
        if (bedrockStand == null || !bedrockStand.isValid()) return;

        // Exact Java->Bedrock axis parity: (-rx, +ry, -rz) mapped into Geyser sign channels!
        int[] p0 = { degInt(-lRx), degInt(lRy), degInt(-lRz) };
        int[] p1 = { degInt(-rRx), degInt(rRy), degInt(-rRz) };
        int[] p2 = { degInt(-cRx), degInt(cRy), degInt(-cRz) };
        int[] p3 = { degInt(-hRx), degInt(hRy), degInt(-hRz) };
        int[] p4 = {
                clampInt(Math.round(haloBob * 100f), -90, 90),
                clampInt(Math.round(charmBob * 100f), -90, 90),
                clampInt(Math.round(wingBob * 100f), -90, 90)
        };

        if (!standPoseInit || changed(0, p0)) { bedrockStand.setBodyPose(eulerDeg(p0));     save(0, p0); }
        if (!standPoseInit || changed(1, p1)) { bedrockStand.setLeftArmPose(eulerDeg(p1));  save(1, p1); }
        if (!standPoseInit || changed(2, p2)) { bedrockStand.setRightArmPose(eulerDeg(p2)); save(2, p2); }
        if (!standPoseInit || changed(3, p3)) { bedrockStand.setLeftLegPose(eulerDeg(p3));  save(3, p3); }
        if (!standPoseInit || changed(4, p4)) { bedrockStand.setRightLegPose(eulerDeg(p4)); save(4, p4); }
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

    private static int degInt(float rad) {
        int d = Math.round((float) Math.toDegrees(rad));
        d = ((d + 180) % 360 + 360) % 360 - 180;
        return d == -180 ? 180 : d;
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

    private static float lerpAngle(float from, float to, float alpha) {
        return from + angleDiff(from, to) * alpha;
    }

    public void destroy() {
        removeSafe(leftDisp);
        removeSafe(rightDisp);
        removeSafe(charmsDisp);
        removeSafe(haloDisp);
        removeSafe(bedrockStand);
        leftDisp = rightDisp = charmsDisp = haloDisp = null;
        bedrockStand = null;
    }

    private static void removeSafe(Entity e) {
        if (e != null && e.isValid()) e.remove();
    }
}
