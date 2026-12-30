package pump.engine;

import pump.model.Candle;
import pump.model.Journal;

public interface CandleProcessor {
    void onCandle(Candle candle);
    Journal finish();
}
