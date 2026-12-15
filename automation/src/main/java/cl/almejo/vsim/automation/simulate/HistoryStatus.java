package cl.almejo.vsim.automation.simulate;

import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.Position;

import java.util.Objects;
import java.util.Optional;

/**
 * What the history of «volver atrás» keeps, as the AI reads it: whether it is on, how many steps it holds and the
 * simulation times (decimal strings) of its oldest saved position, of where the simulation is now ({@code cursorTime})
 * and of the newest position reached ({@code headTime}). The memory limit is the user's: it is not here to change.
 */
public record HistoryStatus(boolean enabled, int steps, Optional<String> oldestTime, Optional<String> cursorTime,
                            Optional<String> headTime) {

    public HistoryStatus {
        Objects.requireNonNull(oldestTime, "oldestTime");
        Objects.requireNonNull(cursorTime, "cursorTime");
        Objects.requireNonNull(headTime, "headTime");
    }

    public static HistoryStatus of(HistorySummary summary) {
        return new HistoryStatus(summary.enabled(), summary.steps(), time(summary.oldest()),
                time(summary.cursor()), time(summary.head()));
    }

    private static Optional<String> time(Optional<Position> position) {
        return position.map(found -> Long.toString(found.time()));
    }
}
