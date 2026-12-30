package pump;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import pump.config.EntryMode;
import pump.config.VolumeFilter;
import pump.model.VolumeCheck;
import pump.strategy.ReversalWatch;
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
import pump.model.Signal;
import pump.model.Trade;
import pump.strategy.EntryDecision;
import pump.strategy.Exit;
import pump.strategy.PositionSizer;
import pump.strategy.PumpShortStrategy;
import pump.strategy.ShortExitStrategy;
import static org.junit.jupiter.api.Assertions.*;

class ComponentsTest {
    private final StrategyConfig config = StrategyConfig.defaults(5, new BigDecimal("500"), EntryMode.LIMIT);
    private final Instant start = Instant.parse("2026-01-01T10:00:00Z");

    private Candle bar(int minute, String open, String high, String low, String close) {
        return new Candle(start.plusSeconds(60L * minute), new BigDecimal(open), new BigDecimal(high),
                new BigDecimal(low), new BigDecimal(close));
    }

    @Test void firstOpenIsBaselineAndExactFourPercentQualifies() {
        PumpShortStrategy strategy = new PumpShortStrategy(config);
        for (int i = 0; i < 4; i++) {
            Candle candle = bar(i, "100", "103", i == 2 ? "90" : "100", "103");
            assertFalse(strategy.evaluate(candle, false).raw());
        }
        EntryDecision decision = strategy.evaluate(bar(4, "103", "104", "103", "104"), false);
        assertTrue(decision.raw());
        assertEquals(new BigDecimal("100"), decision.pump().referencePrice());
        assertEquals(start.plusSeconds(300), decision.pump().time());
    }

    @Test void interiorLowCannotTriggerPump() {
        PumpShortStrategy strategy = new PumpShortStrategy(config);
        for (int i = 0; i < 5; i++)
            assertFalse(strategy.evaluate(bar(i, "102", "104", "99", "104"), false).raw());
    }

    @Test void gapRestartsWindow() {
        PumpShortStrategy strategy = new PumpShortStrategy(config);
        for (int i = 0; i < 4; i++) strategy.evaluate(bar(i, "100", "101", "100", "101"), false);
        assertEquals(EntryDecision.NONE, strategy.evaluate(bar(5, "103", "104", "103", "104"), true));
    }

    private BacktestEngine afterPump() {
        return afterPump(config);
    }

    private BacktestEngine afterPump(StrategyConfig config) {
        BacktestEngine engine = new BacktestEngine(new PumpShortStrategy(config), new PositionSizer(config),
                new LimitOrderExecutor(config), new ShortExitStrategy(config), new PnlCalculator(config));
        for (int i = 0; i < 4; i++) engine.onCandle(bar(i, "100", "100", "100", "100"));
        engine.onCandle(bar(4, "100", "108", "100", "106"));
        return engine;
    }

    private BacktestEngine reversal() {
        return afterPump(StrategyConfig.defaults(5, new BigDecimal("500")).withVolumeFilter(VolumeFilter.NONE));
    }

    private VolumeCheck check(String previous, String volume, String buys) {
        return new VolumeCheck(start, new BigDecimal(previous), new BigDecimal(volume), new BigDecimal(buys));
    }

    @Test void volumeBoundariesUseExactValues() {
        StrategyConfig both = StrategyConfig.defaults(5, new BigDecimal("500"));
        assertTrue(check("100", "70", "31.499999").passes(both));
        assertFalse(check("100", "70", "31.5").passes(both));
        assertFalse(check("100", "70.000001", "0").passes(both));
        assertFalse(check("100", "0", "0").passes(both));
        assertFalse(check("0", "10", "0").passes(both));
        assertTrue(check("100", "70", "60").passes(both.withVolumeFilter(VolumeFilter.VOLUME)));
        assertTrue(check("100", "120", "40").passes(both.withVolumeFilter(VolumeFilter.BUY)));
    }

    @Test void rejectedPriceReversalCanStillConfirmLater() {
        Candle signal = new Candle(start, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN,
                new BigDecimal("100"), BigDecimal.TEN);
        ReversalWatch watch = new ReversalWatch(signal, StrategyConfig.defaults(5, new BigDecimal("500")));
        BigDecimal nine = new BigDecimal("9");
        BigDecimal eight = new BigDecimal("8");
        watch.observe(new Candle(start.plusSeconds(60), nine, nine, nine, nine,
                new BigDecimal("80"), BigDecimal.TEN), start.plusSeconds(120));
        assertNull(watch.confirmedAt());
        watch.observe(new Candle(start.plusSeconds(120), eight, eight, eight, eight,
                new BigDecimal("56"), BigDecimal.TEN), start.plusSeconds(180));
        assertEquals(start.plusSeconds(180), watch.confirmedAt());
        assertEquals(new BigDecimal("30.0000"), watch.lastCheck().dropPct());
    }

    @Test void confirmationOnFifthBarUsesPeakAndCountsTenMinutesFromEntry() {
        BacktestEngine engine = reversal();
        for (int i = 5; i < 9; i++) engine.onCandle(bar(i, "106", "110", "105", "106"));
        engine.onCandle(bar(9, "106", "109", "103", "104"));
        for (int i = 10; i < 20; i++) engine.onCandle(bar(i, "103", "104", "102", "103"));
        Journal journal = engine.finish();
        assertEquals(1, journal.signals().size());
        Signal signal = journal.signals().getFirst();
        assertEquals(start.plusSeconds(600), signal.confirmedAt());
        assertEquals(signal.confirmedAt(), signal.position().entryTime());
        assertEquals(new BigDecimal("110"), signal.peak());
        assertEquals(new BigDecimal("103"), signal.order().entryPrice());
        assertEquals(new BigDecimal("110.3300"), signal.order().stop());
        assertEquals(new BigDecimal("99.9100"), signal.order().take());
        assertEquals(BigDecimal.ONE, signal.order().quantity());
        assertEquals(Status.TIME, signal.status());
        assertEquals(start.plusSeconds(1140), signal.trade().exitTime());
    }

