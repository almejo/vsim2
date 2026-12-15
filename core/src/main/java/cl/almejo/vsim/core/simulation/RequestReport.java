package cl.almejo.vsim.core.simulation;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * The receipt of one request with an event budget (IA.1, A§7): built on the simulation thread right after the request
 * ran, so its parts belong together — the {@code snapshot} (time, running, failure, token of the circuit it ran on),
 * the {@code nextEventTime} then, the time it started from, how many events it ran, for
 * {@link SimulationThread#setInputsWithin}, what happened to each input in the order asked, and for
 * {@link SimulationThread#advanceToNextClockEdgeWithin}, the clock edge the step stopped at ({@code clockEdge}, empty
 * otherwise), and the last pause a part asked for since the start ({@code lastPause}: a Punto de parada, a Terminal's
 * «Detener al recibir»), so the AI learns why a simulation it runs stopped.
 */
public record RequestReport(Status status, SimulationSnapshot snapshot, OptionalLong nextEventTime, long fromTime,
                            long eventsProcessed, List<InputOutcome> inputs, Optional<ClockEdge> clockEdge,
                            Optional<PauseNotice> lastPause) {

    public enum Status {
        /** The request ran to its end. */
        COMPLETED,
        /** The next event would have gone over the budget: stopped at the time reached and paused. */
        BUDGET_EXCEEDED,
        /** A step while the simulation runs or a user's «Avanzar N t» goes on: nothing ran (pause first). */
        REFUSED_WHILE_RUNNING,
        /** The time asked for is past the largest simulation time: nothing ran. */
        REFUSED_TIME_OVERFLOW,
        /** The engine failed: paused, the failure in the snapshot, as for the user's own steps. */
        FAILED
    }

    public RequestReport {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(nextEventTime, "nextEventTime");
        inputs = List.copyOf(inputs);
        Objects.requireNonNull(clockEdge, "clockEdge");
        Objects.requireNonNull(lastPause, "lastPause");
    }

    /** A report of a request that stopped at no clock edge, with no pause asked for by a part. */
    public RequestReport(Status status, SimulationSnapshot snapshot, OptionalLong nextEventTime, long fromTime,
                         long eventsProcessed, List<InputOutcome> inputs) {
        this(status, snapshot, nextEventTime, fromTime, eventsProcessed, inputs, Optional.empty(), Optional.empty());
    }

    /** This report with {@code events} as the events it processed (a rewind runs none forward). */
    RequestReport withEventsProcessed(long events) {
        return new RequestReport(status, snapshot, nextEventTime, fromTime, events, inputs, clockEdge, lastPause);
    }

    /** This report naming {@code edge} as the clock edge the step stopped at. */
    RequestReport withClockEdge(Optional<ClockEdge> edge) {
        return new RequestReport(status, snapshot, nextEventTime, fromTime, eventsProcessed, inputs, edge, lastPause);
    }
}
