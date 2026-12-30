package pump.strategy;

import pump.model.Candle;

public interface EntryStrategy {
    EntryDecision evaluate(Candle candle, boolean gap);
}
