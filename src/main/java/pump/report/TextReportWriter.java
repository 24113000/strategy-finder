package pump.report;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class TextReportWriter {
    public void write(Path file, String text) throws IOException {
        Files.writeString(file, text);
    }
}
