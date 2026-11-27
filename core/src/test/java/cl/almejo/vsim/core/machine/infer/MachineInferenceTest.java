package cl.almejo.vsim.core.machine.infer;

import cl.almejo.vsim.core.component.standard.SequentialTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.machine.MachineChecks;
import cl.almejo.vsim.core.machine.MachineEvaluator;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class MachineInferenceTest {

    private static InferredMachine inferred(InferenceCircuits circuits, Set<ElementId> selection) {
        return inferred(circuits, selection, InferenceNames.DEFAULTS);
    }

    private static InferredMachine inferred(InferenceCircuits circuits, Set<ElementId> selection,
                                            InferenceNames names) {
        InferenceResult result = MachineInference.infer(circuits.document, selection, circuits.registry, names);
        assertThat(result).isInstanceOf(InferenceResult.Inferred.class);
        return ((InferenceResult.Inferred) result).machine();
    }

    private static String nameOf(StateMachine machine, String stateId) {
        return machine.state(stateId).orElseThrow().name();
    }

    private static String nextName(StateMachine machine, String stateName, Map<String, Boolean> inputs) {
        String stateId = stateIdOf(machine, stateName);
        return nameOf(machine, MachineEvaluator.next(machine, stateId, inputs).orElseThrow().nextStateId());
    }

    private static String stateIdOf(StateMachine machine, String stateName) {
        return machine.states().stream().filter(state -> state.name().equals(stateName)).findFirst().orElseThrow()
                .id();
    }

    private static boolean output(StateMachine machine, String stateName, Map<String, Boolean> inputs,
                                  String output) {
        return MachineEvaluator.outputs(machine, stateIdOf(machine, stateName), inputs).getOrDefault(output, false);
    }

    @Test
    void aTwoFlipFlopCounterIsFourStatesInARing() {
        InferenceCircuits circuits = InferenceCircuits.twoBitCounter();

        InferredMachine inferred = inferred(circuits, Set.of());
        StateMachine machine = inferred.machine();

        assertThat(machine.states()).extracting(MachineState::name).containsExactly("S00", "S01", "S10", "S11");
        assertThat(nameOf(machine, machine.initialStateId().orElseThrow())).isEqualTo("S00");
        assertThat(nextName(machine, "S00", Map.of())).isEqualTo("S01");
        assertThat(nextName(machine, "S01", Map.of())).isEqualTo("S10");
        assertThat(nextName(machine, "S10", Map.of())).isEqualTo("S11");
        assertThat(nextName(machine, "S11", Map.of())).isEqualTo("S00");
        assertThat(machine.transitions()).hasSize(4).allMatch(MachineTransition::isOtherwise);
        assertThat(inferred.unreachableStateIds()).isEmpty();
        assertThat(inferred.stateBitNames()).containsExactly("Q1", "Q0");
        assertThat(inferred.inputNames()).isEmpty();
        assertThat(inferred.outputNames()).containsExactly("A", "B");
        assertThat(machine.edge()).isEqualTo(StateMachine.EDGE_FALLING);
    }

    @Test
    void theCountersOutputsAreMooreOutputsOfItsStates() {
        StateMachine machine = inferred(InferenceCircuits.twoBitCounter(), Set.of()).machine();

        MachineState two = machine.state(stateIdOf(machine, "S10")).orElseThrow();
        assertThat(two.outputs()).containsExactly(new OutputAssignment("A", true));
        assertThat(machine.state(stateIdOf(machine, "S00")).orElseThrow().outputs()).isEmpty();
        assertThat(machine.transitions()).allMatch(transition -> transition.outputs().isEmpty());
    }

    @Test
    void aMooreDetectorBuiltFromGatesBecomesItsMachine() {
        StateMachine machine = inferred(InferenceCircuits.mooreDetector(), Set.of()).machine();

        assertThat(machine.inputNames()).containsExactly("x");
        assertThat(machine.outputNames()).containsExactly("Z");
        for (MachineState state : machine.states()) {
            for (boolean x : List.of(false, true)) {
                String code = state.name().substring(1);
                String expected = "S" + code.charAt(1) + (x ? "1" : "0");
                assertThat(nextName(machine, state.name(), Map.of("x", x))).isEqualTo(expected);
                assertThat(output(machine, state.name(), Map.of("x", x), "Z")).isEqualTo(code.equals("11"));
            }
        }
        assertThat(machine.transitions()).allMatch(transition -> transition.outputs().isEmpty());
        assertThat(machine.state(stateIdOf(machine, "S11")).orElseThrow().outputs())
                .containsExactly(new OutputAssignment("Z", true));
    }

    @Test
    void eachStatesArrowsGoOnePerTargetWithAMinimizedCondition() {
        StateMachine machine = inferred(InferenceCircuits.mooreDetector(), Set.of()).machine();

        assertThat(machine.transitionsFrom(stateIdOf(machine, "S01"))).extracting(MachineTransition::condition)
                .containsExactlyInAnyOrder("x'", "x");
        assertThat(machine.transitions()).hasSize(8);
    }

    @Test
    void aMealyDetectorPutsItsOutputOnTheArrow() {
        InferredMachine inferred = inferred(InferenceCircuits.mealyDetector(), Set.of());
        StateMachine machine = inferred.machine();

        assertThat(machine.states()).extracting(MachineState::name).containsExactly("S0", "S1");
        assertThat(machine.states()).allMatch(state -> state.outputs().isEmpty());
        MachineTransition stay = machine.transitionsFrom(stateIdOf(machine, "S1")).stream()
                .filter(MachineTransition::isSelfLoop).findFirst().orElseThrow();
        assertThat(stay.condition()).isEqualTo("x");
        assertThat(stay.outputs()).containsExactly(new OutputAssignment("Z", true));
        assertThat(output(machine, "S1", Map.of("x", true), "Z")).isTrue();
        assertThat(output(machine, "S1", Map.of("x", false), "Z")).isFalse();
        assertThat(output(machine, "S0", Map.of("x", true), "Z")).isFalse();
        assertThat(nextName(machine, "S0", Map.of("x", true))).isEqualTo("S1");
        assertThat(nextName(machine, "S1", Map.of("x", false))).isEqualTo("S0");
    }

    @Test
    void statesNoCodeReachesFromAllZeroAreKeptAndFlagged() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.clock();
        circuits.dataFlipFlop("Q1", 0, "zero");
        circuits.dataFlipFlop("Q0", 1, "Q0n");
        circuits.join("zero", circuits.place(StandardComponentTypes.CONSTANT, 0, "",
                Map.of("value", "0", StandardComponentTypes.WIDTH, 1)), 0);
        circuits.led("Z", "Q0");

        InferredMachine inferred = inferred(circuits, Set.of());
        StateMachine machine = inferred.machine();

        assertThat(machine.states()).hasSize(4);
        assertThat(inferred.unreachableStateIds()).extracting(stateId -> nameOf(machine, stateId))
                .containsExactlyInAnyOrder("S10", "S11");
        assertThat(nextName(machine, "S10", Map.of())).isEqualTo("S01");
    }

    @Test
    void wiresEnteringAndLeavingTheSelectionAreItsInputsAndOutputs() {
        InferenceCircuits circuits = new InferenceCircuits();
        Component outsideSwitch = circuits.switchOn("x");
        Component outsideLed = circuits.led("Z", "Zgate");
        Set<ElementId> outside = Set.of(outsideSwitch.id(), outsideLed.id());
        Set<ElementId> before = circuits.ids();
        circuits.clock();
        circuits.dataFlipFlop("Q", 0, "x");
        circuits.gate(StandardComponentTypes.AND, "Q", "x", "Zgate");
        Set<ElementId> selection = new LinkedHashSet<>(circuits.ids());
        selection.removeAll(before);
        assertThat(outside).doesNotContainAnyElementsOf(selection);

        StateMachine machine = inferred(circuits, selection).machine();

        assertThat(machine.inputNames()).as("named after the switch the wire comes from").containsExactly("x");
        assertThat(machine.outputNames()).as("named after the LED the wire goes to").containsExactly("Z");
        assertThat(output(machine, "S1", Map.of("x", true), "Z")).isTrue();
        assertThat(nextName(machine, "S0", Map.of("x", true))).isEqualTo("S1");
    }

    @Test
    void toggleFlipFlopsCountLikeDataFlipFlops() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.clock();
        circuits.join("one", circuits.place(StandardComponentTypes.CONSTANT, 0, "",
                Map.of("value", "1", StandardComponentTypes.WIDTH, 1)), 0);
        for (String[] flipFlop : new String[][] {{"Q1", "Q0"}, {"Q0", "one"}}) {
            Component toggle = circuits.place(SequentialTypes.FLIP_FLOP_T, 0, flipFlop[0]);
            circuits.join(flipFlop[1], toggle, 0);
            circuits.join("CLK", toggle, 1);
            circuits.join(flipFlop[0], toggle, 2);
        }
        circuits.led("Z", "Q1");

        StateMachine machine = inferred(circuits, Set.of()).machine();

        assertThat(nextName(machine, "S00", Map.of())).isEqualTo("S01");
        assertThat(nextName(machine, "S01", Map.of())).isEqualTo("S10");
        assertThat(nextName(machine, "S11", Map.of())).isEqualTo("S00");
    }

    @Test
    void conditionsOverSeveralInputsReadBackAsTheCircuitsFunctionWithoutProblems() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.clock();
        circuits.switchOn("go");
        circuits.switchOn("y");
        circuits.gate(StandardComponentTypes.AND, "go", "y", "D");
        circuits.dataFlipFlop("Q", 0, "D");
        circuits.led("Z", "Q");

        StateMachine machine = inferred(circuits, Set.of()).machine();

        for (String state : List.of("S0", "S1")) {
            for (boolean go : List.of(false, true)) {
                for (boolean y : List.of(false, true)) {
                    assertThat(nextName(machine, state, Map.of("go", go, "y", y))).isEqualTo(go && y ? "S1" : "S0");
                }
            }
        }
        assertThat(MachineChecks.check(machine)).allMatch(finding -> finding.kind().isWarning());
    }

    @Test
    void blankOrUnusableLabelsGetXAndZNamesAndTheCallerCanRenameThem() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.clock();
        circuits.join("x", circuits.place(StandardComponentTypes.SWITCH, 2, ""), 0);
        circuits.dataFlipFlop("Q", 0, "x");
        circuits.gate(StandardComponentTypes.AND, "Q", "x", "Zgate");
        circuits.join("Zgate", circuits.place(StandardComponentTypes.LED, 3, "la salida"), 0);
        circuits.join("Q", circuits.place(StandardComponentTypes.LED, 3, "RST"), 0);

        InferredMachine inferred = inferred(circuits, Set.of());
        assertThat(inferred.inputNames()).containsExactly("x0");
        assertThat(inferred.outputNames()).containsExactly("Z0", "Z1");

        Map<String, String> renamedInputs = new HashMap<>(Map.of("x0", "entrada"));
        InferredMachine renamed = inferred(circuits, Set.of(),
                new InferenceNames(renamedInputs, Map.of("Z0", "salida")));
        assertThat(renamed.machine().inputNames()).containsExactly("entrada");
        assertThat(renamed.machine().outputNames()).containsExactly("salida", "Z1");
        assertThat(renamed.machine().transitions()).extracting(MachineTransition::condition)
                .contains("entrada", "entrada'");
    }
}
