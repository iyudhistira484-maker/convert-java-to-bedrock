package net.celestianation.celestiaac.gui;

import net.celestianation.celestiaac.CelestiaACPlugin;
import net.celestianation.celestiaac.check.CheckType;
import net.celestianation.celestiaac.config.ACConfig;
import net.celestianation.celestiaac.data.FlagEntry;
import net.celestianation.celestiaac.data.PlayerState;
import net.celestianation.celestiaac.data.PlayerStateManager;
import net.celestianation.celestiaac.discord.DiscordWebhookService;
import net.celestianation.celestiaac.hook.BedrockDetector;
import net.celestianation.celestiaac.punish.PunishmentManager;
import net.celestianation.celestiaac.punish.PunishmentRecord;
import net.celestianation.celestiaac.util.TextUtil;
import net.celestianation.celestiaac.visual.AntiEspService;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Interactive GUI Monitor for CelestiaAC:
 *  - Java Edition: 54-slot dark Inventory Dashboard (Dashboard, Top Suspects, Player Inspect, 24 Checks toggle grid, Punishments History)
 *  - Bedrock Edition: Native Floodgate SimpleForm menu for staff on phones/consoles
 */
public final class ACMonitorGUI implements Listener {
    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("dd/MM HH:mm:ss").withZone(ZoneId.systemDefault());

    private enum Page { MAIN, SUSPECTS, CHECKS, HISTORY, INSPECT }

    private static final class ACHolder implements InventoryHolder {
        final Page page;
        final UUID targetUuid;
        final String targetName;

        ACHolder(Page page, UUID targetUuid, String targetName) {
            this.page = page;
            this.targetUuid = targetUuid;
            this.targetName = targetName;
        }

        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    private final CelestiaACPlugin plugin;
    private final ACConfig config;
    private final PlayerStateManager states;
    private final PunishmentManager punishments;
    private final DiscordWebhookService webhook;
    private final AntiEspService antiEsp;
    private final BedrockDetector bedrock;

    public ACMonitorGUI(
            CelestiaACPlugin plugin,
            ACConfig config,
            PlayerStateManager states,
            PunishmentManager punishments,
            DiscordWebhookService webhook,
            AntiEspService antiEsp,
            BedrockDetector bedrock
    ) {
        this.plugin = plugin;
        this.config = config;
        this.states = states;
        this.punishments = punishments;
        this.webhook = webhook;
        this.antiEsp = antiEsp;
        this.bedrock = bedrock;
    }

