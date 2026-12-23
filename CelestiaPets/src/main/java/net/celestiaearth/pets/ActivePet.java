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
 * Dual-renderer animated companion pet:
 *  - Java viewers see 4 articulated ItemDisplay bones (body + head + appendage + tail)
 *    with buttery-smooth client-side interpolation (teleport=2, interp=3).
 *  - Bedrock viewers (Floodgate) see an invisible ArmorStand wearing the full 3D Bedrock
 *    attachable pet model, smoothly bobbing, hopping, turning, and spinning.
 *  - Both share a sleek floating TextDisplay nameplate and happy spin/particle/sound interactions.
 */
public final class ActivePet {

    private final CelestiaPetsPlugin plugin;
    private final UUID ownerId;
    private final String ownerName;
    private final PetCatalog.PetSpec spec;

    // Java 4-bone articulated rig
    private ItemDisplay bodyDisp;
    private ItemDisplay headDisp;
    private ItemDisplay appendDisp;
    private ItemDisplay tailDisp;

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

        // 1. Java 4-bone articulated ItemDisplay rig
        bodyDisp = spawnBone(world, currentPos, spec.bodyCmd());
        headDisp = spawnBone(world, currentPos, spec.headCmd());
        appendDisp = spawnBone(world, currentPos, spec.appendCmd());
        tailDisp = spawnBone(world, currentPos, spec.tailCmd());

        // 2. Bedrock 3D ArmorStand wearing full pet attachable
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
            double labelY = spec.hoverHeight() + 1.15 * effectiveScale();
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

