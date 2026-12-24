package cl.almejo.vsim.core.component;

import java.util.List;
import java.util.Objects;

/**
 * When a parameter can be changed ({@link ParameterSpec#enabledWhen}): while parameter {@code parameter} of the same
 * type has one of {@code values} (normalized, as {@link ParameterSpec#normalize} gives them). The rest of the time its
 * row stays in its place, disabled, and the value is kept; what the parameter does then is up to the type.
 */
public record EnablingCondition(String parameter, List<Object> values) {

    public EnablingCondition {
        Objects.requireNonNull(parameter, "parameter");
        values = List.copyOf(values);
    }
}
