package net.celestiaearth.wings;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class WingCommand implements CommandExecutor, TabCompleter {

    private final CelestiaWingsPlugin plugin;

    public WingCommand(CelestiaWingsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) {
            sender.sendMessage("§d✦ §lCelestiaWings §7(24 Animated Wings):");
            for (WingCatalog.WingSpec spec : WingCatalog.all()) {
                sender.sendMessage(" §8- §e" + spec.id() + " §7[" + spec.pack() + "] §f" + spec.displayName());
            }
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("reload")) {
            if (!sender.hasPermission("celestiawings.admin")) {
                sender.sendMessage("§cNo permission.");
                return true;
            }
            plugin.reloadConfig();
            if (sender instanceof Player p) {
                plugin.sendMsg(p, plugin.getConfig().getString("messages.reloaded", "Reloaded."));
            } else {
                sender.sendMessage("CelestiaWings reloaded.");
            }
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Player-only command.");
            return true;
        }

        if (sub.equals("remove") || sub.equals("off") || sub.equals("clear")) {
            if (plugin.remove(player)) {
                plugin.sendMsg(player, plugin.getConfig().getString("messages.removed", "Sayap dilepas."));
            }
            return true;
        }

        if ((sub.equals("equip") || sub.equals("toggle")) && args.length >= 2) {
            WingCatalog.WingSpec spec = WingCatalog.get(args[1]);
            if (spec == null) {
                String msg = plugin.getConfig().getString("messages.not-found", "Not found.")
                        .replace("<wing>", args[1]);
                plugin.sendMsg(player, msg);
                return true;
            }
            if (plugin.getConfig().getBoolean("settings.require-per-wing-permission", false)
                    && !player.hasPermission("celestiawings.admin")
                    && !player.hasPermission("celestiawings.wing." + spec.id())) {
                plugin.sendMsg(player, plugin.getConfig().getString("messages.no-perm", "No permission."));
                return true;
            }
            if (sub.equals("toggle")) {
                plugin.toggle(player, spec);
            } else {
                plugin.equip(player, spec);
                String msg = plugin.getConfig().getString("messages.equipped", "Equipped <wing>!")
                        .replace("<wing>", spec.displayName());
                plugin.sendMsg(player, msg);
            }
            return true;
        }

        // Shorthand: /cwings <wing_id>
        WingCatalog.WingSpec direct = WingCatalog.get(sub);
        if (direct != null) {
            plugin.toggle(player, direct);
            return true;
        }

        sender.sendMessage("§eUsage: /cwings <equip|toggle|remove|list|reload> [wing_id]");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            String pref = args[0].toLowerCase(Locale.ROOT);
            for (String s : List.of("equip", "toggle", "remove", "list", "reload")) {
                if (s.startsWith(pref)) out.add(s);
            }
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("equip") || args[0].equalsIgnoreCase("toggle"))) {
            String pref = args[1].toLowerCase(Locale.ROOT);
            for (WingCatalog.WingSpec spec : WingCatalog.all()) {
                if (spec.id().startsWith(pref)) out.add(spec.id());
            }
        }
        return out;
    }
}
