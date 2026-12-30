package pump.strategy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Collections;
import pump.config.StrategyConfig;
import pump.model.Candle;

public class PumpShortStrategy implements EntryStrategy {
    private final StrategyConfig config;
    private final PositionSizer sizer;
    private final ArrayDeque<Candle> window = new ArrayDeque<>();
    private Instant lastRaw;

    public PumpShortStrategy(StrategyConfig config, PositionSizer sizer) {
        this.config = config;
        this.sizer = sizer;
    }

    public EntryDecision evaluate(Candle candle, boolean gap) {
        if (gap) window.clear();
        window.addLast(candle);
        if (window.size() > config.windowMinutes()) window.removeFirst();
        if (window.size() < config.windowMinutes()) return EntryDecision.NONE;

        BigDecimal referencePrice = switch (config.baseline()) {
            case WINDOW_LOW -> Collections.min(window, java.util.Comparator.comparing(Candle::low)).low();
            case WINDOW_OPEN -> window.getFirst().open();
        };
        BigDecimal threshold = referencePrice.multiply(BigDecimal.ONE.add(config.minPumpPct().movePointLeft(2)));
        if (candle.close().compareTo(threshold) < 0) return EntryDecision.NONE;

        Instant time = candle.time().plus(Duration.ofMinutes(1));
        boolean allowed = lastRaw == null || time.isAfter(lastRaw.plus(Duration.ofMinutes(config.cooldownMinutes())));
        lastRaw = time;
        return new EntryDecision(true, allowed ? sizer.size(time, referencePrice, candle.close()) : null);
    }
}
