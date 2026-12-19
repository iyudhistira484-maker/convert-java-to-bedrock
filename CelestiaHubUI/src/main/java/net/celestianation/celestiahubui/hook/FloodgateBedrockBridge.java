package net.celestianation.celestiahubui.hook;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.util.FormImage;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * Isolated Floodgate / Cumulus integration.
 * Only instantiated after confirming plugin "floodgate" is enabled.
 */
public final class FloodgateBedrockBridge implements BedrockBridge {
    private final Plugin plugin;

    public FloodgateBedrockBridge(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public boolean isBedrockPlayer(Player player) {
        return FloodgateApi.getInstance().isFloodgatePlayer(player.getUniqueId());
    }

    @Override
    public boolean sendSimpleForm(
            Player player,
            String title,
            String content,
            List<FormButtonSpec> buttons,
            IntConsumer onClick
    ) {
        if (!isBedrockPlayer(player)) {
            return false;
        }
        SimpleForm.Builder builder = SimpleForm.builder()
                .title(title == null ? "" : title)
                .content(content == null ? "" : content);

        for (FormButtonSpec btn : buttons) {
            String label = btn.text() == null ? "" : btn.text();
            String icon = btn.iconPath();
            if (icon != null && !icon.isBlank()) {
                builder.button(label, FormImage.Type.PATH, icon.trim());
            } else {
                builder.button(label);
            }
        }

        builder.validResultHandler(response -> {
            int clickedId = response.clickedButtonId();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) {
                    onClick.accept(clickedId);
                }
            });
        });

        return FloodgateApi.getInstance().sendForm(player.getUniqueId(), builder.build());
    }
}
