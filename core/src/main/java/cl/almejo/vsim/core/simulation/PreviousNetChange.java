package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.simulation.history.StepMark;
import cl.almejo.vsim.core.value.Value;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Looks in the saved history for the newest change of a {@link WatchedValue} before where the engine is («Retroceder
 * hasta que cambie», |◀ of a CPU part), a little at a time: the span between two photos only runs forward, so it is
 * re-simulated whole and its last change is the one wanted; when it has none, the span before it comes next. A change
 * is seen at the end of a time, against the end before it. From the first {@link #advance} on the engine is somewhere
 * in the past, until {@link #land} or {@link #putBack}. Simulation thread only.
 */
final class PreviousNetChange {

    /** An instant of the history and the watched value there. */
    private record Seen(StepMark mark, Object value) {
    }

    /** The value changed between {@code before} and {@code after}, two instants in a row after photo {@code photo}. */
    private record Change(Seen before, Seen after, EngineHistory.Checkpoint photo) {
    }

    private final SimulationEngine engine;
    private final EngineHistory history;
    private final WatchedValue watched;
    /** Which changes count, told by the value after them ({@link WatchedValue#wantedBackward}). */
    private final Predicate<Object> wanted;
    private final EngineHistory.Place start;
    private final PhotosBackward photos;
    /** The photo whose span comes next; -1 after the oldest. */
    private int nextPhoto;
    /** Where the span re-simulated ends (excluded). */
    private StepMark end;
    /** The photo that span ends at; null for the span that ends where the engine began. */
    private Seen photoAtEnd;
    /** The re-simulation in progress; null between two. */
    private EngineHistory.Walk walk;
    private EngineHistory.Checkpoint photo;
    /** Photo {@link #photo}, the first instant of the span. */
    private Seen first;
    /** The last instant seen in the span. */
    private Seen last;
    /** The last change seen in the span; null while there is none. */
    private Change change;

    PreviousNetChange(SimulationEngine engine, EngineHistory history, WatchedValue watched) {
        this.engine = engine;
        this.history = history;
        this.watched = watched;
        this.wanted = watched.wantedBackward();
        this.start = history.here();
        this.photos = new PhotosBackward(history);
        this.nextPhoto = history.newestPhotoBefore(start.cursor());
        this.end = EngineHistory.justAfter(start.cursor());
    }

    /** Goes on while {@code timeLeft}; true once a change was found ({@link #found}) or the history has no more. */
    boolean advance(BooleanSupplier timeLeft) {
        while (walk != null || change == null && nextPhoto >= 0) {
            if (walk == null && !startWalk(timeLeft) || !history.resume(walk, start, timeLeft)) {
                return false;
            }
            walk = null;
            endSpan();
        }
        return true;
    }

    /** Starts re-simulating the next span; false when the time ran out on the way to its photo. */
    private boolean startWalk(BooleanSupplier timeLeft) {
        if (!photos.goBackTo(nextPhoto, timeLeft)) {
            return false;
        }
        nextPhoto--;
        photo = photos.photo();
        walk = history.walkFrom(photo, end, start, this::stepEnd);
        first = new Seen(photo.mark(), watched.read());
        last = first;
        return true;
    }

    /**
     * The re-simulation stands at the end of a time. Where the engine began is not looked at: the change that led
     * there is not an earlier one. With nothing after it but time gone by, it is.
     */
    private void stepEnd(StepMark mark) {
        int order = mark.compareTo(start.cursor());
        if (order < 0 || order == 0 && mark.position().time() < start.cursor().position().time()) {
            see(new Seen(mark, watched.read()));
        }
    }

    private void see(Seen next) {
        if (!next.value().equals(last.value()) && wanted.test(next.value())) {
            change = new Change(last, next, photo);
        }
        last = next;
    }

    /**
     * The photo at the end of a span is an instant of it too. The re-simulation tells it, except one taken between two
     * inputs given at one time, which it applies together.
     */
    private void endSpan() {
        if (photoAtEnd != null && last.mark().compareTo(photoAtEnd.mark()) < 0) {
            see(photoAtEnd);
        }
        photoAtEnd = first;
        end = EngineHistory.justAfter(photo.mark());
    }

    /** The values before and after the change found, read forward in time; empty when none is saved. */
    Optional<Values> found() {
        return Optional.ofNullable(change).map(found -> new Values(found.before().value(), found.after().value()));
    }

    /** The values on each side of a change. */
    record Values(Object before, Object after) {
    }

    /**
     * Leaves the engine right after the change found, as a rewind there, and tells the nets that changed at that
     * instant.
     */
    Set<String> land() {
        Map<String, Value> before = history.readAt(change.before().mark(), change.photo(), start,
                engine::netValuesById);
        history.landOn(change.after().mark(), change.photo(), start);
        return EngineHistory.changedNets(before, engine.netValuesById());
    }

    /** Puts the engine back where it began, as if nobody had looked. */
    void putBack() {
        history.putBack(start);
    }

    /** What {@code reading} answers with the engine where it began; the search goes on as if nobody had read it. */
    <T> T readingTheStart(Supplier<T> reading) {
        return history.readAtStart(start, reading);
    }

    /** The time it has got back to: where the span being looked at begins. */
    long time() {
        return photo == null ? start.cursor().position().time() : photo.mark().position().time();
    }
}
