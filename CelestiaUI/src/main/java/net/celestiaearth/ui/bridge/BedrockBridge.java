package net.celestiaearth.ui.bridge;
import java.util.function.Consumer;
import org.bukkit.entity.Player;
import net.celestiaearth.ui.Screen;
public interface BedrockBridge {
    boolean isBedrock(Player player);
    String prefix();
    void show(Player player, Screen screen);
    void input(Player player, String title, String label, Consumer<String> callback);
    void confirm(Player player, String text, Runnable callback);
}
