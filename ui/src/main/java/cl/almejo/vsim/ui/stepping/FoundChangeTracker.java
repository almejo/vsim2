package cl.almejo.vsim.ui.stepping;

import cl.almejo.vsim.core.simulation.NetChangeReport;
import cl.almejo.vsim.core.simulation.NetChangeRequest;
import cl.almejo.vsim.core.simulation.StepReport;

import java.util.Optional;

/**
 * Which search report the step text of a view tells: the change a search found, while the step it ended with is still
 * the latest one (whoever asked for the search, the AI too). A report is tied to the step that came with it the first
 * time {@link #observe} sees it with a paused simulation (the search writes its report and its step before the
 * snapshot that ends it, and says running until then); a later step, a click or a rewind lets go of it. It remembers
 * what it saw, so {@code observe} is a command to call once for every look. EDT only.
 */
final class FoundChangeTracker {

    private static final long NO_STEP = -1;

    private long seenSequence;
    private long tiedStepSequence = NO_STEP;

    /**
     * One look at the latest report and step of the circuit.
     *
     * @param running whether the snapshot shown says running: a report seen then is not tied yet
     * @return the report to tell with the step text, empty when the plain step text is the one to show
     */
    Optional<NetChangeReport> observe(Optional<NetChangeReport> report, Optional<StepReport> step, boolean running) {
        if (report.isPresent() && !running && report.get().sequence() > seenSequence) {
            seenSequence = report.get().sequence();
            // an instruction search has no value to tell
            boolean found = report.get().outcome() == NetChangeReport.Outcome.FOUND
                    && report.get().request() instanceof NetChangeRequest;
            tiedStepSequence = found && step.isPresent() && step.get().result().time() == report.get().time()
                    ? step.get().sequence() : NO_STEP;
        }
        return report.filter(each -> each.sequence() == seenSequence && step.isPresent()
                && step.get().sequence() == tiedStepSequence);
    }
}
