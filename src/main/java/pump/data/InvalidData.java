package pump.data;

public class InvalidData extends RuntimeException {
    InvalidData(long line, String field, String reason) {
        super("line " + line + ", " + field + " - " + reason);
    }
}
