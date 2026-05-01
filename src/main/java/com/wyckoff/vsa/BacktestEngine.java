package com.wyckoff.vsa;

import com.opencsv.CSVReader;
import com.opencsv.exceptions.CsvValidationException;

import javax.swing.SwingUtilities;
import java.io.FileReader;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BacktestEngine {
    private State state = State.TRENDING;
    private double support;
    private double resistance;
    private double climaxZ;
    private double springLow;
    private LocalDateTime scTime;
    private LocalDateTime springTime;

    private final VSAEngine vsaEngine;
    private final TradeManager tradeManager;

    private final List<Vela> chartData = new ArrayList<>();
    private final List<Trade> tradeHistory = new ArrayList<>();
    private final List<WyckoffPhaseMarker> markers = new ArrayList<>();
    private final List<CausaZone> causaZones = new ArrayList<>();

    private final DateTimeFormatter[] dateFormats = {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd")
    };

    private UIUpdateListener uiListener;

    public interface UIUpdateListener {
        void onUpdate(List<Vela> chartData, List<WyckoffPhaseMarker> markers,
                      List<Trade> trades, List<CausaZone> causaZones);
        void onFinished();
    }

    public BacktestEngine(UIUpdateListener uiListener) {
        this.vsaEngine = new VSAEngine(20, 14);
        this.tradeManager = new TradeManager();
        this.uiListener = uiListener;
    }

    public void runBacktest(String csvFilePath) {
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        executor.submit(() -> {
            try (CSVReader reader = new CSVReader(new FileReader(csvFilePath))) {
                String[] line;
                boolean isHeader = true;

                while ((line = reader.readNext()) != null) {
                    if (isHeader) {
                        isHeader = false;
                        continue;
                    }

                    if (line.length < 6) continue;

                    LocalDateTime timestamp = parseDate(line[0]);
                    double open = Double.parseDouble(line[1]);
                    double high = Double.parseDouble(line[2]);
                    double low = Double.parseDouble(line[3]);
                    double close = Double.parseDouble(line[4]);
                    double volume = Double.parseDouble(line[5]);

                    Vela v = new Vela(timestamp, open, high, low, close, volume);
                    chartData.add(v);

                    double zVol = vsaEngine.calculateZScore(v);
                    double atr = vsaEngine.calculateATR(v);

                    processVela(v, zVol, atr);

                    // Throttle UI updates or simulation speed if necessary
                    try {
                        Thread.sleep(5); // Optional, for visual effect
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }

                    // Send tick-by-tick update
                    final List<Vela> currentChartData = new ArrayList<>(chartData);
                    final List<WyckoffPhaseMarker> currentMarkers = new ArrayList<>(markers);
                    final List<Trade> currentTrades = new ArrayList<>(tradeHistory);
                    final List<CausaZone> currentCausaZones = new ArrayList<>(causaZones);
                    if (scTime != null && springTime != null) {
                        currentCausaZones.add(new CausaZone(scTime, springTime));
                    } else if (scTime != null) {
                         // Spring time is not defined yet but we have SC time
                         currentCausaZones.add(new CausaZone(scTime, v.timestamp()));
                    }

                    SwingUtilities.invokeLater(() -> {
                        if (uiListener != null) {
                            uiListener.onUpdate(currentChartData, currentMarkers, currentTrades, currentCausaZones);
                        }
                    });
                }

            } catch (IOException | CsvValidationException e) {
                e.printStackTrace();
            }

            SwingUtilities.invokeLater(() -> {
                if (uiListener != null) {
                    uiListener.onFinished();
                }
            });
        });
    }

    private void processVela(Vela v, double zVol, double atr) {
        if (tradeManager.hasOpenTrade()) {
            Trade closedTrade = tradeManager.checkExit(v);
            if (closedTrade != null) {
                tradeHistory.add(closedTrade);
                System.out.println("Trade Closed: " + closedTrade.getPnl());
                resetFSM();
            }
            return; // In MARKUP, wait until trade is closed
        }

        switch (state) {
            case TRENDING -> {
                if (zVol > 2.0 && v.isBearish()) {
                    state = State.STOPPING;
                    support = v.low();
                    climaxZ = zVol;
                    scTime = v.timestamp();
                    markers.add(new WyckoffPhaseMarker(v.timestamp(), State.STOPPING, v.low()));
                    System.out.println("Transition to STOPPING at " + v.timestamp());
                }
            }
            case STOPPING -> {
                if (v.isBullish() && v.close() > support) {
                    resistance = v.high();
                    state = State.CONSTRUCTION;
                    markers.add(new WyckoffPhaseMarker(v.timestamp(), State.CONSTRUCTION, v.high()));
                    System.out.println("Transition to CONSTRUCTION at " + v.timestamp());
                }
            }
            case CONSTRUCTION -> {
                if (v.low() < support && zVol < climaxZ * 0.5) {
                    state = State.TESTING; // Potential Spring
                    springLow = v.low();
                    System.out.println("Transition to TESTING at " + v.timestamp());
                }
            }
            case TESTING -> {
                if (v.close() > support) {
                    double rangeHeight = resistance - support;
                    double sl = springLow - (0.5 * atr);
                    double tp = v.close() + (2.0 * rangeHeight);

                    tradeManager.openLong(v, sl, tp, "Spring Confirmation");
                    springTime = v.timestamp();
                    markers.add(new WyckoffPhaseMarker(v.timestamp(), State.TESTING, v.low()));

                    state = State.MARKUP;
                    System.out.println("Transition to MARKUP (Trade Entered) at " + v.timestamp());
                } else if (v.close() < springLow) {
                    // Spring failed, went lower, reset
                    resetFSM();
                    System.out.println("Spring Failed, reset FSM at " + v.timestamp());
                }
            }
        }
    }

    private void resetFSM() {
        state = State.TRENDING;
        if (scTime != null && springTime != null) {
            causaZones.add(new CausaZone(scTime, springTime));
        }
        support = 0;
        resistance = 0;
        climaxZ = 0;
        springLow = 0;
        scTime = null;
        springTime = null;
    }

    private LocalDateTime parseDate(String dateStr) {
        for (DateTimeFormatter formatter : dateFormats) {
            try {
                return LocalDateTime.parse(dateStr, formatter);
            } catch (DateTimeParseException e) {
                // Try next
            }
        }
        // If it's a date only without time, append time
        try {
            return java.time.LocalDate.parse(dateStr).atStartOfDay();
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Cannot parse date: " + dateStr);
        }
    }
}
