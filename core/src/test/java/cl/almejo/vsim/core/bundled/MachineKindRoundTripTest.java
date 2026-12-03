package cl.almejo.vsim.core.bundled;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.machine.MachineKindChange;
import cl.almejo.vsim.core.machine.MachineKindChange.KindChangePreview;
import cl.almejo.vsim.core.machine.MachineState;
import cl.almejo.vsim.core.machine.MachineTestRun;
import cl.almejo.vsim.core.machine.MachineTransition;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * «⇄ Pasar a Mealy» then «⇄ Pasar a Moore» (and the other way) on the bundled state machine examples: the round trip
 * gives back the machine the student started from, and its saved tests still pass.
 */
class MachineKindRoundTripTest {

    @Test
    void theSemaforoToMealyAndBackToMooreIsTheSameMachineAndItsTestPasses() {
        StateMachine semaforo = machineOf(StateMachineExamples.semaforo().document());

        StateMachine mealy = MachineKindChange.toMealy(semaforo).result();
        assertThat(mealy.transitions()).extracting(MachineTransition::outputs).containsExactly(
                List.of(new OutputAssignment("V", true)), List.of(new OutputAssignment("A", true)),
                List.of(new OutputAssignment("R", true)));
        KindChangePreview back = MachineKindChange.toMoore(mealy);

        StateMachine moore = back.result();
        assertThat(back.splits()).isEmpty();
        assertThat(moore.states()).extracting(MachineState::id, MachineState::name, MachineState::position)
                .containsExactlyElementsOf(semaforo.states().stream()
                        .map(state -> tuple(state.id(), state.name(), state.position()))
                        .toList());
        assertThat(moore.states()).extracting(state -> ones(state.outputs()))
                .containsExactlyElementsOf(semaforo.states().stream().map(state -> ones(state.outputs())).toList());
        assertThat(moore.transitions()).extracting(MachineTransition::id, MachineTransition::fromId,
                MachineTransition::toId, MachineTransition::condition)
                .containsExactlyElementsOf(semaforo.transitions().stream()
                        .map(transition -> tuple(transition.id(), transition.fromId(),
                                transition.toId(), transition.condition()))
                        .toList());
        assertThat(moore.initialStateId()).isEqualTo(semaforo.initialStateId());
        assertThat(moore).as("outputs written as the student writes them: only the ones at 1").isEqualTo(semaforo);
        MachineTestRun.TestSummary summary = MachineTestRun.summary(moore);
        assertThat(summary.passing()).as(summary.toString()).isEqualTo(summary.tests());
    }

    @Test
    void theSequenceDetectorToMooreAndBackToMealyKeepsItsStatesAndTests() {
        StateMachine detector = machineOf(StateMachineExamples.sequenceDetector().document());

        StateMachine moore = MachineKindChange.toMoore(detector).result();
        StateMachine back = MachineKindChange.toMealy(moore).result();

        assertThat(back.states()).extracting(MachineState::id).containsExactlyElementsOf(
                detector.states().stream().map(MachineState::id).toList());
        assertThat(back.transitions()).extracting(transition -> ones(transition.outputs()))
                .containsExactlyInAnyOrderElementsOf(detector.transitions().stream()
                        .map(transition -> ones(transition.outputs())).toList());
        MachineTestRun.TestSummary summary = MachineTestRun.summary(back);
        assertThat(summary.passing()).as(summary.toString()).isEqualTo(summary.tests());
    }

    private static List<String> ones(List<OutputAssignment> outputs) {
        return outputs.stream().filter(OutputAssignment::value).map(OutputAssignment::output).toList();
    }

    private static StateMachine machineOf(CircuitDocument document) {
        return document.definitions().stream().flatMap(definition -> definition.machine().stream()).findFirst()
                .orElseThrow();
    }
}
