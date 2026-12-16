package cl.almejo.vsim.core.machine;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** One output given a value by a state (Moore, {@code Z=1}) or by a transition (Mealy, {@code x / Z=1}). */
public record OutputAssignment(String output, boolean value) {

    public OutputAssignment {
        Objects.requireNonNull(output, "output");
        if (output.isBlank()) {
            throw new IllegalArgumentException("an output assignment needs an output name");
        }
        output = output.strip();
    }

    /** The value each output gets from {@code assignments}, by name (the last one when repeated), to be added to. */
    static Map<String, Boolean> valuesOf(List<OutputAssignment> assignments) {
        Map<String, Boolean> values = new HashMap<>();
        assignments.forEach(assignment -> values.put(assignment.output(), assignment.value()));
        return values;
    }
}
