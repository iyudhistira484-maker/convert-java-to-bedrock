package net.celestiaearth.celestiaui.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.util.regex.Pattern;

public final class TextUtil {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY_AMP = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();
    private static final LegacyComponentSerializer LEGACY_SEC = LegacyComponentSerializer.builder()
            .character('\u00A7')
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Pattern MINI_TAGS = Pattern.compile("</?[^>]+>");
    private static final Pattern LEGACY_CODES = Pattern.compile("(?i)[\u00A7&]([0-9a-fk-orx]|#[0-9a-f]{6})");

    private TextUtil() {
    }

    public static String escapeTags(String raw) {
        return raw == null ? "" : MM.escapeTags(raw);
    }

    /**
     * Parses a trusted config MiniMessage string using the native Minecraft font.
     */
    public static Component mm(String input, TagResolver... resolvers) {
        if (input == null || input.isEmpty()) {
            return Component.empty();
        }
        return MM.deserialize(input, resolvers).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /**
     * Safely parses untrusted/external placeholder text (supports § and & legacy/hex colors,
     * never executes MiniMessage click/hover tags).
     */
    public static Component fromExternal(String raw) {
        if (raw == null || raw.isEmpty()) {
            return Component.empty();
        }
        if (raw.indexOf('\u00A7') >= 0) {
            return LEGACY_SEC.deserialize(raw).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
        }
        if (raw.indexOf('&') >= 0) {
            return LEGACY_AMP.deserialize(raw).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
        }
        return Component.text(raw).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /**
     * Converts a MiniMessage or legacy string to plain text (strips tags and §/& color codes).
     */
    public static String plain(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String noTags = MINI_TAGS.matcher(raw).replaceAll("");
        return LEGACY_CODES.matcher(noTags).replaceAll("").trim();
    }

    public static String plain(Component comp) {
        if (comp == null) {
            return "";
        }
        return PLAIN.serialize(comp);
    }

    /**
     * Converts a Component to Bedrock-friendly legacy § formatting (maps hex to nearest standard § code
     * because Bedrock SimpleForm ignores §x§r§r§g§g§b§b sequences).
     */
    public static String toBedrockLegacy(Component comp) {
        if (comp == null) {
            return "";
        }
        return LegacyComponentSerializer.legacySection().serialize(comp);
    }

    public static String mmToBedrock(String miniMessage) {
        if (miniMessage == null || miniMessage.isEmpty()) {
            return "";
        }
        return toBedrockLegacy(mm(miniMessage));
    }

    /**
     * Formats an external PAPI value for Bedrock SimpleForm (converts & to §, strips Java §x hex noise).
     */
    public static String externalToBedrock(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        return toBedrockLegacy(fromExternal(raw));
    }
}
