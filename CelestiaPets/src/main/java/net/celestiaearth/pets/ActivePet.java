package net.celestiaearth.pets;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.util.EulerAngle;
import org.bukkit.util.Transformation;
import org.geysermc.floodgate.api.FloodgateApi;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.UUID;

/**
 * CelestiaPets v1.4.0 Dual-Renderer (100% Java<->Bedrock 6-Bone Real-Time Sync):
 *  - Java: 6-bone ItemDisplay rig (FIXED, yaw+0.0, verified in MC 1.21.11 footage)
 *  - Bedrock (via Geyser native ArmorStand pose data bus — ZERO flicker, ZERO item swap!):
 *      * headPose stays ZERO so the ArmorStand head anchor never double-rotates
 *      * bodyPose     (q.variant)        -> pet_body   (lean, squash%, waddle+bank)
 *      * leftArmPose  (q.trade_tier)     -> pet_head   (pitch, yaw, roll)
 *      * rightArmPose (q.max_trade_tier) -> pet_append (ears / wings / gills 3D)
 *      * leftLegPose  (q.skin_id)        -> pet_tail   (wag / 360deg halo / bounce / antenna)
 *      * rightLegPose (q.hurt_direction) -> pet_leg_a.X, pet_leg_b.X, subBob*100
 *    Requires Bedrock RP v10 ([2,7,0]).
 *  - Natural Wolf/Origin-Realms Leash AI, ground snap, 20Hz fluid chibi animation.
 */
public final class ActivePet {

    private final CelestiaPetsPlugin plugin;
    private final UUID ownerId;
    private final String ownerName;
    private final PetCatalog.PetSpec spec;

    // Java 6-bone articulated rig
    private ItemDisplay bodyDisp;
    private ItemDisplay headDisp;
    private ItemDisplay appendDisp;
    private ItemDisplay tailDisp;
    private ItemDisplay legADisp;
    private ItemDisplay legBDisp;

    // Bedrock 3D attachable rig + cached pose bus (dedups idle metadata packets)
    private ArmorStand bedrockStand;
    private final int[][] lastStandPose = new int[5][3];
    private boolean standPoseInit = false;

    // Shared floating mini-nameplate
    private TextDisplay nameplate;

    // Fluid animation & leash state
    private Location currentPos;
    private double curGroundY;
    private float currentYaw;
    private float prevYaw;
    private float turnBank = 0f;
    private float moveBlend = 0f;
    private float walkPhase = 0f;
    private float idlePhase = 0f;
    private float smoothSpeed = 0f;
    private boolean isChasing = false;
    private int idleTicks = 0;
    private int tickAge = 0;
    private int happyTicks = 0;

    private static final MiniMessage MM = MiniMessage.miniMessage();

    public ActivePet(CelestiaPetsPlugin plugin, Player owner, PetCatalog.PetSpec spec) {
        this.plugin = plugin;
        this.ownerId = owner.getUniqueId();
        this.ownerName = owner.getName();
        this.spec = spec;
        this.currentPos = computeSpawnLocation(owner);
        this.curGroundY = this.currentPos.getY();
        this.currentYaw = owner.getLocation().getYaw();
        this.prevYaw = this.currentYaw;
        spawn(owner);
    }

    public PetCatalog.PetSpec spec() { return spec; }
    public UUID ownerId() { return ownerId; }

