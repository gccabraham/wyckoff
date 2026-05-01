package com.wyckoff.vsa;

public class TradeManager {
    private Trade currentTrade;
    private double takeProfit;
    private double stopLoss;

    public boolean hasOpenTrade() {
        return currentTrade != null && currentTrade.isOpen();
    }

    public void openLong(Vela vela, double sl, double tp, String reason) {
        currentTrade = new Trade(vela.timestamp(), vela.close(), tp, sl, reason);
        this.stopLoss = sl;
        this.takeProfit = tp;
    }

    public void updateStops(Vela current, double atr, double rangeHeight) {
        if (!hasOpenTrade()) return;

        // Break-even
        double currentPnl = current.close() - currentTrade.getEntryPrice();
        if (currentPnl >= 0.7 * rangeHeight) {
            if (stopLoss < currentTrade.getEntryPrice()) {
                stopLoss = currentTrade.getEntryPrice();
                currentTrade.setStopLoss(stopLoss);
            }
        }

        // Trailing stop
        double trailing = current.close() - (1.0 * atr);
        if (trailing > stopLoss) {
            stopLoss = trailing;
            currentTrade.setStopLoss(stopLoss);
        }
    }

    public Trade checkExit(Vela current) {
        if (!hasOpenTrade()) return null;

        // Check SL
        if (current.low() <= stopLoss) {
            currentTrade.close(current.timestamp(), stopLoss);
            Trade closed = currentTrade;
            currentTrade = null;
            return closed;
        }

        // Check TP
        if (current.high() >= takeProfit) {
            currentTrade.close(current.timestamp(), takeProfit);
            Trade closed = currentTrade;
            currentTrade = null;
            return closed;
        }

        return null;
    }

    public Trade getCurrentTrade() {
        return currentTrade;
    }
}
