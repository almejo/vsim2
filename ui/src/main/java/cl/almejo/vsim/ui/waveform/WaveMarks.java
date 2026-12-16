package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.core.waveform.WaveformSnapshot;

import java.util.Optional;
import java.util.OptionalLong;

/**
 * What the painters need besides the snapshot to draw «now», its handle and the edges of the saved history: where now
 * is (at the mouse while it is dragged), whether the handle can be used (the history is on), whether the pointer is on
 * it, the part of the plot the history does not reach, the newest instant simulated and whether now is being dragged.
 */
record WaveMarks(long now, boolean usable, boolean lit, Optional<WithoutHistory> withoutHistory,
                 OptionalLong newest, boolean dragging) {

    /** The marks of a plain snapshot: a usable handle at its time, no edges. */
    static WaveMarks plain(WaveformSnapshot snapshot) {
        return new WaveMarks(snapshot.time(), true, false, Optional.empty(), OptionalLong.empty(), false);
    }
}
