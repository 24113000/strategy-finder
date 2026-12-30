package pump.engine;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import pump.config.EntryMode;
import pump.model.*;
import pump.strategy.*;

public class BacktestEngine implements CandleProcessor {
    private final EntryStrategy entry;
    private final PositionSizer sizer;
    private final LimitOrderExecutor executor;
    private final ExitStrategy exit;
    private final PnlCalculator pnl;
    private final List<Signal> signals = new ArrayList<>();
    private int gaps, raw, suppressed;
    private Instant nextMinute;
    private Pump active;
    private PumpConfirmation confirmation;
    private BigDecimal confirmationClose;
    private Order order;
    private Position position;

    public BacktestEngine(EntryStrategy entry, PositionSizer sizer, LimitOrderExecutor executor,
                          ExitStrategy exit, PnlCalculator pnl) {
        this.entry = entry;
        this.sizer = sizer;
        this.executor = executor;
        this.exit = exit;
        this.pnl = pnl;
    }

    public void onCandle(Candle candle) {
        boolean gap = nextMinute != null && !nextMinute.equals(candle.time());
        nextMinute = candle.time().plus(Duration.ofMinutes(1));
        if (gap) {
            gaps++;
            interruptEpisode();
        }
        if (active != null && position == null) processEntry(candle);
        if (position != null) evaluateExit(candle);

        EntryDecision decision = entry.evaluate(candle, gap);
        if (!decision.raw()) return;
        raw++;
        if (decision.pump() == null || active != null) {
            suppressed++;
            return;
        }
        active = decision.pump();
        if (sizer.config().entryMode() == EntryMode.CONFIRMED_OPEN)
            confirmation = new PumpConfirmation(active);
        else
            order = sizer.size(active.time(), active.referencePrice(), active.signalClose());
    }

    private void processEntry(Candle candle) {
        if (confirmation != null) {
            if (candle.time().isBefore(confirmation.entryTime())) {
                if (nextMinute.equals(confirmation.entryTime())) {
                    confirmationClose = candle.close();
                    if (!confirmation.confirmed(confirmationClose)) recordSignal(Status.UNCONFIRMED, null, null);
                }
                return;
            }
            // Only the next bar's open is executable after observing the second close.
            order = sizer.sizeAtPrice(active, candle.open());
        }
        if (!order.tradable()) {
            recordSignal(Status.SKIPPED_SIZE, candle.high(), null);
            return;
        }
        position = confirmation == null ? executor.execute(order, candle)
                : new Position(order, candle.time(), candle.high());
        if (position == null) recordSignal(Status.NO_FILL, candle.high(), null);
    }

    private void evaluateExit(Candle candle) {
        Exit decision = exit.evaluate(position, candle);
        if (decision.equals(Exit.HOLD)) return;
        Trade trade = pnl.close(position, decision, candle.time());
        recordSignal(decision.reason(), position.firstHigh(), trade);
    }

    private void interruptEpisode() {
        if (active == null) return;
        Status status = order != null && !order.tradable() ? Status.SKIPPED_SIZE : Status.INCOMPLETE;
        recordSignal(status, position == null ? null : position.firstHigh(), null);
    }

    private void recordSignal(Status status, BigDecimal firstHigh, Trade trade) {
        signals.add(new Signal(active, confirmationClose, order, firstHigh, status, position, trade));
        active = null;
        confirmation = null;
        confirmationClose = null;
        order = null;
        position = null;
    }

    public Journal finish() {
        interruptEpisode();
        return new Journal(gaps, raw, suppressed, List.copyOf(signals));
    }
}
