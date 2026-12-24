package net.celestiaearth.pets;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.util.Transformation;
import org.geysermc.floodgate.api.FloodgateApi;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.UUID;

/**
 * CelestiaPets v1.2.0 Dual-Renderer (Fluid Motion Upgrade):
 *  - Java viewers see a 6-bone articulated ItemDisplay rig:
 *      body + head + append (ears/wings/gills) + tail/halo + leg_a + leg_b
 *    with:
 *      * Real velocity-driven facing (turns 180° cleanly when you walk backward — zero moonwalking!)
 *      * Smooth idle gaze toward owner when standing still
 *      * Continuous ease-in/ease-out moveBlend (zero robotic snapping!)
 *      * Speed-scaled gait phase, body waddle roll, turn banking roll, forward lean, squash & stretch
 *      * Exact matched interpolationDuration == stepTicks for silky 60-144fps client motion
 *  - Bedrock viewers (Floodgate) see an invisible ArmorStand wearing the 64x64 3D attachable.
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

    // Bedrock 3D attachable rig
    private ArmorStand bedrockStand;

    // Shared floating nameplate
    private TextDisplay nameplate;

    // Fluid animation state
    private Location currentPos;
    private float currentYaw;
    private float prevYaw;
    private float turnBank = 0f;
    private float moveBlend = 0f;
    private float walkPhase = 0f;
    private float idlePhase = 0f;
    private float smoothSpeed = 0f;
    private int idleTicks = 0;
    private int tickAge = 0;
    private int happyTicks = 0;

    private static final MiniMessage MM = MiniMessage.miniMessage();

    public ActivePet(CelestiaPetsPlugin plugin, Player owner, PetCatalog.PetSpec spec) {
        this.plugin = plugin;
        this.ownerId = owner.getUniqueId();
        this.ownerName = owner.getName();
        this.spec = spec;
        this.currentPos = computeTargetLocation(owner);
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

        int interp = Math.max(1, plugin.getConfig().getInt("settings.animation-interval-ticks", 2));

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
            stand.getEquipment().setHelmet(createModelItem(spec.fullCmd()));
        });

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
                td.setTeleportDuration(interp);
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
            disp.setTeleportDuration(interp);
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

    private Location computeTargetLocation(Player owner) {
        Location ol = owner.getLocation();
        double yawRad = Math.toRadians(ol.getYaw());
        double fwdX = -Math.sin(yawRad);
        double fwdZ = Math.cos(yawRad);
        double rightX = -fwdZ;
        double rightZ = fwdX;
        double offR = plugin.getConfig().getDouble("settings.follow-right", 1.25);
        double offB = plugin.getConfig().getDouble("settings.follow-back", 0.25);
        return new Location(
                ol.getWorld(),
                ol.getX() + rightX * offR - fwdX * offB,
                ol.getY() + spec.hoverHeight(),
                ol.getZ() + rightZ * offR - fwdZ * offB,
                ol.getYaw(),
                0f
        );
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
            currentPos = computeTargetLocation(owner);
            currentYaw = oLoc.getYaw();
            prevYaw = currentYaw;
            smoothSpeed = 0f;
            moveBlend = 0f;
            teleportAll(currentPos, currentYaw, 0.0, stepTicks);
            return;
        }

        double maxDist = plugin.getConfig().getDouble("settings.teleport-distance", 18.0);
        Location target = computeTargetLocation(owner);
        double distSq = currentPos.distanceSquared(target);

        double oldX = currentPos.getX();
        double oldZ = currentPos.getZ();

        if (distSq > maxDist * maxDist) {
            currentPos = target.clone();
            currentYaw = oLoc.getYaw();
            prevYaw = currentYaw;
            smoothSpeed = 0f;
        } else {
            // Smooth spring-like catchup (gentler close up, snappier when far behind!)
            double lerp = distSq > 12.0 ? 0.34 : (distSq > 2.5 ? 0.24 : 0.16);
            currentPos.setX(currentPos.getX() + (target.getX() - currentPos.getX()) * lerp);
            currentPos.setY(currentPos.getY() + (target.getY() - currentPos.getY()) * lerp);
            currentPos.setZ(currentPos.getZ() + (target.getZ() - currentPos.getZ()) * lerp);
        }

        // Measure REAL pet travel velocity vector (works identically whether owner walks forward, sideways, OR BACKWARD!)
        double vx = currentPos.getX() - oldX;
        double vz = currentPos.getZ() - oldZ;
        double stepDist = Math.hypot(vx, vz);
        float instSpeed = (float) (stepDist / Math.max(1, stepTicks));
        smoothSpeed = smoothSpeed * 0.55f + instSpeed * 0.45f;

        boolean moving = smoothSpeed > 0.015f;
        if (moving) {
            idleTicks = 0;
        } else {
            idleTicks += stepTicks;
        }

        // Smooth ease-in / ease-out blend factor (eliminates robotic binary start/stop!)
        float targetBlend = Math.min(1.0f, smoothSpeed / 0.12f);
        if (!moving) targetBlend = 0f;
        moveBlend += (targetBlend - moveBlend) * 0.24f;
        if (moveBlend < 0.005f) moveBlend = 0f;

        // TRUE VELOCITY FACING: turns around 180° cleanly whenever walking backward!
        float desiredYaw;
        if (stepDist > 0.022) {
            desiredYaw = (float) Math.toDegrees(Math.atan2(-vx, vz));
        } else if (idleTicks > 18) {
            // When resting beside you, warmly turn to look UP at the owner!
            double dxO = oLoc.getX() - currentPos.getX();
            double dzO = oLoc.getZ() - currentPos.getZ();
            if (dxO * dxO + dzO * dzO > 0.09) {
                desiredYaw = (float) Math.toDegrees(Math.atan2(-dxO, dzO));
            } else {
                desiredYaw = currentYaw;
            }
        } else {
            desiredYaw = currentYaw;
        }

        prevYaw = currentYaw;
        float turnRate = (stepDist > 0.022) ? 0.30f : 0.09f;
        currentYaw = lerpAngle(currentYaw, desiredYaw, turnRate);

        // Compute angular turn velocity for playful banking roll into corners!
        float yawDelta = angleDiff(prevYaw, currentYaw);
        float targetBank = Math.max(-0.20f, Math.min(0.20f, yawDelta * 0.014f)) * (0.35f + 0.65f * moveBlend);
        turnBank += (targetBank - turnBank) * 0.28f;

        // Continuous speed-coupled walk phase + calm idle phase (zero phase jumps!)
        float dt = stepTicks * 0.05f; // seconds per update
        idlePhase += dt * 2.2f;
        float gaitFreq = 4.5f + Math.min(1.4f, smoothSpeed * 6.0f) * 5.2f;
        walkPhase += dt * gaitFreq * (0.15f + 0.85f * moveBlend);

        double bobY;
        if (spec.locomotion() == PetCatalog.Locomotion.FLY_GLIDE) {
            bobY = Math.sin(idlePhase * 1.45) * 0.14 + Math.sin(walkPhase * 0.9) * 0.06 * moveBlend;
        } else if (spec.locomotion() == PetCatalog.Locomotion.FLOAT_AQUA) {
            bobY = Math.sin(idlePhase * 1.15) * 0.09 + Math.sin(walkPhase * 0.8) * 0.05 * moveBlend;
        } else {
            // Fluid arc bounce scaled smoothly by moveBlend!
            double hopH = (spec.id().equals("easterbunny") || spec.id().equals("frog")) ? 0.22 : 0.11;
            double strideBounce = Math.abs(Math.sin(walkPhase)) * hopH * moveBlend;
            double idleBreathBob = (Math.sin(idlePhase * 0.85) * 0.5 + 0.5) * 0.025 * (1.0 - moveBlend);
            bobY = strideBounce + idleBreathBob;
        }

        float spinYaw = 0f;
        if (happyTicks > 0) {
            float prog = 1.0f - (happyTicks / 28.0f);
            float ease = (float) (0.5 - 0.5 * Math.cos(prog * Math.PI));
            spinYaw = ease * 360f;
            bobY += Math.sin(prog * Math.PI) * 0.52;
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
        Location petLoc = base.clone().add(0, bobY + 0.50 * effectiveScale(), 0);
        petLoc.setYaw(yaw + 180f); // ItemDisplay FIXED front is -Z (north)
        petLoc.setPitch(0f);

        tp(bodyDisp, petLoc, interp);
        tp(headDisp, petLoc, interp);
        tp(appendDisp, petLoc, interp);
        tp(tailDisp, petLoc, interp);
        tp(legADisp, petLoc, interp);
        tp(legBDisp, petLoc, interp);

        if (bedrockStand != null && bedrockStand.isValid()) {
            Location st = base.clone().add(0, bobY - 1.42, 0);
            st.setYaw(yaw);
            st.setPitch(0f);
            bedrockStand.teleport(st);
        }

        if (nameplate != null && nameplate.isValid()) {
            nameplate.setTeleportDuration(interp);
            nameplate.teleport(base.clone().add(0, bobY + 1.15 * effectiveScale(), 0));
        }
    }

    private void tp(ItemDisplay d, Location loc, int interp) {
        if (d != null && d.isValid()) {
            d.setTeleportDuration(interp);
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

        // Forward running lean (NEGATIVE X rotation pitches head -Z forward/down in Minecraft!)
        float lean = -mb * (spec.locomotion() == PetCatalog.Locomotion.GROUND_WALK ? 0.10f : 0.15f);
        // Lively cute side-to-side body waddle synchronized with leg stride!
        float waddle = (float) Math.sin(walkPhase) * 0.085f * mb + bankRoll;
        float breathe = (float) Math.sin(idlePhase * 1.1) * 0.032f;
        // Squash-and-stretch on hop takeoff/landing!
        float squash = (float) Math.cos(walkPhase * 2.0) * 0.055f * mb;
        float bodySy = s * (1.0f + breathe + squash);
        float bodySx = s * (1.0f - (breathe + squash) * 0.5f);

        if (bodyDisp != null && bodyDisp.isValid()) {
            Quaternionf bodyRot = new Quaternionf().rotateZ(waddle).rotateX(lean);
            bodyDisp.setInterpolationDuration(interp);
            bodyDisp.setInterpolationDelay(0);
            bodyDisp.setTransformation(new Transformation(new Vector3f(0f, 0f, 0f), bodyRot, new Vector3f(bodySx, bodySy, bodySx), new Quaternionf()));
        }

        // Head: nods smoothly with stride, looks around & tilts curiously when idle!
        Vector3f headPiv = new Vector3f(0f, spec.headPivotY(), spec.headPivotZ());
        float headPitch = lean * 0.45f
                + (float) Math.sin(walkPhase * 2.0) * 0.09f * mb
                + (float) Math.sin(idlePhase * 0.85) * 0.06f * (1f - mb);
        float headRoll = (float) Math.sin(idlePhase * 0.65) * (happyTicks > 0 ? 0.24f : 0.14f) - waddle * 0.45f;
        float headYaw = (float) Math.sin(idlePhase * 0.42) * 0.20f * (1f - mb * 0.6f) + bankRoll * 1.4f;
        Quaternionf headRot = new Quaternionf().rotateY(headYaw).rotateX(headPitch).rotateZ(headRoll);
        float headBobY = (float) Math.sin(idlePhase * 1.1) * 0.018f + (float) Math.sin(walkPhase * 2.0) * 0.020f * mb;
        setPivotedTransform(headDisp, headPiv, headRot, new Vector3f(0f, headBobY, 0f), s, interp);

        // Appendages (ears / wings / gills) — springy secondary motion!
        Quaternionf appRot = new Quaternionf();
        Vector3f appPiv = (spec.appendMotion() == PetCatalog.AppendageMotion.WING_FLAP
                || spec.appendMotion() == PetCatalog.AppendageMotion.FAST_WING_FLAP)
                ? new Vector3f(0f, 0f, 0f)
                : headPiv;
        Vector3f appTrans = (spec.appendMotion() == PetCatalog.AppendageMotion.WING_FLAP
                || spec.appendMotion() == PetCatalog.AppendageMotion.FAST_WING_FLAP)
                ? new Vector3f(0f, 0f, 0f)
                : new Vector3f(0f, headBobY, 0f);
        switch (spec.appendMotion()) {
            case EAR_WIGGLE -> {
                float wig = (float) Math.sin(walkPhase * 2.0 - 0.6) * 0.16f * mb
                          + (float) Math.sin(idlePhase * 1.5) * 0.07f;
                appRot.rotateY(headYaw).rotateX(wig + headPitch * 0.6f).rotateZ(headRoll * 1.15f);
            }
            case WING_FLAP -> {
                float flap = (float) Math.sin(idlePhase * 4.0 + walkPhase * 1.5) * (0.22f + 0.16f * mb);
                appTrans.y += (float) Math.sin(idlePhase * 4.0 + walkPhase * 1.5) * 0.025f;
                appRot.rotateZ(waddle * 0.6f).rotateX(flap + lean);
            }
            case FAST_WING_FLAP -> {
                float flap = (float) Math.sin(idlePhase * 9.0 + walkPhase * 2.0) * 0.30f;
                appTrans.y += (float) Math.sin(idlePhase * 9.0) * 0.035f;
                appRot.rotateZ(waddle * 0.5f).rotateX(flap + lean);
            }
            case GILL_SWAY -> {
                float sway = (float) Math.sin(idlePhase * 1.8 + walkPhase * 0.5) * 0.15f;
                appRot.rotateY(headYaw + sway).rotateX(headPitch).rotateZ(headRoll);
            }
            case NONE -> appRot.rotateY(headYaw).rotateZ(headRoll * 0.6f);
        }
        setPivotedTransform(appendDisp, appPiv, appRot, appTrans, s, interp);

        // Tail / Halo / Lilypad — lively follow-through wag!
        Quaternionf tailRot = new Quaternionf();
        Vector3f tailTrans = new Vector3f(0f, 0f, 0f);
        Vector3f tailPiv = spec.tailMotion() == PetCatalog.TailMotion.HALO_SPIN
                ? new Vector3f(0f, 0.42f, -0.04f)
                : new Vector3f(0f, -0.18f, 0.22f);
        switch (spec.tailMotion()) {
            case WAG -> {
                float wagAmp = happyTicks > 0 ? 0.50f : (0.18f + 0.26f * mb);
                float wagFreq = happyTicks > 0 ? idlePhase * 5.2f : (idlePhase * 2.4f + walkPhase * 1.4f);
                tailRot.rotateZ(waddle * 0.7f).rotateY((float) Math.sin(wagFreq) * wagAmp).rotateX(lean * 0.5f);
            }
            case HALO_SPIN -> {
                tailRot.rotateY(idlePhase * 1.4f);
                tailTrans.y = (float) Math.sin(idlePhase * 2.0) * 0.032f;
            }
            case BOUNCE -> {
                tailTrans.y = (float) Math.abs(Math.sin(walkPhase)) * 0.035f * mb;
                tailRot.rotateZ(waddle * 0.6f).rotateX((float) Math.sin(walkPhase * 2.0) * 0.14f * mb);
            }
            case ANTENNA_BOB -> tailRot.rotateX((float) Math.sin(idlePhase * 3.0) * 0.14f + lean);
            case LILYPAD_FLOAT -> tailRot.rotateY((float) Math.sin(idlePhase * 0.8) * 0.10f);
        }
        setPivotedTransform(tailDisp, tailPiv, tailRot, tailTrans, s, interp);

        // Diagonal walking legs — fluidly scaled by moveBlend so they gently settle when stopping!
        float swingAmp = (spec.locomotion() == PetCatalog.Locomotion.FLOAT_AQUA)
                ? 0.24f
                : (happyTicks > 0 ? 0.55f : 0.52f * mb);
        float swing = (float) Math.sin(happyTicks > 0 ? idlePhase * 6.5f : walkPhase) * swingAmp;
        Vector3f legPiv = new Vector3f(0f, spec.legPivotY(), spec.legPivotZ());
        setPivotedTransform(legADisp, legPiv, new Quaternionf().rotateZ(waddle * 0.4f).rotateX(swing), new Vector3f(0f, 0f, 0f), s, interp);
        setPivotedTransform(legBDisp, legPiv, new Quaternionf().rotateZ(waddle * 0.4f).rotateX(-swing), new Vector3f(0f, 0f, 0f), s, interp);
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
