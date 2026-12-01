package cl.almejo.vsim.core.io.verilog;

import java.util.List;

/** A named wire of a module (a {@code netnames} entry); {@code hideName} is Yosys's flag for generated names. */
public record YosysNet(String name, List<YosysBit> bits, boolean hideName) {
}
