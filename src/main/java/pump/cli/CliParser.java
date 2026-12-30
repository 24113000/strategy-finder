package pump.cli;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import pump.config.StrategyConfig;

public class CliParser {
    public Options parse(String[] args) {
        Map<String, Path> paths = new HashMap<>();
        boolean help = false;
        for (int i = 0; i < args.length; i++) {
            String key = args[i];
            if (key.equals("--help")) {
                help = true;
                continue;
            }
            if (!key.equals("--input") && !key.equals("--out"))
                throw new IllegalArgumentException("Unknown option " + key);
            if (++i == args.length || args[i].isBlank() || args[i].startsWith("--"))
                throw new IllegalArgumentException("Missing path for " + key);
            if (paths.put(key, Path.of(args[i])) != null)
                throw new IllegalArgumentException("Duplicate option " + key);
        }
        return new Options(paths.get("--input"), paths.get("--out"), help);
    }

    public String help(StrategyConfig config) {
        return """
                pump-backtest [--input <path.csv>] [--out <dir>] [--help]
                Example: pump-backtest --input fixtures/input/all.csv --out build/report/all
                --out writes report.txt, summary.json and signals.csv
                M1 SHORT (percentages in %, capital and risk in USDT)
                """ + config + "\n";
    }
}
