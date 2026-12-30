package pump.model;

import java.math.BigDecimal;
import java.time.Instant;

public record Signal(Pump pump, Order order, BigDecimal firstHigh,
                     Status status, Position position, Trade trade, BigDecimal peak, Instant confirmedAt, VolumeCheck volumeCheck,
                     ExhaustionCheck exhaustion) {}
