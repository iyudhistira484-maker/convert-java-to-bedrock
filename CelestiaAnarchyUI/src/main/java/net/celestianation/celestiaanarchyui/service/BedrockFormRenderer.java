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
 * Bedrock Cumulus SimpleForm renderer matching ui/server_form.json v34 (1:1 parity with Java /profil v1.9.8):
 *   §c§a§u§m (Main /menu)  : 0..3 primary, 4..5 compact, 6..9 rail, 10 hub, 11 header INFO button
 *   §c§a§u§s (Spawn)       : 0 spawn, 1 afk, 2 openWarps(SPAWN), 3 rtp, 4 back
 *   §c§a§u§w (Warps)       : 0..7 compact warps, 8 full-width OVERWORLD, 9 context-aware back
 *   §c§a§u§t (Team)        : baked team_strip + live right badge + 0..3 DonutCore Team actions, 4 back
 *   §c§a§u§p (Profil)      : calibrated 3D skin + left HP/LVL/Food/Mob/Dunia/Status (slot 5) + SULTAN-FINAL badge + baked seam + 0..3 actions, 4 back
 *   §c§a§u§u (Utilitas)    : 0..7 DonutCore modules (WARPS -> UTIL), 8 back
 *   §c§a§u§h (Pindah Hub)  : baked hub_banner + 0 confirm hub, 1 batal, 2 back
 *   §c§a§u§i (Info/Fitur)  : baked info_strip + 0..5 quick actions (nv, discord, media, rules, worth, billford), 6 back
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
        TpaTracker.PendingRequest incoming = plugin.anarchyConfig().tpaEnabled()
                ? plugin.tpaTracker().latestIncoming(player.getUniqueId())
                : null;
        if (incoming != null) {
            // Quick untagged native SimpleForm when a TPA request is waiting so Bedrock players
            // who dismissed the auto-popup can accept/deny in 1 tap straight from /menu -> UTILITAS!
            return openUtilIncomingPrompt(player, incoming);
        }
        return openUtilNativeCustom(player);
    }

    private boolean openUtilIncomingPrompt(Player player, TpaTracker.PendingRequest req) {
        TpaTracker tracker = plugin.tpaTracker();
        int rem = tracker.remainingSeconds(req);
        String actionText = req.type() == TpaTracker.RequestType.TPAHERE
                ? "meminta kamu teleport §eke lokasinya"
                : "ingin teleport §ake lokasi kamu";
        String body = "§b" + req.senderName() + " §f" + actionText + "§f.\n"
                + "§7Berlaku §e" + rem + " detik §7lagi:";
        List<BedrockBridge.FormButtonSpec> buttons = List.of(
                new BedrockBridge.FormButtonSpec("§a§lTERIMA TPA (" + req.senderName() + ")", null),
                new BedrockBridge.FormButtonSpec("§c§lTOLAK TPA (" + req.senderName() + ")", null),
                new BedrockBridge.FormButtonSpec("§bMENU TPA LENGKAP", null),
                new BedrockBridge.FormButtonSpec("§fBUKA UTILITAS", null),
                new BedrockBridge.FormButtonSpec("§7KEMBALI KE /MENU", null)
        );
        return bridge.sendSimpleForm(player, "Permintaan TPA Masuk", body, buttons, idx -> {
            switch (idx) {
                case 0 -> tracker.acceptSpecific(player, req);
                case 1 -> tracker.denySpecific(player, req);
                case 2 -> openTpaMenu(player);
                case 3 -> openUtilNativeCustom(player);
                case 4 -> openMain(player);
                default -> {}
            }
        });
    }

    private boolean openUtilNativeCustom(Player player) {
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

        if (cfg.tpaEnabled()) {
            player.sendActionBar(Component.text("Tip: Ketik ", NamedTextColor.GRAY)
                    .append(Component.text("/tpamenu", NamedTextColor.AQUA))
                    .append(Component.text(" untuk menu TPA / Accept / Cancel", NamedTextColor.GRAY)));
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

        // SULTAN-FINAL rank glyph (U+E770..E77B from Bedrock font/glyph_E7.png) with §r§f reset so colors stay authentic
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
     * Untagged native Bedrock ModalForm popup shown automatically when someone sends /tpa or /tpahere
     * to a Bedrock/Floodgate player. Works immediately without any Resource Pack update!
     */
    public boolean openTpaPopup(Player target, TpaTracker.PendingRequest req) {
        TpaTracker tracker = plugin.tpaTracker();
        int rem = tracker.remainingSeconds(req);
        String actionText = req.type() == TpaTracker.RequestType.TPAHERE
                ? "meminta kamu teleport §eke lokasinya"
                : "ingin teleport §ake lokasi kamu";
        String body = "§b" + req.senderName() + " §f" + actionText + "§f.\n\n"
                + "§7Pilih tombol di bawah (berlaku §e" + rem + " detik§7).\n"
                + "§8Jika tertutup, ketik §b/tpamenu §8untuk menerima kembali.";
        return bridge.sendModalForm(
                target,
                "Permintaan Teleport",
                body,
                "§a§lTERIMA",
                "§c§lTOLAK",
                accepted -> {
                    if (accepted) {
                        tracker.acceptSpecific(target, req);
                    } else {
                        tracker.denySpecific(target, req);
                    }
                }
        );
    }

    /**
     * Untagged native Bedrock SimpleForm for full TPA management (/tpamenu & /menu tpa).
     */
    public boolean openTpaMenu(Player player) {
        TpaTracker tracker = plugin.tpaTracker();
        TpaTracker.PendingRequest in = tracker.latestIncoming(player.getUniqueId());
        TpaTracker.PendingRequest out = tracker.latestOutgoing(player.getUniqueId());

        StringBuilder body = new StringBuilder();
        if (in != null) {
            body.append("§aMasuk: §f").append(in.senderName())
                    .append(in.type() == TpaTracker.RequestType.TPAHERE ? " §7(TPAHERE)" : " §7(TPA)")
                    .append(" §8• §e").append(tracker.remainingSeconds(in)).append("s\n");
        } else {
            body.append("§7Masuk: §8Tidak ada permintaan aktif\n");
        }
        if (out != null) {
            body.append("§bTerkirim: §fke ").append(out.targetName())
                    .append(" §8• §e").append(tracker.remainingSeconds(out)).append("s");
        } else {
            body.append("§7Terkirim: §8Tidak ada");
        }

        String acceptLabel = in != null ? "§aTERIMA TPA (" + in.senderName() + ")" : "§7TERIMA TPA (/tpaccept)";
        String denyLabel = in != null ? "§cTOLAK TPA (" + in.senderName() + ")" : "§7TOLAK TPA (/tpadeny)";
        String cancelLabel = out != null ? "§eBATALKAN TPA (ke " + out.targetName() + ")" : "§7BATALKAN TPA (/tpacancel)";

        List<BedrockBridge.FormButtonSpec> buttons = List.of(
                new BedrockBridge.FormButtonSpec(acceptLabel, null),
                new BedrockBridge.FormButtonSpec(denyLabel, null),
                new BedrockBridge.FormButtonSpec(cancelLabel, null),
                new BedrockBridge.FormButtonSpec("§bKIRIM /TPA (Pilih Pemain)", null),
                new BedrockBridge.FormButtonSpec("§dKIRIM /TPAHERE (Pilih Pemain)", null),
                new BedrockBridge.FormButtonSpec("§fTOGGLE /TPA (/tpatoggle)", null),
                new BedrockBridge.FormButtonSpec("§fTOGGLE /TPAHERE", null),
                new BedrockBridge.FormButtonSpec("§fAUTO-ACCEPT (/tpaauto)", null),
                new BedrockBridge.FormButtonSpec("§fGUI KONFIRMASI (/tpaguitoggle)", null),
                new BedrockBridge.FormButtonSpec("§7« KEMBALI KE /MENU", null)
        );
        return bridge.sendSimpleForm(player, "MENU TPA & TELEPORT", body.toString(), buttons, idx -> {
            switch (idx) {
                case 0 -> tracker.acceptLatest(player);
                case 1 -> tracker.denyLatest(player);
                case 2 -> tracker.cancelOutgoing(player);
                case 3 -> openTpaPlayerPicker(player, false);
                case 4 -> openTpaPlayerPicker(player, true);
                case 5 -> tracker.runToggle(player, "tpatoggle");
                case 6 -> tracker.runToggle(player, "tpaheretoggle");
                case 7 -> tracker.runToggle(player, "tpaauto");
                case 8 -> tracker.runToggle(player, "tpaguitoggle");
                case 9 -> openMain(player);
                default -> {}
            }
        });
    }

    public boolean openTpaPlayerPicker(Player player, boolean here) {
        TpaTracker tracker = plugin.tpaTracker();
        List<String> names = new ArrayList<>();
        List<BedrockBridge.FormButtonSpec> buttons = new ArrayList<>();
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (!other.getUniqueId().equals(player.getUniqueId())) {
                names.add(other.getName());
                buttons.add(new BedrockBridge.FormButtonSpec("§f" + other.getName(), null));
            }
        }
        buttons.add(new BedrockBridge.FormButtonSpec("§7« KEMBALI", null));
        String title = here ? "KIRIM /TPAHERE" : "KIRIM /TPA";
        String body = names.isEmpty()
                ? "§7Belum ada pemain lain yang online."
                : "§7Pilih pemain tujuan " + (here ? "§e/tpahere" : "§b/tpa") + "§7:";
        return bridge.sendSimpleForm(player, title, body, buttons, idx -> {
            if (idx >= 0 && idx < names.size()) {
                tracker.sendTpa(player, names.get(idx), here);
            } else if (idx == names.size()) {
                openTpaMenu(player);
            }
        });
    }
}
