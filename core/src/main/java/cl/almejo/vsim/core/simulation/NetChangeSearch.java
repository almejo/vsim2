package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.simulation.NetChangeReport.Outcome;
import cl.almejo.vsim.core.value.Value;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * «Hasta que cambie un cable» on one engine (spec 2026-12-16-hasta-que-cambie-un-cable-design §4.1): at most one search
 * going on, advanced a little at a time and ended with a {@link NetChangeReport}. Forward the engine runs instant by
 * instant and stays where the search got, whatever ended it. Backward it re-simulates the saved history
 * ({@link PreviousNetChange}) and, unless it finds a change, ends exactly where it began; between two advances it is
 * then {@linkplain #inThePast() in the past} and nothing may read it but through {@link #readingTheStart}. Simulation
 * thread only.
 */
final class NetChangeSearch {

    private final SimulationEngine engine;
    private final int maximumInstants;
    private long sequence;
    /** What is being looked for; null while no search goes on. */
    private NetChangeRequest request;
    /** The way back; null while looking forward. */
    private PreviousNetChange wayBack;
    private long fromTime;
    private long fromEvents;
    private long fromInputs;
    /** Forward: the net's value where it was last looked at. */
    private Value known;
    /** Forward: the events an instant may run. */
    private int maximumEventsPerInstant;
    /** Forward: the instants run so far. */
    private int instants;
    /** Forward: the nets that changed at the last instant run. */
    private Set<String> lastChanged = Set.of();
    private NetChangeReport latestReport;
    private StepResult step;

    NetChangeSearch(SimulationEngine engine) {
        this(engine, SimulationEngine.CLOCK_EDGE_TIME_BUDGET);
    }

    /** {@code maximumInstants}: how many instants a search forward runs at most, smaller in tests. */
    NetChangeSearch(SimulationEngine engine, int maximumInstants) {
        this.engine = engine;
        this.maximumInstants = maximumInstants;
    }

    /** Starts looking from where the engine is, as the user's steps do ({@link SimulationEngine#STEP_EVENT_BUDGET}). */
    boolean start(NetChangeRequest wanted) {
        return start(wanted, SimulationEngine.STEP_EVENT_BUDGET);
    }

    /**
     * Starts looking for {@code wanted}; nothing moves until {@link #advance}. False, and nothing started, while
     * another one goes on or when {@link #canStart} says no.
     *
     * @param maximumEvents the events one instant may run going forward (more are a zero-delay loop)
     */
    boolean start(NetChangeRequest wanted, int maximumEvents) {
        if (going() || !canStart(wanted)) {
            return false;
        }
        request = wanted;
        fromTime = engine.now();
        fromEvents = engine.eventsRun();
        fromInputs = engine.historyInputsApplied();
        known = engine.netValue(wanted.netId());
        maximumEventsPerInstant = maximumEvents;
        instants = 0;
        lastChanged = Set.of();
        step = null;
        wayBack = wanted.backward()
                ? new PreviousNetChange(engine, engine.engineHistory().orElseThrow(), wanted.netId()) : null;
        return true;
    }

    /** Whether the net is in the circuit and, to look back, the history is on. */
    boolean canStart(NetChangeRequest wanted) {
        return engine.hasNet(wanted.netId()) && (!wanted.backward() || engine.engineHistory().isPresent());
    }

    boolean going() {
        return request != null;
    }

    /** Whether the engine is somewhere in the past, where the simulation does not stand. */
    boolean inThePast() {
        return wayBack != null;
    }

    /** The search going on and the time it has got to; only while one goes on. */
    NetChangeProgress progress() {
        return new NetChangeProgress(request, inThePast() ? wayBack.time() : engine.now());
    }

    /**
     * Goes on while {@code timeLeft}, one move at least; true once it ended. When this throws the search still goes on:
     * {@link #stop} or {@link #abandon} it.
     */
    boolean advance(BooleanSupplier timeLeft) {
        if (!inThePast()) {
            return advanceForward(timeLeft);
        }
        if (!wayBack.advance(timeLeft)) {
            return false;
        }
        endBackward();
        return true;
    }

    private boolean advanceForward(BooleanSupplier timeLeft) {
        while (going()) {
            if (!engine.hasNextInstant()) {
                endForward(Outcome.STABLE);
            } else if (instants >= maximumInstants) {
                endForward(Outcome.LIMIT);
            } else {
                runAnInstant();
                if (going() && !timeLeft.getAsBoolean()) {
                    return false;
                }
            }
        }
        return true;
    }

    private void runAnInstant() {
        instants++;
        lastChanged = engine.advanceToNextInstant(maximumEventsPerInstant).changedNets();
        if (changed()) {
            endForward(Outcome.FOUND);
        } else if (engine.pendingPause().isPresent()) {
            endForward(Outcome.PAUSED);
        }
    }

    private boolean changed() {
        return !engine.netValue(request.netId()).equals(known);
    }

    /**
     * Looking forward, an input was applied between two advances and changed {@code changedNets} (empty when nobody
     * knows which): when the net is among what it changed, the search ends there.
     */
    void lookAgain(Set<String> changedNets) {
        if (going() && !inThePast() && changed()) {
            lastChanged = new LinkedHashSet<>(changedNets);
            lastChanged.add(request.netId());
            endForward(Outcome.FOUND);
        }
    }

    /** A part asked for a pause between two advances: looking forward, the search ends there. */
    void pausedByAPart() {
        if (going() && !inThePast()) {
            endForward(Outcome.PAUSED);
        }
    }

    /** Stops the search, if any: forward it stays where it got, backward it goes back where it began. */
    void stop() {
        if (inThePast()) {
            wayBack.putBack();
            endAt(Outcome.STOPPED, engine.now());
        } else if (going()) {
            endForward(Outcome.STOPPED);
        }
    }

    /**
     * Something failed, which is said by itself: the search, if any, ends without a report. Backward the engine is put
     * back where it began, forward {@link #step} tells what it did.
     */
    void abandon() {
        if (inThePast()) {
            wayBack.putBack();
        } else if (going()) {
            step = movement().orElse(null);
        }
        request = null;
        wayBack = null;
    }

    /** Ends where the engine is; a change nobody looked at yet counts, whatever ended it. */
    private void endForward(Outcome outcome) {
        step = movement().orElse(null);
        if (changed()) {
            end(Outcome.FOUND, known, engine.netValue(request.netId()), engine.now());
        } else {
            endAt(outcome, engine.now());
        }
    }

    /** From where it began to where the engine is, with what changed at the last instant; empty when it is there. */
    private Optional<StepResult> movement() {
        boolean moved = engine.now() != fromTime || engine.eventsRun() != fromEvents
                || engine.historyInputsApplied() != fromInputs;
        return moved ? Optional.of(new StepResult(fromTime, engine.now(), lastChanged, engine.nextEventTime()))
                : Optional.empty();
    }

    private void endBackward() {
        Optional<PreviousNetChange.Values> found = wayBack.found();
        if (found.isEmpty()) {
            wayBack.putBack();
            endAt(Outcome.NOTHING_EARLIER, engine.historySummary().oldest().orElseThrow().time());
            return;
        }
        Set<String> changedNets = wayBack.land();
        step = new StepResult(fromTime, engine.now(), changedNets, engine.nextEventTime());
        end(Outcome.FOUND, found.get().before(), found.get().after(), engine.now());
    }

    /** Ends with no change: both values are the net's where the engine is. */
    private void endAt(Outcome outcome, long time) {
        Value value = engine.netValue(request.netId());
        end(outcome, value, value, time);
    }

    private void end(Outcome outcome, Value before, Value after, long time) {
        sequence++;
        latestReport = new NetChangeReport(sequence, request, outcome, before, after, time);
        request = null;
        wayBack = null;
    }

    /** What {@code reading} answers of the engine where the simulation stands, also while looking back. */
    <T> T readingTheStart(Supplier<T> reading) {
        return inThePast() ? wayBack.readingTheStart(reading) : reading.get();
    }

    /** How the last search ended; empty before the first. */
    Optional<NetChangeReport> latestReport() {
        return Optional.ofNullable(latestReport);
    }

    /** What the search that ended last did to the simulation, as one step; empty when it did not move. */
    Optional<StepResult> step() {
        return Optional.ofNullable(step);
    }
}