    public void openMain(Player staff) {
        if (bedrock.isBedrock(staff)) {
            openBedrockMain(staff);
            return;
        }
        Inventory inv = Bukkit.createInventory(new ACHolder(Page.MAIN, null, null), 54,
                TextUtil.gui("<#DDA654><bold>CELESTIAAC</bold> <#635C52>• <#F3EFE8>Monitor " + config.serverProfile().toUpperCase(Locale.ROOT)));
        fillBorder(inv, Material.BLACK_STAINED_GLASS_PANE, Material.GRAY_STAINED_GLASS_PANE);

        PlayerState ss = states.getOrCreate(staff);
        double tps = states.currentTps();
        int je = states.countOnlineJava();
        int be = states.countOnlineBedrock();
        List<PlayerState> suspects = states.topSuspects(100);

        inv.setItem(13, item(Material.NETHER_STAR,
                "<#DDA654><bold>Status Server CelestiaAC</bold>",
                "<#9A9184>Profil: <#F3EFE8>" + config.serverProfile().toUpperCase(Locale.ROOT) + " (" + config.serverName() + ")",
                "<#9A9184>TPS: <#2ECC71>" + String.format(Locale.ROOT, "%.2f", tps),
                "<#9A9184>Online: <#5DADE2>" + je + " Java <#635C52>| <#2ECC71>" + be + " Bedrock",
                "<#9A9184>Tersangka (VL > 0): <#E74C3C>" + suspects.size(),
                "<#9A9184>Anti-ESP Hidden: <#9B59B6>" + antiEsp.totalHiddenPairs() + " pemain, " + antiEsp.totalHiddenContainers() + " peti",
                "<#9A9184>Provider Ban: <#F3EFE8>" + config.punishmentProvider().toUpperCase(Locale.ROOT)
        ));

        inv.setItem(20, item(Material.PLAYER_HEAD,
                "<#E74C3C><bold>Daftar Tersangka (Top VL)</bold>",
                "<#9A9184>Lihat pemain dengan pelanggaran aktif",
                "<#9A9184>Total saat ini: <#F3EFE8>" + suspects.size() + " pemain",
                "",
                "<#82B088>▸ Klik untuk membuka"
        ));

        inv.setItem(22, item(Material.COMMAND_BLOCK,
                "<#F39C12><bold>Kelola 24 Check</bold>",
                "<#9A9184>Aktifkan/nonaktifkan check secara live",
                "<#9A9184>Termasuk AutoTotem, Freecam, Reach, Fly, dkk.",
                "",
                "<#82B088>▸ Klik untuk membuka"
        ));

        inv.setItem(24, item(Material.BOOK,
                "<#89A8C2><bold>Riwayat Hukuman</bold>",
                "<#9A9184>Lihat warn/kick/tempban/ban terbaru",
                "<#9A9184>Total tercatat: <#F3EFE8>" + punishments.recentHistory(250).size(),
                "",
                "<#82B088>▸ Klik untuk membuka"
        ));

        inv.setItem(29, item(ss.alertsEnabled() ? Material.LIME_DYE : Material.GRAY_DYE,
                "<#F3EFE8><bold>Alert Chat Staf</bold>",
                "<#9A9184>Status: " + (ss.alertsEnabled() ? "<#2ECC71>AKTIF" : "<#E74C3C>NONAKTIF"),
                "",
                "<#82B088>▸ Klik untuk toggle"
        ));

        inv.setItem(31, item(config.autoPunish() ? Material.REDSTONE_TORCH : Material.LEVER,
                "<#F3EFE8><bold>Auto-Punish Global</bold>",
                "<#9A9184>Status: " + (config.autoPunish() ? "<#E74C3C>AKTIF (Hukum Otomatis)" : "<#F39C12>MONITOR SAJA"),
                "<#9A9184>Mode aman saat tuning: matikan sementara",
                "",
                "<#82B088>▸ Klik untuk toggle"
        ));

        inv.setItem(33, item(config.antiEspPlayerOcclusion() ? Material.ENDER_EYE : Material.ENDER_PEARL,
                "<#9B59B6><bold>Anti-ESP Pemain</bold>",
                "<#9A9184>Status: " + (config.antiEspPlayerOcclusion() ? "<#2ECC71>AKTIF" : "<#E74C3C>NONAKTIF"),
                "<#9A9184>Container ESP: " + (config.antiEspContainers() ? "<#2ECC71>AKTIF" : "<#E74C3C>NONAKTIF"),
                "",
                "<#82B088>▸ Klik kiri: toggle Pemain | Klik kanan: toggle Peti"
        ));

        inv.setItem(39, item(Material.AMETHYST_SHARD,
                "<#5865F2><bold>Tes Discord Webhook</bold>",
                "<#9A9184>Status: " + (config.webhookEnabled() ? "<#2ECC71>Terpasang" : "<#E74C3C>URL kosong / nonaktif"),
                "",
                "<#82B088>▸ Klik untuk kirim embed tes"
        ));

        inv.setItem(41, item(Material.CLOCK,
                "<#DDA654><bold>Reload Konfigurasi</bold>",
                "<#9A9184>Muat ulang config.yml & Anti-ESP",
                "",
                "<#82B088>▸ Klik untuk reload"
        ));

        inv.setItem(49, item(Material.BARRIER, "<#E74C3C><bold>Tutup</bold>"));
        staff.openInventory(inv);
    }

