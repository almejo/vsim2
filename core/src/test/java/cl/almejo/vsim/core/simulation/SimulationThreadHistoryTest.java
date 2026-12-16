package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.simulation.history.HistoryClearReason;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.simulation.history.HistorySummary;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * «Volver atrás» through the simulation thread (spec 2026-12-14-volver-atras-design §4.4, §4.5, §4.6): the history
 * switch, the published summary, the rewind as a step, its notices, the switches' live values and the AI's rewind.
 */
class SimulationThreadHistoryTest {

    private static final long LIMIT = 64L * 1024 * 1024;
    private static final ComponentTypeRegistry STANDARD = StandardComponentTypes.registry();

    private final AtomicLong nanos = new AtomicLong();
    private final SimulationThread thread = new SimulationThread(new SimulationEngine(), nanos::get);

    private static FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
        return new FlatComponent(id, STANDARD.require(typeId), parameters);
    }

    private static FlatPinRef pin(String componentId, int pinIndex) {
        return new FlatPinRef(componentId, pinIndex);
    }

    /** Clock k (3 low, 2 high) on the clock of a D flip-flop f whose D comes from switch s (at {@code value}). */
    private static FlatCircuit clockAndFlipFlop(String value) {
        return new FlatCircuit(List.of(
                part("k", StandardComponentTypes.CLOCK, Map.of("time-up", 2, "time-down", 3)),
                part("s", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, value)),
                part("f", StandardComponentTypes.FLIP_FLOP_DATA, Map.of())), List.of(
                new FlatNet("clock", List.of(pin("k", 0), pin("f", 2)), 1, false),
                new FlatNet("d", List.of(pin("s", 0), pin("f", 0)), 1, false),
                new FlatNet("q", List.of(pin("f", 1)), 1, false)));
    }

    /** The circuit with the history on, paused, a few clock edges run. */
    private void pausedWithHistoryAndEdges(int edges) {
        thread.update(clockAndFlipFlop("0"));
        thread.setHistory(true, HistoryLimits.of(LIMIT));
        thread.pause();
        thread.tick();
        for (int edge = 0; edge < edges; edge++) {
            thread.advanceToNextClockEdge(ClockEdgeMode.ANY);
            thread.tick();
        }
    }

    @Test
    void theHistoryIsOffUntilSwitchedOnAndTheSummaryIsPublished() {
        thread.update(clockAndFlipFlop("0"));
        thread.tick();
        assertThat(thread.latestHistory().enabled()).isFalse();

        thread.setHistory(true, HistoryLimits.of(LIMIT));
        thread.tick();

        HistorySummary summary = thread.latestHistory();
        assertThat(summary.enabled()).isTrue();
        assertThat(summary.limitBytes()).isEqualTo(LIMIT);
    }

    @Test
    void aRewindGoesBackAsAPublishedStepAndLeavesAFuture() {
        pausedWithHistoryAndEdges(3);
        long before = thread.latestSnapshot().time();
        long stepsBefore = thread.latestStep().orElseThrow().sequence();
        assertThat(thread.latestHistory().canRewind()).isTrue();

        thread.rewind(RewindKind.CLOCK_EDGE);
        thread.tick();

        StepReport step = thread.latestStep().orElseThrow();
        assertThat(step.sequence()).isEqualTo(stepsBefore + 1);
        assertThat(step.result().fromTime()).isEqualTo(before);
        assertThat(step.result().time()).isLessThan(before);
        assertThat(thread.latestSnapshot().time()).as("the snapshot goes back too").isEqualTo(step.result().time());
        assertThat(thread.latestHistory().hasFuture()).isTrue();
        assertThat(thread.latestWaveforms().time()).isEqualTo(step.result().time());
    }

    @Test
    void rewindsQueuedWhileTheThreadWasBusyAreServedAsOneRewindByAsManyAndOneStep() {
        pausedWithHistoryAndEdges(8);
        long before = thread.latestSnapshot().time();
        long stepsBefore = thread.latestStep().orElseThrow().sequence();
        SimulationThread oneByOne = new SimulationThread(new SimulationEngine(), nanos::get);
        List<Long> times = new ArrayList<>();
        for (int edge = 0; edge < 8; edge++) {
            times.add(edgeTime(oneByOne, edge));
        }

        for (int repeat = 0; repeat < 5; repeat++) { // F4 held: key repeats arriving while a rewind runs
            thread.rewind(RewindKind.CLOCK_EDGE);
        }
        thread.tick();

        StepReport step = thread.latestStep().orElseThrow();
        assertThat(step.sequence()).as("one step published, no backlog of five").isEqualTo(stepsBefore + 1);
        assertThat(step.result().fromTime()).isEqualTo(before);
        assertThat(step.result().time()).as("where five rewinds land").isEqualTo(times.get(8 - 1 - 5));
        thread.tick();
        assertThat(thread.latestStep().orElseThrow().sequence()).as("nothing left queued").isEqualTo(stepsBefore + 1);
    }

    @Test
    void queuedRewindsOfDifferentKindsAreNotMerged() {
        pausedWithHistoryAndEdges(6);
        long stepsBefore = thread.latestStep().orElseThrow().sequence();

        thread.rewind(RewindKind.CLOCK_EDGE);
        thread.rewind(RewindKind.CLOCK_EDGE);
        thread.rewind(RewindKind.EVENT);
        thread.rewind(RewindKind.CLOCK_EDGE);
        assertThat(thread.pendingRequests()).as("only the two edges in a row joined").isEqualTo(3);
        for (int rewind = 1; rewind <= 3; rewind++) { // each one is shown in its own tick
            thread.tick();
            assertThat(thread.latestStep().orElseThrow().sequence()).isEqualTo(stepsBefore + rewind);
        }
        assertThat(thread.pendingRequests()).isZero();
    }

    /** The time {@code thread} is at after the {@code edge}-th forward edge step (0 is the first), run on it now. */
    private static long edgeTime(SimulationThread thread, int edge) {
        if (edge == 0) {
            thread.update(clockAndFlipFlop("0"));
            thread.pause();
            thread.tick();
        }
        thread.advanceToNextClockEdge(ClockEdgeMode.ANY);
        thread.tick();
        return thread.latestSnapshot().time();
    }

    @Test
    void aRewindWhileRunningIsIgnoredLikeTheStepsForward() {
        thread.update(clockAndFlipFlop("0"));
        thread.setHistory(true, HistoryLimits.of(LIMIT));
        thread.resume();
        thread.tick();
        nanos.addAndGet(50_000_000L);
        thread.tick();
        assertThat(thread.latestSnapshot().running()).isTrue();
        long before = thread.latestSnapshot().time();

        thread.rewind(RewindKind.EVENT);
        thread.tick();

        assertThat(thread.latestSnapshot().running()).isTrue();
        assertThat(thread.latestSnapshot().time()).isGreaterThanOrEqualTo(before);
        assertThat(thread.latestStep()).isEmpty();
    }

    @Test
    void anInputAfterARewindDiscardsTheFutureWithOneNotice() {
        pausedWithHistoryAndEdges(4);
        thread.rewind(RewindKind.CLOCK_EDGE);
        thread.tick();
        assertThat(thread.latestHistoryNotice()).isEmpty();

        thread.interact("s");
        thread.tick();

        HistoryNotice notice = thread.latestHistoryNotice().orElseThrow();
        assertThat(notice.futureDiscarded()).isTrue();
        assertThat(thread.latestHistory().hasFuture()).isFalse();
        thread.tick();
        assertThat(thread.latestHistoryNotice().orElseThrow().sequence()).as("said once")
                .isEqualTo(notice.sequence());
    }

    @Test
    void reiniciarClearsAHistoryThatKeptSomethingAndSaysWhy() {
        pausedWithHistoryAndEdges(2);

        thread.restart(clockAndFlipFlop("0"), Map.of());
        thread.tick();

        assertThat(thread.latestHistoryNotice().orElseThrow().clearReason()).contains(HistoryClearReason.RESTART);
        assertThat(thread.latestHistory().canRewind()).isFalse();
    }

    @Test
    void anEditThatChangesThePartsClearsWithTheEditReason() {
        pausedWithHistoryAndEdges(2);

        FlatCircuit original = clockAndFlipFlop("0");
        List<FlatComponent> components = new ArrayList<>(original.components());
        components.add(part("lamp", StandardComponentTypes.LED, Map.of()));
        thread.update(new FlatCircuit(components, original.nets()));
        thread.tick();

        assertThat(thread.latestHistoryNotice().orElseThrow().clearReason()).contains(HistoryClearReason.EDIT);
    }

    @Test
    void clearingAHistoryThatKeptNothingSaysNothing() {
        thread.update(clockAndFlipFlop("0"));
        thread.setHistory(true, HistoryLimits.of(LIMIT));
        thread.pause();
        thread.tick();

        thread.restart(clockAndFlipFlop("0"), Map.of());
        thread.tick();

        assertThat(thread.latestHistoryNotice()).as("nothing was lost").isEmpty();
    }

    @Test
    void switchingTheHistoryOffAfterStepsSaysItWasCleared() {
        pausedWithHistoryAndEdges(2);

        thread.setHistory(false, HistoryLimits.of(LIMIT));
        thread.tick();

        assertThat(thread.latestHistoryNotice().orElseThrow().clearReason())
                .contains(HistoryClearReason.TURNED_OFF);
        assertThat(thread.latestHistory().enabled()).isFalse();
    }

    @Test
    void aRewindBeforeALiveValueChangeHandsTheOldParametersToTheListener() {
        List<Map<String, Map<String, Object>>> heard = new ArrayList<>();
        thread.setRewoundLiveValuesListener(heard::add);
        pausedWithHistoryAndEdges(2);
        thread.takeLiveValues(Map.of("s", Map.of(StandardComponentTypes.VALUE, "1")));
        thread.tick();
        thread.advanceToNextClockEdge(ClockEdgeMode.ANY);
        thread.tick();

        thread.rewind(RewindKind.CLOCK_EDGE);
        thread.tick();
        thread.rewind(RewindKind.EVENT);
        thread.tick();

        assertThat(heard).isNotEmpty();
        assertThat(heard.getLast()).containsOnlyKeys("s");
        assertThat(heard.getLast().get("s")).containsEntry(StandardComponentTypes.VALUE, "0");
    }

    @Test
    void handingTheRewoundValuesBackKeepsTheFuture() {
        List<Map<String, Map<String, Object>>> heard = new ArrayList<>();
        thread.setRewoundLiveValuesListener(heard::add);
        pausedWithHistoryAndEdges(2);
        thread.takeLiveValues(Map.of("s", Map.of(StandardComponentTypes.VALUE, "1")));
        thread.tick();
        thread.advanceToNextClockEdge(ClockEdgeMode.ANY);
        thread.tick();
        thread.rewind(RewindKind.CLOCK_EDGE);
        thread.tick();
        thread.rewind(RewindKind.EVENT);
        thread.tick();

        thread.takeLiveValues(heard.getLast());
        thread.tick();

        assertThat(thread.latestHistory().hasFuture()).as("the document agreeing is no input").isTrue();
        assertThat(thread.latestHistoryNotice()).isEmpty();
    }

    @Test
    void theAisRewindIsRefusedWhileRunning() {
        thread.update(clockAndFlipFlop("0"));
        thread.setHistory(true, HistoryLimits.of(LIMIT));
        thread.resume();
        thread.tick();

        CompletableFuture<RewindReport> report = thread.rewindWithin(RewindKind.EVENT, 1, 1_000);
        thread.tick();

        assertThat(report.join().report().status()).isEqualTo(RequestReport.Status.REFUSED_WHILE_RUNNING);
        assertThat(report.join().rewinds()).isZero();
    }

    @Test
    void theAisRewindGoesBackCountStepsWithOneReceipt() {
        pausedWithHistoryAndEdges(4);
        long before = thread.latestSnapshot().time();

        CompletableFuture<RewindReport> report = thread.rewindWithin(RewindKind.CLOCK_EDGE, 2, 1_000);
        thread.tick();

        RequestReport receipt = report.join().report();
        assertThat(receipt.status()).isEqualTo(RequestReport.Status.COMPLETED);
        assertThat(report.join().rewinds()).isEqualTo(2);
        assertThat(receipt.eventsProcessed()).as("going back runs no event forward").isZero();
        assertThat(receipt.fromTime()).isEqualTo(before);
        assertThat(receipt.snapshot().time()).isLessThan(before);
        assertThat(thread.latestStep().orElseThrow().result().time()).isEqualTo(receipt.snapshot().time());
    }

    @Test
    void theAisRewindWithTheHistoryOffMovesNothing() {
        thread.update(clockAndFlipFlop("0"));
        thread.pause();
        thread.tick();
        thread.advanceToNextClockEdge(ClockEdgeMode.ANY);
        thread.tick();
        long before = thread.latestSnapshot().time();

        CompletableFuture<RewindReport> report = thread.rewindWithin(RewindKind.EVENT, 3, 1_000);
        thread.tick();

        assertThat(report.join().report().snapshot().time()).isEqualTo(before);
        assertThat(report.join().rewinds()).isZero();
    }

    @Test
    void theAisRewindToBeforeAnInputOfTheSameTimeCountsAsARewindThoughTheTimeStays() {
        pausedWithHistoryAndEdges(1);
        thread.interact("s");
        thread.tick();
        long before = thread.latestSnapshot().time();

        CompletableFuture<RewindReport> report = thread.rewindWithin(RewindKind.EVENT, 1, 1_000);
        thread.tick();

        assertThat(report.join().rewinds()).isEqualTo(1);
        assertThat(report.join().report().snapshot().time()).isEqualTo(before);
        assertThat(report.join().report().eventsProcessed()).isNotNegative();
        assertThat(thread.latestHistory().hasFuture()).isTrue();
    }

    @Test
    void thePhotoIntervalTravelsWithTheLimit() {
        thread.update(clockAndFlipFlop("0"));
        thread.pause();
        thread.setHistory(true, new HistoryLimits(LIMIT, 4));
        thread.tick();
        long onePhoto = thread.latestHistory().bytes();

        for (int edge = 0; edge < 20; edge++) {
            thread.advanceToNextClockEdge(ClockEdgeMode.ANY);
            thread.tick();
        }

        assertThat(thread.latestHistory().bytes()).as("a photo every 4 events").isGreaterThan(onePhoto);
    }

    @Test
    void theHistorySummaryCanBeAskedForAfterTheEarlierRequests() {
        thread.update(clockAndFlipFlop("0"));
        thread.setHistory(true, HistoryLimits.of(LIMIT));
        CompletableFuture<HistorySummary> summary = thread.requestHistorySummary();

        thread.tick();

        assertThat(summary.join().enabled()).isTrue();
    }
}
