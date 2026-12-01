package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.ComponentComparison;
import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.MachineTestRun;
import cl.almejo.vsim.core.machine.MachineTests;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The test table with «Comparar con»: one row per output for the circuit, a column red where it differs. */
class MachineTestComparisonRowsTest {

    private final StateMachine machine = MachineFixtures.detector().withTests(List.of(
            MachineTests.withInput(MachineTests.withInput(MachineTest.empty("p1", "Prueba 1", 3), 0, "x", true), 1,
                    "x", true)));

    @BeforeEach
    void spanish() {
        Messages.initialize(Messages.SPANISH);
    }

    private static Optional<ComponentComparison.Reading> reading(List<Map<String, Boolean>> columns) {
        return Optional.of(new ComponentComparison.Reading(columns));
    }

    private static List<MachineTestTableModel.Kind> kinds(MachineTestTableModel model) {
        return model.rows().stream().map(MachineTestTableModel.Row::kind).toList();
    }

    @Test
    void withoutAReadingThereIsNoRowOfTheCircuit() {
        MachineTestTableModel model = MachineTestTableModel.of(machine, 0, 0);

        assertThat(kinds(model)).doesNotContain(MachineTestTableModel.Kind.COMPARED);
        assertThat(model.comparing()).isFalse();
    }

    @Test
    void eachOutputGetsARowOfTheCircuitRightAfterItsOwn() {
        MachineTestTableModel model = MachineTestTableModel.of(machine, 0, 0,
                reading(List.of(Map.of("Z", false), Map.of("Z", false), Map.of("Z", true))));

        List<MachineTestTableModel.Kind> kinds = kinds(model);
        int output = kinds.indexOf(MachineTestTableModel.Kind.OUTPUT);
        assertThat(kinds.get(output + 1)).isEqualTo(MachineTestTableModel.Kind.COMPARED);
        assertThat(kinds.get(output + 2)).isEqualTo(MachineTestTableModel.Kind.EXPECTED);
        assertThat(model.rows().get(output + 1).label()).isEqualTo("Z del circuito");
        assertThat(MachineTestTableModel.Kind.COMPARED.editable()).isFalse();
        assertThat(model.comparing()).isTrue();
    }

    @Test
    void aColumnWhereTheCircuitDiffersFromTheMachineIsMarked() {
        // the machine gives Z = 0, 0, 1 here (S0, S1, S2); the circuit gives 0, 1 and nothing at all
        MachineTestTableModel model = MachineTestTableModel.of(machine, 0, 0,
                reading(List.of(Map.of("Z", false), Map.of("Z", true), Map.of())));

        assertThat(model.comparedDiffers(0, "Z")).isFalse();
        assertThat(model.comparedDiffers(1, "Z")).isTrue();
        assertThat(model.comparedDiffers(2, "Z")).as("no value: it differs").isTrue();
        assertThat(model.compared(1, "Z")).contains(true);
        assertThat(model.compared(2, "Z")).isEmpty();
    }

    @Test
    void theTooltipOfADifferingCellSaysWhatEachGave() {
        MachineTestTableModel model = MachineTestTableModel.of(machine, 0, 0,
                reading(List.of(Map.of("Z", false), Map.of("Z", true), Map.of("Z", true))));
        int row = kinds(model).indexOf(MachineTestTableModel.Kind.COMPARED);

        assertThat(model.tooltip(row, 1)).hasValueSatisfying(text -> assertThat(text).contains("circuito")
                .contains("1").contains("0"));
        assertThat(model.tooltip(row, 0)).isPresent();
    }

    @Test
    void aRedColumnCountsAsAFailInTheVerdictRowTheSummaryAndTheTab() {
        // nothing is expected; the machine gives Z = 0, 0, 1 and the circuit 0, 1, 1: column 2 is red
        MachineTestTableModel model = MachineTestTableModel.of(machine, 0, 0,
                reading(List.of(Map.of("Z", false), Map.of("Z", true), Map.of("Z", true))));
        int verdictRow = kinds(model).indexOf(MachineTestTableModel.Kind.VERDICT);

        assertThat(model.verdict(0)).contains(MachineTestRun.Verdict.NOTHING_EXPECTED);
        assertThat(model.verdict(1)).contains(MachineTestRun.Verdict.FAIL);
        assertThat(model.verdict(2)).contains(MachineTestRun.Verdict.NOTHING_EXPECTED);
        assertThat(model.summary()).isEqualTo("Prueba «Prueba 1»: 0 ✓, 1 ✗ · en el flanco 2 el circuito dio «Z» = 1");
        assertThat(model.tabTitle(0)).isEqualTo("Prueba 1 ✗");
        assertThat(model.tooltip(verdictRow, 1)).hasValueSatisfying(text -> assertThat(text).contains("circuito"));
    }

    @Test
    void aColumnTheRunHadNoTimeForSaysWhyInItsTooltipAndTheSummary() {
        // the component never rests: the run went over its budget before column 2
        MachineTestTableModel model = MachineTestTableModel.of(machine, 0, 0, Optional.of(
                new ComponentComparison.Reading(List.of(Map.of("Z", false), Map.of(), Map.of()),
                        java.util.OptionalInt.of(1))));
        int row = kinds(model).indexOf(MachineTestTableModel.Kind.COMPARED);

        assertThat(model.tooltip(row, 1)).contains(Messages.text("machine.test.cell.comparedOutOfTime"));
        assertThat(model.summary()).endsWith(Messages.format("machine.test.summary.comparedOutOfTime", 2));
    }

    @Test
    void withoutARedColumnTheVerdictsAreTheMachines() {
        MachineTestTableModel model = MachineTestTableModel.of(machine, 0, 0,
                reading(List.of(Map.of("Z", false), Map.of("Z", false), Map.of("Z", true))));

        assertThat(model.verdict(1)).contains(MachineTestRun.Verdict.NOTHING_EXPECTED);
        assertThat(model.tabTitle(0)).isEqualTo("Prueba 1");
    }
}
