package net.celestiaearth.celestiaui.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ConfigManager {
    private final JavaPlugin plugin;
    private FileConfiguration cfg;

    private List<MenuButtonConfig> profileButtons = List.of();
    private List<MenuButtonConfig> welcomeButtons = List.of();
    private List<MenuButtonConfig> quickHubButtons = List.of();
    private List<VoteLinkConfig> voteLinks = List.of();
    private List<WaypointConfig> serverWaypoints = List.of();
    private Map<String, String> worldMapping = Map.of();

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        this.cfg = plugin.getConfig();

        this.profileButtons = readButtons("profile.buttons");
        this.welcomeButtons = readButtons("welcome.buttons");
        this.quickHubButtons = readButtons("quick_hub.buttons");
        this.voteLinks = readVoteLinks("links.vote");
        this.serverWaypoints = readWaypoints("map.server_waypoints");
        this.worldMapping = readStringMap("map.world_mapping");
    }

    private List<MenuButtonConfig> readButtons(String path) {
        List<Map<?, ?>> raw = cfg.getMapList(path);
        List<MenuButtonConfig> out = new ArrayList<>();
        for (Map<?, ?> entry : raw) {
            String id = str(entry.get("id"), "btn");
            String label = str(entry.get("label"), id);
            String tooltip = str(entry.get("tooltip"), "");
            String actionType = str(entry.get("action_type"), "run");
            String command = str(entry.get("command"), "");
            String visibility = str(entry.get("visibility"), "all");
            String icon = str(entry.get("bedrock_icon"), "");
            out.add(new MenuButtonConfig(id, label, tooltip, actionType, command, visibility, icon));
        }
        return Collections.unmodifiableList(out);
    }

    private List<VoteLinkConfig> readVoteLinks(String path) {
        List<Map<?, ?>> raw = cfg.getMapList(path);
        List<VoteLinkConfig> out = new ArrayList<>();
        for (Map<?, ?> entry : raw) {
            String label = str(entry.get("label"), "Vote");
            String tooltip = str(entry.get("tooltip"), "");
            String url = str(entry.get("url"), "");
            if (!url.isBlank()) {
                out.add(new VoteLinkConfig(label, tooltip, url));
            }
        }
        return Collections.unmodifiableList(out);
    }

    private List<WaypointConfig> readWaypoints(String path) {
        List<Map<?, ?>> raw = cfg.getMapList(path);
        List<WaypointConfig> out = new ArrayList<>();
        for (Map<?, ?> entry : raw) {
            String id = str(entry.get("id"), "wp");
            String label = str(entry.get("label"), id);
            String tooltip = str(entry.get("tooltip"), "");
            String world = str(entry.get("world"), "");
            int x = toInt(entry.get("x"), 0);
            int z = toInt(entry.get("z"), 0);
            boolean showDist = toBool(entry.get("show_distance"), false);
            String command = str(entry.get("command"), "");
            String icon = str(entry.get("bedrock_icon"), "textures/items/compass_item");
            out.add(new WaypointConfig(id, label, tooltip, world, x, z, showDist, command, icon));
        }
        return Collections.unmodifiableList(out);
    }

    private Map<String, String> readStringMap(String path) {
        ConfigurationSection sec = cfg.getConfigurationSection(path);
        if (sec == null) {
            return Map.of();
        }
        Map<String, String> out = new HashMap<>();
        for (String key : sec.getKeys(false)) {
            out.put(key, sec.getString(key, key));
        }
        return Collections.unmodifiableMap(out);
    }

    private static String str(Object o, String def) {
        return o == null ? def : String.valueOf(o);
    }

    private static int toInt(Object o, int def) {
        if (o instanceof Number n) {
            return n.intValue();
        }
        if (o != null) {
            try {
                return Integer.parseInt(String.valueOf(o));
            } catch (NumberFormatException ignored) {
            }
        }
        return def;
    }

    private static boolean toBool(Object o, boolean def) {
        if (o instanceof Boolean b) {
            return b;
        }
        if (o != null) {
            return Boolean.parseBoolean(String.valueOf(o));
        }
        return def;
    }

    public FileConfiguration raw() {
        return cfg;
    }

    public String serverName() {
        return cfg.getString("general.server_name", "CelestiaEarth");
    }

    public String coinsCurrency() {
        return cfg.getString("general.coins_currency", "coins");
    }

    public long cooldownMs() {
        return Math.max(500L, cfg.getLong("general.cooldown_ms", 600L));
    }

    public String placeholderFallback() {
        return cfg.getString("general.placeholder_fallback", "-");
    }

    public String chatPrefix() {
        return cfg.getString("general.chat_prefix", "<#6CE5C7><bold>CelestiaEarth</bold></#6CE5C7> <#C9BC9C>◇</#C9BC9C> ");
    }

    public boolean useServerPackLogo() {
        return cfg.getBoolean("general.use_server_pack_logo", false);
    }

    public boolean useUiSpriteIcons() {
        return cfg.getBoolean("general.use_ui_sprite_icons", false);
    }

    public String logoGlyph() {
        return cfg.getString("general.logo_glyph", "\uE700");
    }

    public String bedrockProfileTag() {
        return cfg.getString("general.bedrock_tags.profile", "\u00A7b\u00A7c\u00A7e\u00A7p");
    }

    public String bedrockMenuTag() {
        return cfg.getString("general.bedrock_tags.menu", "\u00A7b\u00A7c\u00A7e\u00A7m");
    }

    public String bedrockMapTag() {
        return cfg.getString("general.bedrock_tags.map", "\u00A7b\u00A7c\u00A7e\u00A7w");
    }

    public String bedrockFormTag() {
        return cfg.getString("general.bedrock_tags.form", "\u00A7b\u00A7c\u00A7e\u00A7f");
    }

    public String bedrockConfirmTag() {
        return cfg.getString("general.bedrock_tags.confirm", "\u00A7b\u00A7c\u00A7e\u00A7k");
    }

    public boolean soundsEnabled() {
        return cfg.getBoolean("sounds.enabled", true);
    }

    public String soundKey(String name, String def) {
        return cfg.getString("sounds." + name + ".key", def);
    }

    public float soundVolume(String name, float def) {
        return (float) cfg.getDouble("sounds." + name + ".volume", def);
    }

    public float soundPitch(String name, float def) {
        return (float) cfg.getDouble("sounds." + name + ".pitch", def);
    }

    public String squaremapUrl() {
        return cfg.getString("links.squaremap", "https://map.celestiaearth.net").replaceAll("/+$", "");
    }

    public String discordUrl() {
        return cfg.getString("links.discord", "https://discord.gg/celestiaearth");
    }

    public String storeUrl() {
        return cfg.getString("links.store", "https://store.celestiaearth.net");
    }

    public boolean isModuleEnabled(String key) {
        return cfg.getBoolean("modules." + key, true);
    }

    public boolean isCommandOverrideEnabled(String commandName) {
        return cfg.getBoolean("command_overrides." + commandName, false);
    }

    public BigDecimal payMinAmount() {
        return BigDecimal.valueOf(Math.max(0.01, cfg.getDouble("security.pay_min_amount", 1.0)));
    }

    public BigDecimal payMaxAmount() {
        return BigDecimal.valueOf(Math.max(1.0, cfg.getDouble("security.pay_max_amount", 10_000_000.0)));
    }

    public int payMaxDecimals() {
        return Math.max(0, Math.min(4, cfg.getInt("security.pay_max_decimals", 2)));
    }

    public int messageMaxLength() {
        return Math.max(10, Math.min(256, cfg.getInt("security.message_max_length", 180)));
    }

    public int waypointMaxNameLength() {
        return Math.max(4, Math.min(32, cfg.getInt("security.waypoint_max_name_length", 20)));
    }

    public String profilePlaceholder(String key, String def) {
        String val = cfg.getString("profile.placeholders." + key, def);
        return val.replace("{coins_currency}", coinsCurrency());
    }

    public List<MenuButtonConfig> profileButtons() {
        return profileButtons;
    }

    public List<MenuButtonConfig> welcomeButtons() {
        return welcomeButtons;
    }

    public List<MenuButtonConfig> quickHubButtons() {
        return quickHubButtons;
    }

    public List<VoteLinkConfig> voteLinks() {
        return voteLinks;
    }

    public List<WaypointConfig> serverWaypoints() {
        return serverWaypoints;
    }

    public Map<String, String> worldMapping() {
        return worldMapping;
    }

    public int maxPersonalWaypoints() {
        return Math.max(0, Math.min(10, cfg.getInt("map.max_personal_waypoints", 3)));
    }

    public long coordsUpdateIntervalTicks() {
        return Math.max(5L, cfg.getLong("coords_bar.update_interval_ticks", 10L));
    }

    public String message(String key, String def) {
        return cfg.getString("messages." + key, def);
    }

    public List<String> stringList(String path) {
        return cfg.getStringList(path);
    }

    public String string(String path, String def) {
        return cfg.getString(path, def);
    }

    public int integer(String path, int def) {
        return cfg.getInt(path, def);
    }

    public boolean bool(String path, boolean def) {
        return cfg.getBoolean(path, def);
    }
}
