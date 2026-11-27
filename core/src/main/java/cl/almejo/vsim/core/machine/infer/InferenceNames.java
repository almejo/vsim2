package cl.almejo.vsim.core.machine.infer;

import java.util.Map;

/**
 * The names the user gives the inferred machine's pins instead of the default ones: {@code inputs} and
 * {@code outputs} map a default name ({@code x0}, a label) to the chosen one; a name not in a map keeps its default.
 * The chosen names must be valid pin names (a letter, then letters, digits or {@code _}; not {@code CLK} or
 * {@code RST}) and distinct ignoring case, else {@link MachineInference#infer} throws IllegalArgumentException.
 */
public record InferenceNames(Map<String, String> inputs, Map<String, String> outputs) {

    /** Every pin keeps its default name. */
    public static final InferenceNames DEFAULTS = new InferenceNames(Map.of(), Map.of());

    public InferenceNames {
        inputs = Map.copyOf(inputs);
        outputs = Map.copyOf(outputs);
    }
}
