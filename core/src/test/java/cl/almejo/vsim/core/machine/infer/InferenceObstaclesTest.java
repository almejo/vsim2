package cl.almejo.vsim.core.machine.infer;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.SequentialTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.machine.infer.InferenceObstacle.Kind;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class InferenceObstaclesTest {

    private static List<Kind> obstacles(InferenceCircuits circuits) {
        return MachineInference.precheck(circuits.document, Set.of(), circuits.registry).stream()
                .map(InferenceObstacle::kind).toList();
    }

    private static List<InferenceObstacle> refusal(InferenceCircuits circuits) {
        InferenceResult result = MachineInference.infer(circuits.document, Set.of(), circuits.registry,
                InferenceNames.DEFAULTS);
        assertThat(result).isInstanceOf(InferenceResult.Refused.class);
        return ((InferenceResult.Refused) result).obstacles();
    }

    @Test
    void aCircuitTheInferenceCanReadHasNoObstacle() {
        assertThat(obstacles(InferenceCircuits.mealyDetector())).isEmpty();
    }

    @Test
    void gatesWithoutAFlipFlopAreNotAMachine() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.switchOn("x");
        circuits.led("Z", "x");

        assertThat(obstacles(circuits)).containsExactly(Kind.NO_FLIP_FLOP);
    }

    @Test
    void moreThanSixFlipFlopsAreTooMany() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.clock();
        for (int index = 0; index < 7; index++) {
            circuits.dataFlipFlop("Q" + index, 0, "Q" + index + "n");
        }
        circuits.led("Z", "Q0");

        List<InferenceObstacle> found = MachineInference.precheck(circuits.document, Set.of(), circuits.registry);

        assertThat(found).containsExactly(new InferenceObstacle(Kind.TOO_MANY_FLIP_FLOPS, List.of("7", "6")));
    }

    @Test
    void flipFlopsOnTwoClocksAreRefused() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.clock();
        circuits.dataFlipFlop("Q0", 0, "Q0n");
        Component other = circuits.place(StandardComponentTypes.FLIP_FLOP_DATA, 0, "Q1");
        circuits.join("Q1n", other, 0);
        circuits.join("Q1n", other, 3);
        circuits.join("CLK2", other, 2);
        circuits.join("CLK2", circuits.place(StandardComponentTypes.CLOCK, 0, ""), 0);
        circuits.led("Z", "Q0");

        assertThat(obstacles(circuits)).containsExactly(Kind.SEVERAL_CLOCKS);
    }

    @Test
    void aFlipFlopWithoutClockIsRefused() {
        InferenceCircuits circuits = new InferenceCircuits();
        Component flipFlop = circuits.place(StandardComponentTypes.FLIP_FLOP_DATA, 0, "Q");
        circuits.join("Qn", flipFlop, 0);
        circuits.join("Qn", flipFlop, 3);
        circuits.join("Q", flipFlop, 1);
        circuits.led("Z", "Q");

        assertThat(obstacles(circuits)).containsExactly(Kind.NO_CLOCK);
    }

    @Test
    void aClockThroughAGateIsRefused() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.join("raw", circuits.place(StandardComponentTypes.CLOCK, 0, ""), 0);
        circuits.switchOn("enable");
        circuits.gate(StandardComponentTypes.AND, "raw", "enable", "CLK");
        circuits.dataFlipFlop("Q", 0, "Qn");
        circuits.led("Z", "Q");

        assertThat(obstacles(circuits)).containsExactly(Kind.CLOCK_THROUGH_LOGIC);
    }

    @Test
    void aClockThroughOneNotWhoseSourceAlsoFeedsTheGatesIsRefused() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.join("raw", circuits.place(StandardComponentTypes.CLOCK, 0, ""), 0);
        Component inverter = circuits.place(StandardComponentTypes.BUFFER, 1, "",
                Map.of(StandardComponentTypes.NEGATE, true));
        circuits.join("raw", inverter, 0);
        circuits.join("CLK", inverter, 1);
        circuits.dataFlipFlop("Q", 0, "D");
        circuits.gate(StandardComponentTypes.XOR, "Qn", "raw", "D");
        circuits.led("Z", "Q");

        assertThat(obstacles(circuits)).containsExactly(Kind.CLOCK_THROUGH_LOGIC);
    }

    @Test
    void aMachineNeedsSomethingToShow() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.clock();
        circuits.dataFlipFlop("Q", 0, "Qn");

        assertThat(obstacles(circuits)).containsExactly(Kind.NO_OUTPUTS);
    }

    @Test
    void aLoopWithoutAFlipFlopIsRefused() {
        InferenceCircuits circuits = InferenceCircuits.mealyDetector();
        circuits.gate(StandardComponentTypes.OR, "loopB", "x", "loopA");
        circuits.gate(StandardComponentTypes.OR, "loopA", "x", "loopB");

        assertThat(obstacles(circuits)).containsExactly(Kind.LOOP_WITHOUT_FLIP_FLOP);
    }

    @Test
    void aLoopThroughAFlipFlopIsFine() {
        assertThat(obstacles(InferenceCircuits.twoBitCounter())).isEmpty();
    }

    @Test
    void aGamePadIsNotReadAsAnInput() {
        InferenceCircuits circuits = InferenceCircuits.mealyDetector();
        circuits.place(StandardComponentTypes.GAME_PAD, 4, "");

        List<InferenceObstacle> found = MachineInference.precheck(circuits.document, Set.of(), circuits.registry);

        assertThat(found).containsExactly(new InferenceObstacle(Kind.UNSUPPORTED_PART,
                List.of(StandardComponentTypes.GAME_PAD)));
    }

    @Test
    void aPartThatKeepsItsOwnStateIsNotReadAsGates() {
        InferenceCircuits circuits = InferenceCircuits.mealyDetector();
        circuits.place(StandardComponentTypes.REGISTER, 4, "");

        List<InferenceObstacle> found = MachineInference.precheck(circuits.document, Set.of(), circuits.registry);

        assertThat(found).containsExactly(new InferenceObstacle(Kind.UNSUPPORTED_PART,
                List.of(StandardComponentTypes.REGISTER)));
    }

    @Test
    void aPinOfSeveralBitsIsRefused() {
        InferenceCircuits circuits = InferenceCircuits.mealyDetector();
        circuits.place(InterfacePins.OUTPUT_PIN, 4, "bus", Map.of(InterfacePins.WIDTH, 2));

        List<InferenceObstacle> found = MachineInference.precheck(circuits.document, Set.of(), circuits.registry);

        assertThat(found).containsExactly(new InferenceObstacle(Kind.WIDE_PIN, List.of("bus", "2")));
    }

    @Test
    void moreThanTenInputsAreTooMany() {
        InferenceCircuits circuits = InferenceCircuits.mealyDetector();
        for (int index = 0; index < 10; index++) {
            circuits.place(StandardComponentTypes.SWITCH, 5, "y" + index);
        }

        List<InferenceObstacle> found = MachineInference.precheck(circuits.document, Set.of(), circuits.registry);

        assertThat(found).containsExactly(new InferenceObstacle(Kind.TOO_MANY_INPUTS, List.of("11", "10")));
    }

    @Test
    void anAsynchronousPinDrivenByLogicIsRefused() {
        InferenceCircuits circuits = new InferenceCircuits(registryWithClearableToggle());
        circuits.clock();
        circuits.switchOn("x");
        Component toggle = circuits.place(SequentialTypes.FLIP_FLOP_T, 0, "Q");
        circuits.join("x", toggle, 0);
        circuits.join("CLK", toggle, 1);
        circuits.join("Q", toggle, 2);
        circuits.join("cleared", toggle, 4);
        circuits.gate(StandardComponentTypes.AND, "x", "Q", "cleared");
        circuits.led("Z", "Q");

        assertThat(obstacles(circuits)).containsExactly(Kind.ASYNC_PIN_FROM_LOGIC);
    }

    @Test
    void anAsynchronousPinOnAnInputIsTheResetAndNotAMachineInput() {
        InferenceCircuits circuits = new InferenceCircuits(registryWithClearableToggle());
        circuits.clock();
        circuits.switchOn("x");
        circuits.switchOn("reset");
        Component toggle = circuits.place(SequentialTypes.FLIP_FLOP_T, 0, "Q");
        circuits.join("x", toggle, 0);
        circuits.join("CLK", toggle, 1);
        circuits.join("Q", toggle, 2);
        circuits.join("reset", toggle, 4);
        circuits.led("Z", "Q");

        assertThat(obstacles(circuits)).isEmpty();
        InferenceResult result = MachineInference.infer(circuits.document, Set.of(), circuits.registry,
                InferenceNames.DEFAULTS);
        assertThat(result).isInstanceOfSatisfying(InferenceResult.Inferred.class,
                inferred -> assertThat(inferred.machine().inputNames()).containsExactly("x"));
    }

    @Test
    void aFlipFlopInputNothingDrivesIsNamedWithTheStateThatShowsIt() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.clock();
        Component flipFlop = circuits.place(StandardComponentTypes.FLIP_FLOP_DATA, 0, "Q");
        circuits.join("Q", flipFlop, 1);
        circuits.join("CLK", flipFlop, 2);
        circuits.led("Z", "Q");

        assertThat(obstacles(circuits)).as("found only when the states are walked").isEmpty();
        assertThat(refusal(circuits)).containsExactly(new InferenceObstacle(Kind.UNDEFINED_FLIP_FLOP_INPUT,
                List.of("D", "Q", "S0")));
    }

    @Test
    void anOutputNothingDrivesIsNamedWithTheStateThatShowsIt() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.clock();
        circuits.dataFlipFlop("Q", 0, "Qn");
        circuits.led("Z", "Q");
        circuits.led("W", "floating");

        assertThat(refusal(circuits)).containsExactly(new InferenceObstacle(Kind.UNDEFINED_OUTPUT,
                List.of("W", "S0")));
    }

    @Test
    void everyKindHasItsMessageKey() {
        assertThat(Kind.values()).allMatch(kind -> kind.key().startsWith("machine.infer."));
        assertThat(InferenceObstacle.MESSAGE_KEYS).hasSize(Kind.values().length);
    }

    /** The standard types with a T flip-flop that has an asynchronous «clr» pin (pin 4), like the ones of T2. */
    private static ComponentTypeRegistry registryWithClearableToggle() {
        ComponentTypeRegistry registry = new ComponentTypeRegistry();
        for (ComponentType type : StandardComponentTypes.registry().all()) {
            if (type.id().equals(SequentialTypes.FLIP_FLOP_T)) {
                List<PinSpec> pins = new ArrayList<>(type.pins());
                pins.add(PinSpec.input("clr", 2, 0));
                registry.register(new ComponentType(type.id(), type.category(), type.size(), pins,
                        type.parameters(), type.behaviorFactory()));
            } else {
                registry.register(type);
            }
        }
        return registry;
    }
}
