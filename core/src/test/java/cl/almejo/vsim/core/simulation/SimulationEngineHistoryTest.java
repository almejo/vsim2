package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.simulation.history.EngineState;
import cl.almejo.vsim.core.simulation.history.HistoryClearReason;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.core.waveform.Trace;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The history of «volver atrás» in the engine (spec 2026-12-14-volver-atras-design §2–§4.8): where each rewind lands,
 * going forward again with the logged inputs, discarding the future, the memory limit and what clears the history.
 */
class SimulationEngineHistoryTest {

    private static final long LIMIT = 64L * 1024 * 1024;
    private static final ComponentTypeRegistry STANDARD = StandardComponentTypes.registry();

    private final SimulationEngine engine = new SimulationEngine();

    private static FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
        return new FlatComponent(id, STANDARD.require(typeId), parameters);
    }

    private static FlatPinRef pin(String componentId, int pinIndex) {
        return new FlatPinRef(componentId, pinIndex);
    }

    /** Clock k (3 low, 2 high) on the clock of a D flip-flop f whose D comes from switch s (at 0); Q on net q. */
    private static FlatCircuit clockAndFlipFlop(FlatComponent... extra) {
        List<FlatComponent> components = new ArrayList<>(List.of(
                part("k", StandardComponentTypes.CLOCK, Map.of("time-up", 2, "time-down", 3)),
                part("s", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "0")),
                part("f", StandardComponentTypes.FLIP_FLOP_DATA, Map.of())));
        components.addAll(List.of(extra));
        return new FlatCircuit(components, List.of(
                new FlatNet("clock", List.of(pin("k", 0), pin("f", 2)), 1, false),
                new FlatNet("d", List.of(pin("s", 0), pin("f", 0)), 1, false),
                new FlatNet("q", List.of(pin("f", 1)), 1, false)));
    }

    private void startWithHistory() {
        engine.update(clockAndFlipFlop());
        engine.setHistoryEnabled(true, LIMIT);
    }

    private Position position() {
        return new Position(engine.eventsRun(), engine.now());
    }

    private Value switchValue() {
        return ((VisibleState.SwitchState) engine.snapshot().componentState("s")).value();
    }

    private List<Position> forwardStops(Runnable step, int count) {
        List<Position> stops = new ArrayList<>(List.of(position()));
        for (int index = 0; index < count; index++) {
            step.run();
            engine.takePauseRequest();
            stops.add(position());
        }
        return stops;
    }

    private void assertRewindsVisit(RewindKind kind, List<Position> stops) {
        for (int index = stops.size() - 2; index >= 0; index--) {
            Optional<RewindResult> rewind = engine.rewind(kind);
            assertThat(rewind).as("rewind %d", index).isPresent();
            assertThat(rewind.get().to()).isEqualTo(stops.get(index));
            assertThat(position()).isEqualTo(stops.get(index));
        }
        assertThat(engine.rewind(kind)).as("nothing older").isEmpty();
        assertThat(engine.historySummary().canRewind()).isFalse();
    }

    @Test
    void eachEventRewindLandsWhereTheForwardStepHadStopped() {
        startWithHistory();
        List<Position> stops = forwardStops(engine::advanceToNextEvent, 9);

        assertRewindsVisit(RewindKind.EVENT, stops);
    }

    @Test
    void eachEdgeRewindLandsWhereTheForwardEdgeStepHadStopped() {
        startWithHistory();
        List<Position> stops = forwardStops(() -> engine.advanceToNextClockEdge(ClockEdgeMode.ANY), 6);

        assertRewindsVisit(RewindKind.CLOCK_EDGE, stops);
    }

    @Test
    void eachCycleRewindLandsWhereTheForwardCycleStepHadStopped() {
        startWithHistory();
        List<Position> stops = forwardStops(() -> engine.advanceToNextClockEdge(ClockEdgeMode.FALLING), 4);

        assertRewindsVisit(RewindKind.CLOCK_CYCLE, stops);
    }

    @Test
    void aRewindByCountLandsWhereThatManyRewindsInARowLandAcrossPhotos() {
        engine.setEventsPerPhoto(4); // many photos: the count crosses several of them
        startWithHistory();
        List<Position> stops = forwardStops(engine::advanceToNextEvent, 30);

        assertThat(engine.rewind(RewindKind.EVENT, 7).orElseThrow().to()).isEqualTo(stops.get(30 - 7));
        assertThat(position()).isEqualTo(stops.get(23));
        assertThat(engine.rewind(RewindKind.EVENT, 1).orElseThrow().to()).isEqualTo(stops.get(22));
        assertThat(engine.rewind(RewindKind.EVENT, 15).orElseThrow().to()).isEqualTo(stops.get(7));
        assertThat(engine.rewind(RewindKind.EVENT, 100).orElseThrow().to()).as("no further than the oldest")
                .isEqualTo(stops.getFirst());
        assertThat(engine.rewind(RewindKind.EVENT, 3)).isEmpty();
    }

    @Test
    void aCycleRewindByCountLandsWhereThatManyCycleRewindsLand() {
        engine.setEventsPerPhoto(4);
        startWithHistory();
        List<Position> stops = forwardStops(() -> engine.advanceToNextClockEdge(ClockEdgeMode.FALLING), 8);

        assertThat(engine.rewind(RewindKind.CLOCK_CYCLE, 3).orElseThrow().to()).isEqualTo(stops.get(5));
        assertThat(engine.rewind(RewindKind.CLOCK_CYCLE, 4).orElseThrow().to()).isEqualTo(stops.get(1));
    }

    @Test
    void anEdgeRewindAfterEventStepsSkipsTheTimesWithoutAnEdge() {
        // the AND gate follows the clock one unit later: a time without an edge after each edge
        engine.update(new FlatCircuit(List.of(
                part("k", StandardComponentTypes.CLOCK, Map.of("time-up", 2, "time-down", 3)),
                part("s", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "1")),
                part("g", StandardComponentTypes.AND, Map.of("delay", 1))), List.of(
                new FlatNet("clock", List.of(pin("k", 0), pin("g", 0)), 1, false),
                new FlatNet("d", List.of(pin("s", 0), pin("g", 1)), 1, false),
                new FlatNet("gated", List.of(pin("g", 2)), 1, false))));
        engine.setHistoryEnabled(true, LIMIT);
        engine.advanceToNextClockEdge(ClockEdgeMode.ANY);
        engine.advanceToNextClockEdge(ClockEdgeMode.ANY);
        Position secondEdge = position();
        StepResult followed = engine.advanceToNextEvent();
        assertThat(followed.changedNets()).containsExactly("gated");

        RewindResult rewind = engine.rewind(RewindKind.CLOCK_EDGE).orElseThrow();

        assertThat(rewind.to()).isEqualTo(secondEdge);
        assertThat(rewind.step().edge()).contains(ClockEdge.FALLING);
    }

    @Test
    void theRewindReportsTheNetsWhoseValueDiffersBetweenTheTwoPositions() {
        startWithHistory();
        engine.advance(9);
        SimulationSnapshot before = engine.snapshot();

        RewindResult rewind = engine.rewind(RewindKind.CLOCK_CYCLE).orElseThrow();

        SimulationSnapshot after = engine.snapshot();
        Set<String> differing = new HashSet<>();
        for (String net : before.netValues().keySet()) {
            if (!before.netValue(net).equals(after.netValue(net))) {
                differing.add(net);
            }
        }
        assertThat(rewind.step().changedNets()).containsExactlyInAnyOrderElementsOf(differing);
        assertThat(rewind.from().time()).isEqualTo(9);
        assertThat(rewind.step().fromTime()).isEqualTo(9);
        assertThat(rewind.step().time()).isEqualTo(engine.now());
    }

    @Test
    void goingForwardAfterARewindReplaysTheLoggedInputsAndReachesTheSameState() {
        startWithHistory();
        engine.advance(4);
        engine.interact("s");
        engine.advance(12);
        Position head = position();
        EngineState straight = engine.saveState();
        while (engine.now() >= 4) {
            engine.rewind(RewindKind.EVENT).orElseThrow();
        }
        assertThat(switchValue()).isEqualTo(Value.ZERO);
        assertThat(engine.historySummary().hasFuture()).isTrue();

        engine.advance(head.time() - engine.now());

        assertThat(position()).isEqualTo(head);
        assertThat(engine.saveState()).isEqualTo(straight);
        assertThat(engine.historySummary().hasFuture()).isFalse();
        assertThat(engine.takeFutureDiscarded()).isFalse();
    }

    @Test
    void aNewInputAfterARewindDiscardsTheFuture() {
        startWithHistory();
        engine.setProbes(Map.of("q", "q", "clock", "clock"));
        engine.advance(20);
        engine.rewind(RewindKind.CLOCK_CYCLE).orElseThrow();
        engine.rewind(RewindKind.CLOCK_CYCLE).orElseThrow();
        assertThat(engine.waveforms().headTime()).isEqualTo(20);

        engine.interact("s");

        assertThat(engine.takeFutureDiscarded()).isTrue();
        assertThat(engine.takeFutureDiscarded()).as("said once").isFalse();
        HistorySummary summary = engine.historySummary();
        assertThat(summary.hasFuture()).isFalse();
        assertThat(summary.head()).isEqualTo(summary.cursor());
        assertThat(engine.waveforms().headTime()).isEqualTo(engine.now());
        Trace clock = engine.waveforms().trace("clock").orElseThrow();
        assertThat(clock.lastTime().getAsLong()).isLessThanOrEqualTo(engine.now());
        engine.advance(30);
        assertThat(engine.waveforms().trace("clock").orElseThrow().lastTime().getAsLong()).isGreaterThan(20);
        assertThat(engine.waveforms().trace("q").orElseThrow().valueAt(engine.now())).contains(Value.ONE);
    }

    @Test
    void anUndoOfAClickAfterARewindIsAnInputThatDiscardsTheFuture() {
        startWithHistory();
        engine.advance(20);
        engine.rewind(RewindKind.EVENT).orElseThrow();
        engine.takeLiveValues(Map.of("s", Map.of(StandardComponentTypes.VALUE, "1")));

        assertThat(engine.takeFutureDiscarded()).isTrue();
        assertThat(engine.takeHistoryCleared()).isEmpty();
    }

    @Test
    void handingTheSameLiveValuesBackAfterARewindKeepsTheFuture() {
        startWithHistory();
        engine.advance(20);
        engine.rewind(RewindKind.EVENT).orElseThrow();

        engine.takeLiveValues(Map.of("s", Map.of(StandardComponentTypes.VALUE, "0")));

        assertThat(engine.takeFutureDiscarded()).isFalse();
        assertThat(engine.historySummary().hasFuture()).isTrue();
    }

    @Test
    void replayingOverRecordedTimeAppendsNothingAndTheWaveformsEqualTheStraightRun() {
        startWithHistory();
        engine.checkWaveformReplay(true);
        engine.setProbes(Map.of("q", "q", "clock", "clock", "d", "d"));
        engine.advance(6);
        engine.interact("s");
        engine.advance(24);
        Map<String, Trace> straight = engine.waveforms().traces();
        long time = engine.now();
        for (int rewinds = 0; rewinds < 5; rewinds++) {
            engine.rewind(RewindKind.EVENT).orElseThrow();
        }
        assertThat(engine.waveforms().time()).isLessThan(time);
        assertThat(engine.waveforms().headTime()).isEqualTo(time);

        engine.advance(time - engine.now());

        assertThat(engine.waveforms().traces()).isEqualTo(straight);
        assertThat(engine.waveforms().headTime()).isEqualTo(engine.waveforms().time());
    }

    @Test
    void reachingTheLimitDropsTheOldestStepsAndTheOldestPositionMovesOn() {
        engine.setEventsPerPhoto(4);
        engine.update(clockAndFlipFlop());
        long oneState = engine.saveState().estimatedBytes();
        engine.setHistoryEnabled(true, oneState * 6);
        engine.advance(200);

        HistorySummary summary = engine.historySummary();
        assertThat(summary.bytes()).isLessThanOrEqualTo(summary.limitBytes());
        Position oldest = summary.oldest().orElseThrow();
        assertThat(oldest.eventsRun()).isPositive();
        engine.advance(200);
        assertThat(engine.historySummary().oldest().orElseThrow().eventsRun()).isGreaterThan(oldest.eventsRun());

        engine.setHistoryEnabled(true, oneState * 2);
        assertThat(engine.historySummary().bytes()).isLessThanOrEqualTo(oneState * 2);
        assertThat(engine.historySummary().limitBytes()).isEqualTo(oneState * 2);
    }

    @Test
    void eachEngineKeepsItsOwnHistoryWithinItsOwnLimit() {
        SimulationEngine other = new SimulationEngine();
        for (SimulationEngine each : List.of(engine, other)) {
            each.setEventsPerPhoto(4);
            each.update(clockAndFlipFlop());
        }
        long oneState = engine.saveState().estimatedBytes();
        engine.setHistoryEnabled(true, oneState * 6);
        other.setHistoryEnabled(true, oneState * 6);
        other.advance(20);
        HistorySummary otherBefore = other.historySummary();

        engine.advance(400);

        assertThat(engine.historySummary().bytes()).isLessThanOrEqualTo(oneState * 6);
        assertThat(engine.historySummary().oldest().orElseThrow().eventsRun()).as("this one dropped its oldest")
                .isPositive();
        assertThat(other.historySummary()).as("the other one filling nothing and dropping nothing")
                .isEqualTo(otherBefore);
        other.advance(400);
        assertThat(other.historySummary().bytes()).isLessThanOrEqualTo(oneState * 6)
                .isGreaterThan(oneState * 3);
        engine.setHistoryEnabled(true, oneState * 2);
        assertThat(other.historySummary().limitBytes()).as("a limit is the engine's own").isEqualTo(oneState * 6);
    }

    /** Clock and flip-flop, photos every 4 events, a click on s at 10, run to 210, then rewound to before 10. */
    private EngineState rewoundBeforeAClickOfALongRun() {
        engine.setEventsPerPhoto(4);
        engine.update(clockAndFlipFlop());
        engine.setHistoryEnabled(true, LIMIT);
        engine.advance(10);
        engine.interact("s");
        engine.advance(200);
        EngineState straight = engine.saveState();
        while (engine.now() >= 10) {
            engine.rewind(RewindKind.EVENT).orElseThrow();
        }
        return straight;
    }

    @Test
    void aSmallerLimitWhileRewoundKeepsWhatGoingForwardNeeds() {
        long headTime = 210;
        EngineState straight = rewoundBeforeAClickOfALongRun();
        long oneState = straight.estimatedBytes();

        engine.setHistoryEnabled(true, oneState * 3);
        engine.advance(headTime - engine.now());

        assertThat(switchValue()).as("the click replayed").isEqualTo(Value.ONE);
        assertThat(engine.historySummary().hasFuture()).as("the head reached").isFalse();
        assertThat(engine.saveState()).isEqualTo(straight);
        engine.advance(40);
        assertThat(engine.historySummary().bytes()).as("the limit applies once past the head")
                .isLessThanOrEqualTo(oneState * 3);
    }

    @Test
    void aClickAfterASmallerLimitWhileRewoundDiscardsTheFuture() {
        EngineState straight = rewoundBeforeAClickOfALongRun();
        engine.setHistoryEnabled(true, straight.estimatedBytes() * 3);

        engine.interact("s");

        assertThat(engine.takeFutureDiscarded()).isTrue();
        assertThat(engine.historySummary().hasFuture()).isFalse();
        assertThat(switchValue()).isEqualTo(Value.ONE);
    }

    @Test
    void discardingTheFutureLeavesTheWaveformsWithTheNetsValuesAtTheCursorTime() {
        FlatCircuit withSecondSwitch = new FlatCircuit(List.of(
                part("k", StandardComponentTypes.CLOCK, Map.of("time-up", 2, "time-down", 3)),
                part("s", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "0")),
                part("t", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "0")),
                part("f", StandardComponentTypes.FLIP_FLOP_DATA, Map.of())), List.of(
                new FlatNet("clock", List.of(pin("k", 0), pin("f", 2)), 1, false),
                new FlatNet("d", List.of(pin("s", 0), pin("f", 0)), 1, false),
                new FlatNet("x", List.of(pin("t", 0)), 1, false),
                new FlatNet("q", List.of(pin("f", 1)), 1, false)));
        engine.update(withSecondSwitch);
        engine.setHistoryEnabled(true, LIMIT);
        engine.setProbes(Map.of("d", "d"));
        while (engine.now() < 3) {
            engine.advanceToNextEvent();
            engine.takePauseRequest();
        }
        long clickTime = engine.now();
        engine.interact("s"); // d: 0 -> 1 at clickTime
        engine.advance(10);
        while (switchValue().equals(Value.ONE)) {
            engine.rewind(RewindKind.EVENT).orElseThrow();
        }
        assertThat(engine.now()).isEqualTo(clickTime);

        engine.interact("t"); // a new input elsewhere discards the future

        assertThat(engine.takeFutureDiscarded()).isTrue();
        assertThat(engine.netValue("d")).isEqualTo(Value.ZERO);
        assertThat(engine.waveforms().trace("d").orElseThrow().valueAt(engine.now()))
                .as("the waveform agrees with the net at the cursor time").contains(Value.ZERO);
    }

    @Test
    void anotherPhotoIntervalAppliesToTheRunningHistoryFromItsNextPhoto() {
        engine.update(clockAndFlipFlop());
        engine.setHistoryEnabled(true, LIMIT);
        engine.advance(200);
        long onePhoto = engine.historySummary().bytes();
        Position oldest = engine.historySummary().oldest().orElseThrow();

        engine.setEventsPerPhoto(4);
        engine.advance(200);

        assertThat(engine.historySummary().bytes()).as("photos every 4 events now, nothing cleared")
                .isGreaterThan(onePhoto);
        assertThat(engine.historySummary().oldest()).contains(oldest);
        assertThatThrownBy(() -> engine.setEventsPerPhoto(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theSummaryCountsTheStepsAndKnowsWhereTheEngineIs() {
        startWithHistory();
        assertThat(engine.historySummary().canRewind()).isFalse();
        engine.advance(9);

        HistorySummary summary = engine.historySummary();

        assertThat(summary.enabled()).isTrue();
        assertThat(summary.steps()).isPositive();
        assertThat(summary.bytes()).isPositive();
        assertThat(summary.limitBytes()).isEqualTo(LIMIT);
        assertThat(summary.cursor()).contains(position());
        assertThat(summary.head()).contains(position());
        assertThat(summary.canRewind()).isTrue();
    }

    @Test
    void anUpdateThatChangesNothingTheSimulationSeesKeepsTheHistory() {
        startWithHistory();
        engine.advance(9);

        engine.update(clockAndFlipFlop());

        assertThat(engine.takeHistoryCleared()).isEmpty();
        assertThat(engine.historySummary().canRewind()).isTrue();
        assertThat(engine.rewind(RewindKind.EVENT)).isPresent();
    }

    @Test
    void anEditThatAddsAPartClearsTheHistoryAndRecordingStartsAgain() {
        startWithHistory();
        engine.advance(9);

        engine.update(clockAndFlipFlop(part("extra", StandardComponentTypes.SWITCH, Map.of())));

        assertThat(engine.takeHistoryCleared()).contains(HistoryClearReason.EDIT);
        assertThat(engine.takeHistoryCleared()).as("said once").isEmpty();
        assertThat(engine.historySummary().canRewind()).isFalse();
        assertThat(engine.historySummary().enabled()).isTrue();
        engine.advance(9);
        assertThat(engine.rewind(RewindKind.EVENT)).isPresent();
    }

    @Test
    void rewiringClearsTheHistory() {
        startWithHistory();
        engine.advance(9);

        engine.update(new FlatCircuit(clockAndFlipFlop().components(), List.of(
                new FlatNet("clock", List.of(pin("k", 0), pin("f", 2)), 1, false),
                new FlatNet("d", List.of(pin("s", 0)), 1, false),
                new FlatNet("q", List.of(pin("f", 1), pin("f", 0)), 1, false))));

        assertThat(engine.takeHistoryCleared()).contains(HistoryClearReason.EDIT);
    }

    @Test
    void changingAMemorysContentsClearsTheHistoryAsAMemoryEdit() {
        Map<String, Object> before = Map.of(MemoryTypes.WORDS, "16", MemoryTypes.CONTENTS, "@1 11");
        Map<String, Object> after = Map.of(MemoryTypes.WORDS, "16", MemoryTypes.CONTENTS, "@1 22");
        ComponentType ram = STANDARD.require(StandardComponentTypes.RAM);
        engine.update(clockAndFlipFlop(new FlatComponent("ram", ram.specializedFor(before), before)));
        engine.setHistoryEnabled(true, LIMIT);
        engine.advance(9);

        engine.update(clockAndFlipFlop(new FlatComponent("ram", ram.specializedFor(after), after)));

        assertThat(engine.takeHistoryCleared()).contains(HistoryClearReason.MEMORY_EDIT);
    }

    @Test
    void restartingClearsTheHistory() {
        startWithHistory();
        engine.advance(9);

        engine.restart(clockAndFlipFlop(), Map.of());

        assertThat(engine.takeHistoryCleared()).contains(HistoryClearReason.RESTART);
        assertThat(engine.historySummary().canRewind()).isFalse();
        engine.advance(9);
        assertThat(engine.rewind(RewindKind.EVENT)).isPresent();
    }

    @Test
    void turningTheHistoryOffClearsItAndRewindsNothing() {
        startWithHistory();
        engine.advance(9);

        engine.setHistoryEnabled(false, LIMIT);

        assertThat(engine.takeHistoryCleared()).contains(HistoryClearReason.TURNED_OFF);
        assertThat(engine.historySummary()).isEqualTo(HistorySummary.off(LIMIT));
        assertThat(engine.rewind(RewindKind.EVENT)).isEmpty();
    }

    @Test
    void turningTheHistoryOffWhileRewoundDropsTheDimmedFuture() {
        startWithHistory();
        engine.setProbes(Map.of("clock", "clock"));
        engine.advance(20);
        engine.rewind(RewindKind.CLOCK_CYCLE).orElseThrow();

        engine.setHistoryEnabled(false, LIMIT);

        assertThat(engine.waveforms().headTime()).isEqualTo(engine.now());
        engine.advance(30);
        assertThat(engine.waveforms().trace("clock").orElseThrow().lastTime().getAsLong()).isGreaterThan(20);
    }

    @Test
    void aRefusedInputIsNotLogged() {
        startWithHistory();
        engine.advance(4);
        engine.interact("s");
        long logged = engine.historyInputCount();

        assertThatThrownBy(() -> engine.setInput("nobody", Value.ONE)).isInstanceOf(IllegalArgumentException.class);

        assertThat(engine.historyInputCount()).isEqualTo(logged);
        assertThat(logged).isEqualTo(1);
    }

    @Test
    void withTheHistoryOffNoStateIsSavedAndNoInputIsLogged() {
        ComponentTypeRegistry registry = StandardComponentTypes.registry();
        SavingSpy spy = new SavingSpy();
        registry.register(spy.type());
        List<FlatComponent> components = new ArrayList<>(clockAndFlipFlop().components());
        components.add(new FlatComponent("spy", registry.require(SavingSpy.TYPE), Map.of()));
        engine.update(new FlatCircuit(components, clockAndFlipFlop().nets()));

        engine.advance(500);
        engine.interact("s");
        engine.advance(500);

        assertThat(spy.saves()).isZero();
        assertThat(engine.historyInputCount()).isZero();
        assertThat(engine.historySummary().enabled()).isFalse();
        engine.setHistoryEnabled(true, LIMIT);
        engine.advance(500);
        assertThat(spy.saves()).as("it does save once on").isPositive();
    }

    @Test
    void theRebuildingIsSilentAndAPauseFiresAgainWhenGoingForward() {
        ComponentTypeRegistry registry = RestorableTestParts.registry();
        engine.update(new FlatCircuit(List.of(
                new FlatComponent("k", registry.require(RestorableTestParts.CLOCK), Map.of()),
                new FlatComponent("p", registry.require(RestorableTestParts.PAUSER), Map.of())),
                List.of(new FlatNet("clock", List.of(pin("k", 0), pin("p", 0)), 1, false))));
        engine.setEventsPerPhoto(1_000_000);
        engine.setHistoryEnabled(true, LIMIT);
        engine.advance(12);
        long first = engine.takePauseRequest().orElseThrow().sequence();

        engine.rewind(RewindKind.EVENT).orElseThrow();
        assertThat(engine.takePauseRequest()).as("the rebuilding passed the pause silently").isEmpty();
        while (engine.now() >= RestorableTestParts.PAUSE_TIME) {
            engine.rewind(RewindKind.EVENT).orElseThrow();
        }
        engine.advanceUntilPause(20);

        PauseNotice again = engine.takePauseRequest().orElseThrow();
        assertThat(again.time()).isEqualTo(RestorableTestParts.PAUSE_TIME);
        assertThat(again.sequence()).isEqualTo(first + 1);
    }

    @Test
    void withTheHistoryOffARewindDoesNothing() {
        engine.update(clockAndFlipFlop());
        engine.advance(9);

        assertThat(engine.rewind(RewindKind.EVENT)).isEmpty();
        assertThat(engine.now()).isEqualTo(9);
    }

    /** Input pins on nets nothing else reads: every event the circuit has runs inside an input. */
    private static FlatCircuit inputPinsOnly() {
        Map<String, Object> pinParameters = Map.of("value", "0", InterfacePins.WIDTH, 1);
        ComponentType inputPin = STANDARD.require(InterfacePins.INPUT_PIN).specializedFor(pinParameters);
        return new FlatCircuit(List.of(new FlatComponent("a", inputPin, pinParameters),
                new FlatComponent("b", inputPin, pinParameters)),
                List.of(new FlatNet("na", List.of(pin("a", 0)), 1, false),
                        new FlatNet("nb", List.of(pin("b", 0)), 1, false)));
    }

    @Test
    void whenEveryEventRunsInsideAnInputEachTimeWithInputsIsAnEventRewindsStop() {
        engine.update(inputPinsOnly());
        engine.setHistoryEnabled(true, LIMIT);
        List<Long> times = new ArrayList<>();
        for (int index = 0; index < 3; index++) {
            engine.apply(new SimulationInput.SetInput("a", index % 2 == 0 ? Value.ONE : Value.ZERO));
            engine.apply(new SimulationInput.SetInput("b", index % 2 == 0 ? Value.ONE : Value.ZERO));
            times.add(engine.now());
            engine.advanceBy(10);
        }

        long landed = engine.rewind(RewindKind.EVENT).orElseThrow().to().time();

        // the last inputs' end and now differ only in time (no event since): the previous distinct state is the one
        // before them, at the end of the inputs of the time before
        assertThat(landed).as("the inputs of the time before, not the oldest photo").isEqualTo(times.get(1));
    }

    private static final String BUTTON = "b";

    private Value buttonValue() {
        return ((VisibleState.SwitchState) engine.snapshot().componentState(BUTTON)).value();
    }

    /** The button pressed at t = 20 and let go at t = 40, then back to the middle of the press. */
    private void backInTheMiddleOfAPress() {
        engine.update(clockAndFlipFlop(part(BUTTON, StandardComponentTypes.PUSH_BUTTON, Map.of())));
        engine.setHistoryEnabled(true, LIMIT);
        engine.advance(20);
        engine.setInput(BUTTON, Value.ONE);
        engine.advance(20);
        engine.setInput(BUTTON, Value.ZERO);
        engine.advance(20);
        while (engine.now() > 30) {
            engine.rewind(RewindKind.EVENT).orElseThrow();
        }
        assertThat(buttonValue()).isEqualTo(Value.ONE);
    }

    @Test
    void anInputThatDiscardsTheReleaseOfAButtonLetsItGo() {
        backInTheMiddleOfAPress();

        engine.interact("s");

        assertThat(buttonValue()).as("nobody holds it").isEqualTo(Value.ZERO);
        assertThat(switchValue()).isEqualTo(Value.ONE);
        engine.advance(50);
        assertThat(buttonValue()).isEqualTo(Value.ZERO);
        while (engine.now() > 25) {
            engine.rewind(RewindKind.EVENT).orElseThrow();
        }
        assertThat(buttonValue()).as("the press is still in the past").isEqualTo(Value.ONE);
        engine.advance(50);
        assertThat(buttonValue()).as("and its new release after it").isEqualTo(Value.ZERO);
    }

    @Test
    void anEditThatDropsTheReleaseOfAButtonLetsItGo() {
        backInTheMiddleOfAPress();

        engine.update(clockAndFlipFlop(part(BUTTON, StandardComponentTypes.PUSH_BUTTON, Map.of()),
                part("l", StandardComponentTypes.LED, Map.of())));

        assertThat(buttonValue()).isEqualTo(Value.ZERO);
    }

    @Test
    void switchingTheHistoryOffInTheMiddleOfAPressLetsTheButtonGo() {
        backInTheMiddleOfAPress();

        engine.setHistoryEnabled(false, LIMIT);

        assertThat(buttonValue()).isEqualTo(Value.ZERO);
    }

    @Test
    void pressingAgainTheButtonWhoseReleaseIsDiscardedHoldsIt() {
        backInTheMiddleOfAPress();

        engine.setInput(BUTTON, Value.ONE);

        assertThat(buttonValue()).isEqualTo(Value.ONE);
    }

    @Test
    void aButtonPressedAndNeverLetGoStaysPressedWhenTheFutureIsDiscarded() {
        engine.update(clockAndFlipFlop(part(BUTTON, StandardComponentTypes.PUSH_BUTTON, Map.of())));
        engine.setHistoryEnabled(true, LIMIT);
        engine.advance(20);
        engine.setInput(BUTTON, Value.ONE); // the AI's, or a hand still on it
        engine.advance(20);
        engine.rewind(RewindKind.EVENT).orElseThrow();

        engine.interact("s");

        assertThat(buttonValue()).isEqualTo(Value.ONE);
    }
}