    public void openSuspects(Player staff) {
        List<PlayerState> suspects = states.topSuspects(28);
        Inventory inv = Bukkit.createInventory(new ACHolder(Page.SUSPECTS, null, null), 54,
                TextUtil.gui("<#E74C3C><bold>CELESTIAAC</bold> <#635C52>• <#F3EFE8>Daftar Tersangka (Top VL)"));
        fillBorder(inv, Material.BLACK_STAINED_GLASS_PANE, Material.GRAY_STAINED_GLASS_PANE);

        int[] slots = contentSlots28();
        for (int i = 0; i < Math.min(suspects.size(), slots.length); i++) {
            PlayerState s = suspects.get(i);
            Player online = Bukkit.getPlayer(s.uuid());
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            if (online != null) {
                meta.setOwningPlayer(online);
            }
            String badge = s.isBedrock() ? "<#2ECC71>[BE]" : "<#5DADE2>[JE]";
            meta.displayName(TextUtil.gui(badge + " <#F3EFE8><bold>" + TextUtil.escape(s.name())));
            List<Component> lore = new ArrayList<>();
            lore.add(TextUtil.gui("<#9A9184>Total VL: <#E74C3C>" + String.format(Locale.ROOT, "%.1f", s.totalVl())
                    + " <#635C52>(" + s.totalFlags() + " flag)"));
            lore.add(TextUtil.gui("<#9A9184>Client: <#F3EFE8>" + TextUtil.escape(s.deviceLabel())));
            lore.add(TextUtil.gui("<#9A9184>Ping: <#F3EFE8>" + (online != null ? online.getPing() + "ms" : "Offline")));
            lore.add(TextUtil.gui("<#9A9184>Strike: <#F39C12>" + punishments.strikesOf(s.uuid())));
            lore.add(TextUtil.gui(""));
            for (Map.Entry<CheckType, Double> e : s.vlSnapshot().entrySet()) {
                if (e.getValue() > 0.1) {
                    lore.add(TextUtil.gui("<#635C52>• " + e.getKey().category().colorTag()
                            + e.getKey().displayName() + ": <#F3EFE8>" + String.format(Locale.ROOT, "%.1f", e.getValue())));
                }
            }
            lore.add(TextUtil.gui(""));
            lore.add(TextUtil.gui("<#82B088>▸ Klik untuk inspect & tindakan"));
            meta.lore(lore);
            head.setItemMeta(meta);
            inv.setItem(slots[i], head);
        }

        inv.setItem(49, item(Material.ARROW, "<#DDA654><bold>Kembali</bold>"));
        staff.openInventory(inv);
    }

    public void openChecks(Player staff) {
        Inventory inv = Bukkit.createInventory(new ACHolder(Page.CHECKS, null, null), 54,
                TextUtil.gui("<#F39C12><bold>CELESTIAAC</bold> <#635C52>• <#F3EFE8>Kelola 24 Check"));
        fillBorder(inv, Material.BLACK_STAINED_GLASS_PANE, Material.GRAY_STAINED_GLASS_PANE);

        CheckType[] all = CheckType.values();
        int[] slots = contentSlots28();
        for (int i = 0; i < Math.min(all.length, slots.length); i++) {
            CheckType t = all[i];
            ACConfig.CheckSettings cs = config.check(t);
            Material mat = cs.enabled() ? t.category().icon() : Material.GRAY_DYE;
            inv.setItem(slots[i], item(mat,
                    (cs.enabled() ? "<#2ECC71>● " : "<#E74C3C>○ ") + t.category().colorTag() + "<bold>" + t.displayName(),
                    "<#9A9184>ID: <#F3EFE8>" + t.id(),
                    "<#9A9184>Kategori: <#F3EFE8>" + t.category().label(),
                    "<#9A9184>Max VL: <#F3EFE8>" + cs.maxVl() + " <#635C52>| Buffer: " + cs.bufferThreshold(),
                    "<#9A9184>Aksi: <#F3EFE8>" + (cs.alertOnly() ? "Alert Only" : (cs.setback() ? "Setback" : (cs.cancel() ? "Cancel" : "Alert"))),
                    "<#9A9184>" + t.description(),
                    "",
                    "<#82B088>▸ Klik untuk " + (cs.enabled() ? "nonaktifkan" : "aktifkan")
            ));
        }

        inv.setItem(49, item(Material.ARROW, "<#DDA654><bold>Kembali</bold>"));
        staff.openInventory(inv);
    }

