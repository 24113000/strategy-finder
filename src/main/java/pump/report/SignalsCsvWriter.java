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
import pump.config.EntryMode;
import pump.model.Pump;
import pump.model.ExhaustionCheck;
import pump.model.Order;
import pump.model.Signal;
import pump.model.Trade;
import pump.model.VolumeCheck;

public record SignalsCsvWriter(EntryMode mode) {
    private static final String HEADER = "signal_time_utc,window_open,signal_close,pump_pct,%s,"
            + "first_minute_high,status,entry_bar_utc,quantity,stop_price,take_price,exit_bar_utc,"
            + "exit_price,gross_pnl_usdt,fees_usdt,net_pnl_usdt";

    public void write(Path file, List<Signal> signals) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(file)) {
            writer.write(HEADER.formatted(switch (mode) {
                case LIMIT -> "limit_price";
                case MARKET -> "entry_price";
                case EXHAUSTION -> "pump_peak,confirmation_time_utc,entry_price,volume_check_utc,volume_drop_pct,buy_ratio_pct,"
                        + "divergence,low_buy_ratio,long_upper_wick,close_near_peak,votes";
                case REVERSAL -> "pump_peak,confirmation_time_utc,entry_price,volume_check_utc,volume_drop_pct,buy_ratio_pct";
            }) + "\n");
            for (Signal signal : signals) {
                Pump pump = signal.pump();
                Order order = signal.order();
                BigDecimal pct = pump.signalClose().subtract(pump.referencePrice()).movePointRight(2)
                        .divide(pump.referencePrice(), 4, RoundingMode.HALF_UP);
                StringJoiner fields = new StringJoiner(",");
                BigDecimal price = mode != EntryMode.LIMIT && signal.position() == null ? null : order.entryPrice();
                append(fields, pump.time(), pump.referencePrice(), pump.signalClose(), pct);
                if (mode.waitsForConfirmation()) append(fields, signal.peak(), signal.confirmedAt());
                append(fields, price);
                if (mode.waitsForConfirmation()) {
                    VolumeCheck check = signal.volumeCheck();
                    if (check == null) append(fields, "", "", "");
                    else append(fields, check.time(), check.dropPct(), check.buyRatioPct());
                }
                if (mode == EntryMode.EXHAUSTION) {
                    ExhaustionCheck check = signal.exhaustion();
                    if (check == null) append(fields, "", "", "", "", "");
                    else append(fields, check.divergence(), check.lowBuyRatio(), check.longUpperWick(),
                            check.closeNearPeak(), check.votes());
                }
                append(fields, signal.firstHigh(), signal.status());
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
