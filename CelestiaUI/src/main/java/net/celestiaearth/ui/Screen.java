package net.celestiaearth.ui;

import java.util.List;
import org.bukkit.OfflinePlayer;

public record Screen(String module, String title, String text, OfflinePlayer target, List<Button> buttons) {
    public record Button(String label, String tooltip, String type, String value) {
        public static Button run(String label, String command) { return new Button(label, "Buka " + label, "run", command); }
        public static Button module(String label, String module) { return new Button(label, "Buka " + label, "open_module", module); }
        public static Button url(String label, String url) { return new Button(label, "Kunjungi tautan", "open_url", url); }
    }
}