    @Test void equalHighOrEqualCloseDoesNotConfirmAndSixthBarIsTooLate() {
        BacktestEngine engine = reversal();
        engine.onCandle(bar(5, "106", "108", "98", "99"));
        engine.onCandle(bar(6, "99", "107", "97", "98"));
        for (int i = 7; i <= 9; i++) engine.onCandle(bar(i, "98", "106", "97", "98"));
        engine.onCandle(bar(10, "98", "105", "95", "96"));
        Signal signal = engine.finish().signals().getFirst();
        assertEquals(Status.UNCONFIRMED, signal.status());
        assertNull(signal.position());
    }

    @Test void firstBarCanConfirmAndEntryHighCannotRaiseStop() {
        BacktestEngine engine = reversal();
        engine.onCandle(bar(5, "106", "107", "98", "99"));
        engine.onCandle(bar(6, "100", "111", "99", "101"));
        Signal signal = engine.finish().signals().getFirst();
        assertEquals(Status.SL, signal.status());
        assertEquals(new BigDecimal("108.3240"), signal.order().stop());
        assertEquals(start.plusSeconds(360), signal.position().entryTime());
    }

    @Test void missingConfirmationOrEntryCannotBeFilledLater() {
        BacktestEngine gap = reversal();
        gap.onCandle(bar(6, "106", "107", "98", "99"));
        assertEquals(Status.INCOMPLETE, gap.finish().signals().getFirst().status());
        BacktestEngine eof = reversal();
        eof.onCandle(bar(5, "106", "107", "98", "99"));
        assertEquals(Status.INCOMPLETE, eof.finish().signals().getFirst().status());
    }

    @Test void openingBeyondStopSkipsInvalidShort() {
        BacktestEngine engine = reversal();
        engine.onCandle(bar(5, "106", "107", "98", "99"));
        engine.onCandle(bar(6, "110", "111", "109", "110"));
        assertEquals(Status.SKIPPED_SIZE, engine.finish().signals().getFirst().status());
    }

    @Test void marketEntryUsesOpenAndCanExitInSameMinute() {
        BacktestEngine engine = afterPump(StrategyConfig.defaults(5, new BigDecimal("500"), EntryMode.MARKET));
        engine.onCandle(bar(5, "105", "105", "100", "104"));
        Journal journal = engine.finish();
        Position position = journal.signals().getFirst().position();
        assertEquals(start.plusSeconds(300), position.entryTime());
        assertEquals(new BigDecimal("106"), position.order().signalClose());
        assertEquals(new BigDecimal("105"), position.order().entryPrice());
        assertEquals(new BigDecimal("106.5750"), position.order().stop());
        assertEquals(new BigDecimal("100.8000"), position.order().take());
        assertEquals(Status.TP, journal.signals().getFirst().status());
    }

    @Test void marketEntryCannotWaitAcrossGap() {
        BacktestEngine engine = afterPump(StrategyConfig.defaults(5, new BigDecimal("500"), EntryMode.MARKET));
        engine.onCandle(bar(6, "105", "106", "104", "105"));
        assertEquals(Status.INCOMPLETE, engine.finish().signals().getFirst().status());
    }

    @Test void orderFillsOnlyOnNextBarOneTickThroughLimit() {
        BacktestEngine engine = afterPump();
        engine.onCandle(bar(5, "106", "107.0601", "100", "100"));
        Journal journal = engine.finish();
        assertEquals(1, journal.signals().size());
        Position position = journal.signals().getFirst().position();
        assertEquals(start.plusSeconds(300), position.entryTime());
        assertEquals(0, new BigDecimal("107.06").compareTo(position.order().entryPrice()));
        assertEquals(Status.TP, journal.signals().getFirst().status());
    }

    @Test void touchExpiresBeforeSecondBar() {
        BacktestEngine engine = afterPump();
        engine.onCandle(bar(5, "106", "107.06", "105", "106"));
        engine.onCandle(bar(6, "106", "108", "105", "106"));
        assertEquals(Status.NO_FILL, engine.finish().signals().getFirst().status());
    }

    @Test void missingEntryIsIncomplete() {
        BacktestEngine engine = afterPump();
        engine.onCandle(bar(6, "106", "108", "105", "106"));
        assertEquals(Status.INCOMPLETE, engine.finish().signals().getFirst().status());
        assertEquals(Status.INCOMPLETE, afterPump().finish().signals().getFirst().status());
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

    @Test void offsetLimitRoundsUpToTick() {
        Order order = new PositionSizer(config).size(start, BigDecimal.ONE, new BigDecimal("1.0501"));
        assertEquals(new BigDecimal("1.0607"), order.entryPrice());
    }

    @Test void controlTrade() {
        Order order = new PositionSizer(config).size(start, new BigDecimal("0.0543"), new BigDecimal("0.0566"));
        assertEquals(new BigDecimal("8965"), order.quantity());
        Position position = new LimitOrderExecutor(config).execute(order, bar(0, "0.0566", "0.0576", "0.056", "0.057"));
        Candle target = bar(1, "0.057", "0.057", "0.0549", "0.055");
        Exit exit = new ShortExitStrategy(config).evaluate(position, target);
        Trade trade = new PnlCalculator(config).close(position, exit, target.time());
        assertEquals(0, new BigDecimal("18.717127").compareTo(trade.net()));
    }
}
