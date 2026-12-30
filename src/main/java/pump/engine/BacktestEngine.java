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
    private ReversalWatch watch;
    private BigDecimal firstHigh;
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
        if (sizer.config().entryMode().waitsForConfirmation())
            watch = new ReversalWatch(candle, sizer.config());
        else if (sizer.config().entryMode() == EntryMode.LIMIT)
            order = sizer.size(active.time(), active.referencePrice(), active.signalClose());
    }

    private void processEntry(Candle candle) {
        if (firstHigh == null) firstHigh = candle.high();
        // A gap can invalidate the setup before the next executable price.
        if (watch != null && watch.confirmedAt() != null && !watch.permitsEntry(candle.open())) {
            watch.rejectOpen();
            if (watch.expired()) {
                recordSignal(Status.UNCONFIRMED, null);
                return;
            }
        }
        if (watch != null && watch.confirmedAt() == null) {
            watch.observe(candle, nextMinute);
            if (watch.expired()) recordSignal(Status.UNCONFIRMED, null);
            // Confirmation uses the close. Only the next open can be traded.
            return;
        }
        if (sizer.config().entryMode() != EntryMode.LIMIT) {
            BigDecimal stopReference = watch == null ? candle.open() : watch.peak();
            order = sizer.sizeAtPrice(active, candle.open(), stopReference);
            if (order.tradable()) position = new Position(order, candle.time(), candle.high());
        } else if (order.tradable()) {
            position = executor.execute(order, candle);
        }
        if (position == null) {
            Status status = order.tradable() ? Status.NO_FILL : Status.SKIPPED_SIZE;
            recordSignal(status, null);
        }
    }

    private void evaluateExit(Candle candle) {
        Exit decision = exit.evaluate(position, candle);
        if (decision.equals(Exit.HOLD)) return;
        Trade trade = pnl.close(position, decision, candle.time());
        recordSignal(decision.reason(), trade);
    }

    private void interruptEpisode() {
        if (active == null) return;
        recordSignal(order == null || order.tradable() ? Status.INCOMPLETE : Status.SKIPPED_SIZE, null);
    }

    private void recordSignal(Status status, Trade trade) {
        signals.add(new Signal(active, order, firstHigh, status, position, trade,
                watch == null ? null : watch.peak(), watch == null ? null : watch.confirmedAt(),
                watch == null ? null : watch.lastCheck(), watch == null ? null : watch.votes()));
        firstHigh = null;
        watch = null;
        order = null;
        active = null;
        position = null;
    }

    public Journal finish() {
        interruptEpisode();
        return new Journal(gaps, raw, suppressed, List.copyOf(signals));
    }
}
