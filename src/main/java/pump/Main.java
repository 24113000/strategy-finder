package pump;

import java.math.BigDecimal;
import java.nio.file.Path;
import pump.config.StrategyConfig;
import pump.service.BacktestService;

public class Main {
//    Path.of("data", "prices", "YBUSDT-1m-2026-11.csv")
    private static final Path PRICES_FILE = Path.of("data", "prices", "YBUSDT-1m-2026-11.csv");
    private static final int PUMP_WINDOW_MINUTES = 5;
    private static final BigDecimal INITIAL_MARGIN_USDT = new BigDecimal("500");
    private static final Path OUTPUT_REPORT_FILE = Path.of("build", "report", "report.txt");

    public static void main(String[] args) {
        StrategyConfig config = StrategyConfig.defaults(PUMP_WINDOW_MINUTES, INITIAL_MARGIN_USDT);
        BacktestService service = new BacktestService(config, PRICES_FILE, OUTPUT_REPORT_FILE);
        System.exit(service.run(args, System.out, System.err));
    }
}
