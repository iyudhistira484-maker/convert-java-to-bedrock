package net.celestiaearth.ui.module;
import java.util.*;
import org.bukkit.entity.Player;
import net.celestiaearth.ui.*;
public final class InformationModule {
    private final CelestiaUI plugin;
    public InformationModule(CelestiaUI plugin) { this.plugin = plugin; }
    public void open(Player p, String module) {
        List<Screen.Button> buttons = new ArrayList<>(); String title; String text;
        switch (module) {
            case "rules" -> { title = "ATURAN SERVER"; text = String.join("\n", plugin.c().getStringList("information.rules")); buttons.add(new Screen.Button("Saya Setuju", "Saya sudah membaca aturan", "agree", "")); }
            case "vote" -> { title = "DUKUNG DENGAN VOTE"; text = plugin.c().getString("information.vote"); int i = 1;
                for (String link : plugin.c().getStringList("links.vote")) buttons.add(Screen.Button.url("Vote " + i++, link)); }
            default -> { title = "PEMBARUAN SERVER"; text = String.join("\n", plugin.c().getStringList("information.changelog"));
                buttons.add(Screen.Button.url("Discord", plugin.c().getString("links.discord"))); buttons.add(Screen.Button.url("Toko", plugin.c().getString("links.store"))); }
        }
        plugin.show(p, new Screen(module, title, text, p, List.copyOf(buttons)));
    }
}
