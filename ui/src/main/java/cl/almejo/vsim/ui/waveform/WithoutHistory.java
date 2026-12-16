package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.core.waveform.Trace;
import cl.almejo.vsim.core.waveform.WaveformSnapshot;

import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * The part of the plot, from {@code left} to {@code right}, whose waves are older than the saved history: the
 * simulation cannot be taken there. {@code edgeVisible} says whether the oldest saved instant itself is in sight.
 */
record WithoutHistory(double left, double right, boolean edgeVisible) {

    boolean contains(double x) {
        return x >= left && x < right;
    }

    /**
     * Where the waves of {@code channelIds} from before {@code oldest}, the oldest instant the history keeps, are in
     * the plot; empty with no history, where there are no waves before it, or with them out of sight.
     */
    static Optional<WithoutHistory> of(WaveformSnapshot snapshot, List<String> channelIds, OptionalLong oldest,
                                       TimeAxis axis, int width) {
        OptionalLong firstWave = channelIds.stream().map(snapshot::trace).flatMap(Optional::stream)
                .map(Trace::firstTime).flatMapToLong(OptionalLong::stream).min();
        if (oldest.isEmpty() || firstWave.isEmpty() || firstWave.getAsLong() >= oldest.getAsLong()) {
            return Optional.empty();
        }
        double edge = Math.floor(axis.xOf(oldest.getAsLong()));
        double left = Math.max(0, Math.floor(axis.xOf(firstWave.getAsLong())));
        double right = Math.min(edge, width);
        return right <= left ? Optional.empty() : Optional.of(new WithoutHistory(left, right, edge < width));
    }
}
