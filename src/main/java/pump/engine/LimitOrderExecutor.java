package pump.engine;

import java.math.BigDecimal;
import pump.config.StrategyConfig;
import pump.model.Candle;
import pump.model.Order;
import pump.model.Position;

public record LimitOrderExecutor(StrategyConfig config) {
    public Position execute(Order order, Candle candle) {
        BigDecimal required = order.entryPrice().add(config.tickSize().multiply(BigDecimal.valueOf(config.fillThroughTicks())));
        if (!candle.time().equals(order.time()) || candle.high().compareTo(required) < 0) return null;
        return new Position(order, candle.time(), candle.high());
    }
}
