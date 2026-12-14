package cl.almejo.vsim.core.simulation.history;

import cl.almejo.vsim.core.simulation.SimulationInput;

import java.util.Objects;

/**
 * A user's input as the history logged it: applied after {@code eventsRun} events, at {@code time} (the time had
 * moved past the last event when a step ended between events), so going forward again replays it at the same place.
 */
public record LoggedInput(long eventsRun, long time, SimulationInput input) {

    /** Rough bytes one logged input holds (the record, its input and the list slot). */
    public static final long ESTIMATED_BYTES = 96;

    public LoggedInput {
        Objects.requireNonNull(input, "input");
    }
}
