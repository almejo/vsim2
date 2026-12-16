package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.value.Value;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;

/**
 * Discrete event queue (port of VSim's Heap + Scheduler; ties run in insertion order). The pending events are grouped
 * by time: each time with events has one {@link Moment}, the list of them in scheduling order, and the moments sit in
 * an array sorted by time. A circuit has few times pending at once (the gate delays ahead of now and the next clock
 * edge), so finding a moment is a short binary search and running an event moves nothing.
 */
final class Scheduler {

    /** A pending event: what to run and, for {@link #ownersAt(long)}, whose it is. Each one is scheduled once. */
    abstract static class Event {

        /** The component whose behavior scheduled the event (M6.1-B), null for nobody's. */
        final ComponentInstance owner;
        /** The event scheduled after this one for the same time. */
        private Event next;

        Event(ComponentInstance owner) {
            this.owner = owner;
        }

        abstract void run();

        /**
         * Whether {@code other} is the same pending work as this event, for comparing saved queues
         * ({@link SchedulerState#equals}): the same kind of event of the same owner. What a closure captured cannot be
         * compared; two runs that reached equal states scheduled it with equal values.
         */
        boolean sameWorkAs(Event other) {
            return getClass() == other.getClass() && owner == other.owner;
        }
    }

    /**
     * Told when the count of events run reaches the mark it asked for ({@link #watch}), before the next event runs or
     * a run ends there: the history of «volver atrás» replays a logged input or takes a photo at that point. While it
     * is told, the mark is off, unless it sets a new one ({@link #setWatchMark}) for the runs it starts itself.
     */
    interface Watcher {

        /**
         * The count of events run reached the mark; {@code until} is the latest time the current run may reach.
         *
         * @return the next mark (an {@link #eventsRun()} value), {@code Long.MAX_VALUE} for none
         */
        long reached(long until);
    }

    /** An event that runs a {@link Runnable}. */
    private static final class ActionEvent extends Event {

        private final Runnable action;

        ActionEvent(ComponentInstance owner, Runnable action) {
            super(owner);
            this.action = action;
        }

        @Override
        void run() {
            action.run();
        }
    }

    /** The events due at one time, in scheduling order. A moment is in the queue exactly while it has events. */
    private static final class Moment {

        final long time;
        Event first;
        Event last;

        Moment(long time) {
            this.time = time;
        }

        void append(Event event) {
            if (last == null) {
                first = event;
            } else {
                last.next = event;
            }
            last = event;
        }

        Event removeFirst() {
            Event event = first;
            first = event.next;
            if (first == null) {
                last = null;
            }
            event.next = null;
            return event;
        }
    }

    /** The moments with events, sorted by time, in {@code moments[head..end)}: the earliest one at {@code head}. */
    private Moment[] moments = new Moment[16];
    private int head;
    private int end;
    private int pendingEvents;
    private long now;
    private long eventsRun;
    /** The value of {@link #eventsRun} at which the budget is used up; {@code Long.MAX_VALUE}: no budget. */
    private long eventLimit = Long.MAX_VALUE;
    /** True while a part's pause request waits: {@link #runUntilHalted} stops after the current time. */
    private boolean haltRequested;
    /** How many times with events ran (each moment that left the queue counts once): the history's count of steps. */
    private long timesRun;
    /** Told at {@link #watchMark}; null when nobody watches. */
    private Watcher watcher;
    /** The {@link #eventsRun} value at which the watcher is told; {@code Long.MAX_VALUE}: never. */
    private long watchMark = Long.MAX_VALUE;

    long now() {
        return now;
    }

    /** Schedules {@code action} as nobody's event. */
    void schedule(long delay, Runnable action) {
        schedule(delay, new ActionEvent(null, action));
    }

    /**
     * Schedules {@code event} for now + {@code delay}, after every event already due then.
     *
     * @return the time the event is due
     * @throws SimulationLimitException {@link SimulationLimitException#TIME_OVERFLOW} when that time would pass
     *                                   {@code Long.MAX_VALUE}
     */
    long schedule(long delay, Event event) {
        if (delay < 0) {
            throw new IllegalArgumentException("negative delay: " + delay);
        }
        if (delay > Long.MAX_VALUE - now) {
            // Refused rather than saturated: an event kept at the largest time would run there again and again.
            throw new SimulationLimitException(SimulationLimitException.TIME_OVERFLOW, List.of(), now,
                    "an event at t = " + now + " + " + delay + " would pass the largest time the simulation can reach ("
                    + Long.MAX_VALUE + ")");
        }
        long time = now + delay;
        momentAt(time).append(event);
        pendingEvents++;
        return time;
    }

