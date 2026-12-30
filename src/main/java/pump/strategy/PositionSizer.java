package pump.strategy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import pump.config.StrategyConfig;
import pump.model.Order;
import pump.model.Pump;

public record PositionSizer(StrategyConfig config) {
    public Order size(Instant time, BigDecimal referencePrice, BigDecimal signalClose) {
        BigDecimal limit = adjust(signalClose, config.entryOffsetPct(), RoundingMode.CEILING);
        return sizeAtPrice(new Pump(time, referencePrice, signalClose), limit);
    }

    public Order sizeAtPrice(Pump pump, BigDecimal entryPrice) {
        return sizeAtPrice(pump, entryPrice, entryPrice);
    }

    public Order sizeAtPrice(Pump pump, BigDecimal entryPrice, BigDecimal stopReference) {
        BigDecimal stop = adjust(stopReference, config.stopLossPct(), RoundingMode.CEILING);
        BigDecimal take = adjust(entryPrice, config.takeProfitPct().negate(), RoundingMode.FLOOR);
        // A gap through the planned stop leaves no valid short to size.
        if (entryPrice.compareTo(stop) >= 0)
            return new Order(pump.time(), pump.referencePrice(), pump.signalClose(), entryPrice, stop, take, BigDecimal.ZERO);
        BigDecimal buyback = stop.add(config.slippage());
        BigDecimal loss = buyback.subtract(entryPrice).add(entryPrice.add(buyback).multiply(config.feeRate()));
        BigDecimal cap = config.capitalUsdt().multiply(config.leverage());
        BigDecimal step = config.quantityStep();
        BigDecimal riskSteps = config.riskUsdt().divide(loss.multiply(step), 0, RoundingMode.FLOOR);
        BigDecimal capitalSteps = cap.divide(entryPrice.multiply(step), 0, RoundingMode.FLOOR);
        BigDecimal quantity = riskSteps.min(capitalSteps).multiply(step);
        if (quantity.multiply(loss).compareTo(config.riskUsdt()) > 0 || quantity.multiply(entryPrice).compareTo(cap) > 0)
            throw new IllegalStateException("Position exceeds budget");
        return new Order(pump.time(), pump.referencePrice(), pump.signalClose(), entryPrice, stop, take, quantity);
    }

    private BigDecimal adjust(BigDecimal price, BigDecimal pct, RoundingMode rounding) {
        BigDecimal target = price.multiply(BigDecimal.ONE.add(pct.movePointLeft(2)));
        return target.divide(config.tickSize(), 0, rounding).multiply(config.tickSize());
    }
}