    public boolean ownsEntity(Entity entity) {
        return entity != null && (
                entity.equals(bodyDisp) ||
                entity.equals(headDisp) ||
                entity.equals(appendDisp) ||
                entity.equals(tailDisp) ||
                entity.equals(legADisp) ||
                entity.equals(legBDisp) ||
                entity.equals(bedrockStand) ||
                entity.equals(nameplate)
        );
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
        World world = currentPos.getWorld();
        if (world == null) return;

        int interp = Math.max(1, plugin.getConfig().getInt("settings.animation-interval-ticks", 1));

        bodyDisp   = spawnBone(world, currentPos, spec.bodyCmd(), interp);
        headDisp   = spawnBone(world, currentPos, spec.headCmd(), interp);
        appendDisp = spawnBone(world, currentPos, spec.appendCmd(), interp);
        tailDisp   = spawnBone(world, currentPos, spec.tailCmd(), interp);
        legADisp   = spawnBone(world, currentPos, spec.legACmd(), interp);
        legBDisp   = spawnBone(world, currentPos, spec.legBCmd(), interp);

        Location standLoc = currentPos.clone().add(0, -1.42, 0);
        bedrockStand = world.spawn(standLoc, ArmorStand.class, stand -> {
            stand.setPersistent(false);
            stand.setInvisible(true);
            stand.setInvulnerable(true);
            stand.setGravity(false);
            stand.setMarker(false);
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

        if (plugin.getConfig().getBoolean("settings.show-nameplate", true)) {
            String raw = plugin.getConfig().getString(
                    "settings.nameplate-format",
                    "<#FF9EC4>✦ <white><owner>'s <#FFE07A><pet> <#FF9EC4>✦"
            );
            raw = raw.replace("<owner>", ownerName).replace("<pet>", spec.displayName());
            Component title = MM.deserialize(raw);
            double labelY = spec.hoverHeight() + 1.15 * effectiveScale();
            nameplate = world.spawn(currentPos.clone().add(0, labelY, 0), TextDisplay.class, td -> {
                td.setPersistent(false);
                td.setBillboard(Display.Billboard.CENTER);
                td.setBackgroundColor(Color.fromARGB(65, 12, 14, 22));
                td.setShadowed(true);
                td.setSeeThrough(false);
                td.setTeleportDuration(2);
                td.setViewRange(0.35f);
                td.text(title);
                Transformation tr = td.getTransformation();
                tr.getScale().set(0.36f, 0.36f, 0.36f);
                td.setTransformation(tr);
            });
        }

        for (Player viewer : Bukkit.getOnlinePlayers()) {
            applyVisibility(viewer);
        }

        triggerHappyBurst(owner);
        applyTransforms(0f, interp);
    }

    private ItemDisplay spawnBone(World world, Location loc, int cmd, int interp) {
        return world.spawn(loc, ItemDisplay.class, disp -> {
            disp.setPersistent(false);
            disp.setItemStack(createModelItem(cmd));
            disp.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            disp.setBillboard(Display.Billboard.FIXED);
            disp.setTeleportDuration(Math.max(2, interp));
            disp.setInterpolationDuration(interp);
            disp.setInterpolationDelay(0);
            disp.setShadowRadius(0.28f);
            disp.setShadowStrength(0.45f);
            disp.setBrightness(new Display.Brightness(15, 15));
            disp.setViewRange(0.8f);
        });
    }

    public void applyVisibility(Player viewer) {
        boolean isBedrock = false;
        if (Bukkit.getPluginManager().isPluginEnabled("floodgate")) {
            try {
                isBedrock = FloodgateApi.getInstance().isFloodgatePlayer(viewer.getUniqueId());
            } catch (Throwable ignored) {}
        }
        if (isBedrock) {
            hide(viewer, bodyDisp);
            hide(viewer, headDisp);
            hide(viewer, appendDisp);
            hide(viewer, tailDisp);
            hide(viewer, legADisp);
            hide(viewer, legBDisp);
            show(viewer, bedrockStand);
        } else {
            show(viewer, bodyDisp);
            show(viewer, headDisp);
            show(viewer, appendDisp);
            show(viewer, tailDisp);
            show(viewer, legADisp);
            show(viewer, legBDisp);
            hide(viewer, bedrockStand);
        }
        show(viewer, nameplate);
    }

    private void hide(Player p, Entity e) {
        if (e != null && e.isValid()) p.hideEntity(plugin, e);
    }

    private void show(Player p, Entity e) {
        if (e != null && e.isValid()) p.showEntity(plugin, e);
    }

    private float effectiveScale() {
        double g = plugin.getConfig().getDouble("settings.global-scale", 0.92);
        return (float) (spec.baseScale() * g);
    }

    private Location computeSpawnLocation(Player owner) {
        Location ol = owner.getLocation();
        double yawRad = Math.toRadians(ol.getYaw());
        double fwdX = -Math.sin(yawRad);
        double fwdZ = Math.cos(yawRad);
        double rightX = -fwdZ;
        double rightZ = fwdX;
        double offR = plugin.getConfig().getDouble("settings.follow-right", 1.35);
        double offB = plugin.getConfig().getDouble("settings.follow-back", 0.35);
        Location loc = new Location(
                ol.getWorld(),
                ol.getX() + rightX * offR - fwdX * offB,
                ol.getY() + spec.hoverHeight(),
                ol.getZ() + rightZ * offR - fwdZ * offB,
                ol.getYaw(),
                0f
        );
        if (spec.locomotion() == PetCatalog.Locomotion.GROUND_WALK
                && plugin.getConfig().getBoolean("settings.snap-to-ground", true)) {
            loc.setY(findGroundY(loc, ol.getY()));
        }
        return loc;
    }

    private double findGroundY(Location loc, double fallbackY) {
        World w = loc.getWorld();
        if (w == null) return fallbackY;
        int bx = loc.getBlockX();
        int bz = loc.getBlockZ();
        int startY = (int) Math.floor(fallbackY) + 2;
        int minY = (int) Math.floor(fallbackY) - 3;
        for (int y = startY; y >= minY; y--) {
            Block b = w.getBlockAt(bx, y, bz);
            Block above = w.getBlockAt(bx, y + 1, bz);
            if (b.getType().isSolid() && !above.getType().isSolid()) {
                return y + 1.0;
            }
        }
        return fallbackY;
    }

    public void triggerHappyBurst(Player owner) {
        happyTicks = 28;
        if (currentPos.getWorld() != null) {
            currentPos.getWorld().spawnParticle(
                    spec.particle(),
                    currentPos.clone().add(0, spec.hoverHeight() + 0.65, 0),
                    10, 0.35, 0.30, 0.35, 0.03
            );
            currentPos.getWorld().playSound(currentPos, spec.sound(), 0.75f, spec.soundPitch());
        }
    }

    public void tick(Player owner, int stepTicks) {
        if (owner == null || !owner.isOnline() || owner.isDead()) return;
        tickAge += stepTicks;
        if (happyTicks > 0) happyTicks = Math.max(0, happyTicks - stepTicks);

        Location oLoc = owner.getLocation();
        if (currentPos.getWorld() == null || !currentPos.getWorld().equals(oLoc.getWorld())) {
            currentPos = computeSpawnLocation(owner);
            curGroundY = currentPos.getY();
            currentYaw = oLoc.getYaw();
            prevYaw = currentYaw;
            smoothSpeed = 0f;
            moveBlend = 0f;
            isChasing = false;
            teleportAll(currentPos, currentYaw, 0.0, stepTicks);
            return;
        }

        double maxDist = plugin.getConfig().getDouble("settings.teleport-distance", 16.0);
        double followR = plugin.getConfig().getDouble("settings.follow-radius", 1.55);
        double stopR   = plugin.getConfig().getDouble("settings.stop-radius", 2.05);
        double pushR   = plugin.getConfig().getDouble("settings.push-radius", 1.05);

        // Vector from owner -> pet on XZ plane (NO owner.getYaw() orbiting!)
        double rx = currentPos.getX() - oLoc.getX();
        double rz = currentPos.getZ() - oLoc.getZ();
        double distXZ = Math.hypot(rx, rz);
        double dy = Math.abs(currentPos.getY() - (oLoc.getY() + spec.hoverHeight()));

        double oldX = currentPos.getX();
        double oldZ = currentPos.getZ();

        if (distXZ > maxDist || dy > 10.0) {
            currentPos = computeSpawnLocation(owner);
            curGroundY = currentPos.getY();
            smoothSpeed = 0f;
            isChasing = false;
        } else {
            // Hysteresis leash: starts chasing past stopR, settles smoothly at followR!
            if (distXZ > stopR) isChasing = true;
            else if (distXZ <= followR + 0.12) isChasing = false;

            double goalX = currentPos.getX();
            double goalZ = currentPos.getZ();
            boolean activeGoal = false;

            if (isChasing && distXZ > 0.01) {
                double nx = rx / distXZ;
                double nz = rz / distXZ;
                goalX = oLoc.getX() + nx * followR;
                goalZ = oLoc.getZ() + nz * followR;
                activeGoal = true;
            } else if (distXZ < pushR) {
                // Owner walked into pet -> politely step back/away so it never clips inside you!
                double nx, nz;
                if (distXZ > 0.05) {
                    nx = rx / distXZ;
                    nz = rz / distXZ;
                } else {
                    double yr = Math.toRadians(oLoc.getYaw());
                    nx = Math.cos(yr);
                    nz = Math.sin(yr);
                }
                goalX = oLoc.getX() + nx * (pushR + 0.35);
                goalZ = oLoc.getZ() + nz * (pushR + 0.35);
                activeGoal = true;
            }

            if (activeGoal) {
                double gx = goalX - currentPos.getX();
                double gz = goalZ - currentPos.getZ();
                double gd = Math.hypot(gx, gz);
                // Smooth clamped trot/sprint speed (natural easing, never teleports!)
                double maxStep = (distXZ > 6.0 ? 0.36 : (distXZ > 3.2 ? 0.24 : 0.16)) * stepTicks;
                double step = Math.min(gd * 0.22 * stepTicks, maxStep);
                if (gd > 0.005) {
                    currentPos.setX(currentPos.getX() + (gx / gd) * step);
                    currentPos.setZ(currentPos.getZ() + (gz / gd) * step);
                }
            }

            // Smooth Y tracking + terrain surface snap for grounded pets
            double targetY = oLoc.getY() + spec.hoverHeight();
            if (spec.locomotion() == PetCatalog.Locomotion.GROUND_WALK
                    && plugin.getConfig().getBoolean("settings.snap-to-ground", true)) {
                targetY = findGroundY(currentPos, oLoc.getY());
            }
            curGroundY += (targetY - curGroundY) * Math.min(1.0, 0.24 * stepTicks);
            currentPos.setY(curGroundY);
        }

        // Measure REAL pet travel velocity
        double vx = currentPos.getX() - oldX;
        double vz = currentPos.getZ() - oldZ;
        double stepDist = Math.hypot(vx, vz);
        float instSpeed = (float) (stepDist / Math.max(1, stepTicks));
        smoothSpeed = smoothSpeed * 0.55f + instSpeed * 0.45f;

        boolean moving = smoothSpeed > 0.012f;
        if (moving) idleTicks = 0;
        else idleTicks += stepTicks;

        // Fluid ease-in / ease-out blend factor
        float targetBlend = moving ? Math.min(1.0f, smoothSpeed / 0.11f) : 0f;
        moveBlend += (targetBlend - moveBlend) * Math.min(1.0f, 0.22f * stepTicks);
        if (moveBlend < 0.005f) moveBlend = 0f;

        // TRUE FACING:
        // - While trotting: ALWAYS face travel vector (vx, vz)!
        // - While resting (or backing out when player walks into it): warmly look RIGHT AT owner's eyes!
        float desiredYaw;
        if (stepDist > 0.018 && isChasing) {
            desiredYaw = (float) Math.toDegrees(Math.atan2(-vx, vz));
        } else {
            double dxO = oLoc.getX() - currentPos.getX();
            double dzO = oLoc.getZ() - currentPos.getZ();
            if (dxO * dxO + dzO * dzO > 0.04) {
                desiredYaw = (float) Math.toDegrees(Math.atan2(-dxO, dzO));
            } else {
                desiredYaw = currentYaw;
            }
        }

        prevYaw = currentYaw;
        float turnRate = (isChasing && stepDist > 0.018) ? 0.26f : 0.14f;
        currentYaw = lerpAngle(currentYaw, desiredYaw, Math.min(1.0f, turnRate * stepTicks));

        // Playful banking roll when turning!
        float yawDelta = angleDiff(prevYaw, currentYaw) / Math.max(1, stepTicks);
        float targetBank = Math.max(-0.22f, Math.min(0.22f, yawDelta * 0.022f)) * (0.35f + 0.65f * moveBlend);
        turnBank += (targetBank - turnBank) * 0.28f;

        // Continuous speed-coupled gait phase (zero snapping!)
        float dt = stepTicks * 0.05f;
        idlePhase += dt * 2.4f;
        float gaitFreq = 6.0f + Math.min(1.5f, smoothSpeed * 5.0f) * 6.0f;
        walkPhase += dt * gaitFreq * (0.10f + 0.90f * moveBlend);

        double bobY;
        if (spec.locomotion() == PetCatalog.Locomotion.FLY_GLIDE) {
            bobY = Math.sin(idlePhase * 1.45) * 0.15 + Math.sin(walkPhase * 0.9) * 0.07 * moveBlend;
        } else if (spec.locomotion() == PetCatalog.Locomotion.FLOAT_AQUA) {
            bobY = Math.sin(idlePhase * 1.15) * 0.10 + Math.sin(walkPhase * 0.8) * 0.06 * moveBlend;
        } else {
            // Clearly readable lively chibi hop arc!
            double hopH = (spec.id().equals("easterbunny") || spec.id().equals("frog")) ? 0.34 : 0.20;
            double strideBounce = Math.abs(Math.sin(walkPhase)) * hopH * moveBlend;
            double idleBreathBob = (Math.sin(idlePhase * 0.9) * 0.5 + 0.5) * 0.03 * (1.0 - moveBlend);
            bobY = strideBounce + idleBreathBob;
        }

        float spinYaw = 0f;
        if (happyTicks > 0) {
            float prog = 1.0f - (happyTicks / 28.0f);
            float ease = (float) (0.5 - 0.5 * Math.cos(prog * Math.PI));
            spinYaw = ease * 360f;
            bobY += Math.sin(prog * Math.PI) * 0.56;
        }

        teleportAll(currentPos, currentYaw + spinYaw, bobY, stepTicks);
        applyTransforms(turnBank, stepTicks);

        if (plugin.getConfig().getBoolean("settings.ambient-particles", true) && tickAge % 18 == 0) {
            currentPos.getWorld().spawnParticle(
                    spec.particle(),
                    currentPos.clone().add(0, bobY + 0.55 * effectiveScale(), 0),
                    1, 0.22, 0.18, 0.22, 0.01
            );
        }
    }

    private void teleportAll(Location base, float yaw, double bobY, int interp) {
        // VERIFIED IN REAL MC 1.21.11 FOOTAGE: NO +180f! ItemDisplay FIXED front (-Z) ALREADY faces yaw=0 (+Z)!
        float yawOffset = (float) plugin.getConfig().getDouble("settings.yaw-offset", 0.0);
        int tpDur = Math.max(2, interp);

        Location petLoc = base.clone().add(0, bobY + 0.50 * effectiveScale(), 0);
        petLoc.setYaw(yaw + yawOffset);
        petLoc.setPitch(0f);

        tp(bodyDisp, petLoc, tpDur);
        tp(headDisp, petLoc, tpDur);
        tp(appendDisp, petLoc, tpDur);
        tp(tailDisp, petLoc, tpDur);
        tp(legADisp, petLoc, tpDur);
        tp(legBDisp, petLoc, tpDur);

        if (bedrockStand != null && bedrockStand.isValid()) {
            Location st = base.clone().add(0, bobY - 1.42, 0);
            st.setYaw(yaw);
            st.setPitch(0f);
            bedrockStand.teleport(st);
        }

        if (nameplate != null && nameplate.isValid()) {
            nameplate.setTeleportDuration(tpDur);
            nameplate.teleport(base.clone().add(0, bobY + 1.15 * effectiveScale(), 0));
        }
    }

    private void tp(ItemDisplay d, Location loc, int tpDur) {
        if (d != null && d.isValid()) {
            d.setTeleportDuration(tpDur);
            d.teleport(loc);
        }
    }

    private void setPivotedTransform(ItemDisplay disp, Vector3f pivotLocal, Quaternionf rot,
                                     Vector3f extraTrans, float scale, int interp) {
        if (disp == null || !disp.isValid()) return;
        Vector3f p = new Vector3f(pivotLocal).mul(scale);
        Vector3f rp = new Vector3f(p).rotate(rot);
        Vector3f trans = new Vector3f(p).sub(rp).add(extraTrans);
        disp.setInterpolationDuration(interp);
        disp.setInterpolationDelay(0);
        disp.setTransformation(new Transformation(trans, rot, new Vector3f(scale, scale, scale), new Quaternionf()));
    }

    private void applyTransforms(float bankRoll, int interp) {
        float s = effectiveScale();
        float mb = moveBlend;

        // Lively forward lean + cute side-to-side waddle roll + squash & stretch!
        float lean = -mb * (spec.locomotion() == PetCatalog.Locomotion.GROUND_WALK ? 0.12f : 0.16f);
        float waddle = (float) Math.sin(walkPhase) * 0.11f * mb + bankRoll;
        float breathe = (float) Math.sin(idlePhase * 1.1) * 0.036f;
        float squash = (float) Math.cos(walkPhase * 2.0) * 0.075f * mb;
        float bodySy = s * (1.0f + breathe + squash);
        float bodySx = s * (1.0f - (breathe + squash) * 0.5f);

        if (bodyDisp != null && bodyDisp.isValid()) {
            Quaternionf bodyRot = new Quaternionf().rotateZ(waddle).rotateX(lean);
            bodyDisp.setInterpolationDuration(interp);
            bodyDisp.setInterpolationDelay(0);
            bodyDisp.setTransformation(new Transformation(new Vector3f(0f, 0f, 0f), bodyRot, new Vector3f(bodySx, bodySy, bodySx), new Quaternionf()));
        }

        // Expressive head nods, curious tilt & side-to-side idle look-around
        Vector3f headPiv = new Vector3f(0f, spec.headPivotY(), spec.headPivotZ());
        float headPitch = lean * 0.50f
                + (float) Math.sin(walkPhase * 2.0) * 0.14f * mb
                + (float) Math.sin(idlePhase * 0.9) * 0.07f * (1f - mb);
        float headRoll = (float) Math.sin(idlePhase * 0.65) * (happyTicks > 0 ? 0.28f : 0.16f) - waddle * 0.50f;
        float headYaw = (float) Math.sin(idlePhase * 0.45) * 0.22f * (1f - mb * 0.6f) + bankRoll * 1.5f;
        Quaternionf headRot = new Quaternionf().rotateY(headYaw).rotateX(headPitch).rotateZ(headRoll);
        float headBobY = (float) Math.sin(idlePhase * 1.1) * 0.020f + (float) Math.sin(walkPhase * 2.0) * 0.026f * mb;
        setPivotedTransform(headDisp, headPiv, headRot, new Vector3f(0f, headBobY, 0f), s, interp);

        // Appendages: ears follow head, wings anchor cleanly on body/shoulders!
        Quaternionf appRot = new Quaternionf();
        float appRx = 0f, appRy = 0f, appRz = 0f;
        boolean isWing = (spec.appendMotion() == PetCatalog.AppendageMotion.WING_FLAP
                || spec.appendMotion() == PetCatalog.AppendageMotion.FAST_WING_FLAP);
        Vector3f appPiv = isWing ? new Vector3f(0f, 0f, 0f) : headPiv;
        Vector3f appTrans = isWing ? new Vector3f(0f, 0f, 0f) : new Vector3f(0f, headBobY, 0f);
        switch (spec.appendMotion()) {
            case EAR_WIGGLE -> {
                float wig = (float) Math.sin(walkPhase * 2.0 - 0.55) * 0.24f * mb
                          + (float) Math.sin(idlePhase * 1.6) * 0.09f;
                appRx = wig + headPitch * 0.7f;
                appRy = headYaw;
                appRz = headRoll * 1.15f;
                appRot.rotateY(appRy).rotateX(appRx).rotateZ(appRz);
            }
            case WING_FLAP -> {
                float flap = (float) Math.sin(idlePhase * 4.5 + walkPhase * 1.6) * (0.24f + 0.18f * mb);
                appTrans.y += (float) Math.sin(idlePhase * 4.5 + walkPhase * 1.6) * 0.028f;
                appRx = flap + lean;
                appRz = waddle * 0.6f;
                appRot.rotateZ(appRz).rotateX(appRx);
            }
            case FAST_WING_FLAP -> {
                float flap = (float) Math.sin(idlePhase * 9.5 + walkPhase * 2.0) * 0.34f;
                appTrans.y += (float) Math.sin(idlePhase * 9.5) * 0.038f;
                appRx = flap + lean;
                appRz = waddle * 0.5f;
                appRot.rotateZ(appRz).rotateX(appRx);
            }
            case GILL_SWAY -> {
                float sway = (float) Math.sin(idlePhase * 1.9 + walkPhase * 0.5) * 0.18f;
                appRx = headPitch;
                appRy = headYaw + sway;
                appRz = headRoll;
                appRot.rotateY(appRy).rotateX(appRx).rotateZ(appRz);
            }
            case NONE -> {
                appRy = headYaw;
                appRz = headRoll * 0.6f;
                appRot.rotateY(appRy).rotateZ(appRz);
            }
        }
        setPivotedTransform(appendDisp, appPiv, appRot, appTrans, s, interp);

        // Tail / Halo / Lilypad
        Quaternionf tailRot = new Quaternionf();
        float tailRx = 0f, tailRy = 0f, tailRz = 0f;
        Vector3f tailTrans = new Vector3f(0f, 0f, 0f);
        Vector3f tailPiv = spec.tailMotion() == PetCatalog.TailMotion.HALO_SPIN
                ? new Vector3f(0f, 0.42f, -0.04f)
                : new Vector3f(0f, -0.18f, 0.22f);
        switch (spec.tailMotion()) {
            case WAG -> {
                float wagAmp = happyTicks > 0 ? 0.55f : (0.22f + 0.28f * mb);
                float wagFreq = happyTicks > 0 ? idlePhase * 5.6f : (idlePhase * 2.6f + walkPhase * 1.6f);
                tailRx = lean * 0.5f;
                tailRy = (float) Math.sin(wagFreq) * wagAmp;
                tailRz = waddle * 0.7f;
                tailRot.rotateZ(tailRz).rotateY(tailRy).rotateX(tailRx);
            }
            case HALO_SPIN -> {
                tailRy = idlePhase * 1.5f;
                tailRot.rotateY(tailRy);
                tailTrans.y = (float) Math.sin(idlePhase * 2.0) * 0.035f;
            }
            case BOUNCE -> {
                tailTrans.y = (float) Math.abs(Math.sin(walkPhase)) * 0.045f * mb;
                tailRx = (float) Math.sin(walkPhase * 2.0) * 0.18f * mb;
                tailRz = waddle * 0.7f;
                tailRot.rotateZ(tailRz).rotateX(tailRx);
            }
            case ANTENNA_BOB -> {
                tailRx = (float) Math.sin(idlePhase * 3.2) * 0.16f + lean;
                tailRot.rotateX(tailRx);
            }
            case LILYPAD_FLOAT -> {
                tailRy = (float) Math.sin(idlePhase * 0.8) * 0.12f;
                tailRot.rotateY(tailRy);
            }
        }
        setPivotedTransform(tailDisp, tailPiv, tailRot, tailTrans, s, interp);

        // Diagonal stepping legs (±35° readable cute trot!)
        float swingAmp = (spec.locomotion() == PetCatalog.Locomotion.FLOAT_AQUA)
                ? 0.26f
                : (happyTicks > 0 ? 0.62f : 0.60f * mb);
        float swing = (float) Math.sin(happyTicks > 0 ? idlePhase * 6.8f : walkPhase) * swingAmp;
        Vector3f legPiv = new Vector3f(0f, spec.legPivotY(), spec.legPivotZ());
        setPivotedTransform(legADisp, legPiv, new Quaternionf().rotateZ(waddle * 0.4f).rotateX(swing), new Vector3f(0f, 0f, 0f), s, interp);
        setPivotedTransform(legBDisp, legPiv, new Quaternionf().rotateZ(waddle * 0.4f).rotateX(-swing), new Vector3f(0f, 0f, 0f), s, interp);

        // 1:1 REAL-TIME 6-BONE SYNC TO BEDROCK via Geyser's native ArmorStand pose data bus!
        float subBobBlocks = isWing ? appTrans.y : tailTrans.y;
        syncBedrockPose(
                lean, breathe + squash, waddle,
                headPitch, headYaw, headRoll,
                appRx, appRy, appRz,
                tailRx, tailRy, tailRz,
                swing, -swing, subBobBlocks
        );
    }

    /**
     * Streams all 6 Java bone angles + squash + sub-bob directly into the invisible Bedrock
     * ArmorStand's native Geyser pose channels (body/leftArm/rightArm/leftLeg/rightLeg).
     * Leaves headPose = ZERO so the ArmorStand head anchor never double-rotates!
     * Axis parity matches Bedrock geo conversion: (+rx, -ry, -rz).
     */
    private void syncBedrockPose(
            float leanRad, float squashSum, float waddleRad,
            float headXRad, float headYRad, float headZRad,
            float appXRad, float appYRad, float appZRad,
            float tailXRad, float tailYRad, float tailZRad,
            float legAXRad, float legBXRad, float subBobBlocks) {
        if (bedrockStand == null || !bedrockStand.isValid()) return;

        int bX = degInt(leanRad);
        int bY = clampInt(Math.round(squashSum * 100f), -25, 25);
        int bZ = degInt(-waddleRad);

        int hX = degInt(headXRad);
        int hY = degInt(-headYRad);
        int hZ = degInt(-headZRad);

        int aX = degInt(appXRad);
        int aY = degInt(-appYRad);
        int aZ = degInt(-appZRad);

        int tX = degInt(tailXRad);
        int tY = degInt(-tailYRad);
        int tZ = degInt(-tailZRad);

        int lX = degInt(legAXRad);
        int lY = degInt(legBXRad);
        int lZ = clampInt(Math.round(subBobBlocks * 100f), -90, 90);

        if (!standPoseInit || changed(0, bX, bY, bZ)) {
            bedrockStand.setBodyPose(eulerDeg(bX, bY, bZ));
            save(0, bX, bY, bZ);
        }
        if (!standPoseInit || changed(1, hX, hY, hZ)) {
            bedrockStand.setLeftArmPose(eulerDeg(hX, hY, hZ));
            save(1, hX, hY, hZ);
        }
        if (!standPoseInit || changed(2, aX, aY, aZ)) {
            bedrockStand.setRightArmPose(eulerDeg(aX, aY, aZ));
            save(2, aX, aY, aZ);
        }
        if (!standPoseInit || changed(3, tX, tY, tZ)) {
            bedrockStand.setLeftLegPose(eulerDeg(tX, tY, tZ));
            save(3, tX, tY, tZ);
        }
        if (!standPoseInit || changed(4, lX, lY, lZ)) {
            bedrockStand.setRightLegPose(eulerDeg(lX, lY, lZ));
            save(4, lX, lY, lZ);
        }
        standPoseInit = true;
    }

    private boolean changed(int idx, int x, int y, int z) {
        return lastStandPose[idx][0] != x || lastStandPose[idx][1] != y || lastStandPose[idx][2] != z;
    }

    private void save(int idx, int x, int y, int z) {
        lastStandPose[idx][0] = x;
        lastStandPose[idx][1] = y;
        lastStandPose[idx][2] = z;
    }

    private static int degInt(float rad) {
        int d = Math.round((float) Math.toDegrees(rad));
        d = ((d + 180) % 360 + 360) % 360 - 180;
        return d == -180 ? 180 : d;
    }

    private static int clampInt(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static EulerAngle eulerDeg(int x, int y, int z) {
        return new EulerAngle(Math.toRadians(x), Math.toRadians(y), Math.toRadians(z));
    }

    private static float angleDiff(float from, float to) {
        return ((to - from + 540f) % 360f) - 180f;
    }

    private static float lerpAngle(float from, float to, float alpha) {
        return from + angleDiff(from, to) * alpha;
    }

    public void destroy() {
        removeSafe(bodyDisp);
        removeSafe(headDisp);
        removeSafe(appendDisp);
        removeSafe(tailDisp);
        removeSafe(legADisp);
        removeSafe(legBDisp);
        removeSafe(bedrockStand);
        removeSafe(nameplate);
        bodyDisp = headDisp = appendDisp = tailDisp = legADisp = legBDisp = null;
        bedrockStand = null;
        nameplate = null;
    }

    private static void removeSafe(Entity e) {
        if (e != null && e.isValid()) {
            e.remove();
        }
    }
}
