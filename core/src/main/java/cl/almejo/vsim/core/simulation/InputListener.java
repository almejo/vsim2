package cl.almejo.vsim.core.simulation;

/**
 * Told of every {@link SimulationInput} once {@link SimulationEngine#apply} applied it (never of a refused one), with
 * how many events the engine had run before it ({@code eventsRunBefore}), so a log of inputs can put each one at its
 * place in the event sequence. Called on the simulation thread.
 */
@FunctionalInterface
public interface InputListener {

    void inputApplied(long eventsRunBefore, SimulationInput input);
}
