package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.CircuitFragment;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.logic.LogicValue;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** A test of a machine counts a red «Comparar con» column as failed, in every place that says how tests did. */
class MachineTestOutcomesTest {

    private static final String INPUTS = "01101100";

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private final CircuitDocument document = new CircuitDocument();
    private final StateMachine detector = MachineExamples.twoOnesDetector();

    @Test
    void aTestWhoseMachineColumnsPassButWhoseComparedComponentDiffersFails() {
        StateMachine other = detector.withState("s1", state -> state.withOutputs(
                List.of(new OutputAssignment("Z", true))));
        document.putDefinition(definition("distinta", other));
        StateMachine machine = detector.withTests(List.of(expectingWhatTheMachineGives(detector).withCompareWith(
                Optional.of("distinta"))));

        assertThat(MachineTestRun.summary(machine).passing()).as("the machine alone").isEqualTo(1);
        List<MachineTestOutcomes.Outcome> outcomes = MachineTestOutcomes.prepare(registry, document, machine).run();

        assertThat(outcomes.getFirst().verdict()).isEqualTo(MachineTestRun.Verdict.FAIL);
        assertThat(outcomes.getFirst().differences(2)).isNotEmpty();
        MachineTestRun.TestSummary summary = MachineTestOutcomes.summary(outcomes);
        assertThat(summary.passing()).isZero();
        assertThat(summary.failing()).isEqualTo(1);
    }

    @Test
    void aTestWhoseComparedComponentAgreesStillPasses() {
        document.putDefinition(definition("copia", detector));
        StateMachine machine = detector.withTests(List.of(expectingWhatTheMachineGives(detector).withCompareWith(
                Optional.of("copia"))));

        MachineTestRun.TestSummary summary = MachineTestOutcomes.summary(
                MachineTestOutcomes.prepare(registry, document, machine).run());

        assertThat(summary.passing()).isEqualTo(1);
        assertThat(summary.failing()).isZero();
    }

    @Test
    void aComparisonThatCannotRunIsCountedByTheMachineAlone() {
        StateMachine machine = detector.withTests(List.of(expectingWhatTheMachineGives(detector).withCompareWith(
                Optional.of("no-existe"))));

        MachineTestRun.TestSummary summary = MachineTestOutcomes.summary(
                MachineTestOutcomes.prepare(registry, document, machine).run());

        assertThat(summary.passing()).isEqualTo(1);
        assertThat(summary.failing()).isZero();
    }

    @Test
    void aComparisonThatFailsWhileRunningIsCountedByTheMachineAloneAndSaysWhy() {
        MachineBody box = MachineBody.of(detector.withUsedNamesAdded());
        List<Component> parts = new ArrayList<>(box.body().components());
        parts.add(new Component(new ElementId("rara"), "tipo-que-no-existe", new GridPoint(4, 4), Rotation.R0,
                Map.of(), ""));
        document.putDefinition(new ComponentDefinition("rota", "Rota", "", box.size(), box.pinout(),
                new CircuitFragment(parts, box.body().wires(), box.body().labels())));
        StateMachine machine = detector.withTests(List.of(expectingWhatTheMachineGives(detector).withCompareWith(
                Optional.of("rota"))));

        List<MachineTestOutcomes.Outcome> outcomes = MachineTestOutcomes.prepare(registry, document, machine).run();

        assertThat(outcomes.getFirst().verdict()).isEqualTo(MachineTestRun.Verdict.PASS);
        assertThat(outcomes.getFirst().comparisonFailure()).hasValueSatisfying(
                reason -> assertThat(reason).contains("tipo-que-no-existe"));
        assertThat(MachineTestOutcomes.comparisonFailure(outcomes)).isEqualTo(outcomes.getFirst().comparisonFailure());
    }

    private ComponentDefinition definition(String id, StateMachine machine) {
        return MachineDefinitions.edited(MachineDefinitions.create(id, id), machine);
    }

    private static MachineTest expectingWhatTheMachineGives(StateMachine machine) {
        MachineTest test = MachineTest.empty("p1", "Prueba", INPUTS.length());
        for (int column = 0; column < INPUTS.length(); column++) {
            test = MachineTests.withInput(test, column, "x", INPUTS.charAt(column) == '1');
        }
        MachineTestRun.TestResult result = MachineTestRun.run(machine, test);
        for (int column = 0; column < INPUTS.length(); column++) {
            test = MachineTests.withExpected(test, column, "Z", result.columns().get(column).outputs().get("Z")
                    ? LogicValue.ONE : LogicValue.ZERO);
        }
        return test;
    }
}
