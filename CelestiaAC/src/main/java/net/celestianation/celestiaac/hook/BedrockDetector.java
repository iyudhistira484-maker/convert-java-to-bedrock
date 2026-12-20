package net.celestianation.celestiaac.hook;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.floodgate.api.player.FloodgatePlayer;

import java.util.List;
import java.util.UUID;
import java.util.function.IntConsumer;

/**
 * Safe soft-dependency bridge to Floodgate/Geyser for Bedrock detection and staff SimpleForm UI.
 */
public final class BedrockDetector {
    private final boolean floodgatePresent;
    private final String prefixFallback;

    public BedrockDetector(String prefixFallback) {
        this.floodgatePresent = Bukkit.getPluginManager().isPluginEnabled("floodgate");
        this.prefixFallback = prefixFallback == null ? "." : prefixFallback;
    }

    public boolean isAvailable() {
        return floodgatePresent;
    }

    public boolean isBedrock(Player player) {
        if (player == null) {
            return false;
        }
        return isBedrock(player.getUniqueId(), player.getName());
    }

    public boolean isBedrock(UUID uuid, String name) {
        if (floodgatePresent && uuid != null) {
            try {
                if (FloodgateApi.getInstance().isFloodgatePlayer(uuid)) {
                    return true;
                }
            } catch (Throwable ignored) {
                // Fall back to prefix heuristic below.
            }
        }
        return !prefixFallback.isEmpty() && name != null && name.startsWith(prefixFallback);
    }

    public String deviceLabel(Player player) {
        if (!isBedrock(player)) {
            return "Java";
        }
        if (floodgatePresent) {
            try {
                FloodgatePlayer fp = FloodgateApi.getInstance().getPlayer(player.getUniqueId());
                if (fp != null && fp.getDeviceOs() != null) {
                    return "Bedrock (" + fp.getDeviceOs().name() + ")";
                }
            } catch (Throwable ignored) {
            }
        }
        return "Bedrock";
    }

    public boolean sendSimpleForm(Player player, String title, String content, List<String> buttons, IntConsumer onSelect) {
        if (!floodgatePresent || !isBedrock(player)) {
            return false;
        }
        try {
            SimpleForm.Builder builder = SimpleForm.builder()
                    .title(title)
                    .content(content);
            for (String b : buttons) {
                builder.button(b);
            }
            builder.validResultHandler(resp -> onSelect.accept(resp.clickedButtonId()));
            FloodgateApi.getInstance().sendForm(player.getUniqueId(), builder.build());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }
}
