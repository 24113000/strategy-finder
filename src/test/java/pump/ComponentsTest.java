package pump;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import pump.config.EntryMode;
import pump.config.PumpBaseline;
import pump.config.StrategyConfig;
import pump.data.CandleNormalizer;
import pump.data.CandleReader;
import pump.data.CandleService;
import pump.data.SourceRow;
import pump.engine.BacktestEngine;
import pump.engine.CandleProcessor;
import pump.engine.LimitOrderExecutor;
import pump.engine.PnlCalculator;
import pump.model.Candle;
import pump.model.Journal;
import pump.model.Order;
import pump.model.Position;
import pump.model.Status;
import pump.model.Trade;
import pump.strategy.EntryDecision;
import pump.strategy.Exit;
import pump.strategy.PositionSizer;
import pump.strategy.PumpShortStrategy;
import pump.strategy.ShortExitStrategy;
import static org.junit.jupiter.api.Assertions.*;

class ComponentsTest {
    private final StrategyConfig config = StrategyConfig.defaults(5, new BigDecimal("500"));
    private final Instant start = Instant.parse("2026-01-01T10:00:00Z");

    private Candle bar(int minute, String open, String high, String low, String close) {
        return new Candle(start.plusSeconds(60L * minute), new BigDecimal(open), new BigDecimal(high),
                new BigDecimal(low), new BigDecimal(close));
    }

    @Test void onlyAboveFourPercentFromInteriorLowTriggersPump() {
        PumpShortStrategy strategy = new PumpShortStrategy(config);
        for (int i = 0; i < 4; i++) {
            Candle candle = bar(i, "102", "103", i == 2 ? "100" : "102", "103");
            assertFalse(strategy.evaluate(candle, false).raw());
        }
        EntryDecision decision = strategy.evaluate(bar(4, "103", "104", "103", "104"), false);
        assertFalse(decision.raw());
        decision = strategy.evaluate(bar(5, "104", "104.01", "104", "104.01"), false);
        assertTrue(decision.raw());
        assertEquals(new BigDecimal("100"), decision.pump().referencePrice());
        assertEquals(start.plusSeconds(360), decision.pump().time());
    }

    @Test void expiredLowCannotTriggerOrder() {
        PumpShortStrategy strategy = new PumpShortStrategy(config);
        strategy.evaluate(bar(0, "101", "102", "100", "102"), false);
        for (int i = 1; i < 5; i++)
            assertFalse(strategy.evaluate(bar(i, "102", "104", "102", "103.99"), false).raw());
        assertEquals(EntryDecision.NONE, strategy.evaluate(bar(5, "103", "105", "102", "105"), false));
    }

    @Test void gapDiscardsPreviousLow() {
        PumpShortStrategy strategy = new PumpShortStrategy(config);
        for (int i = 0; i < 4; i++) strategy.evaluate(bar(i, "100", "101", "100", "101"), false);
        assertEquals(EntryDecision.NONE, strategy.evaluate(bar(5, "103", "104", "103", "104"), true));
    }

    private BacktestEngine afterPump() {
        BacktestEngine engine = new BacktestEngine(new PumpShortStrategy(config), new PositionSizer(config),
                new LimitOrderExecutor(config), new ShortExitStrategy(config), new PnlCalculator(config));
        for (int i = 0; i < 4; i++) engine.onCandle(bar(i, "100", "100", "100", "100"));
        engine.onCandle(bar(4, "100", "108", "100", "106"));
        return engine;
    }

    @Test void confirmationRequiresStrictDropOnSecondClose() {
        BacktestEngine engine = afterPump();
        engine.onCandle(bar(5, "106", "106", "100", "101"));
        engine.onCandle(bar(6, "101", "106", "100", "105.47"));
        assertEquals(Status.UNCONFIRMED, engine.finish().signals().getFirst().status());
    }

    @Test void confirmedEntryUsesNextOpenEvenWhenItDiffersFromClose() {
        BacktestEngine engine = afterPump();
        engine.onCandle(bar(5, "106", "107", "106", "107"));
        engine.onCandle(bar(6, "107", "110", "99", "105.46"));
        engine.onCandle(bar(7, "105", "105", "99", "100"));
        Journal journal = engine.finish();
        assertEquals(1, journal.signals().size());
        Position position = journal.signals().getFirst().position();
        assertEquals(start.plusSeconds(420), position.entryTime());
        assertEquals(new BigDecimal("105"), position.order().limit());
        assertEquals(Status.TP, journal.signals().getFirst().status());
    }

