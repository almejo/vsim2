package cl.almejo.vsim.ui.waveform;

import java.util.Optional;

/**
 * What the painters need besides the snapshot to draw «now», its handle and the edges of the saved history: where now
 * is (at the mouse while it is dragged), whether the handle can be used (the history is on), whether the pointer is on
 * it, the part of the plot the history does not reach and whether now is being dragged.
 */
record WaveMarks(long now, boolean usable, boolean lit, Optional<WithoutHistory> withoutHistory, boolean dragging) {
}
