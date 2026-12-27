package cl.almejo.vsim.core.component.standard;

import cl.almejo.vsim.core.component.Behavior;

/**
 * The start of a behaviour that takes the place of a running one after a property changed: it takes the state of the
 * one before in {@link Behavior#adoptStateFrom} and must then go on from it, not start again, in
 * {@link Behavior#initialize}. Each behaviour says by itself when it is still the same part.
 *
 * <p>Belongs to the simulation thread.
 */
final class StateHandover {

    private boolean taken;

    /** {@code successor} goes on from the state of {@code previous}, a behaviour of the same class. */
    void take(Behavior previous, Behavior successor) {
        successor.restoreState(previous.saveState());
        taken = true;
    }

    /** Whether a state was taken since the last time this was asked: then the behaviour goes on from it. */
    boolean finish() {
        boolean goesOn = taken;
        taken = false;
        return goesOn;
    }
}
