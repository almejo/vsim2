package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.logic.LogicValue;
import cl.almejo.vsim.core.machine.ComponentComparison;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.MachineTestRun;
import cl.almejo.vsim.core.machine.MachineTests;
import cl.almejo.vsim.core.machine.StateMachine;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** What the rows, tooltips and summary of a test table say when it compares with a component of the circuit. */
class MachineTestComparisonLabelsTest {

    private static final String COMPONENT = "Detector 11 · circuito";

    private final StateMachine machine = MachineFixtures.detector();
    private final String outputId = machine.outputs().getFirst().id();
    private final String inputId = machine.inputs().getFirst().id();

    /**
     * A test of {@code columns} columns with x = 1 everywhere, expecting {@code wrong} columns to give the other value.
     */
    private StateMachine withTest(int columns, Set<Integer> wrong) {
        MachineTest test = MachineTest.empty("p1", "Prueba 1", columns);
        for (int column = 0; column < columns; column++) {
            test = MachineTests.withInput(test, column, inputId, true);
        }
        StateMachine run = machine.withTests(List.of(test));
        MachineTestRun.TestResult result = MachineTestRun.run(run, test);
        for (int column = 0; column < columns; column++) {
            boolean gave = Boolean.TRUE.equals(result.columns().get(column).outputs().get(outputId));
            boolean expected = wrong.contains(column) != gave;
            test = MachineTests.withExpected(test, column, outputId, expected ? LogicValue.ONE : LogicValue.ZERO);
        }
        return machine.withTests(List.of(test));
    }

    /** What the component gave: the machine's value, the other one in {@code red} columns. */
    private ComponentComparison.Reading reading(StateMachine run, Set<Integer> red) {
        MachineTestRun.TestResult result = MachineTestRun.run(run, run.tests().getFirst());
        List<Map<String, Boolean>> byColumn = new ArrayList<>();
        for (int column = 0; column < result.columns().size(); column++) {
            boolean gave = Boolean.TRUE.equals(result.columns().get(column).outputs().get(outputId));
            byColumn.add(Map.of(outputId, red.contains(column) != gave));
        }
        return new ComponentComparison.Reading(byColumn);
    }

    private static List<String> labels(MachineTestTableModel table) {
        return table.rows().stream().map(MachineTestTableModel.Row::label).toList();
    }

    private static int comparedRow(MachineTestTableModel table) {
        return table.rows().indexOf(table.rows().stream()
                .filter(found -> found.kind() == MachineTestTableModel.Kind.COMPARED).findFirst().orElseThrow());
    }

    @Test
    void withoutComparisonTheOutputKeepsItsNameAndTheExpectedRowSaysEsperada() {
        MachineTestTableModel table = MachineTestTableModel.of(withTest(4, Set.of()), 0, 0);

        assertThat(labels(table)).contains("Z", "Z esperada").doesNotContain("Z de la máquina");
    }

    @Test
    void withComparisonTheThreeRowsSayWhatTheyAre() {
        StateMachine run = withTest(4, Set.of());
        MachineTestTableModel table = MachineTestTableModel.of(run, 0, 0, Optional.of(reading(run, Set.of())))
                .withComparedName(COMPONENT);

        assertThat(labels(table)).contains("Z de la máquina", "Z de «" + COMPONENT + "»", "Z esperada");
    }

    @Test
    void theRowsKeepTheirNamesWhenTheLayoutOrAnotherTestIsChosen() {
        StateMachine run = withTest(4, Set.of());
        MachineTestTableModel table = MachineTestTableModel.of(run, 0, 0, Optional.of(reading(run, Set.of())))
                .withComparedName(COMPONENT);

        assertThat(labels(table.withLayout(MachineTestLayout.basic()))).contains("Z de «" + COMPONENT + "»");
        assertThat(labels(MachineTestTableModel.of(run, 0, 1, Optional.of(reading(run, Set.of())), table)))
                .contains("Z de «" + COMPONENT + "»");
    }

    @Test
    void theVioletRowsTellWhatTheyShowAndWhenRed() {
        StateMachine run = withTest(4, Set.of());
        MachineTestTableModel table = MachineTestTableModel.of(run, 0, 0, Optional.of(reading(run, Set.of(2))))
                .withComparedName(COMPONENT);
        int row = comparedRow(table);

        assertThat(table.tooltip(row, 0)).contains("Lo que da el componente «" + COMPONENT
                + "» de este circuito con las mismas entradas. Rojo: da otra cosa que la máquina en ese borde.");
        assertThat(table.tooltip(row, 2)).hasValueSatisfying(text -> assertThat(text).contains("El circuito dio"));
        assertThat(table.rowTooltip(row)).hasValueSatisfying(
                text -> assertThat(text).startsWith("Lo que da el componente «" + COMPONENT + "»"));
    }

    @Test
    void aRowWithoutComparisonHasNoRowTooltipToAdd() {
        MachineTestTableModel table = MachineTestTableModel.of(withTest(4, Set.of()), 0, 0);

        assertThat(table.rowTooltip(0)).isEmpty();
    }

    @Test
    void whenOnlyTheComponentDiffersTheSummaryKeepsItsShortForm() {
        StateMachine run = withTest(4, Set.of());
        MachineTestTableModel table = MachineTestTableModel.of(run, 0, 0, Optional.of(reading(run, Set.of(2))))
                .withComparedName(COMPONENT);

        assertThat(table.summary()).contains("en el flanco 3 el circuito dio");
    }

    @Test
    void whenBothCausesHappenTheSummarySeparatesThemWithCollapsedRanges() {
        StateMachine run = withTest(9, Set.of(1));
        MachineTestTableModel table = MachineTestTableModel.of(run, 0, 0,
                Optional.of(reading(run, Set.of(2, 3, 4, 5, 6, 7)))).withComparedName(COMPONENT);

        assertThat(table.summary()).endsWith("· flanco 2: la máquina dio «Z» = 0 y esperabas 1"
                + " · flancos 3–8: el circuito da distinto que la máquina");
    }

    @Test
    void separateColumnsInTheSummaryAreListedWithCommas() {
        StateMachine run = withTest(9, Set.of(1));
        MachineTestTableModel table = MachineTestTableModel.of(run, 0, 0, Optional.of(reading(run, Set.of(3, 4, 7))))
                .withComparedName(COMPONENT);

        assertThat(table.summary()).endsWith("flancos 4–5, 8: el circuito da distinto que la máquina");
    }
}
