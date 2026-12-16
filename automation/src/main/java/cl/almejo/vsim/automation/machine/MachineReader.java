package cl.almejo.vsim.automation.machine;

import cl.almejo.vsim.automation.read.MachineProblemViews;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.logic.Bit;
import cl.almejo.vsim.core.machine.MachineChecks;
import cl.almejo.vsim.core.machine.MachineFinding;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.MachineTestOutcomes;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads one of a circuit's state machines whole for the AI ({@link MachineDetail}). Pure: it changes nothing. */
public final class MachineReader {

    private MachineReader() {
    }

    /**
     * What {@link #prepare} took of the circuit for one machine: its definition, its pieces, whether the user tests it,
     * and its tests ready to run.
     */
    public record Prepared(ComponentDefinition definition, List<String> parts, boolean underTest,
                           MachineTestOutcomes.Prepared tests) {

        /** The machine whole, its tests run now (with their comparisons): never on the EDT. */
        public MachineDetail read() {
            StateMachine machine = definition.machine().orElseThrow();
            List<MachineTestOutcomes.Outcome> results = tests.run();
            List<MachineDetail.TestDetail> details = new ArrayList<>();
            for (int index = 0; index < machine.tests().size(); index++) {
                details.add(test(machine, machine.tests().get(index), results.get(index)));
            }
            return new MachineDetail(definition.id(), definition.name(), MachineReferences.kindName(machine),
                    machine.edge(), machine.inputNames(), machine.outputNames(), machine.inputsAsBus(),
                    machine.outputsAsBus(), machine.initialStateId().flatMap(machine::state).map(MachineState::name),
                    machine.states().stream().map(MachineReader::state).toList(),
                    machine.transitions().stream().map(transition -> arrow(machine, transition)).toList(), details,
                    MachineChecks.check(machine).stream().map(finding -> problem(machine, finding)).toList(),
                    parts, underTest);
        }
    }

    /**
     * What reading the machine {@code reference} names among {@code document}'s definitions takes of the circuit;
     * {@code underTest} holds the ids of the machines the user is testing now. Quick, on the thread that may read the
     * circuit; {@link Prepared#read} then runs the tests elsewhere.
     */
    public static Prepared prepare(ComponentTypeRegistry registry, CircuitDocument document, Set<String> underTest,
                                   String reference) {
        ComponentDefinition definition = MachineReferences.requireMachine(document, reference);
        StateMachine machine = definition.machine().orElseThrow();
        return new Prepared(definition, partsOf(document, definition.id()), underTest.contains(definition.id()),
                MachineTestOutcomes.prepare(registry, document, machine));
    }

    /** The ids of the pieces of machine {@code definitionId} placed in {@code document} itself, in paint order. */
    public static List<String> partsOf(CircuitDocument document, String definitionId) {
        String typeId = SubcircuitTypes.typeIdOf(definitionId);
        return document.components().stream().filter(component -> component.typeId().equals(typeId))
                .map(Component::id).map(ElementId::value).toList();
    }

    /** {@code assignments} as name → 0 or 1. */
    static Map<String, Integer> outputs(List<OutputAssignment> assignments) {
        Map<String, Integer> outputs = new LinkedHashMap<>();
        assignments.forEach(assignment -> outputs.put(assignment.output(), Bit.number(assignment.value())));
        return outputs;
    }

    /** The name of state {@code stateId}; the id itself for a state that is gone. */
    static String stateName(StateMachine machine, String stateId) {
        return machine.state(stateId).map(MachineState::name).orElse(stateId);
    }

    private static MachineDetail.StateDetail state(MachineState state) {
        return new MachineDetail.StateDetail(state.id(), state.name(), state.position().x(), state.position().y(),
                outputs(state.outputs()));
    }

    private static MachineDetail.ArrowDetail arrow(StateMachine machine, MachineTransition transition) {
        return new MachineDetail.ArrowDetail(transition.id(), stateName(machine, transition.fromId()),
                stateName(machine, transition.toId()), transition.condition(), outputs(transition.outputs()));
    }

    private static MachineDetail.TestDetail test(StateMachine machine, MachineTest test,
                                                 MachineTestOutcomes.Outcome outcome) {
        return new MachineDetail.TestDetail(test.id(), test.name(), test.columns().size(),
                MachineTestText.inputs(machine, test), MachineTestText.expected(machine, test),
                MachineTestText.reset(test), outcome.verdict().name());
    }

    private static MachineDetail.ProblemDetail problem(StateMachine machine, MachineFinding finding) {
        return new MachineDetail.ProblemDetail("MACHINE_" + finding.kind().name(), finding.isWarning(),
                MachineProblemViews.sentence(finding, machine));
    }
}
