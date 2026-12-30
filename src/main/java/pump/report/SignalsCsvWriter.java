package pump.report;

import java.io.BufferedWriter;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.StringJoiner;
import pump.config.PumpBaseline;
import pump.config.EntryMode;
import pump.model.Pump;
import pump.model.Order;
import pump.model.Signal;
import pump.model.Trade;

public record SignalsCsvWriter(PumpBaseline baseline, EntryMode mode) {
    private static final String HEADER = "signal_time_utc,%s,signal_close,pump_pct,%s,"
            + "first_minute_high,status,entry_bar_utc,quantity,stop_price,take_price,exit_bar_utc,"
            + "exit_price,gross_pnl_usdt,fees_usdt,net_pnl_usdt";

    public void write(Path file, List<Signal> signals) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(file)) {
            boolean confirmed = mode == EntryMode.CONFIRMED_OPEN;
            String reference = baseline == PumpBaseline.WINDOW_LOW ? "window_low" : "window_open";
            String prices = confirmed ? "confirmation_close,entry_price" : "limit_price";
            writer.write(HEADER.formatted(reference, prices) + "\n");
            for (Signal signal : signals) {
                Pump pump = signal.pump();
                Order order = signal.order();
                BigDecimal pct = pump.signalClose().subtract(pump.referencePrice()).movePointRight(2)
                        .divide(pump.referencePrice(), 4, RoundingMode.HALF_UP);
                StringJoiner fields = new StringJoiner(",");
                append(fields, pump.time(), pump.referencePrice(), pump.signalClose(), pct);
                if (confirmed) append(fields, signal.confirmationClose());
                append(fields, order == null ? null : order.limit(),
                        signal.firstHigh(), signal.status());
                if (signal.position() != null)
                    append(fields, signal.position().entryTime(), order.quantity(), order.stop(), order.take());
                else append(fields, "", "", "", "");
                Trade trade = signal.trade();
                if (trade != null)
                    append(fields, trade.exitTime(), trade.exitPrice(), trade.gross(), trade.fees(), trade.net());
                else append(fields, "", "", "", "", "");
                writer.write(fields + "\n");
            }
        }
    }

    private void append(StringJoiner fields, Object... values) {
        for (Object value : values)
            fields.add(value instanceof BigDecimal d ? d.toPlainString() : Objects.toString(value, ""));
    }
}
