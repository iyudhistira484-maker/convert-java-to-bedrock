package net.celestiaearth.celestiaui.command;

import net.celestiaearth.celestiaui.config.ConfigManager;
import net.celestiaearth.celestiaui.service.UIRouter;
import net.celestiaearth.celestiaui.util.InputValidator;
import net.celestiaearth.celestiaui.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ProfileCommand implements CommandExecutor, TabCompleter {
    private final ConfigManager config;
    private final UIRouter router;

    public ProfileCommand(ConfigManager config, UIRouter router) {
        this.config = config;
        this.router = router;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextUtil.mm(config.message("only_player", "Hanya pemain yang bisa menjalankan perintah ini.")));
            return true;
        }
        if (!router.checkModuleAndCooldown(player, "profile")) {
            return true;
        }
        if (args.length == 0) {
            router.openProfile(player, player);
            return true;
        }
        if (!player.hasPermission("celestiaui.profile.others")) {
            router.sendPrefixed(player, config.message("no_permission", "<#F28B82>Tidak ada izin.</#F28B82>"));
            return true;
        }
        String rawTarget = args[0].trim();
        if (!InputValidator.isValidPlayerLookup(rawTarget)) {
            router.sendPrefixed(player, config.message("invalid_player_name", "<#F28B82>Nama pemain tidak valid.</#F28B82>"));
            return true;
        }

        OfflinePlayer target = Bukkit.getPlayerExact(rawTarget);
        if (target == null) {
            target = Bukkit.getOfflinePlayerIfCached(rawTarget);
        }
        if (target == null || (!target.isOnline() && !target.hasPlayedBefore())) {
            router.sendPrefixed(player, config.message("player_not_found",
                            "<#F28B82>Pemain <bold>{target}</bold> tidak ditemukan.</#F28B82>")
                    .replace("{target}", rawTarget));
            return true;
        }
        router.openProfile(player, target);
        return true;
    }

    @Override
    public @NotNull List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length != 1 || !sender.hasPermission("celestiaui.profile.others")) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                out.add(p.getName());
            }
        }
        return out;
    }
}
