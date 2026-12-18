package net.celestiaearth.celestiaui.config;

/**
 * Configurable destination or shortcut card inside the native Earth RTP module (/cearthrtp).
 */
public record EarthRtpDestination(
        String id,
        String label,
        String subtitle,
        String tooltip,
        String location,
        String cooldownPerm,
        String cooldownDuration,
        String actionType,
        String command,
        String accent,
        String bedrockIcon
) {
    public boolean isRtpAction() {
        return actionType == null || actionType.isBlank() || actionType.equalsIgnoreCase("rtp");
    }
}