    @Test void missingSecondCandleOrMissingEntryIsIncomplete() {
        BacktestEngine gap = afterPump();
        gap.onCandle(bar(5, "106", "106", "105", "105"));
        gap.onCandle(bar(7, "105", "105", "103", "104"));
        assertEquals(Status.INCOMPLETE, gap.finish().signals().getFirst().status());
        BacktestEngine eof = afterPump();
        eof.onCandle(bar(5, "106", "106", "105", "105"));
        eof.onCandle(bar(6, "105", "105", "103", "104"));
        assertEquals(Status.INCOMPLETE, eof.finish().signals().getFirst().status());
    }

    @Test void serviceSortsAndDeliversOnce() throws IOException {
        Candle first = bar(0, "1", "1", "1", "1");
        Candle second = bar(1, "1", "2", "1", "2");
        CandleReader reader = ignored -> List.of(new SourceRow(2, second), new SourceRow(3, first),
                new SourceRow(4, bar(1, "1.0", "2.00", "1", "2")));
        class RecordingProcessor implements CandleProcessor {
            final List<Candle> seen = new ArrayList<>();
            int finishes;
            public void onCandle(Candle candle) {
                assertEquals(0, finishes);
                seen.add(candle);
            }
            public Journal finish() {
                finishes++;
                return new Journal(0, 0, 0, List.of());
            }
        }
        RecordingProcessor processor = new RecordingProcessor();
        new CandleService(reader, new CandleNormalizer(config), processor).run(null);
        assertEquals(List.of(first, second), processor.seen);
        assertEquals(1, processor.finishes);
    }

    @Test void substituteEntry() {
        BacktestEngine engine = new BacktestEngine((candle, gap) -> EntryDecision.NONE,
                new PositionSizer(config), new LimitOrderExecutor(config), new ShortExitStrategy(config), new PnlCalculator(config));
        for (int i = 0; i < 10; i++) engine.onCandle(bar(i, "1", "2", "1", "2"));
        assertTrue(engine.finish().signals().isEmpty());
    }

    @Test void exitPriorities() {
        ShortExitStrategy exit = new ShortExitStrategy(config);
        Order order = new PositionSizer(config).size(start, BigDecimal.ONE, new BigDecimal("1.04"));
        Position position = new Position(order, start, new BigDecimal("1.06"));
        assertEquals(Exit.HOLD, exit.evaluate(position, bar(0, "1.04", "1.06", "1", "1.05")));
        assertEquals(new Exit(Status.TP, order.take()), exit.evaluate(position, bar(0, "1.06", "1.06", "1", "1.05")));
        assertEquals(new Exit(Status.SL, order.stop()), exit.evaluate(position, bar(0, "1.04", "1.07", "1", "1")));
        assertEquals(new Exit(Status.TP, order.take()), exit.evaluate(position, bar(1, "1", "1.1", "1", "1")));
        assertEquals(new Exit(Status.SL, new BigDecimal("1.1")), exit.evaluate(position, bar(1, "1.1", "1.1", "1", "1")));
        assertEquals(Exit.HOLD, exit.evaluate(position, bar(8, "1.04", "1.06", "1.03", "1.05")));
        assertEquals(new Exit(Status.TIME, new BigDecimal("1.05")),
                exit.evaluate(position, bar(9, "1.04", "1.06", "1.03", "1.05")));
    }

    @Test void defaultLimitRoundsUpToTick() {
        Order order = new PositionSizer(config).size(start, BigDecimal.ONE, new BigDecimal("1.05"));
        assertEquals(new BigDecimal("1.0684"), order.limit());
    }

    @Test void controlTrade() {
        StrategyConfig config = StrategyConfig.defaults(5, new BigDecimal("500"), PumpBaseline.WINDOW_OPEN,
                BigDecimal.ONE, new BigDecimal("1.5"), new BigDecimal("4"), EntryMode.LIMIT);
        Order order = new PositionSizer(config).size(start, new BigDecimal("0.0543"), new BigDecimal("0.0566"));
        assertEquals(new BigDecimal("8965"), order.quantity());
        Position position = new LimitOrderExecutor(config).execute(order, bar(0, "0.0566", "0.0576", "0.056", "0.057"));
        Candle target = bar(1, "0.057", "0.057", "0.0549", "0.055");
        Exit exit = new ShortExitStrategy(config).evaluate(position, target);
        Trade trade = new PnlCalculator(config).close(position, exit, target.time());
        assertEquals(0, new BigDecimal("18.717127").compareTo(trade.net()));
    }
}
