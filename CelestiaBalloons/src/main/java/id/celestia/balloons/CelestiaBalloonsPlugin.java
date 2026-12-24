package id.celestia.balloons;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.EntityUnleashEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerUnleashEntityEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class CelestiaBalloonsPlugin extends JavaPlugin implements Listener, TabExecutor {
    private final Map<UUID, BalloonInstance> active = new HashMap<>();
    private final Map<UUID, String> savedEquipped = new HashMap<>();
    private final Set<UUID> ownedEntities = new HashSet<>();
    private File dataFile;
    private BukkitTask tickTask;

    // Optional Floodgate API reflection (zero hard dependency!)
    private boolean floodgateChecked = false;
    private Object floodgateApi;
    private Method floodgateIsPlayer;

    void trackEntity(UUID id) {
        ownedEntities.add(id);
    }

    void untrackEntity(UUID id) {
        ownedEntities.remove(id);
    }

    boolean isBedrockPlayer(Player player) {
        if (!floodgateChecked) {
            floodgateChecked = true;
            try {
                Class<?> apiCls = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
                Method getInst = apiCls.getMethod("getInstance");
                floodgateApi = getInst.invoke(null);
                floodgateIsPlayer = apiCls.getMethod("isFloodgatePlayer", UUID.class);
            } catch (Throwable ignored) {
                floodgateApi = null;
                floodgateIsPlayer = null;
            }
        }
        if (floodgateApi != null && floodgateIsPlayer != null) {
            try {
                return Boolean.TRUE.equals(floodgateIsPlayer.invoke(floodgateApi, player.getUniqueId()));
            } catch (Throwable ignored) {
            }
        }
        // Fallback prefix match for Floodgate usernames (e.g. ".PiuPiuuu")
        return player.getName().startsWith(".");
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "equipped.yml");
        loadEquipped();

        Bukkit.getPluginManager().registerEvents(this, this);
        var cmd = getCommand("balloon");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }

        for (Player p : Bukkit.getOnlinePlayers()) {
            restoreFor(p);
        }

        tickTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Map.Entry<UUID, BalloonInstance> entry : new ArrayList<>(active.entrySet())) {
                Player p = Bukkit.getPlayer(entry.getKey());
                if (p == null || !p.isOnline()) {
                    entry.getValue().destroy();
                    active.remove(entry.getKey());
                    continue;
                }
                entry.getValue().tick(p);
            }
        }, 1L, 1L);

        getLogger().info("CelestiaBalloons 1.6.0 enabled (Bedrock zero-lag passenger + Java Lead!) (Java curved vanilla Lead + Bedrock v31 flexing catenary string)!");
    }

    @Override
    public void onDisable() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        for (BalloonInstance inst : active.values()) {
            inst.destroy();
        }
        active.clear();
        ownedEntities.clear();
        saveEquipped();
    }

    private void loadEquipped() {
        savedEquipped.clear();
        if (!dataFile.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(dataFile);
        for (String key : yml.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                String val = yml.getString(key);
                if (val != null && BalloonType.byId(val) != null) {
                    savedEquipped.put(uuid, val);
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private void saveEquipped() {
        if (!getDataFolder().exists()) {
            //noinspection ResultOfMethodCallIgnored
            getDataFolder().mkdirs();
        }
        YamlConfiguration yml = new YamlConfiguration();
        for (Map.Entry<UUID, String> e : savedEquipped.entrySet()) {
            yml.set(e.getKey().toString(), e.getValue());
        }
        try {
            yml.save(dataFile);
        } catch (IOException ex) {
            getLogger().warning("Failed to save equipped.yml: " + ex.getMessage());
        }
    }

    private void restoreFor(Player player) {
        String id = savedEquipped.get(player.getUniqueId());
        if (id == null) return;
        BalloonType type = BalloonType.byId(id);
        if (type == null) return;
        if (!player.hasPermission(type.permission()) && !player.hasPermission("celestia.balloons.*")) {
            return;
        }
        equip(player, type, false);
    }

    private void equip(Player player, BalloonType type, boolean notify) {
        BalloonInstance old = active.remove(player.getUniqueId());
        if (old != null) old.destroy();
        BalloonInstance inst = new BalloonInstance(type, this);
        active.put(player.getUniqueId(), inst);
        savedEquipped.put(player.getUniqueId(), type.id());
        saveEquipped();
        inst.tick(player);
        if (notify) {
            send(player, getConfig().getString("messages.equipped", "Equipped %name%!")
                    .replace("%name%", type.displayName()));
        }
    }

    private void unequip(Player player, boolean notify) {
        BalloonInstance old = active.remove(player.getUniqueId());
        boolean had = old != null || savedEquipped.remove(player.getUniqueId()) != null;
        if (old != null) old.destroy();
        savedEquipped.remove(player.getUniqueId());
        saveEquipped();
        if (notify) {
            send(player, had
                    ? getConfig().getString("messages.removed", "Removed.")
                    : getConfig().getString("messages.no-balloon", "No balloon equipped."));
        }
    }

    private void send(CommandSender target, String raw) {
        String prefix = getConfig().getString("messages.prefix", "&8[&d&l!&8] &d&lʙᴀʟʟᴏᴏɴꜱ &8→ &7");
        target.sendMessage(ChatColor.translateAlternateColorCodes('&', prefix + raw));
    }

    // ---- Protection listeners for Java Chicken leash & Bedrock ArmorStand anchors ----
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerUnleash(PlayerUnleashEntityEvent e) {
        if (ownedEntities.contains(e.getEntity().getUniqueId())) {
            e.setCancelled(true);
            e.setDropLeash(false);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityUnleash(EntityUnleashEvent e) {
        if (ownedEntities.contains(e.getEntity().getUniqueId())) {
            e.setDropLeash(false);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (ownedEntities.contains(e.getEntity().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (ownedEntities.contains(e.getRightClicked().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteractAtEntity(PlayerInteractAtEntityEvent e) {
        if (ownedEntities.contains(e.getRightClicked().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onArmorStandManipulate(PlayerArmorStandManipulateEvent e) {
        if (ownedEntities.contains(e.getRightClicked().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDrop(EntityDropItemEvent e) {
        if (ownedEntities.contains(e.getEntity().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDeath(EntityDeathEvent e) {
        if (ownedEntities.contains(e.getEntity().getUniqueId())) {
            e.getDrops().clear();
            e.setDroppedExp(0);
        }
    }

    // ---- Player lifecycle ----
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        UUID joined = e.getPlayer().getUniqueId();
        for (BalloonInstance inst : active.values()) {
            inst.invalidateViewer(joined);
        }
        Bukkit.getScheduler().runTaskLater(this, () -> restoreFor(e.getPlayer()), 10L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID left = e.getPlayer().getUniqueId();
        BalloonInstance inst = active.remove(left);
        if (inst != null) inst.destroy();
        for (BalloonInstance other : active.values()) {
            other.invalidateViewer(left);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        BalloonInstance inst = active.get(e.getEntity().getUniqueId());
        if (inst != null) inst.destroy();
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        for (BalloonInstance other : active.values()) {
            other.invalidateViewer(id);
        }
        Bukkit.getScheduler().runTaskLater(this, () -> restoreFor(e.getPlayer()), 5L);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        BalloonInstance inst = active.get(id);
        if (inst != null) inst.destroy();
        for (BalloonInstance other : active.values()) {
            other.invalidateViewer(id);
        }
        Bukkit.getScheduler().runTaskLater(this, () -> restoreFor(e.getPlayer()), 5L);
    }

    @EventHandler
    public void onGameMode(PlayerGameModeChangeEvent e) {
        if (e.getNewGameMode() == org.bukkit.GameMode.SPECTATOR) {
            BalloonInstance inst = active.get(e.getPlayer().getUniqueId());
            if (inst != null) inst.destroy();
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) {
            send(sender, "&d&l8 Celestia Balloons:");
            for (BalloonType t : BalloonType.values()) {
                boolean has = sender.hasPermission(t.permission()) || sender.hasPermission("celestia.balloons.*");
                send(sender, (has ? "&a✔ " : "&c✘ ") + t.displayName() + " &8(" + t.id() + ")");
            }
            return true;
        }
        String sub = args[0].toLowerCase();
        if (sub.equals("reload")) {
            if (!sender.hasPermission("celestia.balloons.admin")) {
                send(sender, getConfig().getString("messages.no-perm", "&cNo permission."));
                return true;
            }
            reloadConfig();
            for (Player p : Bukkit.getOnlinePlayers()) restoreFor(p);
            send(sender, getConfig().getString("messages.reloaded", "&aReloaded."));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only.");
            return true;
        }
        if (sub.equals("remove") || sub.equals("off") || sub.equals("clear")) {
            unequip(player, true);
            return true;
        }
        if (sub.equals("equip") || sub.equals("toggle")) {
            if (args.length < 2) {
                send(player, "&cUsage: /" + label + " " + sub + " <id>");
                return true;
            }
            BalloonType type = BalloonType.byId(args[1]);
            if (type == null) {
                send(player, getConfig().getString("messages.not-found", "&cNot found: %id%").replace("%id%", args[1]));
                return true;
            }
            if (!player.hasPermission(type.permission()) && !player.hasPermission("celestia.balloons.*")) {
                send(player, getConfig().getString("messages.no-perm", "&cNo permission."));
                return true;
            }
            if (sub.equals("toggle") && active.containsKey(player.getUniqueId())
                    && active.get(player.getUniqueId()).type() == type) {
                unequip(player, true);
            } else {
                equip(player, type, true);
            }
            return true;
        }
        BalloonType direct = BalloonType.byId(sub);
        if (direct != null) {
            if (!player.hasPermission(direct.permission()) && !player.hasPermission("celestia.balloons.*")) {
                send(player, getConfig().getString("messages.no-perm", "&cNo permission."));
                return true;
            }
            equip(player, direct, true);
            return true;
        }
        send(player, "&cUsage: /" + label + " <equip|toggle|remove|list|reload> [id]");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (args.length == 1) {
            List<String> out = new ArrayList<>(List.of("equip", "toggle", "remove", "list"));
            if (sender.hasPermission("celestia.balloons.admin")) out.add("reload");
            return out.stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("equip") || args[0].equalsIgnoreCase("toggle"))) {
            List<String> ids = new ArrayList<>();
            for (BalloonType t : BalloonType.values()) {
                if (t.id().startsWith(args[1].toLowerCase())) ids.add(t.id());
            }
            return ids;
        }
        return Collections.emptyList();
    }
}
