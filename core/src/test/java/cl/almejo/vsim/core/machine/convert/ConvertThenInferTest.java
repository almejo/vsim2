package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.logic.GeneratorOptions;
import cl.almejo.vsim.core.machine.MachinePin;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.MachineTestRun;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.TestColumn;
import cl.almejo.vsim.core.machine.infer.InferenceNames;
import cl.almejo.vsim.core.machine.infer.InferenceResult;
import cl.almejo.vsim.core.machine.infer.MachineInference;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The round trip «Convertir a circuito» then «¿Qué máquina es?»: the circuit VSim builds reads back as a machine that
 * does the same, on either clock edge (a rising-edge machine's circuit has one NOT on its clock).
 */
class ConvertThenInferTest {

    private static final ComponentTypeRegistry REGISTRY = StandardComponentTypes.registry();

    @Test
    void everyConvertedCircuitReadsBackAsAMachineThatDoesTheSameOnItsEdge() {
        List<String> problems = new ArrayList<>();
        for (StateMachine machine : List.of(ConversionMachines.detector(),
                ConversionMachines.detector().withEdge(StateMachine.EDGE_RISING), ConversionMachines.mealy(),
                ConversionMachines.mealy().withEdge(StateMachine.EDGE_FALLING), ConversionMachines.initialNotFirst())) {
            for (StateEncoding encoding : StateEncoding.values()) {
                for (FlipFlopKind kind : FlipFlopKind.values()) {
                    problems.addAll(roundTrip(machine, new ConversionOptions(encoding, kind,
                            GeneratorOptions.DEFAULTS)));
                }
            }
        }

        assertThat(problems).isEmpty();
    }

    private static List<String> roundTrip(StateMachine machine, ConversionOptions options) {
        DefinitionBundle bundle = MachineConversion.build(machine, MachineConversion.plan(machine, options), "circuito",
                "Circuito", "Máquina", REGISTRY);
        CircuitDocument document = new CircuitDocument();
        bundle.root().body().elements().forEach(document::add);
        String tag = machine.edge() + " " + options.encoding() + " " + options.flipFlops() + ": ";
        InferenceResult result = MachineInference.infer(document, Set.of(), REGISTRY, InferenceNames.DEFAULTS);
        if (result instanceof InferenceResult.Refused refused) {
            return List.of(tag + "refused " + refused.obstacles());
        }
        StateMachine inferred = ((InferenceResult.Inferred) result).machine().machine();
        List<String> problems = new ArrayList<>();
        if (!inferred.edge().equals(machine.edge())) {
            problems.add(tag + "edge " + inferred.edge());
        }
        for (long seed = 0; seed < 10; seed++) {
            List<Map<String, Boolean>> byName = randomInputs(machine, seed);
            List<Map<String, Boolean>> expected = outputsByName(machine, byName);
            if (!expected.equals(outputsByName(inferred, byName))) {
                problems.add(tag + "differs with seed " + seed);
            }
        }
        return problems;
    }

    /** Thirty columns of random inputs by input name, {@code RST} now and then (the key {@code ""}). */
    private static List<Map<String, Boolean>> randomInputs(StateMachine machine, long seed) {
        Random random = new Random(seed);
        List<Map<String, Boolean>> columns = new ArrayList<>();
        for (int column = 0; column < 30; column++) {
            Map<String, Boolean> inputs = new HashMap<>();
            machine.inputNames().forEach(name -> inputs.put(name, random.nextBoolean()));
            inputs.put("", column == 0 || random.nextInt(11) == 0);
            columns.add(inputs);
        }
        return columns;
    }

    /** {@code machine}'s outputs by name, column by column, for {@code byName}'s inputs. */
    private static List<Map<String, Boolean>> outputsByName(StateMachine machine, List<Map<String, Boolean>> byName) {
        List<TestColumn> columns = new ArrayList<>();
        for (Map<String, Boolean> inputs : byName) {
            Map<String, Boolean> byId = new HashMap<>();
            machine.inputs().forEach(pin -> byId.put(pin.id(), inputs.get(pin.name())));
            columns.add(new TestColumn(byId, Map.of(), inputs.get("")));
        }
        List<Map<String, Boolean>> outputs = new ArrayList<>();
        for (MachineTestRun.ColumnResult column : MachineTestRun.run(machine, new MachineTest("t", "T", columns, true))
                .columns()) {
            Map<String, Boolean> named = new HashMap<>();
            for (MachinePin pin : machine.outputs()) {
                named.put(pin.name(), column.outputs().get(pin.id()));
            }
            outputs.add(named);
        }
        return outputs;
    }
}
