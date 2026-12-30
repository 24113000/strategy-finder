package pump.strategy;

import java.math.BigDecimal;
import pump.model.Status;

public record Exit(Status reason, BigDecimal basePrice) {
    public static final Exit HOLD = new Exit(null, null);
}
