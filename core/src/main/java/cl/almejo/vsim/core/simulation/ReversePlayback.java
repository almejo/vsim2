package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.simulation.history.StepMark;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * «Play hacia atrás»: the instants of the saved history shown from the newest back, like a film. They are shown from
 * {@link PlaybackPiece}s that {@link PlaybackBuilder} re-simulates a little at a time ({@link #buildAhead}), some ahead
 * of the instant shown; when the playback catches up with it, it waits at that instant and then goes on from there.
 * Moving back applies each frame's differences to the values shown; a whole {@link SimulationSnapshot} is built only
 * when one is published. The playback ends with {@link #stop()}, which puts the engine exactly at the instant shown,
 * as a rewind there would. Simulation thread only.
 */
final class ReversePlayback {

    /** The pieces built ahead of the one shown, at most. */
    private static final int PIECES_AHEAD = 4;
    /** No other piece is started while the ones ahead weigh this. */
    private static final long BYTES_AHEAD = 8L << 20;

    /** What a move back did. */
    enum Move {
        /** The instant shown is the one asked for. */
        DONE,
        /** The instants before are not built yet: it waits at the one shown. */
        WAITING,
        /** The oldest saved instant is shown and the one asked for is before it. */
        AT_THE_OLDEST
    }

    private final EngineHistory history;
    private final EngineHistory.Place startPlace;
    private final SimulationSnapshot start;
    private final PlaybackBuilder builder;
    private final ShownValues shown;
    private final Map<String, Map<String, Object>> startLiveValues;
    /** The piece shown; null while the instant shown is still the one the playback began at. */
    private PlaybackPiece piece;
    private int index;
    private final Deque<PlaybackPiece> ahead = new ArrayDeque<>();
    private final Map<String, Value> nets = new HashMap<>();
    private final Map<String, VisibleState> states = new HashMap<>();
    /** The simulated time the playback has reached at its speed: the instant shown is the newest at or before it. */
    private double playbackTime;
    /** Grows with every instant moved, so the thread knows when there is something new to publish. */
    private long moves;
    /** The sound of the instants moved back through, each stretch from its last frame to its first, not taken yet. */
    private final Map<String, List<int[]>> heard = new HashMap<>();

    /**
     * Begins at the instant the engine is at, showing {@code shownAtStart}; from here on the engine belongs to the
     * playback until {@link #stop()} or {@link #abandon()}.
     *
     * @param windows what the other windows show of the engine now, given the instant before
     */
    ReversePlayback(SimulationEngine engine, EngineHistory history, SimulationSnapshot shownAtStart,
                    UnaryOperator<OpenWindows> windows, PlaybackBuilder.Limits limits) {
        this.history = history;
        this.start = shownAtStart;
        this.startPlace = history.here();
        this.shown = new ShownValues(engine);
        this.startLiveValues = shown.liveValues(startPlace.cursor().inputSequence());
        this.builder = new PlaybackBuilder(history, startPlace, shown, windows, limits);
        this.playbackTime = shownAtStart.time();
    }

    /** Where the instant shown is in the history. */
    StepMark shownMark() {
        return piece == null ? startPlace.cursor() : piece.frame(index).mark();
    }

    /** Where the playback began. */
    EngineHistory.Place startPlace() {
        return startPlace;
    }

    /** The raw parameters of the parts with a live value where the playback began. */
    Map<String, Map<String, Object>> startLiveValues() {
        return startLiveValues;
    }

    /** The raw parameters of the parts with a live value at the instant shown. */
    Map<String, Map<String, Object>> liveValues() {
        return piece == null ? startLiveValues : piece.frame(index).liveValues();
    }

    long shownTime() {
        return piece == null ? start.time() : piece.frame(index).time();
    }

    /**
     * The simulated time reached going back at its speed, at or after {@link #shownTime()}: between two instants
     * nothing changes, so the simulation looked at this time as it does at the instant shown.
     */
    long reachedTime() {
        return Math.max(shownTime(), (long) Math.floor(playbackTime));
    }

    long moves() {
        return moves;
    }

    /**
     * Moves back {@code units} of simulated time at the playback's pace: the instant shown becomes the newest at or
     * before the time reached. A wait is not made up for: the playback goes on from the instant it waited at.
     */
    Move moveBackBy(double units) {
        playbackTime -= units;
        while (shownTime() > playbackTime) {
            Move move = showTheOneBefore();
            if (move != Move.DONE) {
                playbackTime = shownTime();
                return move;
            }
        }
        return Move.DONE;
    }

    /** Shows the instant just before the one shown (at «Máxima», one per tick); another speed goes on from there. */
    Move stepBack() {
        Move move = showTheOneBefore();
        playbackTime = shownTime();
        return move;
    }

    private Move showTheOneBefore() {
        if (piece != null && index > 0) {
            hear(piece.frame(index).sound());
            showBefore(piece.frame(index));
            index--;
        } else if (!ahead.isEmpty()) {
            if (piece != null) {
                hear(piece.frame(0).sound());
            }
            piece = ahead.removeFirst();
            index = piece.size() - 1;
            showNewestOf(piece);
        } else {
            return builder.finished() ? Move.AT_THE_OLDEST : Move.WAITING;
        }
        moves++;
        return Move.DONE;
    }

    /** Going back through a stretch plays what the parts made in it, last frame first. */
    private void hear(Map<String, int[]> sound) {
        for (Map.Entry<String, int[]> made : sound.entrySet()) {
            int[] frames = made.getValue();
            int[] reversed = new int[frames.length];
            for (int index = 0; index < frames.length; index++) {
                reversed[index] = frames[frames.length - 1 - index];
            }
            heard.computeIfAbsent(made.getKey(), id -> new ArrayList<>()).add(reversed);
        }
    }

    /**
     * The sound of the instants moved back through since the last call, by part: the frames of each stretch in reverse
     * order, ready to play. Empty when there is none (a circuit with no sound chip, or a jump that crosses nothing).
     */
    Map<String, int[]> takeSound() {
        if (heard.isEmpty()) {
            return Map.of();
        }
        Map<String, int[]> taken = new HashMap<>();
        for (Map.Entry<String, List<int[]>> stretches : heard.entrySet()) {
            taken.put(stretches.getKey(), stretches.getValue().stream().flatMapToInt(Arrays::stream).toArray());
        }
        heard.clear();
        return taken;
    }

    /** Whether the next move would have to wait for instants not built yet. */
    boolean starved() {
        return (piece == null || index == 0) && ahead.isEmpty() && !builder.finished();
    }

    /** Builds instants before the ones shown while {@code timeLeft} and there are not enough of them ahead. */
    void buildAhead(BooleanSupplier timeLeft) {
        while (!builder.finished() && ahead.size() < PIECES_AHEAD && aheadBytes() < BYTES_AHEAD
                && timeLeft.getAsBoolean()) {
            builder.build(timeLeft).ifPresent(ahead::addLast);
        }
    }

    private long aheadBytes() {
        return ahead.stream().mapToLong(PlaybackPiece::estimatedBytes).sum();
    }

    /** Rough bytes held now: the piece shown, the ones ahead and what the builder keeps, each engine state whole. */
    long estimatedBytes() {
        return (piece == null ? 0 : piece.estimatedBytes()) + aheadBytes() + builder.estimatedBytes();
    }

    /** Leaves the engine exactly at the instant shown: behind the newest position, as a rewind there. */
    void stop() {
        stopAt(shownMark());
    }

    /**
     * Leaves the engine exactly at {@code mark}, the instant shown or one shown before it (later in the history, so the
     * piece shown starts before it too).
     */
    void stopAt(StepMark mark) {
        if (piece == null || mark.equals(startPlace.cursor())) {
            history.putBack(startPlace);
        } else {
            history.landOn(mark, piece.from(), startPlace);
        }
    }

    /**
     * What {@code reading} answers with the engine exactly at the instant shown; the playback goes on from where it was
     * as if nobody had read it. It costs what stopping there does, so it is not for every frame.
     */
    <T> T readAtInstantShown(Supplier<T> reading) {
        return piece == null ? history.readAtStart(startPlace, reading)
                : history.readAt(shownMark(), piece.from(), startPlace, reading);
    }

    /** Puts the engine back where the playback began (something failed). */
    void abandon() {
        history.putBack(startPlace);
    }

    private void showNewestOf(PlaybackPiece newest) {
        for (int net = 0; net < shown.netCount(); net++) {
            showNet(net, newest.newestValue(net));
        }
        for (int part = 0; part < shown.partCount(); part++) {
            showPart(part, newest.newestState(part));
        }
    }

    /** From frame {@code later} to the one before it in the same piece. */
    private void showBefore(PlaybackPiece.Frame later) {
        ShownValues.Difference before = later.before();
        for (int changed = 0; changed < before.nets().length; changed++) {
            showNet(before.nets()[changed], before.valuesBefore()[changed]);
        }
        for (int changed = 0; changed < before.parts().length; changed++) {
            showPart(before.parts()[changed], before.statesBefore()[changed]);
        }
    }

    private void showNet(int net, Value value) {
        nets.put(shown.netId(net), value);
        for (String alias : shown.netAliases(net)) {
            nets.put(alias, value);
        }
    }

    private void showPart(int part, VisibleState state) {
        if (state instanceof VisibleState.None) {
            states.remove(shown.partId(part));
        } else {
            states.put(shown.partId(part), state);
        }
    }

    /** What the window shows now: the instant shown, moving by itself. */
    SimulationSnapshot snapshot() {
        if (piece == null) {
            return start.withRunning(true);
        }
        List<Problem> problems = piece.frame(index).problems();
        return new SimulationSnapshot(start.revision(), start.token(), shownTime(), true, nets, states, problems,
                Optional.empty());
    }

    /** What the other windows show at the instant shown (none at the start: they keep what they show). */
    OpenWindows windows() {
        return piece == null ? OpenWindows.NONE : piece.frame(index).windows();
    }
}
