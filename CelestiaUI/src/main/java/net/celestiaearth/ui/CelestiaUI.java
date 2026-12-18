package net.celestiaearth.ui;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.celestiaearth.ui.bridge.*;
import net.celestiaearth.ui.module.*;

public final class CelestiaUI extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private volatile YamlConfiguration settings;
    private final ExecutorService files = Executors.newSingleThreadExecutor();
    private final Map<UUID, Long> cooldown = new HashMap<>();
    private BedrockBridge bedrock;
    private PlaceholderBridge placeholders = (p, t) -> t;
    public JavaDialogs dialogs;
    public ProfileModule profile;
    public WelcomeModule welcome;
    public QuickMenuModule menu;
    public InformationModule information;
    public InputModule input;
    public MapModule map;
    public CoordinatesModule coords;
    public YamlConfiguration c() { return settings; }
    public boolean enabled(String module) { return settings != null && settings.getBoolean("modules." + module, true); }
    public boolean bedrock(Player p) { return bedrock != null && bedrock.isBedrock(p); }
    public BedrockBridge bedrockBridge() { return bedrock; }
    public String prefix() { return bedrock == null ? "." : bedrock.prefix(); }
    @Override public void onEnable() {
        dialogs = new JavaDialogs(this);
        profile = new ProfileModule(this); welcome = new WelcomeModule(this); menu = new QuickMenuModule(this);
        information = new InformationModule(this); input = new InputModule(this); map = new MapModule(this); coords = new CoordinatesModule(this);
        if (getServer().getPluginManager().isPluginEnabled("floodgate")) bedrock = new FloodgateBridge(this);
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) placeholders = new PapiBridge();
        for (String cmd : List.of("celestiaui", "profile", "welcome", "cmenu", "crules", "cvote", "changelog", "cmap", "coords")) {
            Objects.requireNonNull(getCommand(cmd)).setExecutor(this); getCommand(cmd).setTabCompleter(this);
        }
        getServer().getPluginManager().registerEvents(this, this);
        load(null);
    }
    @Override public void onDisable() { coords.stop(); files.shutdownNow(); cooldown.clear(); }
    public void later(Runnable task) {
        if (isEnabled()) getServer().getScheduler().runTask(this, () -> { if (isEnabled()) task.run(); });
    }
    private void load(CommandSender sender) {
        files.submit(() -> {
            try {
                Path path = getDataFolder().toPath().resolve("config.yml");
                Files.createDirectories(path.getParent());
                if (!Files.exists(path)) try (InputStream in = getResource("config.yml")) { Files.copy(Objects.requireNonNull(in), path); }
                YamlConfiguration next = new YamlConfiguration(); next.load(path.toFile());
                Safety.amount("1", next.getString("input.max-pay", "1000000"));
                later(() -> {
                    boolean firstLoad = settings == null;
                    settings = next; coords.start();
                    if (firstLoad) Bukkit.getOnlinePlayers().forEach(welcome::join);
                    if (sender != null) sender.sendMessage("Konfigurasi CelestiaUI dimuat ulang.");
                });
            } catch (Exception e) {
                getLogger().severe("Gagal memuat konfigurasi: " + e.getMessage());
                later(() -> { if (sender != null) sender.sendMessage("Konfigurasi gagal dimuat; konfigurasi lama tetap digunakan."); });
            }
        });
    }
    public boolean allow(Player p) {
        long now = System.currentTimeMillis();
        long delay = Math.max(500, c().getLong("cooldown-ms", 650));
        if (now - cooldown.getOrDefault(p.getUniqueId(), 0L) < delay) { p.sendMessage("Tunggu sebentar sebelum mencoba lagi."); return false; }
        cooldown.put(p.getUniqueId(), now); return true;
    }
    public String placeholder(OfflinePlayer p, String key) {
        String template = c().getString("placeholders." + key, "").replace("{currency}", c().getString("currency", "coins"));
        if (template.isBlank()) return c().getString("placeholder-fallback", "-");
        try {
            String result = placeholders.resolve(p, template);
            if (result == null || result.isBlank() || result.contains("%")) return c().getString("placeholder-fallback", "-");
            // Preserve existing rank/tag glyphs, never parse external values as MiniMessage.
            return ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', result)).replaceAll("[\\p{Cc}\\p{Cf}]", "");
        } catch (RuntimeException e) { return "-"; }
    }
    public void show(Player p, Screen screen) {
        if (!p.isOnline() || !enabled(screen.module())) return;
        if (bedrock(p)) bedrock.show(p, screen); else dialogs.show(p, screen);
    }
    public void open(Player p, String module, OfflinePlayer target) {
        if (!enabled(module)) { p.sendMessage("Modul ini sedang dinonaktifkan."); return; }
        switch (module) {
            case "profile" -> profile.open(p, target == null ? p : target);
            case "welcome" -> welcome.open(p);
            case "menu" -> menu.open(p);
            case "rules", "vote", "changelog" -> information.open(p, module);
            case "map" -> map.open(p);
            case "coords" -> coords.toggle(p);
            default -> p.sendMessage("Modul tidak dikenal.");
        }
    }
    public List<Screen.Button> buttons(String key, Player viewer, OfflinePlayer target) {
        List<Screen.Button> result = new ArrayList<>();
        boolean self = viewer.getUniqueId().equals(target.getUniqueId());
        for (Map<?, ?> entry : c().getMapList(key)) {
            String visibility = field(entry, "visibility", "all");
            if ((visibility.equals("self") && !self) || (visibility.equals("other") && self)) continue;
            String value = field(entry, "command", "").replace("{player}", Objects.toString(target.getName(), ""));
            if (value.contains("{team}")) {
                String team = placeholder(target, "team");
                value = team.matches("[A-Za-z0-9_-]{1,32}") && !team.equals("-") ? value.replace("{team}", team) : "team";
            }
            result.add(new Screen.Button(field(entry, "label", "Buka"), field(entry, "tooltip", "Buka pilihan"), field(entry, "action_type", "run"), value));
        }
        return List.copyOf(result);
    }
    private static String field(Map<?, ?> m, String k, String fallback) { Object value = m.get(k); return value == null ? fallback : value.toString(); }
    public void act(Player p, Screen s, Screen.Button b) {
        if (!p.isOnline() || !enabled(s.module()) || !allow(p)) return;
        try {
            switch (b.type()) {
                case "run" -> dispatch(p, b.value());
                case "suggest" -> p.sendMessage(Component.text("Klik untuk menyiapkan perintah: /" + Safety.command(b.value()))
                    .clickEvent(ClickEvent.suggestCommand("/" + Safety.command(b.value()))));
                case "open_url" -> link(p, b.value());
                case "open_module" -> open(p, b.value(), p);
                case "dialog_pay", "dialog_msg", "confirm_tpa" -> input.open(p, s.target(), b.type());
                case "agree" -> p.sendMessage("Terima kasih sudah menyetujui aturan. Selamat bermain!");
                case "close" -> { }
                default -> p.sendMessage("Aksi tidak dikenal. Hubungi pengelola server.");
            }
        } catch (IllegalArgumentException e) { p.sendMessage(e.getMessage()); }
    }
    public void dispatch(Player p, String cmd) {
        if (!p.performCommand(Safety.command(cmd))) p.sendMessage("Perintah belum tersedia. Hubungi pengelola server.");
    }
    public void link(Player p, String url) {
        String safe = Safety.url(url);
        p.sendMessage(Component.text("Buka atau salin tautan: " + safe).clickEvent(ClickEvent.openUrl(safe)));
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equals("celestiaui")) {
            if (!sender.hasPermission("celestiaui.admin")) { sender.sendMessage("Kamu tidak memiliki izin."); return true; }
            if (args.length == 1 && args[0].equalsIgnoreCase("reload")) load(sender); else sender.sendMessage("Gunakan /celestiaui reload.");
            return true;
        }
        if (!(sender instanceof Player p)) { sender.sendMessage("Perintah ini hanya untuk pemain."); return true; }
        if (settings == null) { p.sendMessage("CelestiaUI sedang disiapkan. Coba sebentar lagi."); return true; }
        if (!p.hasPermission("celestiaui.use")) { p.sendMessage("Kamu tidak memiliki izin."); return true; }
        if (!allow(p)) return true;
        String module = switch (command.getName()) {
            case "cmenu" -> "menu"; case "crules" -> "rules"; case "cvote" -> "vote"; case "cmap" -> "map"; default -> command.getName();
        };
        OfflinePlayer target = p;
        if (module.equals("profile") && args.length > 0) {
            if (!Safety.name(args[0], prefix())) { p.sendMessage("Nama pemain tidak valid."); return true; }
            Player online = Bukkit.getPlayerExact(args[0]);
            target = online != null && p.canSee(online) ? online : Bukkit.getOfflinePlayerIfCached(args[0]);
            if (online != null && !p.canSee(online)) target = null;
            if (target == null) { p.sendMessage("Pemain tidak ditemukan dalam cache server."); return true; }
        }
        open(p, module, target); return true;
    }
    @Override public List<String> onTabComplete(CommandSender s, Command c, String a, String[] args) {
        if (c.getName().equals("celestiaui")) return s.hasPermission("celestiaui.admin") ? List.of("reload") : List.of();
        if (c.getName().equals("profile") && args.length == 1 && s instanceof Player p)
            return Bukkit.getOnlinePlayers().stream().filter(p::canSee).map(Player::getName).filter(n -> n.toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        return List.of();
    }
    @EventHandler public void join(PlayerJoinEvent e) { if (settings != null) welcome.join(e.getPlayer()); }
    @EventHandler public void quit(PlayerQuitEvent e) { cooldown.remove(e.getPlayer().getUniqueId()); coords.quit(e.getPlayer()); welcome.quit(e.getPlayer()); }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void intercept(PlayerCommandPreprocessEvent e) {
        if (settings == null) return;
        String raw = e.getMessage().substring(1).split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        String module = switch (raw) { case "menu" -> "menu"; case "rules" -> "rules"; case "vote" -> "vote"; case "map" -> "map"; default -> ""; };
        if (!module.isEmpty() && c().getBoolean("intercept." + raw, false) && enabled(module)) {
            e.setCancelled(true);
            if (e.getPlayer().hasPermission("celestiaui.use") && allow(e.getPlayer())) open(e.getPlayer(), module, e.getPlayer());
        }
    }
}
