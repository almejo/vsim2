package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.value.Value;

import java.util.Arrays;
import java.util.Objects;

/**
 * The event queue at one instant, for «volver atrás» (spec 2026-12-14-volver-atras-design §4.3): the time, the count
 * of events run, the budget and halt in force, and the pending events by time in their order. The event objects are
 * the scheduler's own, reused on restore (their closures capture only immutable values and the parts, which stay the
 * same while a state is valid); a drive's value, which a later drive may take over, is copied. Opaque outside the
 * engine. Two states are equal when they hold the same pending work ({@code Scheduler.Event#sameWorkAs}: the same kind
 * of event of the same part, a drive for the same pin with the same value) at the same times in the same order, so a
 * run rewound and simulated again equals the straight run although its events are new objects. Equal states are
 * therefore not interchangeable: restore a state with its own events, never an equal one taken at another moment.
 */
public final class SchedulerState {

    /** Rough bytes the state holds besides its events (the object and its arrays' headers). */
    private static final long FIXED_BYTES = 96;
    /** Rough bytes per pending event: its slots in the arrays and the event object it keeps alive. */
    private static final long BYTES_PER_EVENT = 48;
    /** Rough bytes per time with events: its time and count. */
    private static final long BYTES_PER_MOMENT = Long.BYTES + Integer.BYTES;

    final long now;
    final long eventsRun;
    final long timesRun;
    final long eventLimit;
    final boolean haltRequested;
    /** The times with pending events, earliest first. */
    final long[] momentTimes;
    /** How many of {@link #events} each time of {@link #momentTimes} has, in the same order. */
    final int[] momentSizes;
    /** Every pending event, time after time, each time's in scheduling order. */
    final Scheduler.Event[] events;
    /** The value each drive event of {@link #events} brought at save time; null for the other events. */
    final Value[] driveValues;

    /** The pending work, as the four arrays the state keeps (see the fields of the same names). */
    record PendingEvents(long[] momentTimes, int[] momentSizes, Scheduler.Event[] events, Value[] driveValues) {
    }

    SchedulerState(long now, long eventsRun, long timesRun, long eventLimit, boolean haltRequested,
                   PendingEvents pending) {
        this.now = now;
        this.eventsRun = eventsRun;
        this.timesRun = timesRun;
        this.eventLimit = eventLimit;
        this.haltRequested = haltRequested;
        this.momentTimes = pending.momentTimes();
        this.momentSizes = pending.momentSizes();
        this.events = pending.events();
        this.driveValues = pending.driveValues();
    }

    /** Rough number of bytes this state holds, for the history's memory limit. */
    public long estimatedBytes() {
        return FIXED_BYTES + BYTES_PER_EVENT * events.length + BYTES_PER_MOMENT * momentTimes.length;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof SchedulerState state
                && now == state.now
                && eventsRun == state.eventsRun
                && timesRun == state.timesRun
                && eventLimit == state.eventLimit
                && haltRequested == state.haltRequested
                && Arrays.equals(momentTimes, state.momentTimes)
                && Arrays.equals(momentSizes, state.momentSizes)
                && Arrays.equals(driveValues, state.driveValues)
                && sameWork(state.events);
    }

    private boolean sameWork(Scheduler.Event[] others) {
        if (others.length != events.length) {
            return false;
        }
        for (int index = 0; index < events.length; index++) {
            if (!events[index].sameWorkAs(others[index])) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        return Objects.hash(now, eventsRun, timesRun, eventLimit, haltRequested, Arrays.hashCode(momentTimes),
                Arrays.hashCode(driveValues));
    }
}
