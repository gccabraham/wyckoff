package com.wyckoff.vsa.ui;

import com.wyckoff.vsa.BacktestEngine;
import com.wyckoff.vsa.CausaZone;
import com.wyckoff.vsa.Trade;
import com.wyckoff.vsa.Vela;
import com.wyckoff.vsa.WyckoffPhaseMarker;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.AdjustmentEvent;
import java.awt.event.AdjustmentListener;
import java.io.File;
import java.util.List;

public class MainFrame extends JFrame implements BacktestEngine.UIUpdateListener {
    private final ChartPanel chartPanel;
    private final TradeTableModel tradeTableModel;
    private final JLabel lblPnl;
    private final JLabel lblWinRate;
    private final JButton btnLoadCsv;
    private final JButton btnRun;
    private final JTextArea logArea;

    private String selectedCsvPath;

    public MainFrame() {
        setTitle("Wyckoff VSA Algorithmic Engine");
        setSize(1200, 800);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        // Top Panel
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        btnLoadCsv = new JButton("Load CSV");
        btnRun = new JButton("Run Backtest");
        btnRun.setEnabled(false);
        lblPnl = new JLabel("Total PnL: 0.00");
        lblWinRate = new JLabel("Win Rate: 0.00%");

        topPanel.add(btnLoadCsv);
        topPanel.add(btnRun);
        topPanel.add(Box.createHorizontalStrut(20));
        topPanel.add(lblPnl);
        topPanel.add(Box.createHorizontalStrut(20));
        topPanel.add(lblWinRate);
        add(topPanel, BorderLayout.NORTH);

        // Center Panel (Chart)
        chartPanel = new ChartPanel();
        chartPanel.setBackground(Color.WHITE);

        JScrollBar scrollBar = new JScrollBar(JScrollBar.HORIZONTAL);
        scrollBar.addAdjustmentListener(new AdjustmentListener() {
            @Override
            public void adjustmentValueChanged(AdjustmentEvent e) {
                // Approximate scrolling calculation based on maximum value
                int max = scrollBar.getMaximum();
                int val = scrollBar.getValue();
                // 0 is rightmost (newest data), max is leftmost (oldest data)
                chartPanel.scroll(val - (max/2)); // simplify, let chart panel handle offset directly might be better
                // In a real app we'd map scrollbar value to data offset exactly
            }
        });

        JPanel chartContainer = new JPanel(new BorderLayout());
        chartContainer.add(chartPanel, BorderLayout.CENTER);

        JPanel scrollPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton btnLeft = new JButton("<");
        JButton btnRight = new JButton(">");
        btnLeft.addActionListener(e -> chartPanel.scroll(10)); // Scroll back in time
        btnRight.addActionListener(e -> chartPanel.scroll(-10)); // Scroll forward in time

        scrollPanel.add(btnLeft);
        scrollPanel.add(btnRight);

        chartContainer.add(scrollPanel, BorderLayout.SOUTH);

        add(chartContainer, BorderLayout.CENTER);

        // Bottom Panel (Table and Logs)
        tradeTableModel = new TradeTableModel();
        JTable tradeTable = new JTable(tradeTableModel);
        JScrollPane tableScrollPane = new JScrollPane(tradeTable);
        
        logArea = new JTextArea();
        logArea.setEditable(false);
        
        JPopupMenu popupMenu = new JPopupMenu();
        JMenuItem copyItem = new JMenuItem("Copiar log");
        copyItem.addActionListener(e -> {
            StringSelection stringSelection = new StringSelection(logArea.getText());
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(stringSelection, null);
        });
        JMenuItem clearItem = new JMenuItem("Borrar log");
        clearItem.addActionListener(e -> logArea.setText(""));
        popupMenu.add(copyItem);
        popupMenu.add(clearItem);
        logArea.setComponentPopupMenu(popupMenu);

        JScrollPane logScrollPane = new JScrollPane(logArea);
        logScrollPane.setBorder(BorderFactory.createTitledBorder("System Logs"));
        
        JSplitPane bottomSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, tableScrollPane, logScrollPane);
        bottomSplit.setResizeWeight(0.6);
        bottomSplit.setPreferredSize(new Dimension(1200, 200));
        add(bottomSplit, BorderLayout.SOUTH);

        // Event Listeners
        btnLoadCsv.addActionListener(e -> loadCsv());
        btnRun.addActionListener(e -> runBacktest());
    }

    private void loadCsv() {
        JFileChooser fileChooser = new JFileChooser(new File("."));
        int result = fileChooser.showOpenDialog(this);
        if (result == JFileChooser.APPROVE_OPTION) {
            selectedCsvPath = fileChooser.getSelectedFile().getAbsolutePath();
            btnRun.setEnabled(true);
        }
    }

    private void runBacktest() {
        if (selectedCsvPath == null) return;
        btnRun.setEnabled(false);
        BacktestEngine engine = new BacktestEngine(this);
        engine.runBacktest(selectedCsvPath);
    }

    @Override
    public void onUpdate(List<Vela> chartData, List<WyckoffPhaseMarker> markers,
                         List<Trade> trades, List<CausaZone> causaZones,
                         double currentSupport, double currentResistance, java.time.LocalDateTime scTime,
                         List<Vela> ignoredCandidates, java.util.Map<java.time.LocalDateTime, Double> zScores,
                         com.wyckoff.vsa.State currentState, double currentAtr, List<Double> equityCurve) {
        chartPanel.updateData(chartData, markers, causaZones, currentSupport, currentResistance, scTime, ignoredCandidates, zScores, currentState, currentAtr, trades, equityCurve);
        tradeTableModel.setTrades(trades);

        double totalPnl = 0;
        int wins = 0;
        int closedTrades = 0;
        for (Trade t : trades) {
            if (!t.isOpen()) {
                closedTrades++;
                totalPnl += t.getPnl();
                if (t.getPnl() > 0) wins++;
            }
        }

        double winRate = closedTrades > 0 ? (wins / (double) closedTrades) * 100 : 0.0;

        lblPnl.setText(String.format("Total PnL: %.2f", totalPnl));
        lblWinRate.setText(String.format("Win Rate: %.2f%%", winRate));
    }

    @Override
    public void onFinished(int recordCount) {
        btnRun.setEnabled(true);
        JOptionPane.showMessageDialog(this, "Backtest Completed! Registros leídos: " + recordCount);
    }

    @Override
    public void onLog(String message) {
        SwingUtilities.invokeLater(() -> {
            logArea.append(message + "\n");
            // Auto-scroll to bottom
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            new MainFrame().setVisible(true);
        });
    }
}
