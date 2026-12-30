package pump.engine;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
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
        if (order != null && position == null) processEntry(candle);
        if (position != null) evaluateExit(candle);

        EntryDecision decision = entry.evaluate(candle, gap);
        if (!decision.raw()) return;
        raw++;
        if (decision.pump() == null || order != null) {
            suppressed++;
            return;
        }
        Pump pump = decision.pump();
        order = sizer.size(pump.time(), pump.referencePrice(), pump.signalClose());
    }

    private void processEntry(Candle candle) {
        if (order.tradable()) position = executor.execute(order, candle);
        if (position == null) {
            Status status = order.tradable() ? Status.NO_FILL : Status.SKIPPED_SIZE;
            signals.add(new Signal(order, candle.high(), status, null, null));
            order = null;
        }
    }

    private void evaluateExit(Candle candle) {
        Exit decision = exit.evaluate(position, candle);
        if (decision.equals(Exit.HOLD)) return;
        Trade trade = pnl.close(position, decision, candle.time());
        recordSignal(decision.reason(), trade);
    }

    private void interruptEpisode() {
        if (order == null) return;
        recordSignal(order.tradable() ? Status.INCOMPLETE : Status.SKIPPED_SIZE, null);
    }

    private void recordSignal(Status status, Trade trade) {
        BigDecimal firstHigh = position == null ? null : position.firstHigh();
        signals.add(new Signal(order, firstHigh, status, position, trade));
        order = null;
        position = null;
    }

    public Journal finish() {
        interruptEpisode();
        return new Journal(gaps, raw, suppressed, List.copyOf(signals));
    }
}
