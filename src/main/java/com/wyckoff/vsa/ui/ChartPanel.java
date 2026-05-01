package com.wyckoff.vsa.ui;

import com.wyckoff.vsa.CausaZone;
import com.wyckoff.vsa.State;
import com.wyckoff.vsa.Trade;
import com.wyckoff.vsa.Vela;
import com.wyckoff.vsa.WyckoffPhaseMarker;

import javax.swing.JPanel;
import java.awt.AlphaComposite;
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

    private int visibleCandlesCount = 100;
    private int offset = 0;

    private static final int PADDING = 40;
    private static final int CANDLE_WIDTH = 5;
    private static final int SPACING = 2;

    public void updateData(List<Vela> data, List<WyckoffPhaseMarker> markers, List<CausaZone> causaZones) {
        this.data = data;
        this.markers = markers;
        this.causaZones = causaZones;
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

        // Draw Candlesticks
        for (int i = startIndex; i < endIndex; i++) {
            Vela v = data.get(i);
            int x = PADDING + (i - startIndex) * (CANDLE_WIDTH + SPACING);

            int yOpen = getY(v.open(), minPrice, maxPrice, height);
            int yClose = getY(v.close(), minPrice, maxPrice, height);
            int yHigh = getY(v.high(), minPrice, maxPrice, height);
            int yLow = getY(v.low(), minPrice, maxPrice, height);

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
        }

        // Draw Markers
        g2.setFont(new Font("Arial", Font.BOLD, 12));
        for (WyckoffPhaseMarker marker : markers) {
            for (int i = startIndex; i < endIndex; i++) {
                if (data.get(i).timestamp().equals(marker.timestamp())) {
                    int x = PADDING + (i - startIndex) * (CANDLE_WIDTH + SPACING);
                    int y = getY(marker.priceLevel(), minPrice, maxPrice, height);

                    String label = "";
                    if (marker.state() == State.STOPPING) label = "SC";
                    if (marker.state() == State.CONSTRUCTION) label = "AR";
                    if (marker.state() == State.TESTING) label = "SPRING";

                    g2.setColor(Color.BLUE);
                    g2.drawString(label, x - 5, y - 5);
                }
            }
        }
    }

    private int getY(double price, double minPrice, double maxPrice, int height) {
        double range = maxPrice - minPrice;
        double pct = (price - minPrice) / range;
        return (int) (height - PADDING - (pct * (height - 2 * PADDING)));
    }
}
