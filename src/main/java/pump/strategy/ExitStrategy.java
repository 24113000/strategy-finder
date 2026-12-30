package pump.strategy;

import pump.model.Candle;
import pump.model.Position;

public interface ExitStrategy {
    Exit evaluate(Position position, Candle candle);
}
