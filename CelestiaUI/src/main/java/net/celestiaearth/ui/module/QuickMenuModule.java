package net.celestiaearth.ui.module;
import org.bukkit.entity.Player;
import net.celestiaearth.ui.*;
public final class QuickMenuModule {
    private final CelestiaUI plugin;
    public QuickMenuModule(CelestiaUI plugin) { this.plugin = plugin; }
    public void open(Player p) { plugin.show(p, new Screen("menu", "MENU CEPAT", "Perjalananmu, satu pilihan lebih dekat.", p, plugin.buttons("menu.buttons", p, p))); }
}