    /**
     * The owners of the events due at {@code time} (M6.1-B pending outline), in scheduling order, each once; events
     * without an owner are left out.
     */
    Set<ComponentInstance> ownersAt(long time) {
        Set<ComponentInstance> owners = new LinkedHashSet<>();
        int index = indexOf(time);
        if (index >= 0) {
            for (Event event = moments[index].first; event != null; event = event.next) {
                if (event.owner != null) {
                    owners.add(event.owner);
                }
            }
        }
        return owners;
    }

    /**
     * Runs every event with time &lt;= {@code until} (including ones scheduled meanwhile), then sets now = until. With
     * a budget set ({@link #limitEvents}) it throws {@link EventBudgetExceededException} instead of going over it,
     * leaving now at the time of the last event it ran.
     */
    void runUntil(long until) {
        if (until < now) {
            throw new IllegalArgumentException("cannot go back in time from " + now + " to " + until);
        }
        while (eventDue(until)) {
            runNext();
        }
        now = until;
    }

    /**
     * {@link #runUntil(long)} that stops once every event of the current time ran when a halt is
     * {@linkplain #requestHalt() requested} (a part asked to pause), leaving now at that time.
     *
     * @return true when it reached {@code until}, false when a halt stopped it
     */
    boolean runUntilHalted(long until) {
        if (!runEventsUntilHalted(until)) {
            return false;
        }
        now = until;
        return true;
    }

    /**
     * {@link #runUntilHalted(long)} that leaves now at the time of the last event it ran instead of moving it on to
     * {@code until}: what «Máxima» uses, whose time jumps from event to event and stays put when nothing is pending.
     *
     * @return true when it ran every event up to {@code until}, false when a halt stopped it
     */
    boolean runEventsUntilHalted(long until) {
        if (until < now) {
            throw new IllegalArgumentException("cannot go back in time from " + now + " to " + until);
        }
        while (true) {
            if (haltRequested && !eventAtOrBefore(now)) {
                return false;
            }
            if (!eventDue(until)) {
                return !haltRequested;
            }
            if (haltRequested && moments[head].time > now) {
                return false;
            }
            runNext();
        }
    }

    /**
     * {@code time + units}, or {@code Long.MAX_VALUE} when that would pass it: the simulation's time stops at the
     * largest one instead of wrapping to a negative time.
     */
    static long later(long time, long units) {
        return units > Long.MAX_VALUE - time ? Long.MAX_VALUE : time + units;
    }

    /** From now on {@link #runUntilHalted} stops after the current time, until {@link #clearHalt()}. */
    void requestHalt() {
        haltRequested = true;
    }

    void clearHalt() {
        haltRequested = false;
    }

    /** The time of the earliest pending event (it may equal {@link #now()}); empty when nothing is pending. */
    OptionalLong nextEventTime() {
        return head < end ? OptionalLong.of(moments[head].time) : OptionalLong.empty();
    }

    /**
     * {@link #runUntil(long)} with a limit (M6.1-B «Avanzar»): before running event number {@code maximumEvents + 1}
     * it throws, because a zero-delay loop would never let time move.
     *
     * @throws SimulationLimitException {@link SimulationLimitException#TOO_MANY_EVENTS} ("too many events at t = …")
     *                                   with the time of the event that was not run
     */
    void runUntil(long until, int maximumEvents) {
        if (until < now) {
            throw new IllegalArgumentException("cannot go back in time from " + now + " to " + until);
        }
        int ran = 0;
        while (eventDue(until)) {
            if (ran == maximumEvents) {
                long time = moments[head].time;
                throw new SimulationLimitException(SimulationLimitException.TOO_MANY_EVENTS, List.of(), time,
                        "too many events at t = " + time);
            }
            runNext();
            ran++;
        }
        now = until;
    }

    /** «Reiniciar» (M6.1-B): drops every pending event and goes back to time 0. */
    void reset() {
        Arrays.fill(moments, head, end, null);
        head = 0;
        end = 0;
        pendingEvents = 0;
        now = 0;
        haltRequested = false;
    }

