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
    private List<GuideTopicConfig> guideTopics = List.of();
    private List<MenuButtonConfig> teleportShortcuts = List.of();
    private List<LeaderboardConfig> leaderboards = List.of();
    private List<RankTierConfig> rankTiers = List.of();
    private List<EarthRtpDestination> earthRtpDestinations = List.of();
    private List<String> reportCategories = List.of();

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
        this.guideTopics = readGuideTopics("guide.topics");
        this.teleportShortcuts = readButtons("teleport.shortcuts");
        this.leaderboards = readLeaderboards("top.boards");
        this.rankTiers = readRankTiers("rank.tiers");
        this.earthRtpDestinations = readEarthRtpDestinations("earth_rtp.destinations");
        List<String> cats = cfg.getStringList("report.categories");
        this.reportCategories = cats.isEmpty()
                ? List.of("Pemain / Cheat", "Grief / Pencurian", "Bug / Error", "Chat / Toxic", "Lainnya")
                : Collections.unmodifiableList(new ArrayList<>(cats));
    }

    private List<MenuButtonConfig> readButtons(String path) {
        List<Map<?, ?>> raw = cfg.getMapList(path);
        List<MenuButtonConfig> out = new ArrayList<>();
        for (Map<?, ?> entry : raw) {
            String id = str(entry.get("id"), "btn");
            String label = str(entry.get("label"), id);
            String subtitle = str(entry.get("subtitle"), "");
            String tooltip = str(entry.get("tooltip"), "");
            String actionType = str(entry.get("action_type"), "run");
            String command = str(entry.get("command"), "");
            String visibility = str(entry.get("visibility"), "all");
            String icon = str(entry.get("bedrock_icon"), "");
            out.add(new MenuButtonConfig(id, label, subtitle, tooltip, actionType, command, visibility, icon));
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

    private List<GuideTopicConfig> readGuideTopics(String path) {
        List<Map<?, ?>> raw = cfg.getMapList(path);
        List<GuideTopicConfig> out = new ArrayList<>();
        for (Map<?, ?> entry : raw) {
            String id = str(entry.get("id"), "topic");
            String label = str(entry.get("label"), id);
            String tooltip = str(entry.get("tooltip"), "");
            String title = str(entry.get("title"), label);
            String icon = str(entry.get("bedrock_icon"), "textures/items/book_normal");
            List<String> lines = toStringList(entry.get("lines"));
            String actionLabel = str(entry.get("action_label"), "");
            String actionType = str(entry.get("action_type"), "none");
            String actionCommand = str(entry.get("action_command"), "");
            out.add(new GuideTopicConfig(id, label, tooltip, title, icon, lines, actionLabel, actionType, actionCommand));
        }
        return Collections.unmodifiableList(out);
    }

    private List<LeaderboardConfig> readLeaderboards(String path) {
        List<Map<?, ?>> raw = cfg.getMapList(path);
        List<LeaderboardConfig> out = new ArrayList<>();
        for (Map<?, ?> entry : raw) {
            String id = str(entry.get("id"), "board");
            String label = str(entry.get("label"), id);
            String tooltip = str(entry.get("tooltip"), "");
            String title = str(entry.get("title"), label);
            String icon = str(entry.get("bedrock_icon"), "textures/items/nether_star");
            int entries = Math.max(1, Math.min(15, toInt(entry.get("entries"), 10)));
            String currency = coinsCurrency();
            String namePh = str(entry.get("name_placeholder"), "").replace("{coins_currency}", currency);
            String valPh = str(entry.get("value_placeholder"), "").replace("{coins_currency}", currency);
            String selfRankPh = str(entry.get("self_rank_placeholder"), "").replace("{coins_currency}", currency);
            String selfValPh = str(entry.get("self_value_placeholder"), "").replace("{coins_currency}", currency);
            out.add(new LeaderboardConfig(id, label, tooltip, title, icon, entries, namePh, valPh, selfRankPh, selfValPh));
        }
        return Collections.unmodifiableList(out);
    }

    private List<RankTierConfig> readRankTiers(String path) {
        List<Map<?, ?>> raw = cfg.getMapList(path);
        List<RankTierConfig> out = new ArrayList<>();
        for (Map<?, ?> entry : raw) {
            String id = str(entry.get("id"), "tier");
            String name = str(entry.get("name"), id);
            String badge = str(entry.get("badge"), name);
            String price = str(entry.get("price"), "");
            String icon = str(entry.get("bedrock_icon"), "textures/items/emerald");
            String summary = str(entry.get("summary"), "");
            List<String> perks = toStringList(entry.get("perks"));
            String actionLabel = str(entry.get("action_label"), "");
            String actionType = str(entry.get("action_type"), "none");
            String actionValue = str(entry.get("action_value"), "");
            out.add(new RankTierConfig(id, name, badge, price, icon, summary, perks, actionLabel, actionType, actionValue));
        }
        return Collections.unmodifiableList(out);
    }

    private static List<String> toStringList(Object o) {
        if (!(o instanceof List<?> list)) {
            return List.of();
        }
        List<String> out = new ArrayList<>(list.size());
        for (Object item : list) {
            out.add(item == null ? "" : String.valueOf(item));
        }
        return Collections.unmodifiableList(out);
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
        return cfg.getString("general.chat_prefix", "<#60A5FA><bold>CelestiaEarth</bold></#60A5FA> <#475569>|</#475569> ");
    }

    public boolean useServerPackLogo() {
        return cfg.getBoolean("general.use_server_pack_logo", false);
    }

    public boolean useUiSpriteIcons() {
        return cfg.getBoolean("general.use_ui_sprite_icons", false);
    }

    public boolean javaCanvasUi() {
        return cfg.getBoolean("general.java_canvas_ui", true);
    }

    public boolean javaCustomFont() {
        return cfg.getBoolean("general.java_custom_font", false);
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

    public List<GuideTopicConfig> guideTopics() {
        return guideTopics;
    }

    public List<MenuButtonConfig> teleportShortcuts() {
        return teleportShortcuts;
    }

    public int teleportPlayersPerPage() {
        return Math.max(3, Math.min(18, cfg.getInt("teleport.players_per_page", 12)));
    }

    public List<String> reportCategories() {
        return reportCategories;
    }

    public long reportCooldownSeconds() {
        return Math.max(10L, Math.min(3600L, cfg.getLong("report.cooldown_seconds", 120L)));
    }

    public int reportMinDetailLength() {
        return Math.max(1, Math.min(100, cfg.getInt("report.min_detail_length", 8)));
    }

    public int reportMaxDetailLength() {
        return Math.max(40, Math.min(500, cfg.getInt("report.max_detail_length", 300)));
    }

    public List<LeaderboardConfig> leaderboards() {
        return leaderboards;
    }

    public List<RankTierConfig> rankTiers() {
        return rankTiers;
    }

    public List<EarthRtpDestination> earthRtpDestinations() {
        return earthRtpDestinations;
    }

    private List<EarthRtpDestination> readEarthRtpDestinations(String path) {
        List<Map<?, ?>> raw = cfg.getMapList(path);
        if (raw.isEmpty()) {
            return defaultEarthRtpDestinations();
        }
        List<EarthRtpDestination> out = new ArrayList<>(raw.size());
        for (Map<?, ?> entry : raw) {
            String id = str(entry.get("id"), "dest");
            String label = str(entry.get("label"), id);
            String subtitle = str(entry.get("subtitle"), "Siap · BetterRTP");
            String tooltip = str(entry.get("tooltip"), "");
            String location = str(entry.get("location"), "");
            String perm = str(entry.get("cooldown_permission"), "");
            String dur = str(entry.get("cooldown_duration"), "1m");
            String actionType = str(entry.get("action_type"), "rtp");
            String command = str(entry.get("command"), "");
            String accent = str(entry.get("accent"), "earth");
            String icon = str(entry.get("bedrock_icon"), "textures/items/map_filled");
            out.add(new EarthRtpDestination(id, label, subtitle, tooltip, location, perm, dur, actionType, command, accent, icon));
        }
        return Collections.unmodifiableList(out);
    }

    private static List<EarthRtpDestination> defaultEarthRtpDestinations() {
        return List.of(
                new EarthRtpDestination("northamerica", "Amerika Utara", "Siap · BetterRTP", "Teleport acak ke benua Amerika Utara (Earth World)", "northamerica", "rtp.northamerica", "1m", "rtp", "", "earth", "textures/items/map_filled"),
                new EarthRtpDestination("southamerica", "Amerika Selatan", "Siap · BetterRTP", "Teleport acak ke benua Amerika Selatan (Earth World)", "southamerica", "rtp.southamerica", "1m", "rtp", "", "earth", "textures/items/map_filled"),
                new EarthRtpDestination("europe", "Eropa", "Siap · BetterRTP", "Teleport acak ke benua Eropa (Earth World)", "europe", "rtp.europe", "1m", "rtp", "", "earth", "textures/items/map_filled"),
                new EarthRtpDestination("africa", "Afrika", "Siap · BetterRTP", "Teleport acak ke benua Afrika (Earth World)", "africa", "rtp.africa", "1m", "rtp", "", "earth", "textures/items/map_filled"),
                new EarthRtpDestination("asia", "Asia", "Siap · BetterRTP", "Teleport acak ke benua Asia (Earth World)", "asia", "rtp.asia", "1m", "rtp", "", "amber", "textures/items/compass_item"),
                new EarthRtpDestination("australia", "Australia", "Siap · BetterRTP", "Teleport acak ke benua Australia (Earth World)", "australia", "rtp.australia", "1m", "rtp", "", "earth", "textures/items/map_filled"),
                new EarthRtpDestination("mining", "Mining World", "5.000 x 5.000", "Teleport acak ke dunia Mining untuk menambang", "mining", "rtp.mining", "1m", "rtp", "", "slate", "textures/items/iron_pickaxe"),
                new EarthRtpDestination("nether", "The Nether", "10.000 x 10.000", "Teleport acak ke dimensi Nether", "nether", "rtp.nether", "1m", "rtp", "", "amber", "textures/items/blaze_powder"),
                new EarthRtpDestination("the_end", "The End", "5.000 x 5.000", "Teleport acak ke dimensi The End", "the_end", "rtp.the_end", "1m", "rtp", "", "blue", "textures/items/ender_eye"),
                new EarthRtpDestination("earthrtp_gui", "GUI /earthrtp", "Peta DeluxeMenus asli", "Buka menu GUI /earthrtp bawaan server", "", "", "", "run", "earthrtp", "earth", "textures/items/map_filled"),
                new EarthRtpDestination("rtp_gui", "GUI /rtp", "Semua dunia (/rtp)", "Buka menu GUI /rtp bawaan server", "", "", "", "run", "rtp", "green", "textures/items/ender_pearl")
        );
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

    public boolean hubEnabled() {
        return cfg.getBoolean("hub.enabled", true);
    }

    public String hubServer() {
        return cfg.getString("hub.server", "Hub");
    }

    public String hubLabel() {
        return cfg.getString("hub.label", "Kembali ke Hub");
    }

    public boolean hubCombatGuardEnabled() {
        return cfg.getBoolean("hub.combat_guard.enabled", true);
    }

    public int hubCombatDurationSeconds() {
        return Math.max(1, Math.min(120, cfg.getInt("hub.combat_guard.duration_seconds", 15)));
    }
}
