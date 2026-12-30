package pump.model;

import java.util.List;

public record Journal(int gaps, int rawSignals, int suppressedSignals, List<Signal> signals) {}
