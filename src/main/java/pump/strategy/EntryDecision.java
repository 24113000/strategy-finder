package pump.strategy;

import pump.model.Order;

public record EntryDecision(boolean raw, Order order) {
    public static final EntryDecision NONE = new EntryDecision(false, null);
}
