# Wyckoff VSA Backtesting Engine

An institutional-grade algorithmic backtesting engine written in Java, combining the **Wyckoff Method** with **Volume Spread Analysis (VSA)**. The engine uses a Finite State Machine (FSM) to identify accumulation ranges, filter out micro-noise, and execute trades strictly based on professional market operations.

## 📈 Core Features

### Advanced Finite State Machine (FSM)
The algorithm navigates through distinct Wyckoff phases to validate market structure:
- **TRENDING:** Idle state waiting for a high-volume climax event to establish a baseline.
- **STOPPING (SC):** Detects Selling Climaxes using a dynamically adjusted Z-Score threshold.
- **CONSTRUCTION (AR/Phase B):** Establishes the "Causa" (trading range) bounded by Support and Resistance.
- **TESTING (Spring/LPS):** Validates the institutional change of character. Enforces strict volume tests (e.g., returning volume must be >110% of breakout volume) before entering a trade.
- **MARKUP:** The trend-following state where active trades are managed via trailing stops.
- **REACCUMULATION_SEARCH:** Avoids resetting to zero during strong uptrends, actively hunting for smaller continuation flags.

### Adaptive Volatility Filters
To ensure the engine functions across different assets and timeframes, fixed percentages have been replaced with ATR-driven mathematics:
- **Adaptive Climax Threshold:** Maintains a 100-period ATR history. If current volatility is within the bottom 25% of the lookback period, the required Z-Score to trigger a climax drops from `2.0` to `1.2`.
- **Range Quality Filter:** Rejects micro-structures. The distance between Resistance and Support must be at least `1.5 * ATR` to qualify as a valid institutional accumulation.
- **Dynamic Support Reset:** Prevents premature state invalidation during stop-hunting by allowing prices to dip up to `1.2 * ATR` below support before resetting the FSM.

### Smart Profit Protection
- **Aggressive Trailing Stop:** Once in the MARKUP phase, a trailing stop locks in profits at a distance of `1.0 * ATR` behind the highest close.
- **Early Break-even:** Secures the position (risk-free) the moment the floating PnL crosses `0.7 * Range Height`.

## 🖥️ Visual Debugging HUD
The custom Java Swing `ChartPanel` has been transformed into a quantitative forensic tool:
- **3-Pane Split View:** 
  - **Price Action (65%):** Displays candlesticks, the blue semi-transparent "Causa" accumulation box, Phase labels, and active Trade Projections (Entry = Blue, TP = Green, SL = Red).
  - **Volume Z-Score (15%):** Renders volume bars, highlighting climatic volume ($Z_{vol} > 1.5$) in **Purple**.
  - **Live Equity Curve (20%):** Plots a continuous line of your Realized + Floating PnL across the chart (Green = Profit, Red = Loss).
- **Forensic Markers:** Gray dots above specific candles indicate where the FSM evaluated a Spring/LPS candidate but rejected it due to poor volume spread.
- **Real-time Diagnostics:** The top-left corner dynamically renders the current FSM State, ATR value, and Range/ATR ratio.

## 🚀 Getting Started

### Prerequisites
- **Java 21** or higher.
- **Apache Maven**.

### Running the Engine
To compile and launch the visual backtesting interface, run the following command from the root of the project:

```bash
mvn clean compile exec:java "-Dexec.mainClass=com.wyckoff.vsa.ui.MainFrame"
```

### Loading Data
1. Launch the application.
2. Click **Load CSV**.
3. Select your historical data (formatted with `timestamp,open,high,low,close,volume`).
4. Watch the FSM execute the algorithm and draw the forensic analysis in real-time.
