package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.simulation.history.EngineState;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.LoggedInput;
import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.simulation.history.SimulationHistory;
import cl.almejo.vsim.core.simulation.history.StepMark;
import cl.almejo.vsim.core.value.Value;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The engine's side of «volver atrás» (spec 2026-12-14-volver-atras-design §2–§4.8): it takes the photos into a
 * {@link SimulationHistory} as the engine runs, logs the user's inputs, rewinds (rebuild the newest photo at or
 * before the target, restore it, re-simulate silently up to the target) and, while the engine is behind the newest
 * position it reached (the head), replays the logged inputs at their exact event counts as the engine goes forward
 * again. It watches the scheduler ({@link Scheduler.Watcher}), so with the history on a run pays one comparison per
 * event; with it off this object does not exist. Simulation thread only.
 */
final class EngineHistory implements Scheduler.Watcher {

    /**
     * Events between two photos by default (spec §2): a rewind re-simulates at most about this many events (plus those
     * of the time it ends in). The user may choose another (Preferencias ▸ Simulación).
     */
    static final int EVENTS_PER_PHOTO = HistoryLimits.DEFAULT_EVENTS_PER_PHOTO;

    /** A rewind by a big count keeps at most this many targets before it grows its list. */
    private static final int MAXIMUM_INITIAL_CAPACITY = 64;

    private final SimulationEngine engine;
    private final Scheduler scheduler;
    private final SimulationHistory history;
    private int eventsPerPhoto;
    /** The newest position reached, while the engine is behind it after a rewind; null when it is at the head. */
    private StepMark head;
    /** The sequence of the next logged input to replay while behind the head or while rebuilding. */
    private long replaySequence;
    /** While rebuilding: replay only the inputs before this sequence; {@code Long.MAX_VALUE} going forward. */
    private long replayEnd = Long.MAX_VALUE;
    /** True while a rewind rebuilds a state: no photo, no pause, nothing recorded (spec §4.4). */
    private boolean rebuilding;
    /** How many inputs are being applied now (a replayed input may apply the next one inside it): no photo then. */
    private int applyingInputs;

    EngineHistory(SimulationEngine engine, long limitBytes, int eventsPerPhoto) {
        this.engine = engine;
        this.scheduler = engine.scheduler();
        this.history = new SimulationHistory(limitBytes);
        this.eventsPerPhoto = eventsPerPhoto;
        history.start(engine.saveState(), new StepMark(position(), 0, scheduler.timesRun()));
        scheduler.watch(this, nextMark());
    }

    /** While rebuilding a state for a rewind: pauses are not asked for (spec §4.4). */
    boolean rebuilding() {
        return rebuilding;
    }

    void setLimitBytes(long limitBytes) {
        history.setLimitBytes(limitBytes);
    }

    /** Another photo interval, from the next photo on: nothing kept is dropped or taken again. */
    void setEventsPerPhoto(int events) {
        eventsPerPhoto = events;
        if (!rebuilding) {
            scheduler.setWatchMark(nextMark());
        }
    }

    /**
     * Forgets the past (an edit the simulation sees, «Reiniciar»): a future left behind by a rewind leaves the
     * waveforms, and recording starts again from the engine as it is now.
     */
    void startAgain() {
        dropTheFuture();
        history.start(engine.saveState(), new StepMark(position(), history.nextInputSequence(), scheduler.timesRun()));
        scheduler.watch(this, nextMark());
    }

    /** The history is switched off: a future left behind by a rewind leaves the waveforms and nobody is watched. */
    void stop() {
        dropTheFuture();
        scheduler.unwatch();
    }

    private void dropTheFuture() {
        if (head != null) {
            head = null;
            engine.discardRecordedFuture();
        }
    }

    HistorySummary summary() {
        StepMark cursor = cursor();
        StepMark newest = head != null ? head : cursor;
        StepMark oldest = history.oldestMark();
        int steps = (int) Math.min(Integer.MAX_VALUE, newest.timesRun() - oldest.timesRun());
        return new HistorySummary(true, steps, history.bytes(), history.limitBytes(), Optional.of(oldest.position()),
                Optional.of(cursor.position()), Optional.of(newest.position()));
    }

