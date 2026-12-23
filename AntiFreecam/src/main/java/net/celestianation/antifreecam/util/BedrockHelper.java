package net.celestianation.antifreecam.util;

import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Zero-dependency Bedrock/Floodgate detection.
 *
 * Uses FloodgateApi via reflection when Floodgate is installed, and falls back
 * to Floodgate's standard UUID prefix (00000000-0000-0000-0009-...) so the
 * plugin works cleanly even without Floodgate on the compile classpath.
 */
public final class BedrockHelper {

    private static volatile boolean apiResolved = false;
    private static volatile Object floodgateInstance = null;
    private static volatile Method isFloodgatePlayerMethod = null;

    private BedrockHelper() {
    }

    public static boolean isBedrock(Player player) {
        return player != null && isBedrock(player.getUniqueId());
    }

    public static boolean isBedrock(UUID uuid) {
        if (uuid == null) return false;
        Method method = resolveMethod();
        Object instance = floodgateInstance;
        if (method != null && instance != null) {
            try {
                Object result = method.invoke(instance, uuid);
                if (result instanceof Boolean b) return b;
            } catch (Throwable ignored) {
                // Fall back to UUID prefix check below.
            }
        }
        return isFloodgateUuidPrefix(uuid);
    }

    /** Matches Floodgate's default XUID UUID layout: 00000000-0000-0000-0009-xxxxxxxxxxxx. */
    private static boolean isFloodgateUuidPrefix(UUID uuid) {
        return uuid.getMostSignificantBits() == 0L
                && ((uuid.getLeastSignificantBits() >>> 48) & 0xFFFFL) == 0x0009L;
    }

    private static Method resolveMethod() {
        if (apiResolved) return isFloodgatePlayerMethod;
        synchronized (BedrockHelper.class) {
            if (apiResolved) return isFloodgatePlayerMethod;
            try {
                Class<?> apiClass = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
                Method getInstance = apiClass.getMethod("getInstance");
                Object instance = getInstance.invoke(null);
                if (instance != null) {
                    floodgateInstance = instance;
                    isFloodgatePlayerMethod = apiClass.getMethod("isFloodgatePlayer", UUID.class);
                }
            } catch (Throwable ignored) {
                floodgateInstance = null;
                isFloodgatePlayerMethod = null;
            } finally {
                apiResolved = true;
            }
            return isFloodgatePlayerMethod;
        }
    }
}
