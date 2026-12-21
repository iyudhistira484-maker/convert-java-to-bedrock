package net.celestianation.celestiaanarchyui.service;

import net.celestianation.celestiaanarchyui.CelestiaAnarchyUIPlugin;
import net.celestianation.celestiaanarchyui.hook.BedrockBridge;
import org.bukkit.entity.Player;

public final class AnarchyUiService {
    public enum WarpReturn { MAIN, SPAWN, UTIL }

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
        javaRenderer.openMain(player, plugin.hasLoadedPack(player.getUniqueId()));
    }

    public void openUtil(Player player) {
        if (bedrock.isAvailable() && bedrock.isBedrockPlayer(player)) {
            if (bedrockRenderer.openUtil(player)) {
                return;
            }
        }
        javaRenderer.openUtil(player, plugin.hasLoadedPack(player.getUniqueId()));
    }

    public void openProfile(Player player) {
        if (bedrock.isAvailable() && bedrock.isBedrockPlayer(player)) {
            if (bedrockRenderer.openProfile(player)) {
                return;
            }
        }
        javaRenderer.openProfile(player);
    }

    public void openSpawn(Player player) {
        if (bedrock.isAvailable() && bedrock.isBedrockPlayer(player)) {
            if (bedrockRenderer.openSpawn(player)) {
                return;
            }
        }
        javaRenderer.openSpawn(player, plugin.hasLoadedPack(player.getUniqueId()));
    }

    public void openWarps(Player player) {
        openWarps(player, WarpReturn.MAIN);
    }

    public void openWarps(Player player, WarpReturn backTo) {
        WarpReturn ret = backTo == null ? WarpReturn.MAIN : backTo;
        if (bedrock.isAvailable() && bedrock.isBedrockPlayer(player)) {
            if (bedrockRenderer.openWarps(player, ret)) {
                return;
            }
        }
        javaRenderer.openWarps(player, plugin.hasLoadedPack(player.getUniqueId()), ret);
    }

    public void openTeam(Player player) {
        if (bedrock.isAvailable() && bedrock.isBedrockPlayer(player)) {
            if (bedrockRenderer.openTeam(player)) {
                return;
            }
        }
        javaRenderer.openTeam(player, plugin.hasLoadedPack(player.getUniqueId()));
    }

    public void openHub(Player player) {
        if (bedrock.isAvailable() && bedrock.isBedrockPlayer(player)) {
            if (bedrockRenderer.openHub(player)) {
                return;
            }
        }
        javaRenderer.openHub(player, plugin.hasLoadedPack(player.getUniqueId()));
    }

    public void openInfo(Player player, boolean showRules) {
        if (!showRules) {
            openProfile(player);
            return;
        }
        if (bedrock.isAvailable() && bedrock.isBedrockPlayer(player)) {
            if (bedrockRenderer.openRules(player)) {
                return;
            }
        }
        javaRenderer.openRules(player, plugin.hasLoadedPack(player.getUniqueId()));
    }

    public void openTpaMenu(Player player) {
        if (bedrock.isAvailable() && bedrock.isBedrockPlayer(player)) {
            if (bedrockRenderer.openTpaMenu(player)) {
                return;
            }
        }
        javaRenderer.openTpaMenu(player, plugin.hasLoadedPack(player.getUniqueId()));
    }

    public void openTpaPlayerPicker(Player player, boolean here) {
        openTpaPlayerPicker(player, here, 0);
    }

    public void openTpaPlayerPicker(Player player, boolean here, int page) {
        if (bedrock.isAvailable() && bedrock.isBedrockPlayer(player)) {
            if (bedrockRenderer.openTpaPlayerPicker(player, here, page)) {
                return;
            }
        }
        javaRenderer.openTpaPlayerPicker(player, here, page, plugin.hasLoadedPack(player.getUniqueId()));
    }

    public void openTpaPopup(Player target, TpaTracker.PendingRequest req) {
        if (req == null || !target.isOnline()) {
            return;
        }
        if (bedrock.isAvailable() && bedrock.isBedrockPlayer(target)) {
            bedrockRenderer.openTpaPopup(target, req);
        }
    }
}
