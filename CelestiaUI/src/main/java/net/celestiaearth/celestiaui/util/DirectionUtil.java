package net.celestiaearth.celestiaui.util;

import net.celestiaearth.celestiaui.config.ConfigManager;
import org.bukkit.Location;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class DirectionUtil {
    // Minecraft yaw: 0 = South, 90 = West, 180/-180 = North, 270/-90 = East
    private static final String[] SHORT_ID = {"S", "BD", "B", "BL", "U", "TL", "T", "TG"};
    private static final String[] FULL_ID = {
            "Selatan", "Barat Daya", "Barat", "Barat Laut",
            "Utara", "Timur Laut", "Timur", "Tenggara"
    };

    private DirectionUtil() {
    }

    public static String shortFacing(float yaw) {
        return SHORT_ID[sector(yaw)];
    }

    public static String fullFacing(float yaw) {
        return FULL_ID[sector(yaw)];
    }

    private static int sector(float yaw) {
        float normalized = ((yaw % 360.0f) + 360.0f) % 360.0f;
        return Math.round(normalized / 45.0f) & 7;
    }

    public static String formatBiome(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return "-";
        }
        String key = loc.getBlock().getBiome().key().value();
        String[] parts = key.split("_");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append(Character.toUpperCase(part.charAt(0)))
                    .append(part.substring(1).toLowerCase(Locale.ROOT));
        }
        return sb.length() == 0 ? key : sb.toString();
    }

    public static String formatWorld(String worldName) {
        if (worldName == null || worldName.isBlank()) {
            return "-";
        }
        return switch (worldName.toLowerCase(Locale.ROOT)) {
            case "world", "playworld" -> "Bumi (Earth)";
            case "world_nether", "playworld_nether" -> "Nether";
            case "world_the_end", "playworld_the_end" -> "The End";
            case "mining" -> "Mining";
            case "spawn" -> "Spawn";
            default -> worldName;
        };
    }

    public static int horizontalDistance(Location from, int targetX, int targetZ) {
        double dx = from.getBlockX() - targetX;
        double dz = from.getBlockZ() - targetZ;
        return (int) Math.round(Math.hypot(dx, dz));
    }

    public static String buildSquaremapUrl(ConfigManager config, Location loc) {
        String base = config.squaremapUrl();
        if (!config.bool("map.include_player_coords_in_url", true) || loc == null || loc.getWorld() == null) {
            return base;
        }
        String bukkitWorld = loc.getWorld().getName();
        String mappedWorld = config.worldMapping().getOrDefault(bukkitWorld, bukkitWorld);
        int zoom = Math.max(0, Math.min(8, config.integer("map.default_zoom", 3)));
        String template = config.string("map.url_template", "{base_url}/?world={world}&zoom={zoom}&x={x}&z={z}");
        return template
                .replace("{base_url}", base)
                .replace("{world}", URLEncoder.encode(mappedWorld, StandardCharsets.UTF_8))
                .replace("{zoom}", String.valueOf(zoom))
                .replace("{x}", String.valueOf(loc.getBlockX()))
                .replace("{z}", String.valueOf(loc.getBlockZ()));
    }
}
