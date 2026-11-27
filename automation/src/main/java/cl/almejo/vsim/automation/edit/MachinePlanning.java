package cl.almejo.vsim.automation.edit;

import cl.almejo.vsim.automation.read.MachineProblemViews;
import cl.almejo.vsim.core.command.EditMachineCommand;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.machine.MachineChecks;
import cl.almejo.vsim.core.machine.MachineFinding;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.netlist.PinRef;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The state machine part of one {@link EditPlanner} call: puts each {@link MachineChange} on the candidate as the
 * machine's tab puts the user's ({@link EditMachineCommand}: pins follow the names in use, pieces and wires follow
 * the pins), remembers the aliases of the states and arrows the call added, per machine, and which machines it
 * changed.
 */
final class MachinePlanning {

    private final CircuitDocument candidate;
    private final Set<String> touched = new LinkedHashSet<>();
    private final Map<String, Map<String, String>> aliasesByMachine = new HashMap<>();

    MachinePlanning(CircuitDocument candidate) {
        this.candidate = candidate;
    }

    /**
     * Puts {@code change} on machine {@code definition} of the candidate; returns the id of the state or arrow it
     * added. A pin of a piece the change left unconnected is told in {@code warnings}, after {@code at}.
     */
    Optional<String> edit(ComponentDefinition definition, MachineChange change, List<String> warnings, String at) {
        StateMachine machine = definition.machine().orElseThrow();
        MachineChanges.Changed changed = MachineChanges.apply(machine, change,
                aliasesByMachine.getOrDefault(definition.id(), Map.of()));
        EditMachineCommand command = new EditMachineCommand(definition.id(), changed.machine());
        command.apply(candidate);
        touched.add(definition.id());
        List<PinRef> loosened = command.loosenedPins();
        if (!loosened.isEmpty()) {
            warnings.add(at + "pins of the machine's pieces left unconnected: " + loosened.stream()
                    .map(pin -> pin.componentId().value() + " pin " + pin.pinIndex()).toList());
        }
        return changed.newId();
    }

    /** The state or arrow {@code id} of machine {@code definitionId} is {@code new:<alias>} from now on. */
    void name(String definitionId, String alias, String id) {
        aliasesByMachine.computeIfAbsent(definitionId, machine -> new HashMap<>()).put(alias, id);
    }

    /** Machine {@code definitionId} is changed or converted by the call. */
    void touch(String definitionId) {
        touched.add(definitionId);
    }

    /** The ids of the machines the call changed or converted. */
    Set<String> touched() {
        return Set.copyOf(touched);
    }

    /** Adds to {@code warnings} the errors the changed machines have now, as Problemas says them. */
    void warnAboutErrors(List<String> warnings) {
        for (String definitionId : touched) {
            candidate.definition(definitionId).ifPresent(definition -> warnAboutErrors(definition, warnings));
        }
    }

    private static void warnAboutErrors(ComponentDefinition definition, List<String> warnings) {
        StateMachine machine = definition.machine().orElseThrow();
        for (MachineFinding finding : MachineChecks.check(machine)) {
            if (!finding.isWarning()) {
                warnings.add("machine " + definition.name() + ": " + MachineProblemViews.sentence(finding, machine));
            }
        }
    }
}
