package net.celestianation.antifreecam.config;

import net.celestianation.antifreecam.CelestiaAntiFreecamPlugin;

public final class ConfigManager {

    private final CelestiaAntiFreecamPlugin plugin;
    private volatile MaskConfig config;

    public ConfigManager(CelestiaAntiFreecamPlugin plugin) {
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
