package net.celestiaearth.celestiaui.command;

import net.celestiaearth.celestiaui.config.ConfigManager;
import net.celestiaearth.celestiaui.service.UIRouter;
import net.celestiaearth.celestiaui.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class TeleportCommand implements CommandExecutor, TabCompleter {
    private final ConfigManager config;
    private final UIRouter router;

    public TeleportCommand(ConfigManager config, UIRouter router) {
        this.config = config;
        this.router = router;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextUtil.mm(config.message("only_player", "Hanya pemain yang bisa menjalankan perintah ini.")));
            return true;
        }
        if (!router.checkModuleAndCooldown(player, "teleport")) {
            return true;
        }
        if (args.length >= 1) {
            router.openTpaDirect(player, args[0].trim());
            return true;
        }
        router.openTeleportHub(player);
        return true;
    }

    @Override
    public @NotNull List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length != 1 || !(sender instanceof Player viewer)) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getUniqueId().equals(viewer.getUniqueId())
                    || p.hasMetadata("NPC")
                    || !viewer.canSee(p)) {
                continue;
            }
            if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                out.add(p.getName());
            }
        }
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }
}
