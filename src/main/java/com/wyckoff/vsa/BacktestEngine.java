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
    private int candlesInUpperHalf = 0;
    private double breakoutVolume = 0;
    private final List<Vela> ignoredCandidates = new ArrayList<>();
    private final java.util.Map<LocalDateTime, Double> zScores = new java.util.HashMap<>();
    private double currentAtr = 0;
    private final List<Double> equityCurve = new ArrayList<>();
    private double realizedPnl = 0;

    private final DateTimeFormatter[] dateFormats = {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd")
    };

    private UIUpdateListener uiListener;

    public interface UIUpdateListener {
        void onUpdate(List<Vela> chartData, List<WyckoffPhaseMarker> markers,
                      List<Trade> trades, List<CausaZone> causaZones,
                      double currentSupport, double currentResistance, LocalDateTime scTime,
                      List<Vela> ignoredCandidates, java.util.Map<LocalDateTime, Double> zScores,
                      State currentState, double currentAtr, List<Double> equityCurve);
        void onFinished(int recordCount);
        void onLog(String message);
    }

    public BacktestEngine(UIUpdateListener uiListener) {
        this.vsaEngine = new VSAEngine(20, 14);
        this.tradeManager = new TradeManager();
        this.uiListener = uiListener;
    }

    private void logMsg(String msg) {
        System.out.println(msg);
        if (uiListener != null) {
            uiListener.onLog(msg);
        }
    }

    public void runBacktest(String csvFilePath) {
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        executor.submit(() -> {
            int finalRecordCount = 0;
            try (CSVReader reader = new CSVReader(new FileReader(csvFilePath))) {
                String[] line;
                boolean isHeader = true;
                int recordCount = 0;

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
                    if (tradeManager.hasOpenTrade()) {
                        currentTrades.add(tradeManager.getCurrentTrade());
                    }
                    final List<CausaZone> currentCausaZones = new ArrayList<>(causaZones);
                    if (scTime != null && springTime != null) {
                        currentCausaZones.add(new CausaZone(scTime, springTime));
                    } else if (scTime != null) {
                         // Spring time is not defined yet but we have SC time
                         currentCausaZones.add(new CausaZone(scTime, v.timestamp()));
                    }

                    SwingUtilities.invokeLater(() -> {
                        if (uiListener != null) {
                            uiListener.onUpdate(currentChartData, currentMarkers, currentTrades, currentCausaZones, 
                                                support, resistance, scTime, new ArrayList<>(ignoredCandidates), 
                                                new java.util.HashMap<>(zScores), state, currentAtr, new ArrayList<>(equityCurve));
                        }
                    });
                    recordCount++;
                }
                finalRecordCount = recordCount;
                logMsg("CSV leído correctamente. Cantidad de registros: " + recordCount);

            } catch (IOException | CsvValidationException e) {
                e.printStackTrace();
            }

            final int count = finalRecordCount;
            SwingUtilities.invokeLater(() -> {
                if (uiListener != null) {
                    uiListener.onFinished(count);
                }
            });
        });
    }

    private void processVela(Vela v, double zVol, double atr) {
        if (chartData.size() < 21) return; // Warm-up period for VSA indicators
        
        zScores.put(v.timestamp(), zVol);
        currentAtr = atr;

        double floatingPnl = 0;
        if (tradeManager.hasOpenTrade()) {
            floatingPnl = v.close() - tradeManager.getCurrentTrade().getEntryPrice();
            tradeManager.updateStops(v, atr, resistance - support);
            
            Trade closedTrade = tradeManager.checkExit(v);
            if (closedTrade != null) {
                tradeHistory.add(closedTrade);
                realizedPnl += closedTrade.getPnl();
                floatingPnl = 0;
                logMsg("Trade Closed: PnL " + String.format("%.4f", closedTrade.getPnl()));
                if (closedTrade.getPnl() > 0) {
                    state = State.REACCUMULATION_SEARCH;
                    support = 0; resistance = 0; scTime = null; springTime = null; candlesInUpperHalf = 0;
                    logMsg("Transition to REACCUMULATION_SEARCH (Profitable trade closed)");
                } else {
                    resetFSM();
                }
            }
        }
        
        equityCurve.add(realizedPnl + floatingPnl);
        
        if (tradeManager.hasOpenTrade()) return; // In MARKUP, wait until trade is closed

        switch (state) {
            case TRENDING -> {
                double climaxThreshold = vsaEngine.getClimaxThreshold(atr);
                if (zVol > climaxThreshold && v.isBearish()) {
                    state = State.STOPPING;
                    support = v.low();
                    climaxZ = zVol;
                    scTime = v.timestamp();
                    markers.add(new WyckoffPhaseMarker(v.timestamp(), State.STOPPING, v.low()));
                    logMsg("Transition TRENDING -> STOPPING (SC) at " + v.timestamp() + " (Z-Score: " + String.format("%.2f", zVol) + ", Threshold: " + String.format("%.1f", climaxThreshold) + ")");
                }
            }
            case REACCUMULATION_SEARCH -> {
                if (v.isBearish() && zVol > 1.0) {
                    state = State.STOPPING;
                    support = v.low();
                    climaxZ = zVol;
                    scTime = v.timestamp();
                    markers.add(new WyckoffPhaseMarker(v.timestamp(), State.STOPPING, v.low()));
                    logMsg("Transition REACCUMULATION_SEARCH -> STOPPING (SC) at " + v.timestamp() + " (Z-Score: " + String.format("%.2f", zVol) + ")");
                }
            }
            case STOPPING -> {
                if (v.isBullish() && v.close() > support) {
                    resistance = v.high();
                    double rangeHeight = resistance - support;
                    if (rangeHeight > 1.5 * atr) {
                        state = State.CONSTRUCTION;
                        markers.add(new WyckoffPhaseMarker(v.timestamp(), State.CONSTRUCTION, v.high()));
                        logMsg("Transition S1 -> S2: Automatic Rally detected at " + v.timestamp());
                    } else {
                        logMsg(v.timestamp() + " - Structure ignored: Range height (" + String.format("%.5f", rangeHeight) + ") too small for current volatility (1.5*ATR=" + String.format("%.5f", 1.5*atr) + ")");
                        resetFSM();
                        return;
                    }
                }
            }
            case CONSTRUCTION -> {
                double midPoint = support + (resistance - support) / 2.0;
                double relativeSpread = (atr > 0) ? (v.range() / atr) : 0;
                boolean isNarrow = relativeSpread < 0.8;
                boolean isWide = relativeSpread > 1.0;
                
                if (v.close() > midPoint) {
                    candlesInUpperHalf++;
                } else {
                    candlesInUpperHalf = 0;
                }

                if (v.close() < support - (1.2 * atr)) {
                    logMsg(v.timestamp() + " - Resetting FSM: Price broke significantly below support (-1.2 ATR).");
                    resetFSM();
                    return;
                }

                if (v.low() < support && zVol < climaxZ * 0.5) {
                    state = State.TESTING; // Potential Spring
                    springLow = v.low();
                    breakoutVolume = v.volume();
                    logMsg("Transition S2 -> S3: Spring Potential detected at " + v.timestamp());
                } else if (candlesInUpperHalf > 20 && isNarrow) {
                    state = State.TESTING; // LPS Entry (Absorption)
                    springLow = support;
                    breakoutVolume = 0;
                    logMsg("Transition S2 -> S3: LPS detected by Absorption at " + v.timestamp() + " (Narrow RS: " + String.format("%.2f", relativeSpread) + ")");
                } else if (v.low() > support && v.isBullish() && zVol > 1.0 && isWide) {
                    state = State.TESTING; // Phase D SOS Entry
                    springLow = v.low(); // Set stop loss slightly below SOS candle low
                    breakoutVolume = 0;
                    logMsg("Transition S2 -> S4: Sign of Strength detected at " + v.timestamp() + " (Z-Score: " + String.format("%.2f", zVol) + ", RS: " + String.format("%.2f", relativeSpread) + ")");
                } else {
                    // Log why candidates might have been ignored
                    if (v.low() > support && v.isBullish() && zVol > 1.0 && !isWide) {
                        ignoredCandidates.add(v);
                        logMsg(v.timestamp() + " - LPS/SOS candidate ignored: Volume OK, but Spread too narrow (RS: " + String.format("%.2f", relativeSpread) + ")");
                    } else if (v.low() > support && v.isBullish() && isWide && zVol <= 1.0) {
                        ignoredCandidates.add(v);
                        logMsg(v.timestamp() + " - LPS/SOS candidate ignored: Volume too low (Z-Score: " + String.format("%.2f", zVol) + ")");
                    }

                    if (v.low() < support && zVol >= climaxZ * 0.5) {
                        logMsg(v.timestamp() + " - Phase B: Dynamic Support adjustment from " + String.format("%.5f", support) + " to " + String.format("%.5f", v.low()));
                        support = v.low();
                    }
                    if (v.high() > resistance) {
                        logMsg(v.timestamp() + " - Phase B: Dynamic Resistance adjustment from " + String.format("%.5f", resistance) + " to " + String.format("%.5f", v.high()));
                        resistance = v.high();
                    }
                }
            }
            case TESTING -> {
                double relativeSpread = (atr > 0) ? (v.range() / atr) : 0;
                if (v.close() > support) {
                    String reason = "Spring";
                    if (breakoutVolume > 0 && v.volume() <= breakoutVolume * 1.1) {
                        if (relativeSpread > 1.2 && v.isBullish()) {
                            reason = "SOS";
                            logMsg(v.timestamp() + " - Spring Volume failed (< 110%), but RS > 1.2 (" + String.format("%.2f", relativeSpread) + "). Entering via SOS fallback.");
                        } else {
                            ignoredCandidates.add(v);
                            logMsg("Spring Failed: Returning volume (" + v.volume() + ") not > 110% of breakout volume (" + breakoutVolume + ") at " + v.timestamp());
                            resetFSM();
                            return;
                        }
                    } else if (breakoutVolume == 0) {
                        reason = "SOS"; // Fallback for LPS entries where breakoutVolume is 0
                    }

                    double rangeHeight = resistance - support;
                    double sl = springLow - (0.5 * atr);
                    double tp = v.close() + (2.0 * rangeHeight);

                    tradeManager.openLong(v, sl, tp, reason);
                    springTime = v.timestamp();
                    markers.add(new WyckoffPhaseMarker(v.timestamp(), State.TESTING, v.low()));

                    state = State.MARKUP;
                    logMsg("Transition to MARKUP (Trade Entered) at " + v.timestamp());
                } else if (v.close() < springLow) {
                    ignoredCandidates.add(v);
                    // Spring failed, went lower, reset
                    resetFSM();
                    logMsg("Spring/LPS Failed, reset FSM at " + v.timestamp());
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
        candlesInUpperHalf = 0;
        breakoutVolume = 0;
    }

    private LocalDateTime parseDate(String dateStr) {
        try {
            return java.time.OffsetDateTime.parse(dateStr).toLocalDateTime();
        } catch (DateTimeParseException e) {
            // Ignore and try other formats
        }
        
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
