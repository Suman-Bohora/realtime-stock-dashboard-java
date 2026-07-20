import java.time.LocalTime;
import java.time.format.DateTimeFormatter;


public class StockQuote {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final LocalTime timestamp;
    private final String symbol;
    private final double price;

    public StockQuote(String symbol, double price) {
        this.timestamp = LocalTime.now();
        this.symbol = symbol;
        this.price = price;
    }

    public String getSymbol() {
        return symbol;
    }

    public double getPrice() {
        return price;
    }

    public LocalTime getTimestamp() {
        return timestamp;
    }

    @Override
    public String toString() {
        return timestamp.format(TIME_FORMAT) + "   " + symbol + "   " + String.format("%.2f", price);
    }
}