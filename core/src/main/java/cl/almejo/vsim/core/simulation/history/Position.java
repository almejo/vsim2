package cl.almejo.vsim.core.simulation.history;

/**
 * A place in the simulation's run: how many events ran since it started ({@code eventsRun}, exact even in the middle
 * of a time) and the simulated time then.
 */
public record Position(long eventsRun, long time) implements Comparable<Position> {

    @Override
    public int compareTo(Position other) {
        return Long.compare(eventsRun, other.eventsRun);
    }
}
