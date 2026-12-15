package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.simulation.history.StepMark;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The instants of one segment of the history (the span between two photos) as «Play hacia atrás» shows them: one
 * {@link Frame} at the end of every time with events, oldest first. A frame is not an engine state, only what the
 * window shows (net values, visible states, problems, Terminal frames), and only as the difference from the frame
 * before it: the newest one is kept whole and each frame keeps the values the previous one had where they differ,
 * so the frames are walked from the newest back. Immutable once built; built and read on the simulation thread.
 */
final class PlaybackSegment {

    /** Rough bytes of a kept map entry (key reference, value reference, the entry and the table's share). */
    private static final long ENTRY_BYTES = 48;
    /** Rough bytes of a frame without its maps (the record, its mark and the three maps' shells). */
    private static final long FRAME_BYTES = 160;

    /**
     * One instant: where it is in the history, the nets and visible states the instant before it had where they
     * differ from this one's (a part shown as nothing then is {@link VisibleState#NONE}), its problems and the frames
     * of the Terminal windows asked for (shared with the instant before when the screen did not change).
     */
    record Frame(StepMark mark, Map<String, Value> netsBefore, Map<String, VisibleState> statesBefore,
                 List<Problem> problems, Map<String, TerminalWindowFrame> terminals) {

        Frame {
            netsBefore = Map.copyOf(netsBefore);
            statesBefore = Map.copyOf(statesBefore);
            problems = List.copyOf(problems);
            terminals = Map.copyOf(terminals);
        }

        long time() {
            return mark.position().time();
        }
    }

    private final EngineHistory.Segment bounds;
    private final List<Frame> frames;
    private final SimulationSnapshot newest;
    private final long estimatedBytes;

    private PlaybackSegment(EngineHistory.Segment bounds, List<Frame> frames, SimulationSnapshot newest,
                            long estimatedBytes) {
        this.bounds = bounds;
        this.frames = List.copyOf(frames);
        this.newest = newest;
        this.estimatedBytes = estimatedBytes;
    }

    EngineHistory.Segment bounds() {
        return bounds;
    }

    int size() {
        return frames.size();
    }

    boolean isEmpty() {
        return frames.isEmpty();
    }

    Frame frame(int index) {
        return frames.get(index);
    }

    /** The newest instant whole, as the engine showed it there. */
    SimulationSnapshot newest() {
        return newest;
    }

    /** Rough bytes the frames hold (the measurement of «Play hacia atrás» reports them). */
    long estimatedBytes() {
        return estimatedBytes;
    }

    /** Collects the instants of a segment as a re-simulation passes them, oldest first. */
    static final class Builder {
        private final EngineHistory.Segment bounds;
        private final List<Frame> frames = new ArrayList<>();
        private SimulationSnapshot previous;
        private Map<String, TerminalWindowFrame> previousTerminals = Map.of();
        private long entries;

        Builder(EngineHistory.Segment bounds) {
            this.bounds = Objects.requireNonNull(bounds, "bounds");
        }

        /** The Terminal frames of the instant added last, to share when a screen did not change. */
        Map<String, TerminalWindowFrame> previousTerminals() {
            return previousTerminals;
        }

        /** The engine shows {@code snapshot} at {@code mark}, with {@code terminals} for the windows asked for. */
        void add(StepMark mark, SimulationSnapshot snapshot, Map<String, TerminalWindowFrame> terminals) {
            Map<String, Value> netsBefore = previous == null ? Map.of() : netsBefore(snapshot);
            Map<String, VisibleState> statesBefore = previous == null ? Map.of() : statesBefore(snapshot);
            List<Problem> problems = previous != null && previous.problems().equals(snapshot.problems())
                    ? previous.problems() : snapshot.problems();
            frames.add(new Frame(mark, netsBefore, statesBefore, problems, terminals));
            entries += netsBefore.size() + statesBefore.size();
            previous = snapshot;
            previousTerminals = terminals;
        }

        private Map<String, Value> netsBefore(SimulationSnapshot snapshot) {
            Map<String, Value> before = new HashMap<>();
            snapshot.netValues().forEach((id, value) -> {
                if (!value.equals(previous.netValues().get(id))) {
                    before.put(id, previous.netValue(id));
                }
            });
            return before;
        }

        private Map<String, VisibleState> statesBefore(SimulationSnapshot snapshot) {
            Set<String> ids = new HashSet<>(snapshot.componentStates().keySet());
            ids.addAll(previous.componentStates().keySet());
            Map<String, VisibleState> before = new HashMap<>();
            for (String id : ids) {
                VisibleState earlier = previous.componentState(id);
                if (!earlier.equals(snapshot.componentState(id))) {
                    before.put(id, earlier);
                }
            }
            return before;
        }

        PlaybackSegment build() {
            if (previous == null) {
                return new PlaybackSegment(bounds, frames, SimulationSnapshot.EMPTY, 0);
            }
            long whole = previous.netValues().size() + previous.componentStates().size();
            return new PlaybackSegment(bounds, frames, previous,
                    frames.size() * FRAME_BYTES + (entries + whole) * ENTRY_BYTES);
        }
    }
}
