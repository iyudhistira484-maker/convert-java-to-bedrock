package net.celestiaearth.celestiaui.config;

public record MenuButtonConfig(
        String id,
        String label,
        String subtitle,
        String tooltip,
        String actionType,
        String command,
        String visibility,
        String bedrockIcon
) {
    public String displaySubtitle() {
        return (subtitle != null && !subtitle.isBlank()) ? subtitle : tooltip;
    }

    public boolean isVisibleFor(boolean self) {
        if (visibility == null || visibility.isBlank() || visibility.equalsIgnoreCase("all")) {
            return true;
        }
        return self ? visibility.equalsIgnoreCase("self") : visibility.equalsIgnoreCase("other");
    }
}
