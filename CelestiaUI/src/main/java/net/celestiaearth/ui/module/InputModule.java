package net.celestiaearth.ui.module;
import java.util.function.Consumer;
import org.bukkit.*;
import org.bukkit.entity.Player;
import net.celestiaearth.ui.*;
public final class InputModule {
    private final CelestiaUI plugin;
    public InputModule(CelestiaUI plugin) { this.plugin = plugin; }
    private boolean valid(Player p, OfflinePlayer target) {
        Player online = target == null ? null : Bukkit.getPlayer(target.getUniqueId());
        return plugin.enabled("input") && online != null && p.canSee(online) && !p.getUniqueId().equals(target.getUniqueId()) && Safety.name(online.getName(), plugin.prefix());
    }
    public void open(Player p, OfflinePlayer target, String type) {
        if (!valid(p, target)) { p.sendMessage("Target harus pemain lain yang sedang daring; modul input harus aktif."); return; }
        String name = target.getName();
        if (type.equals("confirm_tpa")) {
            Runnable send = () -> { if (valid(p, target) && plugin.allow(p)) plugin.dispatch(p, "tpa " + name); };
            if (plugin.bedrock(p)) plugin.bedrockBridge().confirm(p, "Kirim permintaan teleport ke " + name + "?", send);
            else plugin.dialogs.confirm(p, "Kirim permintaan teleport ke " + name + "?", send);
            return;
        }
        boolean pay = type.equals("dialog_pay");
        int limit = Math.max(1, Math.min(200, plugin.c().getInt("input.message-limit", 200)));
        Consumer<String> submit = raw -> {
            if (!valid(p, target) || !plugin.allow(p)) return;
            try {
                String value = pay ? Safety.amount(raw, plugin.c().getString("input.max-pay", "1000000")) : Safety.message(raw, limit);
                plugin.dispatch(p, (pay ? "pay " : "msg ") + name + " " + value);
            } catch (IllegalArgumentException e) { p.sendMessage(e.getMessage()); }
        };
        String title = pay ? "KIRIM SALDO" : "KIRIM PESAN";
        String label = (pay ? "Nominal untuk " : "Pesan untuk ") + name;
        if (plugin.bedrock(p)) plugin.bedrockBridge().input(p, title, label, submit);
        else plugin.dialogs.input(p, title, label, pay ? 24 : limit, submit);
    }
}
