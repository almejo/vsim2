package cl.almejo.vsim.core.io.verilog;

import java.util.Optional;
import java.util.OptionalInt;

/** One {@code ERROR} or {@code Warning} line of Yosys's output: where in the Verilog (when it says) and what. */
public record YosysMessage(Optional<String> file, OptionalInt line, String text) {
}
