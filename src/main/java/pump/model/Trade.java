package pump.model;

import java.math.BigDecimal;
import java.time.Instant;

public record Trade(Instant exitTime, BigDecimal exitPrice, BigDecimal gross, BigDecimal fees) {
    public BigDecimal net() { return gross.subtract(fees); }
}