    public void openHistory(Player staff) {
        List<PunishmentRecord> recs = punishments.recentHistory(28);
        Inventory inv = Bukkit.createInventory(new ACHolder(Page.HISTORY, null, null), 54,
                TextUtil.gui("<#89A8C2><bold>CELESTIAAC</bold> <#635C52>• <#F3EFE8>Riwayat Hukuman"));
        fillBorder(inv, Material.BLACK_STAINED_GLASS_PANE, Material.GRAY_STAINED_GLASS_PANE);

        int[] slots = contentSlots28();
        for (int i = 0; i < Math.min(recs.size(), slots.length); i++) {
            PunishmentRecord r = recs.get(i);
            Material mat = switch (r.action()) {
                case "ban", "permban" -> Material.NETHERITE_AXE;
                case "tempban" -> Material.IRON_AXE;
                case "kick" -> Material.IRON_BOOTS;
                default -> Material.PAPER;
            };
            inv.setItem(slots[i], item(mat,
                    "<#E74C3C><bold>" + r.action().toUpperCase(Locale.ROOT) + "</bold> <#F3EFE8>" + TextUtil.escape(r.playerName()),
                    "<#9A9184>Client: " + (r.bedrock() ? "<#2ECC71>Bedrock" : "<#5DADE2>Java"),
                    "<#9A9184>Durasi: <#F3EFE8>" + (r.duration().isBlank() ? "-" : r.duration()),
                    "<#9A9184>Oleh: <#F3EFE8>" + TextUtil.escape(r.staff()),
                    "<#9A9184>Alasan: <#DDA654>" + TextUtil.escape(r.reason()),
                    "<#9A9184>Waktu: <#F3EFE8>" + TIME_FMT.format(Instant.ofEpochMilli(r.timestampMs()))
            ));
        }

        inv.setItem(49, item(Material.ARROW, "<#DDA654><bold>Kembali</bold>"));
        staff.openInventory(inv);
    }

