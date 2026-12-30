package pump.cli;

import java.nio.file.Path;
import pump.config.VolumeFilter;

public record Options(Path input, Path out, VolumeFilter filter, boolean exhaustion, boolean help) {}
