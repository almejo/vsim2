package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.TestComponentTypes;
import cl.almejo.vsim.core.component.Behavior;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.core.waveform.WaveformSnapshot;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/** «Avanzar» through the simulation thread (M6.1-B). */
class SimulationThreadStepTest {

    private static final String RINGING = "test-ringing";

    private final ComponentTypeRegistry registry = TestComponentTypes.registry();
    private final AtomicLong nanos = new AtomicLong();
    private final SimulationThread thread = new SimulationThread(new SimulationEngine(), nanos::get);

    /** Source s (0) → inverter n1 (delay 1) → inverter n2 (delay 1): nets a, b and c. */
    private FlatCircuit inverterChain() {
        ComponentType source = registry.require(TestComponentTypes.SOURCE);
        ComponentType inverter = registry.require(TestComponentTypes.INVERTER);
        return new FlatCircuit(List.of(new FlatComponent("s", source, Map.of("value", "0")),
                new FlatComponent("n1", inverter, Map.of("delay", 1)),
                new FlatComponent("n2", inverter, Map.of("delay", 1))),
                List.of(new FlatNet("a", List.of(new FlatPinRef("s", 0), new FlatPinRef("n1", 0)), 1, false),
                        new FlatNet("b", List.of(new FlatPinRef("n1", 1), new FlatPinRef("n2", 0)), 1, false),
                        new FlatNet("c", List.of(new FlatPinRef("n2", 1)), 1, false)));
    }

    /** Output wired to its own input: at t = 5 it starts inverting itself with no delay, forever. */
    private FlatCircuit ringing() {
        registry.register(new ComponentType(RINGING, ComponentCategory.DEBUG, new GridSize(2, 2),
                List.of(PinSpec.input("in", 0, 1), PinSpec.output("out", 2, 1)), List.of(),
                parameters -> new Behavior() {
                    @Override
                    public void initialize(BehaviorContext context) {
                        context.schedule(5, () -> context.drive(1, Value.ONE, 0));
                    }

                    @Override
                    public void inputChanged(BehaviorContext context, int pinIndex) {
                        context.drive(1, context.input(0).equals(Value.ONE) ? Value.ZERO : Value.ONE, 0);
                    }
                }));
        return new FlatCircuit(List.of(new FlatComponent("r", registry.require(RINGING), Map.of())),
                List.of(new FlatNet("loop", List.of(new FlatPinRef("r", 0), new FlatPinRef("r", 1)), 1, false)));
    }

    @Test
    void publishedCompletesWithTheSnapshotOfEveryEarlierRequest() {
        thread.update(inverterChain());
        thread.step(1);
        CompletableFuture<SimulationSnapshot> published = thread.published();
        thread.advanceToNextEvent();
        assertThat(published).as("nothing applied yet").isNotDone();

        thread.tick();

        assertThat(published).isCompletedWithValue(thread.latestSnapshot());
        assertThat(published.join().time()).isEqualTo(2);
        assertThat(thread.latestStep().orElseThrow().sequence()).as("the later request ran in the same tick")
                .isEqualTo(2);
        assertThat(thread.latestNextEventTime()).isEmpty();
    }

    @Test
    void publishedAlsoCompletesWhenARequestFails() {
        thread.update(ringing());
        thread.tick();
        thread.advanceToNextEvent(); // a zero-delay loop: the request throws and the tick stops there
        CompletableFuture<SimulationSnapshot> published = thread.published();

        thread.tick();
        thread.tick();

        assertThat(published).isDone();
        assertThat(published.join().running()).isFalse();
        assertThat(thread.latestPauseNotice()).map(PauseNotice::messageKey)
                .contains(SimulationLimitException.TOO_MANY_EVENTS);
    }

    @Test
    void publishedCompletesOnTheRunningThread() throws Exception {
        try (SimulationThread running = new SimulationThread(new SimulationEngine())) {
            running.update(inverterChain());
            running.start();
            running.interact("s");
            SimulationSnapshot snapshot = running.published().get(30, TimeUnit.SECONDS);
            assertThat(snapshot.running()).isFalse();
            assertThat(running.latestStep()).as("paused: the click is a step").isPresent();
            assertThat(running.latestSnapshot()).isSameAs(snapshot);
        }
    }

