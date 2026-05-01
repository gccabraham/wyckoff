package com.wyckoff.vsa.ui;

import com.wyckoff.vsa.Trade;

import javax.swing.table.AbstractTableModel;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class TradeTableModel extends AbstractTableModel {
    private final String[] columns = {"Entry Time", "Entry Price", "Exit Time", "Exit Price", "PnL", "Reason"};
    private List<Trade> trades = new ArrayList<>();
    private final DateTimeFormatter dtf = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public void setTrades(List<Trade> trades) {
        this.trades = trades;
        fireTableDataChanged();
    }

    @Override
    public int getRowCount() {
        return trades.size();
    }

    @Override
    public int getColumnCount() {
        return columns.length;
    }

    @Override
    public String getColumnName(int column) {
        return columns[column];
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        Trade t = trades.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> t.getEntryTime() != null ? t.getEntryTime().format(dtf) : "";
            case 1 -> String.format("%.2f", t.getEntryPrice());
            case 2 -> t.getExitTime() != null ? t.getExitTime().format(dtf) : "OPEN";
            case 3 -> t.getExitPrice() > 0 ? String.format("%.2f", t.getExitPrice()) : "-";
            case 4 -> String.format("%.2f", t.getPnl());
            case 5 -> t.getReason();
            default -> "";
        };
    }
}
