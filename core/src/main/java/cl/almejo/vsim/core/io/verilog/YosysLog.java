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
    /** What a Yosys that has no slang prints for the command: no frontend to refuse the design, but the same remedy. */
    private static final Pattern NO_SLANG = Pattern.compile("^ERROR: No such command: read_slang\\b.*$");

    /** {@code unknown module 'x'} (slang), {@code Unknown module `\x'.} (classic). */
    private static final Pattern UNKNOWN_MODULE = Pattern.compile("^unknown module [`']\\\\?([^`']+)'\\.?$",
            Pattern.CASE_INSENSITIVE);
    /** {@code Module `\x' referenced in module `\y' in cell `\z' is not part of the design.} (hierarchy -check). */
    private static final Pattern NOT_PART_OF_THE_DESIGN = Pattern.compile(
            "^Module [`']\\\\?([^`']+)' referenced in module .* is not part of the design\\.?$");
    /** What a Yosys that died leaves: the WebAssembly trap with its backtrace, or the Python traceback around it. */
    private static final List<String> CRASH_SIGNATURES = List.of("wasm trap", "WASMTIME_BACKTRACE_DETAILS",
            "wasm backtrace", "Traceback (most recent call last)");

    private YosysLog() {
    }

    private static Pattern line(String keyword) {
        return Pattern.compile("^(?:(.+?):" + PLACE + ": )?" + keyword + ": (.*)$");
    }

    /**
     * The error lines. A module nobody defines comes as {@link YosysMessage.Kind#MISSING_MODULE}; slang's summary line
     * ({@code Design elaboration failed}) is left out when other errors say what went wrong (the log keeps it).
     */
    public static List<YosysMessage> errors(String log) {
        List<YosysMessage> all = messages(log, ERROR_LINE).stream().map(YosysLog::classified).toList();
        List<YosysMessage> detailed = all.stream().filter(message -> !isSummary(message)).toList();
        return detailed.isEmpty() ? all : detailed;
    }

    /** Whether {@code log} is what a Yosys that crashed leaves (not a refusal of the Verilog with its error lines). */
    public static boolean crashed(String log) {
        return CRASH_SIGNATURES.stream().anyMatch(log::contains);
    }

    private static boolean isSummary(YosysMessage message) {
        return message.kind() == YosysMessage.Kind.FROM_YOSYS && SLANG_REFUSAL.matcher("ERROR: " + message.text())
                .matches();
    }

    private static YosysMessage classified(YosysMessage message) {
        String text = message.text();
        Matcher unknown = UNKNOWN_MODULE.matcher(text);
        if (unknown.matches()) {
            return YosysMessage.missingModule(message.file(), message.line(), unknown.group(1));
        }
        Matcher missing = NOT_PART_OF_THE_DESIGN.matcher(text);
        return missing.matches() ? YosysMessage.missingModule(message.file(), message.line(), missing.group(1))
                : message;
    }

    /**
     * Whether {@code log} says the slang frontend refused the sources: its last error line is always
     * {@code ERROR: Design elaboration failed; see full log for details}, which no other part of Yosys prints; or
     * that this Yosys has no {@code read_slang} ({@code ERROR: No such command: read_slang}), so the classic reader is
     * the only one it has.
     */
    public static boolean slangRejected(String log) {
        return log.lines().map(String::strip).anyMatch(line -> SLANG_REFUSAL.matcher(line).matches()
                || NO_SLANG.matcher(line).matches());
    }

    /** The {@code Warning} lines (case-insensitive), with their place when Yosys gives one. */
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
