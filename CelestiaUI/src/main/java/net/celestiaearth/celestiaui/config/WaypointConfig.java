package net.celestiaearth.celestiaui.config;

public record WaypointConfig(
        String id,
        String label,
        String tooltip,
        String world,
        int x,
        int z,
        boolean showDistance,
        String command,
        String bedrockIcon
) {
}
