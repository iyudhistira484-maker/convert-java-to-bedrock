package net.celestiaearth.celestiaui.hook;

import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public interface BedrockBridge {
    record FormButtonSpec(String label, String texturePath) {
    }

    record ToggleSpec(String label, boolean defaultValue) {
    }

    @FunctionalInterface
    interface ReportSubmitConsumer {
        void accept(int categoryIndex, String target, String detail);
    }

    boolean isAvailable();

    boolean isBedrock(Player player);

    void sendSimpleForm(
            Player player,
            String title,
            String content,
            List<FormButtonSpec> buttons,
            IntConsumer onClick
    );

    void sendInputForm(
            Player player,
            String title,
            String infoLabel,
            String inputLabel,
            String placeholder,
            String defaultValue,
            Consumer<String> onSubmit
    );

    void sendToggleForm(
            Player player,
            String title,
            String infoLabel,
            List<ToggleSpec> toggles,
            Consumer<boolean[]> onSubmit
    );

    void sendReportForm(
            Player player,
            String title,
            String infoLabel,
            List<String> categories,
            int defaultCategoryIndex,
            String defaultTarget,
            ReportSubmitConsumer onSubmit
    );

    void sendModalForm(
            Player player,
            String title,
            String content,
            String buttonYes,
            String buttonNo,
            Runnable onYes,
            Runnable onNo
    );
}
