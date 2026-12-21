package net.celestianation.celestiaanarchyui.hook;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.geysermc.cumulus.form.ModalForm;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.util.FormImage;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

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
    public boolean sendSimpleForm(Player player, String title, String content,
                                  List<FormButtonSpec> buttons, IntConsumer onClick) {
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
            int clicked = response.clickedButtonId();
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) {
                    onClick.accept(clicked);
                }
            });
        });

        return FloodgateApi.getInstance().sendForm(player.getUniqueId(), builder.build());
    }

    @Override
    public boolean sendModalForm(Player player, String title, String content,
                                 String button1, String button2, Consumer<Boolean> onAnswer) {
        if (!isBedrockPlayer(player)) {
            return false;
        }
        ModalForm form = ModalForm.builder()
                .title(title == null ? "" : title)
                .content(content == null ? "" : content)
                .button1(button1 == null ? "OK" : button1)
                .button2(button2 == null ? "Batal" : button2)
                .validResultHandler(response -> {
                    boolean accepted = response.clickedButtonId() == 0;
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (player.isOnline()) {
                            onAnswer.accept(accepted);
                        }
                    });
                })
                .build();
        return FloodgateApi.getInstance().sendForm(player.getUniqueId(), form);
    }
}
