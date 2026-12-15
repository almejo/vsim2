package cl.almejo.vsim.core.simulation;

import java.util.Objects;

/**
 * The receipt of the AI's rewinds ({@link SimulationThread#rewindWithin}): the {@code report} of the request and how
 * many rewinds really ran ({@code rewinds}). The time alone cannot tell: going back to before an input given at the
 * same time keeps the time and still goes back.
 */
public record RewindReport(RequestReport report, int rewinds) {

    public RewindReport {
        Objects.requireNonNull(report, "report");
        if (rewinds < 0) {
            throw new IllegalArgumentException("the rewinds cannot be negative: " + rewinds);
        }
    }
}