    int pendingEvents() {
        return pendingEvents;
    }

    /**
     * From now on every run (both {@code runUntil}s) stops with {@link EventBudgetExceededException} before it would
     * run more than {@code maximumEvents} further events, until {@link #unlimitEvents()} (IA.1: the AI's runs).
     */
    void limitEvents(long maximumEvents) {
        if (maximumEvents < 0) {
            throw new IllegalArgumentException("negative event budget: " + maximumEvents);
        }
        eventLimit = maximumEvents > Long.MAX_VALUE - eventsRun ? Long.MAX_VALUE : eventsRun + maximumEvents;
    }

    /** Takes back {@link #limitEvents}: the runs are unlimited again, as the user's always are. */
    void unlimitEvents() {
        eventLimit = Long.MAX_VALUE;
    }

    /** How many events ran since this scheduler was made (never reset, not even by {@link #reset()}). */
    long eventsRun() {
        return eventsRun;
    }

    /** The event limit in force (an {@link #eventsRun()} value), {@code Long.MAX_VALUE} when there is none. */
    long eventLimit() {
        return eventLimit;
    }

    /** Restores a limit read with {@link #eventLimit()}. */
    void restoreEventLimit(long limit) {
        eventLimit = limit;
    }

    /**
     * The queue as it is now, for «volver atrás»: {@link #restore} brings it back, the same event objects in the same
     * order, each drive with the value it brings now.
     */
    SchedulerState save() {
        int momentCount = end - head;
        long[] momentTimes = new long[momentCount];
        int[] momentSizes = new int[momentCount];
        Event[] events = new Event[pendingEvents];
        Value[] driveValues = new Value[pendingEvents];
        int eventIndex = 0;
        for (int momentIndex = 0; momentIndex < momentCount; momentIndex++) {
            Moment moment = moments[head + momentIndex];
            momentTimes[momentIndex] = moment.time;
            int firstOfMoment = eventIndex;
            for (Event event = moment.first; event != null; event = event.next) {
                events[eventIndex] = event;
                if (event instanceof ComponentInstance.DriveEvent drive) {
                    driveValues[eventIndex] = drive.value();
                }
                eventIndex++;
            }
            momentSizes[momentIndex] = eventIndex - firstOfMoment;
        }
        return new SchedulerState(now, eventsRun, timesRun, eventLimit, haltRequested,
                new SchedulerState.PendingEvents(momentTimes, momentSizes, events, driveValues));
    }

    /**
     * Puts back a queue {@link #save}d earlier from this scheduler: its time, its count of events run (which goes back
     * too), its budget and halt, and its pending events, dropping every event pending now. The events are reused: a
     * drive gets back the value it brought then, and the links between events are made again.
     */
    void restore(SchedulerState state) {
        Arrays.fill(moments, head, end, null);
        int momentCount = state.momentTimes.length;
        if (moments.length < momentCount) {
            moments = new Moment[Math.max(moments.length * 2, momentCount)];
        }
        head = 0;
        end = momentCount;
        int eventIndex = 0;
        for (int momentIndex = 0; momentIndex < momentCount; momentIndex++) {
            Moment moment = new Moment(state.momentTimes[momentIndex]);
            for (int count = 0; count < state.momentSizes[momentIndex]; count++) {
                Event event = state.events[eventIndex];
                event.next = null;
                if (event instanceof ComponentInstance.DriveEvent drive) {
                    drive.restoreValue(state.driveValues[eventIndex]);
                }
                moment.append(event);
                eventIndex++;
            }
            moments[momentIndex] = moment;
        }
        pendingEvents = state.events.length;
        now = state.now;
        eventsRun = state.eventsRun;
        timesRun = state.timesRun;
        eventLimit = state.eventLimit;
        haltRequested = state.haltRequested;
    }

    /**
     * Runs at most {@code count} more events, in order, zero-delay ones scheduled meanwhile included, and stops right
     * after the last one even in the middle of a time (the replay of «volver atrás» stops at an exact event count).
     * Halts are not looked at; the budget is ({@link #limitEvents}). Now ends at the time of the last event run.
     *
     * @return how many events ran: fewer than {@code count} only when the queue emptied
     */
    long runEvents(long count) {
        if (count < 0) {
            throw new IllegalArgumentException("negative event count: " + count);
        }
        long ran = 0;
        while (ran < count && eventDue(Long.MAX_VALUE)) {
            runNext();
            ran++;
        }
        return ran;
    }

