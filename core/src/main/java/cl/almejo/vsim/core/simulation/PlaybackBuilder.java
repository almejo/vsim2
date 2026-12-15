package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.simulation.history.StepMark;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;

/**
 * Builds the {@link PlaybackPiece}s of «Play hacia atrás», the newest first, a little at a time: {@link #build} works
 * only while there is time left and goes on from there the next time, so the simulation thread is never busy with it
 * for long. The span between two photos can be a million events, and the engine only runs forward, so it is first
 * re-simulated without frames, keeping an engine state ({@link EngineHistory.Checkpoint}) every so often; then each
 * stretch between two states, from the last one back, is re-simulated once more into a piece. A span is so simulated
 * about twice, and only the states and the pieces around the instant shown are held. A stretch whose frames weigh too
 * much (a Terminal with a long history) is split where it passed the limit. Simulation thread only.
 */
final class PlaybackBuilder {

    /**
     * How much is built and held.
     *
     * @param eventsPerPiece  a piece re-simulates about this many events: the wait for a piece, and what stopping costs
     * @param pieceBytes      frames gathered over this split their piece
     * @param checkpointBytes the engine states kept between two photos are spread so they weigh about this at most
     */
    record Limits(long eventsPerPiece, long pieceBytes, long checkpointBytes) {
        /** {@code PlaybackMeasurementTest} measures what they cost (waits, longest tick, bytes held). */
        static final Limits DEFAULT = new Limits(10_000, 4L << 20, 8L << 20);
    }

    private final EngineHistory history;
    private final EngineHistory.Place start;
    private final ShownValues shown;
    private final UnaryOperator<OpenWindows> windows;
    private final Limits limits;
    /** Where what is still to build ends (excluded). */
    private StepMark end;
    /** The photo held whole in {@link #photo}: each older one is rebuilt from the one after it. */
    private int photoIndex;
    private EngineHistory.Checkpoint photo;
    /** The photo whose span comes next once no checkpoint is left; -1 after the oldest. */
    private int nextPhoto;
    /** The states before {@link #end} still to build from, the newest first. */
    private final Deque<EngineHistory.Checkpoint> checkpoints = new ArrayDeque<>();
    /** The re-simulation in progress; null between two. */
    private EngineHistory.Walk walk;
    /** Where the frames being gathered start; null while re-simulating without them. */
    private EngineHistory.Checkpoint from;
    private PlaybackPiece.Gatherer gatherer;
    private long nextCheckpointEvents;
    /** The last stretch has no instant where to keep a state: it is gathered whole, however long. */
    private boolean indivisible;

    /**
     * @param start     where the engine is: the pieces end there, and a failure puts it back there
     * @param windows   what the other windows show of the engine now, given the instant before
     */
    PlaybackBuilder(EngineHistory history, EngineHistory.Place start, ShownValues shown,
                    UnaryOperator<OpenWindows> windows, Limits limits) {
        this.history = history;
        this.start = start;
        this.shown = shown;
        this.windows = windows;
        this.limits = limits;
        this.end = start.cursor();
        this.photoIndex = history.photoCount() - 1;
        this.photo = history.newestPhoto();
        this.nextPhoto = history.newestPhotoBefore(end);
    }

    /** Whether every saved instant before the start has been built. */
    boolean finished() {
        return walk == null && checkpoints.isEmpty() && nextPhoto < 0;
    }

    /** Goes on building while {@code timeLeft}; gives the next piece back when it completes one. */
    Optional<PlaybackPiece> build(BooleanSupplier timeLeft) {
        while (!finished()) {
            if (walk == null && !startWalk(timeLeft) || !history.resume(walk, start, timeLeft)) {
                return Optional.empty();
            }
            walk = null;
            Optional<PlaybackPiece> piece = takePiece();
            if (piece.isPresent() || !timeLeft.getAsBoolean()) {
                return piece;
            }
        }
        return Optional.empty();
    }

    /** Starts re-simulating from the newest state before {@link #end}; false when the time ran out on the way. */
    private boolean startWalk(BooleanSupplier timeLeft) {
        if (checkpoints.isEmpty()) {
            while (photoIndex > nextPhoto) {
                photoIndex--;
                photo = history.olderPhoto(photoIndex, photo);
                if (!timeLeft.getAsBoolean()) {
                    return false;
                }
            }
            checkpoints.push(photo);
            nextPhoto--;
        }
        EngineHistory.Checkpoint first = checkpoints.pop();
        walk = history.walkFrom(first, end, start, this::stepEnd);
        goOnFrom(first);
        if (gatherer != null && history.isOldest(first.mark())) {
            addFrame(first.mark()); // no older span shows the oldest saved position
        }
        return true;
    }

    /** From {@code checkpoint} on: frames when little is left before {@link #end}, else more states on the way. */
    private void goOnFrom(EngineHistory.Checkpoint checkpoint) {
        long span = end.eventsRun() - checkpoint.mark().eventsRun();
        if (indivisible || span <= limits.eventsPerPiece()) {
            gatherFrom(checkpoint);
            return;
        }
        checkpoints.push(checkpoint);
        nextCheckpointEvents = checkpoint.mark().eventsRun() + spacing(span, checkpoint.estimatedBytes());
    }

    private void gatherFrom(EngineHistory.Checkpoint checkpoint) {
        from = checkpoint;
        gatherer = new PlaybackPiece.Gatherer(shown);
        indivisible = false;
    }

    /** The events to the next state, spreading evenly over {@code span} the ones that still fit (one at least). */
    private long spacing(long span, long stateBytes) {
        long fitting = Math.max(1, (limits.checkpointBytes() - checkpointBytes()) / stateBytes);
        return Math.max(limits.eventsPerPiece(), span / (fitting + 1));
    }

    /** The re-simulation stands at the end of a time, at {@code mark}. */
    private void stepEnd(StepMark mark) {
        if (gatherer != null) {
            addFrame(mark);
            if (gatherer.bytes() > limits.pieceBytes() && somethingAfter(mark)) {
                checkpoints.push(from);
                gatherFrom(history.checkpoint(mark));
            }
        } else if (mark.eventsRun() >= nextCheckpointEvents && somethingAfter(mark)) {
            goOnFrom(history.checkpoint(mark));
        }
    }

    private void addFrame(StepMark mark) {
        gatherer.add(mark, windows.apply(gatherer.previousWindows()));
    }

    /** Whether {@code mark} is not the last instant to build: splitting there would leave the same stretch again. */
    private boolean somethingAfter(StepMark mark) {
        return EngineHistory.justAfter(mark).compareTo(end) < 0;
    }

    /** The piece the finished re-simulation gathered, if it has any instant; without frames, the next one gathers. */
    private Optional<PlaybackPiece> takePiece() {
        if (gatherer == null) {
            indivisible = true;
            return Optional.empty();
        }
        Optional<PlaybackPiece> piece = gatherer.isEmpty() ? Optional.empty() : Optional.of(gatherer.build(from));
        end = EngineHistory.justAfter(from.mark());
        gatherer = null;
        from = null;
        return piece;
    }

    private long checkpointBytes() {
        return checkpoints.stream().mapToLong(EngineHistory.Checkpoint::estimatedBytes).sum();
    }

    /** Rough bytes held while building: the photo, the states and the frames being gathered, each state whole. */
    long estimatedBytes() {
        return photo.estimatedBytes() + checkpointBytes() + (gatherer == null ? 0 : gatherer.bytes());
    }
}
