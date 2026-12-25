package id.celestia.weapons;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class CelestiaWeaponsPlugin extends JavaPlugin implements Listener, TabExecutor {
    private NamespacedKey weaponKey;
    private NamespacedKey dmgAttrKey;
    private NamespacedKey spdAttrKey;
    private BukkitTask auraTask;
    private int auraTickCounter = 0;
    private final Map<UUID, Long> novaCooldownMs = new HashMap<>();
    private final Map<UUID, Long> lastInteractTick = new HashMap<>();
    private UUID activeNovaTargetId;
    private UUID activeNovaAttackerId;
    private boolean activeNovaDamageLanded;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        weaponKey = new NamespacedKey(this, "weapon_id");
        dmgAttrKey = new NamespacedKey(this, "frostflame_attack_damage");
        spdAttrKey = new NamespacedKey(this, "frostflame_attack_speed");

        Bukkit.getPluginManager().registerEvents(this, this);
        var cmd = getCommand("cweapons");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }

        startAuraTask();
        getLogger().info("CelestiaWeapons 1.0.0 enabled (Frostflame Katana hybrid animated weapon ready!)");
    }

    @Override
    public void onDisable() {
        if (auraTask != null) {
            auraTask.cancel();
            auraTask = null;
        }
        novaCooldownMs.clear();
        lastInteractTick.clear();
        activeNovaTargetId = null;
        activeNovaAttackerId = null;
        activeNovaDamageLanded = false;
    }

    private void startAuraTask() {
        if (auraTask != null) {
            auraTask.cancel();
            auraTask = null;
        }
        if (!getConfig().getBoolean("aura.enabled", true)) {
            return;
        }
        long interval = Math.max(2L, getConfig().getLong("aura.interval-ticks", 4L));
        auraTask = Bukkit.getScheduler().runTaskTimer(this, this::tickAmbientAuras, interval, interval);
    }

    private void tickAmbientAuras() {
        auraTickCounter++;
        double viewRadius = getConfig().getDouble("aura.view-radius", 24.0);
        int flameCount = Math.max(1, getConfig().getInt("aura.flame-particles", 2));
        int snowCount = Math.max(0, getConfig().getInt("aura.snow-particles", 1));
        double sparkleChance = getConfig().getDouble("aura.sparkle-chance", 0.35);

        for (Player p : Bukkit.getOnlinePlayers()) {
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (getWeaponType(hand) != WeaponType.FROSTFLAME_KATANA) {
                continue;
            }
            if (p.isDead()) {
                continue;
            }

            // Compute right-hand katana blade trajectory in world space (visible on Java & Bedrock!)
            Location eye = p.getEyeLocation();
            Vector look = eye.getDirection().normalize();
            Vector right = new Vector(-look.getZ(), 0.0, look.getX());
            if (right.lengthSquared() < 1e-4) {
                right = new Vector(1.0, 0.0, 0.0);
            } else {
                right.normalize();
            }

            // Hand base offset: slightly right & slightly down from eyes, extending forward-up along katana blade
            Location base = eye.clone()
                    .add(right.clone().multiply(0.34))
                    .add(0.0, -0.34, 0.0)
                    .add(look.clone().multiply(0.28));

            double phase = auraTickCounter * 0.55;
            // Spawn dancing blue soul-flame particles along the katana blade length
            for (int i = 0; i < flameCount; i++) {
                double t = ((auraTickCounter * 0.23 + i * 0.5) % 1.0);
                double along = 0.18 + t * 0.78;
                double up = t * 0.56;
                double sway = Math.sin(phase + t * 6.0) * 0.06;
                Location pt = base.clone()
                        .add(look.clone().multiply(along))
                        .add(right.clone().multiply(sway))
                        .add(0.0, up, 0.0);
                p.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, pt, 1, 0.04, 0.05, 0.04, 0.008);
            }

            if (snowCount > 0) {
                double t = (auraTickCounter * 0.31) % 1.0;
                Location spt = base.clone()
                        .add(look.clone().multiply(0.25 + t * 0.72))
                        .add(0.0, 0.12 + t * 0.55, 0.0);
                p.getWorld().spawnParticle(Particle.SNOWFLAKE, spt, snowCount, 0.06, 0.08, 0.06, 0.01);
            }

            if (Math.random() < sparkleChance) {
                double t = 0.45 + Math.random() * 0.55;
                Location ept = base.clone()
                        .add(look.clone().multiply(0.2 + t * 0.75))
                        .add(0.0, 0.1 + t * 0.62, 0.0);
                sendNearbyParticle(ept, Particle.END_ROD, 1, 0.03, 0.04, 0.03, 0.005, viewRadius);
            }
        }
    }

    private void sendNearbyParticle(Location loc, Particle particle, int count,
                                    double ox, double oy, double oz, double extra, double radius) {
        double r2 = radius * radius;
        for (Player viewer : loc.getWorld().getPlayers()) {
            if (viewer.getLocation().distanceSquared(loc) <= r2) {
                viewer.spawnParticle(particle, loc, count, ox, oy, oz, extra);
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onFrostflameHit(EntityDamageByEntityEvent e) {
        if (activeNovaTargetId != null
                && e.getEntity().getUniqueId().equals(activeNovaTargetId)
                && e.getDamager() instanceof Player novaAtk
                && novaAtk.getUniqueId().equals(activeNovaAttackerId)) {
            return;
        }
        if (!(e.getDamager() instanceof Player attacker)) {
            return;
        }
        ItemStack hand = attacker.getInventory().getItemInMainHand();
        if (getWeaponType(hand) != WeaponType.FROSTFLAME_KATANA) {
            return;
        }
        if (!getConfig().getBoolean("weapons.frostflame_katana.enabled", true)) {
            return;
        }
        if (!attacker.hasPermission("celestia.weapons.use")) {
            return;
        }

        // Bonus frostflame damage (respects GriefPrevention/WorldGuard PvP cancellation!)
        double bonus = getConfig().getDouble("combat.hit-bonus-damage", 3.5);
        if (bonus > 0.0) {
            e.setDamage(e.getDamage() + bonus);
        }

        Entity target = e.getEntity();
        if (target instanceof LivingEntity living) {
            int frostTicks = getConfig().getInt("combat.frostbite-ticks", 40);
            int frostAmp = getConfig().getInt("combat.frostbite-amplifier", 1);
            if (frostTicks > 0) {
                living.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, frostTicks, frostAmp, true, true, true));
            }
        }

        if (getConfig().getBoolean("combat.slash-effects", true)) {
            Location hitLoc = target.getLocation().add(0.0, target.getHeight() * 0.55, 0.0);
            double viewRadius = getConfig().getDouble("aura.view-radius", 24.0);

            // Sweeping Frostflame Crescent Slash arc!
            Vector dir = attacker.getLocation().getDirection().setY(0);
            if (dir.lengthSquared() < 1e-4) dir = new Vector(1, 0, 0);
            else dir.normalize();
            Vector side = new Vector(-dir.getZ(), 0.0, dir.getX());

            for (int i = 0; i < 11; i++) {
                double u = (i / 10.0) * 2.0 - 1.0; // -1 .. +1
                double angle = u * 1.15;
                double r = 0.85;
                Location arcPt = hitLoc.clone()
                        .add(side.clone().multiply(Math.sin(angle) * r))
                        .add(dir.clone().multiply(Math.cos(angle) * r * 0.45))
                        .add(0.0, -u * 0.35 + Math.cos(angle) * 0.25, 0.0);
                sendNearbyParticle(arcPt, Particle.SOUL_FIRE_FLAME, 1, 0.02, 0.02, 0.02, 0.01, viewRadius);
                if (i % 2 == 0) {
                    sendNearbyParticle(arcPt, Particle.SNOWFLAKE, 1, 0.04, 0.04, 0.04, 0.01, viewRadius);
                }
            }
            sendNearbyParticle(hitLoc, Particle.ENCHANTED_HIT, 10, 0.25, 0.25, 0.25, 0.15, viewRadius);
            attacker.getWorld().spawnParticle(Particle.SWEEP_ATTACK, hitLoc, 1, 0, 0, 0, 0);

            attacker.getWorld().playSound(hitLoc, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.9f, 1.35f);
            attacker.getWorld().playSound(hitLoc, Sound.BLOCK_GLASS_BREAK, 0.65f, 1.55f);
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onRightClickNova(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Action act = e.getAction();
        if (act != Action.RIGHT_CLICK_AIR && act != Action.RIGHT_CLICK_BLOCK) return;

        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (getWeaponType(hand) != WeaponType.FROSTFLAME_KATANA) return;
        if (!p.hasPermission("celestia.weapons.use")) return;
        if (!getConfig().getBoolean("nova.enabled", true)) return;

        // Avoid vanilla right-click interaction conflict & prevent duplicate fire within 3 ticks
        e.setCancelled(true);
        long nowTick = Bukkit.getCurrentTick();
        Long prevTick = lastInteractTick.get(p.getUniqueId());
        if (prevTick != null && (nowTick - prevTick) < 3L) {
            return;
        }
        lastInteractTick.put(p.getUniqueId(), nowTick);

        long nowMs = System.currentTimeMillis();
        long cdMs = Math.max(1L, getConfig().getLong("nova.cooldown-seconds", 8L)) * 1000L;
        long readyAt = novaCooldownMs.getOrDefault(p.getUniqueId(), 0L);
        if (nowMs < readyAt) {
            long secLeft = Math.max(1L, (readyAt - nowMs + 999L) / 1000L);
            sendMsg(p, getConfig().getString("messages.cooldown", "&cCooldown %sec%d!")
                    .replace("%sec%", String.valueOf(secLeft)));
            return;
        }
        novaCooldownMs.put(p.getUniqueId(), nowMs + cdMs);
        triggerFrostflameNova(p);
    }

    private void triggerFrostflameNova(Player player) {
        double range = getConfig().getDouble("nova.range", 4.8);
        double coneDeg = getConfig().getDouble("nova.cone-degrees", 78.0);
        double dmg = getConfig().getDouble("nova.damage", 4.5);
        int slowTicks = getConfig().getInt("nova.slow-ticks", 50);
        int slowAmp = getConfig().getInt("nova.slow-amplifier", 1);
        double viewRadius = getConfig().getDouble("aura.view-radius", 24.0);

        Location origin = player.getEyeLocation().add(0.0, -0.35, 0.0);
        Vector forward = player.getEyeLocation().getDirection();
        if (forward.lengthSquared() < 1e-4) forward = new Vector(1, 0, 0);
        else forward.normalize();

        // Launch a sweeping cone wave of blue soul-flames & frost crystals forward!
        Vector right = new Vector(-forward.getZ(), 0.0, forward.getX());
        if (right.lengthSquared() < 1e-4) right = new Vector(1, 0, 0);
        else right.normalize();

        double halfConeRad = Math.toRadians(coneDeg * 0.5);
        for (int ring = 1; ring <= 8; ring++) {
            double dist = (ring / 8.0) * range;
            double spread = Math.sin(halfConeRad) * dist * 0.85;
            int pts = 4 + ring * 2;
            for (int k = 0; k <= pts; k++) {
                double u = (k / (double) pts) * 2.0 - 1.0;
                double upWave = Math.cos(u * 1.57) * 0.25 + (ring % 2 == 0 ? 0.12 : -0.06);
                Location pt = origin.clone()
                        .add(forward.clone().multiply(dist))
                        .add(right.clone().multiply(u * spread))
                        .add(0.0, upWave, 0.0);
                sendNearbyParticle(pt, Particle.SOUL_FIRE_FLAME, 1, 0.02, 0.03, 0.02, 0.008, viewRadius);
                if ((ring + k) % 2 == 0) {
                    sendNearbyParticle(pt, Particle.SNOWFLAKE, 1, 0.03, 0.04, 0.03, 0.01, viewRadius);
                }
            }
        }
        sendNearbyParticle(origin.clone().add(forward.clone().multiply(1.6)), Particle.END_ROD, 14, 0.35, 0.25, 0.35, 0.04, viewRadius);

        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 1.0f, 1.35f);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.85f, 1.45f);

        // Damage enemies in the frontal frostflame cone (strictly respects PvP/GriefPrevention!)
        double minDot = Math.cos(Math.toRadians(coneDeg * 0.5));
        for (Entity ent : player.getNearbyEntities(range, 2.5, range)) {
            if (!(ent instanceof LivingEntity target) || target.equals(player) || target.isDead()) {
                continue;
            }
            Vector toEnt = target.getLocation().add(0.0, target.getHeight() * 0.5, 0.0).toVector()
                    .subtract(origin.toVector());
            if (toEnt.lengthSquared() < 1e-4) continue;
            Vector dirEnt = toEnt.clone().normalize();
            if (forward.dot(dirEnt) < minDot) continue;
            if (!player.hasLineOfSight(target)) continue;
            if (!canPlayerDamage(player, target)) continue;

            activeNovaTargetId = target.getUniqueId();
            activeNovaAttackerId = player.getUniqueId();
            activeNovaDamageLanded = false;
            boolean landed;
            try {
                target.damage(dmg, player);
                landed = activeNovaDamageLanded;
            } finally {
                activeNovaTargetId = null;
                activeNovaAttackerId = null;
                activeNovaDamageLanded = false;
            }

            if (landed) {
                if (!target.isDead() && slowTicks > 0) {
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, slowTicks, slowAmp, true, true, true));
                }
                Location tloc = target.getLocation().add(0.0, target.getHeight() * 0.5, 0.0);
                sendNearbyParticle(tloc, Particle.SOUL_FIRE_FLAME, 10, 0.25, 0.3, 0.25, 0.04, viewRadius);
                sendNearbyParticle(tloc, Particle.SNOWFLAKE, 8, 0.3, 0.3, 0.3, 0.03, viewRadius);
            }
        }

        sendMsg(player, getConfig().getString("messages.nova-fired", "&b✦ ꜰʀᴏꜱᴛꜰʟᴀᴍᴇ ɴᴏᴠᴀ!"));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onNovaDamageMonitor(EntityDamageByEntityEvent e) {
        if (activeNovaTargetId == null || activeNovaAttackerId == null) {
            return;
        }
        if (e.getEntity().getUniqueId().equals(activeNovaTargetId)
                && e.getDamager() instanceof Player p
                && p.getUniqueId().equals(activeNovaAttackerId)) {
            activeNovaDamageLanded = true;
        }
    }

    private boolean canPlayerDamage(Player attacker, LivingEntity target) {
        if (target.isInvulnerable()) {
            return false;
        }
        if (target instanceof Player victim) {
            if (victim.equals(attacker)) {
                return false;
            }
            if (!attacker.getWorld().getPVP()) {
                return false;
            }
            GameMode gm = victim.getGameMode();
            if (gm == GameMode.CREATIVE || gm == GameMode.SPECTATOR) {
                return false;
            }
        }
        return true;
    }

    public ItemStack createWeaponItem(WeaponType type) {
        String path = "weapons." + type.id();
        Material mat = Material.matchMaterial(getConfig().getString(path + ".material", "IRON_SWORD"));
        if (mat == null) mat = Material.IRON_SWORD;

        ItemStack stack = new ItemStack(mat, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            String name = getConfig().getString(path + ".display-name", type.defaultDisplayName());
            meta.setDisplayName(color(name));

            List<String> lore = new ArrayList<>();
            for (String line : getConfig().getStringList(path + ".lore")) {
                lore.add(color(line));
            }
            meta.setLore(lore);

            int cmd = getConfig().getInt(path + ".custom-model-data", type.defaultCustomModelData());
            meta.setCustomModelData(cmd);

            double bonusDmg = getConfig().getDouble(path + ".bonus-attack-damage", 5.0);
            double bonusSpd = getConfig().getDouble(path + ".bonus-attack-speed", 0.4);
            meta.addAttributeModifier(
                    Attribute.ATTACK_DAMAGE,
                    new AttributeModifier(dmgAttrKey, bonusDmg, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND)
            );
            meta.addAttributeModifier(
                    Attribute.ATTACK_SPEED,
                    new AttributeModifier(spdAttrKey, bonusSpd, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND)
            );

            if (getConfig().getBoolean(path + ".unbreakable", true)) {
                meta.setUnbreakable(true);
            }
            if (getConfig().getBoolean(path + ".enchant-glint", true)) {
                meta.setEnchantmentGlintOverride(Boolean.TRUE);
            }
            meta.addEnchant(Enchantment.UNBREAKING, 3, true);
            meta.addEnchant(Enchantment.SWEEPING_EDGE, 2, true);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_UNBREAKABLE);

            meta.getPersistentDataContainer().set(weaponKey, PersistentDataType.STRING, type.id());
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private WeaponType getWeaponType(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return null;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return null;
        String raw = meta.getPersistentDataContainer().get(weaponKey, PersistentDataType.STRING);
        return WeaponType.byId(raw);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "give" -> {
                if (!sender.hasPermission("celestia.weapons.admin")) {
                    sendMsg(sender, getConfig().getString("messages.no-perm", "&cNo permission."));
                    return true;
                }
                if (args.length < 2) {
                    if (!(sender instanceof Player p)) {
                        sendMsg(sender, getConfig().getString("messages.usage-give", "&cUsage: /cweapons give <player> <weapon_id> [amount]"));
                        return true;
                    }
                    WeaponType t = WeaponType.FROSTFLAME_KATANA;
                    p.getInventory().addItem(createWeaponItem(t));
                    sendMsg(p, getConfig().getString("messages.given-self", "Received %weapon%!")
                            .replace("%weapon%", displayName(t)));
                    return true;
                }
                if (args.length == 2 && sender instanceof Player p && WeaponType.byId(args[1]) != null) {
                    WeaponType t = WeaponType.byId(args[1]);
                    p.getInventory().addItem(createWeaponItem(t));
                    sendMsg(p, getConfig().getString("messages.given-self", "Received %weapon%!")
                            .replace("%weapon%", displayName(t)));
                    return true;
                }
                if (args.length < 3) {
                    sendMsg(sender, getConfig().getString("messages.usage-give", "&cUsage: /cweapons give <player> <weapon_id> [amount]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sendMsg(sender, "&cᴘʟᴀʏᴇʀ ᴛɪᴅᴀᴋ ᴏɴʟɪɴᴇ: &f" + args[1]);
                    return true;
                }
                WeaponType t = WeaponType.byId(args[2]);
                if (t == null) {
                    sendMsg(sender, getConfig().getString("messages.not-found", "&cNot found: %id%").replace("%id%", args[2]));
                    return true;
                }
                int amount = 1;
                if (args.length >= 4) {
                    try {
                        amount = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
                    } catch (NumberFormatException ignored) {
                    }
                }
                for (int i = 0; i < amount; i++) {
                    target.getInventory().addItem(createWeaponItem(t));
                }
                sendMsg(target, getConfig().getString("messages.received", "Received %weapon%!")
                        .replace("%weapon%", displayName(t)));
                if (!sender.equals(target)) {
                    sendMsg(sender, getConfig().getString("messages.given-other", "Gave %weapon% x%amount% to %player%!")
                            .replace("%player%", target.getName())
                            .replace("%weapon%", displayName(t))
                            .replace("%amount%", String.valueOf(amount)));
                }
            }
            case "list" -> {
                sendMsg(sender, "&8─── &b&lᴄᴇʟᴇꜱᴛɪᴀ ᴡᴇᴀᴘᴏɴꜱ &8───");
                for (WeaponType t : WeaponType.values()) {
                    sendMsg(sender, "&b• " + displayName(t) + " &8(&7" + t.id() + "&8)");
                }
            }
            case "info" -> {
                if (!(sender instanceof Player p)) return true;
                WeaponType held = getWeaponType(p.getInventory().getItemInMainHand());
                if (held == null) {
                    sendMsg(p, getConfig().getString("messages.not-holding", "&cHold Frostflame Katana in main hand."));
                    return true;
                }
                sendMsg(p, "&8─── &b&l" + displayName(held) + " &8───");
                sendMsg(p, "&7ᴀᴜʀᴀ: &fʙʟᴜᴇ ꜱᴏᴜʟ-ꜰʟᴀᴍᴇ + ꜱɴᴏᴡꜰʟᴀᴋᴇ");
                sendMsg(p, "&7ꜱᴇʀᴀɴɢᴀɴ: &f+" + getConfig().getDouble("combat.hit-bonus-damage", 3.5) + " ᴅᴍɢ + ꜰʀᴏꜱᴛʙɪᴛᴇ ꜱʟᴏᴡ");
                sendMsg(p, "&7ᴋʟɪᴋ ᴋᴀɴᴀɴ: &bꜰʀᴏꜱᴛꜰʟᴀᴍᴇ ɴᴏᴠᴀ &8(" + getConfig().getInt("nova.cooldown-seconds", 8) + "s ᴄᴏᴏʟᴅᴏᴡɴ)");
            }
            case "reload" -> {
                if (!sender.hasPermission("celestia.weapons.admin")) {
                    sendMsg(sender, getConfig().getString("messages.no-perm", "&cNo permission."));
                    return true;
                }
                reloadConfig();
                startAuraTask();
                sendMsg(sender, getConfig().getString("messages.reloaded", "&aReloaded!"));
            }
            default -> sendHelp(sender);
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sendMsg(sender, "&8─── &b&lᴄᴇʟᴇꜱᴛɪᴀᴡᴇᴀᴘᴏɴꜱ &8───");
        sendMsg(sender, "&b/cw list &8- &7ᴅᴀꜰᴛᴀʀ ꜱᴇɴᴊᴀᴛᴀ");
        sendMsg(sender, "&b/cw info &8- &7ɪɴꜰᴏ ꜱᴇɴᴊᴀᴛᴀ ᴅɪ ᴛᴀɴɢᴀɴ");
        if (sender.hasPermission("celestia.weapons.admin")) {
            sendMsg(sender, "&b/cw give [player] <id> [amount] &8- &7ʙᴇʀɪ ꜱᴇɴᴊᴀᴛᴀ");
            sendMsg(sender, "&b/cw reload &8- &7ᴍᴜᴀᴛ ᴜʟᴀɴɢ ᴋᴏɴꜰɪɢ");
        }
    }

    private String displayName(WeaponType type) {
        return color(getConfig().getString("weapons." + type.id() + ".display-name", type.defaultDisplayName()));
    }

    private void sendMsg(CommandSender target, String raw) {
        String prefix = getConfig().getString("messages.prefix", "&8[&b&l!&8] &b&lᴡᴇᴀᴘᴏɴꜱ &8→ &7");
        target.sendMessage(color(prefix + raw));
    }

    private static String color(String s) {
        return s == null ? "" : ChatColor.translateAlternateColorCodes('&', s);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> base = sender.hasPermission("celestia.weapons.admin")
                    ? Arrays.asList("give", "list", "info", "reload")
                    : Arrays.asList("list", "info");
            return filterPrefix(base, args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            List<String> opts = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) opts.add(p.getName());
            for (WeaponType t : WeaponType.values()) opts.add(t.id());
            return filterPrefix(opts, args[1]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            List<String> opts = new ArrayList<>();
            for (WeaponType t : WeaponType.values()) opts.add(t.id());
            return filterPrefix(opts, args[2]);
        }
        return Collections.emptyList();
    }

    private static List<String> filterPrefix(List<String> options, String token) {
        String low = token.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String o : options) {
            if (o.toLowerCase(Locale.ROOT).startsWith(low)) out.add(o);
        }
        return out;
    }
}