        // Cross-visibility: Java sees 4-bone ItemDisplay; Bedrock sees ArmorStand 3D pet!
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            applyVisibility(viewer);
        }

        // Initial joyful spawn animation!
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
            show(viewer, bedrockStand);
        } else {
            show(viewer, bodyDisp);
            show(viewer, headDisp);
            show(viewer, appendDisp);
            show(viewer, tailDisp);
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
            // Smooth spring-lerp follow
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

        // Smooth yaw: face direction of travel when moving, otherwise face owner's look yaw
        float desiredYaw = oLoc.getYaw();
        if (distSq > 0.25) {
            Vector delta = target.toVector().subtract(currentPos.toVector());
            if (delta.lengthSquared() > 0.04) {
                desiredYaw = (float) Math.toDegrees(Math.atan2(-delta.getX(), delta.getZ()));
            }
        }
        currentYaw = lerpAngle(currentYaw, desiredYaw, 0.28f);

        // Bounce / float height offset
        double t = tickAge * 0.14;
        double bobY;
        if (spec.locomotion() == PetCatalog.Locomotion.FLY_GLIDE) {
            bobY = Math.sin(t * 1.45) * 0.16;
        } else if (spec.locomotion() == PetCatalog.Locomotion.FLOAT_AQUA) {
            bobY = Math.sin(t * 1.15) * 0.11;
        } else {
            bobY = moving ? Math.abs(Math.sin(t * 2.3)) * 0.24 : Math.abs(Math.sin(t * 0.8)) * 0.04;
        }

        // Joyful 360-degree leap spin during happy burst!
        float spinYaw = 0f;
        if (happyTicks > 0) {
            float prog = 1.0f - (happyTicks / 28.0f);
            spinYaw = prog * 360f;
            bobY += Math.sin(prog * Math.PI) * 0.58;
        }

        teleportAll(currentPos, currentYaw + spinYaw, bobY);
        applyTransforms(t, moving ? 1.0f : 0.0f);

        // Subtle ambient particles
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

        if (bodyDisp != null && bodyDisp.isValid()) bodyDisp.teleport(petLoc);
        if (headDisp != null && headDisp.isValid()) headDisp.teleport(petLoc);
        if (appendDisp != null && appendDisp.isValid()) appendDisp.teleport(petLoc);
        if (tailDisp != null && tailDisp.isValid()) tailDisp.teleport(petLoc);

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

    private void applyTransforms(double t, float moveFactor) {
        float s = effectiveScale();
        // Cute breathing squash & stretch
        float breathe = (float) Math.sin(t * 1.1) * 0.035f;
        float hopSquash = moveFactor * (float) Math.sin(t * 4.6) * 0.055f;
        float bodySy = s * (1.0f + breathe + hopSquash);
        float bodySx = s * (1.0f - (breathe + hopSquash) * 0.5f);

        setTransform(bodyDisp, new Vector3f(0f, 0f, 0f), new Quaternionf(), new Vector3f(bodySx, bodySy, bodySx));

        // Head: gentle bob + curious tilt when idle + nod when hopping
        float headPitch = (float) (Math.sin(t * (moveFactor > 0.5 ? 2.4 : 0.7)) * (moveFactor > 0.5 ? 0.10 : 0.06));
        float headRoll = (float) (Math.sin(t * 0.55) * (happyTicks > 0 ? 0.22 : 0.09));
        float headYaw = (float) (Math.sin(t * 0.42) * 0.14);
        Quaternionf headRot = new Quaternionf().rotateY(headYaw).rotateX(headPitch).rotateZ(headRoll);
        setTransform(headDisp, new Vector3f(0f, (float) (Math.sin(t * 1.1) * 0.025), 0f), headRot, new Vector3f(s, s, s));

        // Appendages (ears / wings / gills)
        Quaternionf appRot = new Quaternionf();
        Vector3f appTrans = new Vector3f(0f, 0f, 0f);
        switch (spec.appendMotion()) {
            case EAR_WIGGLE -> {
                float wig = (float) Math.sin(t * (moveFactor > 0.5 ? 3.8 : 1.3)) * 0.09f;
                appRot.rotateX(wig).rotateZ(headRoll * 1.15f);
            }
            case WING_FLAP -> {
                float flap = (float) Math.sin(t * 6.5) * 0.18f;
                appTrans.y = (float) Math.sin(t * 6.5) * 0.04f;
                appRot.rotateX(flap);
            }
            case FAST_WING_FLAP -> {
                float flap = (float) Math.sin(t * 14.0) * 0.24f;
                appTrans.y = (float) Math.sin(t * 14.0) * 0.055f;
                appRot.rotateX(flap);
            }
            case GILL_SWAY -> {
                float sway = (float) Math.sin(t * 2.2) * 0.10f;
                appRot.rotateY(sway).rotateZ(headRoll);
            }
            case NONE -> appRot.rotateZ(headRoll * 0.6f);
        }
        setTransform(appendDisp, appTrans, appRot, new Vector3f(s, s, s));

        // Tail / Halo / Lilypad
        Quaternionf tailRot = new Quaternionf();
        Vector3f tailTrans = new Vector3f(0f, 0f, 0f);
        switch (spec.tailMotion()) {
            case WAG -> {
                float wag = (float) Math.sin(t * (happyTicks > 0 ? 7.5 : (moveFactor > 0.5 ? 4.5 : 2.2))) * 0.22f;
                tailRot.rotateY(wag);
            }
            case HALO_SPIN -> {
                tailRot.rotateY((float) (t * 1.6));
                tailTrans.y = (float) Math.sin(t * 2.2) * 0.04f;
            }
            case BOUNCE -> {
                tailTrans.y = (float) Math.abs(Math.sin(t * 2.6)) * 0.03f;
                tailRot.rotateX((float) Math.sin(t * 2.6) * 0.06f);
            }
            case ANTENNA_BOB -> {
                tailRot.rotateX((float) Math.sin(t * 4.2) * 0.10f);
            }
            case LILYPAD_FLOAT -> {
                tailRot.rotateY((float) Math.sin(t * 0.6) * 0.08f);
                tailTrans.y = -0.02f;
            }
        }
        setTransform(tailDisp, tailTrans, tailRot, new Vector3f(s, s, s));
    }

    private void setTransform(ItemDisplay disp, Vector3f trans, Quaternionf leftRot, Vector3f scale) {
        if (disp == null || !disp.isValid()) return;
        disp.setInterpolationDelay(0);
        disp.setTransformation(new Transformation(trans, leftRot, scale, new Quaternionf()));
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
        removeSafe(bedrockStand);
        removeSafe(nameplate);
        bodyDisp = headDisp = appendDisp = tailDisp = null;
        bedrockStand = null;
        nameplate = null;
    }

    private static void removeSafe(Entity e) {
        if (e != null && e.isValid()) {
            e.remove();
        }
    }
}
