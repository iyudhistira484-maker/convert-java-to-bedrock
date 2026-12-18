package net.celestiaearth.celestiaui.service;

import net.celestiaearth.celestiaui.config.ConfigManager;
import net.celestiaearth.celestiaui.config.MenuButtonConfig;
import net.celestiaearth.celestiaui.config.PersonalWaypoint;
import net.celestiaearth.celestiaui.data.PlayerDataStore;
import net.celestiaearth.celestiaui.hook.BedrockBridge;
import net.celestiaearth.celestiaui.hook.PlaceholderBridge;
import net.celestiaearth.celestiaui.util.CooldownManager;
import net.celestiaearth.celestiaui.util.DirectionUtil;
import net.celestiaearth.celestiaui.util.InputValidator;
import net.celestiaearth.celestiaui.util.SoundUtil;
import net.celestiaearth.celestiaui.util.TextUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.math.BigDecimal;
import java.util.List;

/**
 * Coordinates all 7 CelestiaUI modules, routing Java players to Paper Dialog API
 * and Bedrock players to Floodgate forms. Contains zero inventory GUI code.
 */
public final class UIRouter {
    private final Plugin plugin;
    private final ConfigManager config;
    private final PlayerDataStore dataStore;
    private final CooldownManager cooldowns;
    private final CoordsBarTask coordsBarTask;
    private BedrockBridge bedrock;
    private PlaceholderBridge papi;
    private final JavaDialogRenderer javaRenderer;
    private BedrockFormRenderer bedrockRenderer;

    public UIRouter(
            Plugin plugin,
            ConfigManager config,
            PlayerDataStore dataStore,
            CooldownManager cooldowns,
            CoordsBarTask coordsBarTask,
            BedrockBridge bedrock,
            PlaceholderBridge papi
    ) {
        this.plugin = plugin;
        this.config = config;
        this.dataStore = dataStore;
        this.cooldowns = cooldowns;
        this.coordsBarTask = coordsBarTask;
        this.bedrock = bedrock;
        this.papi = papi;
        this.javaRenderer = new JavaDialogRenderer(plugin, config, this);
        this.bedrockRenderer = new BedrockFormRenderer(config, bedrock, this);
    }

    public void updateHooks(BedrockBridge bedrock, PlaceholderBridge papi) {
        this.bedrock = bedrock;
        this.papi = papi;
        this.bedrockRenderer = new BedrockFormRenderer(config, bedrock, this);
    }

    public boolean checkModuleAndCooldown(Player player, String moduleKey) {
        if (!config.isModuleEnabled(moduleKey)) {
            sendPrefixed(player, config.message("module_disabled", "<#C9BC9C>Fitur ini sedang dinonaktifkan.</#C9BC9C>"));
            return false;
        }
        if (!cooldowns.tryAcquire(player.getUniqueId(), config.cooldownMs())) {
            sendPrefixed(player, config.message("cooldown", "<#C9BC9C>Tunggu sebentar sebelum membuka menu lagi.</#C9BC9C>"));
            return false;
        }
        return true;
    }

