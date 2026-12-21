package net.celestianation.celestiaanarchyui.hook;

import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public interface BedrockBridge {
    record FormButtonSpec(String text, String iconPath) {}

    boolean isAvailable();

    boolean isBedrockPlayer(Player player);

    boolean sendSimpleForm(Player player, String title, String content,
                           List<FormButtonSpec> buttons, IntConsumer onClick);

    boolean sendModalForm(Player player, String title, String content,
                          String button1, String button2, Consumer<Boolean> onAnswer);
}
