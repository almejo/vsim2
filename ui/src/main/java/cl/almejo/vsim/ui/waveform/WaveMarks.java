package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.core.waveform.WaveformSnapshot;

import java.util.OptionalLong;

/**
 * What the painters need besides the snapshot to draw «now», its handle and the edges of the saved history: where now
 * is (at the mouse while it is dragged), whether the handle can be used (the history is on), whether the pointer is on
 * it, the oldest instant the history keeps, the newest one simulated and whether it is being dragged.
 */
record WaveMarks(long now, boolean usable, boolean lit, OptionalLong historyFrom, OptionalLong newest,
                 boolean dragging) {

    /** The marks of a plain snapshot: a usable handle at its time, no edges. */
    static WaveMarks plain(WaveformSnapshot snapshot) {
        return new WaveMarks(snapshot.time(), true, false, OptionalLong.empty(), OptionalLong.empty(), false);
    }
}
