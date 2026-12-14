package cl.almejo.vsim.core.simulation;

import java.util.Objects;

/**
 * What {@link SimulationEngine#apply} did with an input: {@code taken} is how many bytes (a typed sequence) or
 * characters (typed characters) the part took, 0 for every other input; {@code changed} is false only for live values
 * that left every component as it was, true for every other input.
 */
public record InputResult(int taken, boolean changed) {

    /** An input with nothing to report beyond having been applied. */
    static final InputResult APPLIED = new InputResult(0, true);

    /** The result of an input applied while tracking the nets that changed, with the step it makes. */
    public record Tracked(InputResult result, StepResult step) {

        public Tracked {
            Objects.requireNonNull(result, "result");
            Objects.requireNonNull(step, "step");
        }
    }
}
