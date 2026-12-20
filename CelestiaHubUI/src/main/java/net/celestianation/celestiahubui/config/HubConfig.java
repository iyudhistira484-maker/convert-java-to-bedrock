package net.celestianation.celestiahubui.config;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public record HubConfig(
        String title,
        String subtitle,
        String playButtonLabel,
        String closeButtonLabel,
        long cooldownMs,
        boolean openOnJoin,
        long openOnJoinDelayTicks,
        boolean welcomeOnJoin,
        boolean welcomeFirstJoinOnly,
        TabConfig.GamesTab gamesTab,
        TabConfig.InfoTab infoTab,
        TabConfig.LinksTab linksTab,
        TabConfig.ParkourTab parkourTab,
        List<GameCard> games,
        BannerMode bannerMode,
        String fontKey,
        int dialogBodyWidth,
        int playButtonWidth,
        boolean legacyChatFallback,
        int legacyMinProtocol,
        boolean packSendOnJoin,
        boolean packRequired,
        String packUrl,
        String packSha1,
        String packPrompt,
        boolean bedrockEnabled,
        String bedrockGamesTitleTag,
        String bedrockSubTitleTag,
        String bedrockWelcomeTitleTag,
        boolean warnIfFloodgateMissing,
        boolean commandOverrideEnabled,
        List<String> commandOverrideNames,
        Messages messages
) {
    private static final Pattern SHA1_PATTERN = Pattern.compile("^[0-9a-fA-F]{40}$");

    public enum BannerMode {
        AUTO,
        ALWAYS,
        NEVER;

        public static BannerMode parse(String raw) {
            if (raw == null || raw.isBlank()) {
                return AUTO;
            }
            return switch (raw.trim().toLowerCase(Locale.ROOT)) {
                case "always" -> ALWAYS;
                case "never", "vanilla", "off" -> NEVER;
                default -> AUTO;
            };
        }
    }

    public record Messages(
            String noPermission,
            String playerOnly,
            String cooldown,
            String reloaded,
            String actionDisabled,
            String actionUnconfigured,
            String linkUnconfigured,
            String linkChat,
            String linkChatBedrock,
            String connectError,
            String unknownGame,
            String bedrockUnavailable
    ) {
    }

    public List<GameCard> enabledGames() {
        List<GameCard> list = new ArrayList<>();
        for (GameCard card : games) {
            if (card.enabled()) {
                list.add(card);
            }
        }
        return list;
    }

    public GameCard findGame(String id) {
        if (id == null) {
            return null;
        }
        for (GameCard card : games) {
            if (card.id().equalsIgnoreCase(id)) {
                return card;
            }
        }
        return null;
    }

    public TabConfig.LinkItem findLink(String id) {
        if (id == null || linksTab == null) {
            return null;
        }
        for (TabConfig.LinkItem item : linksTab.items()) {
            if (item.id().equalsIgnoreCase(id)) {
                return item;
            }
        }
        return null;
    }

    public boolean hasValidPackConfig() {
        return isSafeHttpUrl(packUrl) && SHA1_PATTERN.matcher(packSha1).matches();
    }

    public static boolean isSafeHttpUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(raw.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            return scheme != null
                    && (scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))
                    && host != null
                    && !host.isBlank();
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    public static HubConfig from(FileConfiguration cfg) {
        String title = cfg.getString("ui.title", "Choose your game");
        String subtitle = cfg.getString("ui.subtitle", "Celestia Nation Hub");
        String playLabel = cfg.getString("ui.play-button-label", "Play");
        String closeLabel = cfg.getString("ui.close-button-label", "Close");
        long cooldownMs = Math.max(0L, cfg.getLong("ui.cooldown-ms", 750L));
        boolean openOnJoin = cfg.getBoolean("ui.open-on-join", true);
        long openOnJoinDelayTicks = Math.max(1L, cfg.getLong("ui.open-on-join-delay-ticks", 40L));
        boolean welcomeOnJoin = cfg.getBoolean("ui.welcome-on-join", true);
        boolean welcomeFirstJoinOnly = cfg.getBoolean("ui.welcome-first-join-only", false);

        TabConfig.GamesTab gamesTab = new TabConfig.GamesTab(
                cfg.getBoolean("tabs.games.enabled", true),
                cfg.getString("tabs.games.label", "Games"),
                cfg.getString("tabs.games.bedrock-icon", "textures/items/compass_item")
        );

        List<String> infoLines = cfg.getStringList("tabs.info.lines");
        if (infoLines.isEmpty()) {
            infoLines = List.of("Welcome to Celestia Nation Hub.");
        }
        TabConfig.InfoTab infoTab = new TabConfig.InfoTab(
                cfg.getBoolean("tabs.info.enabled", true),
                cfg.getString("tabs.info.label", "Wardrobe"),
                cfg.getString("tabs.info.title", "Wardrobe"),
                cfg.getString("tabs.info.bedrock-icon", "textures/ui/blue_info_glyph"),
                cfg.getString("tabs.info.command", "").trim(),
                List.copyOf(infoLines)
        );

        List<TabConfig.LinkItem> linkItems = new ArrayList<>();
        List<Map<?, ?>> rawLinks = cfg.getMapList("tabs.links.items");
        for (Map<?, ?> map : rawLinks) {
            String id = asString(map.get("id"), "link");
            String label = asString(map.get("label"), id);
            String desc = asString(map.get("description"), "");
            String url = asString(map.get("url"), "");
            linkItems.add(new TabConfig.LinkItem(id, label, desc, url.trim()));
        }
        TabConfig.LinksTab linksTab = new TabConfig.LinksTab(
                cfg.getBoolean("tabs.links.enabled", true),
                cfg.getString("tabs.links.label", "Links"),
                cfg.getString("tabs.links.title", "Links"),
                cfg.getString("tabs.links.bedrock-icon", "textures/ui/external_link"),
                cfg.getString("tabs.links.command", "").trim(),
                List.copyOf(linkItems)
        );
        TabConfig.ParkourTab parkourTab = new TabConfig.ParkourTab(
                cfg.getBoolean("tabs.parkour.enabled", true),
                cfg.getString("tabs.parkour.label", "Parkour"),
                cfg.getString("tabs.parkour.command", "ajparkour start").trim()
        );

        List<GameCard> games = new ArrayList<>();
        List<Map<?, ?>> rawGames = cfg.getMapList("games");
        int gameIndex = 1;
        for (Map<?, ?> map : rawGames) {
            String id = asString(map.get("id"), "").trim().toLowerCase(Locale.ROOT);
            if (id.isEmpty()) {
                continue;
            }
            boolean enabled = asBoolean(map.get("enabled"), true);
            String name = asString(map.get("name"), id);
            String description = asString(map.get("description"), "");
            String features = asString(map.get("features"), "");
            String detail = asString(map.get("detail"), description);
            String hotkey = asString(map.get("hotkey"), String.valueOf(gameIndex));
            String glyph = asString(map.get("java-banner-glyph"), "");
            String matName = asString(map.get("java-vanilla-material"), "COMPASS").toUpperCase(Locale.ROOT);
            Material mat = Material.matchMaterial(matName);
            if (mat == null || mat.isAir()) {
                mat = Material.COMPASS;
            }
            String bedrockIcon = asString(map.get("bedrock-icon"), "textures/items/compass_item");
            String accentColor = asString(map.get("accent-color"), "#52A8FF");
            String buttonTint = asString(map.get("button-tint"), "#1C324E");
            StatusBadge statusBadge = StatusBadge.parse(asString(map.get("status-badge"), "auto"));

            Object actionObj = map.get("action");
            String actionTypeRaw = "none";
            String targetServer = "";
            String command = "";
            String message = "";
            if (actionObj instanceof Map<?, ?> actionMap) {
                actionTypeRaw = asString(actionMap.get("type"), "none");
                targetServer = asString(actionMap.get("target-server"), "").trim();
                command = asString(actionMap.get("command"), "").trim();
                message = asString(actionMap.get("message"), "").trim();
            } else if (actionObj instanceof ConfigurationSection sec) {
                actionTypeRaw = sec.getString("type", "none");
                targetServer = sec.getString("target-server", "").trim();
                command = sec.getString("command", "").trim();
                message = sec.getString("message", "").trim();
            }

            games.add(new GameCard(
                    id,
                    enabled,
                    name,
                    description,
                    features,
                    detail,
                    hotkey,
                    glyph,
                    mat,
                    bedrockIcon,
                    accentColor,
                    buttonTint,
                    GameCard.ActionType.parse(actionTypeRaw),
                    targetServer,
                    command,
                    message,
                    statusBadge
            ));
            gameIndex++;
        }

        BannerMode bannerMode = BannerMode.parse(cfg.getString("java.banner-mode", "auto"));
        String fontKey = cfg.getString("java.font-key", "celestiahub:ui").trim();
        if (fontKey.isEmpty() || fontKey.equalsIgnoreCase("minecraft:default")) {
            fontKey = "celestiahub:ui";
        }
        int bodyWidth = clamp(cfg.getInt("java.dialog-body-width", 448), 120, 1024);
        int playWidth = clamp(cfg.getInt("java.play-button-width", 144), 60, 1024);
        boolean legacyChatFallback = cfg.getBoolean("java.legacy-chat-fallback", true);
        int legacyMinProtocol = cfg.getInt("java.legacy-min-protocol", 771);

        boolean packSendOnJoin = cfg.getBoolean("resource-pack.send-on-join", false);
        boolean packRequired = cfg.getBoolean("resource-pack.required", false);
        String packUrl = cfg.getString("resource-pack.url", "").trim();
        String packSha1 = cfg.getString("resource-pack.sha1", "").trim().toLowerCase(Locale.ROOT);
        String packPrompt = cfg.getString("resource-pack.prompt", "<#7AA7FF>Celestia Nation Hub</#7AA7FF> <gray>UI resources</gray>");

        boolean bedrockEnabled = cfg.getBoolean("bedrock.enabled", true);
        String gamesTag = cfg.getString("bedrock.games-title-tag", "§c§h§u§b");
        String subTag = cfg.getString("bedrock.sub-title-tag", "§c§h§u§i");
        String welcomeTag = cfg.getString("bedrock.welcome-title-tag", "§c§h§u§w");
        boolean warnMissingFloodgate = cfg.getBoolean("bedrock.warn-if-floodgate-missing", true);

        boolean cmdOverrideEnabled = cfg.getBoolean("command-override.enabled", false);
        List<String> cmdOverrideNames = new ArrayList<>();
        for (String name : cfg.getStringList("command-override.commands")) {
            String normalized = name.trim().toLowerCase(Locale.ROOT);
            if (normalized.startsWith("/")) {
                normalized = normalized.substring(1);
            }
            if (!normalized.isEmpty()) {
                cmdOverrideNames.add(normalized);
            }
        }

        Messages messages = new Messages(
                cfg.getString("messages.no-permission", "<red>You do not have permission to use this command.</red>"),
                cfg.getString("messages.player-only", "<red>This command can only be used in-game.</red>"),
                cfg.getString("messages.cooldown", "<gray>Please wait a moment before clicking again.</gray>"),
                cfg.getString("messages.reloaded", "<green>CelestiaHubUI configuration reloaded.</green>"),
                cfg.getString("messages.action-disabled", "<yellow>This game mode is currently disabled.</yellow>"),
                cfg.getString("messages.action-unconfigured", "<red>Target server/action is not configured yet.</red>"),
                cfg.getString("messages.link-unconfigured", "<yellow>Link URL is not configured yet.</yellow>"),
                cfg.getString("messages.link-chat", "<gray>[Hub]</gray> <aqua>{label}:</aqua> <underlined><click:open_url:'{url}'>{url}</click></underlined>"),
                cfg.getString("messages.link-chat-bedrock", "§7[Hub] §b{label}: §f{url}"),
                cfg.getString("messages.connect-error", "<red>Failed to queue server transfer for '{server}'.</red>"),
                cfg.getString("messages.unknown-game", "<red>Unknown game ID: {id}</red>"),
                cfg.getString("messages.bedrock-unavailable", "<yellow>Bedrock UI bridge (Floodgate) is not installed on this Hub server.</yellow>")
        );

        return new HubConfig(
                title,
                subtitle,
                playLabel,
                closeLabel,
                cooldownMs,
                openOnJoin,
                openOnJoinDelayTicks,
                welcomeOnJoin,
                welcomeFirstJoinOnly,
                gamesTab,
                infoTab,
                linksTab,
                parkourTab,
                Collections.unmodifiableList(games),
                bannerMode,
                fontKey,
                bodyWidth,
                playWidth,
                legacyChatFallback,
                legacyMinProtocol,
                packSendOnJoin,
                packRequired,
                packUrl,
                packSha1,
                packPrompt,
                bedrockEnabled,
                gamesTag,
                subTag,
                welcomeTag,
                warnMissingFloodgate,
                cmdOverrideEnabled,
                Collections.unmodifiableList(cmdOverrideNames),
                messages
        );
    }

    private static String asString(Object value, String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }

    private static boolean asBoolean(Object value, boolean fallback) {
        if (value instanceof Boolean b) {
            return b;
        }
        if (value instanceof String s) {
            return Boolean.parseBoolean(s);
        }
        return fallback;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
