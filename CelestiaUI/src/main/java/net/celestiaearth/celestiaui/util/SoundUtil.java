package net.celestiaearth.celestiaui.util;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.entity.Player;

/**
 * Safe wrapper around Adventure Sound API using vanilla namespaced keys
 * (translated automatically to Bedrock by Geyser).
 */
public final class SoundUtil {
    private SoundUtil() {
    }

    public static void play(Player player, String keyStr, float volume, float pitch) {
        if (player == null || !player.isOnline() || keyStr == null || keyStr.isBlank() || volume <= 0f) {
            return;
        }
        String normalized = keyStr.trim();
        if (!Key.parseable(normalized)) {
            return;
        }
        try {
            float clampedVol = Math.max(0.0f, Math.min(2.0f, volume));
            float clampedPitch = Math.max(0.5f, Math.min(2.0f, pitch));
            player.playSound(Sound.sound(Key.key(normalized), Sound.Source.MASTER, clampedVol, clampedPitch));
        } catch (IllegalArgumentException ignored) {
        }
    }
}
