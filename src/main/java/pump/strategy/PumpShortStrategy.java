package pump.strategy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import pump.config.StrategyConfig;
import pump.model.Candle;
import pump.model.Pump;

public class PumpShortStrategy implements EntryStrategy {
    private final StrategyConfig config;
    private final ArrayDeque<Candle> window = new ArrayDeque<>();
    private Instant lastRaw;

    public PumpShortStrategy(StrategyConfig config) {
        this.config = config;
    }

    public EntryDecision evaluate(Candle candle, boolean gap) {
        if (gap) window.clear();
        window.addLast(candle);
        if (window.size() > config.windowMinutes()) window.removeFirst();
        if (window.size() < config.windowMinutes()) return EntryDecision.NONE;

        BigDecimal referencePrice = window.getFirst().open();
        BigDecimal threshold = referencePrice.multiply(BigDecimal.ONE.add(config.minPumpPct().movePointLeft(2)));
        if (candle.close().compareTo(threshold) < 0) return EntryDecision.NONE;

        Instant time = candle.time().plus(Duration.ofMinutes(1));
        boolean allowed = lastRaw == null || time.isAfter(lastRaw.plus(Duration.ofMinutes(config.cooldownMinutes())));
        lastRaw = time;
        return new EntryDecision(true, allowed ? new Pump(time, referencePrice, candle.close()) : null);
    }
}
