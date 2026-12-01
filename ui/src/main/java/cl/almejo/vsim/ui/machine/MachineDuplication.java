package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.ComponentLibrary;
import cl.almejo.vsim.core.library.DefinitionNames;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * «Duplicar como otra máquina» (hito 3, decision 4): a variant of a machine that is a machine of its own, not one more
 * copy of the same. It gets a fresh id (never one of the circuit or of «Mis componentes», as a new machine's,
 * {@link MachineCreation}), the name the components' rule gives («Semáforo» → «Semáforo 2», not the states' «(2)»),
 * and everything else of the original: its diagram, its pins, its tests, its notes, its face and its description. Its
 * revision starts again, as a new component's.
 */
final class MachineDuplication {

    private MachineDuplication() {
    }

    /**
     * The machine {@code original} duplicated into {@code circuit} (the whole circuit, whose definitions include
     * those of every component inside it): a fresh id and the next free name, neither taken in {@code circuit} nor in
     * {@code library}.
     *
     * @throws IllegalArgumentException when {@code original} is not a machine
     */
    static ComponentDefinition copyOf(ComponentDefinition original, CircuitDocument circuit,
                                      ComponentLibrary library) {
        if (!original.isMachine()) {
            throw new IllegalArgumentException(original.id() + " is not a state machine");
        }
        Set<String> takenIds = new HashSet<>(library.ids());
        List<String> takenNames = new ArrayList<>();
        circuit.definitions().forEach(definition -> {
            takenIds.add(definition.id());
            takenNames.add(definition.name());
        });
        library.entries().forEach(entry -> takenNames.add(entry.root().name()));
        return new ComponentDefinition(MachineCreation.freeId(takenIds),
                DefinitionNames.unique(original.name(), takenNames), original.description(), original.size(),
                original.pinout(), original.body(), original.appearance(), 1, original.machine());
    }
}
