package pump.strategy;

import java.time.Duration;
import java.time.Instant;
import pump.config.StrategyConfig;
import pump.model.Candle;
import pump.model.Order;
import pump.model.Position;
import pump.model.Status;

public record ShortExitStrategy(StrategyConfig config) implements ExitStrategy {
    public Exit evaluate(Position position, Candle candle) {
        Order order = position.order();
        boolean later = candle.time().isAfter(position.entryTime());
        if (later && candle.open().compareTo(order.stop()) >= 0)
            return new Exit(Status.SL, candle.open());
        if (later && candle.open().compareTo(order.take()) <= 0)
            return new Exit(Status.TP, order.take());

        // With no intrabar ordering, assume the stop was hit first.
        if (candle.high().compareTo(order.stop()) >= 0)
            return new Exit(Status.SL, order.stop());
        // A low before the sell cannot establish a profitable buyback.
        boolean confirmed = later || candle.open().compareTo(order.entryPrice()) >= 0
                || candle.close().compareTo(order.take()) <= 0;
        if (confirmed && candle.low().compareTo(order.take()) <= 0)
            return new Exit(Status.TP, order.take());
        Instant deadline = position.entryTime().plus(Duration.ofMinutes(config.exitAfterMinutes()));
        if (!candle.time().plus(Duration.ofMinutes(1)).isBefore(deadline))
            return new Exit(Status.TIME, candle.close());
        return Exit.HOLD;
    }
}
