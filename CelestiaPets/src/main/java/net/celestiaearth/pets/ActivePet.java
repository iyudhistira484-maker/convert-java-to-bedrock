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
import org.bukkit.util.Vector;
import org.geysermc.floodgate.api.FloodgateApi;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.UUID;

/**
 * CelestiaPets v1.1.0 Dual-Renderer:
 *  - Java viewers see a 6-bone articulated ItemDisplay rig:
 *      body + head + append (ears/wings/gills) + tail/halo + leg_a + leg_b (real diagonal walking!)
 *    with exact joint-pivot rotations, subtle forward lean when running, chibi bounce, and happy 360° leap spin.
 *  - Bedrock viewers (Floodgate) see an invisible ArmorStand wearing the 64x64 3D Bedrock attachable
 *    with smooth hopping/flying/turning/spin/particles/sounds.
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

    // Animation state
    private Location currentPos;
    private float currentYaw;
    private int tickAge = 0;
    private int happyTicks = 0;
    private double prevOwnerSpeed = 0.0;
    private Location prevOwnerLoc;

    private static final MiniMessage MM = MiniMessage.miniMessage();

    public ActivePet(CelestiaPetsPlugin plugin, Player owner, PetCatalog.PetSpec spec) {
        this.plugin = plugin;
        this.ownerId = owner.getUniqueId();
        this.ownerName = owner.getName();
        this.spec = spec;
        this.currentPos = computeTargetLocation(owner);
        this.currentYaw = owner.getLocation().getYaw();
        this.prevOwnerLoc = owner.getLocation().clone();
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

        // 1. Java 6-bone articulated ItemDisplay rig (real walking legs!)
        bodyDisp   = spawnBone(world, currentPos, spec.bodyCmd());
        headDisp   = spawnBone(world, currentPos, spec.headCmd());
        appendDisp = spawnBone(world, currentPos, spec.appendCmd());
        tailDisp   = spawnBone(world, currentPos, spec.tailCmd());
        legADisp   = spawnBone(world, currentPos, spec.legACmd());
        legBDisp   = spawnBone(world, currentPos, spec.legBCmd());

        // 2. Bedrock 3D ArmorStand wearing full 64x64 pet attachable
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

        // 3. Sleek floating TextDisplay nameplate
        if (plugin.getConfig().getBoolean("settings.show-nameplate", true)) {
            String raw = plugin.getConfig().getString(
                    "settings.nameplate-format",
                    "<#FF9EC4>✦ <white><owner>'s <#FFE07A><pet> <#FF9EC4>✦"
            );
            raw = raw.replace("<owner>", ownerName).replace("<pet>", spec.displayName());
            Component title = MM.deserialize(raw);
            double labelY = spec.hoverHeight() + 1.18 * effectiveScale();
            nameplate = world.spawn(currentPos.clone().add(0, labelY, 0), TextDisplay.class, td -> {
                td.setPersistent(false);
                td.setBillboard(Display.Billboard.CENTER);
                td.setBackgroundColor(Color.fromARGB(95, 16, 18, 28));
                td.setShadowed(true);
                td.setSeeThrough(false);
                td.setTeleportDuration(2);
                td.setViewRange(0.45f);
                td.text(title);
                Transformation tr = td.getTransformation();
                tr.getScale().set(0.72f, 0.72f, 0.72f);
                td.setTransformation(tr);
            });
        }

        for (Player viewer : Bukkit.getOnlinePlayers()) {
            applyVisibility(viewer);
        }

        triggerHappyBurst(owner);
        applyTransforms(0.0, 0.0f);
    }

    private ItemDisplay spawnBone(World world, Location loc, int cmd) {
        return world.spawn(loc, ItemDisplay.class, disp -> {
            disp.setPersistent(false);
            disp.setItemStack(createModelItem(cmd));
            disp.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            disp.setBillboard(Display.Billboard.FIXED);
            disp.setTeleportDuration(2);
            disp.setInterpolationDuration(3);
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
        double offR = plugin.getConfig().getDouble("settings.follow-right", 1.05);
        double offB = plugin.getConfig().getDouble("settings.follow-back", 0.75);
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
            prevOwnerLoc = oLoc.clone();
            teleportAll(currentPos, currentYaw, 0.0);
            return;
        }

        double maxDist = plugin.getConfig().getDouble("settings.teleport-distance", 18.0);
        Location target = computeTargetLocation(owner);
        double distSq = currentPos.distanceSquared(target);
        if (distSq > maxDist * maxDist) {
            currentPos = target.clone();
            currentYaw = oLoc.getYaw();
        } else {
            double lerp = distSq > 9.0 ? 0.36 : 0.24;
            currentPos.setX(currentPos.getX() + (target.getX() - currentPos.getX()) * lerp);
            currentPos.setY(currentPos.getY() + (target.getY() - currentPos.getY()) * lerp);
            currentPos.setZ(currentPos.getZ() + (target.getZ() - currentPos.getZ()) * lerp);
        }

        double ownerMove = oLoc.getWorld().equals(prevOwnerLoc.getWorld())
                ? oLoc.toVector().setY(0).distance(prevOwnerLoc.toVector().setY(0))
                : 0.0;
        prevOwnerLoc = oLoc.clone();
        prevOwnerSpeed = prevOwnerSpeed * 0.65 + ownerMove * 0.35;
        boolean moving = prevOwnerSpeed > 0.06 || distSq > 0.35;

        float desiredYaw = oLoc.getYaw();
        if (distSq > 0.25) {
            Vector delta = target.toVector().subtract(currentPos.toVector());
            if (delta.lengthSquared() > 0.04) {
                desiredYaw = (float) Math.toDegrees(Math.atan2(-delta.getX(), delta.getZ()));
            }
        }
        currentYaw = lerpAngle(currentYaw, desiredYaw, 0.28f);

        double t = tickAge * 0.14;
        double bobY;
        if (spec.locomotion() == PetCatalog.Locomotion.FLY_GLIDE) {
            bobY = Math.sin(t * 1.45) * 0.16;
        } else if (spec.locomotion() == PetCatalog.Locomotion.FLOAT_AQUA) {
            bobY = Math.sin(t * 1.15) * 0.11;
        } else {
            // Crisp stride bounce while walking (extra bouncy for rabbit & frog!)
            double hopH = (spec.id().equals("easterbunny") || spec.id().equals("frog")) ? 0.24 : 0.12;
            bobY = moving ? Math.abs(Math.sin(t * 2.8)) * hopH : Math.abs(Math.sin(t * 0.8)) * 0.03;
        }

        float spinYaw = 0f;
        if (happyTicks > 0) {
            float prog = 1.0f - (happyTicks / 28.0f);
            spinYaw = prog * 360f;
            bobY += Math.sin(prog * Math.PI) * 0.58;
        }

        teleportAll(currentPos, currentYaw + spinYaw, bobY);
        applyTransforms(t, moving ? 1.0f : 0.0f);

        if (plugin.getConfig().getBoolean("settings.ambient-particles", true) && tickAge % 18 == 0) {
            currentPos.getWorld().spawnParticle(
                    spec.particle(),
                    currentPos.clone().add(0, bobY + 0.55 * effectiveScale(), 0),
                    1, 0.22, 0.18, 0.22, 0.01
            );
        }
    }

    private void teleportAll(Location base, float yaw, double bobY) {
        Location petLoc = base.clone().add(0, bobY + 0.50 * effectiveScale(), 0);
        petLoc.setYaw(yaw + 180f); // ItemDisplay FIXED model front is -Z (north)
        petLoc.setPitch(0f);

        if (bodyDisp   != null && bodyDisp.isValid())   bodyDisp.teleport(petLoc);
        if (headDisp   != null && headDisp.isValid())   headDisp.teleport(petLoc);
        if (appendDisp != null && appendDisp.isValid()) appendDisp.teleport(petLoc);
        if (tailDisp   != null && tailDisp.isValid())   tailDisp.teleport(petLoc);
        if (legADisp   != null && legADisp.isValid())   legADisp.teleport(petLoc);
        if (legBDisp   != null && legBDisp.isValid())   legBDisp.teleport(petLoc);

        if (bedrockStand != null && bedrockStand.isValid()) {
            Location st = base.clone().add(0, bobY - 1.42, 0);
            st.setYaw(yaw);
            st.setPitch(0f);
            bedrockStand.teleport(st);
        }

        if (nameplate != null && nameplate.isValid()) {
            nameplate.teleport(base.clone().add(0, bobY + 1.18 * effectiveScale(), 0));
        }
    }

    /**
     * Exact joint-pivot transformation: rotates vertex space around pivot p = (px, py, pz)*s
     * so legs swing from their true hip socket and head nods from its neck!
     */
    private void setPivotedTransform(ItemDisplay disp, Vector3f pivotLocal, Quaternionf rot,
                                     Vector3f extraTrans, float scale) {
        if (disp == null || !disp.isValid()) return;
        Vector3f p = new Vector3f(pivotLocal).mul(scale);
        Vector3f rp = new Vector3f(p).rotate(rot);
        Vector3f trans = new Vector3f(p).sub(rp).add(extraTrans);
        disp.setInterpolationDelay(0);
        disp.setTransformation(new Transformation(trans, rot, new Vector3f(scale, scale, scale), new Quaternionf()));
    }

    private void applyTransforms(double t, float moveFactor) {
        float s = effectiveScale();
        // Forward lean when running/walking (subtle cute momentum!)
        float lean = moveFactor * (spec.locomotion() == PetCatalog.Locomotion.GROUND_WALK ? 0.08f : 0.14f);
        float breathe = (float) Math.sin(t * 1.1) * 0.03f;
        float hopSq = moveFactor * (float) Math.sin(t * 5.6) * 0.035f;

        if (bodyDisp != null && bodyDisp.isValid()) {
            Quaternionf bodyRot = new Quaternionf().rotateX(lean);
            float bodySy = s * (1.0f + breathe + hopSq);
            float bodySx = s * (1.0f - (breathe + hopSq) * 0.5f);
            bodyDisp.setInterpolationDelay(0);
            bodyDisp.setTransformation(new Transformation(new Vector3f(0f, 0f, 0f), bodyRot, new Vector3f(bodySx, bodySy, bodySx), new Quaternionf()));
        }

        // Head: nods from neck pivot + curious tilt when idle!
        Vector3f headPiv = new Vector3f(0f, spec.headPivotY(), spec.headPivotZ());
        float headPitch = lean * 0.5f + (float) (Math.sin(t * (moveFactor > 0.5 ? 2.8 : 0.7)) * (moveFactor > 0.5 ? 0.08 : 0.05));
        float headRoll = (float) (Math.sin(t * 0.55) * (happyTicks > 0 ? 0.20 : 0.08));
        float headYaw = (float) (Math.sin(t * 0.42) * 0.14);
        Quaternionf headRot = new Quaternionf().rotateY(headYaw).rotateX(headPitch).rotateZ(headRoll);
        setPivotedTransform(headDisp, headPiv, headRot, new Vector3f(0f, (float) (Math.sin(t * 1.1) * 0.018), 0f), s);

        // Appendages (ears / wings / gills)
        Quaternionf appRot = new Quaternionf();
        Vector3f appTrans = new Vector3f(0f, 0f, 0f);
        switch (spec.appendMotion()) {
            case EAR_WIGGLE -> {
                float wig = (float) Math.sin(t * (moveFactor > 0.5 ? 4.2 : 1.3)) * 0.10f;
                appRot.rotateX(wig).rotateZ(headRoll * 1.1f);
            }
            case WING_FLAP -> {
                float flap = (float) Math.sin(t * 6.5) * 0.20f;
                appTrans.y = (float) Math.sin(t * 6.5) * 0.03f;
                appRot.rotateX(flap);
            }
            case FAST_WING_FLAP -> {
                float flap = (float) Math.sin(t * 14.0) * 0.26f;
                appTrans.y = (float) Math.sin(t * 14.0) * 0.045f;
                appRot.rotateX(flap);
            }
            case GILL_SWAY -> {
                float sway = (float) Math.sin(t * 2.2) * 0.12f;
                appRot.rotateY(sway).rotateZ(headRoll);
            }
            case NONE -> appRot.rotateZ(headRoll * 0.5f);
        }
        setPivotedTransform(appendDisp, headPiv, appRot, appTrans, s);

        // Tail / Halo / Lilypad
        Quaternionf tailRot = new Quaternionf();
        Vector3f tailTrans = new Vector3f(0f, 0f, 0f);
        Vector3f tailPiv = spec.tailMotion() == PetCatalog.TailMotion.HALO_SPIN
                ? new Vector3f(0f, 0.42f, -0.04f)
                : new Vector3f(0f, -0.18f, 0.22f);
        switch (spec.tailMotion()) {
            case WAG -> {
                float wag = (float) Math.sin(t * (happyTicks > 0 ? 7.5 : (moveFactor > 0.5 ? 5.0 : 2.2))) * 0.26f;
                tailRot.rotateY(wag);
            }
            case HALO_SPIN -> {
                tailRot.rotateY((float) (t * 1.8));
                tailTrans.y = (float) Math.sin(t * 2.2) * 0.03f;
            }
            case BOUNCE -> {
                tailTrans.y = (float) Math.abs(Math.sin(t * 2.8)) * 0.025f;
                tailRot.rotateX((float) Math.sin(t * 2.8) * 0.08f);
            }
            case ANTENNA_BOB -> tailRot.rotateX((float) Math.sin(t * 4.2) * 0.12f);
            case LILYPAD_FLOAT -> {
                tailRot.rotateY((float) Math.sin(t * 0.6) * 0.08f);
                tailTrans.y = 0f;
            }
        }
        setPivotedTransform(tailDisp, tailPiv, tailRot, tailTrans, s);

        // TRUE 4-LEGGED DIAGONAL WALKING STRIDE (leg_a vs leg_b opposite phase around hip pivot!)
        float swingAmp = (spec.locomotion() == PetCatalog.Locomotion.FLOAT_AQUA)
                ? 0.22f
                : (happyTicks > 0 ? 0.52f : moveFactor * 0.44f);
        float legSpeed = (happyTicks > 0) ? 7.0f : (spec.locomotion() == PetCatalog.Locomotion.FLOAT_AQUA ? 2.6f : 5.2f);
        float swing = (float) Math.sin(t * legSpeed) * swingAmp;
        Vector3f legPiv = new Vector3f(0f, spec.legPivotY(), spec.legPivotZ());
        setPivotedTransform(legADisp, legPiv, new Quaternionf().rotateX(swing + lean * 0.3f), new Vector3f(0f, 0f, 0f), s);
        setPivotedTransform(legBDisp, legPiv, new Quaternionf().rotateX(-swing + lean * 0.3f), new Vector3f(0f, 0f, 0f), s);
    }

    private static float lerpAngle(float from, float to, float alpha) {
        float diff = ((to - from + 540f) % 360f) - 180f;
        return from + diff * alpha;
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
