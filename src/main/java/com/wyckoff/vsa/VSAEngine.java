package com.wyckoff.vsa;

import java.util.ArrayDeque;
import java.util.Deque;

public class VSAEngine {
    private final int volPeriod;
    private final int atrPeriod;

    private final Deque<Double> volumes = new ArrayDeque<>();
    private final Deque<Double> trueRanges = new ArrayDeque<>();
    private final Deque<Double> atrHistory = new ArrayDeque<>();

    private Vela prevVela;

    public VSAEngine(int volPeriod, int atrPeriod) {
        this.volPeriod = volPeriod;
        this.atrPeriod = atrPeriod;
    }

    public double calculateZScore(Vela current) {
        volumes.addLast(current.volume());
        if (volumes.size() > volPeriod) {
            volumes.removeFirst();
        }

        if (volumes.size() < 2) {
            return 0.0;
        }

        double sum = 0;
        for (double v : volumes) {
            sum += v;
        }
        double mean = sum / volumes.size();

        double varianceSum = 0;
        for (double v : volumes) {
            varianceSum += Math.pow(v - mean, 2);
        }
        double variance = varianceSum / (volumes.size() - 1);
        double stdDev = Math.sqrt(variance);

        if (stdDev == 0) return 0.0;

        return (current.volume() - mean) / stdDev;
    }

    public double calculateATR(Vela current) {
        double tr = current.high() - current.low();
        if (prevVela != null) {
            double tr1 = Math.abs(current.high() - prevVela.close());
            double tr2 = Math.abs(current.low() - prevVela.close());
            tr = Math.max(tr, Math.max(tr1, tr2));
        }

        trueRanges.addLast(tr);
        if (trueRanges.size() > atrPeriod) {
            trueRanges.removeFirst();
        }

        prevVela = current;

        if (trueRanges.isEmpty()) {
            return 0.0;
        }

        double sum = 0;
        for (double val : trueRanges) {
            sum += val;
        }
        double currentAtr = sum / trueRanges.size();

        if (trueRanges.size() == atrPeriod) {
            atrHistory.addLast(currentAtr);
            if (atrHistory.size() > 100) {
                atrHistory.removeFirst();
            }
        }

        return currentAtr;
    }

    public double getClimaxThreshold(double currentAtr) {
        if (atrHistory.size() < 100) return 2.0;

        double minAtr = Double.MAX_VALUE;
        double maxAtr = Double.MIN_VALUE;
        for (double atr : atrHistory) {
            if (atr < minAtr) minAtr = atr;
            if (atr > maxAtr) maxAtr = atr;
        }

        double range = maxAtr - minAtr;
        if (range == 0) return 2.0;

        double percentile = (currentAtr - minAtr) / range;
        return (percentile <= 0.25) ? 1.2 : 2.0;
    }
}
