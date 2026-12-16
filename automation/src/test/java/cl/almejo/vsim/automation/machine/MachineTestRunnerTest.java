package cl.almejo.vsim.automation.machine;

import cl.almejo.vsim.core.machine.MachineTest;
import cl.almejo.vsim.core.machine.MachineTestOutcomes;
import cl.almejo.vsim.core.machine.MachineTestRun;
import cl.almejo.vsim.core.machine.StateMachine;
import cl.almejo.vsim.core.machine.TestColumn;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** The answer of a run that has no columns to report: the one a test that could not start gives. */
class MachineTestRunnerTest {

    @Test
    void aRunWithNoColumnsHasNoStatesNoOutputsAndNoFinalState() {
        StateMachine machine = StateMachine.initial();
        MachineTest test = new MachineTest("t", "Sin arranque", List.of(TestColumn.EMPTY));
        MachineTestRun.TestResult result = new MachineTestRun.TestResult(List.of(),
                Optional.of(MachineTestRun.TestStop.NO_INITIAL_STATE));

        MachineTestRuns.Run run = MachineTestRunner.run(machine, test, MachineTestOutcomes.Outcome.ofMachine(result),
                Optional.of("Sin arranque"));

        assertThat(run.states()).isEmpty();
        assertThat(run.finalState()).isEmpty();
        assertThat(run.mismatches()).isEmpty();
        assertThat(run.comparedDifferences()).isEmpty();
        assertThat(run.outputs()).allSatisfy((pinName, bits) -> assertThat(bits).isEmpty());
        assertThat(run.stop()).contains("NO_INITIAL_STATE");
        assertThat(run.verdict()).isEqualTo("NOTHING_EXPECTED");
    }
}
