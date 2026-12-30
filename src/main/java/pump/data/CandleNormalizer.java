package pump.data;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import pump.config.StrategyConfig;
import pump.model.Candle;

public record CandleNormalizer(StrategyConfig config) {
    List<Candle> normalize(List<SourceRow> rows) {
        if (rows.isEmpty()) throw new InvalidData(1, "CSV", "no candle data");
        Map<Instant, SourceRow> sorted = new TreeMap<>();
        for (SourceRow row : rows) {
            Candle candle = row.candle();
            validate(candle, row.line());
            SourceRow prior = sorted.putIfAbsent(candle.time(), row);
            if (prior != null) {
                Candle old = prior.candle();
                if (config.volumeFilter().checksBuyRatio())
                    checkDuplicate(row, prior, "taker_buy_base_volume", old.takerBuyBaseVolume(), candle.takerBuyBaseVolume());
                if (config.volumeFilter().checksDrop() || config.volumeFilter().checksBuyRatio())
                    checkDuplicate(row, prior, "volume", old.volume(), candle.volume());
                checkDuplicate(row, prior, "open", old.open(), candle.open());
                checkDuplicate(row, prior, "high", old.high(), candle.high());
                checkDuplicate(row, prior, "low", old.low(), candle.low());
                checkDuplicate(row, prior, "close", old.close(), candle.close());
            }
        }
        return sorted.values().stream().map(SourceRow::candle).toList();
    }

    private void checkDuplicate(SourceRow row, SourceRow prior, String field, BigDecimal a, BigDecimal b) {
        if (a.compareTo(b) != 0)
            throw new InvalidData(row.line(), field, "conflict with line " + prior.line());
    }

    private void validate(Candle candle, long line) {
        if (candle.time().getNano() != 0 || candle.time().getEpochSecond() % 60 != 0)
            throw new InvalidData(line, "open_time_utc", "expected UTC minute boundary");
        if (config.volumeFilter().checksDrop() || config.volumeFilter().checksBuyRatio()) {
            if (candle.volume() == null || candle.volume().signum() < 0)
                throw new InvalidData(line, "volume", "expected non-negative volume");
            BigDecimal buys = candle.takerBuyBaseVolume();
            if (config.volumeFilter().checksBuyRatio() &&
                    (buys == null || buys.signum() < 0 || buys.compareTo(candle.volume()) > 0))
                throw new InvalidData(line, "taker_buy_base_volume", "expected value between zero and volume");
        }
        price(line, "open", candle.open());
        price(line, "close", candle.close());
        price(line, "low", candle.low());
        price(line, "high", candle.high());
        if (candle.low().compareTo(candle.open().min(candle.close())) > 0)
            throw new InvalidData(line, "low", "above open or close");
        if (candle.high().compareTo(candle.open().max(candle.close())) < 0)
            throw new InvalidData(line, "high", "below open or close");
    }

    private void price(long line, String field, BigDecimal value) {
        if (value.signum() <= 0 || value.remainder(config.tickSize()).signum() != 0)
            throw new InvalidData(line, field, "expected positive multiple of " + config.tickSize());
    }
}
