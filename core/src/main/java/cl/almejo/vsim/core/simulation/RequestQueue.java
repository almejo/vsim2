package cl.almejo.vsim.core.simulation;

import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The requests for the simulation thread, served in the order they came, that knows which one came last: a repeat
 * may join it instead of queueing behind it (a held F4's repeats join the rewind still waiting, so no backlog builds
 * up while each rewind re-simulates), and only when nothing else came after it, so the order of the user's actions
 * stays. Any thread adds; the simulation thread polls.
 */
final class RequestQueue {

    private final Queue<Runnable> queue = new ConcurrentLinkedQueue<>();
    /** The request added last; it may have been served already. Guarded by this. */
    private Runnable last;

    synchronized void add(Runnable request) {
        queue.add(request);
        last = request;
    }

    /**
     * Adds {@code request} unless {@code joined} takes it into the request added last (which says whether it could:
     * one already being served cannot); atomic with every other add.
     */
    synchronized void addOrJoin(Runnable request, Joiner joined) {
        if (!joined.joined(Optional.ofNullable(last))) {
            add(request);
        }
    }

    /** The next request to serve; empty when none is waiting. */
    Optional<Runnable> poll() {
        return Optional.ofNullable(queue.poll());
    }

    int size() {
        return queue.size();
    }

    /** Whether a new request was taken into the one added last ({@code last}), instead of being queued. */
    @FunctionalInterface
    interface Joiner {
        boolean joined(Optional<Runnable> last);
    }
}
