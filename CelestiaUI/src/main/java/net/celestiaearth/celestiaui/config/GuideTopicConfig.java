package net.celestiaearth.celestiaui.config;

import java.util.List;

public record GuideTopicConfig(
        String id,
        String label,
        String tooltip,
        String title,
        String bedrockIcon,
        List<String> lines,
        String actionLabel,
        String actionType,
        String actionCommand
) {
}
