package cl.almejo.vsim.core.simulation.history;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The saved past of a simulation for «volver atrás» (spec 2026-12-14-volver-atras-design §2, §4.1, §4.7): restorable
 * photos of the engine, each at a {@link StepMark}, and the user's inputs in order. Only the newest photo is a whole
 * {@link EngineState}; each older one is kept as the {@link EngineDelta} that rebuilds it from the next newer one, so
 * dropping the oldest photo, when the memory limit is passed, is dropping the last delta of the chain. Inputs are
 * numbered from the start of the history (their sequence); those before the oldest photo are never needed and go
 * with it. What to do with all this (restore, replay, find where a step back lands) is the engine's: this class only
 * keeps it. Used on the simulation thread only.
 */
public final class SimulationHistory {

    private long limitBytes;
    private EngineState newest;
    private long newestBytes;
    /** Oldest first; the last one is the newest photo, the only one without a delta. */
    private final List<Photo> photos = new ArrayList<>();
    private long deltaBytes;
    private final List<LoggedInput> inputs = new ArrayList<>();
    /** The sequence of {@code inputs.get(0)}. */
    private long firstInputSequence;
    /** Where a rewound engine went back to ({@link #holdBack}): the limit never drops what going on from it needs. */
    private Optional<StepMark> heldBack = Optional.empty();

    /** A photo: where it was taken and, but for the newest, the delta that rebuilds it from the next newer photo. */
    private record Photo(StepMark mark, EngineDelta delta, long bytes) {
    }

    /** An empty history that keeps at most about {@code limitBytes}; {@link #start} takes its first photo. */
    public SimulationHistory(long limitBytes) {
        this.limitBytes = limitBytes;
    }

    /** Forgets everything and starts again with {@code state}, taken at {@code mark}, as its only photo. */
    public void start(EngineState state, StepMark mark) {
        photos.clear();
        inputs.clear();
        heldBack = Optional.empty();
        deltaBytes = 0;
        firstInputSequence = mark.inputSequence();
        newest = Objects.requireNonNull(state, "state");
        newestBytes = state.estimatedBytes();
        photos.add(new Photo(mark, null, 0));
    }

    /**
     * Adds {@code state}, taken at {@code mark}, as the newest photo; the photo it replaces becomes a delta. Then drops
     * the oldest photos while the history holds more than its limit.
     *
     * @throws IllegalArgumentException when {@code mark} is not after the newest photo
     */
    public void record(EngineState state, StepMark mark) {
        Objects.requireNonNull(state, "state");
        if (mark.compareTo(newestMark()) <= 0) {
            throw new IllegalArgumentException("a photo at " + mark + " is not after the newest one at "
                    + newestMark());
        }
        Photo previous = photos.removeLast();
        EngineDelta delta = EngineDelta.between(newest, state);
        photos.add(new Photo(previous.mark(), delta, delta.estimatedBytes()));
        deltaBytes += delta.estimatedBytes();
        photos.add(new Photo(mark, null, 0));
        newest = state;
        newestBytes = state.estimatedBytes();
        dropOverTheLimit();
    }

    public int photoCount() {
        return photos.size();
    }

    /** Where photo {@code index} was taken (0 is the oldest). */
    public StepMark photoMark(int index) {
        return photos.get(index).mark();
    }

    public StepMark oldestMark() {
        return photos.getFirst().mark();
    }

    public StepMark newestMark() {
        return photos.getLast().mark();
    }

    /** Photo {@code index} (0 is the oldest) as a whole state, rebuilt from the newest through the deltas. */
    public EngineState photoState(int index) {
        EngineState state = newest;
        for (int older = photos.size() - 2; older >= index; older--) {
            state = olderPhotoState(older, state);
        }
        return state;
    }

    /** Photo {@code index} as a whole state, rebuilt from {@code next}, the whole state of the photo after it. */
    public EngineState olderPhotoState(int index, EngineState next) {
        return photos.get(index).delta().olderFrom(next);
    }

