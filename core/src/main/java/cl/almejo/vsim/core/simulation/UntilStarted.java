package cl.almejo.vsim.core.simulation;

import java.util.function.UnaryOperator;

/**
 * What a request waiting in the {@link RequestQueue} will do, which newer requests may still change until it starts
 * (a rewind's count, the time to go to): any thread changes it, the simulation thread starts it.
 */
final class UntilStarted<T> {

    private T value;
    private boolean started;

    UntilStarted(T value) {
        this.value = value;
    }

    /** Changes the value; false, and nothing changed, once it started. */
    synchronized boolean change(UnaryOperator<T> change) {
        if (!started) {
            value = change.apply(value);
        }
        return !started;
    }

    /** The value to go with: nothing changes it any more. */
    synchronized T start() {
        started = true;
        return value;
    }
}
