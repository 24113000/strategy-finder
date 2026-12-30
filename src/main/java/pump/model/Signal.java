package pump.model;

import java.math.BigDecimal;

public record Signal(Order order, BigDecimal firstHigh,
                     Status status, Position position, Trade trade) {}