    @Test
    void pausedClicksAndAdvancesPublishNumberedStepsAndTheNextEventTime() {
        assertThat(thread.latestStep()).isEmpty();
        thread.update(inverterChain());
        thread.tick();
        assertThat(thread.latestNextEventTime()).as("refreshed after an update").hasValue(1);

        thread.step(10);
        thread.tick();
        assertThat(thread.latestNextEventTime()).as("refreshed after «Avanzar 10 t»").isEmpty();
        assertThat(thread.latestStep()).as("a paused fixed step is a step too").contains(
                new StepReport(1, new StepResult(0, 10, Set.of("b", "c"), OptionalLong.empty())));

        thread.interact("s");
        thread.tick();
        assertThat(thread.latestStep()).contains(
                new StepReport(2, new StepResult(10, 10, Set.of("a"), OptionalLong.of(11))));
        assertThat(thread.latestNextEventTime()).as("refreshed after a click").hasValue(11);

        thread.advanceToNextEvent();
        thread.tick();
        assertThat(thread.latestStep()).contains(
                new StepReport(3, new StepResult(10, 11, Set.of("b"), OptionalLong.of(12))));
        assertThat(thread.latestSnapshot().time()).isEqualTo(11);
        assertThat(thread.latestNextEventTime()).hasValue(12);
    }

    @Test
    void advanceAndClicksPublishNoStepWhileRunning() {
        thread.update(inverterChain());
        thread.resume();
        thread.tick();

        thread.advanceToNextEvent();
        thread.interact("s");
        thread.step(10);
        thread.tick();

        assertThat(thread.latestStep()).isEmpty();
        assertThat(thread.latestSnapshot().time()).as("the advance was ignored").isZero();
    }

    @Test
    void aZeroDelayLoopFailsPausedAndPublishesNoStep() {
        thread.update(ringing());
        thread.tick();

        thread.advanceToNextEvent();
        thread.tick();

        assertThat(thread.latestSnapshot().running()).isFalse();
        assertThat(thread.latestSnapshot().failure()).as("said as a pause notice, not an English failure").isEmpty();
        assertThat(thread.latestPauseNotice()).map(PauseNotice::time).contains(5L);
        assertThat(thread.latestStep()).isEmpty();
        assertThat(thread.latestNextEventTime()).hasValue(5);
    }

    @Test
    void pendingComponentsArePublishedWhilePausedAndEmptyWhileRunning() {
        assertThat(thread.latestPendingComponents()).isEmpty();
        thread.update(inverterChain());
        thread.tick();
        assertThat(thread.latestPendingComponents()).as("both inverters settle at t = 1").containsExactlyInAnyOrder(
                "n1", "n2");

        thread.advanceToNextEvent();
        thread.tick();
        assertThat(thread.latestPendingComponents()).containsExactly("n2");

        thread.resume();
        thread.tick();
        assertThat(thread.latestNextEventTime()).hasValue(2);
        assertThat(thread.latestPendingComponents()).as("running").isEmpty();
    }

    @Test
    void runningForgetsTheLastStepSoAPauseAfterItShowsNone() {
        thread.update(inverterChain());
        thread.advanceToNextEvent();
        thread.tick();
        assertThat(thread.latestStep()).isPresent();

        thread.resume();
        thread.tick();
        assertThat(thread.latestStep()).as("running").isEmpty();

        thread.pause();
        thread.tick();
        assertThat(thread.latestStep()).as("paused, with no step since").isEmpty();
    }

    @Test
    void theNextClockEdgeIsPublishedAsAStepAndIgnoredWhileRunning() {
        thread.update(new FlatCircuit(List.of(new FlatComponent("k",
                StandardComponentTypes.registry().require(StandardComponentTypes.CLOCK),
                Map.of("time-up", 3, "time-down", 2))),
                List.of(new FlatNet("clock", List.of(new FlatPinRef("k", 0)), 1, false))));
        thread.tick();

        thread.advanceToNextClockEdge(ClockEdgeMode.FALLING);
        thread.tick();
        assertThat(thread.latestStep()).contains(
                new StepReport(1, new StepResult(0, 5, Set.of("clock"), OptionalLong.of(7),
                        Optional.of(ClockEdge.FALLING))));
        assertThat(thread.latestPendingComponents()).containsExactly("k");

        thread.resume();
        thread.advanceToNextClockEdge(ClockEdgeMode.FALLING);
        thread.tick();
        assertThat(thread.latestStep()).as("ignored while running, and running forgot the one before").isEmpty();

        thread.pause();
        thread.advanceToNextClockEdge(ClockEdgeMode.FALLING);
        thread.tick();
        assertThat(thread.latestStep().orElseThrow().sequence()).as("the steps are still numbered on").isEqualTo(2);
    }

