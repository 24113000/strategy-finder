package pump.data;

import com.opencsv.RFC4180Parser;
import java.io.BufferedReader;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import pump.model.Candle;

public class CsvCandleReader implements CandleReader {
    public List<SourceRow> read(Path path) throws IOException {
        List<SourceRow> rows = new ArrayList<>();
        RFC4180Parser parser = new RFC4180Parser();
        Map<String, Integer> columns = null;
        try (BufferedReader reader = Files.newBufferedReader(path)) {
            long line = 0;
            for (String raw; (raw = reader.readLine()) != null;) {
                line++;
                if (raw.isBlank()) continue;
                String[] fields;
                try {
                    fields = parser.parseLine(raw);
                } catch (IOException ex) {
                    throw new InvalidData(line, "CSV", ex.getMessage());
                }
                if (columns == null) {
                    columns = header(fields, line);
                    continue;
                }
                Row row = new Row(line, fields, columns);
                rows.add(new SourceRow(line, new Candle(row.time(), row.price("open"),
                        row.price("high"), row.price("low"), row.price("close"))));
            }
        }
        return rows;
    }

    private Map<String, Integer> header(String[] fields, long line) {
        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < fields.length; i++) {
            if (columns.put(fields[i], i) != null)
                throw new InvalidData(line, fields[i], "duplicate column");
        }
        if (columns.containsKey("open_time_utc") == columns.containsKey("open_time_us"))
            throw new InvalidData(line, "open_time_utc/open_time_us", "expected exactly one timestamp column");
        for (String key : List.of("open", "high", "low", "close")) {
            if (!columns.containsKey(key)) throw new InvalidData(line, key, "missing column");
        }
        return columns;
    }

    private record Row(long line, String[] fields, Map<String, Integer> columns) {
        String value(String key) {
            int index = columns.get(key);
            if (index >= fields.length || fields[index].isBlank())
                throw new InvalidData(line, key, "missing value");
            return fields[index];
        }

        Instant time() {
            if (columns.containsKey("open_time_us")) {
                try {
                    long micros = Long.parseLong(value("open_time_us"));
                    if (micros % 60_000_000L != 0)
                        throw new InvalidData(line, "open_time_us", "expected UTC minute boundary");
                    return Instant.ofEpochSecond(micros / 1_000_000L);
                } catch (NumberFormatException ex) {
                    throw new InvalidData(line, "open_time_us", "expected Unix timestamp in microseconds");
                }
            }
            try {
                return OffsetDateTime.parse(value("open_time_utc")).toInstant();
            } catch (DateTimeParseException ex) {
                throw new InvalidData(line, "open_time_utc", "expected ISO 8601 with offset");
            }
        }

        BigDecimal price(String key) {
            String text = value(key);
            if (!text.matches("[0-9]+(\\.[0-9]+)?"))
                throw new InvalidData(line, key, "expected decimal price");
            return new BigDecimal(text);
        }
    }
}
