package com.wyckoff.vsa;

import java.time.LocalDateTime;

public record WyckoffPhaseMarker(LocalDateTime timestamp, State state, double priceLevel) {}
