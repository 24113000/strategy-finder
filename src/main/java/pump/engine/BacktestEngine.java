package pump.engine;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import pump.model.Candle;
import pump.model.Journal;
import pump.model.Order;
import pump.model.Position;
import pump.model.Signal;
import pump.model.Status;
import pump.model.Trade;
import pump.strategy.EntryDecision;
import pump.strategy.EntryStrategy;
import pump.strategy.Exit;
import pump.strategy.ExitStrategy;

public class BacktestEngine implements CandleProcessor {
    private final EntryStrategy entry;
    private final LimitOrderExecutor executor;
    private final ExitStrategy exit;
    private final PnlCalculator pnl;
    private final List<Signal> signals = new ArrayList<>();
    private int gaps, raw, suppressed;
    private Instant nextMinute;
    private Order pending;
    private Position position;

    public BacktestEngine(EntryStrategy entry, LimitOrderExecutor executor, ExitStrategy exit, PnlCalculator pnl) {
        this.entry = entry;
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
        if (pending != null) resolveOrder(candle);
        if (position != null) evaluateExit(candle);

        EntryDecision decision = entry.evaluate(candle, gap);
        if (!decision.raw()) return;
        raw++;
        pending = decision.order();
        if (pending == null) suppressed++;
    }

    private void resolveOrder(Candle candle) {
        if (pending.tradable()) position = executor.execute(pending, candle);
        if (position == null) {
            Status status = pending.tradable() ? Status.NO_FILL : Status.SKIPPED_SIZE;
            signals.add(new Signal(pending, candle.high(), status, null, null));
        }
        pending = null;
    }

    private void evaluateExit(Candle candle) {
        Exit decision = exit.evaluate(position, candle);
        if (decision.equals(Exit.HOLD)) return;
        Trade trade = pnl.close(position, decision, candle.time());
        signals.add(new Signal(position.order(), position.firstHigh(), decision.reason(), position, trade));
        position = null;
    }

    private void interruptEpisode() {
        if (pending != null) {
            Status status = pending.tradable() ? Status.INCOMPLETE : Status.SKIPPED_SIZE;
            signals.add(new Signal(pending, null, status, null, null));
            pending = null;
        }
        if (position != null) {
            signals.add(new Signal(position.order(), position.firstHigh(), Status.INCOMPLETE, position, null));
            position = null;
        }
    }

    public Journal finish() {
        interruptEpisode();
        return new Journal(gaps, raw, suppressed, List.copyOf(signals));
    }
}
