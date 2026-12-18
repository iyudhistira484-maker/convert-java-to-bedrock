package net.celestiaearth.celestiaui.service;

import org.bukkit.OfflinePlayer;

public record ProfileSnapshot(
        OfflinePlayer target,
        String name,
        boolean online,
        boolean self,
        String rank,
        String tag,
        String playtime,
        String levelBadge,
        String money,
        String coins,
        String team,
        String teamToken,
        String claimBlocks,
        String auraPower,
        String jobs,
        String votes,
        String kills,
        String deaths
) {
}
