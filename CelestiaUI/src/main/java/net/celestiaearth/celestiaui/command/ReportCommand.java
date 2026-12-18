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

public final class ReportCommand implements CommandExecutor, TabCompleter {
    private final ConfigManager config;
    private final UIRouter router;
    private final boolean bugMode;

    public ReportCommand(ConfigManager config, UIRouter router, boolean bugMode) {
        this.config = config;
        this.router = router;
        this.bugMode = bugMode;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextUtil.mm(config.message("only_player", "Hanya pemain yang bisa menjalankan perintah ini.")));
            return true;
        }
        if (!router.checkModuleAndCooldown(player, "report")) {
            return true;
        }
        String prefillTarget = (!bugMode && args.length >= 1) ? args[0].trim() : "";
        router.openReportForm(player, bugMode, prefillTarget);
        return true;
    }

    @Override
    public @NotNull List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (bugMode || args.length != 1 || !(sender instanceof Player viewer)) {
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
