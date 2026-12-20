package net.celestianation.celestiahubui.config;

import net.kyori.adventure.text.format.TextColor;

import java.util.List;
import java.util.Locale;

/**
 * Dynamic realm status badge controlled directly from config.yml or
 * {@code /celestiahub setstatus <realm> <status>} without rebuilding resource packs.
 */
public enum StatusBadge {
    AUTO("auto", "", "", "", null, false),
    LIVE("live", "ONLINE", "LIVE", "§z§l§i§v", TextColor.color(0x5CEE90), true),
    SOON("soon", "COMING SOON", "SOON", "§z§s§a§m", TextColor.color(0xFABE56), false),
    SOON_VIOLET("soon_violet", "COMING SOON", "SOON", "§z§s§v§i", TextColor.color(0xC4A8FF), false),
    MAINTENANCE("maintenance", "MAINTENANCE", "MAINT", "§z§m§n§t", TextColor.color(0xFFA64D), false),
    OFFLINE("offline", "OFFLINE", "OFF", "§z§o§f§f", TextColor.color(0xF26870), false),
    BETA("beta", "BETA", "BETA", "§z§b§e§t", TextColor.color(0x6CD4FF), true),
    NEW("new", "NEW", "NEW", "§z§n§e§w", TextColor.color(0x9BFF72), true),
    HIDDEN("hidden", "", "", "", TextColor.color(0xB0BACC), false);

    public static final List<StatusBadge> RENDERED = List.of(
            LIVE, SOON, SOON_VIOLET, MAINTENANCE, OFFLINE, BETA, NEW
    );

    public static final List<String> CONFIG_VALUES = List.of(
            "auto", "live", "soon", "soon_violet", "maintenance", "offline", "beta", "new", "hidden"
    );

    private final String configKey;
    private final String heroLabel;
    private final String cardLabel;
    private final String bedrockTag;
    private final TextColor color;
    private final boolean playableOverride;

    StatusBadge(String configKey, String heroLabel, String cardLabel, String bedrockTag,
                TextColor color, boolean playableOverride) {
        this.configKey = configKey;
        this.heroLabel = heroLabel;
        this.cardLabel = cardLabel;
        this.bedrockTag = bedrockTag;
        this.color = color;
        this.playableOverride = playableOverride;
    }

    public String configKey() {
        return configKey;
    }

    public String heroLabel() {
        return heroLabel;
    }

    public String cardLabel() {
        return cardLabel;
    }

    /** Collision-free tag read by Bedrock server_form.json #visible view bindings. */
    public String bedrockTag() {
        return bedrockTag;
    }

    public TextColor color() {
        return color != null ? color : TextColor.color(0xB0BACC);
    }

    /** Resolve AUTO into a concrete visual badge using live Velocity config state. */
    public StatusBadge resolveEffective(boolean isLiveRealm, String realmId) {
        if (this != AUTO) {
            return this;
        }
        if (isLiveRealm) {
            return LIVE;
        }
        return "skyblock".equalsIgnoreCase(realmId) ? SOON_VIOLET : SOON;
    }

    /** Whether the Hero CTA button should render the gold PLAY pill (vs muted violet COMING SOON). */
    public boolean showPlayCta(boolean isLiveRealm) {
        return switch (this) {
            case AUTO, HIDDEN -> isLiveRealm;
            default -> playableOverride;
        };
    }

    /** Whether Bedrock bottom-right live player count pill is allowed to show. */
    public boolean allowLiveCount() {
        return this == LIVE || this == BETA || this == NEW;
    }

    /** Glyph index (0..6) inside celestiahub:canvas U+E8A0..E8A6 / U+E8B0..E8B6, or -1 if hidden. */
    public int spriteIndex() {
        return RENDERED.indexOf(this);
    }

    public String bedrockSpriteKey() {
        return switch (this) {
            case LIVE -> "live";
            case SOON -> "soon_amber";
            case SOON_VIOLET -> "soon_violet";
            case MAINTENANCE -> "maintenance";
            case OFFLINE -> "offline";
            case BETA -> "beta";
            case NEW -> "new";
            default -> "";
        };
    }

    public String bedrockColorCode() {
        return switch (this) {
            case LIVE -> "§a";
            case SOON -> "§6";
            case SOON_VIOLET -> "§d";
            case MAINTENANCE -> "§6";
            case OFFLINE -> "§c";
            case BETA -> "§b";
            case NEW -> "§a";
            default -> "§7";
        };
    }

    public static StatusBadge parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return AUTO;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_')) {
            case "auto" -> AUTO;
            case "live", "online", "open" -> LIVE;
            case "soon", "soon_amber", "coming_soon", "comingsoon" -> SOON;
            case "soon_violet", "secret", "purple_soon" -> SOON_VIOLET;
            case "maintenance", "maint", "mt" -> MAINTENANCE;
            case "offline", "off", "closed" -> OFFLINE;
            case "beta", "test" -> BETA;
            case "new" -> NEW;
            case "hidden", "none", "hide" -> HIDDEN;
            default -> AUTO;
        };
    }

    public static StatusBadge parseStrict(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String norm = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return switch (norm) {
            case "auto" -> AUTO;
            case "live", "online", "open" -> LIVE;
            case "soon", "soon_amber", "coming_soon", "comingsoon" -> SOON;
            case "soon_violet", "secret", "purple_soon" -> SOON_VIOLET;
            case "maintenance", "maint", "mt" -> MAINTENANCE;
            case "offline", "off", "closed" -> OFFLINE;
            case "beta", "test" -> BETA;
            case "new" -> NEW;
            case "hidden", "none", "hide" -> HIDDEN;
            default -> null;
        };
    }
}
