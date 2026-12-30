package pump.report;

import java.math.BigDecimal;
import static java.math.BigDecimal.*;

public record Summary(int inputRows, int uniqueCandles, int duplicates, int gaps,
               int rawSignals, int suppressedSignals, int signals, @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_DEFAULT) int unconfirmed, int noFill, int skippedSize,
               int incomplete, int closedTrades, int tp, int sl, int time, int wins, int losses,
               int flat, BigDecimal grossPnlUsdt, BigDecimal feesUsdt, BigDecimal netPnlUsdt,
               BigDecimal endBalanceUsdt, BigDecimal winRatePct, BigDecimal returnPct,
               BigDecimal maxDrawdownUsdt, BigDecimal profitFactor) {
    public Summary {
        if (rawSignals != suppressedSignals + signals || signals != unconfirmed + noFill + skippedSize + incomplete + closedTrades
                || closedTrades != tp + sl + time || closedTrades != wins + losses + flat
                || netPnlUsdt.compareTo(grossPnlUsdt.subtract(feesUsdt)) != 0)
            throw new IllegalStateException("Inconsistent totals");
    }
}
