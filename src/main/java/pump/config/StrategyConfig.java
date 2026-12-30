package pump.config;

import java.math.BigDecimal;

public record StrategyConfig(int windowMinutes, BigDecimal capitalUsdt, BigDecimal minPumpPct,
                      int cooldownMinutes, BigDecimal entryOffsetPct, int orderLifetimeSeconds,
                      BigDecimal stopLossPct, BigDecimal takeProfitPct, int exitAfterMinutes,
                      BigDecimal leverage, BigDecimal riskUsdt, BigDecimal feeRate,
                      BigDecimal tickSize, BigDecimal quantityStep, int fillThroughTicks,
                      int exitSlippageTicks, PumpBaseline baseline, EntryMode entryMode) {
    public static final int CONFIRMATION_MINUTES = 2;
    public static final BigDecimal CONFIRMATION_DROP_PCT = new BigDecimal("0.5");
    public static final BigDecimal DEFAULT_ENTRY_OFFSET_PCT = new BigDecimal("1.75");
    public static final BigDecimal DEFAULT_STOP_LOSS_PCT = new BigDecimal("1");
    public static final BigDecimal DEFAULT_TAKE_PROFIT_PCT = new BigDecimal("3");

    public StrategyConfig {
        if (orderLifetimeSeconds != 60 || cooldownMinutes < exitAfterMinutes)
            throw new IllegalArgumentException("M1 requires a one-bar order and a cooldown covering the position");
    }

    public static StrategyConfig defaults(int window, BigDecimal capital) {
        return defaults(window, capital, PumpBaseline.WINDOW_LOW, DEFAULT_ENTRY_OFFSET_PCT,
                DEFAULT_STOP_LOSS_PCT, DEFAULT_TAKE_PROFIT_PCT, EntryMode.CONFIRMED_OPEN);
    }

    public static StrategyConfig defaults(int window, BigDecimal capital, PumpBaseline baseline,
                                          BigDecimal entryOffsetPct, BigDecimal stopLossPct, BigDecimal takeProfitPct,
                                          EntryMode entryMode) {
        if (entryOffsetPct.signum() < 0) throw new IllegalArgumentException("Negative entry offset");
        return new StrategyConfig(window, capital, new BigDecimal("4"), 10, entryOffsetPct, 60,
                stopLossPct, takeProfitPct, 10, new BigDecimal("3"),
                BigDecimal.TEN, new BigDecimal("0.001"), new BigDecimal("0.0001"),
                BigDecimal.ONE, 1, 1, baseline, entryMode);
    }

    public BigDecimal slippage() {
        return tickSize.multiply(BigDecimal.valueOf(exitSlippageTicks));
    }
}