    public void openInspect(Player staff, Player target) {
        if (bedrock.isBedrock(staff)) {
            openBedrockInspect(staff, target);
            return;
        }
        PlayerState s = states.getOrCreate(target);
        Inventory inv = Bukkit.createInventory(new ACHolder(Page.INSPECT, target.getUniqueId(), target.getName()), 54,
                TextUtil.gui("<#DDA654><bold>INSPECT</bold> <#635C52>• <#F3EFE8>" + TextUtil.escape(target.getName())));
        fillBorder(inv, Material.BLACK_STAINED_GLASS_PANE, Material.GRAY_STAINED_GLASS_PANE);

        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setOwningPlayer(target);
        meta.displayName(TextUtil.gui((s.isBedrock() ? "<#2ECC71>[BE] " : "<#5DADE2>[JE] ") + "<#F3EFE8><bold>" + TextUtil.escape(target.getName())));
        List<Component> lore = new ArrayList<>();
        lore.add(TextUtil.gui("<#9A9184>Device: <#F3EFE8>" + TextUtil.escape(s.deviceLabel())));
        lore.add(TextUtil.gui("<#9A9184>Ping: <#F3EFE8>" + target.getPing() + "ms"));
        lore.add(TextUtil.gui("<#9A9184>Total VL: <#E74C3C>" + String.format(Locale.ROOT, "%.1f", s.totalVl())));
        lore.add(TextUtil.gui("<#9A9184>Strike: <#F39C12>" + punishments.strikesOf(target.getUniqueId())));
        lore.add(TextUtil.gui("<#9A9184>Frozen: " + (s.isFrozen() ? "<#E74C3C>YA" : "<#2ECC71>TIDAK")));
        lore.add(TextUtil.gui(""));
        List<FlagEntry> recent = s.recentFlags();
        int start = Math.max(0, recent.size() - 6);
        for (int i = recent.size() - 1; i >= start; i--) {
            FlagEntry f = recent.get(i);
            lore.add(TextUtil.gui("<#635C52>• " + f.check().category().colorTag() + f.check().displayName()
                    + " <#F3EFE8>" + String.format(Locale.ROOT, "%.1f", f.vl()) + " <#9A9184>(" + f.detail() + ")"));
        }
        meta.lore(lore);
        head.setItemMeta(meta);
        inv.setItem(13, head);

        inv.setItem(20, item(Material.ENDER_PEARL, "<#5DADE2><bold>Teleport ke Pemain</bold>"));
        inv.setItem(21, item(Material.SPECTRAL_ARROW, "<#89A8C2><bold>Spectate Pemain</bold>"));
        inv.setItem(22, item(s.isFrozen() ? Material.WATER_BUCKET : Material.PACKED_ICE,
                s.isFrozen() ? "<#2ECC71><bold>Lepas Beku (Unfreeze)</bold>" : "<#3498DB><bold>Bekukan (Freeze)</bold>"));
        inv.setItem(23, item(Material.MILK_BUCKET, "<#F3EFE8><bold>Reset Semua VL</bold>"));
        inv.setItem(24, item(Material.PAPER, "<#F39C12><bold>Beri Warn</bold>"));

        inv.setItem(30, item(Material.IRON_BOOTS, "<#E67E22><bold>Kick Pemain</bold>"));
        inv.setItem(31, item(Material.CLOCK, "<#E74C3C><bold>TempBan 1 Jam</bold>"));
        inv.setItem(32, item(Material.IRON_AXE, "<#C0392B><bold>TempBan 24 Jam</bold>"));
        inv.setItem(33, item(Material.NETHERITE_AXE, "<#A93226><bold>Ban Permanen</bold>"));

        inv.setItem(49, item(Material.ARROW, "<#DDA654><bold>Kembali</bold>"));
        staff.openInventory(inv);
    }

