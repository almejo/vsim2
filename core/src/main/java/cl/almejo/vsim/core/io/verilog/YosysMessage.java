package cl.almejo.vsim.core.io.verilog;

import java.util.Optional;
import java.util.OptionalInt;

/**
 * One {@code ERROR} or {@code Warning} line of Yosys's output: where in the Verilog (when it says) and what. The three
 * {@link Kind}s that are not Yosys's own words carry no text for the user: the interface says them in its language,
 * {@code text} being only their argument.
 */
public record YosysMessage(Kind kind, Optional<String> file, OptionalInt line, String text) {

    /** Whose words the message is. */
    public enum Kind {
        /** What Yosys printed; {@code text} is it. */
        FROM_YOSYS,
        /** Yosys said nothing and ended with an error; {@code text} is the exit code. */
        EXIT_CODE,
        /** Yosys ended well but wrote no {@code out.json}; no text. */
        NO_OUTPUT,
        /** Yosys wrote an {@code out.json} that is not a netlist; no text. */
        NOT_A_NETLIST
    }

    /** A line Yosys printed. */
    public YosysMessage(Optional<String> file, OptionalInt line, String text) {
        this(Kind.FROM_YOSYS, file, line, text);
    }

    /** Yosys ended with {@code code} and printed nothing. */
    public static YosysMessage exitCode(int code) {
        return synthetic(Kind.EXIT_CODE, String.valueOf(code));
    }

    /** Yosys ended well and wrote no netlist. */
    public static YosysMessage noOutput() {
        return synthetic(Kind.NO_OUTPUT, "");
    }

    /** Yosys wrote a file that is not a netlist. */
    public static YosysMessage notANetlist() {
        return synthetic(Kind.NOT_A_NETLIST, "");
    }

    private static YosysMessage synthetic(Kind kind, String argument) {
        return new YosysMessage(kind, Optional.empty(), OptionalInt.empty(), argument);
    }
}
