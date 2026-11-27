package cl.almejo.vsim.automation.machine;

import cl.almejo.vsim.automation.AutomationError;
import cl.almejo.vsim.automation.AutomationException;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.machine.MachineKind;
import cl.almejo.vsim.core.machine.StateMachine;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * How the AI names a circuit's state machines (spec 2026-11-14 §2.5): by the definition's id, its exact name or its
 * name in any case, as the other component references; and what kind a machine is in its words.
 */
public final class MachineReferences {

    private MachineReferences() {
    }

    /**
     * The machine {@code reference} names among {@code document}'s own definitions.
     *
     * @throws AutomationException INVALID_REFERENCE naming the circuit's machines, when none is called so or the
     *                             component called so is not a machine
     */
    public static ComponentDefinition requireMachine(CircuitDocument document, String reference) {
        List<ComponentDefinition> definitions = document.definitions();
        Optional<ComponentDefinition> found = byIdOrName(definitions, reference);
        if (found.isPresent() && found.get().isMachine()) {
            return found.get();
        }
        List<String> machines = definitions.stream().filter(ComponentDefinition::isMachine)
                .map(ComponentDefinition::name).toList();
        throw new AutomationException(AutomationError.INVALID_REFERENCE, found.isPresent()
                ? reference + " is a component, not a state machine; the circuit's machines are " + machines
                : "The circuit has no state machine " + reference + "; its machines are " + machines,
                Map.of("machines", machines));
    }

    /** The definition {@code reference} names: by id, then by exact name, then by name ignoring case. */
    public static Optional<ComponentDefinition> byIdOrName(List<ComponentDefinition> definitions, String reference) {
        return definitions.stream().filter(definition -> definition.id().equals(reference)).findFirst()
                .or(() -> definitions.stream().filter(definition -> definition.name().equals(reference)).findFirst())
                .or(() -> definitions.stream()
                        .filter(definition -> definition.name().equalsIgnoreCase(reference)).findFirst());
    }

    /**
     * MOORE (outputs in the states), MEALY (on the arrows), MIXED (both) or NONE (no output has a value anywhere
     * yet).
     */
    public static String kindName(StateMachine machine) {
        MachineKind kind = MachineKind.of(machine);
        if (kind.mixed()) {
            return "MIXED";
        }
        if (kind.moore()) {
            return "MOORE";
        }
        return kind.mealy() ? "MEALY" : "NONE";
    }
}
