package net.celestianation.celestiaanarchyui.service;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.celestianation.celestiaanarchyui.config.AnarchyConfig;
import net.celestianation.celestiaanarchyui.hook.BedrockBridge;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Bedrock Cumulus SimpleForm renderer matching ui/server_form.json v21:
 *   §c§a§u§m (Main /menu)  : 0..3 primary, 4..5 compact, 6..9 rail (spawn, team, profil, util), 10 hub
 *   §c§a§u§u (Utilitas)    : 0..7 DonutCore modules (shop, sell, crates, home, warp, ec, lb, settings), 8 back
 *   §c§a§u§p (Profil)      : live_player_renderer 3D skin + 0 settings, 1 stats, 2 lb, 3 team, 4 back
 *   §c§a§u§i (Rules/Info)  : 0 back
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

        // 6..9 left rail
        buttons.add(new BedrockBridge.FormButtonSpec("SPAWN", "textures/ui/celestiaanarchy/rail_spawn"));
        handlers.add(() -> actions.runCommand(player, "spawn"));

        buttons.add(new BedrockBridge.FormButtonSpec("TEAM", "textures/ui/celestiaanarchy/rail_team"));
        handlers.add(() -> actions.runCommand(player, "team"));

        buttons.add(new BedrockBridge.FormButtonSpec("PROFIL", "textures/ui/celestiaanarchy/rail_profil"));
        handlers.add(() -> openProfile(player));

        buttons.add(new BedrockBridge.FormButtonSpec("UTILITAS", "textures/ui/celestiaanarchy/rail_util"));
        handlers.add(() -> openUtil(player));

        // 10 Hub exit
        buttons.add(new BedrockBridge.FormButtonSpec("KE HUB", "textures/ui/celestiaanarchy/rail_hub"));
        handlers.add(() -> actions.connectHub(player));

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
            handlers.add(() -> actions.runCommand(player, id));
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
                case 3 -> actions.runCommand(player, "team");
                case 4 -> openMain(player);
                default -> {}
            }
        });
    }

    public boolean openRules(Player player) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        List<String> lines = cfg.rulesLines();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(PlayerSnapshot.applyLegacy(plugin, player, lines.get(i)));
        }
        List<BedrockBridge.FormButtonSpec> buttons = List.of(
                new BedrockBridge.FormButtonSpec("« Kembali ke /menu", "")
        );
        return bridge.sendSimpleForm(player, cfg.bedrockInfoTag() + "ATURAN & PERINTAH", sb.toString(), buttons, idx -> {
            if (idx == 0) {
                openMain(player);
            }
        });
    }
}
