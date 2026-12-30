package pump.cli;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Locale;
import pump.config.VolumeFilter;
import pump.config.StrategyConfig;

public class CliParser {
    public Options parse(String[] args) {
        Map<String, Path> paths = new HashMap<>();
        VolumeFilter filter = null;
        boolean exhaustion = false;
        boolean help = false;
        for (int i = 0; i < args.length; i++) {
            String key = args[i];
            if (key.equals("--exhaustion")) {
                exhaustion = true;
                continue;
            }
            if (key.equals("--help")) {
                help = true;
                continue;
            }
            if (key.equals("--filter")) {
                if (filter != null || ++i == args.length)
                    throw new IllegalArgumentException("Expected one --filter value");
                try {
                    filter = VolumeFilter.valueOf(args[i].toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException("Expected --filter none, volume, buy or both");
                }
                continue;
            }
            if (!key.equals("--input") && !key.equals("--out"))
                throw new IllegalArgumentException("Unknown option " + key);
            if (++i == args.length || args[i].isBlank() || args[i].startsWith("--"))
                throw new IllegalArgumentException("Missing path for " + key);
            if (paths.put(key, Path.of(args[i])) != null)
                throw new IllegalArgumentException("Duplicate option " + key);
        }
        if (exhaustion && filter != null)
            throw new IllegalArgumentException("--filter applies only to the original reversal strategy");
        return new Options(paths.get("--input"), paths.get("--out"), filter, exhaustion, help);
    }

    public String help(StrategyConfig config) {
        return """
                pump-backtest [--input <path.csv>] [--out <dir>] [--exhaustion | --filter none|volume|buy|both] [--help]
                Example: pump-backtest --input fixtures/input/all.csv --filter none --out build/report/all
                --exhaustion requires two of three signals within 2% of the peak
                --filter selects confirmation checks: volume drop, taker buy ratio, both or neither
                --out writes report.txt, summary.json and signals.csv
                M1 SHORT (percentages in %, capital and risk in USDT)
                """ + config + "\n";
    }
}
