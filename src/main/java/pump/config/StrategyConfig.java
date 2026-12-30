package pump.config;

import java.math.BigDecimal;

public record StrategyConfig(int windowMinutes, BigDecimal capitalUsdt, BigDecimal minPumpPct,
                      int cooldownMinutes, BigDecimal entryOffsetPct, int orderLifetimeSeconds,
                      BigDecimal stopLossPct, BigDecimal takeProfitPct, int exitAfterMinutes,
                      BigDecimal leverage, BigDecimal riskUsdt, BigDecimal feeRate,
                      BigDecimal tickSize, BigDecimal quantityStep, int fillThroughTicks,
                      int exitSlippageTicks) {
    public StrategyConfig {
        if (windowMinutes < 1 || orderLifetimeSeconds != 60 || cooldownMinutes < exitAfterMinutes)
            throw new IllegalArgumentException("Expected a positive window, one M1 order bar and cooldown covering the trade");
    }

    public static StrategyConfig defaults(int window, BigDecimal capital) {
        return new StrategyConfig(window, capital, new BigDecimal("4"), 10, BigDecimal.ONE, 60,
                new BigDecimal("1.5"), new BigDecimal("4"), 10, new BigDecimal("3"),
                BigDecimal.TEN, new BigDecimal("0.001"), new BigDecimal("0.0001"),
                BigDecimal.ONE, 1, 1);
    }

    public BigDecimal slippage() {
        return tickSize.multiply(BigDecimal.valueOf(exitSlippageTicks));
    }
}