    /** The index of the newest photo taken strictly before {@code point}; -1 when there is none. */
    public int newestPhotoBefore(StepMark point) {
        for (int index = photos.size() - 1; index >= 0; index--) {
            if (photos.get(index).mark().compareTo(point) < 0) {
                return index;
            }
        }
        return -1;
    }

    /** Logs {@code input} after the ones logged so far and returns its sequence. */
    public long log(LoggedInput input) {
        inputs.add(Objects.requireNonNull(input, "input"));
        return nextInputSequence() - 1;
    }

    /** The sequence the next logged input gets. */
    public long nextInputSequence() {
        return firstInputSequence + inputs.size();
    }

    /** The input logged with {@code sequence}; empty when it was dropped with an old photo or not logged yet. */
    public Optional<LoggedInput> input(long sequence) {
        if (sequence < firstInputSequence || sequence >= nextInputSequence()) {
            return Optional.empty();
        }
        return Optional.of(inputs.get((int) (sequence - firstInputSequence)));
    }

    /**
     * The future after {@code point} is gone (a new input after going back): the photos taken after it and the
     * inputs from {@code point.inputSequence()} on are dropped; the newest photo kept becomes whole again.
     *
     * @throws IllegalStateException when every photo is after {@code point}
     */
    public void discardAfter(StepMark point) {
        int kept = photos.size() - 1;
        while (kept >= 0 && photos.get(kept).mark().compareTo(point) > 0) {
            kept--;
        }
        if (kept < 0) {
            throw new IllegalStateException("every photo is after " + point);
        }
        if (kept < photos.size() - 1) {
            EngineState state = photoState(kept);
            while (photos.size() > kept + 1) {
                photos.removeLast();
            }
            Photo newestKept = photos.removeLast();
            photos.add(new Photo(newestKept.mark(), null, 0));
            newest = state;
            newestBytes = state.estimatedBytes();
            deltaBytes = photos.stream().mapToLong(Photo::bytes).sum();
        }
        long keptInputs = Math.max(0, point.inputSequence() - firstInputSequence);
        if (keptInputs < inputs.size()) {
            inputs.subList((int) keptInputs, inputs.size()).clear();
        }
    }

    public long limitBytes() {
        return limitBytes;
    }

    /** Changes the limit; a smaller one drops the oldest photos at once. */
    public void setLimitBytes(long limitBytes) {
        this.limitBytes = limitBytes;
        dropOverTheLimit();
    }

    /** Whether photo {@code index} is the newest at or before the held point, which stays. */
    private boolean heldAt(int index) {
        return heldBack.isPresent() && (index + 1 >= photos.size()
                || photos.get(index + 1).mark().compareTo(heldBack.get()) > 0);
    }

    /** Rough bytes the history holds: the newest photo, the deltas and the logged inputs. */
    public long bytes() {
        return newestBytes + deltaBytes + LoggedInput.ESTIMATED_BYTES * inputs.size();
    }

    /**
     * The engine went back to {@code point} (a rewind) and will go forward from there replaying the inputs: until
     * {@link #releaseHold}, the newest photo at or before {@code point} and every input from it on stay, whatever the
     * limit (a smaller limit while rewound waits; a new input then still finds a photo to discard the future from).
     */
    public void holdBack(StepMark point) {
        heldBack = Optional.of(point);
    }

    /** The engine is at its newest position again (or its future was discarded): the limit applies to all. */
    public void releaseHold() {
        heldBack = Optional.empty();
        dropOverTheLimit();
    }

    /** Drops the oldest photos, and the inputs before the new oldest, while over the limit; the newest stays. */
    private void dropOverTheLimit() {
        while (bytes() > limitBytes && photos.size() > 1 && !heldAt(0)) {
            deltaBytes -= photos.removeFirst().bytes();
            long obsolete = Math.min(inputs.size(), oldestMark().inputSequence() - firstInputSequence);
            if (obsolete > 0) {
                inputs.subList(0, (int) obsolete).clear();
                firstInputSequence += obsolete;
            }
        }
    }
}
