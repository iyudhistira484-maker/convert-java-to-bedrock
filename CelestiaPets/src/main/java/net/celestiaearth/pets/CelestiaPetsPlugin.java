package net.celestiaearth.pets;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class CelestiaPetsPlugin extends JavaPlugin implements Listener {

    private final Map<UUID, ActivePet> activePets = new HashMap<>();
    private final Map<UUID, String> savedPets = new HashMap<>();
    private File saveFile;
    private BukkitTask animTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        saveFile = new File(getDataFolder(), "active.yml");
        loadSavedPets();

        PetCommand cmd = new PetCommand(this);
        if (getCommand("cpets") != null) {
            getCommand("cpets").setExecutor(cmd);
            getCommand("cpets").setTabCompleter(cmd);
        }

        Bukkit.getPluginManager().registerEvents(this, this);

        int interval = Math.max(1, getConfig().getInt("settings.animation-interval-ticks", 2));
        animTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (var it = activePets.entrySet().iterator(); it.hasNext(); ) {
                var entry = it.next();
                Player owner = Bukkit.getPlayer(entry.getKey());
                if (owner == null || !owner.isOnline()) {
                    entry.getValue().destroy();
                    it.remove();
                    continue;
                }
                entry.getValue().tick(owner, interval);
            }
        }, interval, interval);

        // Respawn saved pets for online players (e.g. after /reload)
        for (Player p : Bukkit.getOnlinePlayers()) {
            respawnSavedIfAny(p);
        }

        getLogger().info("CelestiaPets v" + getPluginMeta().getVersion() + " enabled (" + PetCatalog.all().size() + " animated 3D pets ready).");
    }

    @Override
    public void onDisable() {
        if (animTask != null) {
            animTask.cancel();
            animTask = null;
        }
        for (ActivePet pet : activePets.values()) {
            pet.destroy();
        }
        activePets.clear();
        savePetsFile();
    }

    public boolean hasPetPermission(Player player, PetCatalog.PetSpec spec) {
        if (player.isOp() || player.hasPermission("celestiapets.admin") || player.hasPermission("celestiapets.pets.*")) {
            return true;
        }
        if (player.hasPermission("celestiapets.pets." + spec.id())) {
            return true;
        }
        if (getConfig().getBoolean("settings.accept-ultracosmetics-permissions", true)) {
            return player.hasPermission("ultracosmetics.pets." + spec.id())
                    || player.hasPermission("ultracosmetics.pets.*");
        }
        return false;
    }

    public ActivePet getActivePet(UUID uuid) {
        return activePets.get(uuid);
    }

    public void spawnPet(Player owner, PetCatalog.PetSpec spec) {
        despawnPet(owner, false);
        ActivePet pet = new ActivePet(this, owner, spec);
        activePets.put(owner.getUniqueId(), pet);
        savedPets.put(owner.getUniqueId(), spec.id());
        savePetsFile();
    }

    public boolean despawnPet(Player owner, boolean clearSaved) {
        ActivePet old = activePets.remove(owner.getUniqueId());
        if (old != null) old.destroy();
        if (clearSaved) {
            savedPets.remove(owner.getUniqueId());
            savePetsFile();
        }
        return old != null;
    }

    private void respawnSavedIfAny(Player player) {
        if (!getConfig().getBoolean("settings.persist-active-pets", true)) return;
        String id = savedPets.get(player.getUniqueId());
        if (id == null) return;
        PetCatalog.PetSpec spec = PetCatalog.get(id);
        if (spec != null && hasPetPermission(player, spec)) {
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (player.isOnline()) spawnPet(player, spec);
            }, 25L);
        }
    }

    private void loadSavedPets() {
        savedPets.clear();
        if (!saveFile.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(saveFile);
        for (String key : yml.getKeys(false)) {
            try {
                UUID u = UUID.fromString(key);
                String petId = yml.getString(key);
                if (petId != null) savedPets.put(u, petId);
            } catch (IllegalArgumentException ignored) {}
        }
    }

    private void savePetsFile() {
        if (!getConfig().getBoolean("settings.persist-active-pets", true)) return;
        getDataFolder().mkdirs();
        YamlConfiguration yml = new YamlConfiguration();
        for (var e : savedPets.entrySet()) {
            yml.set(e.getKey().toString(), e.getValue());
        }
        try {
            yml.save(saveFile);
        } catch (IOException ex) {
            getLogger().warning("Failed saving active.yml: " + ex.getMessage());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player joiner = event.getPlayer();
        // Ensure joiner sees proper renderer (Java vs Bedrock) for existing pets
        for (ActivePet pet : activePets.values()) {
            pet.applyVisibility(joiner);
        }
        respawnSavedIfAny(joiner);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        despawnPet(event.getPlayer(), false);
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player p = event.getPlayer();
        ActivePet cur = activePets.get(p.getUniqueId());
        if (cur != null) {
            PetCatalog.PetSpec spec = cur.spec();
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (p.isOnline()) spawnPet(p, spec);
            }, 10L);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        ActivePet cur = activePets.get(p.getUniqueId());
        if (cur != null) {
            PetCatalog.PetSpec spec = cur.spec();
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (p.isOnline()) spawnPet(p, spec);
            }, 10L);
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractAtEntityEvent event) {
        ActivePet own = activePets.get(event.getPlayer().getUniqueId());
        if (own != null && own.ownsEntity(event.getRightClicked())) {
            event.setCancelled(true);
            own.triggerHappyBurst(event.getPlayer());
        }
    }
}
