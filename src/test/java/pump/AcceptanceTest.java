package pump;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import pump.config.EntryMode;
import pump.config.StrategyConfig;
import pump.service.BacktestService;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class AcceptanceTest {
    private BacktestService service;

    @org.junit.jupiter.api.BeforeEach
    void configureLimitFixtures() {
        service = new BacktestService(
            StrategyConfig.defaults(5, new BigDecimal("500"), EntryMode.LIMIT),
            Path.of("fixtures/input/all.csv"), temp.resolve("report.txt"));
    }

    @TempDir Path temp;
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private String run(int code, String... args) {
        return run(service, code, args);
    }

    private String run(BacktestService runner, int code, String... args) {
        out.reset();
        err.reset();
        assertEquals(code, runner.run(args, new PrintStream(out, true, UTF_8), new PrintStream(err, true, UTF_8)),
                () -> err.toString(UTF_8));
        if (code != 0) {
            assertFalse(err.toString(UTF_8).isBlank());
            assertEquals(0, out.size());
        } else assertEquals(0, err.size());
        return out.toString(UTF_8);
    }

    static Stream<Path> inputs() throws IOException { return files("input"); }
    static Stream<Path> invalid() throws IOException { return files("invalid"); }
    static Stream<Path> files(String dir) throws IOException {
        return Files.list(Path.of("fixtures", dir)).filter(p -> p.toString().endsWith(".csv"));
    }

    @ParameterizedTest
    @MethodSource("inputs")
    void reference(Path input) throws IOException {
        Path expected = Path.of("fixtures/expected", input.getFileName().toString().replace(".csv", ""));
        String text = run(0, "--input", input.toString(), "--out", temp.toString());
        assertEquals(text, Files.readString(temp.resolve("report.txt")));
        ObjectMapper mapper = new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        JsonNode baseline = mapper.readTree(expected.resolve("summary.json").toFile());
        JsonNode summary = mapper.readTree(temp.resolve("summary.json").toFile());
        assertEquals(baseline.size(), summary.size());
        baseline.fields().forEachRemaining(field -> {
            JsonNode value = summary.required(field.getKey());
            if (field.getValue().isNull()) assertTrue(value.isNull());
            else {
                assertTrue(value.isNumber());
                assertEquals(0, field.getValue().decimalValue().compareTo(value.decimalValue()), field.getKey());
            }
        });
        List<String> reference = Files.readAllLines(expected.resolve("signals.csv"));
        List<String> actual = Files.readAllLines(temp.resolve("signals.csv"));
        assertEquals(reference.size(), actual.size());
        assertEquals(reference.getFirst(), actual.getFirst());
        for (int i = 1; i < reference.size(); i++) {
            String[] fields = reference.get(i).split(",", -1);
            String[] values = actual.get(i).split(",", -1);
            assertEquals(fields.length, values.length);
            for (int j = 0; j < fields.length; j++) {
                if (fields[j].isEmpty() || Set.of(0, 6, 7, 11).contains(j)) assertEquals(fields[j], values[j]);
                else assertEquals(0, new BigDecimal(fields[j]).compareTo(new BigDecimal(values[j])),
                        reference.get(i) + " vs " + actual.get(i));
            }
        }
    }

    @ParameterizedTest
    @MethodSource("invalid")
    void rejects(Path input) {
        run(3, "--input", input.toString(), "--out", temp.toString());
        assertTrue(err.toString(UTF_8).contains(input.toString()));
        assertTrue(err.toString(UTF_8).contains("line"));
        assertFalse(Files.exists(temp.resolve("report.txt")));
    }

    @Test void cli() throws IOException {
        String missing = temp.resolve("missing").toString();
        assertTrue(run(0, "--help", "--input", missing, "--out", missing).contains("--input"));
        assertFalse(Files.exists(Path.of(missing)));
        run(2, "--input");
        run(2, "--out", "--input");
        run(4, "--input", missing);
        Path input = Files.copy(Path.of("fixtures/input/all.csv"), temp.resolve("signals.csv"));
        run(4, "--input", input.toString(), "--out", temp.toString());
        assertEquals(-1, Files.mismatch(input, Path.of("fixtures/input/all.csv")));
    }

    @Test void defaultNovemberReversals() throws IOException {
        BacktestService reversal = new BacktestService(StrategyConfig.defaults(5, new BigDecimal("500")),
                Path.of("data/prices/YBUSDT-1m-2026-11.csv"), temp.resolve("default.txt"));
        run(reversal, 0, "--out", temp.toString());
        JsonNode summary = new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .readTree(temp.resolve("summary.json").toFile());
        assertEquals(14, summary.required("signals").intValue());
        assertEquals(12, summary.required("unconfirmed").intValue());
        assertEquals(2, summary.required("closedTrades").intValue());
        assertEquals(0, new BigDecimal("9.6246869").compareTo(summary.required("netPnlUsdt").decimalValue()));
        String csv = Files.readString(temp.resolve("signals.csv"));
        assertTrue(csv.contains("pump_peak,confirmation_time_utc,entry_price"));
        assertTrue(csv.contains("UNCONFIRMED"));
        assertTrue(csv.contains(",60.3617,18.5871,"));
        assertTrue(csv.contains(",44.3414,40.3542,"));
    }

    @Test void filtersValidateInputAndSupportPriceOnlyFiles() throws IOException {
        Path input = temp.resolve("volume.csv");
        BacktestService reversal = new BacktestService(StrategyConfig.defaults(5, new BigDecimal("500")),
                input, temp.resolve("report.txt"));
        run(reversal, 2, "--filter", "bad");
        run(reversal, 3, "--input", "fixtures/input/tp.csv");
        assertTrue(err.toString(UTF_8).contains("volume"));
        run(reversal, 0, "--filter", "none", "--input", "fixtures/input/tp.csv");
        String header = "open_time_utc,open,high,low,close,volume";
        String row = "2026-01-01T10:00:00Z,1,1,1,1,100";
        Files.writeString(input, header + "\n" + row);
        run(reversal, 0, "--filter", "volume");
        run(reversal, 3, "--filter", "buy");
        Files.writeString(input, header + ",taker_buy_base_volume\n" + row + ",101");
        run(reversal, 3);
        assertTrue(err.toString(UTF_8).contains("taker_buy_base_volume"));
        Files.writeString(input, header + ",taker_buy_base_volume\n" + row + ",40\n" + row + ",41");
        run(reversal, 3);
        assertTrue(err.toString(UTF_8).contains("conflict"));
    }

    @Test void novemberMicrosecondInput() throws IOException {
        String input = "data/prices/YBUSDT-1m-2026-11.csv";
        BacktestService market = new BacktestService(StrategyConfig.defaults(5, new BigDecimal("500"), EntryMode.MARKET),
                Path.of(input), temp.resolve("default.txt"));
        String explicit = run(market, 0, "--out", temp.toString());
        assertTrue(Files.readString(temp.resolve("signals.csv")).contains(",entry_price,"));
        JsonNode summary = new ObjectMapper().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .readTree(temp.resolve("summary.json").toFile());
        assertEquals(43200, summary.required("uniqueCandles").intValue());
        assertEquals(0, summary.required("gaps").intValue());
        assertEquals(14, summary.required("signals").intValue());
        assertEquals(0, summary.required("noFill").intValue());
        assertEquals(14, summary.required("closedTrades").intValue());
        assertEquals(10, summary.required("sl").intValue());
        assertEquals(4, summary.required("time").intValue());
        assertEquals(0, summary.required("tp").intValue());
        assertEquals(0, new BigDecimal("-83.0560756").compareTo(summary.required("netPnlUsdt").decimalValue()));
        assertEquals(explicit, Files.readString(temp.resolve("report.txt")));
    }

    @Test void fixtureProfitAndLoss() throws IOException {
        Path report = temp.resolve("report.txt");
        String text = run(0);
        assertEquals(text, Files.readString(report));
        assertTrue(text.contains("Прибуток") && text.contains("+69,16 USDT"));
        assertTrue(text.matches("(?s).*Закрито позицій +9.*Take Profit\\) +4.*Stop Loss\\) +3.*За часом +2.*"));
        Path loss = Path.of("build/report/loss");
        String negative = run(0, "--input", "fixtures/input/sl.csv", "--out", loss.toString());
        assertTrue(negative.matches("(?s)Збиток.*-10,00 USDT.*Take Profit\\) +0.*Stop Loss\\) +1.*"));
        for (String file : List.of("report.txt", "signals.csv", "summary.json"))
            assertTrue(Files.exists(loss.resolve(file)));
        assertEquals(text, Files.readString(report));
    }

    @Test void repeatAcrossTimeZonesAndChangeFuture() throws IOException {
        TimeZone original = TimeZone.getDefault();
        Path input = Path.of("fixtures/input/tp.csv");
        Path csv = temp.resolve("signals.csv");
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"));
            String report = run(0, "--input", input.toString(), "--out", temp.toString());
            String journal = Files.readString(csv);
            TimeZone.setDefault(TimeZone.getTimeZone("America/Chicago"));
            assertEquals(report, run(0, "--input", input.toString(), "--out", temp.toString()));
            assertEquals(journal, Files.readString(csv));
            List<String> lines = Files.readAllLines(input);
            lines.removeLast();
            Path shorter = Files.write(temp.resolve("shorter.csv"), lines);
            run(0, "--input", shorter.toString(), "--out", temp.toString());
            assertEquals(journal, Files.readString(csv));
        } finally {
            TimeZone.setDefault(original);
        }
    }
}
