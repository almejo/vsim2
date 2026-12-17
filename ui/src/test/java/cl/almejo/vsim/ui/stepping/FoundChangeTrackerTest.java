package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.core.simulation.NetChangeReport.Outcome;
import cl.almejo.vsim.core.simulation.NetChangeRequest;
import cl.almejo.vsim.core.simulation.StepReport;
import cl.almejo.vsim.core.simulation.StepResult;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** When a search's report is the one the step text should tell: tied to the step it ended with, no longer. */
class FoundChangeTrackerTest {

    private static final NetChangeRequest REQUEST = new NetChangeRequest("net-1", "Lleno", false);

    private final FoundChangeTracker tracker = new FoundChangeTracker();

    private static NetChangeReport report(long sequence, Outcome outcome, long time) {
        return new NetChangeReport(sequence, REQUEST, outcome, Value.ZERO, Value.ONE, time);
    }

    private static StepReport step(long sequence, long time) {
        return new StepReport(sequence, new StepResult(time - 5, time, Set.of(), OptionalLong.empty(),
                Optional.empty()));
    }

    @Test
    void aFoundChangeIsTiedToTheStepItEndedWithAndGoesWhenAnotherStepComes() {
        NetChangeReport found = report(1, Outcome.FOUND, 40);

        assertThat(tracker.observe(Optional.of(found), Optional.of(step(7, 40)), false)).contains(found);
        assertThat(tracker.observe(Optional.of(found), Optional.of(step(7, 40)), false)).contains(found);
        assertThat(tracker.observe(Optional.of(found), Optional.of(step(8, 50)), false)).isEmpty();
    }

    @Test
    void whileRunningTheReportIsNotTiedYetAndTheSearchWritesItsReportBeforeItsSnapshot() {
        NetChangeReport found = report(1, Outcome.FOUND, 40);

        assertThat(tracker.observe(Optional.of(found), Optional.of(step(7, 40)), true)).isEmpty();
        assertThat(tracker.observe(Optional.of(found), Optional.of(step(7, 40)), false)).contains(found);
    }

    @Test
    void aReportThatFoundNothingOrWhoseStepIsAnotherTimeIsNeverTold() {
        assertThat(tracker.observe(Optional.of(report(1, Outcome.STABLE, 40)), Optional.of(step(7, 40)), false))
                .isEmpty();
        assertThat(tracker.observe(Optional.of(report(2, Outcome.FOUND, 40)), Optional.of(step(8, 60)), false))
                .isEmpty();
    }

    @Test
    void aNewerReportReplacesTheOlderOne() {
        NetChangeReport first = report(1, Outcome.FOUND, 40);
        NetChangeReport second = report(2, Outcome.FOUND, 70);
        tracker.observe(Optional.of(first), Optional.of(step(7, 40)), false);

        assertThat(tracker.observe(Optional.of(second), Optional.of(step(9, 70)), false)).contains(second);
    }

    @Test
    void withNoReportOrNoStepThereIsNothingToTell() {
        assertThat(tracker.observe(Optional.empty(), Optional.of(step(7, 40)), false)).isEmpty();
        assertThat(tracker.observe(Optional.of(report(1, Outcome.FOUND, 40)), Optional.empty(), false)).isEmpty();
    }
}
