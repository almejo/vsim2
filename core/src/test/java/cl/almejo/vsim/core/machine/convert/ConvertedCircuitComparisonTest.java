package cl.almejo.vsim.core.machine.convert;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.logic.GeneratorOptions;
import cl.almejo.vsim.core.machine.ComponentComparison;
import cl.almejo.vsim.core.machine.MachinePin;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.MachineTestRun;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.TestColumn;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * «Comparar con» a machine's own converted circuit: every code and flip-flop agrees with the machine on every column
 * of a long random test with {@code RST} rows in the middle (found by the final review of hitos 5–7 with a probe).
 */
class ConvertedCircuitComparisonTest {

    private static final ComponentTypeRegistry REGISTRY = StandardComponentTypes.registry();

    @Test
    void aMachineAndItsConvertedCircuitAgreeOnEveryColumnRstRowsIncluded() {
        List<String> differences = new ArrayList<>();
        for (StateMachine machine : List.of(ConversionMachines.detector(), ConversionMachines.mealy(),
                ConversionMachines.bus(), ConversionMachines.initialNotFirst(), ConversionMachines.counter())) {
            for (StateEncoding encoding : StateEncoding.values()) {
                for (FlipFlopKind kind : FlipFlopKind.values()) {
                    ConversionOptions options = new ConversionOptions(encoding, kind, GeneratorOptions.DEFAULTS);
                    differences.addAll(differences(machine, options));
                }
            }
        }

        assertThat(differences).isEmpty();
    }

    private static List<String> differences(StateMachine machine, ConversionOptions options) {
        DefinitionBundle bundle = MachineConversion.build(machine, MachineConversion.plan(machine, options), "circuito",
                "Circuito", "Máquina", REGISTRY);
        CircuitDocument document = new CircuitDocument();
        bundle.all().forEach(document::putDefinition);
        MachineTest test = randomTest(machine);
        ComponentComparison.Reading reading = ComponentComparison.prepare(REGISTRY, document, machine, bundle.root())
                .orElseThrow().run(test);
        MachineTestRun.TestResult expected = MachineTestRun.run(machine, test);
        List<String> differences = new ArrayList<>();
        for (int column = 0; column < test.columns().size(); column++) {
            for (MachinePin pin : machine.outputs()) {
                Boolean wanted = expected.columns().get(column).outputs().get(pin.id());
                if (!reading.value(column, pin.id()).equals(Optional.ofNullable(wanted))) {
                    differences.add(machine.edge() + " " + options + " column " + column + " " + pin.name());
                }
            }
        }
        return differences;
    }

    /** Forty columns of random inputs, {@code RST} in the first one and in about one of seven others. */
    private static MachineTest randomTest(StateMachine machine) {
        Random random = new Random(7);
        List<TestColumn> columns = new ArrayList<>();
        for (int column = 0; column < 40; column++) {
            Map<String, Boolean> inputs = new HashMap<>();
            for (MachinePin pin : machine.inputs()) {
                inputs.put(pin.id(), random.nextBoolean());
            }
            columns.add(new TestColumn(inputs, Map.of(), column == 0 || random.nextInt(7) == 0));
        }
        return new MachineTest("t", "T", columns, true);
    }
}
