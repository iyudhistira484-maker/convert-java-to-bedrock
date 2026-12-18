package net.celestiaearth.celestiaui.hook;

import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public final class NoOpBedrockBridge implements BedrockBridge {
    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public boolean isBedrock(Player player) {
        return false;
    }

    @Override
    public void sendSimpleForm(Player player, String title, String content, List<FormButtonSpec> buttons, IntConsumer onClick) {
    }

    @Override
    public void sendInputForm(Player player, String title, String infoLabel, String inputLabel, String placeholder, String defaultValue, Consumer<String> onSubmit) {
    }

    @Override
    public void sendToggleForm(Player player, String title, String infoLabel, List<ToggleSpec> toggles, Consumer<boolean[]> onSubmit) {
    }

    @Override
    public void sendReportForm(Player player, String title, String infoLabel, List<String> categories, int defaultCategoryIndex, String defaultTarget, ReportSubmitConsumer onSubmit) {
    }

    @Override
    public void sendModalForm(Player player, String title, String content, String buttonYes, String buttonNo, Runnable onYes, Runnable onNo) {
    }
}
