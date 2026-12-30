package pump.cli;

import java.nio.file.Path;

public record Options(Path input, Path out, boolean help) {}
