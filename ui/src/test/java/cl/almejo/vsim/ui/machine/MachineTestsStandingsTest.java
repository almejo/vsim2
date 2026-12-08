package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.logic.LogicValue;
import cl.almejo.vsim.core.machine.MachineDefinitions;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.MachineTestOutcomes;
import cl.almejo.vsim.core.machine.MachineTestRun;
import cl.almejo.vsim.core.machine.MachineTests;
import cl.almejo.vsim.core.machine.OutputAssignment;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A test whose machine columns all pass but whose compared circuit differs says it fails in the machine's Properties
 * and its non-chosen tab, like the table does (hand test 2026-12-07, D-7): the comparison runs apart and the text is
 * corrected when it ends.
 */
class MachineTestsStandingsTest {

    private final Deque<Runnable> worker = new ArrayDeque<>();
    private final Deque<Runnable> editor = new ArrayDeque<>();
    private final List<List<MachineTestOutcomes.Outcome>> answers = new ArrayList<>();
    private final MachineTestsStandings standings = new MachineTestsStandings(worker::add, editor::add,
            answers::add);
    private final CircuitDocument circuit = new CircuitDocument();

    @BeforeEach
    void spanish() {
        Messages.initialize(Messages.SPANISH);
    }

    /** x = 1 1 1 on the detector gives Z = 0, 0, 1, and that is what the test expects. */
    static MachineTest passing(String id) {
        MachineTest test = MachineTest.empty(id, "Prueba " + id, 3);
        for (int column = 0; column < 3; column++) {
            test = MachineTests.withInput(test, column, "x", true);
            test = MachineTests.withExpected(test, column, "Z", column == 2 ? LogicValue.ONE : LogicValue.ZERO);
        }
        return test;
    }

    private void runEverything() {
        while (!worker.isEmpty() || !editor.isEmpty()) {
            (worker.isEmpty() ? editor : worker).poll().run();
        }
    }

    private StateMachine detectorComparedWithADifferentCircuit() {
        circuit.putDefinition(differentDetector());
        return comparingWithTheDifferentDetector();
    }

    /** A detector whose S1 already gives Z = 1: id «otra». */
    static ComponentDefinition differentDetector() {
        StateMachine other = MachineFixtures.detector().withState("s1", state -> state.withOutputs(
                List.of(new OutputAssignment("Z", true))));
        return MachineDefinitions.edited(MachineDefinitions.create("otra", "Otra"), other);
    }

    /** The detector with a passing test that compares with «otra» and one that compares with nothing. */
    static StateMachine comparingWithTheDifferentDetector() {
        return MachineFixtures.detector().withTests(List.of(passing("p1").withCompareWith(Optional.of("otra")),
                passing("p2")));
    }

    @Test
    void theMachinesTestsSayFailsOnceTheComparisonEndsAndPassBeforeIt() {
        StateMachine machine = detectorComparedWithADifferentCircuit();

        Optional<List<MachineTestOutcomes.Outcome>> now = standings.ask(StandardComponentTypes.registry(), circuit,
                machine);

        assertThat(now).as("the comparison runs apart").isEmpty();
        assertThat(MachineTestsText.of(machine, now)).isEqualTo("2 pruebas: 2 pasan ✓");
        runEverything();
        assertThat(answers).hasSize(1);
        assertThat(MachineTestsText.of(machine, Optional.of(answers.getFirst())))
                .isEqualTo("2 pruebas: 1 pasa ✓, 1 falla ✗");
        assertThat(standings.ask(StandardComponentTypes.registry(), circuit, machine)).isPresent();
        assertThat(worker).as("the same ask runs nothing again").isEmpty();
    }

    @Test
    void theTabOfATestThatIsNotChosenTakesItsComparisonIntoAccount() {
        StateMachine machine = detectorComparedWithADifferentCircuit();
        standings.ask(StandardComponentTypes.registry(), circuit, machine);
        runEverything();
        MachineTestTableModel model = MachineTestTableModel.of(machine, 1, 0);

        assertThat(model.tabTitle(0)).as("without the outcomes, the machine alone").isEqualTo("Prueba p1 ✓");
        assertThat(model.tabTitle(0, Optional.of(answers.getFirst()))).isEqualTo("Prueba p1 ✗");
        assertThat(model.tabTitle(1, Optional.of(answers.getFirst()))).isEqualTo("Prueba p2 ✓");
    }

    @Test
    void machinesWhoseTestsCompareWithNothingAreAnsweredAtOnce() {
        StateMachine machine = MachineFixtures.detector().withTests(List.of(passing("p1")));

        Optional<List<MachineTestOutcomes.Outcome>> now = standings.ask(StandardComponentTypes.registry(), circuit,
                machine);

        assertThat(now).isPresent();
        assertThat(MachineTestOutcomes.summary(now.get())).isEqualTo(MachineTestRun.summary(machine));
        assertThat(worker).isEmpty();
    }

    @Test
    void anAnswerForAMachineThatChangedMeanwhileIsDropped() {
        StateMachine machine = detectorComparedWithADifferentCircuit();
        standings.ask(StandardComponentTypes.registry(), circuit, machine);
        standings.ask(StandardComponentTypes.registry(), circuit, machine.withTests(List.of(passing("p2"))));

        runEverything();

        assertThat(answers).isEmpty();
    }

    @Test
    void editingADefinitionNestedInTheComparedOneRunsAgain() {
        StateMachine machine = detectorComparedWithADifferentCircuit();
        ComponentDefinition inner = MachineDefinitions.edited(MachineDefinitions.create("adentro", "Adentro"),
                MachineFixtures.detector());
        circuit.putDefinition(inner);
        circuit.putDefinition(MachineComparisonRunsTest.using(circuit.definition("otra").orElseThrow(), "adentro"));
        standings.ask(StandardComponentTypes.registry(), circuit, machine);
        runEverything();

        circuit.putDefinition(inner.withName("Adentro cambiado"));

        assertThat(standings.ask(StandardComponentTypes.registry(), circuit, machine))
                .as("the compared component changed inside: its outcomes are stale").isEmpty();
        assertThat(worker).hasSize(1);
    }

    @Test
    void aRunAskedAndSupersededBeforeItStartsRunsNothing() {
        StateMachine machine = detectorComparedWithADifferentCircuit();
        standings.ask(StandardComponentTypes.registry(), circuit, machine);
        standings.ask(StandardComponentTypes.registry(), circuit, machine.withTests(List.of(passing("p3")
                .withCompareWith(Optional.of("otra")))));

        worker.poll().run();

        assertThat(editor).as("the first run was no longer wanted: nothing ran, nothing answers").isEmpty();
        runEverything();
        assertThat(answers).hasSize(1);
    }
}
