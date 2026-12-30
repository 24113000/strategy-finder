package pump.model;

import java.math.BigDecimal;
import java.time.Instant;

public record Position(Order order, Instant entryTime, BigDecimal firstHigh) {}
