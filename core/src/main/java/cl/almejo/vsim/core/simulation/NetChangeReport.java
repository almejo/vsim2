package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.value.Value;

import java.util.Objects;

/**
 * How a search for a net's change, or for a CPU part's instruction ({@link InstructionRequest}), ended. The latter has
 * no value to tell: {@code before} and {@code after} are high impedance. With {@link Outcome#FOUND}, {@code before} and
 * {@code after} are the values on each side of the change, always read forward in time (also when the search went
 * backward: «0 → 1» is the same change from both sides). With any other outcome both are the net's value where the
 * simulation stands. {@code time} is where the simulation stands after it, except with {@link Outcome#NOTHING_EARLIER}:
 * the oldest saved time looked at, since the simulation did not move. A newer report has a greater {@code sequence}.
 */
public record NetChangeReport(long sequence, ChangeRequest request, Outcome outcome, Value before, Value after,
                              long time) {

    public enum Outcome {
        /** The net changed; the simulation stands right after it. */
        FOUND,
        /** Forward: nothing was left to happen and the net had not changed. */
        STABLE,
        /** Forward: a part asked for a pause (a Punto de parada) before the net changed. */
        PAUSED,
        /** Forward: too many instants with events ran without a change. */
        LIMIT,
        /** It was stopped before its end: forward it stays where it got, backward it is back where it began. */
        STOPPED,
        /** Backward: no earlier change is saved; the simulation did not move. */
        NOTHING_EARLIER,
        /** An instruction search forward: the CPU is stopped by a problem and will begin nothing more. */
        CPU_STOPPED
    }

    public NetChangeReport {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(before, "before");
        Objects.requireNonNull(after, "after");
    }
}
