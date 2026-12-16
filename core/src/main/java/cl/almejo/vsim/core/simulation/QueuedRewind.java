package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.simulation.history.RewindKind;

import java.util.Objects;
import java.util.Optional;

/**
 * A rewind waiting in the {@link RequestQueue}: a repeat of the same kind made before it starts, with nothing else
 * queued in between (F4 held while a rewind re-simulates), joins it, and it goes back by as many in one re-simulation
 * and one published step (spec §4.4), so a rewind slower than the key's repeat leaves no backlog.
 */
final class QueuedRewind implements Runnable {

    private final RewindKind kind;
    private final Rewind rewind;
    private final UntilStarted<Integer> count = new UntilStarted<>(1);

    QueuedRewind(RewindKind kind, Rewind rewind) {
        this.kind = Objects.requireNonNull(kind, "kind");
        this.rewind = Objects.requireNonNull(rewind, "rewind");
    }

    /** Whether {@code last} is a rewind still waiting that a repeat of {@code kind} joined. */
    static boolean joined(Optional<Runnable> last, RewindKind kind) {
        return last.orElse(null) instanceof QueuedRewind waiting && waiting.kind == kind
                && waiting.count.change(count -> count + 1);
    }

    @Override
    public void run() {
        rewind.rewind(kind, count.start());
    }

    /** Goes back by {@code count} rewinds of {@code kind} as one. */
    @FunctionalInterface
    interface Rewind {
        void rewind(RewindKind kind, int count);
    }
}
