package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.bundled.BundledExamples;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.io.CircuitFormatException;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.machine.MachineEvaluator;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.infer.InferenceNames;
import cl.almejo.vsim.core.machine.infer.InferenceObstacle;
import cl.almejo.vsim.core.machine.infer.InferenceResult;
import cl.almejo.vsim.core.machine.infer.MachineInference;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The two halves of the machines feature agree: a machine converted to a circuit (hito 5) and that circuit read back as
 * a machine («¿Qué máquina es?», hito 6) behave the same, for every example machine, state code and flip-flop kind.
 * A combination the reading legitimately refuses is asserted by its reason.
 */
class ConversionRoundTripTest {

    private static final ComponentTypeRegistry REGISTRY = StandardComponentTypes.registry();

    /** The reasons the reading may give for a combination; none: it must read it back. */
    private static Set<InferenceObstacle.Kind> expectedRefusal(StateMachine machine) {
        if (machine.outputNames().isEmpty()) {
            return Set.of(InferenceObstacle.Kind.NO_OUTPUTS);
        }
        // a rising-edge machine's circuit has one NOT on CLK, which the reading follows: it is read back too
        return Set.of();
    }

    private static List<StateMachine> machines() throws CircuitFormatException {
        List<StateMachine> machines = new ArrayList<>(List.of(ConversionMachines.detector(),
                ConversionMachines.detector().withEdge(StateMachine.EDGE_RISING), ConversionMachines.counter(),
                ConversionMachines.mealy(), ConversionMachines.mealy().withEdge(StateMachine.EDGE_FALLING),
                ConversionMachines.initialNotFirst()));
        for (String id : BundledExamples.stateMachineIds()) {
            BundledExamples.open(id, REGISTRY).definitions().stream()
                    .flatMap(definition -> definition.machine().stream()).forEach(machines::add);
        }
        return machines;
    }

    @Test
    void aConvertedMachineReadBackBehavesTheSameForEveryCodeAndFlipFlop() throws CircuitFormatException {
        int read = 0;
        for (StateMachine machine : machines()) {
            for (StateEncoding encoding : StateEncoding.values()) {
                for (FlipFlopKind kind : FlipFlopKind.values()) {
                    String label = machine.states().size() + " states, " + machine.edge() + ", " + encoding + ", "
                            + kind;
                    ConversionOptions options = ConversionOptions.DEFAULTS.withEncoding(encoding).withFlipFlops(kind);
                    DefinitionBundle bundle = MachineConversion.build(machine,
                            MachineConversion.plan(machine, options), "round-trip", "Round trip", REGISTRY);

                    InferenceResult result = MachineInference.infer(bundle.root().bodyDocument(), Set.of(), REGISTRY,
                            InferenceNames.DEFAULTS);

                    Set<InferenceObstacle.Kind> reasons = expectedRefusal(machine);
                    if (reasons.isEmpty()) {
                        assertThat(result).as(label).isInstanceOf(InferenceResult.Inferred.class);
                        StateMachine inferred = ((InferenceResult.Inferred) result).machine().machine();
                        assertThat(inferred.edge()).as(label).isEqualTo(machine.edge());
                        assertThat(differences(machine, inferred)).as(label).isEmpty();
                        read++;
                    } else {
                        assertThat(result).as(label).isInstanceOf(InferenceResult.Refused.class);
                        assertThat(((InferenceResult.Refused) result).obstacles()).as(label)
                                .allSatisfy(obstacle -> assertThat(reasons).contains(obstacle.kind()));
                    }
                }
            }
        }
        assertThat(read).as("combinations read back and compared").isGreaterThan(20);
    }

    @Test
    void theComparisonSeesAMachineThatDiffers() {
        StateMachine detector = ConversionMachines.detector();
        StateMachine otherOutput = detector.withState("s1",
                state -> state.withOutputs(List.of(new OutputAssignment("Z", true))));

        assertThat(differences(detector, detector)).isEmpty();
        assertThat(differences(detector, otherOutput)).isNotEmpty();
    }

    /** Walks both machines together over every input combination from their initial states; what differs. */
    private static List<String> differences(StateMachine original, StateMachine inferred) {
        List<String> inputs = original.inputNames();
        List<String> found = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Deque<String[]> pending = new ArrayDeque<>();
        String[] start = {original.initialStateId().orElseThrow(), inferred.initialStateId().orElseThrow()};
        pending.add(start);
        seen.add(start[0] + "|" + start[1]);
        while (!pending.isEmpty() && found.isEmpty()) {
            String[] pair = pending.poll();
            for (int combination = 0; combination < 1 << inputs.size(); combination++) {
                Map<String, Boolean> values = new LinkedHashMap<>();
                for (int index = 0; index < inputs.size(); index++) {
                    values.put(inputs.get(index), (combination >> index & 1) == 1);
                }
                String at = pair[0] + "/" + pair[1] + " " + values;
                for (String output : original.outputNames()) {
                    boolean expected = MachineEvaluator.outputs(original, pair[0], values)
                            .getOrDefault(output, false);
                    boolean actual = MachineEvaluator.outputs(inferred, pair[1], values).getOrDefault(output, false);
                    if (expected != actual) {
                        found.add(at + " output " + output);
                    }
                }
                Optional<MachineEvaluator.MachineStep> originalNext = MachineEvaluator.next(original, pair[0], values);
                Optional<MachineEvaluator.MachineStep> inferredNext = MachineEvaluator.next(inferred, pair[1], values);
                if (originalNext.isEmpty() || inferredNext.isEmpty()) {
                    continue;
                }
                String[] next = {originalNext.get().nextStateId(), inferredNext.get().nextStateId()};
                if (seen.add(next[0] + "|" + next[1])) {
                    pending.add(next);
                }
            }
        }
        return found;
    }
}
