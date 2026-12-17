package cl.almejo.vsim.core.simulation;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * A search for a net's change waiting in the {@link RequestQueue}: the same one asked again before it starts, with
 * nothing else queued in between (F9 held), is the same request, so a search slower than the key's repeat leaves no
 * backlog.
 */
final class QueuedNetChangeSearch implements Runnable {

    private final UntilStarted<NetChangeRequest> request;
    private final NetChangeRequest wanted;
    private final Consumer<NetChangeRequest> search;

    QueuedNetChangeSearch(NetChangeRequest wanted, Consumer<NetChangeRequest> search) {
        this.wanted = Objects.requireNonNull(wanted, "wanted");
        this.request = new UntilStarted<>(wanted);
        this.search = Objects.requireNonNull(search, "search");
    }

    /**
     * Whether {@code last} is a search for {@code wanted} still waiting; it is then the one {@code wanted} asks for,
     * which is who can stop it ({@link SimulationThread#stopNetChangeSearch}).
     */
    static boolean joined(Optional<Runnable> last, NetChangeRequest wanted) {
        return last.orElse(null) instanceof QueuedNetChangeSearch waiting && waiting.wanted.equals(wanted)
                && waiting.request.change(asked -> wanted);
    }

    @Override
    public void run() {
        search.accept(request.start());
    }
}