    /** How many inputs are logged in all (the future's too). */
    long inputCount() {
        return history.nextInputSequence();
    }

    /** How many logged inputs the engine has applied where it is now. */
    long inputsApplied() {
        return head != null ? replaySequence : history.nextInputSequence();
    }

    // ---- inputs

    /**
     * Applies a user's input with {@code effect} and logs it (spec §3.2, §4.5): a new input while behind the head
     * first discards the future. (An input known to change nothing, live values handed back as they are, never comes
     * here: the engine applies it unlogged and the future stays.) A refused one (the effect throws) is not logged. An
     * input cut short by an event budget is logged: it changed the engine, and its remaining events run later either
     * way.
     */
    InputResult applyLogged(SimulationInput input, Supplier<InputResult> effect) {
        if (head != null) {
            discardTheFuture();
        }
        LoggedInput logged = new LoggedInput(scheduler.eventsRun(), scheduler.now(), input);
        applyingInputs++;
        try {
            InputResult result = effect.get();
            history.log(logged);
            return result;
        } catch (EventBudgetExceededException exception) {
            history.log(logged);
            throw exception;
        } finally {
            applyingInputs--;
        }
    }

    private void discardTheFuture() {
        history.discardAfter(cursor());
        history.releaseHold();
        head = null;
        engine.discardRecordedFuture();
        engine.noteFutureDiscarded();
    }

    // ---- the watcher

    @Override
    public long reached(long until) {
        replayDueInputs(until);
        if (rebuilding) {
            return nextMark();
        }
        if (head != null && replaySequence >= history.nextInputSequence()
                && scheduler.eventsRun() >= head.eventsRun()) {
            head = null;
            history.releaseHold();
            engine.recorder().clearHorizon();
        }
        if (head == null && applyingInputs == 0 && scheduler.eventsRun() >= photoMark() && scheduler.quiet()) {
            history.record(engine.saveState(), cursor());
        }
        return nextMark();
    }

    /**
     * Applies the logged inputs due at the current event count whose time has come by {@code until}.
     *
     * @return how many it applied
     */
    private int replayDueInputs(long until) {
        if (head == null && !rebuilding) {
            return 0;
        }
        int applied = 0;
        Optional<LoggedInput> next = inputToReplay();
        while (next.isPresent() && next.get().eventsRun() == scheduler.eventsRun() && next.get().time() <= until) {
            replaySequence++;
            replay(next.get());
            applied++;
            next = inputToReplay();
        }
        if (next.isPresent() && next.get().eventsRun() < scheduler.eventsRun()) {
            throw new IllegalStateException("the replay ran past the input logged after " + next.get().eventsRun()
                    + " events: the simulation did not repeat itself");
        }
        return applied;
    }

    private Optional<LoggedInput> inputToReplay() {
        return replaySequence < replayEnd ? history.input(replaySequence) : Optional.empty();
    }

    /** Applies a logged input again, where and when it was applied; the runs it makes see the next one's mark. */
    private void replay(LoggedInput input) {
        scheduler.moveTimeTo(input.time());
        scheduler.setWatchMark(nextMark());
        applyingInputs++;
        try {
            engine.applyEffect(input.input());
        } finally {
            applyingInputs--;
        }
    }

    private long nextMark() {
        Optional<LoggedInput> next = inputToReplay();
        if (rebuilding) {
            return next.map(LoggedInput::eventsRun).orElse(Long.MAX_VALUE);
        }
        if (head != null) {
            return Math.min(head.eventsRun(), next.map(LoggedInput::eventsRun).orElse(Long.MAX_VALUE));
        }
        long photo = photoMark();
        return scheduler.eventsRun() >= photo ? scheduler.eventsRun() + 1 : photo;
    }

    private long photoMark() {
        return history.newestMark().eventsRun() + eventsPerPhoto;
    }

    private Position position() {
        return new Position(scheduler.eventsRun(), scheduler.now());
    }

    private StepMark cursor() {
        return new StepMark(position(), inputsApplied(), scheduler.timesRun());
    }

    // ---- rewinding

    /** Where a rewind lands: at {@code mark}, rebuilt from photo {@code photo}, ending a time with {@code edge}. */
    private record Target(int photo, StepMark mark, Optional<ClockEdge> edge) {
    }

