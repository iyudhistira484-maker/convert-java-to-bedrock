package net.celestianation.celestiahubui.hook;

import org.bukkit.Bukkit;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Reflection-only ViaVersion client protocol lookup so no extra compile dependency is required.
 * Returns -1 when ViaVersion is absent or unavailable.
 */
public final class ViaProtocolChecker {
    private ViaProtocolChecker() {
    }

    public static int getPlayerProtocol(UUID uuid) {
        if (uuid == null || !Bukkit.getPluginManager().isPluginEnabled("ViaVersion")) {
            return -1;
        }
        try {
            Class<?> viaClass = Class.forName("com.viaversion.viaversion.api.Via");
            Object api = viaClass.getMethod("getAPI").invoke(null);
            if (api == null) {
                return -1;
            }
            Method getPlayerVersion = api.getClass().getMethod("getPlayerVersion", UUID.class);
            Object result = getPlayerVersion.invoke(api, uuid);
            if (result instanceof Integer version) {
                return version;
            }
        } catch (ReflectiveOperationException ignored) {
            return -1;
        }
        return -1;
    }
}
