import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;

public class StockDashboard extends JFrame {

    // ---- shared state between threads ----
    private final BlockingQueue<StockQuote> quoteQueue = new ArrayBlockingQueue<>(100);
    private final List<StockQuote> historyStore = new CopyOnWriteArrayList<>();

    private QuoteProducer producer;
    private Thread producerThread;

    // ---- GUI components ----
    private JButton startButton;
    private JButton stopButton;
    private JButton calculateButton;
    private JSlider speedSlider;
    private JSpinner threadPoolSpinner; // bonus: configurable thread pool size
    private JTextArea quoteDisplay;
    private JTextArea indicatorDisplay;
    private PriceChartPanel chartPanel; // bonus: custom-drawn chart
    private JLabel statusBar;
    private JProgressBar progressBar;

    private javax.swing.Timer guiUpdateTimer;

    public StockDashboard() {
        super("Real-Time Stock Market Dashboard");
        buildUI();
        wireUpBehaviour();
    }

    private void buildUI() {
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setSize(750, 650);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(8, 8));

        // --- top control panel ---
        JPanel controlPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        startButton = new JButton("Start Data Feed");
        stopButton = new JButton("Stop Data Feed");
        calculateButton = new JButton("Calculate Indicators");
        stopButton.setEnabled(false);

        speedSlider = new JSlider(100, 2000, 500);
        speedSlider.setToolTipText("Delay between quotes (ms)");

        // Bonus: lets the user pick how many threads the indicator
        // calculation uses (1 to 6), demonstrating configurable concurrency.
        threadPoolSpinner = new JSpinner(new SpinnerNumberModel(2, 1, 6, 1));
        threadPoolSpinner.setToolTipText("Number of threads for indicator calculation");

        controlPanel.add(startButton);
        controlPanel.add(stopButton);
        controlPanel.add(calculateButton);
        controlPanel.add(new JLabel("  Speed (delay ms):"));
        controlPanel.add(speedSlider);
        controlPanel.add(new JLabel("  Calc threads:"));
        controlPanel.add(threadPoolSpinner);

        // --- center: live quote display ---
        quoteDisplay = new JTextArea();
        quoteDisplay.setEditable(false);
        quoteDisplay.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        JScrollPane quoteScroll = new JScrollPane(quoteDisplay);
        quoteScroll.setBorder(BorderFactory.createTitledBorder("Live Quotes"));

        // --- indicator display: text + chart in tabs ---
        indicatorDisplay = new JTextArea(6, 40);
        indicatorDisplay.setEditable(false);
        indicatorDisplay.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        JScrollPane indicatorScroll = new JScrollPane(indicatorDisplay);

        chartPanel = new PriceChartPanel();

        JTabbedPane indicatorTabs = new JTabbedPane();
        indicatorTabs.addTab("Text", indicatorScroll);
        indicatorTabs.addTab("Chart", chartPanel);
        indicatorTabs.setBorder(BorderFactory.createTitledBorder("Indicators"));

        progressBar = new JProgressBar(0, 100);
        progressBar.setStringPainted(true);
        progressBar.setVisible(false);

        JPanel southPanel = new JPanel(new BorderLayout());
        southPanel.add(indicatorTabs, BorderLayout.CENTER);
        southPanel.add(progressBar, BorderLayout.NORTH);

        JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, quoteScroll, southPanel);
        splitPane.setResizeWeight(0.55);

        statusBar = new JLabel("Status: Idle");
        statusBar.setBorder(BorderFactory.createEtchedBorder());

        add(controlPanel, BorderLayout.NORTH);
        add(splitPane, BorderLayout.CENTER);
        add(statusBar, BorderLayout.SOUTH);
    }

    private void wireUpBehaviour() {
        startButton.addActionListener(e -> startFeed());
        stopButton.addActionListener(e -> stopFeed());
        calculateButton.addActionListener(e -> runIndicatorCalculation());

        speedSlider.addChangeListener(e -> {
            if (producer != null) {
                producer.setDelayMillis(speedSlider.getValue());
            }
        });

        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                shutdownAndExit();
            }
        });

        guiUpdateTimer = new javax.swing.Timer(100, e -> drainQueueToDisplay());
    }

    private void startFeed() {
        producer = new QuoteProducer(quoteQueue, historyStore);
        producer.setDelayMillis(speedSlider.getValue());
        producerThread = new Thread(producer, "quote-producer-thread");
        producerThread.start();

        guiUpdateTimer.start();

        startButton.setEnabled(false);
        stopButton.setEnabled(true);
        statusBar.setText("Status: Data feed active");
    }

    private void stopFeed() {
        if (producer != null) {
            producer.stop();
            producerThread.interrupt();
        }
        guiUpdateTimer.stop();

        startButton.setEnabled(true);
        stopButton.setEnabled(false);
        statusBar.setText("Status: Idle");
    }

    /**
     * Runs on the EDT every 100ms. Drains the queue into the display, and
     * also checks for dropped quotes (queue overflow) to demonstrate the
     * error-handling bonus requirement - if the producer ever outpaces the
     * GUI, we now tell the user instead of silently losing data.
     */
    private void drainQueueToDisplay() {
        StockQuote quote;
        StringBuilder batch = new StringBuilder();
        int count = 0;
        while ((quote = quoteQueue.poll()) != null) {
            batch.append(quote).append("\n");
            count++;
        }
        if (count > 0) {
            quoteDisplay.append(batch.toString());
            quoteDisplay.setCaretPosition(quoteDisplay.getDocument().getLength());
        }

        if (producer != null && producer.getDroppedCount() > 0) {
            statusBar.setText("Status: Data feed active - WARNING, queue overflow, "
                    + producer.getDroppedCount() + " quote(s) dropped");
        }
    }

    /**
     * Kicks off the heavy calculation using a SwingWorker, now with real
     * (determinate) progress updates and a configurable thread pool size,
     * plus explicit error handling if the calculation fails.
     */
    private void runIndicatorCalculation() {
        if (historyStore.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "No data yet - start the data feed first, then try again.",
                    "Nothing to calculate",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        calculateButton.setEnabled(false);
        progressBar.setVisible(true);
        progressBar.setIndeterminate(false);
        progressBar.setValue(0);
        statusBar.setText("Status: Calculating indicators...");

        List<StockQuote> snapshot = List.copyOf(historyStore);
        int poolSize = (Integer) threadPoolSpinner.getValue();

        SwingWorker<Map<String, Double>, Integer> worker = new SwingWorker<>() {
            @Override
            protected Map<String, Double> doInBackground() throws Exception {
                IndicatorCalculator calculator = new IndicatorCalculator();
                // publish() is protected on SwingWorker; this lambda call
                // is allowed because we're inside the anonymous subclass.
                return calculator.calculateMovingAverages(snapshot, poolSize, this::publish);
            }

            @Override
            protected void process(List<Integer> chunks) {
                // process() runs on the EDT. We only care about the latest
                // percentage, not every single update in between.
                int latest = chunks.get(chunks.size() - 1);
                progressBar.setValue(latest);
            }

            @Override
            protected void done() {
                try {
                    Map<String, Double> averages = get();
                    StringBuilder sb = new StringBuilder();
                    for (Map.Entry<String, Double> entry : averages.entrySet()) {
                        sb.append(entry.getKey())
                          .append(" moving average: ")
                          .append(String.format("%.2f", entry.getValue()))
                          .append("\n");
                    }
                    indicatorDisplay.setText(sb.toString());
                    chartPanel.setData(snapshot);
                    statusBar.setText("Status: Indicators updated");
                } catch (Exception ex) {
                    // Bonus error handling: surface the failure clearly
                    // instead of letting it disappear silently.
                    statusBar.setText("Status: Error calculating indicators");
                    JOptionPane.showMessageDialog(StockDashboard.this,
                            "Indicator calculation failed: " + ex.getMessage(),
                            "Calculation Error",
                            JOptionPane.ERROR_MESSAGE);
                } finally {
                    progressBar.setVisible(false);
                    calculateButton.setEnabled(true);
                }
            }
        };

        worker.execute();
    }

    private void shutdownAndExit() {
        if (producer != null) {
            producer.stop();
            producerThread.interrupt();
        }
        guiUpdateTimer.stop();
        dispose();
        System.exit(0);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            StockDashboard dashboard = new StockDashboard();
            dashboard.setVisible(true);
        });
    }
}