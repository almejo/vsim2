package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.simulation.history.StepMark;

import java.util.Map;
import java.util.Objects;

/**
 * One instant «Reproducir hacia atrás» showed ({@link SimulationThread#latestPlaybackInstant()}): where it is in the
 * history, what was published of it and the raw parameters, by id, of every part with a live value then (a Switch's
 * «Valor»), so the document can follow the film and a request of the user can stop it exactly where the document is
 * ({@link SimulationThread#stopPlaybackAt}).
 *
 * @param playback the playback it is of ({@link SimulationThread#playBackward()})
 * @param playing  false when the playback ended here by itself
 */
public record PlaybackInstant(long playback, StepMark mark, SimulationSnapshot snapshot,
                              Map<String, Map<String, Object>> liveValues, boolean playing) {

    public PlaybackInstant {
        Objects.requireNonNull(mark, "mark");
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(liveValues, "liveValues"); // never changed once made, and shared between instants
    }

    /** Whether the parts' live values are the ones {@code other} has. */
    public boolean hasTheLiveValuesOf(PlaybackInstant other) {
        return liveValues.equals(other.liveValues);
    }
}
