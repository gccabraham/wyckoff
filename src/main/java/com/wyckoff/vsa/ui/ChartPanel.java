package com.wyckoff.vsa.ui;

import com.wyckoff.vsa.CausaZone;
import com.wyckoff.vsa.State;
import com.wyckoff.vsa.Trade;
import com.wyckoff.vsa.Vela;
import com.wyckoff.vsa.WyckoffPhaseMarker;

import javax.swing.JPanel;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class ChartPanel extends JPanel {
    private List<Vela> data = new ArrayList<>();
    private List<WyckoffPhaseMarker> markers = new ArrayList<>();
    private List<CausaZone> causaZones = new ArrayList<>();
    private double currentSupport = 0;
    private double currentResistance = 0;
    private LocalDateTime scTime;
    private List<Vela> ignoredCandidates = new ArrayList<>();
    private java.util.Map<LocalDateTime, Double> zScores = new java.util.HashMap<>();
    private State currentState;
    private double currentAtr = 0;
    private List<Trade> trades = new ArrayList<>();
    private List<Double> equityCurve = new ArrayList<>();

    private int visibleCandlesCount = 100;
    private int offset = 0;

    private static final int PADDING = 40;
    private static final int CANDLE_WIDTH = 5;
    private static final int SPACING = 2;

    public void updateData(List<Vela> data, List<WyckoffPhaseMarker> markers, List<CausaZone> causaZones, 
                           double currentSupport, double currentResistance, LocalDateTime scTime,
                           List<Vela> ignoredCandidates, java.util.Map<LocalDateTime, Double> zScores,
                           State currentState, double currentAtr, List<Trade> trades, List<Double> equityCurve) {
        this.data = data;
        this.markers = markers;
        this.causaZones = causaZones;
        this.currentSupport = currentSupport;
        this.currentResistance = currentResistance;
        this.scTime = scTime;
        this.ignoredCandidates = ignoredCandidates;
        this.zScores = zScores;
        this.currentState = currentState;
        this.currentAtr = currentAtr;
        this.trades = trades;
        this.equityCurve = equityCurve;
        repaint();
    }

    public void scroll(int amount) {
        if (data.isEmpty()) return;
        offset += amount;
        if (offset < 0) offset = 0;
        if (offset > data.size() - visibleCandlesCount) offset = Math.max(0, data.size() - visibleCandlesCount);
        repaint();
    }

    public void resetScroll() {
        offset = 0;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (data == null || data.isEmpty()) return;

        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int width = getWidth();
        int height = getHeight();
        int priceHeight = (int) (height * 0.65);
        int volHeight = (int) (height * 0.15) - PADDING / 2;
        int equityHeight = (int) (height * 0.20) - PADDING / 2;
        int volY = priceHeight + PADDING / 2;
        int equityY = volY + volHeight + PADDING / 2;

        // Find min/max for scaling
        double minPrice = Double.MAX_VALUE;
        double maxPrice = Double.MIN_VALUE;

        // Display up to last N candles based on offset
        visibleCandlesCount = (width - 2 * PADDING) / (CANDLE_WIDTH + SPACING);
        int startIndex = Math.max(0, data.size() - visibleCandlesCount - offset);
        int endIndex = Math.min(data.size(), startIndex + visibleCandlesCount);

        for (int i = startIndex; i < endIndex; i++) {
            Vela v = data.get(i);
            if (v.low() < minPrice) minPrice = v.low();
            if (v.high() > maxPrice) maxPrice = v.high();
        }

        // Add 5% padding to min/max
        double range = maxPrice - minPrice;
        if (range == 0) range = 1;
        maxPrice += range * 0.05;
        minPrice -= range * 0.05;

        // Draw Causa Background
        for (CausaZone zone : causaZones) {
            int startX = -1, endX = -1;
            for (int i = startIndex; i < endIndex; i++) {
                if (data.get(i).timestamp().equals(zone.scTime())) {
                    startX = PADDING + (i - startIndex) * (CANDLE_WIDTH + SPACING);
                }
                if (data.get(i).timestamp().equals(zone.springTime())) {
                    endX = PADDING + (i - startIndex) * (CANDLE_WIDTH + SPACING);
                }
            }

            // If the start is before the visible area, clamp it
            if (startX == -1 && zone.scTime() != null) {
                if (!data.isEmpty() && data.get(startIndex).timestamp().isAfter(zone.scTime())) {
                     startX = PADDING;
                }
            }

            // If the end is after the visible area, clamp it
            if (endX == -1 && zone.springTime() != null) {
                if (!data.isEmpty() && data.get(endIndex-1).timestamp().isBefore(zone.springTime())) {
                     endX = PADDING + (endIndex - 1 - startIndex) * (CANDLE_WIDTH + SPACING);
                }
            }

            if (startX != -1 && endX != -1 && endX > startX) {
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.2f));
                g2.setColor(Color.BLUE);
                g2.fillRect(startX, PADDING, endX - startX, height - 2 * PADDING);
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 1.0f));
            }
        }

        // Draw Candlesticks and Volume
        double maxVol = 0;
        for (int i = startIndex; i < endIndex; i++) {
            if (data.get(i).volume() > maxVol) maxVol = data.get(i).volume();
        }

        for (int i = startIndex; i < endIndex; i++) {
            Vela v = data.get(i);
            int x = PADDING + (i - startIndex) * (CANDLE_WIDTH + SPACING);

            int yOpen = getY(v.open(), minPrice, maxPrice, priceHeight);
            int yClose = getY(v.close(), minPrice, maxPrice, priceHeight);
            int yHigh = getY(v.high(), minPrice, maxPrice, priceHeight);
            int yLow = getY(v.low(), minPrice, maxPrice, priceHeight);

            g2.setColor(Color.BLACK);
            g2.drawLine(x + CANDLE_WIDTH / 2, yHigh, x + CANDLE_WIDTH / 2, yLow);

            if (v.isBullish()) {
                g2.setColor(Color.GREEN.darker());
                g2.fillRect(x, yClose, CANDLE_WIDTH, yOpen - yClose);
                g2.setColor(Color.BLACK);
                g2.drawRect(x, yClose, CANDLE_WIDTH, yOpen - yClose);
            } else {
                g2.setColor(Color.RED);
                g2.fillRect(x, yOpen, CANDLE_WIDTH, yClose - yOpen);
                g2.setColor(Color.BLACK);
                g2.drawRect(x, yOpen, CANDLE_WIDTH, yClose - yOpen);
            }

            // Draw Volume
            double vPct = v.volume() / (maxVol > 0 ? maxVol : 1);
            int vh = (int) (vPct * volHeight);
            
            Double z = zScores.get(v.timestamp());
            if (z != null && z > 1.5) {
                g2.setColor(new Color(128, 0, 128)); // Purple
            } else {
                g2.setColor(Color.LIGHT_GRAY);
            }
            g2.fillRect(x, volY + volHeight - vh, CANDLE_WIDTH, vh);
        }

        // Draw Equity Curve
        if (equityCurve != null && !equityCurve.isEmpty()) {
            double minEq = 0;
            double maxEq = 0;
            boolean first = true;
            for (int i = startIndex; i < endIndex && i < equityCurve.size(); i++) {
                double eq = equityCurve.get(i);
                if (first || eq < minEq) minEq = eq;
                if (first || eq > maxEq) maxEq = eq;
                first = false;
            }
            double eqRange = maxEq - minEq;
            if (eqRange == 0) eqRange = 1;

            int[] xPoints = new int[endIndex - startIndex];
            int[] yPoints = new int[endIndex - startIndex];
            int validPoints = 0;

            for (int i = startIndex; i < endIndex && i < equityCurve.size(); i++) {
                int idx = i - startIndex;
                xPoints[validPoints] = PADDING + idx * (CANDLE_WIDTH + SPACING) + (CANDLE_WIDTH / 2);
                double pct = (equityCurve.get(i) - minEq) / eqRange;
                yPoints[validPoints] = equityY + equityHeight - (int) (pct * equityHeight);
                validPoints++;
            }

            if (validPoints > 1) {
                g2.setColor(equityCurve.get(Math.min(endIndex - 1, equityCurve.size() - 1)) >= 0 ? Color.GREEN.darker() : Color.RED);
                g2.drawPolyline(xPoints, yPoints, validPoints);
                
                if (minEq < 0 && maxEq > 0) {
                    int zeroY = equityY + equityHeight - (int) ((0 - minEq) / eqRange * equityHeight);
                    g2.setColor(Color.GRAY);
                    g2.drawLine(PADDING, zeroY, width, zeroY);
                }
            }
        }

        // Draw Support/Resistance Lines
        if (currentSupport > 0 && currentResistance > 0 && scTime != null) {
            int startX = -1;
            for (int i = startIndex; i < endIndex; i++) {
                if (!data.get(i).timestamp().isBefore(scTime)) {
                    startX = PADDING + (i - startIndex) * (CANDLE_WIDTH + SPACING);
                    break;
                }
            }
            if (startX == -1 && data.get(startIndex).timestamp().isAfter(scTime)) {
                startX = PADDING; // If scTime is to the left of the screen
            }

            if (startX != -1) {
                int ySupport = getY(currentSupport, minPrice, maxPrice, priceHeight);
                int yResistance = getY(currentResistance, minPrice, maxPrice, priceHeight);

                g2.setColor(Color.GREEN);
                g2.drawLine(startX, ySupport, width, ySupport);

                g2.setColor(Color.RED);
                g2.drawLine(startX, yResistance, width, yResistance);
            }
        }

        // Causa Shading
        if (scTime != null && currentSupport > 0 && currentResistance > 0) {
            int startX = -1;
            for (int i = startIndex; i < endIndex; i++) {
                if (!data.get(i).timestamp().isBefore(scTime)) {
                    startX = PADDING + (i - startIndex) * (CANDLE_WIDTH + SPACING);
                    break;
                }
            }
            if (startX == -1 && data.get(startIndex).timestamp().isAfter(scTime)) {
                startX = PADDING;
            }

            if (startX != -1) {
                int ySupport = getY(currentSupport, minPrice, maxPrice, priceHeight);
                int yResistance = getY(currentResistance, minPrice, maxPrice, priceHeight);
                int boxHeight = Math.abs(ySupport - yResistance);
                int boxY = Math.min(ySupport, yResistance);

                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.15f));
                g2.setColor(Color.BLUE);
                g2.fillRect(startX, boxY, width - startX, boxHeight);
                g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 1.0f));
            }
        }

        // Draw Debug Markers (Gray Dots)
        g2.setColor(Color.GRAY);
        for (Vela ignored : ignoredCandidates) {
            for (int i = startIndex; i < endIndex; i++) {
                if (data.get(i).timestamp().equals(ignored.timestamp())) {
                    int x = PADDING + (i - startIndex) * (CANDLE_WIDTH + SPACING) + (CANDLE_WIDTH / 2);
                    int y = getY(ignored.high(), minPrice, maxPrice, priceHeight) - 8;
                    g2.fillOval(x - 3, y - 3, 6, 6);
                }
            }
        }

        // Draw Trade Projections
        float[] dash = {5.0f};
        BasicStroke dashed = new BasicStroke(1.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10.0f, dash, 0.0f);
        BasicStroke solid = new BasicStroke(1.0f);

        if (trades != null) {
            for (Trade t : trades) {
                if (t.isOpen()) {
                    int yEntry = getY(t.getEntryPrice(), minPrice, maxPrice, priceHeight);
                    int yTp = getY(t.getTakeProfit(), minPrice, maxPrice, priceHeight);
                    int ySl = getY(t.getStopLoss(), minPrice, maxPrice, priceHeight);

                    g2.setStroke(dashed);
                    g2.setColor(Color.BLUE);
                    g2.drawLine(PADDING, yEntry, width, yEntry);

                    g2.setColor(Color.GREEN);
                    g2.drawLine(PADDING, yTp, width, yTp);

                    g2.setColor(Color.RED);
                    g2.drawLine(PADDING, ySl, width, ySl);

                    g2.setStroke(solid);
                }
            }
        }

        // Draw Markers
        g2.setFont(new Font("Arial", Font.BOLD, 12));
        for (WyckoffPhaseMarker marker : markers) {
            for (int i = startIndex; i < endIndex; i++) {
                if (data.get(i).timestamp().equals(marker.timestamp())) {
                    int x = PADDING + (i - startIndex) * (CANDLE_WIDTH + SPACING);
                    int y = getY(marker.priceLevel(), minPrice, maxPrice, priceHeight);

                    String label = "";
                    if (marker.state() == State.STOPPING) label = "SC";
                    if (marker.state() == State.CONSTRUCTION) label = "AR";
                    if (marker.state() == State.TESTING) label = "SPRING / LPS";

                    g2.setColor(Color.BLUE);
                    g2.drawString(label, x - 5, y - 5);
                }
            }
        }

        // Draw FSM HUD
        g2.setColor(Color.BLACK);
        g2.setFont(new Font("Arial", Font.BOLD, 14));
        String stateName = currentState != null ? currentState.name() : "WARMUP";
        
        String rangeAtrRatio = "N/A";
        if (currentAtr > 0 && currentResistance > 0 && currentSupport > 0) {
            double rangeHeight = currentResistance - currentSupport;
            rangeAtrRatio = String.format("%.1f", rangeHeight / currentAtr);
        }

        String hudText = "Current State: " + stateName + " | ATR: " + String.format("%.5f", currentAtr) + " | Range/ATR: " + rangeAtrRatio;
        g2.drawString(hudText, PADDING, 20);
    }

    private int getY(double price, double minPrice, double maxPrice, int priceHeight) {
        double range = maxPrice - minPrice;
        if (range == 0) range = 1;
        double pct = (price - minPrice) / range;
        return (int) (priceHeight - PADDING - (pct * (priceHeight - 2 * PADDING)));
    }
}
