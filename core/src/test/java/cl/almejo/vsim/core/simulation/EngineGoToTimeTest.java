package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.simulation.history.EngineState;
import cl.almejo.vsim.core.simulation.history.Position;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.simulation.history.StepMark;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.core.waveform.Trace;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Going to a time of the saved history ({@link SimulationEngine#goToTime}) and the landing it shares with the other
 * ways of going back ({@link EngineHistory#landOn}): what has happened by then, the newest time, the limits.
 */
class EngineGoToTimeTest {

    private static final long LIMIT = 64L * 1024 * 1024;
    private static final int EVENTS_PER_PHOTO = 8;
    private static final ComponentTypeRegistry STANDARD = StandardComponentTypes.registry();

    private final SimulationEngine engine = started();

    private static FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
        return new FlatComponent(id, STANDARD.require(typeId), parameters);
    }

    private static FlatPinRef pin(String componentId, int pinIndex) {
        return new FlatPinRef(componentId, pinIndex);
    }

    /** Clock k (edges at 3, 5, 8, 10, 13…) on flip-flop f, its D from switch s (at 0); switch r on its own. */
    private static SimulationEngine started() {
        SimulationEngine engine = new SimulationEngine();
        engine.update(new FlatCircuit(List.of(
                part("k", StandardComponentTypes.CLOCK, Map.of("time-up", 2, "time-down", 3)),
                part("s", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "0")),
                part("r", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "0")),
                part("f", StandardComponentTypes.FLIP_FLOP_DATA, Map.of())), List.of(
                new FlatNet("clock", List.of(pin("k", 0), pin("f", 2)), 1, false),
                new FlatNet("d", List.of(pin("s", 0), pin("f", 0)), 1, false),
                new FlatNet("r", List.of(pin("r", 0)), 1, false),
                new FlatNet("q", List.of(pin("f", 1)), 1, false))));
        engine.setProbes(Map.of("clock", "clock", "d", "d", "q", "q"));
        return engine;
    }

    private void withHistory() {
        engine.setEventsPerPhoto(EVENTS_PER_PHOTO);
        engine.setHistoryEnabled(true, LIMIT);
    }

    private static Value switchValue(SimulationEngine engine, String id) {
        return ((VisibleState.SwitchState) engine.snapshot().componentState(id)).value();
    }

    private static void assertSameState(SimulationEngine actual, SimulationEngine expected) {
        assertThat(StateDifference.between(expected.saveState(), actual.saveState())).isEqualTo("none");
    }

    private static void assertSameTraces(SimulationEngine actual, SimulationEngine expected) {
        assertThat(actual.waveforms().headTime()).isEqualTo(expected.waveforms().headTime());
        expected.waveforms().traces().forEach((channel, trace) ->
                assertThat(events(actual.waveforms().traces().get(channel))).as(channel).isEqualTo(events(trace)));
    }

    private static List<String> events(Trace trace) {
        return IntStream.range(0, trace.eventCount())
                .mapToObj(index -> trace.eventTime(index) + "=" + trace.eventValue(index)).toList();
    }

    private StepMark mark() {
        return engine.engineHistory().orElseThrow().here().cursor();
    }

    private void landOn(StepMark mark) {
        EngineHistory history = engine.engineHistory().orElseThrow();
        EngineHistory.Checkpoint from = history.newestPhoto();
        for (int photo = history.photoCount() - 2; photo >= 0 && from.mark().compareTo(mark) > 0; photo--) {
            from = history.olderPhoto(photo, from);
        }
        history.landOn(mark, from, history.here());
    }

    @Test
    void landingGoesBackwardAndForwardToTheExactStateOfEachMark() {
        withHistory();
        engine.advanceToNextEvent();
        StepMark early = mark();
        EngineState earlyState = engine.saveState();
        engine.advance(20);
        engine.interact("s");
        engine.advanceToNextEvent();
        StepMark late = mark();
        EngineState lateState = engine.saveState();
        engine.advance(30);

        landOn(early);
        assertThat(StateDifference.between(earlyState, engine.saveState())).isEqualTo("none");
        landOn(late);

        assertThat(StateDifference.between(lateState, engine.saveState())).isEqualTo("none");
        assertThat(engine.historySummary().hasFuture()).isTrue();
        assertThat(engine.waveforms().headTime()).as("the later part stays").isGreaterThan(engine.now());
    }

    @Test
    void landingOnTheHeadLeavesNoFutureAndGoingOnRecordsWhatAStraightRunDoes() {
        withHistory();
        SimulationEngine straight = started();
        engine.advance(52);
        straight.advance(52);
        StepMark head = mark();
        engine.rewind(RewindKind.EVENT, 5);

        landOn(head);

        assertThat(engine.historySummary().hasFuture()).isFalse();
        assertThat(engine.waveforms().headTime()).isEqualTo(engine.now());
        assertSameState(engine, straight);
        assertSameTraces(engine, straight);
        engine.interact("s");
        assertThat(engine.takeFutureDiscarded()).as("there was none").isFalse();
        engine.advance(40);
        straight.interact("s");
        straight.advance(40);
        assertSameState(engine, straight);
        assertSameTraces(engine, straight);
        assertThat(engine.rewind(RewindKind.EVENT)).as("photos and inputs go on being kept").isPresent();
    }

    @Test
    void aFailureOnTheWayPutsTheEngineBackWhereItWas() {
        AtomicBoolean broken = new AtomicBoolean();
        engine.update(new FlatCircuit(List.of(breakable(broken)), List.of()));
        engine.setHistoryEnabled(true, LIMIT);
        engine.advance(200);
        engine.goToTime(150);
        EngineState before = engine.saveState();
        broken.set(true);
        engine.releaseKeptStates();

        assertThatThrownBy(() -> engine.goToTime(40)).hasMessage("not the same again");
        assertThat(StateDifference.between(before, engine.saveState())).isEqualTo("none");
        assertThat(engine.historySummary().hasFuture()).isTrue();
        broken.set(false);
        assertThat(engine.goToTime(200)).isPresent();
        assertThat(engine.historySummary().hasFuture()).isFalse();
    }

    /** A part with an event every 5 units that fails once {@code broken}. */
    static FlatComponent breakable(AtomicBoolean broken) {
        return new FlatComponent("x", new ComponentType("test-breakable", ComponentCategory.INPUT_OUTPUT,
                new GridSize(2, 2), List.of(PinSpec.output("out", 2, 1)), List.of(), parameters -> new Behavior() {
                    @Override
                    public void initialize(BehaviorContext context) {
                        context.schedule(5, () -> beat(context));
                    }

                    private void beat(BehaviorContext context) {
                        if (broken.get()) {
                            throw new IllegalStateException("not the same again");
                        }
                        context.schedule(5, () -> beat(context));
                    }

                    @Override
                    public void inputChanged(BehaviorContext context, int pinIndex) {
                        // it has no inputs
                    }
                }), Map.of());
    }

    @Test
    void everyInputGivenByATimeIsAppliedThereAndNoneJustBefore() {
        withHistory();
        engine.advance(8); // the time of a clock edge
        engine.interact("s");
        engine.interact("r");
        engine.advance(22);

        engine.goToTime(7);
        assertThat(switchValue(engine, "s")).isEqualTo(Value.ZERO);
        assertThat(switchValue(engine, "r")).isEqualTo(Value.ZERO);
        engine.goToTime(8);
        assertThat(switchValue(engine, "s")).isEqualTo(Value.ONE);
        assertThat(switchValue(engine, "r")).isEqualTo(Value.ONE);

        SimulationEngine straight = started();
        straight.advance(8);
        straight.interact("s");
        straight.interact("r");
        assertSameState(engine, straight);
    }

    @Test
    void betweenTwoEventsItIsAtTheTimeAskedAndTheNextEventRunsOnTime() {
        withHistory();
        SimulationEngine straight = started();
        engine.advance(60);
        straight.advance(31); // edges at 30 and 33
        assertThat(straight.nextEventTime()).hasValue(33);

        assertThat(engine.goToTime(31)).contains(new Position(straight.eventsRun(), 31));

        assertThat(engine.now()).isEqualTo(31);
        assertSameState(engine, straight);
        engine.advanceToNextEvent();
        straight.advanceToNextEvent();
        assertThat(engine.now()).isEqualTo(33);
        assertSameState(engine, straight);
    }

    @Test
    void atTheNewestTimeTheRunGoesOnAsIfItHadNeverLeft() {
        withHistory();
        SimulationEngine straight = started();
        engine.advance(52); // between two events
        straight.advance(52);
        engine.goToTime(20);

        assertThat(engine.goToTime(52)).contains(new Position(straight.eventsRun(), 52));

        assertThat(engine.historySummary().hasFuture()).isFalse();
        assertThat(engine.waveforms().headTime()).isEqualTo(52);
        engine.advance(33);
        straight.advance(33);
        assertSameState(engine, straight);
        assertSameTraces(engine, straight);
    }

    @Test
    void afterTheLastEventTheNewestTimeCanStillBeReachedAgainAndAnInputThereLosesNothing() {
        withHistory();
        engine.advance(52); // the last event was at 50

        engine.goToTime(51);

        assertThat(engine.waveforms().headTime()).as("what was simulated still reaches 52").isEqualTo(52);
        engine.goToTime(52);
        assertThat(engine.now()).isEqualTo(52);
        engine.goToTime(51);
        engine.interact("s");
        assertThat(engine.takeFutureDiscarded()).as("nothing had happened after it").isFalse();
        assertThat(engine.waveforms().headTime()).isEqualTo(51);
    }

    @Test
    void aNewestPositionInTheMiddleOfATimeIsReachedExactly() {
        withHistory();
        engine.advance(52);
        engine.runWithEventBudget(1, () -> engine.advance(1)); // the AI's step stopped at 53, its time unfinished
        Position head = mark().position();
        EngineState state = engine.saveState();

        engine.goToTime(20);
        assertThat(engine.goToTime(head.time())).contains(head);

        assertThat(StateDifference.between(state, engine.saveState())).isEqualTo("none");
    }

    @Test
    void beforeTheOldestAndAfterTheNewestItStopsAtThem() {
        engine.advance(14);
        withHistory();
        engine.advance(40);

        assertThat(engine.goToTime(3).orElseThrow().time()).isEqualTo(14);
        assertThat(engine.historySummary().canRewind()).isFalse();
        assertThat(engine.goToTime(Long.MAX_VALUE).orElseThrow().time()).isEqualTo(54);
        assertThat(engine.historySummary().hasFuture()).isFalse();
    }

    @Test
    void withTheHistoryOffNothingIsTouched() {
        engine.advance(20);
        EngineState before = engine.saveState();

        assertThat(engine.goToTime(5)).isEmpty();

        assertThat(StateDifference.between(before, engine.saveState())).isEqualTo("none");
    }

    @Test
    void theKeptStatesGoWhenReleasedAndWithWhateverClearsOrCutsTheHistory() {
        withHistory();
        engine.advance(200);
        travelKeepingStates();
        engine.releaseKeptStates();
        assertThat(engine.keptStatesBytes()).as("released").isZero();

        travelKeepingStates();
        engine.interact("s");
        assertThat(engine.keptStatesBytes()).as("the future discarded").isZero();

        engine.advance(200);
        travelKeepingStates();
        engine.advance(400); // at the head again, so nothing holds the oldest photos
        assertThat(engine.keptStatesBytes()).isPositive();
        engine.setHistoryEnabled(true, 1);
        assertThat(engine.keptStatesBytes()).as("their photos dropped").isZero();

        engine.setHistoryEnabled(true, LIMIT);
        engine.advance(200);
        travelKeepingStates();
        engine.update(new FlatCircuit(List.of(part("s", StandardComponentTypes.SWITCH, Map.of())), List.of()));
        assertThat(engine.keptStatesBytes()).as("an edit").isZero();
    }

    private void travelKeepingStates() {
        long oldest = engine.historySummary().oldest().orElseThrow().time();
        engine.goToTime(oldest + 3);
        assertThat(engine.keptStatesBytes()).isPositive();
    }
}
