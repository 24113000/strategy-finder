package pump.strategy;

import pump.model.Pump;

public record EntryDecision(boolean raw, Pump pump) {
    public static final EntryDecision NONE = new EntryDecision(false, null);
}
