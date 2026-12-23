package cl.almejo.vsim.core.component;

import cl.almejo.vsim.core.value.Value;

/**
 * A clean step of a one-bit input, straight between 0 and 1. A part that acts on one of them can say it has no use for
 * the other ({@link Behavior#ignoredStep}).
 */
public enum ClockStep {

    /** From 0 to 1. */
    RISE(Value.ZERO, Value.ONE),
    /** From 1 to 0. */
    FALL(Value.ONE, Value.ZERO);

    private final Value before;
    private final Value after;

    ClockStep(Value before, Value after) {
        this.before = before;
        this.after = after;
    }

    /** Whether going from {@code previous} to {@code current} is this step; never with Z or a conflict in either. */
    public boolean isFrom(Value previous, Value current) {
        return after.equals(current) && before.equals(previous);
    }
}
