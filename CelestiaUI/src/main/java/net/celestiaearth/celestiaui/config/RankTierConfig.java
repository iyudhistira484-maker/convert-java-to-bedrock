package net.celestiaearth.celestiaui.config;

import java.util.List;

public record RankTierConfig(
        String id,
        String name,
        String badge,
        String price,
        String bedrockIcon,
        String summary,
        List<String> perks,
        String actionLabel,
        String actionType,
        String actionValue
) {
}
