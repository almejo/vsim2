package cl.almejo.vsim.core.simulation;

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
        assertThat(thread.latestWaveforms().time()).as("the waveforms' «now» goes back").isEqualTo(shown);
        assertThat(thread.latestWaveforms().headTime()).as("the future stays drawn, dimmed").isEqualTo(start);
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
}
