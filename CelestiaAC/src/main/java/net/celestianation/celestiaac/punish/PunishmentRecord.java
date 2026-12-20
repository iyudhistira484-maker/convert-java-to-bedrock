package net.celestianation.celestiaac.punish;

public record PunishmentRecord(
        long timestampMs,
        String uuid,
        String playerName,
        boolean bedrock,
        String action,
        String duration,
        String reason,
        String staff
) {}
