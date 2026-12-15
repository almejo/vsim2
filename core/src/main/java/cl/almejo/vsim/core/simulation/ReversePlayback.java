package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.simulation.history.StepMark;
import cl.almejo.vsim.core.value.Value;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * «Play hacia atrás»: the instants of the saved history shown from the newest back, like a film, without touching the
 * engine while they are shown. The segment that ends where the engine was is re-simulated once into
 * {@link PlaybackSegment} frames, and so is, ahead of time, the one before the segment being shown (a double buffer),
 * so a big circuit plays as smoothly as a small one. Moving back applies each frame's differences to the values shown;
 * a whole {@link SimulationSnapshot} is built only when one is published. When the playback stops, the engine is put
 * at {@link #shownMark()} with a normal rewind ({@link EngineHistory#goTo}). Simulation thread only.
 */
final class ReversePlayback {

    private final EngineHistory history;
    private final Function<EngineHistory.Segment, PlaybackSegment> builder;
    private final SimulationSnapshot start;
    private final StepMark startMark;
    private PlaybackSegment segment;
    /** The frame shown in {@link #segment}; its size while the instant shown is still the one the playback began at. */
    private int index;
    /** The segment before {@link #segment}, built ahead; null until built, and while there is none. */
    private PlaybackSegment earlier;
    private final Map<String, Value> nets = new HashMap<>();
    private final Map<String, VisibleState> states = new HashMap<>();
    private List<Problem> problems;
    private Map<String, TerminalWindowFrame> terminals = Map.of();
    /** The simulated time the playback has reached at its speed: the instant shown is the newest at or before it. */
    private double playbackTime;
    /** Grows with every instant moved, so the thread knows when there is something new to publish. */
    private long moves;

    private ReversePlayback(EngineHistory history, Function<EngineHistory.Segment, PlaybackSegment> builder,
                            SimulationSnapshot start, StepMark startMark, PlaybackSegment segment) {
        this.history = history;
        this.builder = builder;
        this.start = start;
        this.startMark = startMark;
        this.segment = segment;
        this.index = segment.size();
        this.problems = start.problems();
        this.playbackTime = start.time();
    }

    /**
     * Begins at the instant the engine is at ({@code shown} is what the window shows there), building the segment that
     * ends there; empty when the history keeps nothing earlier.
     *
     * @param builder re-simulates a segment into its frames (it moves the engine)
     */
    static Optional<ReversePlayback> start(EngineHistory history, SimulationSnapshot shown,
                                           Function<EngineHistory.Segment, PlaybackSegment> builder) {
        StepMark here = history.cursorMark();
        return history.segmentEndingHere()
                .map(builder)
                .map(first -> new ReversePlayback(history, builder, shown, here, first));
    }

    /** Where the instant shown is in the history: where the engine goes when the playback stops. */
    StepMark shownMark() {
        return atStart() ? startMark : segment.frame(index).mark();
    }

    long shownTime() {
        return atStart() ? start.time() : segment.frame(index).time();
    }

    long moves() {
        return moves;
    }

    private boolean atStart() {
        return index == segment.size();
    }

    /**
     * Moves back {@code units} of simulated time at the playback's pace: the instant shown becomes the newest at or
     * before the time reached.
     *
     * @return false when the oldest saved instant is shown and the time reached is before it
     */
    boolean moveBackBy(double units) {
        playbackTime -= units;
        while (shownTime() > playbackTime) {
            if (!stepBack()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Shows the instant just before the one shown (at «Máxima», one per tick).
     *
     * @return false when the oldest saved instant is shown already
     */
    boolean stepBack() {
        if (index > 0) {
            if (atStart()) {
                showWhole(segment);
            } else {
                showBefore(segment.frame(index));
            }
            index--;
            moves++;
            playbackTime = Math.min(playbackTime, shownTime());
            return true;
        }
        Optional<PlaybackSegment> before = takeEarlier();
        while (before.isPresent() && before.get().isEmpty()) {
            segment = before.get();
            before = takeEarlier();
        }
        if (before.isEmpty()) {
            return false;
        }
        segment = before.get();
        showWhole(segment);
        index = segment.size() - 1;
        moves++;
        playbackTime = Math.min(playbackTime, shownTime());
        return true;
    }

    /** Whether the segment before the one shown still has to be built (the oldest has none). */
    boolean needsTheEarlierSegment() {
        return earlier == null && !segment.bounds().oldest();
    }

    /** Builds the segment before the one shown, ahead of time, so moving into it costs nothing then. */
    void buildTheEarlierSegment() {
        if (needsTheEarlierSegment()) {
            earlier = history.segmentBefore(segment.bounds()).map(builder).orElse(null);
        }
    }

    /** The bytes of the frames held now (the segment shown and the one built ahead). */
    long estimatedBytes() {
        return segment.estimatedBytes() + (earlier == null ? 0 : earlier.estimatedBytes());
    }

    private Optional<PlaybackSegment> takeEarlier() {
        buildTheEarlierSegment();
        Optional<PlaybackSegment> taken = Optional.ofNullable(earlier);
        earlier = null;
        return taken;
    }

    private void showWhole(PlaybackSegment shown) {
        SimulationSnapshot whole = shown.newest();
        nets.clear();
        nets.putAll(whole.netValues());
        states.clear();
        states.putAll(whole.componentStates());
        problems = whole.problems();
        terminals = shown.frame(shown.size() - 1).terminals();
    }

    /** From frame {@code later} to the one before it in the same segment. */
    private void showBefore(PlaybackSegment.Frame later) {
        nets.putAll(later.netsBefore());
        for (Map.Entry<String, VisibleState> before : later.statesBefore().entrySet()) {
            if (before.getValue() instanceof VisibleState.None) {
                states.remove(before.getKey());
            } else {
                states.put(before.getKey(), before.getValue());
            }
        }
        PlaybackSegment.Frame shown = segment.frame(index - 1);
        problems = shown.problems();
        terminals = shown.terminals();
    }

    /** What the window shows now: the instant shown, moving by itself. */
    SimulationSnapshot snapshot() {
        if (atStart()) {
            return start.withRunning(true);
        }
        return new SimulationSnapshot(start.revision(), start.token(), shownTime(), true, nets, states, problems,
                Optional.empty());
    }

    /** The Terminal frames of the instant shown (empty at the start: the windows keep what they show). */
    Map<String, TerminalWindowFrame> terminals() {
        return terminals;
    }
}