    /**
     * Goes back to the end of the previous time with events, clock edge or falling edge (spec §3.1, §4.4), or to
     * the oldest saved position when none is kept; empty when nothing earlier is kept, or for an edge without a clock
     * that shows its edges. The engine is left there with no pause waiting, the head remembered so going forward
     * replays the logged inputs, and the waveforms not recording what they already hold. {@code count} rewinds in a
     * row are one: it lands where the last of them would, re-simulating once (a held F4's repeats that queued up).
     */
    Optional<RewindResult> rewind(RewindKind kind, int count) {
        StepMark cursor = cursor();
        List<PinState> clocks = kind == RewindKind.EVENT ? List.of() : engine.clocksShowingEdges();
        if (!canGoBack(kind, cursor, clocks)) {
            return Optional.empty();
        }
        Map<String, Value> before = engine.netValuesById();
        StepMark newest = head != null ? head : cursor;
        long eventLimit = scheduler.eventLimit();
        Target target = rebuildOrRestore(kind, count, cursor, clocks, newest, eventLimit);
        settleAt(target, newest, eventLimit);
        StepResult step = new StepResult(cursor.position().time(), scheduler.now(), changedSince(before),
                scheduler.nextEventTime(), target.edge());
        return Optional.of(new RewindResult(cursor.position(), target.mark().position(), step));
    }

    /** Whether something earlier than {@code cursor} is kept, and for the clock kinds whether a clock shows edges. */
    private boolean canGoBack(RewindKind kind, StepMark cursor, List<PinState> clocks) {
        return (kind == RewindKind.EVENT || !clocks.isEmpty()) && history.oldestMark().compareTo(cursor) < 0;
    }

    /**
     * Rebuilds the engine at the target of {@code kind} before {@code cursor} (the oldest saved position when there is
     * none), the waveforms not recording up to {@code newest}; a failure on the way puts the engine back as it was.
     */
    private Target rebuildOrRestore(RewindKind kind, int count, StepMark cursor, List<PinState> clocks,
                                    StepMark newest, long eventLimit) {
        EngineState start = engine.saveState();
        long sequenceBefore = replaySequence;
        engine.recorder().setHorizon(newest.position());
        rebuilding = true;
        try {
            Target target = findTarget(kind, count, cursor, clocks)
                    .orElse(new Target(0, history.oldestMark(), Optional.empty()));
            rebuild(target);
            return target;
        } catch (RuntimeException exception) {
            replaySequence = sequenceBefore;
            restoreAfterAFailure(start, eventLimit);
            throw exception;
        } finally {
            rebuilding = false;
            replayEnd = Long.MAX_VALUE;
        }
    }

    /** Leaves the rebuilt engine at {@code target}: behind {@code newest}, with no pause waiting and its limit back. */
    private void settleAt(Target target, StepMark newest, long eventLimit) {
        head = newest;
        history.holdBack(target.mark());
        replaySequence = target.mark().inputSequence();
        engine.takePauseRequest();
        scheduler.restoreEventLimit(eventLimit);
        scheduler.watch(this, nextMark());
    }

    private void restoreAfterAFailure(EngineState start, long eventLimit) {
        rebuilding = false;
        replayEnd = Long.MAX_VALUE;
        engine.restoreState(start);
        scheduler.restoreEventLimit(eventLimit);
        if (head == null) {
            engine.recorder().clearHorizon();
        }
        scheduler.watch(this, nextMark());
    }

    /**
     * The {@code count}-th newest step end before {@code cursor} that {@code kind} stops at, scanning photo after photo
     * backwards; empty when fewer are kept.
     */
    private Optional<Target> findTarget(RewindKind kind, int count, StepMark cursor, List<PinState> clocks) {
        int photo = history.newestPhotoBefore(cursor);
        if (photo < 0) {
            return Optional.empty();
        }
        int missing = count;
        Deque<Target> found = scan(photo, cursor, kind, clocks, missing);
        while (found.size() < missing && photo > 0) {
            missing -= found.size();
            // the older segment ends at the next photo, which may itself be a step end (before its inputs)
            StepMark next = history.photoMark(photo);
            photo--;
            found = scan(photo, new StepMark(next.position(), next.inputSequence() + 1, next.timesRun()), kind, clocks,
                    missing);
        }
        return found.size() == missing ? Optional.of(found.getFirst()) : Optional.empty();
    }

