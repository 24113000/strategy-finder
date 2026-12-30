package pump.model;

import java.math.BigDecimal;
import java.time.Instant;

public record Candle(Instant time, BigDecimal open, BigDecimal high, BigDecimal low, BigDecimal close,
                     BigDecimal volume, BigDecimal takerBuyBaseVolume) {
    public Candle(Instant time, BigDecimal open, BigDecimal high, BigDecimal low, BigDecimal close) {
        this(time, open, high, low, close, null, null);
    }
}
