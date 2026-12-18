package net.celestiaearth.celestiaui.service;

import net.celestiaearth.celestiaui.config.LeaderboardConfig;

import java.util.List;

public record LeaderboardSnapshot(
        LeaderboardConfig board,
        List<Row> rows,
        String selfRank,
        String selfValue,
        boolean hasAnyData
) {
    public record Row(int rank, String name, String value) {
    }
}
