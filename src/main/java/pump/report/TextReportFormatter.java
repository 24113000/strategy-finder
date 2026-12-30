package pump.report;

import java.math.BigDecimal;
import java.math.RoundingMode;
import pump.config.StrategyConfig;

public record TextReportFormatter(StrategyConfig config) {
    public String format(Summary s) {
        int sign = s.netPnlUsdt().signum();
        String label = sign > 0 ? "Прибуток після витрат" : sign < 0 ? "Збиток після витрат" : "Без змін";
        return """
                %-34s %s%s USDT
                Початкова маржа                    %s USDT
                Кінцевий баланс                    %s USDT

                Закрито позицій                    %d
                  За ціллю (Take Profit)           %d
                  За стопом (Stop Loss)            %d
                  За часом                         %d

                Унікальних свічок                  %d
                Спрацювань до фільтра              %d
                Сигналів після фільтра             %d
                %-34s %d
                Пропусків через розмір позиції     %d
                Незавершених епізодів              %d
                Прибуткових / збиткових / у нуль   %d / %d / %d
                Частка прибуткових угод            %s
                Максимальна просадка               %s USDT
                """.formatted(label, sign > 0 ? "+" : "", decimal(s.netPnlUsdt()), decimal(config.capitalUsdt()),
                decimal(s.endBalanceUsdt()), s.closedTrades(), s.tp(), s.sl(), s.time(), s.uniqueCandles(),
                s.rawSignals(), s.signals(),
                s.unconfirmed() == null ? "Невиконаних заявок" : "Без підтвердження розвороту",
                s.unconfirmed() == null ? s.noFill() : s.unconfirmed(), s.skippedSize(), s.incomplete(), s.wins(), s.losses(),
                s.flat(), s.winRatePct() == null ? "немає даних" : decimal(s.winRatePct()) + "%",
                decimal(s.maxDrawdownUsdt()));
    }

    private String decimal(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }
}
