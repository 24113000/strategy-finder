package pump.report;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class SummaryJsonWriter {
    public void write(Path file, Summary summary) throws IOException {
        ObjectMapper mapper = new ObjectMapper().enable(JsonGenerator.Feature.WRITE_BIGDECIMAL_AS_PLAIN);
        Files.writeString(file, mapper.writerWithDefaultPrettyPrinter().writeValueAsString(summary) + "\n");
    }
}
