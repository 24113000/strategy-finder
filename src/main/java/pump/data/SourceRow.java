package pump.data;

import pump.model.Candle;

public record SourceRow(long line, Candle candle) {}
