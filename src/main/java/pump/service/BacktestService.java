package pump.service;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import pump.cli.CliParser;
import pump.cli.Options;
import pump.config.StrategyConfig;
import pump.data.CandleNormalizer;
import pump.data.CandleService;
import pump.data.CsvCandleReader;
import pump.data.InvalidData;
import pump.engine.BacktestEngine;
import pump.engine.LimitOrderExecutor;
import pump.engine.PnlCalculator;
import pump.model.BacktestResult;
import pump.report.SignalsCsvWriter;
import pump.report.StatisticsCalculator;
import pump.report.Summary;
import pump.report.SummaryJsonWriter;
import pump.report.TextReportFormatter;
import pump.report.TextReportWriter;
import pump.strategy.PositionSizer;
import pump.strategy.PumpShortStrategy;
import pump.strategy.ShortExitStrategy;

public record BacktestService(StrategyConfig defaults, Path defaultInput, Path defaultReport) {
    public int run(String[] args, PrintStream out, PrintStream err) {
        CliParser parser = new CliParser();
        Options options;
        try {
            options = parser.parse(args);
        } catch (IllegalArgumentException ex) {
            err.println(ex.getMessage());
            return 2;
        }
        StrategyConfig config = defaults;
        if (options.exhaustion()) config = defaults.withExhaustion();
        else if (options.filter() != null) config = defaults.withVolumeFilter(options.filter());
        if (options.help()) {
            out.print(parser.help(config));
            return 0;
        }
        Path input = Objects.requireNonNullElse(options.input(), defaultInput);
        BacktestEngine engine = new BacktestEngine(new PumpShortStrategy(config),
                new PositionSizer(config), new LimitOrderExecutor(config), new ShortExitStrategy(config), new PnlCalculator(config));
        CandleService service = new CandleService(new CsvCandleReader(config.volumeFilter()), new CandleNormalizer(config), engine);
        try {
            BacktestResult result = service.run(input);
            Summary summary = new StatisticsCalculator(config).calculate(result);
            String report = new TextReportFormatter(config).format(summary);
            Path dir = options.out();
            Path text = dir == null ? defaultReport : dir.resolve("report.txt");
            Files.createDirectories(text.toAbsolutePath().getParent());
            protectInput(input, text);
            if (dir != null) {
                Path json = dir.resolve("summary.json");
                Path csv = dir.resolve("signals.csv");
                protectInput(input, json);
                protectInput(input, csv);
                new SummaryJsonWriter().write(json, summary);
                new SignalsCsvWriter(config.entryMode()).write(csv, result.journal().signals());
            }
            new TextReportWriter().write(text, report);
            out.print(report);
            return 0;
        } catch (InvalidData | java.nio.charset.CharacterCodingException ex) {
            err.println(input + " - " + ex.getMessage());
            return 3;
        } catch (IOException ex) {
            err.println("I/O error - " + ex.getMessage());
            return 4;
        }
    }

    private static void protectInput(Path input, Path file) throws IOException {
        if (Files.exists(file) && Files.isSameFile(input, file))
            throw new IOException("Cannot overwrite input " + input);
    }
}
