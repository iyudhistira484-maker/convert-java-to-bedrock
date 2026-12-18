package net.celestiaearth.ui.bridge;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.bukkit.entity.Player;
import org.geysermc.floodgate.api.FloodgateApi;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.util.FormImage;
import net.celestiaearth.ui.*;

public final class FloodgateBridge implements BedrockBridge {
    private final CelestiaUI plugin;
    public FloodgateBridge(CelestiaUI plugin) { this.plugin = plugin; }
    public boolean isBedrock(Player p) { return FloodgateApi.getInstance().isFloodgatePlayer(p.getUniqueId()); }
    public String prefix() { return FloodgateApi.getInstance().getPlayerPrefix(); }
    public void show(Player p, Screen s) {
        var form = SimpleForm.builder().title((s.module().equals("profile") ? "§b§c§e§p" : "§b§c§e§m") + "§r" + s.title()).content(s.text());
        for (var button : s.buttons()) form.button(button.label(), FormImage.Type.PATH, "textures/items/book_normal");
        form.button("Tutup");
        AtomicBoolean once = new AtomicBoolean();
        form.validResultHandler(response -> {
            if (!once.compareAndSet(false, true)) return;
            int index = response.clickedButtonId();
            plugin.later(() -> {
                if (p.isOnline() && plugin.enabled(s.module()) && index >= 0 && index < s.buttons().size())
                    plugin.act(p, s, s.buttons().get(index));
            });
        });
        if (!FloodgateApi.getInstance().sendForm(p.getUniqueId(), form.build())) p.sendMessage("Form belum dapat dibuka. Coba lagi.");
    }
    public void input(Player p, String title, String label, Consumer<String> callback) {
        AtomicBoolean once = new AtomicBoolean();
        var form = CustomForm.builder().title(title).input(label, "Ketik di sini").validResultHandler(r -> {
            if (once.compareAndSet(false, true)) {
                String text = r.asInput(0);
                plugin.later(() -> { if (p.isOnline()) callback.accept(text); });
            }
        });
        FloodgateApi.getInstance().sendForm(p.getUniqueId(), form.build());
    }
    public void confirm(Player p, String text, Runnable callback) {
        AtomicBoolean once = new AtomicBoolean();
        var form = SimpleForm.builder().title("KONFIRMASI").content(text).button("Ya, Kirim").button("Batal")
            .validResultHandler(r -> {
                if (once.compareAndSet(false, true) && r.clickedButtonId() == 0)
                    plugin.later(() -> { if (p.isOnline()) callback.run(); });
            });
        FloodgateApi.getInstance().sendForm(p.getUniqueId(), form.build());
    }
}
