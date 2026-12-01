package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.logic.LogicValue;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** «Comparar con»: a component with the machine's pins runs beside it, column by column, in its own small run. */
class ComponentComparisonTest {

    private static final String INPUTS = "01101100";

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private final CircuitDocument document = new CircuitDocument();
    private final StateMachine detector = MachineExamples.twoOnesDetector();

    @Test
    void aComponentWithTheMachinesPinsMatchesAndOneWithOtherPinsDoesNot() {
        ComponentDefinition copy = definition("copia", detector);
        ComponentDefinition moreInputs = definition("mas", detector.withPinNames(List.of("x", "y"),
                List.of("Z")));

        assertThat(ComponentComparison.matches(detector, copy)).isTrue();
        assertThat(ComponentComparison.matches(detector, moreInputs)).isFalse();
    }

    @Test
    void aCopyOfTheMachineAgreesWithItOnEveryColumn() {
        ComponentComparison comparison = comparisonWith(definition("copia", detector));
        MachineTest test = withInputs(INPUTS);

        ComponentComparison.Reading reading = comparison.run(test);

        MachineTestRun.TestResult machine = MachineTestRun.run(detector, test);
        assertThat(reading.columns()).isEqualTo(INPUTS.length());
        for (int column = 0; column < INPUTS.length(); column++) {
            assertThat(reading.value(column, "Z")).as("column " + column)
                    .contains(machine.columns().get(column).outputs().get("Z"));
        }
    }

    @Test
    void aMachineThatDiffersTurnsUpTheColumnsWhereItDoes() {
        StateMachine other = detector.withState("s1", state -> state.withOutputs(
                List.of(new OutputAssignment("Z", true))));
        ComponentComparison comparison = comparisonWith(definition("distinta", other));
        MachineTest test = withInputs(INPUTS);

        ComponentComparison.Reading reading = comparison.run(test);

        MachineTestRun.TestResult machine = MachineTestRun.run(detector, test);
        List<Integer> differing = new java.util.ArrayList<>();
        for (int column = 0; column < INPUTS.length(); column++) {
            if (!reading.value(column, "Z").equals(Optional.of(machine.columns().get(column).outputs().get("Z")))) {
                differing.add(column);
            }
        }
        assertThat(differing).isNotEmpty().isNotEqualTo(List.of(0, 1, 2, 3, 4, 5, 6, 7));
        assertThat(machine.columns().get(2).stateId()).isEqualTo("s1");
        assertThat(reading.value(2, "Z")).contains(true);
    }

    @Test
    void theRstRowResetsTheComponentToo() {
        ComponentComparison comparison = comparisonWith(definition("copia", detector));
        MachineTest test = MachineTests.withReset(withInputs("11110"), 3, true);

        ComponentComparison.Reading reading = comparison.run(test);

        MachineTestRun.TestResult machine = MachineTestRun.run(detector, test);
        for (int column = 0; column < 5; column++) {
            assertThat(reading.value(column, "Z")).as("column " + column)
                    .contains(machine.columns().get(column).outputs().get("Z"));
        }
    }

    @Test
    void aRisingEdgeMachineIsComparedOnItsOwnEdge() {
        StateMachine rising = detector.withEdge(StateMachine.EDGE_RISING);
        ComponentComparison comparison = comparisonFor(rising, definition("copia", rising));
        MachineTest test = withInputs(INPUTS);

        ComponentComparison.Reading reading = comparison.run(test);

        MachineTestRun.TestResult machine = MachineTestRun.run(rising, test);
        for (int column = 0; column < INPUTS.length(); column++) {
            assertThat(reading.value(column, "Z")).as("column " + column)
                    .contains(machine.columns().get(column).outputs().get("Z"));
        }
    }

    @Test
    void aComponentOnTheOtherClockEdgeTurnsUpDifferences() {
        StateMachine rising = detector.withEdge(StateMachine.EDGE_RISING);
        MachineTest test = withInputs(INPUTS);

        assertThat(differingColumns(rising, comparisonFor(rising, definition("bajada", detector)).run(test), test))
                .as("a falling-edge copy beside the rising-edge machine").isNotEmpty();
        assertThat(differingColumns(detector, comparisonWith(definition("subida", rising)).run(test), test))
                .as("a rising-edge copy beside the falling-edge machine").isNotEmpty();
    }

    @Test
    void aRunOverItsBudgetSaysFromWhichColumnItRanOutOfTime() {
        ComponentComparison comparison = comparisonWith(definition("copia", detector));
        MachineTest test = withInputs(INPUTS);

        ComponentComparison.Reading reading = comparison.run(test, 30);

        assertThat(reading.overBudgetFrom()).isPresent();
        int stopped = reading.overBudgetFrom().getAsInt();
        assertThat(stopped).isLessThan(INPUTS.length());
        assertThat(reading.ranOutOfTime(stopped)).isTrue();
        assertThat(reading.value(stopped, "Z")).isEmpty();
        assertThat(comparisonWith(definition("copia", detector)).run(test).overBudgetFrom()).isEmpty();
    }

    @Test
    void aBusSideIsReadBitByBit() {
        StateMachine bus = detector.withBus(true, true);
        ComponentComparison comparison = comparisonFor(bus, definition("copia", bus));
        MachineTest test = withInputs(INPUTS);

        ComponentComparison.Reading reading = comparison.run(test);

        MachineTestRun.TestResult machine = MachineTestRun.run(bus, test);
        for (int column = 0; column < INPUTS.length(); column++) {
            assertThat(reading.value(column, "Z")).as("column " + column)
                    .contains(machine.columns().get(column).outputs().get("Z"));
        }
    }

    @Test
    void noComparisonIsMadeForAComponentWithOtherPins() {
        ComponentDefinition moreInputs = definition("mas", detector.withPinNames(List.of("x", "y"),
                List.of("Z")));

        assertThat(ComponentComparison.prepare(registry, document, detector, moreInputs)).isEmpty();
    }

    private static List<Integer> differingColumns(StateMachine machine, ComponentComparison.Reading reading,
                                                  MachineTest test) {
        MachineTestRun.TestResult expected = MachineTestRun.run(machine, test);
        List<Integer> differing = new java.util.ArrayList<>();
        for (int column = 0; column < test.columns().size(); column++) {
            for (MachinePin pin : machine.outputs()) {
                Boolean wanted = expected.columns().get(column).outputs().get(pin.id());
                if (!reading.value(column, pin.id()).equals(Optional.ofNullable(wanted))) {
                    differing.add(column);
                }
            }
        }
        return differing;
    }

    private ComponentComparison comparisonWith(ComponentDefinition compared) {
        return comparisonFor(detector, compared);
    }

    private ComponentComparison comparisonFor(StateMachine machine, ComponentDefinition compared) {
        return ComponentComparison.prepare(registry, document, machine, compared).orElseThrow();
    }

    private ComponentDefinition definition(String id, StateMachine machine) {
        ComponentDefinition definition = MachineDefinitions.edited(MachineDefinitions.create(id, id), machine);
        document.putDefinition(definition);
        return definition;
    }

    private static MachineTest withInputs(String inputs) {
        MachineTest test = MachineTest.empty("p1", "Prueba", inputs.length());
        for (int column = 0; column < inputs.length(); column++) {
            test = MachineTests.withInput(test, column, "x", inputs.charAt(column) == '1');
        }
        return MachineTests.withExpected(test, 2, "Z", LogicValue.ONE);
    }
}
