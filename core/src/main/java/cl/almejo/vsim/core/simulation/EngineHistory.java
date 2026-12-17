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
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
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
    /** The states kept while going from one time to another ({@link #goToTime}), until they are released. */
    private final KeptStates kept = new KeptStates(this);
    private int eventsPerPhoto;
    /** The newest position reached, while the engine is behind it after a rewind; null when it is at the head. */
    private StepMark head;
    /** The sequence of the next logged input to replay while behind the head or while rebuilding. */
    private long replaySequence;
    /** While rebuilding: replay only the inputs before this sequence; {@code Long.MAX_VALUE} going forward. */
    private long replayEnd = Long.MAX_VALUE;
    /** True while a rewind rebuilds a state: no photo, no pause, nothing recorded (spec §4.4). */
    private boolean rebuilding;
    /** True while a time is repeated going forward without the inputs given once it was over ({@link #apart}). */
    private boolean inputsWait;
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
        forgetStatesOfDroppedPhotos();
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
        kept.clear();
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
        StepMark newest = newest();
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
     * Discards the future left behind by a rewind, for a new input (spec §4.5); nothing happens at the head. An input
     * known to change nothing, live values handed back as they are, never comes here: the future stays.
     */
    void makeWayForAnInput() {
        if (head != null) {
            discardTheFuture();
        }
    }

    /**
     * The push buttons pressed now whose release is logged in the future left behind: without that future nobody would
     * let them go. A press whose release never came (a hand still on it, the AI's) is not among them.
     */
    Set<String> buttonsReleasedLater() {
        Set<String> buttons = new LinkedHashSet<>();
        if (head == null) {
            return buttons;
        }
        for (long sequence = replaySequence; sequence < history.nextInputSequence(); sequence++) {
            if (history.input(sequence).map(LoggedInput::input).orElseThrow() instanceof SimulationInput.SetInput set
                    && SimulationEngine.isReleased(set.value()) && engine.isPressedButton(set.componentId())) {
                buttons.add(set.componentId());
            }
        }
        return buttons;
    }

    /**
     * Applies a user's input with {@code effect}, at the head ({@link #makeWayForAnInput}), and logs it (spec §3.2). A
     * refused one (the effect throws) is not logged. An input cut short by an event budget is logged: it changed the
     * engine, and its remaining events run later either way.
     */
    InputResult applyLogged(SimulationInput input, Supplier<InputResult> effect) {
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

    /**
     * After the last event and before the newest time ({@link #goToTime}) nothing that happened is lost, only time in
     * which nothing did: nobody is told.
     */
    private void discardTheFuture() {
        boolean somethingLost = cursor().compareTo(head) < 0;
        history.discardAfter(cursor());
        history.releaseHold();
        kept.clear();
        head = null;
        engine.discardRecordedFuture();
        if (somethingLost) {
            engine.noteFutureDiscarded();
        }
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
            arriveAtTheHead();
        }
        if (head == null && applyingInputs == 0 && scheduler.eventsRun() >= photoMark() && scheduler.quiet()) {
            history.record(engine.saveState(), cursor());
            forgetStatesOfDroppedPhotos();
        }
        return nextMark();
    }

    /** The engine is at the newest position again: nothing is left to repeat, what comes next is new and recorded. */
    private void arriveAtTheHead() {
        head = null;
        history.releaseHold();
        forgetStatesOfDroppedPhotos();
        engine.recorder().clearHorizon();
    }

    private void forgetStatesOfDroppedPhotos() {
        kept.forgetBefore(history.oldestMark());
    }

    /**
     * Applies the logged inputs due at the current event count whose time has come by {@code until}.
     *
     * @return how many it applied
     */
    private int replayDueInputs(long until) {
        if (head == null && !rebuilding || inputsWait && scheduler.quiet()) {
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

    /** The logged input due at this very event count, before any other event runs. */
    private Optional<LoggedInput> inputDueNow() {
        return inputToReplay().filter(input -> input.eventsRun() == scheduler.eventsRun());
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
        if (!rebuilding) {
            engine.noteReplayedForward(input.input().componentId());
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

    /** Where a re-simulation stands now. */
    private StepMark rebuiltMark() {
        return new StepMark(position(), replaySequence, scheduler.timesRun());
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
        Place start = here();
        Target target = silently(start, () -> findTarget(kind, count, cursor, clocks))
                .orElseGet(() -> new Target(0, history.oldestMark(), Optional.empty()));
        landOn(target.mark(), photo(target.photo()), start);
        StepResult step = new StepResult(cursor.position().time(), scheduler.now(),
                changedNets(before, engine.netValuesById()), scheduler.nextEventTime(), target.edge());
        return Optional.of(new RewindResult(cursor.position(), target.mark().position(), step));
    }

    /** Whether something earlier than {@code cursor} is kept, and for the clock kinds whether a clock shows edges. */
    private boolean canGoBack(RewindKind kind, StepMark cursor, List<PinState> clocks) {
        return (kind == RewindKind.EVENT || !clocks.isEmpty()) && history.oldestMark().compareTo(cursor) < 0;
    }

    /** The newest position reached: the head after a rewind, else where the engine is. */
    private StepMark newest() {
        return head != null ? head : cursor();
    }

    /** Where the engine is, whole, to put it back there if what re-simulates from here fails. */
    record Place(StepMark cursor, StepMark newest, boolean atHead, EngineState state, long replaySequence,
                 long eventLimit) {
    }

    Place here() {
        return new Place(cursor(), newest(), head == null, engine.saveState(), replaySequence, scheduler.eventLimit());
    }

    /**
     * Runs {@code work}, which re-simulates silently from saved states, the waveforms not recording up to the newest
     * position; a failure on the way puts the engine back at {@code start}.
     */
    private <T> T silently(Place start, Supplier<T> work) {
        engine.recorder().setHorizon(start.newest().position());
        rebuilding = true;
        try {
            return work.get();
        } catch (RuntimeException exception) {
            putBack(start);
            throw exception;
        } finally {
            rebuilding = false;
            replayEnd = Long.MAX_VALUE;
        }
    }

    /** {@link #silently(Place, Supplier)} for work that answers nothing. */
    private void silently(Place start, Runnable work) {
        silently(start, () -> {
            work.run();
            return Optional.empty();
        });
    }

    /** Leaves the rebuilt engine at {@code mark}, the newest position or behind it, with no trace of the way there. */
    private void settleAt(StepMark mark, Place start) {
        replaySequence = mark.inputSequence();
        if (mark.equals(start.newest())) {
            arriveAtTheHead();
        } else {
            head = start.newest();
            history.holdBack(mark);
        }
        engine.takePauseRequest();
        engine.forgetRecentAccesses();
        scheduler.restoreEventLimit(start.eventLimit());
        scheduler.watch(this, nextMark());
    }

    /** Puts the engine back exactly at {@code start}, as if nothing had been re-simulated since. */
    void putBack(Place start) {
        rebuilding = false;
        replayEnd = Long.MAX_VALUE;
        replaySequence = start.replaySequence();
        head = start.atHead() ? null : start.newest();
        engine.restoreState(start.state());
        engine.forgetRecentAccesses();
        scheduler.restoreEventLimit(start.eventLimit());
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
            found = scan(photo - 1, justAfter(history.photoMark(photo)), kind, clocks, missing);
            photo--;
        }
        return found.size() == missing ? Optional.of(found.getFirst()) : Optional.empty();
    }

    /**
     * The end (excluded) of a span that still holds {@code mark}: a photo may itself be a step end (before its inputs),
     * and it is the span before it that shows it.
     */
    static StepMark justAfter(StepMark mark) {
        return new StepMark(mark.position(), mark.inputSequence() + 1, mark.timesRun());
    }

    /** Hears every end of a time a re-simulation passes, with the clock edge it made. */
    @FunctionalInterface
    private interface StepEndListener {
        void stepEnd(StepMark mark, Optional<ClockEdge> edge);
    }

    /**
     * Re-simulates from photo {@code photo} up to {@code end} (excluded) and returns the last {@code wanted} step ends
     * {@code kind} stops at, oldest first (fewer when the segment has fewer).
     */
    private Deque<Target> scan(int photo, StepMark end, RewindKind kind, List<PinState> clocks, int wanted) {
        Deque<Target> last = new ArrayDeque<>(Math.min(wanted, MAXIMUM_INITIAL_CAPACITY));
        restore(photo(photo), end);
        new Walk(end, clocks, (mark, edge) -> {
            if (stopsAt(kind, edge)) {
                addToTheLast(wanted, last, new Target(photo, mark, edge));
            }
        }).advance(() -> true);
        return last;
    }

    private static void addToTheLast(int wanted, Deque<Target> last, Target target) {
        if (last.size() == wanted) {
            last.removeFirst();
        }
        last.addLast(target);
    }

    /**
     * A silent re-simulation from where a restored state left the engine, event by event and input by input, up to
     * {@code end} (excluded), telling {@code listener} every end of a time (no event left at that time: after its last
     * event, before the inputs applied there, and again after them) and the clock edge it made. It may be advanced a
     * little at a time, as long as nothing else moves the engine meanwhile.
     */
    final class Walk {

        /** Between two step ends, the moves made before asking again whether to go on. */
        private static final int MOVES_PER_LOOK = 16;

        private final StepMark end;
        private final List<PinState> clocks;
        private final StepEndListener listener;
        private List<Value> previousClocks;

        private Walk(StepMark end, List<PinState> clocks, StepEndListener listener) {
            this.end = end;
            this.clocks = clocks;
            this.listener = listener;
            this.previousClocks = drivenBy(clocks);
        }

        /** Goes on while {@code goOn} says so (asked at every step end too); true once the end is reached. */
        private boolean advance(BooleanSupplier goOn) {
            replayEnd = end.inputSequence();
            scheduler.setWatchMark(nextMark());
            int moves = 0;
            while (stepTowards(end)) {
                boolean quiet = scheduler.quiet();
                if (quiet && !tellStepEnd()) {
                    return true;
                }
                moves++;
                if ((quiet || moves % MOVES_PER_LOOK == 0) && !goOn.getAsBoolean()) {
                    return false;
                }
            }
            return true;
        }

        /** Tells where the engine stands; false when that is already at the end. */
        private boolean tellStepEnd() {
            StepMark mark = rebuiltMark();
            if (mark.compareTo(end) >= 0) {
                return false;
            }
            Optional<ClockEdge> edge = SimulationEngine.edgeSince(previousClocks, clocks);
            previousClocks = drivenBy(clocks);
            listener.stepEnd(mark, edge);
            return true;
        }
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

    /** Photo {@code index} of the history as a whole state (0 is the oldest). */
    Checkpoint photo(int index) {
        return new Checkpoint(history.photoMark(index), history.photoState(index));
    }

    /** Restores {@code from}, unlimited, replaying from there only the inputs before {@code end}. */
    private void restore(Checkpoint from, StepMark end) {
        engine.restoreState(from.state());
        scheduler.unlimitEvents();
        replaySequence = from.mark().inputSequence();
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
        Optional<LoggedInput> next = inputDueNow();
        if (next.isPresent()) {
            return replayDueInputs(next.get().time()) > 0;
        }
        return scheduler.eventsRun() < end.eventsRun() && scheduler.runEvents(1) == 1;
    }

    /** Puts the engine exactly at {@code mark}: {@code from}, a state before it, restored and re-simulated up to it. */
    private void rebuild(StepMark mark, Checkpoint from) {
        restore(from, mark);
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

    /** The nets (with their aliases) whose value in {@code after} differs from {@code before}. */
    static Set<String> changedNets(Map<String, Value> before, Map<String, Value> after) {
        Set<String> changed = new LinkedHashSet<>();
        after.forEach((id, value) -> {
            if (!value.equals(before.get(id))) {
                changed.add(id);
            }
        });
        return changed;
    }

    // ---- going to a time

    /**
     * Goes to {@code time}, limited to the oldest and the newest saved ones: the engine ends as it was once everything
     * that happened by then had (every event and input of that time too), now at that time even between two events. At
     * the newest time it is at the newest position itself, with no future.
     *
     * @return where it ended
     */
    Position goToTime(long time) {
        Place start = here();
        long newestTime = start.newest().position().time();
        long target = Math.min(newestTime, Math.max(history.oldestMark().position().time(), time));
        Checkpoint from = kept.startFor(target, start);
        if (target == newestTime) {
            landOn(start.newest(), from, start);
        } else {
            Checkpoint last = silently(start, () -> lastBy(target, from, start.newest()));
            landOn(last.mark(), last, start);
            scheduler.moveTimeTo(target);
        }
        return position();
    }

    /** Re-simulates from {@code from} all that happened by {@code time}, before {@code newest}: where it ends. */
    private Checkpoint lastBy(long time, Checkpoint from, StepMark newest) {
        restore(from, newest);
        boolean moving = true;
        while (moving) {
            moving = nextMoveTime() <= time && stepTowards(newest);
        }
        return checkpoint(rebuiltMark());
    }

    /** The time of what {@link #stepTowards} does next: the input due at this event count, else the next event. */
    private long nextMoveTime() {
        return nextMove().orElse(Long.MAX_VALUE);
    }

    private OptionalLong nextMove() {
        return inputDueNow().map(input -> OptionalLong.of(input.time())).orElseGet(scheduler::nextEventTime);
    }

    // ---- going forward instant by instant

    /**
     * The time of the next instant going forward, as {@link Walk} tells them: behind the newest position the logged
     * inputs given at a time once its events were over are an instant of their own, also when no event is left. Empty
     * when nothing is left to happen.
     */
    OptionalLong nextInstantTime() {
        return head == null ? scheduler.nextEventTime() : nextMove();
    }

    /**
     * Runs {@code instant}, which runs the engine on to {@link #nextInstantTime()}: the events of that time only, or
     * only the inputs given then, so what each of them changed can be told apart.
     */
    void apart(Runnable instant) {
        inputsWait = head != null && inputDueNow().isEmpty();
        try {
            instant.run();
        } finally {
            inputsWait = false;
        }
    }

    KeptStates keptStates() {
        return kept;
    }

    /** The index of the newest photo taken at or before {@code time}; the oldest one (0) when all are later. */
    int newestPhotoAt(long time) {
        int index = history.photoCount() - 1;
        while (index > 0 && history.photoMark(index).position().time() > time) {
            index--;
        }
        return index;
    }

    StepMark photoMark(int index) {
        return history.photoMark(index);
    }

    /** Where what follows photo {@code photo} ends: at the next one, or at the newest position {@code start} knew. */
    StepMark endOfSpan(int photo, Place start) {
        return photo + 1 < history.photoCount() ? history.photoMark(photo + 1) : start.newest();
    }

    // ---- playing backward

    /** An engine state to re-simulate from: a photo of the history, or one kept between two of them. */
    record Checkpoint(StepMark mark, EngineState state, long estimatedBytes) {

        Checkpoint(StepMark mark, EngineState state) {
            this(mark, state, state.estimatedBytes());
        }
    }

    /** The engine where a re-simulation stands now, at {@code mark}. */
    Checkpoint checkpoint(StepMark mark) {
        return new Checkpoint(mark, engine.saveState());
    }

    int photoCount() {
        return history.photoCount();
    }

    /** The index of the newest photo before {@code mark}; -1 when there is none. */
    int newestPhotoBefore(StepMark mark) {
        return history.newestPhotoBefore(mark);
    }

    Checkpoint newestPhoto() {
        return photo(history.photoCount() - 1);
    }

    /** Photo {@code index}, rebuilt from {@code next}, the one after it (one by one, each costs the same). */
    Checkpoint olderPhoto(int index, Checkpoint next) {
        return new Checkpoint(history.photoMark(index), history.olderPhotoState(index, next.state()));
    }

    boolean isOldest(StepMark mark) {
        return history.oldestMark().equals(mark);
    }

    /**
     * Restores {@code from} to re-simulate up to {@code end} (excluded) with {@link #resume}, silently (no pause,
     * nothing recorded), telling {@code atStepEnd} every end of a time after it. A failure, here or there, puts the
     * engine back at {@code start}; until {@link #landOn} or {@link #putBack} nothing else may use the engine.
     */
    Walk walkFrom(Checkpoint from, StepMark end, Place start, Consumer<StepMark> atStepEnd) {
        return silently(start, () -> {
            restore(from, end);
            return new Walk(end, List.of(), (mark, edge) -> atStepEnd.accept(mark));
        });
    }

    /** Goes on with {@code walk} while {@code timeLeft}; true once it reached its end. */
    boolean resume(Walk walk, Place start, BooleanSupplier timeLeft) {
        return silently(start, () -> walk.advance(timeLeft));
    }

    /**
     * What {@code reading} answers with the engine exactly at {@code mark}, re-simulated from {@code from} as in
     * {@link #landOn}; then the engine is put back where it was, in the middle of a walk or not, as if nobody had read
     * it.
     */
    <T> T readAt(StepMark mark, Checkpoint from, Place start, Supplier<T> reading) {
        Place interrupted = here();
        silently(start, () -> rebuild(mark, from));
        return readThenPutBack(reading, interrupted);
    }

    /** {@link #readAt} where the playback that started at {@code start} began. */
    <T> T readAtStart(Place start, Supplier<T> reading) {
        Place interrupted = here();
        putBack(start);
        return readThenPutBack(reading, interrupted);
    }

    private <T> T readThenPutBack(Supplier<T> reading, Place interrupted) {
        try {
            return reading.get();
        } finally {
            putBack(interrupted);
        }
    }

    /**
     * Puts the engine exactly at {@code mark}, an instant a playback that has ended since showed: at {@code start},
     * where it began, as if it had never played, or behind the newest position, as after a rewind there.
     */
    void goBackTo(StepMark mark, Place start) {
        if (mark.equals(start.cursor())) {
            putBack(start);
        } else if (!mark.equals(cursor())) {
            landOn(mark, photo(history.newestPhotoBefore(justAfter(mark))), start);
        }
    }

    /**
     * The one landing of every way of moving in the saved history: puts the engine exactly at {@code mark}, a position
     * it was at between the oldest and the newest ones, backward or forward from where it is. Silent: no pause asked,
     * nothing recorded twice, nothing published; it may be called after a scan that left the engine anywhere.
     * <ul>
     * <li>Behind the newest position, going forward repeats the future and an input discards it, as after a rewind.
     * <li>At the newest position itself ({@code start.newest()}) it ends as if the engine had gone forward to it: no
     * future, the recording goes on. A mark with the same events and inputs but an earlier time is behind it, by that
     * time only.
     * <li>The engine's time is the mark's; nothing holds it there, the caller may move it on up to the next event.
     * <li>A failure on the way puts the engine back at {@code start}.
     * </ul>
     *
     * @param from  a state at or before {@code mark} in the same history, to re-simulate from
     * @param start where the engine was before anything moved it ({@link #here()}, taken before a scan)
     */
    void landOn(StepMark mark, Checkpoint from, Place start) {
        silently(start, () -> rebuild(mark, from));
        settleAt(mark, start);
    }
}
