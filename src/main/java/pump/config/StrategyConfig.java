package pump.config;

import java.math.BigDecimal;

public record StrategyConfig(int windowMinutes, BigDecimal capitalUsdt, BigDecimal minPumpPct,
                      int cooldownMinutes, BigDecimal entryOffsetPct, int orderLifetimeSeconds,
                      BigDecimal stopLossPct, BigDecimal takeProfitPct, int exitAfterMinutes,
                      BigDecimal leverage, BigDecimal riskUsdt, BigDecimal feeRate,
                      BigDecimal tickSize, BigDecimal quantityStep, int fillThroughTicks,
                      int exitSlippageTicks, EntryMode entryMode, int confirmationMinutes,
                      VolumeFilter volumeFilter, BigDecimal minVolumeDropPct, BigDecimal maxBuyRatioPct,
                      BigDecimal wickBodyRatio, BigDecimal maxPeakDropPct) {
    public StrategyConfig {
        if (entryMode == EntryMode.EXHAUSTION && volumeFilter != VolumeFilter.BOTH)
            throw new IllegalArgumentException("Exhaustion requires volume and taker buy data");
        if (confirmationMinutes < 1 || windowMinutes < 1 || orderLifetimeSeconds != 60 || cooldownMinutes < exitAfterMinutes)
            throw new IllegalArgumentException("Expected a positive window, one M1 order bar and cooldown covering the trade");
    }

    public static StrategyConfig defaults(int window, BigDecimal capital) {
        return defaults(window, capital, EntryMode.REVERSAL);
    }

    public static StrategyConfig defaults(int window, BigDecimal capital, EntryMode mode) {
        BigDecimal offset = mode == EntryMode.LIMIT ? BigDecimal.ONE : BigDecimal.ZERO;
        boolean reversal = mode.waitsForConfirmation();
        return new StrategyConfig(window, capital, new BigDecimal("4"), 10, offset, 60,
                new BigDecimal(reversal ? "0.3" : "1.5"), new BigDecimal(reversal ? "3" : "4"), 10, new BigDecimal("3"),
                BigDecimal.TEN, new BigDecimal("0.001"), new BigDecimal("0.0001"),
                BigDecimal.ONE, 1, 1, mode, 5, reversal ? VolumeFilter.BOTH : VolumeFilter.NONE,
                new BigDecimal("30"), new BigDecimal("45"), new BigDecimal("2"), new BigDecimal("2"));
    }

    public StrategyConfig withVolumeFilter(VolumeFilter filter) {
        return new StrategyConfig(windowMinutes, capitalUsdt, minPumpPct, cooldownMinutes,
                entryOffsetPct, orderLifetimeSeconds, stopLossPct, takeProfitPct, exitAfterMinutes,
                leverage, riskUsdt, feeRate, tickSize, quantityStep, fillThroughTicks, exitSlippageTicks,
                entryMode, confirmationMinutes, filter, minVolumeDropPct, maxBuyRatioPct,
                wickBodyRatio, maxPeakDropPct);
    }

    public StrategyConfig withExhaustion() {
        return new StrategyConfig(windowMinutes, capitalUsdt, minPumpPct, cooldownMinutes,
                entryOffsetPct, orderLifetimeSeconds, stopLossPct, takeProfitPct, exitAfterMinutes,
                leverage, riskUsdt, feeRate, tickSize, quantityStep, fillThroughTicks, exitSlippageTicks,
                EntryMode.EXHAUSTION, confirmationMinutes, VolumeFilter.BOTH, minVolumeDropPct,
                maxBuyRatioPct, wickBodyRatio, maxPeakDropPct);
    }

    public BigDecimal slippage() {
        return tickSize.multiply(BigDecimal.valueOf(exitSlippageTicks));
    }
}
