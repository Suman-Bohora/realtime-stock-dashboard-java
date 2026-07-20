import java.util.Random;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.List;

/**
 * Runs on its own background thread. Its only job is to keep making up
 * stock prices and dropping them into a shared, thread-safe queue.
 *
 * IMPORTANT: this class never touches any GUI component directly.
 * That's the golden rule of Swing (and most GUI frameworks): only the
 * GUI thread is allowed to draw or update the window. This thread just
 * produces data and hands it off safely through the queue.
 */
public class QuoteProducer implements Runnable {

    private static final String[] SYMBOLS = {"AAPL", "GOOG", "MSFT"};

    private final BlockingQueue<StockQuote> outputQueue;
    private final List<StockQuote> historyStore; // shared with the indicator calculator
    private final Random random = new Random();

    // volatile: this flag is written by the GUI thread (Stop button) and
    // read continuously by this background thread. "volatile" guarantees
    // every thread sees the latest value immediately, instead of a stale
    // cached copy - without this, Stop might never actually be noticed.
    private volatile boolean running = true;

    // delayMillis controls how fast quotes are produced; the GUI thread
    // updates this from the speed slider while this thread is running.
    private volatile int delayMillis = 500;

    // simple starting prices per symbol, so prices drift realistically
    // instead of jumping to a totally random number every time
    private final double[] lastPrices = {170.0, 2800.0, 310.0};

    // AtomicInteger: this thread increments it, the GUI thread reads it.
    // Like volatile, but also safe for the increment operation itself
    // (read-modify-write), which a plain volatile int would NOT protect
    // against if two threads ever incremented it at once.
    private final AtomicInteger droppedCount = new AtomicInteger(0);

    public int getDroppedCount() {
        return droppedCount.get();
    }

    public QuoteProducer(BlockingQueue<StockQuote> outputQueue, List<StockQuote> historyStore) {
        this.outputQueue = outputQueue;
        this.historyStore = historyStore;
    }

    public void setDelayMillis(int delayMillis) {
        this.delayMillis = delayMillis;
    }

    public void stop() {
        running = false;
    }

    @Override
    public void run() {
        while (running && !Thread.currentThread().isInterrupted()) {
            int index = random.nextInt(SYMBOLS.length);
            double change = (random.nextDouble() - 0.5) * 2.0; // drift +/- 1.0
            lastPrices[index] = Math.max(1.0, lastPrices[index] + change);

            StockQuote quote = new StockQuote(SYMBOLS[index], lastPrices[index]);

            // historyStore is a thread-safe collection (CopyOnWriteArrayList),
            // so it's safe to add here while the indicator thread reads it
            // elsewhere at the same time.
            historyStore.add(quote);

            boolean accepted = outputQueue.offer(quote);
            if (!accepted) {
                // Queue is full - the GUI thread isn't draining fast enough.
                // We deliberately DON'T block forever here (that would freeze
                // this thread); we just drop this one quote and count it, so
                // the GUI can detect and report the problem to the user.
                droppedCount.incrementAndGet();
            }

            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
                // Someone wants this thread to stop (graceful shutdown) -
                // restore the interrupt flag and exit the loop cleanly.
                Thread.currentThread().interrupt();
                break;
            }
        }
    }
}