package com.wyckoff.vsa;

import java.time.LocalDateTime;

public record Vela(
    LocalDateTime timestamp,
    double open,
    double high,
    double low,
    double close,
    double volume
) {
    public boolean isBullish() {
        return close > open;
    }

    public boolean isBearish() {
        return close < open;
    }

    public double range() {
        return high - low;
    }
}
