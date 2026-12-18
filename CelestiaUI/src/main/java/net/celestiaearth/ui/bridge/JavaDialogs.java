package net.celestiaearth.ui.bridge;

import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.TextColor;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.*;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.celestiaearth.ui.*;

@SuppressWarnings("UnstableApiUsage")
public final class JavaDialogs {
    private final CelestiaUI plugin;
    public JavaDialogs(CelestiaUI plugin) { this.plugin = plugin; }
    private Component text(String s) { return Component.text(s, TextColor.color(0xEFE6D2)); }
    private ClickCallback.Options once() { return ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(2)).build(); }
    private ActionButton close(String label) { return ActionButton.builder(text(label)).build(); }
    private DialogAction callback(Player owner, Runnable task) {
        return DialogAction.customClick((r, a) -> {
            if (a instanceof Player p && p.getUniqueId().equals(owner.getUniqueId()))
                plugin.later(() -> { if (p.isOnline()) task.run(); });
        }, once());
    }
    public void show(Player p, Screen s) {
        List<DialogBody> body = new ArrayList<>();
        if (s.module().equals("profile") && s.target() != null) {
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            // Only copy an already available profile: no blocking skin/network lookup.
            if (s.target().getPlayer() != null) {
                SkullMeta meta = (SkullMeta) head.getItemMeta();
                meta.setPlayerProfile(s.target().getPlayer().getPlayerProfile()); head.setItemMeta(meta);
            }
            body.add(DialogBody.item(head, DialogBody.plainMessage(text(s.target().getName() == null ? "Pemain" : s.target().getName())), false, false, 32, 32));
        }
        Component contents = Component.empty();
        for (String line : s.text().split("\\n", -1)) {
            boolean heading = Set.of("IDENTITAS", "EKONOMI & WILAYAH", "PROGRES & PERTARUNGAN", "TITIK LOKASI SERVER").contains(line);
            contents = contents.append(Component.text(line + "\n", TextColor.color(heading ? 0x7AA7FF : 0xEFE6D2)));
        }
        body.add(DialogBody.plainMessage(contents, 360));
        List<ActionButton> buttons = new ArrayList<>();
        for (var b : s.buttons()) {
            DialogAction action;
            try {
                action = switch (b.type()) {
                    case "open_url" -> DialogAction.staticAction(ClickEvent.openUrl(Safety.url(b.value())));
                    case "suggest" -> DialogAction.staticAction(ClickEvent.suggestCommand("/" + Safety.command(b.value())));
                    default -> callback(p, () -> { if (plugin.enabled(s.module())) plugin.act(p, s, b); });
                };
            } catch (IllegalArgumentException e) { continue; }
            buttons.add(ActionButton.builder(text(b.label())).tooltip(text(b.tooltip())).action(action).width(170).build());
        }
        p.showDialog(Dialog.create(b -> b.empty().base(DialogBase.builder(text(s.title())).body(body).canCloseWithEscape(true).build())
            .type(DialogType.multiAction(buttons, close("Tutup"), 2))));
    }
    public void input(Player p, String title, String label, int maxLength, Consumer<String> task) {
        var action = DialogAction.customClick((response, audience) -> {
            if (audience instanceof Player viewer && viewer.getUniqueId().equals(p.getUniqueId())) {
                String value = response.getText("value");
                plugin.later(() -> { if (p.isOnline()) task.accept(value); });
            }
        }, once());
        p.showDialog(Dialog.create(b -> b.empty().base(DialogBase.builder(text(title))
            .inputs(List.of(DialogInput.text("value", text(label)).maxLength(maxLength).build())).build())
            .type(DialogType.confirmation(ActionButton.builder(text("Kirim")).action(action).build(), close("Batal")))));
    }
    public void confirm(Player p, String message, Runnable task) {
        p.showDialog(Dialog.create(b -> b.empty().base(DialogBase.builder(text("KONFIRMASI"))
            .body(List.of(DialogBody.plainMessage(text(message)))).build())
            .type(DialogType.confirmation(ActionButton.builder(text("Ya, Kirim")).action(callback(p, task)).build(), close("Batal")))));
    }
}
