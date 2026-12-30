package pump.strategy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Collections;
import pump.config.StrategyConfig;
import pump.config.EntryMode;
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

        BigDecimal referencePrice = switch (config.baseline()) {
            case WINDOW_LOW -> Collections.min(window, java.util.Comparator.comparing(Candle::low)).low();
            case WINDOW_OPEN -> window.getFirst().open();
        };
        BigDecimal threshold = referencePrice.multiply(BigDecimal.ONE.add(config.minPumpPct().movePointLeft(2)));
        int comparison = candle.close().compareTo(threshold);
        if (comparison < 0 || (comparison == 0 && config.entryMode() == EntryMode.CONFIRMED_OPEN)) return EntryDecision.NONE;

        Instant time = candle.time().plus(Duration.ofMinutes(1));
        boolean allowed = lastRaw == null || time.isAfter(lastRaw.plus(Duration.ofMinutes(config.cooldownMinutes())));
        lastRaw = time;
        return new EntryDecision(true, allowed ? new Pump(time, referencePrice, candle.close()) : null);
    }
}
