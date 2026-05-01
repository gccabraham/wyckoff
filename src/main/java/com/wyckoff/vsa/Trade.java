package com.wyckoff.vsa;

import java.time.LocalDateTime;

public class Trade {
    private final LocalDateTime entryTime;
    private final double entryPrice;
    private final String reason;
    private final double takeProfit;
    private double stopLoss;
    private LocalDateTime exitTime;
    private double exitPrice;
    private double pnl;
    private boolean open;

    public Trade(LocalDateTime entryTime, double entryPrice, double takeProfit, double stopLoss, String reason) {
        this.entryTime = entryTime;
        this.entryPrice = entryPrice;
        this.takeProfit = takeProfit;
        this.stopLoss = stopLoss;
        this.reason = reason;
        this.open = true;
    }

    public void close(LocalDateTime exitTime, double exitPrice) {
        this.exitTime = exitTime;
        this.exitPrice = exitPrice;
        this.pnl = exitPrice - entryPrice; // For Long positions
        this.open = false;
    }

    public LocalDateTime getEntryTime() {
        return entryTime;
    }

    public double getEntryPrice() {
        return entryPrice;
    }

    public String getReason() {
        return reason;
    }

    public LocalDateTime getExitTime() {
        return exitTime;
    }

    public double getTakeProfit() {
        return takeProfit;
    }

    public double getStopLoss() {
        return stopLoss;
    }

    public void setStopLoss(double stopLoss) {
        this.stopLoss = stopLoss;
    }

    public double getExitPrice() {
        return exitPrice;
    }

    public double getPnl() {
        return pnl;
    }

    public boolean isOpen() {
        return open;
    }
}
