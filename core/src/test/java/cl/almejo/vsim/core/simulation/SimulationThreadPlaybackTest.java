package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentCategory;
import cl.almejo.vsim.core.component.BehaviorContext;
import cl.almejo.vsim.core.component.Behavior;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.CompletableFuture;
import java.util.Optional;
import cl.almejo.vsim.core.memory.MemoryContents;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * «Play hacia atrás» through the simulation thread: the simulation shown backwards at the chosen speed within the
 * saved history, frame by frame like a film, the engine left exactly at the shown instant when it stops (pause, an
 * input, the oldest step). The playback clock is the thread's fake nano clock.
 */
class SimulationThreadPlaybackTest {

    private static final long LIMIT = 64L * 1024 * 1024;
    private static final long MILLISECOND = 1_000_000L;
    private static final ComponentTypeRegistry STANDARD = StandardComponentTypes.registry();

    private final AtomicLong nanos = new AtomicLong();
    private final SimulationThread thread = new SimulationThread(new SimulationEngine(), nanos::get);

    /** What a published snapshot showed: its time and its nets. */
    private record Shown(long time, Map<String, Value> nets) {
        static Shown of(SimulationSnapshot snapshot) {
            return new Shown(snapshot.time(), snapshot.netValues());
        }
    }

    private static FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
        return new FlatComponent(id, STANDARD.require(typeId), parameters);
    }

    private static FlatPinRef pin(String componentId, int pinIndex) {
        return new FlatPinRef(componentId, pinIndex);
    }

    /** Clock k (3 low, 2 high) on the clock of a D flip-flop f whose D comes from switch s. */
    private static FlatCircuit clockAndFlipFlop() {
        return new FlatCircuit(List.of(
                part("k", StandardComponentTypes.CLOCK, Map.of("time-up", 2, "time-down", 3)),
                part("s", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "0")),
                part("f", StandardComponentTypes.FLIP_FLOP_DATA, Map.of())), List.of(
                new FlatNet("clock", List.of(pin("k", 0), pin("f", 2)), 1, false),
                new FlatNet("d", List.of(pin("s", 0), pin("f", 0)), 1, false),
                new FlatNet("q", List.of(pin("f", 1)), 1, false)));
    }

    /** The circuit with the history on (a photo every {@code eventsPerPhoto} events), paused, {@code edges} run. */
    private List<Shown> pausedWithHistoryAndEvents(int eventsPerPhoto, int steps) {
        thread.update(clockAndFlipFlop());
        thread.setHistory(true, new HistoryLimits(LIMIT, eventsPerPhoto));
        thread.pause();
        thread.tick();
        List<Shown> shown = new ArrayList<>(List.of(Shown.of(thread.latestSnapshot())));
        for (int step = 0; step < steps; step++) {
            thread.advanceToNextEvent();
            thread.tick();
            shown.add(Shown.of(thread.latestSnapshot()));
        }
        return shown;
    }

    private void tickAfter(long milliseconds) {
        nanos.addAndGet(milliseconds * MILLISECOND);
        thread.tick();
    }

    @Test
    void playingBackwardShowsEarlierInstantsAtTheChosenSpeed() {
        pausedWithHistoryAndEvents(HistoryLimits.DEFAULT_EVENTS_PER_PHOTO, 20);
        long start = thread.latestSnapshot().time();
        thread.setSpeed(0.25); // a quarter of a unit per millisecond
        thread.playBackward();
        thread.tick();
        assertThat(thread.playingBackward()).isTrue();
        assertThat(thread.latestSnapshot().running()).as("it moves by itself").isTrue();
        assertThat(thread.latestSnapshot().time()).isEqualTo(start);

        tickAfter(20); // 5 units back

        long shown = thread.latestSnapshot().time();
        assertThat(shown).isLessThanOrEqualTo(start - 5).isGreaterThanOrEqualTo(start - 8);
        assertThat(thread.latestWaveforms().time()).as("the waveforms' «now» goes back").isEqualTo(start - 5);
        assertThat(thread.latestWaveforms().headTime()).as("the future stays drawn, dimmed").isEqualTo(start);
    }

    @Test
    void theWaveformsGoBackEvenlyAlsoBetweenTwoInstants() {
        pausedWithHistoryAndEvents(HistoryLimits.DEFAULT_EVENTS_PER_PHOTO, 20);
        long start = thread.latestSnapshot().time();
        thread.setSpeed(0.05); // one unit every 20 ms: the instants are two or three apart
        thread.playBackward();
        thread.tick();

        for (int unit = 1; unit <= 12; unit++) {
            tickAfter(20);
            assertThat(thread.latestWaveforms().time()).isCloseTo(start - unit, within(1L));
            assertThat(thread.latestSnapshot().time()).isLessThanOrEqualTo(thread.latestWaveforms().time());
        }
    }

    @Test
    void aSpeedChosenAfterMaximumGoesOnFromTheInstantShown() {
        pausedWithHistoryAndEvents(HistoryLimits.DEFAULT_EVENTS_PER_PHOTO, 40);
        thread.setSpeed(Double.POSITIVE_INFINITY);
        thread.playBackward();
        for (int instant = 0; instant < 10; instant++) {
            tickAfter(20);
        }
        long reached = thread.latestSnapshot().time();

        thread.setSpeed(0.25);
        tickAfter(20); // 5 units back

        assertThat(thread.latestSnapshot().time()).isLessThanOrEqualTo(reached - 5);
    }

    @Test
    void playingBackwardForgetsTheLastStep() {
        pausedWithHistoryAndEvents(HistoryLimits.DEFAULT_EVENTS_PER_PHOTO, 20);
        assertThat(thread.latestStep()).isPresent();

        thread.setSpeed(0.25);
        thread.playBackward();
        thread.tick();

        assertThat(thread.playingBackward()).isTrue();
        assertThat(thread.latestStep()).isEmpty();
    }

    @Test
    void everyEarlierInstantIsShownInOrderAcrossSeveralPhotosAsAStraightRunShowedIt() {
        List<Shown> forward = pausedWithHistoryAndEvents(7, 30);
        thread.setSpeed(Double.POSITIVE_INFINITY); // one instant per tick, from the first one
        thread.playBackward();
        thread.tick();

        List<Shown> backward = new ArrayList<>();
        while (thread.playingBackward() && backward.size() < 100) {
            backward.add(Shown.of(thread.latestSnapshot()));
            tickAfter(20);
        }

        List<Shown> expected = new ArrayList<>(forward.subList(0, forward.size() - 1));
        Collections.reverse(expected);
        assertThat(backward).containsExactlyElementsOf(expected);
        assertThat(Shown.of(thread.latestSnapshot())).as("it stops at the oldest, shown by the engine")
                .isEqualTo(forward.getFirst());
    }

    @Test
    void itStopsByItselfAtTheOldestSavedStepAndSaysSo() {
        List<Shown> forward = pausedWithHistoryAndEvents(HistoryLimits.DEFAULT_EVENTS_PER_PHOTO, 12);
        long noticesBefore = thread.oldestReachedSequence();
        thread.setSpeed(1000);
        thread.playBackward();
        thread.tick();

        tickAfter(50);

        assertThat(thread.playingBackward()).isFalse();
        assertThat(thread.latestSnapshot().running()).isFalse();
        assertThat(Shown.of(thread.latestSnapshot())).isEqualTo(forward.getFirst());
        assertThat(thread.oldestReachedSequence()).isEqualTo(noticesBefore + 1);
        HistorySummary history = thread.latestHistory();
        assertThat(history.canRewind()).isFalse();
        assertThat(history.hasFuture()).isTrue();
    }

    @Test
    void pausingLeavesTheEngineExactlyAtTheShownInstant() {
        pausedWithHistoryAndEvents(5, 30);
        thread.setSpeed(0.5);
        thread.playBackward();
        thread.tick();
        tickAfter(20);
        Shown shown = Shown.of(thread.latestSnapshot());

        thread.pause();
        thread.tick();

        assertThat(thread.playingBackward()).isFalse();
        assertThat(thread.latestSnapshot().running()).isFalse();
        assertThat(Shown.of(thread.latestSnapshot())).isEqualTo(shown);
        assertThat(thread.latestHistory().cursor().orElseThrow().time()).isEqualTo(shown.time());
        assertThat(thread.latestHistory().hasFuture()).isTrue();
        assertThat(thread.latestWaveforms().time()).isEqualTo(shown.time());
    }

    @Test
    void goingForwardAfterThePlaybackShowsWhatAStraightRunShowed() {
        List<Shown> forward = pausedWithHistoryAndEvents(5, 30);
        thread.setSpeed(0.5);
        thread.playBackward();
        thread.tick();
        tickAfter(20);
        thread.pause();
        thread.tick();
        int shownIndex = forward.indexOf(Shown.of(thread.latestSnapshot()));
        assertThat(shownIndex).isPositive();

        thread.advanceToNextEvent();
        thread.tick();

        assertThat(Shown.of(thread.latestSnapshot())).isEqualTo(forward.get(shownIndex + 1));
    }

    @Test
    void touchingAnInputWhilePlayingBackwardPausesThereAndDiscardsTheFuture() {
        pausedWithHistoryAndEvents(5, 30);
        thread.setSpeed(0.5);
        thread.playBackward();
        thread.tick();
        tickAfter(20);
        long shownTime = thread.latestSnapshot().time();

        thread.interact("s");
        thread.tick();

        assertThat(thread.playingBackward()).isFalse();
        assertThat(thread.latestSnapshot().running()).isFalse();
        assertThat(thread.latestSnapshot().time()).isEqualTo(shownTime);
        assertThat(thread.latestHistoryNotice().orElseThrow().futureDiscarded()).isTrue();
        assertThat(thread.latestHistory().hasFuture()).isFalse();
    }

    @Test
    void joinedRewindsArrivingWhilePlayingBackwardStopItAndGoBackFromTheShownInstantAsOneStep() {
        List<Shown> forward = pausedWithHistoryAndEvents(5, 30);
        thread.setSpeed(0.5);
        thread.playBackward();
        thread.tick();
        tickAfter(20);
        int shownIndex = forward.indexOf(Shown.of(thread.latestSnapshot()));
        assertThat(shownIndex).isGreaterThan(3);

        for (int repeat = 0; repeat < 3; repeat++) { // F4 held
            thread.rewind(RewindKind.EVENT);
        }
        assertThat(thread.pendingRequests()).as("the repeats joined the first one").isEqualTo(1);
        thread.tick();

        assertThat(thread.playingBackward()).isFalse();
        assertThat(thread.latestSnapshot().running()).isFalse();
        assertThat(Shown.of(thread.latestSnapshot())).isEqualTo(forward.get(shownIndex - 3));
        StepReport step = thread.latestStep().orElseThrow();
        assertThat(step.result().fromTime()).isEqualTo(forward.get(shownIndex).time());
    }

    @Test
    void eachRewindIsShownBeforeTheNextOneIsServedSoAHeldKeyNeverFreezesTheScreen() {
        List<Shown> forward = pausedWithHistoryAndEvents(5, 30);
        int last = forward.indexOf(Shown.of(thread.latestSnapshot()));

        thread.rewind(RewindKind.EVENT);
        thread.rewind(RewindKind.CLOCK_EDGE); // another kind: it waits behind the first, as a repeat made meanwhile
        thread.tick();

        assertThat(thread.pendingRequests()).as("the second one waits for the next tick").isEqualTo(1);
        assertThat(Shown.of(thread.latestSnapshot())).isEqualTo(forward.get(last - 1));
        thread.tick();
        assertThat(thread.pendingRequests()).isZero();
        assertThat(thread.latestSnapshot().time()).isLessThan(forward.get(last - 1).time());
    }

    @Test
    void pressingStartWhilePlayingBackwardRunsForwardFromTheShownInstant() {
        pausedWithHistoryAndEvents(5, 30);
        thread.setSpeed(0.5);
        thread.playBackward();
        thread.tick();
        tickAfter(20);
        long shownTime = thread.latestSnapshot().time();

        thread.resume();
        thread.tick();
        tickAfter(4);

        assertThat(thread.playingBackward()).isFalse();
        assertThat(thread.latestSnapshot().running()).isTrue();
        assertThat(thread.latestSnapshot().time()).isGreaterThan(shownTime);
    }

    @Test
    void theSpeedHoldsWhenTheInstantsAreFurtherApartThanTheTicks() {
        pausedWithHistoryAndEvents(HistoryLimits.DEFAULT_EVENTS_PER_PHOTO, 40);
        long start = thread.latestSnapshot().time();
        thread.setSpeed(0.1);
        thread.playBackward();
        thread.tick();

        for (int tick = 0; tick < 100; tick++) {
            tickAfter(2); // a fifth of a unit each, the instants 2 and 3 units apart
        }

        assertThat(start - thread.latestSnapshot().time()).isBetween(20L, 23L);
    }

    @Test
    void aSegmentBuiltInSlicesWithAnInputInTheMiddleShowsWhatRewindsToEachInstantShow() {
        SimulationThread twin = new SimulationThread(new SimulationEngine(), () -> 0);
        AtomicLong movingClock = new AtomicLong();
        SimulationThread sliced = new SimulationThread(new SimulationEngine(),
                () -> movingClock.addAndGet(MILLISECOND)); // every look at the clock costs a millisecond
        for (SimulationThread each : List.of(sliced, twin)) {
            runSlicedScenario(each);
        }
        List<SimulationSnapshot> rewound = new ArrayList<>();
        while (twin.latestHistory().canRewind()) {
            twin.rewind(RewindKind.EVENT);
            twin.tick();
            rewound.add(twin.latestSnapshot());
        }
        long start = sliced.latestSnapshot().time();
        sliced.setSpeed(Double.POSITIVE_INFINITY);
        sliced.playBackward();
        sliced.tick();
        assertThat(sliced.playingBackward()).isTrue();
        assertThat(sliced.latestSnapshot().time()).as("it waits for its first frames").isEqualTo(start);
        assertThat(sliced.saturated()).as("and goes on building at once").isTrue();

        List<SimulationSnapshot> shown = new ArrayList<>();
        SimulationSnapshot last = sliced.latestSnapshot();
        for (int tick = 0; tick < 100_000 && sliced.playingBackward(); tick++) {
            movingClock.addAndGet(20 * MILLISECOND);
            sliced.tick();
            if (sliced.latestSnapshot() != last && sliced.playingBackward()) {
                last = sliced.latestSnapshot();
                shown.add(last);
            }
        }

        assertThat(shown).hasSameSizeAs(rewound);
        for (int index = 0; index < shown.size(); index++) {
            assertSameInstant(shown.get(index), rewound.get(index));
        }
        assertSameInstant(sliced.latestSnapshot(), rewound.getLast());
    }

    /** 2 000 instants on one photo, a click and an undone click in the middle. */
    private static void runSlicedScenario(SimulationThread each) {
        each.update(clockAndFlipFlop());
        each.setHistory(true, HistoryLimits.of(LIMIT));
        each.pause();
        each.tick();
        for (int step = 0; step < 2_000; step++) {
            if (step == 900 || step == 1_100) {
                each.interact("s");
            }
            each.advanceToNextEvent();
        }
        each.tick();
    }

    private static void assertSameInstant(SimulationSnapshot shown, SimulationSnapshot expected) {
        assertThat(shown.time()).isEqualTo(expected.time());
        assertThat(shown.netValues()).isEqualTo(expected.netValues());
        assertThat(shown.componentStates()).isEqualTo(expected.componentStates());
        assertThat(shown.problems()).isEqualTo(expected.problems());
    }

    @Test
    void theFramesHeldStayWithinTheirBoundHoweverFarApartThePhotosAre() {
        thread.update(clockAndFlipFlop());
        thread.setHistory(true, new HistoryLimits(LIMIT, 1_000_000));
        thread.pause();
        thread.tick();
        thread.step(500_000);
        thread.tick();
        long start = thread.latestSnapshot().time();
        thread.setSpeed(1_000);
        thread.playBackward();
        thread.tick();

        long mostBytes = 0;
        for (int tick = 0; tick < 20; tick++) {
            mostBytes = Math.max(mostBytes, thread.playbackBytes());
            tickAfter(10);
        }

        assertThat(start - thread.latestSnapshot().time()).isEqualTo(200_000);
        assertThat(mostBytes).isPositive().isLessThan(32L * 1024 * 1024);
    }

    @Test
    void pausingBeforeAnythingMovedLeavesTheSimulationAsItWasWithNoFutureToDiscard() {
        pausedWithHistoryAndEvents(5, 30);
        Shown shown = Shown.of(thread.latestSnapshot());
        thread.setSpeed(0.1);
        thread.playBackward();
        thread.tick();

        thread.pause();
        thread.interact("s");
        thread.tick();

        assertThat(thread.latestSnapshot().time()).isEqualTo(shown.time());
        assertThat(thread.latestHistory().hasFuture()).isFalse();
        assertThat(thread.latestHistoryNotice()).isEmpty();
    }

    @Test
    void withTheHistoryOffPlayingBackwardDoesNothing() {
        thread.update(clockAndFlipFlop());
        thread.pause();
        thread.tick();
        thread.advanceToNextEvent();
        thread.tick();

        thread.playBackward();
        thread.tick();

        assertThat(thread.playingBackward()).isFalse();
        assertThat(thread.latestSnapshot().running()).isFalse();
    }

    /** Playing backwards from 30 steps, some 10 units back. */
    private void playingBackward() {
        pausedWithHistoryAndEvents(5, 30);
        thread.setSpeed(0.5);
        thread.playBackward();
        thread.tick();
        tickAfter(20);
        assertThat(thread.playingBackward()).isTrue();
    }

    @Test
    void readingWhilePlayingBackwardAnswersTheInstantShownAndLeavesItPlaying() {
        playingBackward();
        SimulationSnapshot shown = thread.latestSnapshot();
        long head = thread.latestHistory().head().orElseThrow().time();

        CompletableFuture<RequestReport> report = thread.report();
        CompletableFuture<HistorySummary> history = thread.requestHistorySummary();
        CompletableFuture<Optional<MemoryContents>> memory = thread.requestMemoryContents("f");
        CompletableFuture<SimulationSnapshot> published = thread.published();
        thread.tick();

        assertThat(thread.playingBackward()).isTrue();
        assertThat(thread.latestSnapshot()).isSameAs(shown);
        assertThat(published.join()).isSameAs(shown);
        assertThat(memory.join()).as("not a memory").isEmpty();
        assertThat(report.join().status()).isEqualTo(RequestReport.Status.COMPLETED);
        assertThat(report.join().snapshot().running()).isTrue();
        assertThat(Shown.of(report.join().snapshot())).isEqualTo(Shown.of(shown));
        assertThat(report.join().nextEventTime()).as("the next event after the instant shown").isPresent();
        assertThat(history.join().cursor().orElseThrow().time()).isEqualTo(shown.time());
        assertThat(history.join().head().orElseThrow().time()).isEqualTo(head);
    }

    @Test
    void theFilmGoesOnAsIfNobodyHadReadIt() {
        playingBackward();
        AtomicLong unreadNanos = new AtomicLong();
        SimulationThread unread = new SimulationThread(new SimulationEngine(), unreadNanos::get);
        unread.update(clockAndFlipFlop());
        unread.setHistory(true, new HistoryLimits(LIMIT, 5));
        unread.pause();
        unread.tick();
        for (int step = 0; step < 30; step++) {
            unread.advanceToNextEvent();
        }
        unread.setSpeed(0.5);
        unread.playBackward();
        unread.tick();
        unreadNanos.addAndGet(20 * MILLISECOND);
        unread.tick();

        while (unread.playingBackward()) {
            thread.report();
            tickAfter(20);
            unreadNanos.addAndGet(20 * MILLISECOND);
            unread.tick();
            assertThat(Shown.of(thread.latestSnapshot())).isEqualTo(Shown.of(unread.latestSnapshot()));
        }

        assertThat(thread.playingBackward()).isFalse();
    }

    @Test
    void theAisStepsAreRefusedWhilePlayingBackwardAsWhileRunning() {
        playingBackward();
        long time = thread.latestSnapshot().time();

        List<CompletableFuture<RequestReport>> refused = List.of(thread.advanceToNextEventWithin(1, 1_000),
                thread.advanceToNextClockEdgeWithin(ClockEdgeMode.ANY, 1, 1_000), thread.stepWithin(5, 1_000),
                thread.stepWithin(Long.MAX_VALUE, 1_000),
                thread.rewindWithin(RewindKind.EVENT, 1, 1_000).thenApply(RewindReport::report));
        thread.tick();

        assertThat(refused).allSatisfy(answer -> {
            assertThat(answer.join().status()).isEqualTo(RequestReport.Status.REFUSED_WHILE_RUNNING);
            assertThat(answer.join().snapshot().running()).isTrue();
            assertThat(answer.join().snapshot().time()).isEqualTo(time);
        });
        assertThat(thread.playingBackward()).isTrue();
    }

    private void tickTimes(int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            tickAfter(10);
        }
    }

    @Test
    void theSpeedAchievedForwardIsNotSaidWhilePlayingBackwardAndIsMeasuredAgainAfterIt() {
        thread.update(clockAndFlipFlop());
        thread.setHistory(true, HistoryLimits.of(LIMIT));
        thread.setSpeed(10);
        thread.resume();
        tickTimes(100);
        assertThat(thread.achievedUnitsPerMillisecond()).isBetween(9.0, 11.0);

        thread.setSpeed(0.1);
        thread.playBackward();
        tickTimes(100);
        assertThat(thread.playingBackward()).isTrue();
        assertThat(thread.achievedUnitsPerMillisecond()).as("not the speed it ran forward at").isZero();

        thread.setSpeed(10);
        thread.resume();
        for (int tick = 0; tick < 60; tick++) {
            tickAfter(10);
            assertThat(thread.achievedUnitsPerMillisecond()).as("nothing until a window is measured")
                    .satisfiesAnyOf(speed -> assertThat(speed).isZero(),
                            speed -> assertThat(speed).isBetween(9.0, 11.0));
        }
        assertThat(thread.achievedUnitsPerMillisecond()).isBetween(9.0, 11.0);
    }

    /** A part with an event every 5 units that fails once {@code broken}: its replay does not repeat itself. */
    private static FlatComponent breakable(AtomicBoolean broken) {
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
                    }
                }), Map.of());
    }

    /** Playing backwards a circuit whose re-simulation fails from now on. */
    private void playingBackwardUntilItBreaks() {
        AtomicBoolean broken = new AtomicBoolean();
        thread.update(new FlatCircuit(List.of(breakable(broken),
                part("s", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "0"))), List.of()));
        thread.setHistory(true, HistoryLimits.of(LIMIT));
        thread.pause();
        thread.step(200);
        thread.setSpeed(0.5);
        thread.playBackward();
        tickAfter(20);
        tickAfter(20);
        assertThat(thread.playingBackward()).isTrue();
        assertThat(thread.latestSnapshot().time()).isLessThan(200);
        broken.set(true);
    }

    @Test
    void aRequestThatFindsThePlaybackImpossibleToStopThereIsServedWhereItBegan() {
        playingBackwardUntilItBreaks();

        CompletableFuture<RequestReport> inputs = thread.setInputsWithin(
                List.of(new InputAssignment("s", Value.ONE)), 1_000);
        tickAfter(1);
        tickAfter(1);

        assertThat(thread.playingBackward()).isFalse();
        assertThat(inputs).as("whoever waits gets an answer").isCompleted();
        assertThat(inputs.join().snapshot().time()).isEqualTo(200);
        assertThat(inputs.join().snapshot().failure()).as("the failure is said").isPresent();
        assertThat(thread.latestSnapshot().componentState("s")).isEqualTo(new VisibleState.SwitchState(Value.ONE));
    }

    @Test
    void aReadingOfAnInstantThatCannotBeSimulatedAgainIsAnsweredWithTheFailure() {
        playingBackwardUntilItBreaks();

        CompletableFuture<RequestReport> report = thread.report();
        tickAfter(1);

        assertThat(report).isCompletedExceptionally();
        assertThat(thread.playingBackward()).isFalse();
        assertThat(thread.latestSnapshot().failure()).isPresent();
    }
}
