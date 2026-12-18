package net.celestiaearth.celestiaui.data;

import net.celestiaearth.celestiaui.config.PersonalWaypoint;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Atomic per-player persistence backed by Bukkit PersistentDataContainer.
 */
public final class PlayerDataStore {
    public record PlayerSettings(boolean coords, boolean sound, boolean allowInspect, boolean allowTpaShortcut) {
    }

    private final NamespacedKey keyWelcomed;
    private final NamespacedKey keyRulesAgreed;
    private final NamespacedKey keyCoordsEnabled;
    private final NamespacedKey keyWaypoints;
    private final NamespacedKey keySoundMuted;
    private final NamespacedKey keyInspectDenied;
    private final NamespacedKey keyTpaDenied;

    public PlayerDataStore(Plugin plugin) {
        this.keyWelcomed = new NamespacedKey(plugin, "welcomed");
        this.keyRulesAgreed = new NamespacedKey(plugin, "rules_agreed_at");
        this.keyCoordsEnabled = new NamespacedKey(plugin, "coords_enabled");
        this.keyWaypoints = new NamespacedKey(plugin, "personal_waypoints");
        this.keySoundMuted = new NamespacedKey(plugin, "sound_muted");
        this.keyInspectDenied = new NamespacedKey(plugin, "inspect_denied");
        this.keyTpaDenied = new NamespacedKey(plugin, "tpa_shortcut_denied");
    }

    public boolean hasBeenWelcomed(Player player) {
        Byte val = player.getPersistentDataContainer().get(keyWelcomed, PersistentDataType.BYTE);
        return val != null && val == (byte) 1;
    }

    public void markWelcomed(Player player) {
        player.getPersistentDataContainer().set(keyWelcomed, PersistentDataType.BYTE, (byte) 1);
    }

    public boolean hasAgreedRules(Player player) {
        return player.getPersistentDataContainer().has(keyRulesAgreed, PersistentDataType.LONG);
    }

    public void markAgreedRules(Player player) {
        player.getPersistentDataContainer().set(keyRulesAgreed, PersistentDataType.LONG, Instant.now().getEpochSecond());
    }

    public boolean isCoordsEnabled(Player player) {
        Byte val = player.getPersistentDataContainer().get(keyCoordsEnabled, PersistentDataType.BYTE);
        return val != null && val == (byte) 1;
    }

    public void setCoordsEnabled(Player player, boolean enabled) {
        setFlag(player, keyCoordsEnabled, enabled);
    }

    public boolean isSoundEnabled(Player player) {
        return !hasFlag(player, keySoundMuted);
    }

    public void setSoundEnabled(Player player, boolean enabled) {
        setFlag(player, keySoundMuted, !enabled);
    }

    public boolean isInspectAllowed(Player player) {
        return !hasFlag(player, keyInspectDenied);
    }

    public void setInspectAllowed(Player player, boolean allowed) {
        setFlag(player, keyInspectDenied, !allowed);
    }

    public boolean isTpaShortcutAllowed(Player player) {
        return !hasFlag(player, keyTpaDenied);
    }

    public void setTpaShortcutAllowed(Player player, boolean allowed) {
        setFlag(player, keyTpaDenied, !allowed);
    }

    public PlayerSettings getSettings(Player player) {
        return new PlayerSettings(
                isCoordsEnabled(player),
                isSoundEnabled(player),
                isInspectAllowed(player),
                isTpaShortcutAllowed(player)
        );
    }

    private static boolean hasFlag(Player player, NamespacedKey key) {
        Byte val = player.getPersistentDataContainer().get(key, PersistentDataType.BYTE);
        return val != null && val == (byte) 1;
    }

    private static void setFlag(Player player, NamespacedKey key, boolean present) {
        PersistentDataContainer pdc = player.getPersistentDataContainer();
        if (present) {
            pdc.set(key, PersistentDataType.BYTE, (byte) 1);
        } else {
            pdc.remove(key);
        }
    }

    public List<PersonalWaypoint> getWaypoints(Player player) {
        String raw = player.getPersistentDataContainer().get(keyWaypoints, PersistentDataType.STRING);
        List<PersonalWaypoint> out = new ArrayList<>();
        if (raw == null || raw.isBlank()) {
            return out;
        }
        String[] entries = raw.split(";");
        for (String entry : entries) {
            if (entry.isBlank()) {
                continue;
            }
            String[] parts = entry.split("\\|", 5);
            if (parts.length != 5) {
                continue;
            }
            try {
                String name = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
                String world = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
                int x = Integer.parseInt(parts[2]);
                int y = Integer.parseInt(parts[3]);
                int z = Integer.parseInt(parts[4]);
                out.add(new PersonalWaypoint(name, world, x, y, z));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return out;
    }

    public void saveWaypoints(Player player, List<PersonalWaypoint> waypoints) {
        PersistentDataContainer pdc = player.getPersistentDataContainer();
        if (waypoints == null || waypoints.isEmpty()) {
            pdc.remove(keyWaypoints);
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (PersonalWaypoint wp : waypoints) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(Base64.getUrlEncoder().withoutPadding().encodeToString(wp.name().getBytes(StandardCharsets.UTF_8)))
                    .append('|')
                    .append(Base64.getUrlEncoder().withoutPadding().encodeToString(wp.world().getBytes(StandardCharsets.UTF_8)))
                    .append('|')
                    .append(wp.x())
                    .append('|')
                    .append(wp.y())
                    .append('|')
                    .append(wp.z());
        }
        pdc.set(keyWaypoints, PersistentDataType.STRING, sb.toString());
    }
}
