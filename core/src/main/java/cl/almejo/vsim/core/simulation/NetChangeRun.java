package cl.almejo.vsim.core.simulation;

import java.util.Objects;
import java.util.Optional;

/**
 * The receipt of the AI's searches for a net's change ({@link SimulationThread#searchNetChangeWithin}): the
 * {@code report} of the request, how the {@code last} search ended and how many changes were {@code found}.
 * {@code last} is empty when none ran: refused while running, the history off for a search backward, or a net that is
 * not in the circuit.
 */
public record NetChangeRun(RequestReport report, Optional<NetChangeReport> last, int found) {

    public NetChangeRun {
        Objects.requireNonNull(report, "report");
        Objects.requireNonNull(last, "last");
        if (found < 0) {
            throw new IllegalArgumentException("the changes found cannot be negative: " + found);
        }
    }
}