    /**
     * Re-simulates from photo {@code photo} event by event, and input by input, up to {@code end} (excluded), noting
     * every end of a time (no event left at that time: after its last event, before the inputs applied there, and
     * again after them) and the clock edge it made; returns the last {@code wanted} ones {@code kind} stops at, oldest
     * first (fewer when the segment has fewer).
     */
    private Deque<Target> scan(int photo, StepMark end, RewindKind kind, List<PinState> clocks, int wanted) {
        restorePhoto(photo, end);
        List<Value> previousClocks = drivenBy(clocks);
        Deque<Target> last = new ArrayDeque<>(Math.min(wanted, MAXIMUM_INITIAL_CAPACITY));
        while (stepTowards(end)) {
            if (!scheduler.quiet()) {
                continue;
            }
            StepMark candidate = new StepMark(position(), replaySequence, scheduler.timesRun());
            if (candidate.compareTo(end) >= 0) {
                break;
            }
            Optional<ClockEdge> edge = SimulationEngine.edgeSince(previousClocks, clocks);
            previousClocks = drivenBy(clocks);
            if (stopsAt(kind, edge)) {
                if (last.size() == wanted) {
                    last.removeFirst();
                }
                last.addLast(new Target(photo, candidate, edge));
            }
        }
        return last;
    }

    private static boolean stopsAt(RewindKind kind, Optional<ClockEdge> edge) {
        return switch (kind) {
            case EVENT -> true;
            case CLOCK_EDGE -> edge.isPresent() && ClockEdgeMode.ANY.stopsAt(edge.get());
            case CLOCK_CYCLE -> edge.isPresent() && ClockEdgeMode.FALLING.stopsAt(edge.get());
        };
    }

    private static List<Value> drivenBy(List<PinState> clocks) {
        return clocks.stream().map(clock -> clock.driven).toList();
    }

    /** Restores photo {@code photo}, unlimited, replaying from there only the inputs before {@code end}. */
    private void restorePhoto(int photo, StepMark end) {
        engine.restoreState(history.photoState(photo));
        scheduler.unlimitEvents();
        replaySequence = history.photoMark(photo).inputSequence();
        replayEnd = end.inputSequence();
        scheduler.watch(this, nextMark());
    }

    /**
     * One move of a rebuilding towards {@code end}: the logged inputs due at this event count (before {@code end}) of
     * the first time among them, if any, else one event if {@code end} is further on (an input's own zero-delay events
     * run inside it, as they did). One time per move: when every event runs inside an input, the inputs of the next
     * time are due at the count the previous ones left, and replaying them all at once would skip every time between.
     *
     * @return false once there is nothing left to do before {@code end}
     */
    private boolean stepTowards(StepMark end) {
        Optional<LoggedInput> next = inputToReplay();
        if (next.isPresent() && next.get().eventsRun() == scheduler.eventsRun()) {
            return replayDueInputs(next.get().time()) > 0;
        }
        return scheduler.eventsRun() < end.eventsRun() && scheduler.runEvents(1) == 1;
    }

    /** Puts the engine exactly at {@code target}: its photo restored, then re-simulated up to it. */
    private void rebuild(Target target) {
        StepMark mark = target.mark();
        restorePhoto(target.photo(), mark);
        boolean moving = true;
        while (moving) {
            moving = stepTowards(mark);
        }
        if (scheduler.eventsRun() != mark.eventsRun() || replaySequence != mark.inputSequence()) {
            throw new IllegalStateException("the rebuilding stopped at " + scheduler.eventsRun() + " events, not at "
                    + mark + ": the simulation did not repeat itself");
        }
        scheduler.moveTimeTo(mark.position().time());
    }

    /** The nets (with their aliases) whose value differs from {@code before}. */
    private Set<String> changedSince(Map<String, Value> before) {
        Set<String> changed = new LinkedHashSet<>();
        engine.netValuesById().forEach((id, value) -> {
            if (!value.equals(before.get(id))) {
                changed.add(id);
            }
        });
        return changed;
    }
}
