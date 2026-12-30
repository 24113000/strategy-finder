package pump.model;

import java.math.BigDecimal;
import java.time.Instant;

public record Order(Instant time, BigDecimal referencePrice, BigDecimal signalClose, BigDecimal limit,
             BigDecimal stop, BigDecimal take, BigDecimal quantity) {
    public boolean tradable() {
        return quantity.signum() > 0 && take.signum() > 0;
    }
}
