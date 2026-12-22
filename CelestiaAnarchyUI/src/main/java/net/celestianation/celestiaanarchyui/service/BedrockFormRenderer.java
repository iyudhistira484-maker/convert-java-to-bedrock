package net.celestianation.celestiaanarchyui.service;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.celestianation.celestiaanarchyui.config.AnarchyConfig;
import net.celestianation.celestiaanarchyui.hook.BedrockBridge;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Bedrock Cumulus SimpleForm renderer matching ui/server_form.json v35 (1:1 parity with Java RP v1.9.4):
 *   §c§a§u§m (Main /menu)  : 0..3 primary, 4..5 compact, 6..9 rail, 10 hub, 11 header INFO button
 *   §c§a§u§s (Spawn)       : 0 spawn, 1 afk, 2 openWarps(SPAWN), 3 rtp, 4 back
 *   §c§a§u§w (Warps)       : 0..7 compact warps, 8 full-width OVERWORLD, 9 context-aware back
 *   §c§a§u§t (Team)        : baked team_strip + live right badge + 0..3 DonutCore Team actions, 4 back
 *   §c§a§u§p (Profil)      : calibrated 3D skin + left HP/LVL/Food/Mob/Dunia/Status (slot 5) + SULTAN-FINAL badge + baked seam + 0..3 actions, 4 back
 *   §c§a§u§u (Utilitas)    : 0..7 DonutCore modules (WARPS -> UTIL), 8 full-width TPA & TELEPORT card, 9 back
 *   §c§a§u§h (Pindah Hub)  : baked hub_banner + 0 confirm hub, 1 batal, 2 back
 *   §c§a§u§i (Info/Fitur)  : baked info_strip + 0..5 quick actions (nv, discord, media, rules, worth, billford), 6 back
 *   §c§a§u§a (TPA Menu)    : baked tpa_strip + live #form_text + 0..8 actions, 9 back
 *   §c§a§u§q (TPA Popup)   : baked tpapop_banner + live #form_text + 0 accept, 1 deny, 2 menu TPA, 3 auto-accept
 */
public final class BedrockFormRenderer {
    private final CelestiaAnarchyUIPlugin plugin;
    private final BedrockBridge bridge;
    private final ActionDispatcher actions;

    public BedrockFormRenderer(CelestiaAnarchyUIPlugin plugin, BedrockBridge bridge, ActionDispatcher actions) {
        this.plugin = plugin;
        this.bridge = bridge;
        this.actions = actions;
    }

    public boolean openMain(Player player) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        List<BedrockBridge.FormButtonSpec> buttons = new ArrayList<>();
        List<Runnable> handlers = new ArrayList<>();

        String[][] cards = {
                {"auction", "AUCTION (/ah)", "textures/ui/celestiaanarchy/card_auction"},
                {"orders",  "ORDERS (/order)", "textures/ui/celestiaanarchy/card_orders"},
                {"bounty",  "BOUNTY (/bounty)", "textures/ui/celestiaanarchy/card_bounty"},
                {"duels",   "DUELS (/duel)", "textures/ui/celestiaanarchy/card_duels"},
                {"shards",  "SHARDS (/shard shop)", "textures/ui/celestiaanarchy/card_shards"},
                {"rtp",     "RTP (/rtp)", "textures/ui/celestiaanarchy/card_rtp"},
        };
        for (String[] c : cards) {
            final String id = c[0];
            buttons.add(new BedrockBridge.FormButtonSpec(c[1], c[2]));
            handlers.add(() -> actions.runCommand(player, id));
        }

        // 6..9 left rail — ALL open dedicated sub-pages!
        buttons.add(new BedrockBridge.FormButtonSpec("SPAWN", "textures/ui/celestiaanarchy/rail_spawn"));
        handlers.add(() -> openSpawn(player));

        buttons.add(new BedrockBridge.FormButtonSpec("TEAM", "textures/ui/celestiaanarchy/rail_team"));
        handlers.add(() -> openTeam(player));

        buttons.add(new BedrockBridge.FormButtonSpec("PROFIL", "textures/ui/celestiaanarchy/rail_profil"));
        handlers.add(() -> openProfile(player));

