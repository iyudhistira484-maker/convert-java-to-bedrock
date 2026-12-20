package net.celestianation.celestiaanarchyui.service;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.celestianation.celestiaanarchyui.config.AnarchyConfig;
import net.celestianation.celestiaanarchyui.hook.BedrockBridge;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Bedrock Cumulus SimpleForm renderer matching ui/server_form.json v19 (§c§a§u§m & §c§a§u§i).
 * Button indices for §c§a§u§m:
 *   0..5 : auction, orders, bounty, duels, shards, rtp
 *   6..9 : spawn, team, stats, rules
 *   10   : connect back to Hub
 */
public final class BedrockFormRenderer {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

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

        // 0..5 main feature cards
        String[][] cards = {
                {"auction", "LELANG (/ah)", "textures/ui/celestiaanarchy/card_auction"},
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

        // 6..9 left rail navigation
        buttons.add(new BedrockBridge.FormButtonSpec("SPAWN", "textures/ui/celestiaanarchy/rail_spawn"));
        handlers.add(() -> actions.runCommand(player, "spawn"));

        buttons.add(new BedrockBridge.FormButtonSpec("TEAM", "textures/ui/celestiaanarchy/rail_team"));
        handlers.add(() -> actions.runCommand(player, "team"));

        buttons.add(new BedrockBridge.FormButtonSpec("STATS", "textures/ui/celestiaanarchy/rail_stats"));
        handlers.add(() -> openInfo(player, false));

        buttons.add(new BedrockBridge.FormButtonSpec("ATURAN", "textures/ui/celestiaanarchy/rail_rules"));
        handlers.add(() -> openInfo(player, true));

        // 10 Hub exit button
        buttons.add(new BedrockBridge.FormButtonSpec("KE HUB", "textures/ui/celestiaanarchy/rail_hub"));
        handlers.add(() -> actions.connectHub(player));

        String title = cfg.bedrockMainTag() + cfg.title();
        return bridge.sendSimpleForm(player, title, "Menu Cepat Celestia Anarchy", buttons, idx -> {
            if (idx >= 0 && idx < handlers.size()) {
                handlers.get(idx).run();
            }
        });
    }

    public boolean openInfo(Player player, boolean showRules) {
        AnarchyConfig cfg = plugin.anarchyConfig();
        List<String> rawLines = showRules ? cfg.rulesLines() : cfg.statsLines();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rawLines.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            String applied = plugin.placeholders().apply(player, rawLines.get(i));
            sb.append(LEGACY.serialize(MM.deserialize(applied)));
        }
        String heading = showRules ? "ATURAN & PERINTAH" : "STATISTIK KAMU";
        List<BedrockBridge.FormButtonSpec> buttons = List.of(
                new BedrockBridge.FormButtonSpec("« Kembali ke /menu", "")
        );
        return bridge.sendSimpleForm(player, cfg.bedrockInfoTag() + heading, sb.toString(), buttons, idx -> {
            if (idx == 0) {
                openMain(player);
            }
        });
    }
}
