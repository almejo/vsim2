package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.machine.MachineTestOutcomes;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * How a machine's saved tests stand with «Comparar con» counted ({@link MachineTestsStandings#ask}): their comparisons
 * still running, known, or failed as a whole (then only the machine's own verdicts are known, and why it failed).
 */
sealed interface MachineTestsStanding {

    /** The comparisons run apart and have not ended: nothing is said about the tests yet. */
    record Comparing() implements MachineTestsStanding {
    }

    /** Every test's outcome, a comparison that failed alone saying so in its outcome. */
    record Known(List<MachineTestOutcomes.Outcome> outcomes) implements MachineTestsStanding {

        public Known {
            outcomes = List.copyOf(outcomes);
        }

        @Override
        public Optional<List<MachineTestOutcomes.Outcome>> known() {
            return Optional.of(outcomes);
        }
    }

    /** The run of the comparisons failed: the tests are judged by the machine alone, and {@code reason} says why. */
    record Failed(String reason) implements MachineTestsStanding {

        public Failed {
            Objects.requireNonNull(reason, "reason");
        }
    }

    /** The tests' outcomes when they are known; empty while comparing or after a failed run. */
    default Optional<List<MachineTestOutcomes.Outcome>> known() {
        return Optional.empty();
    }
}
