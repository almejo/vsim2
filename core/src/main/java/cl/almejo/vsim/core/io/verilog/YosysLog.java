package cl.almejo.vsim.core.io.verilog;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the {@code ERROR} and {@code Warning} lines of Yosys's output: {@code file:line: ERROR: text} (what both its
 * Verilog reader and the slang frontend print), or {@code ERROR: file:line: text}, or a bare {@code ERROR: text}.
 */
public final class YosysLog {

    /** {@code :3.5-3.9} after a line number is a column range: only the line is kept. */
    private static final String PLACE = "(\\d+)(?:\\.\\d+)?(?:-\\d+(?:\\.\\d+)?)?";
    private static final Pattern ERROR_LINE = line("ERROR");
    private static final Pattern WARNING_LINE = line("(?i:Warning)");
    private static final Pattern FILE_AFTER_KEYWORD = Pattern.compile(
            "^(.+?\\.(?:s?vh?|v)):" + PLACE + ": (.*)$", Pattern.CASE_INSENSITIVE);

    /** The line slang's frontend ends with whenever it refuses the design (syntax, elaboration or unsupported code). */
    private static final Pattern SLANG_REFUSAL = Pattern.compile("^ERROR: Design elaboration failed\\b.*$");

    private YosysLog() {
    }

    private static Pattern line(String keyword) {
        return Pattern.compile("^(?:(.+?):" + PLACE + ": )?" + keyword + ": (.*)$");
    }

    public static List<YosysMessage> errors(String log) {
        return messages(log, ERROR_LINE);
    }

    /**
     * Whether {@code log} says the slang frontend refused the sources: its last error line is always
     * {@code ERROR: Design elaboration failed; see full log for details}, which no other part of Yosys prints.
     */
    public static boolean slangRejected(String log) {
        return log.lines().map(String::strip).anyMatch(line -> SLANG_REFUSAL.matcher(line).matches());
    }

    public static List<YosysMessage> warnings(String log) {
        return messages(log, WARNING_LINE);
    }

    private static List<YosysMessage> messages(String log, Pattern pattern) {
        return log.lines().map(String::strip).map(pattern::matcher).filter(Matcher::matches)
                .map(YosysLog::message).toList();
    }

    private static YosysMessage message(Matcher line) {
        if (line.group(1) != null) {
            return new YosysMessage(Optional.of(line.group(1)), OptionalInt.of(Integer.parseInt(line.group(2))),
                    line.group(3));
        }
        Matcher inside = FILE_AFTER_KEYWORD.matcher(line.group(3));
        if (inside.matches()) {
            return new YosysMessage(Optional.of(inside.group(1)), OptionalInt.of(Integer.parseInt(inside.group(2))),
                    inside.group(3));
        }
        return new YosysMessage(Optional.empty(), OptionalInt.empty(), line.group(3));
    }
}
