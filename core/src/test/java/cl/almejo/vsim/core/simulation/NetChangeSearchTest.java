package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.simulation.NetChangeReport.Outcome;
import cl.almejo.vsim.core.simulation.ScriptedSource.Drive;
import cl.almejo.vsim.core.simulation.history.EngineState;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.core.waveform.Trace;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * «Hasta que cambie un cable» on the engine (spec 2026-12-16-hasta-que-cambie-un-cable-design §3.2–§3.4): where a
 * search for a net's next or previous change ends, what it says and what it leaves as it was.
 */
class NetChangeSearchTest {

    private static final long LIMIT = 64L * 1024 * 1024;
    private static final ComponentTypeRegistry STANDARD = StandardComponentTypes.registry();

    private final SimulationEngine engine = new SimulationEngine();
    private final NetChangeSearch search = new NetChangeSearch(engine);

    /** What a search found: the change and when. */
    private record Found(Value before, Value after, long time) {
    }

    private static FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
        return new FlatComponent(id, STANDARD.require(typeId), parameters);
    }

    private static FlatNet net(String id, int width, FlatPinRef... pins) {
        return new FlatNet(id, List.of(pins), width, false);
    }

    private static Value bus(int number) {
        return Value.of(4, number);
    }

    /** One scripted source on net n. */
    private void scripted(Value start, List<Long> pauses, Drive... drives) {
        engine.update(new FlatCircuit(List.of(ScriptedSource.of("source", start, pauses, drives)),
                List.of(net("n", start.width(), new FlatPinRef("source", 0)))));
        engine.setProbes(Map.of("n", "n"));
        engine.advance(0);
    }

    /** Net n goes 3 → 2 → 0 → 4 at 10, 20 and 30. */
    private void countingBus() {
        scripted(bus(3), List.of(), new Drive(10, bus(2)), new Drive(20, bus(0)), new Drive(30, bus(4)));
    }

    /** Clock k (edges at 3, 5, 8, 10, 13…) on flip-flop f, its D (net d) from switch s; switch r on net r. */
    private void clockAndSwitches() {
        engine.update(new FlatCircuit(List.of(
                part("k", StandardComponentTypes.CLOCK, Map.of("time-up", 2, "time-down", 3)),
                part("s", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "0")),
                part("r", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "0")),
                part("f", StandardComponentTypes.FLIP_FLOP_DATA, Map.of())), List.of(
                net("clock", 1, new FlatPinRef("k", 0), new FlatPinRef("f", 2)),
                net("d", 1, new FlatPinRef("s", 0), new FlatPinRef("f", 0)),
                net("r", 1, new FlatPinRef("r", 0)),
                net("q", 1, new FlatPinRef("f", 1)))));
        engine.setProbes(Map.of("clock", "clock", "d", "d", "q", "q"));
        engine.advance(0);
    }

    /** Only switches s and r, on nets d and r: no event is ever left waiting. */
    private void switchesOnly() {
        engine.update(new FlatCircuit(List.of(
                part("s", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "0")),
                part("r", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "0"))), List.of(
                net("d", 1, new FlatPinRef("s", 0)), net("r", 1, new FlatPinRef("r", 0)))));
        engine.setProbes(Map.of("d", "d"));
        engine.advance(0);
    }

    private void withHistory(int eventsPerPhoto) {
        engine.setEventsPerPhoto(eventsPerPhoto);
        engine.setHistoryEnabled(true, LIMIT);
    }

    private NetChangeReport look(String netId, boolean backward) {
        assertThat(search.start(new NetChangeRequest(netId, netId, backward))).isTrue();
        assertThat(search.advance(() -> true)).isTrue();
        assertThat(search.going()).isFalse();
        return search.latestReport().orElseThrow();
    }

    private NetChangeReport next(String netId) {
        return look(netId, false);
    }

    private NetChangeReport previous(String netId) {
        return look(netId, true);
    }

    private void assertFound(NetChangeReport report, Value before, Value after, long time) {
        assertThat(report.outcome()).isEqualTo(Outcome.FOUND);
        assertThat(new Found(report.before(), report.after(), report.time())).isEqualTo(new Found(before, after, time));
        assertThat(engine.now()).as("the simulation stands right after it").isEqualTo(time);
        assertThat(engine.netValue(((NetChangeRequest) report.request()).netId())).isEqualTo(after);
    }

    private List<Found> allOf(String netId, boolean backward) {
        List<Found> found = new ArrayList<>();
        NetChangeReport report = look(netId, backward);
        while (report.outcome() == Outcome.FOUND) {
            found.add(new Found(report.before(), report.after(), report.time()));
            report = look(netId, backward);
        }
        return found;
    }

    /** All that a search that finds nothing earlier, or is stopped, leaves as it was. */
    private record Everything(EngineState state, HistorySummary history, long inputsApplied, long now, long head,
                              Map<String, List<String>> traces) {
    }

    private Everything everything() {
        return new Everything(engine.saveState(), engine.historySummary(), engine.historyInputsApplied(),
                engine.waveforms().time(), engine.waveforms().headTime(), traces(engine));
    }

    private static Map<String, List<String>> traces(SimulationEngine engine) {
        Map<String, List<String>> traces = new HashMap<>();
        engine.waveforms().traces().forEach((channel, trace) -> traces.put(channel, events(trace)));
        return traces;
    }

    private static List<String> events(Trace trace) {
        return IntStream.range(0, trace.eventCount())
                .mapToObj(index -> trace.eventTime(index) + "=" + trace.eventValue(index)).toList();
    }

    // ---- forward

    @Test
    void forwardItStopsRightAfterTheChangeAndTellsTheStep() {
        scripted(Value.ZERO, List.of(), new Drive(5, Value.ZERO), new Drive(101, Value.ONE));

        assertFound(next("n"), Value.ZERO, Value.ONE, 101);

        StepResult step = search.step().orElseThrow();
        assertThat(step.fromTime()).isZero();
        assertThat(step.time()).isEqualTo(101);
        assertThat(step.changedNets()).containsExactly("n");
    }

    @Test
    void aBusStopsAtEachOfItsValuesOnePerRequest() {
        countingBus();

        assertFound(next("n"), bus(3), bus(2), 10);
        assertFound(next("n"), bus(2), bus(0), 20);
        assertFound(next("n"), bus(0), bus(4), 30);
    }

    @Test
    void goingToHighImpedanceAndToAConflictAreChanges() {
        engine.update(new FlatCircuit(List.of(
                ScriptedSource.of("a", Value.ZERO, List.of(), new Drive(10, Value.HIGH_IMPEDANCE),
                        new Drive(20, Value.ZERO)),
                ScriptedSource.of("b", Value.HIGH_IMPEDANCE, List.of(), new Drive(30, Value.ONE))),
                List.of(net("n", 1, new FlatPinRef("a", 0), new FlatPinRef("b", 0)))));
        engine.advance(0);

        assertFound(next("n"), Value.ZERO, Value.HIGH_IMPEDANCE, 10);
        assertFound(next("n"), Value.HIGH_IMPEDANCE, Value.ZERO, 20);
        NetChangeReport conflict = next("n");
        assertThat(conflict.time()).isEqualTo(30);
        assertThat(conflict.after().conflict()).isTrue();
    }

    @Test
    void whatComesAndGoesInsideOneInstantIsNoChangeInEitherDirection() {
        ComponentType pulsing = new ComponentType("test-pulsing", ComponentCategory.DEBUG, new GridSize(2, 2),
                List.of(PinSpec.output("out", 2, 1)), List.of(), parameters -> new Behavior() {
                    @Override
                    public void initialize(BehaviorContext context) {
                        context.drive(0, Value.ZERO, 0);
                        context.schedule(10, () -> pulse(context));
                        context.schedule(20, () -> context.drive(0, Value.ONE, 0));
                    }

                    private void pulse(BehaviorContext context) {
                        context.drive(0, Value.ONE, 0);
                        context.schedule(0, () -> context.drive(0, Value.ZERO, 0));
                    }

                    @Override
                    public void inputChanged(BehaviorContext context, int pinIndex) {
                        // it has no inputs
                    }
                });
        engine.update(new FlatCircuit(List.of(new FlatComponent("p", pulsing, Map.of())),
                List.of(net("n", 1, new FlatPinRef("p", 0)))));
        engine.advance(0);
        withHistory(1);

        assertFound(next("n"), Value.ZERO, Value.ONE, 20);
        assertThat(previous("n").outcome()).isEqualTo(Outcome.NOTHING_EARLIER);
    }

    @Test
    void withNothingLeftToHappenItSaysTheCircuitIsStable() {
        countingBus();
        engine.advance(30);

        NetChangeReport report = next("n");

        assertThat(report.outcome()).isEqualTo(Outcome.STABLE);
        assertThat(report.before()).isEqualTo(bus(4)).isEqualTo(report.after());
        assertThat(report.time()).isEqualTo(30).isEqualTo(engine.now());
        assertThat(search.step()).as("the simulation did not move").isEmpty();
    }

    @Test
    void afterTooManyInstantsItStaysWhereItGotAndAskingAgainGoesOnFromThere() {
        clockAndSwitches();
        NetChangeSearch limited = new NetChangeSearch(engine, 4);
        limited.start(new NetChangeRequest("d", "d", false));

        assertThat(limited.advance(() -> true)).isTrue();

        NetChangeReport report = limited.latestReport().orElseThrow();
        assertThat(report.outcome()).isEqualTo(Outcome.LIMIT);
        assertThat(report.time()).as("the fourth edge").isEqualTo(10).isEqualTo(engine.now());
        assertThat(engine.pendingPause()).as("the report says it, no pause notice").isEmpty();
        assertThat(limited.step().orElseThrow().time()).isEqualTo(10);
        limited.start(new NetChangeRequest("d", "d", false));
        limited.advance(() -> true);
        assertThat(limited.latestReport().orElseThrow().time()).isEqualTo(20);
        assertThat(limited.latestReport().orElseThrow().sequence()).isGreaterThan(report.sequence());
    }

    @Test
    void aPartThatAsksForAPauseBeforeTheChangeStopsItThere() {
        scripted(Value.ZERO, List.of(7L), new Drive(10, Value.ONE));

        NetChangeReport report = next("n");

        assertThat(report.outcome()).isEqualTo(Outcome.PAUSED);
        assertThat(report.time()).isEqualTo(7);
        assertThat(engine.takePauseRequest()).as("its notice is still to be said").isPresent();
        assertFound(next("n"), Value.ZERO, Value.ONE, 10);
    }

    @Test
    void aPauseAskedAtTheVeryInstantOfTheChangeDoesNotHideIt() {
        scripted(Value.ZERO, List.of(10L), new Drive(10, Value.ONE));

        assertFound(next("n"), Value.ZERO, Value.ONE, 10);
        assertThat(engine.takePauseRequest()).isPresent();
    }

    @Test
    void anInputGivenBetweenTwoSlicesIsLookedAtToo() {
        clockAndSwitches();
        search.start(new NetChangeRequest("d", "d", false));
        assertThat(search.advance(() -> false)).isFalse();
        engine.interact("r");
        search.lookAgain(Set.of("r"));
        assertThat(search.going()).as("another net").isTrue();

        engine.interact("s");
        search.lookAgain(Set.of("d"));

        assertThat(search.going()).isFalse();
        assertFound(search.latestReport().orElseThrow(), Value.ZERO, Value.ONE, engine.now());
        assertThat(search.step().orElseThrow().changedNets()).containsExactly("d");
    }

    @Test
    void stoppedForwardItStaysWhereItGot() {
        clockAndSwitches();
        search.start(new NetChangeRequest("d", "d", false));
        search.advance(() -> false);
        long reached = engine.now();

        search.stop();

        assertThat(search.going()).isFalse();
        NetChangeReport report = search.latestReport().orElseThrow();
        assertThat(report.outcome()).isEqualTo(Outcome.STOPPED);
        assertThat(report.time()).isEqualTo(reached).isEqualTo(engine.now()).isPositive();
        assertThat(search.step().orElseThrow().time()).isEqualTo(reached);
    }

    // ---- backward

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 5, 1000})
    void backwardItFindsTheSameChangesInReverseWhereverThePhotosAre(int eventsPerPhoto) {
        countingBus();
        withHistory(eventsPerPhoto);
        List<Found> forward = allOf("n", false);
        assertThat(forward).hasSize(3);

        List<Found> backward = new ArrayList<>(List.of(forward.getLast())); // it stands right after that one
        backward.addAll(allOf("n", true));

        Collections.reverse(backward);
        assertThat(backward).isEqualTo(forward);
    }

    @Test
    void backwardTheStepNamesTheNetsThatChangedAtThatInstantOnly() {
        clockAndSwitches();
        withHistory(4);
        engine.advance(6);
        engine.interact("s");
        engine.advance(40);
        long start = engine.now();

        assertFound(previous("d"), Value.ZERO, Value.ONE, 6);

        StepResult step = search.step().orElseThrow();
        assertThat(step.fromTime()).isEqualTo(start);
        assertThat(step.time()).isEqualTo(6);
        assertThat(step.changedNets()).containsExactly("d");
    }

    @Test
    void standingAfterTheLastEventItFindsTheChangeOfThatEvent() {
        countingBus();
        withHistory(1000);
        engine.advance(45);

        assertFound(previous("n"), bus(0), bus(4), 30);
        assertThat(engine.historySummary().head().orElseThrow().time()).isEqualTo(45);
        assertFound(previous("n"), bus(2), bus(0), 20);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 1000})
    void changesMadeByInputsAreFoundAlsoWhenNoEventIsEverPending(int eventsPerPhoto) {
        switchesOnly();
        withHistory(eventsPerPhoto);
        engine.advance(10);
        engine.interact("s");
        engine.advance(10);
        engine.interact("r");
        engine.interact("s"); // two inputs at one time
        engine.advance(10);
        engine.interact("r");
        engine.advance(5);

        assertFound(previous("d"), Value.ONE, Value.ZERO, 20);
        assertFound(previous("d"), Value.ZERO, Value.ONE, 10);
        assertThat(previous("d").outcome()).isEqualTo(Outcome.NOTHING_EARLIER);
        // the saved future: its inputs are told apart by their times too
        assertFound(next("d"), Value.ONE, Value.ZERO, 20);
        NetChangeReport stable = next("d");
        assertThat(stable.outcome()).isEqualTo(Outcome.STABLE);
        assertThat(engine.snapshot().netValues()).containsEntry("r", Value.ZERO);
    }

    @Test
    void aPhotoTakenBetweenTwoInputsOfOneTimeHidesNoChange() {
        switchesOnly();
        withHistory(1);
        engine.advance(10);
        engine.interact("s");
        engine.rewind(RewindKind.EVENT);
        engine.advance(10); // repeated up to the newest instant: a photo is taken there, between the two
        engine.interact("r");
        engine.advance(10);
        engine.interact("r");

        assertFound(previous("d"), Value.ZERO, Value.ONE, 10);
        assertThat(previous("d").outcome()).isEqualTo(Outcome.NOTHING_EARLIER);
    }

    @Test
    void theChangeOfTheOldestSavedInstantCannotBeToldAndNothingMoves() {
        countingBus();
        engine.advance(10);
        withHistory(1);
        engine.advance(5);

        NetChangeReport report = previous("n");

        assertThat(report.outcome()).isEqualTo(Outcome.NOTHING_EARLIER);
        assertThat(report.time()).as("the oldest saved time").isEqualTo(10);
        assertThat(report.before()).isEqualTo(bus(2)).isEqualTo(report.after());
        assertThat(engine.now()).isEqualTo(15);
        assertThat(search.step()).isEmpty();
    }

    @Test
    void withTheHistoryOffOrForAnUnknownNetNothingStarts() {
        countingBus();

        assertThat(search.start(new NetChangeRequest("n", "n", true))).isFalse();
        assertThat(search.start(new NetChangeRequest("gone", "gone", false))).isFalse();

        assertThat(search.going()).isFalse();
        assertThat(search.latestReport()).isEmpty();
    }

    @Test
    void findingNothingEarlierLeavesEverythingAsItWasAlsoBehindTheNewestInstant() {
        clockAndSwitches();
        withHistory(5);
        engine.advance(50);
        engine.interact("r");
        engine.advance(50);
        Everything atTheNewest = everything();

        assertThat(previous("d").outcome()).isEqualTo(Outcome.NOTHING_EARLIER);
        assertThat(everything()).isEqualTo(atTheNewest);

        engine.rewind(RewindKind.EVENT, 30);
        Everything behind = everything();
        assertThat(behind.history().hasFuture()).isTrue();
        assertThat(previous("d").outcome()).isEqualTo(Outcome.NOTHING_EARLIER);
        assertThat(everything()).isEqualTo(behind);
        engine.advance(200);
        assertThat(engine.snapshot().netValues()).as("its future was repeated").containsEntry("r", Value.ONE);
    }

    @Test
    void stoppedOrAbandonedHalfwayBackEverythingIsAsItWas() {
        clockAndSwitches();
        withHistory(5);
        engine.advance(100);
        engine.rewind(RewindKind.EVENT, 3);
        Everything before = everything();

        search.start(new NetChangeRequest("d", "d", true));
        assertThat(search.inThePast()).isTrue();
        for (int slice = 0; slice < 7; slice++) {
            assertThat(search.advance(() -> false)).isFalse();
        }
        assertThat(engine.now()).as("between two slices it is in the past").isNotEqualTo(before.state().position()
                .time());
        assertThat(search.<Everything>readingTheStart(this::everything)).isEqualTo(before);
        assertThat(search.progress().time()).isLessThan(before.state().position().time());
        search.stop();

        assertThat(search.latestReport().orElseThrow().outcome()).isEqualTo(Outcome.STOPPED);
        assertThat(search.latestReport().orElseThrow().time()).isEqualTo(engine.now());
        assertThat(search.step()).isEmpty();
        assertThat(everything()).isEqualTo(before);

        long reports = search.latestReport().orElseThrow().sequence();
        search.start(new NetChangeRequest("d", "d", true));
        search.advance(() -> false);
        search.abandon();
        assertThat(search.going()).isFalse();
        assertThat(search.latestReport().orElseThrow().sequence()).as("nothing to say").isEqualTo(reports);
        assertThat(everything()).isEqualTo(before);
    }

    @Test
    void aFailureOnTheWayBackLeavesTheEngineWhereItWas() {
        AtomicBoolean broken = new AtomicBoolean();
        engine.update(new FlatCircuit(List.of(EngineGoToTimeTest.breakable(broken)),
                List.of(net("n", 1, new FlatPinRef("x", 0)))));
        engine.setHistoryEnabled(true, LIMIT);
        engine.advance(200);
        Everything before = everything();
        broken.set(true);
        search.start(new NetChangeRequest("n", "n", true));

        assertThatThrownBy(() -> search.advance(() -> true)).hasMessage("not the same again");
        search.abandon();

        assertThat(search.going()).isFalse();
        assertThat(everything()).isEqualTo(before);
    }

    // ---- through the saved future

    @Test
    void forwardItRepeatsTheSavedFutureWithItsInputsAndGoesPastTheNewestInstant() {
        clockAndSwitches();
        withHistory(6);
        engine.advance(21);
        engine.interact("s");
        engine.advance(21);
        engine.interact("s");
        engine.advance(3);
        Map<String, List<String>> lived = traces(engine);
        engine.rewind(RewindKind.EVENT, 1000);
        assertThat(engine.now()).isZero();

        assertFound(next("d"), Value.ZERO, Value.ONE, 21);
        assertFound(next("q"), Value.ZERO, Value.ONE, engine.now());
        assertFound(next("d"), Value.ONE, Value.ZERO, 42);
        assertThat(traces(engine)).as("nothing recorded twice").isEqualTo(lived);
        assertFound(next("q"), Value.ONE, Value.ZERO, engine.now());

        assertThat(engine.now()).as("past the newest instant").isGreaterThan(45);
        assertThat(engine.historySummary().hasFuture()).isFalse();
        NetChangeSearchTest straight = new NetChangeSearchTest();
        straight.clockAndSwitches();
        straight.engine.advance(21);
        straight.engine.interact("s");
        straight.engine.advance(21);
        straight.engine.interact("s");
        straight.engine.advance(engine.now() - 42);
        assertThat(traces(engine)).isEqualTo(traces(straight.engine));
        assertThat(StateDifference.between(straight.engine.saveState(), engine.saveState())).isEqualTo("none");
    }

    @Test
    void advancedOneMoveAtATimeItEndsAsAllAtOnce() {
        for (boolean backward : List.of(true, false)) {
            NetChangeSearchTest atOnce = new NetChangeSearchTest();
            NetChangeSearchTest sliced = new NetChangeSearchTest();
            for (NetChangeSearchTest each : List.of(atOnce, sliced)) {
                each.clockAndSwitches();
                each.withHistory(7);
                each.engine.advance(21);
                each.engine.interact("s");
                each.engine.advance(200);
                each.engine.goToTime(backward ? 190 : 4);
            }
            atOnce.look("d", backward);

            sliced.search.start(new NetChangeRequest("d", "d", backward));
            int slices = 1;
            while (!sliced.search.advance(() -> false)) {
                slices++;
            }

            assertThat(slices).isGreaterThan(5);
            assertThat(sliced.search.latestReport()).isEqualTo(atOnce.search.latestReport());
            assertThat(sliced.search.step()).isEqualTo(atOnce.search.step());
            assertThat(StateDifference.between(atOnce.engine.saveState(), sliced.engine.saveState()))
                    .isEqualTo("none");
        }
    }
}
