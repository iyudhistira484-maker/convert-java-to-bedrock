package net.celestiaearth.pets;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class PetCommand implements CommandExecutor, TabCompleter {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final CelestiaPetsPlugin plugin;

    public PetCommand(CelestiaPetsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player p) {
                sendList(p);
            } else {
                sender.sendMessage("Usage: /cpets reload");
            }
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("reload")) {
            if (!sender.hasPermission("celestiapets.admin")) {
                sender.sendMessage(MM.deserialize("<red>Tidak ada izin."));
                return true;
            }
            plugin.reloadConfig();
            sender.sendMessage(MM.deserialize("<#7BE8FF>✦ CelestiaPets <#8DF5B2>berhasil di-reload!"));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Perintah ini hanya untuk player.");
            return true;
        }

        switch (sub) {
            case "off", "remove", "clear", "despawn" -> {
                if (plugin.despawnPet(player, true)) {
                    player.sendMessage(MM.deserialize("<#FFE07A>✦ <#E0E4EE>Pet kamu disimpan kembali."));
                } else {
                    player.sendMessage(MM.deserialize("<#FF8FA6>Kamu sedang tidak memanggil pet."));
                }
            }
            case "pet", "play", "spin", "happy" -> {
                ActivePet active = plugin.getActivePet(player.getUniqueId());
                if (active == null) {
                    player.sendMessage(MM.deserialize("<#FF8FA6>Panggil pet dulu dengan /cosmetics atau /cpets toggle <pet>!"));
                } else {
                    active.triggerHappyBurst(player);
                    player.sendMessage(MM.deserialize("<#FF9EC4>♥ <#FFFFFF>" + active.spec().displayName() + " senang sekali!"));
                }
            }
            case "list" -> sendList(player);
            case "toggle", "spawn" -> {
                if (args.length < 2) {
                    player.sendMessage(MM.deserialize("<#FFE07A>Gunakan: /cpets " + sub + " <nama_pet>"));
                    return true;
                }
                PetCatalog.PetSpec spec = PetCatalog.get(args[1]);
                if (spec == null) {
                    player.sendMessage(MM.deserialize("<#FF8FA6>Pet tidak ditemukan: " + args[1]));
                    return true;
                }
                if (!plugin.hasPetPermission(player, spec)) {
                    player.sendMessage(MM.deserialize("<#FF8FA6>✖ Kamu belum membuka pet <#FFE07A>" + spec.displayName() + "<#FF8FA6>!"));
                    return true;
                }
                ActivePet cur = plugin.getActivePet(player.getUniqueId());
                if (sub.equals("toggle") && cur != null && cur.spec().id().equals(spec.id())) {
                    plugin.despawnPet(player, true);
                    player.sendMessage(MM.deserialize("<#FFE07A>✦ <#E0E4EE>Pet <" + spec.hexColor() + ">" + spec.displayName() + " <#E0E4EE>dinonaktifkan."));
                } else {
                    plugin.spawnPet(player, spec);
                    player.sendMessage(MM.deserialize("<#7BE8FF>✦ <#E0E4EE>Berhasil memanggil <" + spec.hexColor() + "><b>" + spec.displayName() + "</b><#E0E4EE>! Klik pet-mu untuk main."));
                }
            }
            default -> sendList(player);
        }
        return true;
    }

    private void sendList(Player p) {
        StringBuilder sb = new StringBuilder("<#FFE07A><b>✦ CelestiaPets (14 Animated 3D Pets)</b>\n");
        for (PetCatalog.PetSpec spec : PetCatalog.all()) {
            boolean own = plugin.hasPetPermission(p, spec);
            sb.append(own ? "<#8DF5B2>✔ " : "<#FF8FA6>✖ ")
              .append("<").append(spec.hexColor()).append(">").append(spec.id())
              .append(" <#9AA6C2>(").append(spec.displayName()).append(")\n");
        }
        sb.append("<#9AA6C2>Gunakan: <#FFFFFF>/cpets toggle <nama> <#9AA6C2>| <#FFFFFF>/cpets pet <#9AA6C2>| <#FFFFFF>/cpets off");
        p.sendMessage(MM.deserialize(sb.toString()));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : List.of("toggle", "spawn", "remove", "pet", "list", "reload")) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("toggle") || args[0].equalsIgnoreCase("spawn"))) {
            String pref = args[1].toLowerCase(Locale.ROOT);
            for (PetCatalog.PetSpec spec : PetCatalog.all()) {
                if (spec.id().startsWith(pref)) out.add(spec.id());
            }
        }
        return out;
    }
}
