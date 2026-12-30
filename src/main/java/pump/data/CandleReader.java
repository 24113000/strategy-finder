package pump.data;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public interface CandleReader {
    List<SourceRow> read(Path input) throws IOException;
}
