package cl.almejo.vsim.automation.simulate;

import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.Position;

import java.util.Objects;
import java.util.Optional;

/**
 * What the history of «volver atrás» keeps, as the AI reads it: whether it is on, how many steps it holds and the
 * simulation times (decimal strings) of its oldest saved position, of where the simulation is now ({@code cursorTime})
 * and of the newest position reached ({@code headTime}), and the limits in force for that circuit
 * ({@code limitMegabytes}, {@code eventsPerPhoto}): its own settings when it has them (Propiedades ▸ «Historia para
 * volver atrás»), else the user's from Preferencias. They are only read here: the AI does not change them.
 */
public record HistoryStatus(boolean enabled, int steps, Optional<String> oldestTime, Optional<String> cursorTime,
                            Optional<String> headTime, int limitMegabytes, int eventsPerPhoto) {

    public HistoryStatus {
        Objects.requireNonNull(oldestTime, "oldestTime");
        Objects.requireNonNull(cursorTime, "cursorTime");
        Objects.requireNonNull(headTime, "headTime");
    }

    /** {@code limits}: the ones in force for the circuit (its own settings, else the preferences'). */
    public static HistoryStatus of(HistorySummary summary, HistoryLimits limits) {
        return new HistoryStatus(summary.enabled(), summary.steps(), time(summary.oldest()),
                time(summary.cursor()), time(summary.head()),
                (int) (limits.bytes() / HistoryLimits.BYTES_PER_MEGABYTE), limits.eventsPerPhoto());
    }

    private static Optional<String> time(Optional<Position> position) {
        return position.map(found -> Long.toString(found.time()));
    }
}