        buttons.add(new BedrockBridge.FormButtonSpec("UTILITAS", "textures/ui/celestiaanarchy/rail_util"));
        handlers.add(() -> openUtil(player));

        // 10 Hub exit confirmation page
        buttons.add(new BedrockBridge.FormButtonSpec("KE HUB", "textures/ui/celestiaanarchy/rail_hub"));
        handlers.add(() -> openHub(player));

        // 11 Header INFO button (matches Java /menu & Preview 1:1!)
        buttons.add(new BedrockBridge.FormButtonSpec("INFO", "textures/ui/celestiaanarchy/btn_info"));
        handlers.add(() -> openRules(player));

        String footer = PlayerSnapshot.applyLegacy(plugin, player, cfg.liveStatusFormat());
        return bridge.sendSimpleForm(player, cfg.bedrockMainTag() + cfg.title(), footer, buttons, idx -> {
            if (idx >= 0 && idx < handlers.size()) {
                handlers.get(idx).run();
            }
        });
    }

    public boolean openUtil(Player player) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        List<BedrockBridge.FormButtonSpec> buttons = new ArrayList<>();
        List<Runnable> handlers = new ArrayList<>();

        String[][] utils = {
                {"shop",     "SHOP",        "textures/ui/celestiaanarchy/util_shop"},
                {"sell",     "SELL",        "textures/ui/celestiaanarchy/util_sell"},
                {"crates",   "CRATES",      "textures/ui/celestiaanarchy/util_crates"},
                {"home",     "HOMES",       "textures/ui/celestiaanarchy/util_home"},
                {"warp",     "WARPS",       "textures/ui/celestiaanarchy/util_warp"},
                {"ec",       "ENDERCHEST",  "textures/ui/celestiaanarchy/util_ec"},
                {"lb",       "LEADERBOARD", "textures/ui/celestiaanarchy/util_lb"},
                {"settings", "SETTINGS",    "textures/ui/celestiaanarchy/util_settings"},
        };
        for (String[] u : utils) {
            final String id = u[0];
            buttons.add(new BedrockBridge.FormButtonSpec(u[1], u[2]));
            if ("warp".equals(id)) {
                handlers.add(() -> openWarps(player, AnarchyUiService.WarpReturn.UTIL));
            } else {
                handlers.add(() -> actions.runCommand(player, id));
            }
        }
        // 8 full-width TPA & TELEPORT REQUEST card (v35)
        buttons.add(new BedrockBridge.FormButtonSpec("TPA & TELEPORT", "textures/ui/celestiaanarchy/util_tpa"));
        handlers.add(() -> openTpaMenu(player));

        // 9 back button (moved 8 -> 9 in Bedrock RP v35)
        buttons.add(new BedrockBridge.FormButtonSpec("KEMBALI", "textures/ui/celestiaanarchy/btn_back"));
        handlers.add(() -> openMain(player));

        if (cfg.tpaEnabled()) {
            TpaTracker.PendingRequest incoming = plugin.tpaTracker().latestIncoming(player.getUniqueId());
            if (incoming != null) {
                player.sendActionBar(Component.text("TPA menunggu dari ", NamedTextColor.GRAY)
                        .append(Component.text(incoming.senderName(), NamedTextColor.AQUA))
                        .append(Component.text(" — tap kartu TPA di bawah!", NamedTextColor.GRAY)));
            }
        }

        return bridge.sendSimpleForm(player, cfg.bedrockUtilTag() + "UTILITAS & FITUR", "", buttons, idx -> {
            if (idx >= 0 && idx < handlers.size()) {
                handlers.get(idx).run();
            }
        });
    }

    public boolean openProfile(Player player) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        PlayerSnapshot.RankBadge badge = PlayerSnapshot.resolveRankBadge(plugin, player);
        String pTeam = PlayerSnapshot.resolveTeam(plugin, player);
        String pBal = PlayerSnapshot.resolveBalance(plugin, player);
        String pShards = PlayerSnapshot.resolveShards(plugin, player);
        int kills = player.getStatistic(Statistic.PLAYER_KILLS);
        int deaths = player.getStatistic(Statistic.DEATHS);
        String kdr = deaths <= 0 ? String.format(Locale.US, "%.2f", (double) kills)
                : String.format(Locale.US, "%.2f", (double) kills / deaths);
        int playHours = Math.max(0, player.getStatistic(Statistic.PLAY_ONE_MINUTE) / (20 * 3600));
        int ping = Math.max(0, player.getPing());
        int online = Bukkit.getOnlinePlayers().size();
        int combatSecs = plugin.combatTracker().remainingSeconds(player.getUniqueId());
        String combatStr = combatSecs > 0 ? "§dCOMBAT (" + combatSecs + "s)" : "§bAMAN";

        // SULTAN-FINAL rank glyph (U+E770..E77D from Bedrock font/glyph_E7.png) with §r§f reset so colors stay authentic
        String badgeTok = badge.glyph() != 0 ? "§r§f" + badge.glyph() : "§f" + badge.fallbackText();
        // Right stat_box (#form_text, 6 lines; line 1 is single space matching baked solid seam line at y=60 @ 2x!)
        String body = "§b§l" + player.getName() + "  " + badgeTok + "  §8•  §7Team: §f" + pTeam + "\n"
                + " \n"
                + "§7Saldo: §b$" + pBal + "   §8•   §7Shards: §d" + pShards + "\n"
                + "§7Kills: §f" + kills + "   §8•   §7Deaths: §f" + deaths + "  §8(§dKDR " + kdr + "§8)\n"
                + "§7Ping: §b" + ping + "ms   §8•   §7Online: §f" + online + "   §8•   §b" + playHours + " jam\n"
                + "§7Status: " + combatStr;

        // Left portrait_card live survival info (slot 5 — read-only label in Bedrock RP v34, never rendered as button)
        int hp = (int) Math.round(Math.max(0.0, player.getHealth()));
        AttributeInstance maxHpAttr = player.getAttribute(Attribute.MAX_HEALTH);
        int maxHp = maxHpAttr != null ? (int) Math.round(Math.max(1.0, maxHpAttr.getValue())) : 20;
        String lvlStr = compactInt(Math.max(0, player.getLevel()));
        String foodStr = String.valueOf(Math.max(0, player.getFoodLevel()));
        String mobStr = compactInt(Math.max(0, player.getStatistic(Statistic.MOB_KILLS)));
        World world = player.getWorld();
        String worldName = switch (world.getEnvironment()) {
            case NORMAL -> "§aOverworld";
            case NETHER -> "§cNether";
            case THE_END -> "§dThe End";
            default -> "§f" + (world.getName().length() > 10 ? world.getName().substring(0, 10) : world.getName());
        };
        String leftStats = "§7HP §c" + hp + "/" + maxHp + " §8• §7LVL §e" + lvlStr + "\n"
                + "§7Food §6" + foodStr + " §8• §7Mob §b" + mobStr + "\n"
                + "§7Dunia: " + worldName + "\n"
                + combatStr;

        List<BedrockBridge.FormButtonSpec> buttons = List.of(
                new BedrockBridge.FormButtonSpec("SETTINGS", "textures/ui/celestiaanarchy/prof_settings"),
                new BedrockBridge.FormButtonSpec("STATS ASLI", "textures/ui/celestiaanarchy/prof_stats"),
                new BedrockBridge.FormButtonSpec("LEADERBOARD", "textures/ui/celestiaanarchy/prof_lb"),
                new BedrockBridge.FormButtonSpec("TEAM", "textures/ui/celestiaanarchy/prof_team"),
                new BedrockBridge.FormButtonSpec("KEMBALI", "textures/ui/celestiaanarchy/btn_back"),
                new BedrockBridge.FormButtonSpec(leftStats, null)
        );
        return bridge.sendSimpleForm(player, cfg.bedrockProfilTag() + "PROFIL PEMAIN", body, buttons, idx -> {
            switch (idx) {
                case 0 -> actions.runCommand(player, "settings");
                case 1 -> actions.runCommand(player, "stats");
                case 2 -> actions.runCommand(player, "lb");
                case 3 -> openTeam(player);
                case 4 -> openMain(player);
                default -> {}
            }
        });
    }

    private static String compactInt(int v) {
        if (v >= 1_000_000) {
            return String.format(Locale.US, "%.1fM", v / 1_000_000.0);
        }
        if (v >= 10_000) {
            return String.format(Locale.US, "%.1fk", v / 1_000.0);
        }
        return String.valueOf(v);
    }

    public boolean openSpawn(Player player) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        List<BedrockBridge.FormButtonSpec> buttons = List.of(
                new BedrockBridge.FormButtonSpec("SPAWN UTAMA", "textures/ui/celestiaanarchy/spawn_tp"),
                new BedrockBridge.FormButtonSpec("AFK ZONE", "textures/ui/celestiaanarchy/spawn_afk"),
                new BedrockBridge.FormButtonSpec("DAFTAR WARPS", "textures/ui/celestiaanarchy/spawn_warps"),
                new BedrockBridge.FormButtonSpec("RTP ACAK", "textures/ui/celestiaanarchy/spawn_rtp"),
                new BedrockBridge.FormButtonSpec("KEMBALI", "textures/ui/celestiaanarchy/btn_back")
        );
        return bridge.sendSimpleForm(player, cfg.bedrockSpawnTag() + "SPAWN & LOKASI", "", buttons, idx -> {
            switch (idx) {
                case 0 -> actions.runCommand(player, "spawn");
                case 1 -> actions.runCommand(player, "afk");
                case 2 -> openWarps(player, AnarchyUiService.WarpReturn.SPAWN);
                case 3 -> actions.runCommand(player, "rtp");
                case 4 -> openMain(player);
                default -> {}
            }
        });
    }

    public boolean openWarps(Player player) {
        return openWarps(player, AnarchyUiService.WarpReturn.MAIN);
    }

    public boolean openWarps(Player player, AnarchyUiService.WarpReturn backTo) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        List<BedrockBridge.FormButtonSpec> buttons = new ArrayList<>();
        List<Runnable> handlers = new ArrayList<>();

        String[][] warps = {
                {"spawn",         "SPAWN",     "textures/ui/celestiaanarchy/warp_spawn"},
                {"crates",        "CRATES",    "textures/ui/celestiaanarchy/warp_crates"},
                {"warpshop",      "SHOP",      "textures/ui/celestiaanarchy/warp_shop"},
                {"afk",           "AFK ZONE",  "textures/ui/celestiaanarchy/warp_afk"},
                {"warpbillford",  "BILLFORD",  "textures/ui/celestiaanarchy/warp_billford"},
                {"warprtpzone",   "RTP ZONE",  "textures/ui/celestiaanarchy/warp_rtpzone"},
                {"warpnether",    "NETHER",    "textures/ui/celestiaanarchy/warp_nether"},
                {"warpend",       "END",       "textures/ui/celestiaanarchy/warp_end"},
                {"warpoverworld", "OVERWORLD", "textures/ui/celestiaanarchy/warp_overworld"},
        };
        for (String[] w : warps) {
            final String id = w[0];
            buttons.add(new BedrockBridge.FormButtonSpec(w[1], w[2]));
            handlers.add(() -> actions.runCommand(player, id));
        }
        // 9 context-aware back button
        buttons.add(new BedrockBridge.FormButtonSpec("KEMBALI", "textures/ui/celestiaanarchy/btn_back"));
        handlers.add(() -> {
            switch (backTo) {
                case SPAWN -> openSpawn(player);
                case UTIL -> openUtil(player);
                default -> openMain(player);
            }
        });

        return bridge.sendSimpleForm(player, cfg.bedrockWarpsTag() + "DAFTAR WARPS", "", buttons, idx -> {
            if (idx >= 0 && idx < handlers.size()) {
                handlers.get(idx).run();
            }
        });
    }

    public boolean openTeam(Player player) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        // Concise live right-aligned badge overlaid cleanly inside baked team_strip (156px free space on right)
        String liveBadge = PlayerSnapshot.applyLegacy(plugin, player, "<#94BCFC>TEAM: <#C6DEFF>{team}");
        List<BedrockBridge.FormButtonSpec> buttons = List.of(
                new BedrockBridge.FormButtonSpec("TEAM GUI", "textures/ui/celestiaanarchy/team_gui"),
                new BedrockBridge.FormButtonSpec("TEAM HOME", "textures/ui/celestiaanarchy/team_home"),
                new BedrockBridge.FormButtonSpec("SET HOME", "textures/ui/celestiaanarchy/team_sethome"),
                new BedrockBridge.FormButtonSpec("TEAM CHAT", "textures/ui/celestiaanarchy/team_chat"),
                new BedrockBridge.FormButtonSpec("KEMBALI", "textures/ui/celestiaanarchy/btn_back")
        );
        return bridge.sendSimpleForm(player, cfg.bedrockTeamTag() + "MENU TEAM", liveBadge, buttons, idx -> {
            switch (idx) {
                case 0 -> actions.runCommand(player, "team");
                case 1 -> actions.runCommand(player, "teamhome");
                case 2 -> actions.runCommand(player, "teamsethome");
                case 3 -> actions.runCommand(player, "teamchat");
                case 4 -> openMain(player);
                default -> {}
            }
        });
    }

    public boolean openHub(Player player) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        // Banner artwork + warning copy is baked directly into hub_banner.png (100% pixel-identical to Java & Preview)
        List<BedrockBridge.FormButtonSpec> buttons = List.of(
                new BedrockBridge.FormButtonSpec("PINDAH KE HUB", "textures/ui/celestiaanarchy/hub_confirm"),
                new BedrockBridge.FormButtonSpec("BATAL", "textures/ui/celestiaanarchy/hub_cancel"),
                new BedrockBridge.FormButtonSpec("KEMBALI", "textures/ui/celestiaanarchy/btn_back")
        );
        return bridge.sendSimpleForm(player, cfg.bedrockHubTag() + "PINDAH KE HUB", "", buttons, idx -> {
            switch (idx) {
                case 0 -> actions.connectHub(player);
                case 1, 2 -> openMain(player);
                default -> {}
            }
        });
    }

    public boolean openRules(Player player) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        // 3-line summary banner is baked directly into info_strip.png (100% pixel-identical to Java & Preview)
        List<BedrockBridge.FormButtonSpec> buttons = List.of(
                new BedrockBridge.FormButtonSpec("NIGHT VISION", "textures/ui/celestiaanarchy/info_nv"),
                new BedrockBridge.FormButtonSpec("DISCORD", "textures/ui/celestiaanarchy/info_discord"),
                new BedrockBridge.FormButtonSpec("MEDIA", "textures/ui/celestiaanarchy/info_media"),
                new BedrockBridge.FormButtonSpec("RULES", "textures/ui/celestiaanarchy/info_rules"),
                new BedrockBridge.FormButtonSpec("WORTH", "textures/ui/celestiaanarchy/info_worth"),
                new BedrockBridge.FormButtonSpec("BILLFORD", "textures/ui/celestiaanarchy/info_billford"),
                new BedrockBridge.FormButtonSpec("KEMBALI", "textures/ui/celestiaanarchy/btn_back")
        );
        return bridge.sendSimpleForm(player, cfg.bedrockInfoTag() + "INFO & FITUR", "", buttons, idx -> {
            switch (idx) {
                case 0 -> actions.runCommand(player, "nv");
                case 1 -> actions.runCommand(player, "discord");
                case 2 -> actions.runCommand(player, "media");
                case 3 -> actions.runCommand(player, "rules");
                case 4 -> actions.runCommand(player, "worth");
                case 5 -> actions.runCommand(player, "billford");
                case 6 -> openMain(player);
                default -> {}
            }
        });
    }

    /**
     * Custom Anarchy-themed Bedrock SimpleForm (§c§a§u§q, RP v35) shown automatically when someone sends
     * /tpa or /tpahere to a Bedrock/Floodgate player. Replaces native ModalForm so it matches the
     * Midnight-Indigo / Ice-Blue / Orchid theme (Bedrock server_form.json only routes long_form!).
     */
    public boolean openTpaPopup(Player target, TpaTracker.PendingRequest req) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        TpaTracker tracker = plugin.tpaTracker();
        int rem = tracker.remainingSeconds(req);
        String typeLabel = req.type() == TpaTracker.RequestType.TPAHERE
                ? "§dTPAHERE §7(ajak kamu ke lokasinya)"
                : "§bTPA §7(ingin teleport ke lokasi kamu)";
        String body = "§b§l" + req.senderName() + "  §8•  " + typeLabel + "\n"
                + "§7Berlaku §e" + rem + " detik §7lagi  §8•  §fTap tombol di bawah\n"
                + "§8Jika tertutup, buka §b/menu → Utilitas → TPA §8atau §b/tpamenu";
        List<BedrockBridge.FormButtonSpec> buttons = List.of(
                new BedrockBridge.FormButtonSpec("TERIMA TPA", "textures/ui/celestiaanarchy/tpapop_accept"),
                new BedrockBridge.FormButtonSpec("TOLAK TPA", "textures/ui/celestiaanarchy/tpapop_deny"),
                new BedrockBridge.FormButtonSpec("MENU TPA", "textures/ui/celestiaanarchy/tpapop_menu"),
                new BedrockBridge.FormButtonSpec("AUTO-ACCEPT", "textures/ui/celestiaanarchy/tpapop_auto")
        );
        return bridge.sendSimpleForm(target, cfg.bedrockTpaPopupTag() + "PERMINTAAN TPA MASUK", body, buttons, idx -> {
            switch (idx) {
                case 0 -> tracker.acceptSpecific(target, req);
                case 1 -> tracker.denySpecific(target, req);
                case 2 -> openTpaMenu(target);
                case 3 -> tracker.runToggle(target, "tpaauto");
                default -> {}
            }
        });
    }

    /**
     * Custom Anarchy-themed Bedrock SimpleForm (§c§a§u§a, RP v35) for full TPA management (/tpamenu & /menu tpa).
     */
    public boolean openTpaMenu(Player player) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        TpaTracker tracker = plugin.tpaTracker();
        TpaTracker.PendingRequest in = tracker.latestIncoming(player.getUniqueId());
        TpaTracker.PendingRequest out = tracker.latestOutgoing(player.getUniqueId());

        String inText = in != null
                ? "§aMasuk: §f" + in.senderName() + (in.type() == TpaTracker.RequestType.TPAHERE ? " §d(HERE)" : " §b(TPA)")
                + " §e" + tracker.remainingSeconds(in) + "s"
                : "§7Masuk: §8Tidak ada";
        String outText = out != null
                ? "§bKirim: §f" + out.targetName() + " §e" + tracker.remainingSeconds(out) + "s"
                : "§7Kirim: §8Tidak ada";
        String stripLine = inText + "   §8•   " + outText;

        List<BedrockBridge.FormButtonSpec> buttons = List.of(
                new BedrockBridge.FormButtonSpec("TERIMA TPA", "textures/ui/celestiaanarchy/tpa_accept"),
                new BedrockBridge.FormButtonSpec("TOLAK TPA", "textures/ui/celestiaanarchy/tpa_deny"),
                new BedrockBridge.FormButtonSpec("BATALKAN TPA", "textures/ui/celestiaanarchy/tpa_cancel"),
                new BedrockBridge.FormButtonSpec("KIRIM /TPA", "textures/ui/celestiaanarchy/tpa_send"),
                new BedrockBridge.FormButtonSpec("KIRIM /TPAHERE", "textures/ui/celestiaanarchy/tpa_sendhere"),
                new BedrockBridge.FormButtonSpec("TOGGLE /TPA", "textures/ui/celestiaanarchy/tpa_toggle"),
                new BedrockBridge.FormButtonSpec("TOGGLE HERE", "textures/ui/celestiaanarchy/tpa_heretoggle"),
                new BedrockBridge.FormButtonSpec("AUTO-ACCEPT", "textures/ui/celestiaanarchy/tpa_auto"),
                new BedrockBridge.FormButtonSpec("REFRESH TPA", "textures/ui/celestiaanarchy/tpa_guitoggle"),
                new BedrockBridge.FormButtonSpec("KEMBALI", "textures/ui/celestiaanarchy/btn_back")
        );
        return bridge.sendSimpleForm(player, cfg.bedrockTpaTag() + "TPA & TELEPORT", stripLine, buttons, idx -> {
            switch (idx) {
                case 0 -> tracker.acceptLatest(player);
                case 1 -> tracker.denyLatest(player);
                case 2 -> tracker.cancelOutgoing(player);
                case 3 -> openTpaPlayerPicker(player, false, 0);
                case 4 -> openTpaPlayerPicker(player, true, 0);
                case 5 -> tracker.runToggle(player, "tpatoggle");
                case 6 -> tracker.runToggle(player, "tpaheretoggle");
                case 7 -> tracker.runToggle(player, "tpaauto");
                case 8 -> openTpaMenu(player);
                case 9 -> openUtil(player);
                default -> {}
            }
        });
    }

    public boolean openTpaPlayerPicker(Player player, boolean here) {
        return openTpaPlayerPicker(player, here, 0);
    }

    /**
     * Custom Anarchy-themed Bedrock player picker (RP v36: §c§a§u§v for /tpa, §c§a§u§x for /tpahere).
     * Paginated 2x4 grid (8 players/page): 0..7 player slots, 8 PREV, 9 NEXT, 10 KEMBALI.
     */
    public boolean openTpaPlayerPicker(Player player, boolean here, int page) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        TpaTracker tracker = plugin.tpaTracker();
        List<String> allNames = new ArrayList<>();
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (!other.getUniqueId().equals(player.getUniqueId())) {
                allNames.add(other.getName());
            }
        }
        allNames.sort(String.CASE_INSENSITIVE_ORDER);

        int perPage = 8;
        int totalPages = Math.max(1, (allNames.size() + perPage - 1) / perPage);
        int safePage = Math.max(0, Math.min(page, totalPages - 1));
        int start = safePage * perPage;

        List<String> pageNames = new ArrayList<>(perPage);
        List<BedrockBridge.FormButtonSpec> buttons = new ArrayList<>(11);
        for (int i = 0; i < perPage; i++) {
            int idx = start + i;
            if (idx < allNames.size()) {
                String nm = allNames.get(idx);
                pageNames.add(nm);
                buttons.add(new BedrockBridge.FormButtonSpec((here ? "§d" : "§f") + nm, null));
            } else {
                pageNames.add(null);
                buttons.add(new BedrockBridge.FormButtonSpec("§8—", null));
            }
        }

        boolean hasPrev = safePage > 0;
        boolean hasNext = safePage + 1 < totalPages;
        // 8 PREV, 9 NEXT, 10 KEMBALI
        buttons.add(new BedrockBridge.FormButtonSpec(hasPrev ? "§f◀ SEBELUMNYA" : "§8◀ SEBELUMNYA", null));
        buttons.add(new BedrockBridge.FormButtonSpec(hasNext ? "§fBERIKUTNYA ▶" : "§8BERIKUTNYA ▶", null));
        buttons.add(new BedrockBridge.FormButtonSpec("KEMBALI", "textures/ui/celestiaanarchy/btn_back"));

        String tag = here ? cfg.bedrockTpaHerePickerTag() : cfg.bedrockTpaPickerTag();
        String title = tag + (here ? "KIRIM /TPAHERE" : "KIRIM /TPA");
        String strip = allNames.isEmpty()
                ? "§7Belum ada pemain lain yang online."
                : (here ? "§d/TPAHERE" : "§b/TPA") + "  §8•  §fHAL " + (safePage + 1) + "/" + totalPages
                + "  §8•  §7" + allNames.size() + " PEMAIN ONLINE";

        return bridge.sendSimpleForm(player, title, strip, buttons, idx -> {
            if (idx >= 0 && idx < perPage) {
                String picked = pageNames.get(idx);
                if (picked != null) {
                    tracker.sendTpa(player, picked, here);
                } else {
                    openTpaPlayerPicker(player, here, safePage);
                }
            } else if (idx == 8) {
                openTpaPlayerPicker(player, here, hasPrev ? safePage - 1 : safePage);
            } else if (idx == 9) {
                openTpaPlayerPicker(player, here, hasNext ? safePage + 1 : safePage);
            } else if (idx == 10) {
                openTpaMenu(player);
            }
        });
    }
}
