package net.celestiaearth.celestiaui.hook;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.ModalForm;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.util.FormImage;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Isolated Floodgate/Cumulus bridge. Only instantiated when Floodgate is enabled.
 */
public final class FloodgateBedrockBridge implements BedrockBridge {
    private final Plugin plugin;

    public FloodgateBedrockBridge(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean isAvailable() {
        return FloodgateApi.getInstance() != null;
    }

    @Override
    public boolean isBedrock(Player player) {
        FloodgateApi api = FloodgateApi.getInstance();
        return api != null && api.isFloodgatePlayer(player.getUniqueId());
    }

    @Override
    public void sendSimpleForm(
            Player player,
            String title,
            String content,
            List<FormButtonSpec> buttons,
            IntConsumer onClick
    ) {
        FloodgateApi api = FloodgateApi.getInstance();
        if (api == null) {
            return;
        }
        SimpleForm.Builder builder = SimpleForm.builder()
                .title(title)
                .content(content);

        for (FormButtonSpec btn : buttons) {
            if (btn.texturePath() != null && !btn.texturePath().isBlank()) {
                builder.button(btn.label(), FormImage.Type.PATH, btn.texturePath());
            } else {
                builder.button(btn.label());
            }
        }

        builder.validResultHandler(response -> {
            int clicked = response.clickedButtonId();
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    onClick.accept(clicked);
                }
            }, 2L);
        });

        api.sendForm(player.getUniqueId(), builder.build());
    }

    @Override
    public void sendInputForm(
            Player player,
            String title,
            String infoLabel,
            String inputLabel,
            String placeholder,
            String defaultValue,
            Consumer<String> onSubmit
    ) {
        FloodgateApi api = FloodgateApi.getInstance();
        if (api == null) {
            return;
        }
        CustomForm.Builder builder = CustomForm.builder().title(title);
        final int inputIndex;
        if (infoLabel != null && !infoLabel.isBlank()) {
            builder.label(infoLabel);
            inputIndex = 1;
        } else {
            inputIndex = 0;
        }
        builder.input(inputLabel, placeholder, defaultValue == null ? "" : defaultValue);
        builder.validResultHandler(response -> {
            String value = response.asInput(inputIndex);
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) {
                    onSubmit.accept(value == null ? "" : value);
                }
            });
        });

        api.sendForm(player.getUniqueId(), builder.build());
    }

    @Override
    public void sendToggleForm(
            Player player,
            String title,
            String infoLabel,
            List<ToggleSpec> toggles,
            Consumer<boolean[]> onSubmit
    ) {
        FloodgateApi api = FloodgateApi.getInstance();
        if (api == null) {
            return;
        }
        CustomForm.Builder builder = CustomForm.builder().title(title);
        final int offset;
        if (infoLabel != null && !infoLabel.isBlank()) {
            builder.label(infoLabel);
            offset = 1;
        } else {
            offset = 0;
        }
        for (ToggleSpec spec : toggles) {
            builder.toggle(spec.label(), spec.defaultValue());
        }
        final int count = toggles.size();
        builder.validResultHandler(response -> {
            boolean[] values = new boolean[count];
            for (int i = 0; i < count; i++) {
                values[i] = response.asToggle(offset + i);
            }
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) {
                    onSubmit.accept(values);
                }
            });
        });

        api.sendForm(player.getUniqueId(), builder.build());
    }

    @Override
    public void sendModalForm(
            Player player,
            String title,
            String content,
            String buttonYes,
            String buttonNo,
            Runnable onYes,
            Runnable onNo
    ) {
        FloodgateApi api = FloodgateApi.getInstance();
        if (api == null) {
            return;
        }
        ModalForm form = ModalForm.builder()
                .title(title)
                .content(content)
                .button1(buttonYes)
                .button2(buttonNo)
                .validResultHandler(response -> {
                    boolean yes = response.clickedButtonId() == 0;
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (!player.isOnline()) {
                            return;
                        }
                        if (yes && onYes != null) {
                            onYes.run();
                        } else if (!yes && onNo != null) {
                            onNo.run();
                        }
                    });
                })
                .build();

        api.sendForm(player.getUniqueId(), form);
    }
}