    private void openBedrockMain(Player staff) {
        PlayerState ss = states.getOrCreate(staff);
        String content = "Profil: " + config.serverProfile().toUpperCase(Locale.ROOT)
                + " | TPS: " + String.format(Locale.ROOT, "%.1f", states.currentTps())
                + "\nOnline: " + states.countOnlineJava() + " Java / " + states.countOnlineBedrock() + " Bedrock"
                + "\nTersangka VL>0: " + states.topSuspects(50).size()
                + "\nAuto-Punish: " + (config.autoPunish() ? "AKTIF" : "MONITOR")
                + " | Anti-ESP: " + (config.antiEspPlayerOcclusion() ? "ON" : "OFF");
        List<String> buttons = List.of(
                "Daftar Tersangka (Top VL)",
                "Alert Chat: " + (ss.alertsEnabled() ? "ON" : "OFF"),
                "Auto-Punish: " + (config.autoPunish() ? "ON" : "OFF"),
                "Anti-ESP Pemain: " + (config.antiEspPlayerOcclusion() ? "ON" : "OFF"),
                "Tes Discord Webhook",
                "Reload Config",
                "Tutup"
        );
        bedrock.sendSimpleForm(staff, "§lCELESTIAAC MONITOR", content, buttons, idx -> Bukkit.getScheduler().runTask(plugin, () -> {
            switch (idx) {
                case 0 -> {
                    List<PlayerState> sus = states.topSuspects(12);
                    List<String> names = sus.stream().map(x -> x.name() + " (VL " + String.format(Locale.ROOT, "%.1f", x.totalVl()) + ")").toList();
                    if (names.isEmpty()) {
                        staff.sendMessage(TextUtil.mm(config.prefix() + "<#2ECC71>Tidak ada tersangka aktif saat ini."));
                    } else {
                        bedrock.sendSimpleForm(staff, "§lTOP TERSANGKA", "Pilih pemain untuk inspect:", names, pick -> {
                            Player t = Bukkit.getPlayer(sus.get(pick).uuid());
                            if (t != null) openBedrockInspect(staff, t);
                        });
                    }
                }
                case 1 -> {
                    ss.setAlertsEnabled(!ss.alertsEnabled());
                    staff.sendMessage(TextUtil.mm(config.prefix() + "Alert: " + (ss.alertsEnabled() ? "<#2ECC71>AKTIF" : "<#E74C3C>NONAKTIF")));
                }
                case 2 -> {
                    if (staff.hasPermission("celestiaac.admin")) {
                        config.setAutoPunish(!config.autoPunish());
                        staff.sendMessage(TextUtil.mm(config.prefix() + "Auto-Punish: " + (config.autoPunish() ? "<#E74C3C>AKTIF" : "<#F39C12>MONITOR")));
                    }
                }
                case 3 -> {
                    if (staff.hasPermission("celestiaac.admin")) {
                        config.setAntiEspPlayerOcclusion(!config.antiEspPlayerOcclusion());
                        antiEsp.revealAll();
                        staff.sendMessage(TextUtil.mm(config.prefix() + "Anti-ESP Pemain: " + (config.antiEspPlayerOcclusion() ? "<#2ECC71>AKTIF" : "<#E74C3C>NONAKTIF")));
                    }
                }
                case 4 -> {
                    webhook.sendTest(staff.getName());
                    staff.sendMessage(TextUtil.mm(config.prefix() + "<#2ECC71>Webhook tes dikirim!"));
                }
                case 5 -> {
                    if (staff.hasPermission("celestiaac.admin")) {
                        plugin.reloadAll();
                        staff.sendMessage(TextUtil.mm(config.prefix() + "<#2ECC71>Config CelestiaAC dimuat ulang."));
                    }
                }
                default -> {
                }
            }
        }));
    }

