package pump.report;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.Map;
import pump.config.StrategyConfig;
import pump.model.BacktestResult;
import pump.model.Journal;
import pump.model.Signal;
import pump.model.Status;
import pump.model.Trade;
import static java.math.BigDecimal.*;

public record StatisticsCalculator(StrategyConfig config) {
    public Summary calculate(BacktestResult result) {
        Journal journal = result.journal();
        Map<Status, Integer> counts = new EnumMap<>(Status.class);
        for (Status status : Status.values()) counts.put(status, 0);
        int wins = 0, losses = 0, flat = 0, closed = 0;
        BigDecimal gross = ZERO, fees = ZERO, net = ZERO, gains = ZERO, lost = ZERO, drawdown = ZERO;
        BigDecimal peak = config.capitalUsdt();
        for (Signal signal : journal.signals()) {
            counts.merge(signal.status(), 1, Integer::sum);
            Trade trade = signal.trade();
            if (trade == null) continue;
            closed++;
            gross = gross.add(trade.gross());
            fees = fees.add(trade.fees());
            net = net.add(trade.net());
            if (trade.net().signum() > 0) {
                wins++;
                gains = gains.add(trade.net());
            } else if (trade.net().signum() < 0) {
                losses++;
                lost = lost.subtract(trade.net());
            } else flat++;
            BigDecimal balance = config.capitalUsdt().add(net);
            peak = peak.max(balance);
            drawdown = drawdown.max(peak.subtract(balance));
        }
        return new Summary(result.inputRows(), result.uniqueCandles(), result.inputRows() - result.uniqueCandles(),
                journal.gaps(), journal.rawSignals(), journal.suppressedSignals(), journal.signals().size(),
                config.entryMode().waitsForConfirmation() ? counts.get(Status.UNCONFIRMED) : null,
                counts.get(Status.NO_FILL), counts.get(Status.SKIPPED_SIZE), counts.get(Status.INCOMPLETE),
                closed, counts.get(Status.TP), counts.get(Status.SL), counts.get(Status.TIME), wins, losses,
                flat, gross, fees, net, config.capitalUsdt().add(net), ratio(valueOf(wins * 100L), valueOf(closed)),
                ratio(net.movePointRight(2), config.capitalUsdt()), drawdown, ratio(gains, lost));
    }

    private BigDecimal ratio(BigDecimal numerator, BigDecimal denominator) {
        return denominator.signum() == 0 ? null : numerator.divide(denominator, 4, RoundingMode.HALF_UP);
    }
}
