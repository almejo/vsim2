package cl.almejo.vsim.core.simulation.history;

import java.util.Optional;

/**
 * What the UI shows of the history: whether it is on, how many steps and bytes it keeps against its limit, and the
 * oldest saved position, where the engine is now ({@code cursor}) and the newest position reached ({@code head}).
 */
public record HistorySummary(boolean enabled, int steps, long bytes, long limitBytes, Optional<Position> oldest,
                             Optional<Position> cursor, Optional<Position> head) {

    /** History off: nothing kept. */
    public static HistorySummary off(long limitBytes) {
        return new HistorySummary(false, 0, 0, limitBytes, Optional.empty(), Optional.empty(), Optional.empty());
    }

    /** The same history with the simulation at {@code position} in it. */
    public HistorySummary withCursor(Position position) {
        return new HistorySummary(enabled, steps, bytes, limitBytes, oldest, Optional.of(position), head);
    }

    /** Whether a «retroceder» has somewhere earlier to go. */
    public boolean canRewind() {
        return enabled && oldest.isPresent() && cursor.isPresent() && cursor.get().compareTo(oldest.get()) > 0;
    }

    /** Whether the engine is behind the newest position reached (going forward re-simulates the saved future). */
    public boolean hasFuture() {
        return cursor.isPresent() && head.isPresent() && cursor.get().compareTo(head.get()) < 0;
    }
}
