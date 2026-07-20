import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.LinkedHashMap;

/**
 * A small custom-drawn line chart, built with plain Graphics2D instead of
 * an external charting library (avoids extra dependencies, and shows an
 * understanding of how basic custom rendering works in Swing).
 *
 * This panel only READS the data it's given when repaint happens - it
 * never touches background threads itself. Whoever calls setData() must
 * do so on the EDT (which StockDashboard already guarantees).
 */
public class PriceChartPanel extends JPanel {

    private static final Color[] LINE_COLORS = {
            new Color(0, 122, 255),
            new Color(255, 69, 58),
            new Color(52, 199, 89)
    };

    private Map<String, List<Double>> seriesData = new LinkedHashMap<>();

    public PriceChartPanel() {
        setBackground(Color.WHITE);
        setPreferredSize(new Dimension(400, 200));
    }

    /**
     * Replace the chart's data. Call this from the EDT only.
     */
    public void setData(List<StockQuote> quotes) {
        Map<String, List<Double>> grouped = new LinkedHashMap<>();
        for (StockQuote q : quotes) {
            grouped.computeIfAbsent(q.getSymbol(), k -> new ArrayList<>()).add(q.getPrice());
        }
        this.seriesData = grouped;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int width = getWidth();
        int height = getHeight();
        int padding = 30;

        if (seriesData.isEmpty()) {
            g2.setColor(Color.GRAY);
            g2.drawString("No data yet - start the feed to see the chart", padding, height / 2);
            return;
        }

        // Each symbol is scaled using its OWN min/max, not a shared one.
        // AAPL trades around $170 and GOOG around $2800 - if they shared one
        // scale, GOOG's absolute size would dwarf AAPL's, and both lines'
        // actual price movements (a few dollars of wiggle) would look flat.
        // Scaling each line independently means every line uses the full
        // height of the chart to show ITS OWN ups and downs clearly - we
        // care about the shape/trend of each stock, not comparing their
        // raw dollar values against each other on one axis.
        int colorIndex = 0;
        int legendY = 15;
        for (Map.Entry<String, List<Double>> entry : seriesData.entrySet()) {
            Color color = LINE_COLORS[colorIndex % LINE_COLORS.length];
            g2.setColor(color);

            List<Double> series = entry.getValue();
            int n = series.size();
            if (n > 1) {
                double seriesMin = Double.MAX_VALUE;
                double seriesMax = Double.MIN_VALUE;
                for (double v : series) {
                    seriesMin = Math.min(seriesMin, v);
                    seriesMax = Math.max(seriesMax, v);
                }
                if (seriesMin == seriesMax) {
                    seriesMax = seriesMin + 1; // avoid divide-by-zero if the price never moved
                }

                int[] xPoints = new int[n];
                int[] yPoints = new int[n];
                for (int i = 0; i < n; i++) {
                    double value = series.get(i);
                    xPoints[i] = padding + (int) ((width - 2 * padding) * (i / (double) (n - 1)));
                    yPoints[i] = height - padding - (int) ((height - 2 * padding) * ((value - seriesMin) / (seriesMax - seriesMin)));
                }
                g2.setStroke(new BasicStroke(2f));
                for (int i = 0; i < n - 1; i++) {
                    g2.drawLine(xPoints[i], yPoints[i], xPoints[i + 1], yPoints[i + 1]);
                }
            }

            // legend entry
            g2.fillRect(width - 90, legendY, 10, 10);
            g2.setColor(Color.BLACK);
            g2.drawString(entry.getKey(), width - 75, legendY + 9);
            legendY += 16;

            colorIndex++;
        }
    }
}