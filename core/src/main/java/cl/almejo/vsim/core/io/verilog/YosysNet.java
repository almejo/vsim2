package cl.almejo.vsim.core.io.verilog;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A named wire of a module (a {@code netnames} entry); {@code hideName} is Yosys's flag for generated names.
 * {@code attributes} are its text attributes ({@code init}, {@code src}), like a cell's.
 */
public record YosysNet(String name, List<YosysBit> bits, boolean hideName, Map<String, String> attributes) {

    /** A wire without attributes. */
    public YosysNet(String name, List<YosysBit> bits, boolean hideName) {
        this(name, bits, hideName, Map.of());
    }

    /** The initial value Yosys wrote ({@code init}): bits as text, most significant first, when there is one. */
    Optional<String> initialValue() {
        return Optional.ofNullable(attributes.get("init")).filter(value -> !value.isBlank());
    }

    /** Where in the Verilog the wire is declared, when Yosys says. */
    Optional<String> source() {
        return YosysSource.of(attributes);
    }
}
