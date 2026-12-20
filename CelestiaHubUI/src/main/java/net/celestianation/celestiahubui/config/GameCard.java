package net.celestianation.celestiahubui.config;

import org.bukkit.Material;

public record GameCard(
        String id,
        boolean enabled,
        String name,
        String description,
        String features,
        String detail,
        String hotkey,
        String javaBannerGlyph,
        Material javaVanillaMaterial,
        String bedrockIcon,
        String accentColor,
        String buttonTint,
        ActionType actionType,
        String targetServer,
        String command,
        String message,
        StatusBadge statusBadge
) {
    public enum ActionType {
        CONNECT,
        PLAYER_COMMAND,
        CONSOLE_COMMAND,
        MESSAGE,
        NONE;

        public static ActionType parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return NONE;
            }
            return switch (raw.trim().toLowerCase()) {
                case "connect", "server", "velocity", "bungee" -> CONNECT;
                case "player-command", "player_command", "player" -> PLAYER_COMMAND;
                case "console-command", "console_command", "console" -> CONSOLE_COMMAND;
                case "message", "msg" -> MESSAGE;
                default -> NONE;
            };
        }
    }
}
