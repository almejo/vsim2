package cl.almejo.vsim.core.io.verilog;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A cell of a module. Parameters keep Yosys's text: constants are binary strings (an integer parameter is kept as
 * 32 binary digits). Attributes are text as well; integers are written as 32 binary digits like the parameters.
 */
public record YosysCell(String name, String type, Map<String, String> parameters,
                        Map<String, PortDirection> portDirections, Map<String, List<YosysBit>> connections,
                        Map<String, String> attributes) {

    /** The most bits of a parameter that still fit a positive {@code long}. */
    private static final int LONGEST_NUMBER_BITS = 63;

    /** Where in the Verilog the cell comes from, when Yosys says. */
    Optional<String> source() {
        return YosysSource.of(attributes);
    }

    /** A parameter as an unsigned number: {@code "0000…0100"} is 4. */
    public long parameterNumber(String parameterName) {
        String bits = parameterBits(parameterName);
        if (bits.isEmpty() || bits.length() > LONGEST_NUMBER_BITS
                || !bits.chars().allMatch(digit -> digit == '0' || digit == '1')) {
            throw new IllegalArgumentException("Parameter " + parameterName + " of " + name + " is not a number: "
                    + bits);
        }
        return Long.parseLong(bits, 2);
    }

    /** A parameter's raw text, such as the bit string of {@code STATE_TABLE} or {@code TRANS_TABLE}. */
    public String parameterBits(String parameterName) {
        String value = parameters.get(parameterName);
        if (value == null) {
            throw new IllegalArgumentException("Cell " + name + " has no parameter " + parameterName);
        }
        return value;
    }
}
