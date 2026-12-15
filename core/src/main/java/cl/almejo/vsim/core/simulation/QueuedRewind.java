package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.simulation.history.RewindKind;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A rewind waiting in the {@link RequestQueue}: a repeat of the same kind made before it starts, with nothing else
 * queued in between (F4 held while a rewind re-simulates), joins it, and it goes back by as many in one re-simulation
 * and one published step (spec §4.4), so a rewind slower than the key's repeat leaves no backlog.
 */
final class QueuedRewind implements Runnable {

    /** The count once the rewind started: nothing joins it any more. */
    private static final int STARTED = -1;

    private final RewindKind kind;
    private final Rewind rewind;
    private final AtomicInteger count = new AtomicInteger(1);

    QueuedRewind(RewindKind kind, Rewind rewind) {
        this.kind = Objects.requireNonNull(kind, "kind");
        this.rewind = Objects.requireNonNull(rewind, "rewind");
    }

    /** Whether {@code last} is a rewind still waiting that a repeat of {@code kind} joined. */
    static boolean joined(Optional<Runnable> last, RewindKind kind) {
        return last.filter(QueuedRewind.class::isInstance)
                .map(QueuedRewind.class::cast)
                .filter(waiting -> waiting.join(kind))
                .isPresent();
    }

    /** Whether a rewind of {@code repeated} kind joined this one (false once it started, or of another kind). */
    private boolean join(RewindKind repeated) {
        return repeated == kind && count.getAndUpdate(QueuedRewind::joinedCount) != STARTED;
    }

    private static int joinedCount(int count) {
        return count == STARTED ? STARTED : count + 1;
    }

    @Override
    public void run() {
        rewind.rewind(kind, count.getAndSet(STARTED));
    }

    /** Goes back by {@code count} rewinds of {@code kind} as one. */
    @FunctionalInterface
    interface Rewind {
        void rewind(RewindKind kind, int count);
    }
}
