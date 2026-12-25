package cl.almejo.vsim.ui.app;

import cl.almejo.vsim.core.command.ChangeParametersCommand;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.document.Component;

import java.util.HashMap;
import java.util.Map;

/** The edit a control of a part makes: one of its parameters set to a value, as one undo step. */
public final class ParameterEdits {

    private ParameterEdits() {
    }

    /**
     * Sets parameter {@code name} of the newest state of {@code component} to {@code value}; no undo step when the part
     * already has that value, stored or as the parameter's default.
     */
    public static void set(OpenDocument openDocument, Component component, String name, Object value) {
        Component latest = openDocument.document().component(component.id()).orElse(component);
        ComponentType type = openDocument.registry().typeOf(latest);
        Map<String, Object> parameters = new HashMap<>(type.resolveParameters(latest.parameters()));
        if (value.equals(parameters.get(name))) {
            return;
        }
        parameters.put(name, value);
        openDocument.execute(new ChangeParametersCommand(latest.id(), type, parameters));
    }
}
