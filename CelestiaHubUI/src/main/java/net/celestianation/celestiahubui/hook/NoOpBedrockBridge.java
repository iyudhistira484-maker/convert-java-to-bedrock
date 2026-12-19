package net.celestianation.celestiahubui.hook;

import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.IntConsumer;

public final class NoOpBedrockBridge implements BedrockBridge {
    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public boolean isBedrockPlayer(Player player) {
        return false;
    }

    @Override
    public boolean sendSimpleForm(
            Player player,
            String title,
            String content,
            List<FormButtonSpec> buttons,
            IntConsumer onClick
    ) {
        return false;
    }
}
