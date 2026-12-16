package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.simulation.history.StepMark;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/**
 * The engine states kept along the saved history while the user takes the simulation from one time to another
 * («arrastrar las ondas», spec 2026-12-16-arrastrar-ondas-design §4.1), so each time is near one of them. The history
 * is walked by spans, each from a photo to the next one (the last, to the newest position): the first time asked for
 * in a span walks it whole, keeping a state every so many events, and the ones after it re-simulate little. Only the
 * last spans used are held, and nothing once {@link #clear}ed: the states serve a drag, they are not history.
 * Simulation thread only.
 */
final class KeptStates {

    /** Events between two states, when they all fit: what reaching any time of a walked span re-simulates at most. */
    static final long EVENTS_PER_STATE = 10_000;
    /** The states of one span weigh at most this (its photo included): heavier ones are kept further apart. */
    static final long SPAN_BYTES = 8L << 20;
    /** The spans held: the one under the mouse and the one it came from, for a drag back and forth over their limit. */
    static final int SPANS = 2;

    private final EngineHistory history;
    private final long eventsPerState;
    private final long spanBytes;
    /** The last one used at the end. */
    private final Deque<Span> spans = new ArrayDeque<>();

    KeptStates(EngineHistory history) {
        this(history, EVENTS_PER_STATE, SPAN_BYTES);
    }

    KeptStates(EngineHistory history, long eventsPerState, long spanBytes) {
        this.history = history;
        this.eventsPerState = eventsPerState;
        this.spanBytes = spanBytes;
    }

    /**
     * The newest state known at or before {@code time} (the oldest photo when the whole history is later), walking its
     * span first if nobody did: the engine is then left anywhere in it, so the caller must land or
     * {@link EngineHistory#putBack}. A failure on the way puts it back at {@code start}.
     */
    EngineHistory.Checkpoint startFor(long time, EngineHistory.Place start) {
        int photo = history.newestPhotoAt(time);
        Span span = take(photo);
        span.walkTo(history.endOfSpan(photo, start), start);
        if (span.bytes <= spanBytes) {
            spans.addLast(span);
        }
        return span.newestAt(time);
    }

    /** The span of photo {@code photo}, taken out of the ones held, which leave room for it; new when not held. */
    private Span take(int photo) {
        StepMark mark = history.photoMark(photo);
        Optional<Span> found = spans.stream().filter(span -> span.photoMark().equals(mark)).findFirst();
        found.ifPresent(spans::remove);
        while (spans.size() >= SPANS) {
            spans.removeFirst();
        }
        return found.orElseGet(() -> new Span(history.photo(photo)));
    }

    /** Forgets every state. */
    void clear() {
        spans.clear();
    }

    /** Forgets the states of the spans whose photo, before {@code oldest}, the history dropped. */
    void forgetBefore(StepMark oldest) {
        spans.removeIf(span -> span.photoMark().compareTo(oldest) < 0);
    }

    /** Rough bytes held now, each state whole. */
    long estimatedBytes() {
        return spans.stream().mapToLong(span -> span.bytes).sum();
    }

    /** The states from one photo, the first of them, up to the next one. */
    private final class Span {

        private final List<EngineHistory.Checkpoint> states = new ArrayList<>();
        private long bytes;
        /** How far it was walked (excluded): the last span of the history grows with the run. */
        private StepMark walkedTo;
        /** The count of events from which the next state is kept. */
        private long nextStateEvents;

        private Span(EngineHistory.Checkpoint photo) {
            walkedTo = photo.mark();
            keep(photo);
        }

        private StepMark photoMark() {
            return states.getFirst().mark();
        }

        private EngineHistory.Checkpoint newestAt(long time) {
            int index = states.size() - 1;
            while (index > 0 && states.get(index).mark().position().time() > time) {
                index--;
            }
            return states.get(index);
        }

        /** Walks what nobody walked yet before {@code end}, keeping the states that fit. */
        private void walkTo(StepMark end, EngineHistory.Place start) {
            if (walkedTo.compareTo(end) >= 0) {
                return;
            }
            walkedTo = end;
            aimAtTheNextState();
            if (nextStateEvents < end.eventsRun()) {
                EngineHistory.Walk walk = history.walkFrom(states.getLast(), end, start, this::stepEnd);
                history.resume(walk, start, () -> true);
            }
        }

        private void stepEnd(StepMark mark) {
            if (mark.eventsRun() < nextStateEvents) {
                return;
            }
            EngineHistory.Checkpoint state = history.checkpoint(mark);
            if (bytes + state.estimatedBytes() <= spanBytes) {
                keep(state);
                aimAtTheNextState();
            } else {
                nextStateEvents = Long.MAX_VALUE;
            }
        }

        private void keep(EngineHistory.Checkpoint state) {
            states.add(state);
            bytes += state.estimatedBytes();
        }

        /** The states that still fit, as heavy as the last one, are spread evenly over what is left of the walk. */
        private void aimAtTheNextState() {
            EngineHistory.Checkpoint last = states.getLast();
            long fitting = (spanBytes - bytes) / last.estimatedBytes();
            long left = walkedTo.eventsRun() - last.mark().eventsRun();
            nextStateEvents = fitting <= 0 ? Long.MAX_VALUE
                    : last.mark().eventsRun() + Math.max(eventsPerState, left / (fitting + 1));
        }
    }
}
