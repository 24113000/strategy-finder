package pump.engine;

import java.math.BigDecimal;
import java.time.Instant;
import pump.config.StrategyConfig;
import pump.model.Order;
import pump.model.Position;
import pump.model.Trade;
import pump.strategy.Exit;

public record PnlCalculator(StrategyConfig config) {
    public Trade close(Position position, Exit exit, Instant exitTime) {
        Order order = position.order();
        BigDecimal price = exit.basePrice().add(config.slippage());
        BigDecimal gross = order.quantity().multiply(order.entryPrice().subtract(price));
        BigDecimal fees = order.quantity().multiply(order.entryPrice().add(price)).multiply(config.feeRate());
        return new Trade(exitTime, price, gross, fees);
    }
}
