package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.ClockStep;
import cl.almejo.vsim.core.value.Value;

import java.util.Map;
import java.util.Optional;

/**
 * Sees the clock edge a part acts on ({@link StandardParameters#EDGE}): only a direct step between 0 and 1 counts, as
 * in {@code RegisterBehavior}, so a clock that goes through Z or a conflict makes no edge. A behaviour keeps one,
 * {@linkplain #start starts} it with the clock's value in {@code initialize} and {@linkplain #step steps} it each time
 * the clock pin changes. Called on the simulation thread only.
 *
 * <p>The owner may leave out the step back ({@link #ignoredStep}, for {@code Behavior.ignoredStep}). The detector then
 * hears the edge's end value twice in a row, and that is an edge too: a pin is only told about changes, so the clock
 * went back in between, and cleanly, because Z or a conflict would have been told.
 */
public final class ClockEdgeDetector {

    private final boolean rising;
    private Value previous = Value.HIGH_IMPEDANCE;

    private ClockEdgeDetector(boolean rising) {
        this.rising = rising;
    }

    /**
     * A detector of {@code edge}, {@link StandardParameters#RISING} or {@link StandardParameters#FALLING}.
     *
     * @throws IllegalArgumentException for any other value
     */
    public static ClockEdgeDetector forEdge(String edge) {
        return switch (edge) {
            case StandardParameters.RISING -> new ClockEdgeDetector(true);
            case StandardParameters.FALLING -> new ClockEdgeDetector(false);
            default -> throw new IllegalArgumentException("unknown clock edge: " + edge);
        };
    }

    /** A detector of the edge the resolved {@code parameters} choose with {@link StandardParameters#EDGE}. */
    public static ClockEdgeDetector of(Map<String, Object> parameters) {
        return forEdge(String.valueOf(parameters.getOrDefault(StandardParameters.EDGE.name(),
                StandardParameters.EDGE.defaultValue())));
    }

    /**
     * For {@code Behavior.ignoredStep} of a part with nothing to do on its clock but this edge: on {@code clockPin},
     * the step that is not the edge; on any other pin, none.
     */
    public Optional<ClockStep> ignoredStep(int pinIndex, int clockPin) {
        if (pinIndex != clockPin) {
            return Optional.empty();
        }
        return Optional.of(rising ? ClockStep.FALL : ClockStep.RISE);
    }

    /** The clock's value when the part starts: what the first step is compared with. */
    public void start(Value clock) {
        previous = clock;
    }

    /**
     * The clock value the next {@link #step} is compared with: the whole state of the detector, for the owner's
     * {@code saveState} («volver atrás»). {@link Value} is immutable, so it can be kept as it is.
     */
    public Value previousClock() {
        return previous;
    }

    /** Puts back a value {@link #previousClock} returned earlier; the edge chosen never changes. */
    public void restorePreviousClock(Value clock) {
        previous = clock;
    }

    /**
     * Whether the clock, which just changed to {@code clock}, made the chosen edge; remembers {@code clock}. Only for
     * a change: the same value again means that the step back was ignored.
     */
    public boolean step(Value clock) {
        Value before = previous;
        previous = clock;
        return clock.equals(rising ? Value.ONE : Value.ZERO) && before.isFullyDefined();
    }
}
