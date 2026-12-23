package net.celestianation.antifreecam.config;

import net.celestianation.antifreecam.AntiFreecamPlugin;

public final class ConfigManager {

    private final AntiFreecamPlugin plugin;
    private volatile MaskConfig config;

    public ConfigManager(AntiFreecamPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.reloadConfig();
        this.config = MaskConfig.fromFile(plugin.getConfig());
    }

    public MaskConfig get() {
        return config;
    }
}
