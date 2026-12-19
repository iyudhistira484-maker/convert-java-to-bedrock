package net.celestianation.celestiahubui.config;

import java.util.List;

public final class TabConfig {
    private TabConfig() {
    }

    public record GamesTab(boolean enabled, String label, String bedrockIcon) {
    }

    public record InfoTab(boolean enabled, String label, String title, String bedrockIcon, String command, List<String> lines) {
    }

    public record LinkItem(String id, String label, String description, String url) {
    }

    public record LinksTab(boolean enabled, String label, String title, String bedrockIcon, String command, List<LinkItem> items) {
    }

    public record ParkourTab(boolean enabled, String label, String command) {
    }
}
