package cl.almejo.vsim.core.simulation;

/**
 * Told of every {@link SimulationInput} just before {@link SimulationEngine#apply} applies it, with how many events
 * the engine had run so far ({@code eventsRun}), so a log of inputs can put each one at its place in the event
 * sequence. Called on the simulation thread.
 */
@FunctionalInterface
public interface InputListener {

    void beforeInput(long eventsRun, SimulationInput input);
}
