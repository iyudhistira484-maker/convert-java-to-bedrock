package net.celestianation.celestiaanarchyui.hook;

import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public final class NoOpBedrockBridge implements BedrockBridge {
    @Override
    public boolean isAvailable() { return false; }

    @Override
    public boolean isBedrockPlayer(Player player) { return false; }

    @Override
    public boolean sendSimpleForm(Player player, String title, String content,
                                  List<FormButtonSpec> buttons, IntConsumer onClick) {
        return false;
    }

    @Override
    public boolean sendModalForm(Player player, String title, String content,
                                 String button1, String button2, Consumer<Boolean> onAnswer) {
        return false;
    }
}
