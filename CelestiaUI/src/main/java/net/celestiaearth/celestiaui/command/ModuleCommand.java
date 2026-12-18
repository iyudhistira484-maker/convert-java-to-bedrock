package net.celestiaearth.celestiaui.command;

import net.celestiaearth.celestiaui.config.ConfigManager;
import net.celestiaearth.celestiaui.service.UIRouter;
import net.celestiaearth.celestiaui.util.TextUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;

public final class ModuleCommand implements CommandExecutor {
    private final ConfigManager config;
    private final UIRouter router;
    private final String moduleKey;
    private final Consumer<Player> action;

    public ModuleCommand(ConfigManager config, UIRouter router, String moduleKey, Consumer<Player> action) {
        this.config = config;
        this.router = router;
        this.moduleKey = moduleKey;
        this.action = action;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextUtil.mm(config.message("only_player", "Hanya pemain yang bisa menjalankan perintah ini.")));
            return true;
        }
        if (!router.checkModuleAndCooldown(player, moduleKey)) {
            return true;
        }
        action.accept(player);
        return true;
    }
}
