package net.celestiaearth.celestiaui.config;

public record LeaderboardConfig(
        String id,
        String label,
        String tooltip,
        String title,
        String bedrockIcon,
        int entries,
        String namePlaceholder,
        String valuePlaceholder,
        String selfRankPlaceholder,
        String selfValuePlaceholder
) {
}