    /**
     * Whether an event is due at or before {@code until}, after telling the watcher when its mark was reached (it may
     * apply an input, whose events then run first). This is the one check a run makes per event beyond the budget's.
     */
    private boolean eventDue(long until) {
        if (eventsRun >= watchMark) {
            // a failure inside (an event budget used up by a replayed input) leaves the watcher to look again
            long next = eventsRun;
            watchMark = Long.MAX_VALUE;
            try {
                next = watcher.reached(until);
            } finally {
                watchMark = next;
            }
        }
        return eventAtOrBefore(until);
    }

    private boolean eventAtOrBefore(long time) {
        return head < end && moments[head].time <= time;
    }

    /** From now on {@code watcher} is told when the count of events run reaches {@code mark} (see {@link Watcher}). */
    void watch(Watcher watcher, long mark) {
        this.watcher = watcher;
        watchMark = mark;
    }

    /** Nobody is told anything any more. */
    void unwatch() {
        watcher = null;
        watchMark = Long.MAX_VALUE;
    }

    /** Moves the watcher's mark (from inside {@link Watcher#reached}, for the runs it starts). */
    void setWatchMark(long mark) {
        if (watcher != null) {
            watchMark = mark;
        }
    }

    /** Whether no event is due at or before now: the current time ended (a clean point for a photo or a step). */
    boolean quiet() {
        return head == end || moments[head].time > now;
    }

    /**
     * Sets now to {@code time} without running anything: the replay of «volver atrás» puts back the time an input was
     * applied at, or a step ended at. Valid only while no event is due before {@code time}.
     *
     * @throws IllegalStateException when an event is due before {@code time}
     */
    void moveTimeTo(long time) {
        if (head < end && moments[head].time < time) {
            throw new IllegalStateException("an event is due at " + moments[head].time + ", before " + time);
        }
        now = time;
    }

    /** How many times with events ran so far (see {@link #save}: it goes back on a restore, like the events run). */
    long timesRun() {
        return timesRun;
    }

    /**
     * Runs the earliest event, counting it, or throws when the budget is used up. Its moment leaves the queue before
     * the event runs when that was its last event, so an event the run schedules for the same time starts a new one.
     */
    private void runNext() {
        Moment moment = moments[head];
        if (eventsRun >= eventLimit) {
            throw new EventBudgetExceededException(moment.time);
        }
        eventsRun++;
        Event event = moment.removeFirst();
        if (moment.first == null) {
            timesRun++;
            moments[head] = null;
            head++;
            if (head == end) {
                head = 0;
                end = 0;
            }
        }
        pendingEvents--;
        now = moment.time;
        event.run();
    }

    /** The moment of {@code time}, made and sorted in when there was none. */
    private Moment momentAt(long time) {
        int index = indexOf(time);
        if (index >= 0) {
            return moments[index];
        }
        Moment moment = new Moment(time);
        insert(-index - 1, moment);
        return moment;
    }

    /** The index of the moment of {@code time}, or {@code -(insertion point) - 1} when there is none. */
    private int indexOf(long time) {
        int low = head;
        int high = end - 1;
        while (low <= high) {
            int middle = (low + high) >>> 1;
            long middleTime = moments[middle].time;
            if (middleTime < time) {
                low = middle + 1;
            } else if (middleTime > time) {
                high = middle - 1;
            } else {
                return middle;
            }
        }
        return -low - 1;
    }

    /** Puts {@code moment} at {@code index}, the insertion point that keeps the array sorted. */
    private void insert(int index, Moment moment) {
        if (index == head && head > 0) {
            head--;
            moments[head] = moment;
            return;
        }
        if (end == moments.length) {
            if (head > 0) {
                int count = end - head;
                System.arraycopy(moments, head, moments, 0, count);
                Arrays.fill(moments, count, end, null);
                index -= head;
                head = 0;
                end = count;
            } else {
                moments = Arrays.copyOf(moments, moments.length * 2);
            }
        }
        System.arraycopy(moments, index, moments, index + 1, end - index);
        moments[index] = moment;
        end++;
    }
}
