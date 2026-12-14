package cl.almejo.vsim.core.simulation.history;

import java.util.Objects;

/**
 * An exact place in the history of «volver atrás»: the {@link Position} (events run and time), how many logged
 * inputs were applied by then ({@code inputSequence}, the number of the next one: an input applied without running an
 * event leaves the events run as they were, so the position alone cannot tell before it from after it) and how many
 * event times had run ({@code timesRun}, for the summary's count of steps). Ordered by events run, then inputs.
 */
public record StepMark(Position position, long inputSequence, long timesRun) implements Comparable<StepMark> {

    public StepMark {
        Objects.requireNonNull(position, "position");
    }

    public long eventsRun() {
        return position.eventsRun();
    }

    @Override
    public int compareTo(StepMark other) {
        int byEvents = Long.compare(position.eventsRun(), other.position.eventsRun());
        return byEvents != 0 ? byEvents : Long.compare(inputSequence, other.inputSequence);
    }
}
