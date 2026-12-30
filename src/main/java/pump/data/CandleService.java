package pump.data;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import pump.engine.CandleProcessor;
import pump.model.BacktestResult;
import pump.model.Candle;

public record CandleService(CandleReader reader, CandleNormalizer normalizer, CandleProcessor engine) {
    public BacktestResult run(Path input) throws IOException {
        List<SourceRow> rows = reader.read(input);
        List<Candle> candles = normalizer.normalize(rows);
        candles.forEach(engine::onCandle);
        return new BacktestResult(rows.size(), candles.size(), engine.finish());
    }
}
