package net.celestianation.celestiaac.data;

import net.celestianation.celestiaac.check.CheckType;

public record FlagEntry(
        long timestampMs,
        CheckType check,
        double vl,
        String detail,
        String action,
        int ping,
        String location
) {}
