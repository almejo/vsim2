package cl.almejo.vsim.core.machine.infer;

import cl.almejo.vsim.core.component.standard.SequentialTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.machine.MachineEvaluator;
import cl.almejo.vsim.core.machine.StateMachine;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Flip-flops with the real CLR and PRE pins (their «clearAndPreset» parameter) wired to an input: the machine's RST goes
 * to its first state, the all-zero code, only when every flip-flop is cleared by it and none is preset.
 */
class InferenceResetPinsTest {

    private static final Map<String, Object> WITH_CLEAR_AND_PRESET = Map.of(StandardComponentTypes.CLEAR_AND_PRESET,
            true);

    /** A data flip-flop with CLR and PRE: D on {@code data}, Q on {@code label}, and the asynchronous pins on nets. */
    private static Component flipFlop(InferenceCircuits circuits, String label, int row, String data,
                                      String clearNet, String presetNet) {
        Component part = circuits.place(StandardComponentTypes.FLIP_FLOP_DATA, row, label, WITH_CLEAR_AND_PRESET);
        circuits.join(data, part, 0);
        circuits.join(label, part, 1);
        circuits.join("CLK", part, 2);
        circuits.join(label + "n", part, 3);
        if (clearNet != null) {
            circuits.join(clearNet, part, pinIndex(circuits, part, SequentialTypes.CLEAR_PIN));
        }
        if (presetNet != null) {
            circuits.join(presetNet, part, pinIndex(circuits, part, SequentialTypes.PRESET_PIN));
        }
        return part;
    }

    private static int pinIndex(InferenceCircuits circuits, Component part, String pinName) {
        List<cl.almejo.vsim.core.component.PinSpec> pins = circuits.registry.typeOf(part).pins();
        for (int index = 0; index < pins.size(); index++) {
            if (pins.get(index).name().equals(pinName)) {
                return index;
            }
        }
        throw new IllegalStateException("no pin " + pinName);
    }

    /** The two-bit counter of the other tests, its flip-flops with the given asynchronous nets. */
    private static InferenceCircuits counter(String clearOfQ1, String presetOfQ1, String clearOfQ0,
                                             String presetOfQ0) {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.clock();
        circuits.switchOn("reset");
        flipFlop(circuits, "Q1", 0, "D1", clearOfQ1, presetOfQ1);
        flipFlop(circuits, "Q0", 1, "Q0n", clearOfQ0, presetOfQ0);
        circuits.gate(StandardComponentTypes.XOR, "Q1", "Q0", "D1");
        circuits.led("A", "Q1");
        circuits.led("B", "Q0");
        return circuits;
    }

    private static InferenceResult infer(InferenceCircuits circuits) {
        return MachineInference.infer(circuits.document, Set.of(), circuits.registry, InferenceNames.DEFAULTS);
    }

    @Test
    void everyFlipFlopClearedByAnInputIsACorrectMachineWithoutThatInput() {
        InferenceResult result = infer(counter("reset", null, "reset", null));

        assertThat(result).isInstanceOf(InferenceResult.Inferred.class);
        InferredMachine inferred = ((InferenceResult.Inferred) result).machine();
        StateMachine machine = inferred.machine();
        assertThat(inferred.inputNames()).as("the reset is the machine's RST").isEmpty();
        assertThat(machine.states()).hasSize(4);
        assertThat(machine.state(machine.initialStateId().orElseThrow()).orElseThrow().name()).isEqualTo("S00");
        String after = MachineEvaluator.next(machine, machine.initialStateId().orElseThrow(), Map.of()).orElseThrow()
                .nextStateId();
        assertThat(machine.state(after).orElseThrow().name()).isEqualTo("S01");
    }

    @Test
    void aPresetOnAnInputIsRefusedBecauseResetWouldNotGoToTheFirstState() {
        InferenceResult result = infer(counter("reset", null, null, "reset"));

        assertThat(result).isInstanceOfSatisfying(InferenceResult.Refused.class, refused -> assertThat(refused
                .obstacles()).containsExactly(new InferenceObstacle(InferenceObstacle.Kind.RESET_NOT_TO_FIRST_STATE,
                List.of("Q0"))));
    }

    @Test
    void aFlipFlopThatTheResetDoesNotClearWhileTheOthersAreIsRefused() {
        InferenceResult result = infer(counter("reset", null, null, null));

        assertThat(result).isInstanceOfSatisfying(InferenceResult.Refused.class, refused -> assertThat(refused
                .obstacles()).containsExactly(new InferenceObstacle(InferenceObstacle.Kind.RESET_NOT_TO_FIRST_STATE,
                List.of("Q0"))));
    }

    @Test
    void aResetInputThatAlsoFeedsTheGatesIsRefusedNamingAFlipFlopItClears() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.clock();
        circuits.switchOn("reset");
        flipFlop(circuits, "Q1", 0, "D1", "reset", null);
        flipFlop(circuits, "Q0", 1, "D0", "reset", null);
        circuits.gate(StandardComponentTypes.XOR, "Q1", "Q0", "D1");
        circuits.gate(StandardComponentTypes.XOR, "Q0n", "reset", "D0");
        circuits.led("A", "Q1");
        circuits.led("B", "Q0");

        InferenceResult result = infer(circuits);

        assertThat(result).isInstanceOfSatisfying(InferenceResult.Refused.class, refused -> assertThat(refused
                .obstacles().stream().map(obstacle -> obstacle.kind().name() + " " + obstacle.arguments()))
                .containsExactly("RESET_ALSO_LOGIC [Q1]"));
    }

    @Test
    void unconnectedClearAndPresetPinsChangeNothing() {
        InferenceResult result = infer(counter(null, null, null, null));

        assertThat(result).isInstanceOf(InferenceResult.Inferred.class);
    }

    /**
     * PRE on an input and CLR from a gate, in the same flip-flop: the CLR is refused, and the PRE is still looked at
     * and its input still recorded as a reset (so the gate that also reads it is named).
     */
    @Test
    void aClearFromLogicDoesNotStopThePresetOfTheSameFlipFlopFromBeingRead() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.clock();
        circuits.switchOn("reset");
        flipFlop(circuits, "Q0", 0, "D0", "clear", "reset");
        circuits.gate(StandardComponentTypes.AND, "Q0n", "reset", "D0");
        circuits.gate(StandardComponentTypes.AND, "Q0", "Q0n", "clear");
        circuits.led("A", "Q0");

        InferenceResult result = infer(circuits);

        assertThat(result).isInstanceOfSatisfying(InferenceResult.Refused.class, refused -> assertThat(refused
                .obstacles().stream().map(obstacle -> obstacle.kind().name() + " " + obstacle.arguments()))
                .containsExactly("ASYNC_PIN_FROM_LOGIC [Q0]", "RESET_NOT_TO_FIRST_STATE [Q0]",
                        "RESET_ALSO_LOGIC [Q0]"));
    }
}