    private void openBedrockInspect(Player staff, Player target) {
        PlayerState s = states.getOrCreate(target);
        String body = "Client: " + s.deviceLabel() + " | Ping: " + target.getPing() + "ms\n"
                + "Total VL: " + String.format(Locale.ROOT, "%.1f", s.totalVl())
                + " | Strike: " + punishments.strikesOf(target.getUniqueId())
                + "\nFrozen: " + (s.isFrozen() ? "YA" : "TIDAK");
        List<String> btns = List.of("Teleport", "Freeze/Unfreeze", "Reset VL", "Warn", "Kick", "TempBan 1h", "Ban Permanen");
        bedrock.sendSimpleForm(staff, "§lINSPECT " + target.getName(), body, btns, idx -> Bukkit.getScheduler().runTask(plugin, () -> {
            switch (idx) {
                case 0 -> staff.teleport(target.getLocation());
                case 1 -> toggleFreeze(staff, target);
                case 2 -> {
                    s.resetAllVl();
                    staff.sendMessage(TextUtil.mm(config.prefix() + "<#2ECC71>VL " + target.getName() + " direset."));
                }
                case 3 -> punishments.executePunishment(target.getUniqueId(), target.getName(), s.isBedrock(), "warn", "", "Peringatan oleh staf CelestiaAC", staff.getName());
                case 4 -> punishments.executePunishment(target.getUniqueId(), target.getName(), s.isBedrock(), "kick", "", "Dikeluarkan oleh staf CelestiaAC", staff.getName());
                case 5 -> {
                    if (staff.hasPermission("celestiaac.punish")) {
                        punishments.executePunishment(target.getUniqueId(), target.getName(), s.isBedrock(), "tempban", "1h", "Terdeteksi cheat (CelestiaAC)", staff.getName());
                    }
                }
                case 6 -> {
                    if (staff.hasPermission("celestiaac.punish")) {
                        punishments.executePunishment(target.getUniqueId(), target.getName(), s.isBedrock(), "ban", "", "Terdeteksi cheat berat (CelestiaAC)", staff.getName());
                    }
                }
                default -> {
                }
            }
        }));
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof ACHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player staff)) return;
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= 54) return;
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType().isAir()) return;

        staff.playSound(staff.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.2f);

        switch (holder.page) {
            case MAIN -> handleMainClick(staff, slot, event.isRightClick());
            case SUSPECTS -> {
                if (slot == 49) {
                    openMain(staff);
                    return;
                }
                if (clicked.getType() == Material.PLAYER_HEAD && clicked.getItemMeta() instanceof SkullMeta sm && sm.getOwningPlayer() != null) {
                    Player target = sm.getOwningPlayer().getPlayer();
                    if (target != null && target.isOnline()) {
                        openInspect(staff, target);
                    }
                }
            }
            case CHECKS -> {
                if (slot == 49) {
                    openMain(staff);
                    return;
                }
                if (!staff.hasPermission("celestiaac.admin")) {
                    staff.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Butuh permission celestiaac.admin untuk mengubah check."));
                    return;
                }
                CheckType[] all = CheckType.values();
                int[] slots = contentSlots28();
                for (int i = 0; i < Math.min(all.length, slots.length); i++) {
                    if (slots[i] == slot) {
                        CheckType t = all[i];
                        config.setCheckEnabled(t, !config.check(t).enabled());
                        openChecks(staff);
                        return;
                    }
                }
            }
            case HISTORY -> {
                if (slot == 49) openMain(staff);
            }
            case INSPECT -> handleInspectClick(staff, holder, slot);
        }
    }

    private void handleMainClick(Player staff, int slot, boolean rightClick) {
        PlayerState ss = states.getOrCreate(staff);
        switch (slot) {
            case 20 -> openSuspects(staff);
            case 22 -> openChecks(staff);
            case 24 -> openHistory(staff);
            case 29 -> {
                ss.setAlertsEnabled(!ss.alertsEnabled());
                openMain(staff);
            }
            case 31 -> {
                if (staff.hasPermission("celestiaac.admin")) {
                    config.setAutoPunish(!config.autoPunish());
                    openMain(staff);
                } else {
                    staff.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Butuh permission celestiaac.admin."));
                }
            }
            case 33 -> {
                if (staff.hasPermission("celestiaac.admin")) {
                    if (rightClick) {
                        config.setAntiEspContainers(!config.antiEspContainers());
                    } else {
                        config.setAntiEspPlayerOcclusion(!config.antiEspPlayerOcclusion());
                    }
                    antiEsp.revealAll();
                    openMain(staff);
                } else {
                    staff.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Butuh permission celestiaac.admin."));
                }
            }
            case 39 -> {
                if (staff.hasPermission("celestiaac.admin")) {
                    if (config.webhookEnabled()) {
                        webhook.sendTest(staff.getName());
                        staff.sendMessage(TextUtil.mm(config.prefix() + "<#2ECC71>Embed tes berhasil dikirim ke Discord!"));
                    } else {
                        staff.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Webhook belum aktif — isi discord.webhook-url di config.yml."));
                    }
                }
            }
            case 41 -> {
                if (staff.hasPermission("celestiaac.admin")) {
                    plugin.reloadAll();
                    staff.sendMessage(TextUtil.mm(config.prefix() + "<#2ECC71>Konfigurasi CelestiaAC dimuat ulang!"));
                    openMain(staff);
                }
            }
            case 49 -> staff.closeInventory();
            default -> {
            }
        }
    }

    private void handleInspectClick(Player staff, ACHolder holder, int slot) {
        if (slot == 49) {
            openSuspects(staff);
            return;
        }
        Player target = holder.targetUuid != null ? Bukkit.getPlayer(holder.targetUuid) : null;
        if (target == null || !target.isOnline()) {
            staff.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Pemain sudah offline."));
            openSuspects(staff);
            return;
        }
        PlayerState ts = states.getOrCreate(target);
        switch (slot) {
            case 20 -> {
                staff.teleport(target.getLocation());
                staff.closeInventory();
            }
            case 21 -> {
                staff.setGameMode(GameMode.SPECTATOR);
                staff.teleport(target.getLocation());
                staff.closeInventory();
            }
            case 22 -> {
                toggleFreeze(staff, target);
                openInspect(staff, target);
            }
            case 23 -> {
                ts.resetAllVl();
                staff.sendMessage(TextUtil.mm(config.prefix() + "<#2ECC71>Semua VL " + target.getName() + " telah direset."));
                openInspect(staff, target);
            }
            case 24 -> {
                punishments.executePunishment(target.getUniqueId(), target.getName(), ts.isBedrock(), "warn", "", "Peringatan staf CelestiaAC", staff.getName());
                staff.sendMessage(TextUtil.mm(config.prefix() + "<#F39C12>Warn dikirim ke " + target.getName() + "."));
            }
            case 30 -> {
                punishments.executePunishment(target.getUniqueId(), target.getName(), ts.isBedrock(), "kick", "", "Dikeluarkan staf CelestiaAC", staff.getName());
                staff.closeInventory();
            }
            case 31 -> {
                if (staff.hasPermission("celestiaac.punish")) {
                    punishments.executePunishment(target.getUniqueId(), target.getName(), ts.isBedrock(), "tempban", "1h", "Terdeteksi cheat (CelestiaAC)", staff.getName());
                    staff.closeInventory();
                } else {
                    staff.sendMessage(TextUtil.mm(config.prefix() + "<#E74C3C>Butuh permission celestiaac.punish."));
                }
            }
            case 32 -> {
                if (staff.hasPermission("celestiaac.punish")) {
                    punishments.executePunishment(target.getUniqueId(), target.getName(), ts.isBedrock(), "tempban", "24h", "Pelanggaran berulang (CelestiaAC)", staff.getName());
                    staff.closeInventory();
                }
            }
            case 33 -> {
                if (staff.hasPermission("celestiaac.punish")) {
                    punishments.executePunishment(target.getUniqueId(), target.getName(), ts.isBedrock(), "ban", "", "Cheat berat (CelestiaAC)", staff.getName());
                    staff.closeInventory();
                }
            }
            default -> {
            }
        }
    }

    private void toggleFreeze(Player staff, Player target) {
        PlayerState ts = states.getOrCreate(target);
        boolean next = !ts.isFrozen();
        ts.setFrozen(next, next ? staff.getName() : "");
        staff.sendMessage(TextUtil.mm(config.prefix() + target.getName()
                + (next ? " <#3498DB>telah DIBEKUKAN." : " <#2ECC71>telah DILEPAS dari freeze.")));
        target.sendMessage(TextUtil.mm(config.prefix()
                + (next ? "<#E74C3C>Kamu dibekukan oleh staf untuk pemeriksaan! Jangan logout." : "<#2ECC71>Freeze telah dilepas. Kamu boleh bermain lagi!")));
    }

    private static void fillBorder(Inventory inv, Material outer, Material inner) {
        ItemStack pane = item(outer, " ");
        ItemStack fill = item(inner, " ");
        for (int i = 0; i < 54; i++) {
            int row = i / 9;
            int col = i % 9;
            inv.setItem(i, (row == 0 || row == 5 || col == 0 || col == 8) ? pane : fill);
        }
    }

    private static int[] contentSlots28() {
        return new int[]{
                10, 11, 12, 13, 14, 15, 16,
                19, 20, 21, 22, 23, 24, 25,
                28, 29, 30, 31, 32, 33, 34,
                37, 38, 39, 40, 41, 42, 43
        };
    }

    private static ItemStack item(Material mat, String name, String... loreLines) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(TextUtil.gui(name));
            if (loreLines.length > 0) {
                List<Component> lore = new ArrayList<>(loreLines.length);
                for (String line : loreLines) {
                    lore.add(TextUtil.gui(line));
                }
                meta.lore(lore);
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }
}
