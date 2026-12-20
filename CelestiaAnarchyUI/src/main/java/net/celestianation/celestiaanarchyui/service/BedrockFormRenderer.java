package net.celestianation.celestiaanarchyui.service;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.celestianation.celestiaanarchyui.config.AnarchyConfig;
import net.celestianation.celestiaanarchyui.hook.BedrockBridge;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Bedrock Cumulus SimpleForm renderer matching ui/server_form.json v26:
 *   §c§a§u§m (Main /menu)  : 0..3 primary, 4..5 compact, 6..9 rail (spawn, team, profil, util), 10 hub (ALL open sub-pages!)
 *   §c§a§u§s (Spawn)       : 0 spawn, 1 afk, 2 openWarps(SPAWN), 3 rtp, 4 back
 *   §c§a§u§w (Warps)       : 0..7 compact warps, 8 full-width OVERWORLD, 9 context-aware back
 *   §c§a§u§t (Team)        : info strip + 0 team gui, 1 team home, 2 team sethome, 3 team chat, 4 back
 *   §c§a§u§p (Profil)      : live_player_renderer 3D skin + 0 settings, 1 stats, 2 lb, 3 openTeam, 4 back
 *   §c§a§u§u (Utilitas)    : 0..7 DonutCore modules (WARPS opens §c§a§u§w returning to UTIL!), 8 back
 *   §c§a§u§h (Pindah Hub)  : confirm banner + 0 confirm hub, 1 batal, 2 back
 *   §c§a§u§i (Info/Fitur)  : 3-line summary + 0..5 quick actions (nv, discord, media, rules, worth, billford), 6 back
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
        // 8 back button
        buttons.add(new BedrockBridge.FormButtonSpec("KEMBALI", "textures/ui/celestiaanarchy/btn_back"));
        handlers.add(() -> openMain(player));

        return bridge.sendSimpleForm(player, cfg.bedrockUtilTag() + "UTILITAS & FITUR", "", buttons, idx -> {
            if (idx >= 0 && idx < handlers.size()) {
                handlers.get(idx).run();
            }
        });
    }

    public boolean openProfile(Player player) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        List<String> lines = cfg.profileLines();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(PlayerSnapshot.applyLegacy(plugin, player, lines.get(i)));
        }

        List<BedrockBridge.FormButtonSpec> buttons = List.of(
                new BedrockBridge.FormButtonSpec("SETTINGS", "textures/ui/celestiaanarchy/prof_settings"),
                new BedrockBridge.FormButtonSpec("STATS ASLI", "textures/ui/celestiaanarchy/prof_stats"),
                new BedrockBridge.FormButtonSpec("LEADERBOARD", "textures/ui/celestiaanarchy/prof_lb"),
                new BedrockBridge.FormButtonSpec("TEAM", "textures/ui/celestiaanarchy/prof_team"),
                new BedrockBridge.FormButtonSpec("KEMBALI", "textures/ui/celestiaanarchy/btn_back")
        );
        return bridge.sendSimpleForm(player, cfg.bedrockProfilTag() + "PROFIL PEMAIN", sb.toString(), buttons, idx -> {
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
        String info = PlayerSnapshot.applyLegacy(plugin, player,
                "<#94BCFC><bold>Team:</bold> <#C6DEFF>{team}   <dark_gray>•   <#9A9CBA>Max 50 Anggota   <dark_gray>•   {combat}\n"
                        + "<#9A9CBA>Tip: <white>/team create (nama) <dark_gray>• <white>/team invite (pemain)");
        List<BedrockBridge.FormButtonSpec> buttons = List.of(
                new BedrockBridge.FormButtonSpec("TEAM GUI", "textures/ui/celestiaanarchy/team_gui"),
                new BedrockBridge.FormButtonSpec("TEAM HOME", "textures/ui/celestiaanarchy/team_home"),
                new BedrockBridge.FormButtonSpec("SET HOME", "textures/ui/celestiaanarchy/team_sethome"),
                new BedrockBridge.FormButtonSpec("TEAM CHAT", "textures/ui/celestiaanarchy/team_chat"),
                new BedrockBridge.FormButtonSpec("KEMBALI", "textures/ui/celestiaanarchy/btn_back")
        );
        return bridge.sendSimpleForm(player, cfg.bedrockTeamTag() + "MENU TEAM", info, buttons, idx -> {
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
        String info = PlayerSnapshot.applyLegacy(plugin, player,
                "<#DC5CEB><bold>Pindah ke Server " + cfg.hubServer() + "?</bold>\n\n"
                        + "<#9A9CBA>Saldo, Shards, inventory & progres Anarchy tersimpan otomatis.\n"
                        + "<#9A9CBA>Ping: <#94BCFC>{ping}ms   <dark_gray>•   <#9A9CBA>Status: {combat}");
        List<BedrockBridge.FormButtonSpec> buttons = List.of(
                new BedrockBridge.FormButtonSpec("PINDAH KE HUB", "textures/ui/celestiaanarchy/hub_confirm"),
                new BedrockBridge.FormButtonSpec("BATAL", "textures/ui/celestiaanarchy/hub_cancel"),
                new BedrockBridge.FormButtonSpec("KEMBALI", "textures/ui/celestiaanarchy/btn_back")
        );
        return bridge.sendSimpleForm(player, cfg.bedrockHubTag() + "PINDAH KE HUB", info, buttons, idx -> {
            switch (idx) {
                case 0 -> actions.connectHub(player);
                case 1, 2 -> openMain(player);
                default -> {}
            }
        });
    }

    public boolean openRules(Player player) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        String summary = PlayerSnapshot.applyLegacy(plugin, player,
                "<#94BCFC><bold>Celestia Anarchy</bold> <dark_gray>• <#C6DEFF>Purpur 1.21.11 <dark_gray>• <#9A9CBA>Java & Bedrock\n"
                        + "<white>PvP Aktif <dark_gray>• <white>Hard <dark_gray>• <white>keepInventory Nonaktif <dark_gray>• <#DC5CEB>No Cheat / Dupe\n"
                        + "<#9A9CBA>RTP: <white>Overworld 175k <dark_gray>• <white>Nether 7.5k <dark_gray>• <white>End 225k");
        List<BedrockBridge.FormButtonSpec> buttons = List.of(
                new BedrockBridge.FormButtonSpec("NIGHT VISION", "textures/ui/celestiaanarchy/info_nv"),
                new BedrockBridge.FormButtonSpec("DISCORD", "textures/ui/celestiaanarchy/info_discord"),
                new BedrockBridge.FormButtonSpec("MEDIA", "textures/ui/celestiaanarchy/info_media"),
                new BedrockBridge.FormButtonSpec("RULES", "textures/ui/celestiaanarchy/info_rules"),
                new BedrockBridge.FormButtonSpec("WORTH", "textures/ui/celestiaanarchy/info_worth"),
                new BedrockBridge.FormButtonSpec("BILLFORD", "textures/ui/celestiaanarchy/info_billford"),
                new BedrockBridge.FormButtonSpec("KEMBALI", "textures/ui/celestiaanarchy/btn_back")
        );
        return bridge.sendSimpleForm(player, cfg.bedrockInfoTag() + "INFO & FITUR", summary, buttons, idx -> {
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
}
