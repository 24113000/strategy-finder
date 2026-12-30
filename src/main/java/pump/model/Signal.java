package pump.model;

import java.math.BigDecimal;

public record Signal(Pump pump, BigDecimal confirmationClose, Order order, BigDecimal firstHigh,
                     Status status, Position position, Trade trade) {}
