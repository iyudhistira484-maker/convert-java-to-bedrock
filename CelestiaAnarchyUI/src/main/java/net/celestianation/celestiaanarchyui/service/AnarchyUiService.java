package net.celestianation.celestiaanarchyui.service;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.celestianation.celestiaanarchyui.hook.BedrockBridge;
import org.bukkit.entity.Player;

public final class AnarchyUiService {
    private final CelestiaAnarchyUIPlugin plugin;
    private final BedrockBridge bedrock;
    private final JavaCanvasRenderer javaRenderer;
    private final BedrockFormRenderer bedrockRenderer;

    public AnarchyUiService(CelestiaAnarchyUIPlugin plugin, BedrockBridge bedrock,
                            JavaCanvasRenderer javaRenderer, BedrockFormRenderer bedrockRenderer) {
        this.plugin = plugin;
        this.bedrock = bedrock;
        this.javaRenderer = javaRenderer;
        this.bedrockRenderer = bedrockRenderer;
    }

    public void openMain(Player player) {
        if (bedrock.isAvailable() && bedrock.isBedrockPlayer(player)) {
            if (bedrockRenderer.openMain(player)) {
                return;
            }
        }
        boolean usePack = plugin.hasLoadedPack(player.getUniqueId());
        javaRenderer.openMain(player, usePack);
    }

    public void openInfo(Player player, boolean showRules) {
        if (bedrock.isAvailable() && bedrock.isBedrockPlayer(player)) {
            if (bedrockRenderer.openInfo(player, showRules)) {
                return;
            }
        }
        javaRenderer.openInfo(player, showRules);
    }
}
