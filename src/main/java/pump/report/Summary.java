package pump.report;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import static java.math.BigDecimal.*;

public record Summary(int inputRows, int uniqueCandles, int duplicates, int gaps,
               int rawSignals, int suppressedSignals, int signals,
               @JsonInclude(JsonInclude.Include.NON_NULL) Integer unconfirmed, int noFill, int skippedSize,
               int incomplete, int closedTrades, int tp, int sl, int time, int wins, int losses,
               int flat, BigDecimal grossPnlUsdt, BigDecimal feesUsdt, BigDecimal netPnlUsdt,
               BigDecimal endBalanceUsdt, BigDecimal winRatePct, BigDecimal returnPct,
               BigDecimal maxDrawdownUsdt, BigDecimal profitFactor) {
    public Summary {
        if (rawSignals != suppressedSignals + signals || signals != (unconfirmed == null ? 0 : unconfirmed) + noFill + skippedSize + incomplete + closedTrades
                || closedTrades != tp + sl + time || closedTrades != wins + losses + flat
                || netPnlUsdt.compareTo(grossPnlUsdt.subtract(feesUsdt)) != 0)
            throw new IllegalStateException("Inconsistent totals");
    }
}
