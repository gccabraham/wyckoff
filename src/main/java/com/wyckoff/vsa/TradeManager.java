package com.wyckoff.vsa;

public class TradeManager {
    private Trade currentTrade;
    private double takeProfit;
    private double stopLoss;

    public boolean hasOpenTrade() {
        return currentTrade != null && currentTrade.isOpen();
    }

    public void openLong(Vela vela, double sl, double tp, String reason) {
        currentTrade = new Trade(vela.timestamp(), vela.close(), reason);
        this.stopLoss = sl;
        this.takeProfit = tp;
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
