import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.stream.Collectors;

/**
 * Computes a simple moving average per stock symbol from historical data.
 * Deliberately takes a few seconds, simulating a "heavy" calculation
 * (in a real system this might be RSI, MACD, volatility, etc).
 *
 * This class does NOT touch the GUI. It just takes data in and returns
 * a result. Whoever calls it (a SwingWorker, in our case) is responsible
 * for getting that result back to the GUI thread safely.
 */
public class IndicatorCalculator {

    /**
     * @param historySnapshot a COPY of the historical quotes, taken at one
     *                        moment in time. We work on a snapshot rather
     *                        than the live, still-growing list so the
     *                        calculation isn't corrupted by data changing
     *                        underneath it mid-calculation.
     */
    public Map<String, Double> calculateMovingAverages(List<StockQuote> historySnapshot) {
        Map<String, Double> result = new HashMap<>();

        Map<String, List<StockQuote>> bySymbol = historySnapshot.stream()
                .collect(Collectors.groupingBy(StockQuote::getSymbol));

        for (Map.Entry<String, List<StockQuote>> entry : bySymbol.entrySet()) {
            // Simulate a genuinely heavy computation so the "background
            // thread, don't freeze the GUI" requirement actually means
            // something during a demo/viva.
            simulateHeavyWork();

            double average = entry.getValue().stream()
                    .mapToDouble(StockQuote::getPrice)
                    .average()
                    .orElse(0.0);

            result.put(entry.getKey(), average);
        }

        return result;
    }

    private void simulateHeavyWork() {
        try {
            Thread.sleep(1500); // pretend this symbol's average took real effort to compute
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}