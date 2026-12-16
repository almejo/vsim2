package cl.almejo.vsim.core.simulation;

import java.util.Objects;
import java.util.Optional;
import java.util.function.LongConsumer;

/**
 * A travel to a time («arrastrar las ondas») waiting in the {@link RequestQueue}: a newer one asked for before it
 * starts, with nothing else queued in between, replaces its time, so a mouse faster than the simulation leaves no
 * backlog and the circuit goes straight to the last place asked for.
 */
final class QueuedTravel implements Runnable {

    private final UntilStarted<Long> time;
    private final LongConsumer travel;

    QueuedTravel(long time, LongConsumer travel) {
        this.time = new UntilStarted<>(time);
        this.travel = Objects.requireNonNull(travel, "travel");
    }

    /** Whether {@code last} is a travel still waiting, which goes to {@code newTime} instead from now on. */
    static boolean replaced(Optional<Runnable> last, long newTime) {
        return last.orElse(null) instanceof QueuedTravel waiting && waiting.time.change(replaced -> newTime);
    }

    @Override
    public void run() {
        travel.accept(time.start());
    }
}