    @Test
    void anEdgeStepOnAShortedClockSaysWhyAndLeavesTheTimeAndTheFailureAlone() {
        ComponentTypeRegistry standard = StandardComponentTypes.registry();
        Map<String, Object> one = Map.of("width", 1, "value", "1");
        thread.update(new FlatCircuit(List.of(
                new FlatComponent("k", standard.require(StandardComponentTypes.CLOCK),
                        Map.of("time-up", 5, "time-down", 5)),
                new FlatComponent("one", standard.require(StandardComponentTypes.CONSTANT).specializedFor(one), one)),
                List.of(new FlatNet("shared", List.of(new FlatPinRef("k", 0), new FlatPinRef("one", 0)), 1, false))));
        thread.tick();

        thread.advanceToNextClockEdge(ClockEdgeMode.ANY);
        thread.tick();

        assertThat(thread.latestSnapshot().time()).isZero();
        assertThat(thread.latestSnapshot().failure()).as("not an engine failure in English").isEmpty();
        PauseNotice notice = thread.latestPauseNotice().orElseThrow();
        assertThat(notice.componentId()).isEqualTo("k");
        assertThat(notice.messageKey()).isEqualTo(SimulationEngine.CLOCK_EDGE_SHORTED_MESSAGE);
    }

    /** Clock k (3 high, 2 low) on a flip-flop whose D is its own Q inverted: q goes to 1 at t = 6. */
    private static FlatCircuit toggle() {
        ComponentTypeRegistry standard = StandardComponentTypes.registry();
        return new FlatCircuit(List.of(
                new FlatComponent("k", standard.require(StandardComponentTypes.CLOCK),
                        Map.of("time-up", 3, "time-down", 2)),
                new FlatComponent("ff", standard.require(StandardComponentTypes.FLIP_FLOP_DATA), Map.of("delay", 1)),
                new FlatComponent("not", standard.require(StandardComponentTypes.BUFFER),
                        Map.of("delay", 1, StandardComponentTypes.NEGATE, true))),
                List.of(new FlatNet("clock", List.of(new FlatPinRef("k", 0), new FlatPinRef("ff", 2)), 1, false),
                        new FlatNet("q", List.of(new FlatPinRef("ff", 1), new FlatPinRef("not", 0)), 1, false),
                        new FlatNet("nq", List.of(new FlatPinRef("not", 1), new FlatPinRef("ff", 0)), 1, false)));
    }

    @Test
    void restartGoesBackToTimeZeroClearsTheWaveformsAndKeepsThePausedState() {
        thread.update(toggle(), Map.of("ch", "q"));
        thread.step(8);
        thread.tick();
        assertThat(thread.latestWaveforms().time()).isEqualTo(8);
        assertThat(thread.latestWaveforms().trace("ch").orElseThrow().lastTime()).hasValue(6);

        thread.restart(toggle(), Map.of("ch", "q"));
        nanos.addAndGet(TimeUnit.MILLISECONDS.toNanos(20));
        thread.tick();

        assertThat(thread.latestSnapshot().time()).isZero();
        assertThat(thread.latestSnapshot().running()).isFalse();
        assertThat(thread.latestSnapshot().netValue("q")).isEqualTo(Value.ZERO);
        assertThat(thread.latestNextEventTime()).hasValue(1);
        WaveformSnapshot waveforms = thread.latestWaveforms();
        assertThat(waveforms.time()).isZero();
        assertThat(waveforms.trace("ch").orElseThrow().lastTime()).as("only the start, at t = 0").hasValue(0);
    }

    @Test
    void restartKeepsARunningSimulationRunning() {
        thread.update(toggle());
        thread.resume();
        thread.tick();

        thread.restart(toggle(), Map.of());
        thread.tick();

        assertThat(thread.latestSnapshot().running()).isTrue();
        assertThat(thread.latestSnapshot().failure()).isEmpty();
    }

    @Test
    void restartForgetsTheLastStepOfTheOldTimeline() {
        thread.update(toggle());
        thread.step(8);
        thread.tick();
        assertThat(thread.latestStep()).isPresent();

        thread.restart(toggle(), Map.of());
        thread.tick();

        assertThat(thread.latestStep()).as("a jump of the old timeline must not come back as «(+N)»").isEmpty();
    }
}