    public void openProfile(Player viewer, OfflinePlayer target) {
        String name = target.getName() != null ? target.getName() : "Pemain";
        boolean self = viewer.getUniqueId().equals(target.getUniqueId());
        if (!self && target instanceof Player onlineTarget
                && !viewer.hasPermission("celestiaui.admin")
                && !dataStore.isInspectAllowed(onlineTarget)) {
            playSound(viewer, "deny");
            sendPrefixed(viewer, config.message("profile_private",
                            "<#C9BC9C>Profil <bold>{target}</bold> diatur menjadi privat.</#C9BC9C>")
                    .replace("{target}", name));
            return;
        }
        String fb = config.placeholderFallback();

        String rank = papi.resolve(target, config.profilePlaceholder("rank_prefix", "%luckperms_prefix%"), "");
        if (TextUtil.plain(rank).isBlank()) {
            rank = papi.resolve(target, config.profilePlaceholder("rank_fallback", "%luckperms_primary_group_name%"), fb);
        }
        String tag = papi.resolve(target, config.profilePlaceholder("tag", "%deluxetags_tag%"), "");
        String levelBadge = papi.resolve(target, config.profilePlaceholder("level_badge", ""), "");
        String playtime = papi.resolve(target, config.profilePlaceholder("playtime", "%statistic_time_played%"), fb);
        String money = papi.resolve(target, config.profilePlaceholder("money", "%vault_eco_balance_formatted%"), fb);
        String coins = papi.resolve(target, config.profilePlaceholder("coins", "%coinsengine_balance_coins%"), fb);
        String team = papi.resolve(target, config.profilePlaceholder("team", "%betterTeams_name%"), fb);
        String teamToken = InputValidator.sanitizeTeamToken(team);
        String claim = papi.resolve(target, config.profilePlaceholder("claim_blocks", "%griefprevention_remainingclaims_formatted%"), fb);
        String power = papi.resolve(target, config.profilePlaceholder("aura_power", "%auraskills_power%"), fb);
        String jobs = papi.resolve(target, config.profilePlaceholder("jobs", "%jobsr_user_jobs%"), fb);
        String votes = papi.resolve(target, config.profilePlaceholder("votes", "%superbvote_votes%"), "0");
        String kills = papi.resolve(target, config.profilePlaceholder("kills", "%statistic_player_kills%"), "0");
        String deaths = papi.resolve(target, config.profilePlaceholder("deaths", "%statistic_deaths%"), "0");

        boolean online = target.isOnline();
        ProfileSnapshot snap = new ProfileSnapshot(
                target, name, online, self, rank, tag, playtime, levelBadge,
                money, coins, team, teamToken, claim, power, jobs, votes, kills, deaths
        );

        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showProfile(viewer, snap);
        } else {
            javaRenderer.showProfile(viewer, snap);
        }
    }

    public void openWelcome(Player viewer) {
        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showWelcome(viewer);
        } else {
            javaRenderer.showWelcome(viewer);
        }
    }

    public void openQuickHub(Player viewer) {
        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showQuickHub(viewer);
        } else {
            javaRenderer.showQuickHub(viewer);
        }
    }

    public void openRules(Player viewer) {
        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showRules(viewer);
        } else {
            javaRenderer.showRules(viewer);
        }
    }

    public void openVote(Player viewer) {
        playSound(viewer, "open");
        String votes = papi.resolve(viewer, config.profilePlaceholder("votes", "%superbvote_votes%"), "0");
        if (isBedrock(viewer)) {
            bedrockRenderer.showVote(viewer, votes);
        } else {
            javaRenderer.showVote(viewer, votes);
        }
    }

    public void openChangelog(Player viewer) {
        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showChangelog(viewer);
        } else {
            javaRenderer.showChangelog(viewer);
        }
    }

    public void openMap(Player viewer) {
        playSound(viewer, "open");
        List<PersonalWaypoint> waypoints = dataStore.getWaypoints(viewer);
        if (isBedrock(viewer)) {
            bedrockRenderer.showMap(viewer, waypoints);
        } else {
            javaRenderer.showMap(viewer, waypoints);
        }
    }

    public void openSettings(Player viewer) {
        playSound(viewer, "open");
        PlayerDataStore.PlayerSettings current = dataStore.getSettings(viewer);
        if (isBedrock(viewer)) {
            bedrockRenderer.showSettingsForm(viewer, current);
        } else {
            javaRenderer.showSettingsDialog(viewer, current);
        }
    }

    public void applySettings(Player viewer, boolean coords, boolean sound, boolean allowInspect, boolean allowTpaShortcut) {
        boolean coordsAllowed = config.isModuleEnabled("coords_bar") && coords;
        coordsBarTask.setEnabled(viewer.getUniqueId(), coordsAllowed);
        dataStore.setCoordsEnabled(viewer, coordsAllowed);
        if (!coordsAllowed) {
            viewer.sendActionBar(Component.empty());
        }
        dataStore.setSoundEnabled(viewer, sound);
        dataStore.setInspectAllowed(viewer, allowInspect);
        dataStore.setTpaShortcutAllowed(viewer, allowTpaShortcut);

        playSound(viewer, "success");
        sendPrefixed(viewer, config.message("settings_saved",
                "<#48C76E>Pengaturan pribadimu berhasil disimpan.</#48C76E>"));
    }

    public void openAddWaypoint(Player viewer) {
        int max = config.maxPersonalWaypoints();
        if (max <= 0) {
            return;
        }
        List<PersonalWaypoint> current = dataStore.getWaypoints(viewer);
        if (current.size() >= max) {
            playSound(viewer, "deny");
            sendPrefixed(viewer, config.message("waypoint_limit",
                    "<#C9BC9C>Titik lokasi pribadi sudah mencapai batas ({max}).</#C9BC9C>")
                    .replace("{max}", String.valueOf(max)));
            return;
        }
        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showAddWaypointForm(viewer);
        } else {
            javaRenderer.showAddWaypointDialog(viewer);
        }
    }

    public void openManageWaypoints(Player viewer) {
        List<PersonalWaypoint> current = dataStore.getWaypoints(viewer);
        if (current.isEmpty()) {
            openMap(viewer);
            return;
        }
        if (isBedrock(viewer)) {
            bedrockRenderer.showManageWaypoints(viewer, current);
        } else {
            javaRenderer.showManageWaypoints(viewer, current);
        }
    }

    public void toggleCoords(Player viewer) {
        boolean next = !coordsBarTask.isEnabled(viewer.getUniqueId());
        coordsBarTask.setEnabled(viewer.getUniqueId(), next);
        dataStore.setCoordsEnabled(viewer, next);
        if (next) {
            playSound(viewer, "toggle_on");
            sendPrefixed(viewer, config.message("coords_enabled", "<#48C76E>Bilah koordinat dinyalakan.</#48C76E>"));
        } else {
            viewer.sendActionBar(Component.empty());
            playSound(viewer, "toggle_off");
            sendPrefixed(viewer, config.message("coords_disabled", "<#C9BC9C>Bilah koordinat dimatikan.</#C9BC9C>"));
        }
    }

    public void handleButton(Player viewer, MenuButtonConfig btn, ProfileSnapshot snap) {
        String type = btn.actionType().toLowerCase();
        String targetName = snap == null ? "" : snap.name();

        switch (type) {
            case "open_module" -> openModuleByName(viewer, btn.command());
            case "open_url" -> sendBedrockLink(viewer, resolveConfiguredUrl(btn.command()));
            case "dialog_pay" -> {
                if (InputValidator.isSafeCommandTarget(targetName)) {
                    playSound(viewer, "open");
                    if (isBedrock(viewer)) {
                        bedrockRenderer.showPayForm(viewer, targetName);
                    } else {
                        javaRenderer.showPayDialog(viewer, targetName);
                    }
                } else {
                    playSound(viewer, "deny");
                    sendPrefixed(viewer, config.message("invalid_player_name", "<#E8929B>Nama pemain tidak valid.</#E8929B>"));
                }
            }
            case "dialog_msg" -> {
                if (InputValidator.isSafeCommandTarget(targetName)) {
                    playSound(viewer, "open");
                    if (isBedrock(viewer)) {
                        bedrockRenderer.showMessageForm(viewer, targetName);
                    } else {
                        javaRenderer.showMessageDialog(viewer, targetName);
                    }
                } else {
                    playSound(viewer, "deny");
                    sendPrefixed(viewer, config.message("invalid_player_name", "<#E8929B>Nama pemain tidak valid.</#E8929B>"));
                }
            }
            case "confirm_tpa" -> {
                if (InputValidator.isSafeCommandTarget(targetName)) {
                    if (!canUseTpaShortcut(viewer, targetName)) {
                        return;
                    }
                    playSound(viewer, "open");
                    if (isBedrock(viewer)) {
                        bedrockRenderer.showTpaConfirm(viewer, targetName);
                    } else {
                        javaRenderer.showTpaConfirm(viewer, targetName);
                    }
                } else {
                    playSound(viewer, "deny");
                    sendPrefixed(viewer, config.message("invalid_player_name", "<#E8929B>Nama pemain tidak valid.</#E8929B>"));
                }
            }
            default -> {
                String cmd = btn.command();
                if (snap != null) {
                    if (cmd.contains("{team_or_empty}") && snap.teamToken().isEmpty()) {
                        sendPrefixed(viewer, config.message("no_team_found",
                                "<#C9BC9C>Pemain <bold>{target}</bold> belum tergabung dalam tim.</#C9BC9C>")
                                .replace("{target}", snap.name()));
                        return;
                    }
                    cmd = cmd.replace("{target}", snap.name())
                            .replace("{team_or_empty}", snap.teamToken());
                }
                executePlayerCommand(viewer, cmd);
            }
        }
    }

    private void openModuleByName(Player viewer, String module) {
        if (module == null) {
            return;
        }
        switch (module.trim().toLowerCase()) {
            case "profile" -> {
                if (config.isModuleEnabled("profile")) openProfile(viewer, viewer);
            }
            case "map" -> {
                if (config.isModuleEnabled("map")) openMap(viewer);
            }
            case "welcome" -> {
                if (config.isModuleEnabled("welcome")) openWelcome(viewer);
            }
            case "quick_hub", "menu" -> {
                if (config.isModuleEnabled("quick_hub")) openQuickHub(viewer);
            }
            case "rules" -> {
                if (config.isModuleEnabled("rules")) openRules(viewer);
            }
            case "vote" -> {
                if (config.isModuleEnabled("vote")) openVote(viewer);
            }
            case "changelog" -> {
                if (config.isModuleEnabled("changelog")) openChangelog(viewer);
            }
            case "settings" -> {
                if (config.isModuleEnabled("settings") && viewer.hasPermission("celestiaui.settings")) openSettings(viewer);
            }
            default -> {
            }
        }
    }

    public void handleAgreeRules(Player player) {
        boolean first = !dataStore.hasAgreedRules(player);
        dataStore.markAgreedRules(player);
        if (first) {
            playSound(player, "success");
            sendPrefixed(player, config.string("rules.agree_message",
                    "<#48C76E>Terima kasih telah menyetujui aturan server.</#48C76E>"));
            String consoleCmd = InputValidator.sanitizeConfigCommand(
                    config.string("rules.agree_console_command_once", ""));
            if (!consoleCmd.isEmpty() && InputValidator.isSafeCommandTarget(player.getName())) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), consoleCmd.replace("{player}", player.getName()));
            }
        } else {
            sendPrefixed(player, config.string("rules.already_agreed_message",
                    "<#90BFB1>Kamu sudah menyetujui aturan server sebelumnya.</#90BFB1>"));
        }
    }

    public void submitPay(Player sender, String targetName, String rawAmount) {
        if (!InputValidator.isSafeCommandTarget(targetName)) {
            sendPrefixed(sender, config.message("invalid_player_name", "<#E8929B>Nama pemain tidak valid.</#E8929B>"));
            return;
        }
        BigDecimal min = config.payMinAmount();
        BigDecimal max = config.payMaxAmount();
        BigDecimal parsed = InputValidator.parsePayAmount(rawAmount, min, max, config.payMaxDecimals());
        if (parsed == null) {
            playSound(sender, "deny");
            sendPrefixed(sender, config.message("invalid_amount",
                            "<#E8929B>Nominal tidak valid. Masukkan angka positif antara {min} dan {max}.</#E8929B>")
                    .replace("{min}", InputValidator.formatPlainAmount(min))
                    .replace("{max}", InputValidator.formatPlainAmount(max)));
            return;
        }
        executePlayerCommand(sender, "pay " + targetName + " " + InputValidator.formatPlainAmount(parsed));
    }

    public void submitMessage(Player sender, String targetName, String rawMessage) {
        if (!InputValidator.isSafeCommandTarget(targetName)) {
            sendPrefixed(sender, config.message("invalid_player_name", "<#E8929B>Nama pemain tidak valid.</#E8929B>"));
            return;
        }
        int maxLen = config.messageMaxLength();
        String sanitized = InputValidator.sanitizeMessage(rawMessage, maxLen);
        if (sanitized == null) {
            playSound(sender, "deny");
            sendPrefixed(sender, config.message("invalid_message",
                            "<#E8929B>Pesan tidak boleh kosong dan maksimal {max} karakter.</#E8929B>")
                    .replace("{max}", String.valueOf(maxLen)));
            return;
        }
        executePlayerCommand(sender, "msg " + targetName + " " + sanitized);
    }

    public void submitTpa(Player sender, String targetName) {
        if (!InputValidator.isSafeCommandTarget(targetName)) {
            playSound(sender, "deny");
            sendPrefixed(sender, config.message("invalid_player_name", "<#E8929B>Nama pemain tidak valid.</#E8929B>"));
            return;
        }
        if (!canUseTpaShortcut(sender, targetName)) {
            return;
        }
        playSound(sender, "success");
        executePlayerCommand(sender, "tpa " + targetName);
    }

    private boolean canUseTpaShortcut(Player sender, String targetName) {
        if (sender.hasPermission("celestiaui.admin")) {
            return true;
        }
        Player onlineTarget = Bukkit.getPlayerExact(targetName);
        if (onlineTarget != null && !dataStore.isTpaShortcutAllowed(onlineTarget)) {
            playSound(sender, "deny");
            sendPrefixed(sender, config.message("tpa_shortcut_disabled",
                            "<#C9BC9C>Pemain <bold>{target}</bold> menonaktifkan pintasan TPA dari profil.</#C9BC9C>")
                    .replace("{target}", onlineTarget.getName()));
            return false;
        }
        return true;
    }

    public void submitAddWaypoint(Player player, String rawName) {
        int max = config.maxPersonalWaypoints();
        int maxLen = config.waypointMaxNameLength();
        List<PersonalWaypoint> current = dataStore.getWaypoints(player);
        if (current.size() >= max) {
            playSound(player, "deny");
            sendPrefixed(player, config.message("waypoint_limit",
                            "<#C9BC9C>Titik lokasi pribadi sudah mencapai batas ({max}).</#C9BC9C>")
                    .replace("{max}", String.valueOf(max)));
            return;
        }
        String name = InputValidator.sanitizeWaypointName(rawName, maxLen);
        if (name == null) {
            playSound(player, "deny");
            sendPrefixed(player, config.message("waypoint_invalid_name",
                            "<#E8929B>Nama lokasi tidak valid (1-{max} karakter).</#E8929B>")
                    .replace("{max}", String.valueOf(maxLen)));
            return;
        }
        Location loc = player.getLocation();
        String world = loc.getWorld() == null ? "world" : loc.getWorld().getName();
        PersonalWaypoint wp = new PersonalWaypoint(name, world, loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        current.add(wp);
        dataStore.saveWaypoints(player, current);
        playSound(player, "success");
        sendPrefixed(player, config.message("waypoint_saved",
                        "<#48C76E>Titik lokasi <bold>{name}</bold> disimpan di X {x}, Y {y}, Z {z}.</#48C76E>")
                .replace("{name}", name)
                .replace("{x}", String.valueOf(wp.x()))
                .replace("{y}", String.valueOf(wp.y()))
                .replace("{z}", String.valueOf(wp.z())));
    }

    public void deleteWaypoint(Player player, int index) {
        List<PersonalWaypoint> current = dataStore.getWaypoints(player);
        if (index < 0 || index >= current.size()) {
            return;
        }
        PersonalWaypoint removed = current.remove(index);
        dataStore.saveWaypoints(player, current);
        playSound(player, "toggle_off");
        sendPrefixed(player, config.message("waypoint_deleted",
                        "<#C9BC9C>Titik lokasi <bold>{name}</bold> dihapus.</#C9BC9C>")
                .replace("{name}", removed.name()));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                openMap(player);
            }
        }, 2L);
    }

    public void executePlayerCommand(Player player, String rawCommand) {
        String cleaned = InputValidator.sanitizeConfigCommand(rawCommand);
        if (cleaned.isEmpty()) {
            return;
        }
        playSound(player, "click");
        player.performCommand(cleaned);
    }

    public String resolveConfiguredUrl(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim()
                .replace("{squaremap_url}", config.squaremapUrl())
                .replace("{discord_url}", config.discordUrl())
                .replace("{store_url}", config.storeUrl());
    }

    public void sendBedrockLink(Player player, String url) {
        if (!InputValidator.isSafeHttpUrl(url)) {
            sendPrefixed(player, config.message("invalid_url", "<#E8929B>Tautan tidak valid.</#E8929B>"));
            return;
        }
        Component link = Component.text(url, NamedTextColor.AQUA, TextDecoration.UNDERLINED)
                .clickEvent(ClickEvent.openUrl(url));
        player.sendMessage(TextUtil.mm(config.chatPrefix())
                .append(Component.text("Buka tautan berikut: ", NamedTextColor.WHITE))
                .append(link));
    }

    public String formatShareCoords(Player player) {
        Location loc = player.getLocation();
        String world = loc.getWorld() == null ? "world" : loc.getWorld().getName();
        return config.message("share_coords_format",
                        "Koordinat saya: X {x}, Y {y}, Z {z} ({world}, menghadap {facing_full})")
                .replace("{x}", String.valueOf(loc.getBlockX()))
                .replace("{y}", String.valueOf(loc.getBlockY()))
                .replace("{z}", String.valueOf(loc.getBlockZ()))
                .replace("{world}", DirectionUtil.formatWorld(world))
                .replace("{facing}", DirectionUtil.shortFacing(loc.getYaw()))
                .replace("{facing_full}", DirectionUtil.fullFacing(loc.getYaw()));
    }

    public void sendPrefixed(Player player, String miniMessage) {
        player.sendMessage(TextUtil.mm(config.chatPrefix()).append(TextUtil.mm(miniMessage)));
    }

    public void playSound(Player player, String type) {
        if (player == null || !config.soundsEnabled() || !dataStore.isSoundEnabled(player)) {
            return;
        }
        String defKey;
        float defVol;
        float defPitch;
        switch (type) {
            case "open" -> {
                defKey = "minecraft:item.book.page_turn";
                defVol = 0.65f;
                defPitch = 1.05f;
            }
            case "success" -> {
                defKey = "minecraft:block.note_block.chime";
                defVol = 0.60f;
                defPitch = 1.35f;
            }
            case "deny" -> {
                defKey = "minecraft:entity.villager.no";
                defVol = 0.55f;
                defPitch = 1.00f;
            }
            case "toggle_on" -> {
                defKey = "minecraft:block.note_block.pling";
                defVol = 0.50f;
                defPitch = 1.40f;
            }
            case "toggle_off" -> {
                defKey = "minecraft:block.note_block.pling";
                defVol = 0.45f;
                defPitch = 0.85f;
            }
            default -> {
                defKey = "minecraft:ui.button.click";
                defVol = 0.45f;
                defPitch = 1.15f;
            }
        }
        SoundUtil.play(
                player,
                config.soundKey(type, defKey),
                config.soundVolume(type, defVol),
                config.soundPitch(type, defPitch)
        );
    }

    public boolean isBedrock(Player player) {
        return bedrock != null && bedrock.isAvailable() && bedrock.isBedrock(player);
    }
}
