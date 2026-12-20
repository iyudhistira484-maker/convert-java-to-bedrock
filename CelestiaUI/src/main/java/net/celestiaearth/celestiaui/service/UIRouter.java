package net.celestiaearth.celestiaui.service;

import net.celestiaearth.celestiaui.config.ConfigManager;
import net.celestiaearth.celestiaui.config.EarthRtpDestination;
import net.celestiaearth.celestiaui.config.GuideTopicConfig;
import net.celestiaearth.celestiaui.config.LeaderboardConfig;
import net.celestiaearth.celestiaui.config.MenuButtonConfig;
import net.celestiaearth.celestiaui.config.PersonalWaypoint;
import net.celestiaearth.celestiaui.config.RankTierConfig;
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
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.plugin.Plugin;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * Coordinates all CelestiaUI modules, routing Java players to Paper Dialog API
 * and Bedrock players to Floodgate forms. Contains zero inventory GUI code.
 */
public final class UIRouter {
    private final Plugin plugin;
    private final ConfigManager config;
    private final PlayerDataStore dataStore;
    private final CooldownManager cooldowns;
    private final CoordsBarTask coordsBarTask;
    private final HubTransferService hubTransfer;
    private final ReportService reportService;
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
            HubTransferService hubTransfer,
            BedrockBridge bedrock,
            PlaceholderBridge papi
    ) {
        this.plugin = plugin;
        this.config = config;
        this.dataStore = dataStore;
        this.cooldowns = cooldowns;
        this.coordsBarTask = coordsBarTask;
        this.hubTransfer = hubTransfer;
        this.reportService = new ReportService(plugin, config);
        this.bedrock = bedrock;
        this.papi = papi;
        this.javaRenderer = new JavaDialogRenderer(plugin, config, this);
        this.bedrockRenderer = new BedrockFormRenderer(config, bedrock, this);
    }

    public void shutdown() {
        reportService.shutdown();
    }

    public void updateHooks(BedrockBridge bedrock, PlaceholderBridge papi) {
        this.bedrock = bedrock;
        this.papi = papi;
        this.bedrockRenderer = new BedrockFormRenderer(config, bedrock, this);
    }

    public boolean checkModuleAndCooldown(Player player, String moduleKey) {
        if (!config.isModuleEnabled(moduleKey)) {
            sendPrefixed(player, config.message("module_disabled", "<#9A9184>Fitur ini sedang dinonaktifkan.</#9A9184>"));
            return false;
        }
        if (!cooldowns.tryAcquire(player.getUniqueId(), config.cooldownMs())) {
            sendPrefixed(player, config.message("cooldown", "<#9A9184>Tunggu sebentar sebelum membuka menu lagi.</#9A9184>"));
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
                            "<#9A9184>Profil <bold>{target}</bold> diatur menjadi privat.</#9A9184>")
                    .replace("{target}", name));
            return;
        }
        String fb = config.placeholderFallback();

        String rank = resolvePlayerRank(target);
        String tag = papi.resolve(target, config.profilePlaceholder("tag", "%deluxetags_tag%"), "").trim();
        String levelBadge = formatLevelBadge(papi.resolve(target, config.profilePlaceholder("level_badge", ""), ""));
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
                "<#82B088>Pengaturan pribadimu berhasil disimpan.</#82B088>"));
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
                    "<#9A9184>Titik lokasi pribadi sudah mencapai batas ({max}).</#9A9184>")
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
        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showManageWaypoints(viewer, current);
        } else {
            javaRenderer.showManageWaypoints(viewer, current);
        }
    }

    public void openGuide(Player viewer) {
        List<GuideTopicConfig> topics = config.guideTopics();
        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showGuideMenu(viewer, topics);
        } else {
            javaRenderer.showGuideMenu(viewer, topics);
        }
    }

    public void openEarthRtp(Player viewer) {
        openEarthRtp(viewer, 0);
    }

    public void openEarthRtp(Player viewer, int page) {
        List<EarthRtpDestination> dests = config.earthRtpDestinations();
        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showEarthRtp(viewer, dests);
        } else {
            javaRenderer.showEarthRtp(viewer, dests, page);
        }
    }

    /**
     * Checks LuckPerms temporary cooldown permission matching DeluxeMenus earthrtp.yml
     * (%luckperms_inherits_permission_<perm>% & %luckperms_inherited_expiry_time_<perm>%).
     * Returns empty string when ready.
     */
    public String earthRtpCooldownRemaining(Player player, EarthRtpDestination dest) {
        if (player == null || dest == null || !dest.isRtpAction()) {
            return "";
        }
        String perm = dest.cooldownPerm();
        if (perm == null || perm.isBlank() || !perm.matches("^[a-z0-9._-]+$")) {
            return "";
        }
        String inherits = papi.resolve(player, "%luckperms_inherits_permission_" + perm + "%", "")
                .trim().toLowerCase(Locale.ROOT);
        if (inherits.equals("yes") || inherits.equals("true")) {
            String expiry = papi.resolve(player, "%luckperms_inherited_expiry_time_" + perm + "%", "").trim();
            if (expiry.isEmpty() || expiry.startsWith("%") || expiry.equals("-")) {
                String dur = dest.cooldownDuration();
                return (dur == null || dur.isBlank()) ? "1m" : dur.trim();
            }
            return expiry;
        }
        return "";
    }

    public void executeEarthRtp(Player viewer, EarthRtpDestination dest) {
        if (viewer == null || !viewer.isOnline() || dest == null) {
            return;
        }
        if (!dest.isRtpAction()) {
            executeSimpleAction(viewer, dest.actionType(), dest.command());
            return;
        }
        String loc = dest.location() == null ? "" : dest.location().trim();
        if (!InputValidator.isSafeMenuId(loc)) {
            playSound(viewer, "deny");
            sendPrefixed(viewer, "<#C98270>Lokasi Earth RTP tidak valid.</#C98270>");
            return;
        }
        String remaining = earthRtpCooldownRemaining(viewer, dest);
        if (!remaining.isEmpty()) {
            playSound(viewer, "deny");
            String msg = config.string("earth_rtp.cooldown_message",
                            "<#C98270>Cooldown <bold>{label}</bold> masih aktif ({remaining}).</#C98270>")
                    .replace("{label}", TextUtil.escapeTags(TextUtil.plain(dest.label())))
                    .replace("{remaining}", TextUtil.escapeTags(remaining));
            sendPrefixed(viewer, msg);
            return;
        }
        executePlayerCommand(viewer, "betterrtp location " + loc);
        String perm = dest.cooldownPerm() == null ? "" : dest.cooldownPerm().trim();
        String dur = dest.cooldownDuration() == null ? "1m" : dest.cooldownDuration().trim();
        if (!dur.matches("^[0-9]{1,4}[smhdw]$")) {
            dur = "1m";
        }
        if (!perm.isEmpty() && perm.matches("^[a-z0-9._-]+$")
                && Bukkit.getPluginManager().isPluginEnabled("LuckPerms")) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                    "lp user " + viewer.getUniqueId() + " permission settemp " + perm + " true " + dur);
        }
    }

    public void openGuideTopic(Player viewer, int index) {
        List<GuideTopicConfig> topics = config.guideTopics();
        if (index < 0 || index >= topics.size()) {
            openGuide(viewer);
            return;
        }
        playSound(viewer, "open");
        GuideTopicConfig topic = topics.get(index);
        if (isBedrock(viewer)) {
            bedrockRenderer.showGuideTopic(viewer, topic);
        } else {
            javaRenderer.showGuideTopic(viewer, topic);
        }
    }

    public void openTeleportHub(Player viewer) {
        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showTeleportHub(viewer);
        } else {
            javaRenderer.showTeleportHub(viewer);
        }
    }

    public void openTpaPlayerList(Player viewer, int page) {
        boolean isAdmin = viewer.hasPermission("celestiaui.admin");
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getUniqueId().equals(viewer.getUniqueId())
                    || p.hasMetadata("NPC")
                    || !viewer.canSee(p)) {
                continue;
            }
            if (!isAdmin && !dataStore.isTpaShortcutAllowed(p)) {
                continue;
            }
            names.add(p.getName());
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);

        int perPage = config.teleportPlayersPerPage();
        if (isBedrock(viewer)) {
            perPage = Math.min(perPage, 5);
        } else if (config.useUiSpriteIcons() && config.javaCanvasUi()) {
            perPage = Math.min(perPage, 6);
        }
        int totalPages = Math.max(1, (names.size() + perPage - 1) / perPage);
        int clampedPage = Math.max(0, Math.min(page, totalPages - 1));
        int from = clampedPage * perPage;
        int to = Math.min(names.size(), from + perPage);
        List<String> slice = from < to ? names.subList(from, to) : List.of();

        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showTpaPlayerList(viewer, slice, clampedPage, totalPages, names.size());
        } else {
            javaRenderer.showTpaPlayerList(viewer, slice, clampedPage, totalPages, names.size());
        }
    }

    public void openTpaDirect(Player viewer, String rawTarget) {
        if (!InputValidator.isSafeCommandTarget(rawTarget)) {
            playSound(viewer, "deny");
            sendPrefixed(viewer, config.message("invalid_player_name", "<#C98270>Nama pemain tidak valid.</#C98270>"));
            return;
        }
        Player target = Bukkit.getPlayerExact(rawTarget);
        if (target == null || !target.isOnline() || target.hasMetadata("NPC") || !viewer.canSee(target)) {
            playSound(viewer, "deny");
            sendPrefixed(viewer, config.message("player_not_online",
                            "<#C98270>Pemain <bold>{target}</bold> sedang tidak online.</#C98270>")
                    .replace("{target}", TextUtil.escapeTags(rawTarget)));
            return;
        }
        if (target.getUniqueId().equals(viewer.getUniqueId())) {
            playSound(viewer, "deny");
            sendPrefixed(viewer, config.message("tpa_self",
                    "<#9A9184>Kamu tidak bisa mengirim TPA ke dirimu sendiri.</#9A9184>"));
            return;
        }
        if (!canUseTpaShortcut(viewer, target.getName())) {
            return;
        }
        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showTpaConfirm(viewer, target.getName());
        } else {
            javaRenderer.showTpaConfirm(viewer, target.getName());
        }
    }

    public void openReportForm(Player viewer, boolean bugMode, String rawTarget) {
        if (!viewer.hasPermission("celestiaui.admin")) {
            long waitSec = reportService.remainingCooldownSeconds(viewer.getUniqueId());
            if (waitSec > 0L) {
                playSound(viewer, "deny");
                sendPrefixed(viewer, config.message("report_cooldown",
                                "<#9A9184>Tunggu <bold>{seconds} detik</bold> sebelum mengirim laporan lagi.</#9A9184>")
                        .replace("{seconds}", String.valueOf(waitSec)));
                return;
            }
        }
        List<String> categories = config.reportCategories();
        int defaultIdx = 0;
        if (bugMode) {
            for (int i = 0; i < categories.size(); i++) {
                if (categories.get(i).toLowerCase(Locale.ROOT).contains("bug")) {
                    defaultIdx = i;
                    break;
                }
            }
        }
        String safeTarget = InputValidator.sanitizeOptionalText(rawTarget, 48);
        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showReportForm(viewer, categories, defaultIdx, safeTarget);
        } else {
            javaRenderer.showReportDialog(viewer, categories, defaultIdx, safeTarget);
        }
    }

    public void submitReport(Player reporter, int categoryIndex, String rawTarget, String rawDetail) {
        if (!reporter.hasPermission("celestiaui.admin")) {
            long waitSec = reportService.remainingCooldownSeconds(reporter.getUniqueId());
            if (waitSec > 0L) {
                playSound(reporter, "deny");
                sendPrefixed(reporter, config.message("report_cooldown",
                                "<#9A9184>Tunggu <bold>{seconds} detik</bold> sebelum mengirim laporan lagi.</#9A9184>")
                        .replace("{seconds}", String.valueOf(waitSec)));
                return;
            }
        }
        int minLen = config.reportMinDetailLength();
        int maxLen = config.reportMaxDetailLength();
        String detail = InputValidator.sanitizeMessage(rawDetail, maxLen);
        if (detail == null || detail.length() < minLen) {
            playSound(reporter, "deny");
            sendPrefixed(reporter, config.message("report_invalid_detail",
                            "<#C98270>Detail laporan minimal {min} dan maksimal {max} karakter.</#C98270>")
                    .replace("{min}", String.valueOf(minLen))
                    .replace("{max}", String.valueOf(maxLen)));
            return;
        }
        String target = InputValidator.sanitizeOptionalText(rawTarget, 48);
        List<String> categories = config.reportCategories();
        int idx = (categoryIndex >= 0 && categoryIndex < categories.size()) ? categoryIndex : 0;
        String category = InputValidator.sanitizeOptionalText(categories.get(idx), 40);
        if (category.isEmpty()) {
            category = "Lainnya";
        }

        reportService.recordSubmission(reporter.getUniqueId());
        String reportId = reportService.nextReportId();
        String displayTarget = target.isEmpty() ? "-" : target;

        Component staffAlert = TextUtil.mm(config.chatPrefix()).append(TextUtil.mm(
                "<#C98270><bold>[LAPORAN <id>]</bold></#C98270> "
                        + "<#F3EFE8><reporter></#F3EFE8> <#9A9184>(</#9A9184><#89A8C2><category></#89A8C2><#9A9184>)</#9A9184> "
                        + "<#9A9184>→</#9A9184> <#F3EFE8><target></#F3EFE8><#9A9184>:</#9A9184> <#F3EFE8><detail></#F3EFE8>",
                Placeholder.unparsed("id", reportId),
                Placeholder.unparsed("reporter", reporter.getName()),
                Placeholder.unparsed("category", category),
                Placeholder.unparsed("target", displayTarget),
                Placeholder.unparsed("detail", detail)
        ));
        for (Player staff : Bukkit.getOnlinePlayers()) {
            if (staff.hasPermission("celestiaui.report.notify") || staff.hasPermission("celestiaui.admin")) {
                staff.sendMessage(staffAlert);
                playSound(staff, "toggle_on");
            }
        }
        plugin.getLogger().info("[Laporan " + reportId + "] " + reporter.getName()
                + " (" + category + ") -> " + displayTarget + ": " + detail);

        reportService.dispatchAsync(reportId, reporter, category, displayTarget, detail);

        playSound(reporter, "success");
        sendPrefixed(reporter, config.message("report_submitted",
                        "<#82B088>Laporan <bold>{id}</bold> berhasil dikirim ke staf. Terima kasih!</#82B088>")
                .replace("{id}", reportId));
    }

    public void openTop(Player viewer, int boardIndex) {
        List<LeaderboardConfig> boards = config.leaderboards();
        if (boards.isEmpty()) {
            sendPrefixed(viewer, config.message("top_empty",
                    "<#9A9184>Belum ada papan peringkat yang dikonfigurasi.</#9A9184>"));
            return;
        }
        int clamped = Math.max(0, Math.min(boardIndex, boards.size() - 1));
        LeaderboardConfig board = boards.get(clamped);
        String fb = config.placeholderFallback();

        List<LeaderboardSnapshot.Row> rows = new ArrayList<>(board.entries());
        boolean hasAnyData = false;
        for (int rank = 1; rank <= board.entries(); rank++) {
            String rStr = String.valueOf(rank);
            String name = board.namePlaceholder().isBlank()
                    ? fb
                    : papi.resolve(viewer, board.namePlaceholder().replace("{rank}", rStr), fb);
            String value = board.valuePlaceholder().isBlank()
                    ? fb
                    : papi.resolve(viewer, board.valuePlaceholder().replace("{rank}", rStr), fb);
            if (!isBlankOrFallback(name, fb) && !name.equals("---")) {
                hasAnyData = true;
            }
            rows.add(new LeaderboardSnapshot.Row(rank, name, value));
        }
        String selfRank = board.selfRankPlaceholder().isBlank()
                ? fb
                : papi.resolve(viewer, board.selfRankPlaceholder(), fb);
        String selfValue = board.selfValuePlaceholder().isBlank()
                ? fb
                : papi.resolve(viewer, board.selfValuePlaceholder(), fb);

        LeaderboardSnapshot snapshot = new LeaderboardSnapshot(board, rows, selfRank, selfValue, hasAnyData);
        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showTop(viewer, snapshot, boards, clamped);
        } else {
            javaRenderer.showTop(viewer, snapshot, boards, clamped);
        }
    }

    private static boolean isBlankOrFallback(String val, String fb) {
        if (val == null) {
            return true;
        }
        String plain = TextUtil.plain(val).trim();
        return plain.isEmpty() || plain.equals(fb) || plain.equals("-");
    }

    public void openRanks(Player viewer) {
        String currentRank = resolvePlayerRank(viewer);
        List<RankTierConfig> tiers = config.rankTiers();
        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showRanks(viewer, currentRank, tiers);
        } else {
            javaRenderer.showRanks(viewer, currentRank, tiers);
        }
    }

    public void openRankDetail(Player viewer, int index) {
        List<RankTierConfig> tiers = config.rankTiers();
        if (index < 0 || index >= tiers.size()) {
            openRanks(viewer);
            return;
        }
        String currentRank = resolvePlayerRank(viewer);
        playSound(viewer, "open");
        if (isBedrock(viewer)) {
            bedrockRenderer.showRankDetail(viewer, currentRank, tiers.get(index));
        } else {
            javaRenderer.showRankDetail(viewer, currentRank, tiers.get(index));
        }
    }

    private String resolvePlayerRank(OfflinePlayer target) {
        String fb = config.placeholderFallback();
        String rank = papi.resolve(target, config.profilePlaceholder("rank_prefix", "%luckperms_prefix%"), "").trim();
        if (TextUtil.plain(rank).isBlank()) {
            rank = papi.resolve(target, config.profilePlaceholder("rank_fallback", "%luckperms_primary_group_name%"), fb).trim();
        }
        return rank;
    }

    private static String formatLevelBadge(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        String plain = TextUtil.plain(TextUtil.fromExternal(trimmed)).trim();
        if (plain.isEmpty() || plain.equals("-") || plain.equalsIgnoreCase("none") || plain.equalsIgnoreCase("null")) {
            return "";
        }
        if (plain.matches("^\\d+$")) {
            return "Lv. " + plain;
        }
        return trimmed;
    }

    public void toggleCoords(Player viewer) {
        boolean next = !coordsBarTask.isEnabled(viewer.getUniqueId());
        coordsBarTask.setEnabled(viewer.getUniqueId(), next);
        dataStore.setCoordsEnabled(viewer, next);
        if (next) {
            playSound(viewer, "toggle_on");
            sendPrefixed(viewer, config.message("coords_enabled", "<#82B088>Bilah koordinat dinyalakan.</#82B088>"));
        } else {
            viewer.sendActionBar(Component.empty());
            playSound(viewer, "toggle_off");
            sendPrefixed(viewer, config.message("coords_disabled", "<#9A9184>Bilah koordinat dimatikan.</#9A9184>"));
        }
    }

    public void handleButton(Player viewer, MenuButtonConfig btn, ProfileSnapshot snap) {
        String type = btn.actionType().toLowerCase();
        String targetName = snap == null ? "" : snap.name();

        switch (type) {
            case "open_module" -> openModuleByName(viewer, btn.command());
            case "open_url" -> sendBedrockLink(viewer, resolveConfiguredUrl(btn.command()));
            case "dm_open" -> openDeluxeMenu(viewer, btn.command());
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
                    sendPrefixed(viewer, config.message("invalid_player_name", "<#C98270>Nama pemain tidak valid.</#C98270>"));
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
                    sendPrefixed(viewer, config.message("invalid_player_name", "<#C98270>Nama pemain tidak valid.</#C98270>"));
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
                    sendPrefixed(viewer, config.message("invalid_player_name", "<#C98270>Nama pemain tidak valid.</#C98270>"));
                }
            }
            default -> {
                String cmd = btn.command();
                if (snap != null) {
                    if (cmd.contains("{team_or_empty}") && snap.teamToken().isEmpty()) {
                        sendPrefixed(viewer, config.message("no_team_found",
                                "<#9A9184>Pemain <bold>{target}</bold> belum tergabung dalam tim.</#9A9184>")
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

    public void executeSimpleAction(Player viewer, String actionType, String actionValue) {
        if (actionType == null || actionValue == null) {
            return;
        }
        String type = actionType.trim().toLowerCase(Locale.ROOT);
        switch (type) {
            case "open_module" -> openModuleByName(viewer, actionValue);
            case "open_url" -> sendBedrockLink(viewer, resolveConfiguredUrl(actionValue));
            case "dm_open" -> openDeluxeMenu(viewer, actionValue);
            case "run" -> executePlayerCommand(viewer, actionValue);
            default -> {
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
            case "guide" -> {
                if (config.isModuleEnabled("guide") && viewer.hasPermission("celestiaui.guide")) openGuide(viewer);
            }
            case "teleport", "tpa" -> {
                if (config.isModuleEnabled("teleport") && viewer.hasPermission("celestiaui.teleport")) openTeleportHub(viewer);
            }
            case "report" -> {
                if (config.isModuleEnabled("report") && viewer.hasPermission("celestiaui.report")) openReportForm(viewer, false, "");
            }
            case "bug" -> {
                if (config.isModuleEnabled("report") && viewer.hasPermission("celestiaui.report")) openReportForm(viewer, true, "");
            }
            case "top", "leaderboard" -> {
                if (config.isModuleEnabled("top") && viewer.hasPermission("celestiaui.top")) openTop(viewer, 0);
            }
            case "rank", "ranks" -> {
                if (config.isModuleEnabled("rank") && viewer.hasPermission("celestiaui.rank")) openRanks(viewer);
            }
            case "earthrtp", "earth_rtp" -> {
                if (config.isModuleEnabled("earth_rtp") && viewer.hasPermission("celestiaui.earthrtp")) openEarthRtp(viewer);
            }
            case "hub", "lobby" -> openHubConfirm(viewer);
            default -> {
            }
        }
    }

    public void openHubConfirm(Player viewer) {
        if (viewer == null || !viewer.isOnline()) {
            return;
        }
        if (!config.hubEnabled()) {
            playSound(viewer, "deny");
            sendPrefixed(viewer, config.message("module_disabled", "<#9A9184>Fitur ini sedang dinonaktifkan.</#9A9184>"));
            return;
        }
        playSound(viewer, "open");
        int combatSecs = hubTransfer.remainingCombatSeconds(viewer);
        String target = config.hubServer();
        if (bedrock.isBedrock(viewer)) {
            bedrockRenderer.showHubConfirm(viewer, target, combatSecs);
        } else {
            javaRenderer.showHubConfirm(viewer, target, combatSecs);
        }
    }

    public void submitHubTransfer(Player viewer) {
        if (viewer == null || !viewer.isOnline()) {
            return;
        }
        hubTransfer.connectHub(viewer);
    }

    public void handleAgreeRules(Player player) {
        boolean first = !dataStore.hasAgreedRules(player);
        dataStore.markAgreedRules(player);
        if (first) {
            playSound(player, "success");
            sendPrefixed(player, config.string("rules.agree_message",
                    "<#82B088>Terima kasih telah menyetujui aturan server.</#82B088>"));
            String consoleCmd = InputValidator.sanitizeConfigCommand(
                    config.string("rules.agree_console_command_once", ""));
            if (!consoleCmd.isEmpty() && InputValidator.isSafeCommandTarget(player.getName())) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), consoleCmd.replace("{player}", player.getName()));
            }
        } else {
            sendPrefixed(player, config.string("rules.already_agreed_message",
                    "<#9A9184>Kamu sudah menyetujui aturan server sebelumnya.</#9A9184>"));
        }
    }

    public void submitPay(Player sender, String targetName, String rawAmount) {
        if (!InputValidator.isSafeCommandTarget(targetName)) {
            sendPrefixed(sender, config.message("invalid_player_name", "<#C98270>Nama pemain tidak valid.</#C98270>"));
            return;
        }
        BigDecimal min = config.payMinAmount();
        BigDecimal max = config.payMaxAmount();
        BigDecimal parsed = InputValidator.parsePayAmount(rawAmount, min, max, config.payMaxDecimals());
        if (parsed == null) {
            playSound(sender, "deny");
            sendPrefixed(sender, config.message("invalid_amount",
                            "<#C98270>Nominal tidak valid. Masukkan angka positif antara {min} dan {max}.</#C98270>")
                    .replace("{min}", InputValidator.formatPlainAmount(min))
                    .replace("{max}", InputValidator.formatPlainAmount(max)));
            return;
        }
        executePlayerCommand(sender, "pay " + targetName + " " + InputValidator.formatPlainAmount(parsed));
    }

    public void submitMessage(Player sender, String targetName, String rawMessage) {
        if (!InputValidator.isSafeCommandTarget(targetName)) {
            sendPrefixed(sender, config.message("invalid_player_name", "<#C98270>Nama pemain tidak valid.</#C98270>"));
            return;
        }
        int maxLen = config.messageMaxLength();
        String sanitized = InputValidator.sanitizeMessage(rawMessage, maxLen);
        if (sanitized == null) {
            playSound(sender, "deny");
            sendPrefixed(sender, config.message("invalid_message",
                            "<#C98270>Pesan tidak boleh kosong dan maksimal {max} karakter.</#C98270>")
                    .replace("{max}", String.valueOf(maxLen)));
            return;
        }
        executePlayerCommand(sender, "msg " + targetName + " " + sanitized);
    }

    public void submitTpa(Player sender, String targetName) {
        if (!InputValidator.isSafeCommandTarget(targetName)) {
            playSound(sender, "deny");
            sendPrefixed(sender, config.message("invalid_player_name", "<#C98270>Nama pemain tidak valid.</#C98270>"));
            return;
        }
        if (!canUseTpaShortcut(sender, targetName)) {
            return;
        }
        playSound(sender, "success");
        executePlayerCommand(sender, "tpa " + targetName, false);
    }

    private boolean canUseTpaShortcut(Player sender, String targetName) {
        if (sender.hasPermission("celestiaui.admin")) {
            return true;
        }
        Player onlineTarget = Bukkit.getPlayerExact(targetName);
        if (onlineTarget != null && !dataStore.isTpaShortcutAllowed(onlineTarget)) {
            playSound(sender, "deny");
            sendPrefixed(sender, config.message("tpa_shortcut_disabled",
                            "<#9A9184>Pemain <bold>{target}</bold> menonaktifkan pintasan TPA dari profil.</#9A9184>")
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
                            "<#9A9184>Titik lokasi pribadi sudah mencapai batas ({max}).</#9A9184>")
                    .replace("{max}", String.valueOf(max)));
            return;
        }
        String name = InputValidator.sanitizeWaypointName(rawName, maxLen);
        if (name == null) {
            playSound(player, "deny");
            sendPrefixed(player, config.message("waypoint_invalid_name",
                            "<#C98270>Nama lokasi tidak valid (1-{max} karakter).</#C98270>")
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
                        "<#82B088>Titik lokasi <bold>{name}</bold> disimpan di X {x}, Y {y}, Z {z}.</#82B088>")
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
                        "<#9A9184>Titik lokasi <bold>{name}</bold> dihapus.</#9A9184>")
                .replace("{name}", removed.name()));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                openMap(player);
            }
        }, 2L);
    }

    public void executePlayerCommand(Player player, String rawCommand) {
        executePlayerCommand(player, rawCommand, true);
    }

    public void executePlayerCommand(Player player, String rawCommand, boolean playClickSound) {
        String cleaned = InputValidator.sanitizeConfigCommand(rawCommand);
        if (cleaned.isEmpty()) {
            return;
        }
        if (playClickSound) {
            playSound(player, "click");
        }
        // Fire PlayerCommandPreprocessEvent first so DeluxeMenus open_command listeners
        // (e.g. /jobs, /rtp, /warps, /teams, /kits, /rewards, /coinshop) and command blockers
        // intercept the command just like when a player types it in chat.
        // Paper's player.performCommand skips PlayerCommandPreprocessEvent directly.
        PlayerCommandPreprocessEvent event = new PlayerCommandPreprocessEvent(
                player, "/" + cleaned, new HashSet<>(Bukkit.getOnlinePlayers()));
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            return;
        }
        String finalCmd = InputValidator.sanitizeConfigCommand(event.getMessage());
        if (!finalCmd.isEmpty()) {
            player.performCommand(finalCmd);
        }
    }

    /**
     * Opens a specific DeluxeMenus menu by its configured ID (strictly alphanumeric/_/-),
     * falling back to running the ID as a player command if DeluxeMenus is absent.
     */
    public void openDeluxeMenu(Player player, String rawMenuId) {
        if (rawMenuId == null || !InputValidator.isSafeMenuId(rawMenuId)) {
            return;
        }
        String menuId = rawMenuId.trim();
        playSound(player, "click");
        if (Bukkit.getPluginManager().isPluginEnabled("DeluxeMenus")) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "dm open " + menuId + " " + player.getName());
        } else {
            executePlayerCommand(player, menuId, false);
        }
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
            sendPrefixed(player, config.message("invalid_url", "<#C98270>Tautan tidak valid.</#C98270>"));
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
