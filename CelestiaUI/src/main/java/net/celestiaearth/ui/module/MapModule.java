package net.celestiaearth.ui.module;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import net.celestiaearth.ui.*;
public final class MapModule {
    private final CelestiaUI plugin;
    public MapModule(CelestiaUI plugin) { this.plugin = plugin; }
    public void open(Player p) {
        Location l = p.getLocation();
        String world = l.getWorld().getName();
        String biomeKey = l.getBlock().getBiome().getKey().getKey();
        String biome = plugin.c().getString("map.biomes." + biomeKey, "Wilayah lain");
        String text = "Dunia: " + plugin.c().getString("map.world-labels." + world, world) + " · Bioma: " + biome
            + "\nX " + l.getBlockX() + " · Y " + l.getBlockY() + " · Z " + l.getBlockZ() + " · " + Safety.direction(l.getYaw())
            + "\n\nTITIK LOKASI SERVER\n";
        List<Screen.Button> buttons = new ArrayList<>();
        String url = plugin.c().getString("links.map");
        if (plugin.c().getBoolean("map.coordinate-link", false)) {
            String mapWorld = plugin.c().getString("map.world-ids." + world, world);
            url = plugin.c().getString("map.url-template").replace("{base}", url).replace("{world}", URLEncoder.encode(mapWorld, StandardCharsets.UTF_8).replace("+", "%20"))
                .replace("{x}", Integer.toString(l.getBlockX())).replace("{z}", Integer.toString(l.getBlockZ())).replace("{zoom}", Integer.toString(plugin.c().getInt("map.zoom", 3)));
        }
        buttons.add(Screen.Button.url("Buka Peta Web", url));
        ConfigurationSection locations = plugin.c().getConfigurationSection("map.waypoints");
        if (locations != null) for (String id : locations.getKeys(false)) {
            var point = locations.getConfigurationSection(id); if (point == null) continue;
            String label = point.getString("label", "Lokasi"); String distance = "Lokasi dinamis";
            if (point.contains("x") && point.contains("z") && point.contains("y")) {
                distance = world.equals(point.getString("world"))
                    ? Math.round(l.distance(new Location(l.getWorld(), point.getDouble("x"), point.getDouble("y"), point.getDouble("z")))) + " blok" : "Dunia berbeda";
            }
            text += label + " · " + distance + "\n";
            buttons.add(Screen.Button.run(label, point.getString("command", "spawn")));
        }
        // Suggest only: never broadcast PvP coordinates without the player's explicit send.
        buttons.add(new Screen.Button("Bagikan Koordinat", "Siapkan pesan; periksa penerima sebelum mengirim", "suggest", "msg NAMA Dunia " + world.replaceAll("[^A-Za-z0-9_-]", "_") + " X " + l.getBlockX() + " Y " + l.getBlockY() + " Z " + l.getBlockZ()));
        plugin.show(p, new Screen("map", "PETA DUNIA & TITIK LOKASI", text + "\nJaga privasi markasmu saat membagikan lokasi.", p, List.copyOf(buttons)));
    }
}
