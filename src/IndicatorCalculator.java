import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * Computes a simple moving average per stock symbol from historical data.
 * Each symbol's average is computed as a separate task, submitted to a
 * thread pool whose size the user can configure from the GUI - this is
 * what satisfies the "configurable number of threads" bonus requirement.
 *
 * This class does NOT touch the GUI directly. Progress is reported through
 * a callback interface instead, so this class stays reusable and testable
 * without needing Swing at all.
 */
public class IndicatorCalculator {

    /**
     * Simple callback so this class can report progress without knowing
     * anything about Swing. The caller (StockDashboard) decides what to
     * do with the percentage - in our case, update a JProgressBar.
     */
    public interface ProgressListener {
        void onProgress(int percentComplete);
    }

    /**
     * @param historySnapshot a COPY of the historical quotes, taken at one
     *                        moment in time, so the calculation isn't
     *                        corrupted by data changing underneath it.
     * @param threadPoolSize  how many threads to use for the per-symbol
     *                        calculations, configurable from the GUI.
     * @param progressListener called after each symbol finishes, with the
     *                        running percentage complete (0-100).
     */
    public Map<String, Double> calculateMovingAverages(
            List<StockQuote> historySnapshot,
            int threadPoolSize,
            ProgressListener progressListener) throws InterruptedException {

        Map<String, List<StockQuote>> bySymbol = historySnapshot.stream()
                .collect(Collectors.groupingBy(StockQuote::getSymbol));

        Map<String, Double> result = new ConcurrentHashMap<>();
        int totalSymbols = bySymbol.size();
        AtomicInteger completedCount = new AtomicInteger(0);

        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, threadPoolSize));

        try {
            for (Map.Entry<String, List<StockQuote>> entry : bySymbol.entrySet()) {
                String symbol = entry.getKey();
                List<StockQuote> quotes = entry.getValue();

                pool.submit(() -> {
                    simulateHeavyWork();

                    double average = quotes.stream()
                            .mapToDouble(StockQuote::getPrice)
                            .average()
                            .orElse(0.0);

                    result.put(symbol, average);

                    int done = completedCount.incrementAndGet();
                    int percent = (int) ((done / (double) totalSymbols) * 100);
                    if (progressListener != null) {
                        progressListener.onProgress(percent);
                    }
                });
            }

            pool.shutdown();
            boolean finishedInTime = pool.awaitTermination(30, TimeUnit.SECONDS);
            if (!finishedInTime) {
                throw new InterruptedException("Indicator calculation timed out");
            }
        } finally {
            pool.shutdownNow();
        }

        return result;
    }

    private void simulateHeavyWork() {
        try {
            Thread.sleep(1500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}