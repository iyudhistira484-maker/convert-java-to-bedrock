package net.celestianation.celestiahubui.hook;

import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.IntConsumer;

public interface BedrockBridge {
    record FormButtonSpec(String text, String iconPath) {
    }

    boolean isAvailable();

    boolean isBedrockPlayer(Player player);

    boolean sendSimpleForm(
            Player player,
            String title,
            String content,
            List<FormButtonSpec> buttons,
            IntConsumer onClick
    );
}
