package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import cl.almejo.vsim.core.value.Value;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Going to a time through the simulation thread («arrastrar las ondas», spec 2026-12-16-arrastrar-ondas-design §4.1):
 * only the newest time asked for is simulated, one per tick, and all that is published is of that instant.
 */
class SimulationThreadTravelTest {

    private static final long LIMIT = 64L * 1024 * 1024;
    private static final long MILLISECOND = 1_000_000L;
    private static final ComponentTypeRegistry STANDARD = StandardComponentTypes.registry();

    private final AtomicLong nanos = new AtomicLong();
    private final SimulationEngine engine = new SimulationEngine();
    private final SimulationThread thread = new SimulationThread(engine, nanos::get);

    private static FlatComponent part(String id, String typeId, Map<String, Object> parameters) {
        return new FlatComponent(id, STANDARD.require(typeId), parameters);
    }

    /** Clock k (edges at 3, 5, 8, 10…) on its net, and switch s (at 0). */
    private static FlatCircuit clockAndSwitch() {
        return new FlatCircuit(List.of(
                part("k", StandardComponentTypes.CLOCK, Map.of("time-up", 2, "time-down", 3)),
                part("s", StandardComponentTypes.SWITCH, Map.of(StandardComponentTypes.VALUE, "0"))), List.of(
                new FlatNet("clock", List.of(new FlatPinRef("k", 0)), 1, false),
                new FlatNet("d", List.of(new FlatPinRef("s", 0)), 1, false)));
    }

    /** The circuit with the history on, paused at t = 100; the switch went to 1 at t = 50. */
    private void pausedAtOneHundred() {
        thread.update(clockAndSwitch(), Map.of("clock", "clock", "d", "d"));
        thread.setHistory(true, HistoryLimits.of(LIMIT));
        thread.pause();
        thread.step(50);
        thread.takeLiveValues(Map.of("s", Map.of(StandardComponentTypes.VALUE, "1")));
        thread.step(50);
        tick();
        assertThat(shownTime()).isEqualTo(100);
    }

    private void tick() {
        nanos.addAndGet(20 * MILLISECOND);
        thread.tick();
    }

    private long shownTime() {
        return thread.latestSnapshot().time();
    }

    private Value switchValue() {
        return ((VisibleState.SwitchState) thread.latestSnapshot().componentState("s")).value();
    }

    @Test
    void aHundredTimesAskedBeforeATickAreOneLandingAtTheLast() {
        pausedAtOneHundred();

        for (int time = 99; time >= 0; time--) {
            thread.goToTime(time);
        }
        thread.goToTime(31);

        assertThat(thread.pendingRequests()).isEqualTo(1);
        tick();
        assertThat(shownTime()).isEqualTo(31);
        assertThat(thread.pendingRequests()).isZero();
    }

    @Test
    void aTimeAskedAfterAnotherRequestWaitsForItsTurnAndEachOneIsShownInItsOwnTick() {
        pausedAtOneHundred();

        thread.goToTime(40);
        thread.interact("s");
        thread.goToTime(20);

        assertThat(thread.pendingRequests()).isEqualTo(3);
        tick();
        assertThat(shownTime()).isEqualTo(40);
        assertThat(switchValue()).isEqualTo(Value.ZERO);
        tick();
        assertThat(shownTime()).isEqualTo(20);
        assertThat(thread.latestHistory().head().orElseThrow().time()).as("the click at 40 discarded what followed")
                .isEqualTo(40);
    }

    @Test
    void aTimeAskedOnceTheLastOneWasServedIsANewRequest() {
        pausedAtOneHundred();
        thread.goToTime(40);
        tick();

        thread.goToTime(60);

        assertThat(thread.pendingRequests()).isEqualTo(1);
        tick();
        assertThat(shownTime()).isEqualTo(60);
    }

    @Test
    void whileRunningItIsIgnored() {
        pausedAtOneHundred();
        thread.resume();
        tick();

        thread.goToTime(20);
        tick();

        assertThat(thread.latestSnapshot().running()).isTrue();
        assertThat(shownTime()).isGreaterThanOrEqualTo(100);
    }

    @Test
    void aPlaybackGoingOnStopsFirst() {
        pausedAtOneHundred();
        thread.setSpeed(0.5);
        thread.playBackward();
        tick();
        tick();
        assertThat(thread.playingBackward()).isTrue();

        thread.goToTime(20);
        tick();

        assertThat(thread.playingBackward()).isFalse();
        assertThat(thread.latestSnapshot().running()).isFalse();
        assertThat(shownTime()).isEqualTo(20);
        assertThat(thread.latestHistory().head().orElseThrow().time()).isEqualTo(100);
        assertThat(thread.latestStep()).as("the playback's own step is no longer the last thing done").isEmpty();
    }

    @Test
    void allThatIsPublishedIsOfThatInstantAndNoStepIs() {
        pausedAtOneHundred();
        assertThat(thread.latestStep()).isPresent();

        thread.goToTime(31);
        tick();

        assertThat(thread.latestStep()).isEmpty();
        assertThat(shownTime()).isEqualTo(31);
        assertThat(thread.latestSnapshot().running()).isFalse();
        assertThat(thread.latestNextEventTime()).hasValue(33);
        assertThat(thread.latestPendingComponents()).containsExactly("k");
        assertThat(thread.latestWaveforms().time()).isEqualTo(31);
        assertThat(thread.latestWaveforms().headTime()).isEqualTo(100);
        assertThat(thread.latestHistory().cursor().orElseThrow().time()).isEqualTo(31);
        assertThat(thread.latestHistory().hasFuture()).isTrue();

        thread.goToTime(100);
        tick();

        assertThat(thread.latestWaveforms().headTime()).isEqualTo(thread.latestWaveforms().time()).isEqualTo(100);
        assertThat(thread.latestHistory().hasFuture()).isFalse();
        assertThat(thread.latestStep()).isEmpty();
    }

    @Test
    void theListenerHearsTheSwitchesAsTheyWereThere() {
        List<Object> heard = new ArrayList<>();
        thread.setRewoundLiveValuesListener(values -> heard.add(values.get("s").get(StandardComponentTypes.VALUE)));
        pausedAtOneHundred();

        thread.goToTime(49);
        tick();
        thread.goToTime(30);
        tick();
        thread.goToTime(50);
        tick();

        assertThat(heard).as("told when it changes, backward and forward").containsExactly("0", "1");
    }

    @Test
    void withTheHistoryOffItStaysWhereItWasAndGoesOnWorking() {
        thread.update(clockAndSwitch());
        thread.pause();
        thread.step(20);
        tick();
        long step = thread.latestStep().orElseThrow().sequence();

        thread.goToTime(5);
        tick();

        assertThat(shownTime()).isEqualTo(20);
        assertThat(thread.latestStep().orElseThrow().sequence()).isEqualTo(step);
        thread.advanceToNextEvent();
        tick();
        assertThat(shownTime()).isEqualTo(23);
    }

    @Test
    void aFailureOnTheWayLeavesItPausedWhereItWasAndItGoesOnWorking() {
        AtomicBoolean broken = new AtomicBoolean();
        thread.update(new FlatCircuit(List.of(EngineGoToTimeTest.breakable(broken)), List.of()));
        thread.setHistory(true, HistoryLimits.of(LIMIT));
        thread.pause();
        thread.step(200);
        tick();
        broken.set(true);

        thread.goToTime(40);
        tick();

        assertThat(thread.latestSnapshot().failure()).as("it is said").isPresent();
        assertThat(thread.latestSnapshot().running()).isFalse();
        assertThat(shownTime()).isEqualTo(200);
        broken.set(false);
        thread.goToTime(40);
        tick();
        assertThat(shownTime()).isEqualTo(40);
    }

    @Test
    void releasingTheKeptStatesForgetsThemAndLeavesAPlaybackGoingOn() {
        pausedAtOneHundred();
        thread.goToTime(40);
        tick();
        assertThat(engine.keptStatesBytes()).isPositive();
        thread.playBackward();
        thread.releaseKeptStates();

        tick();

        assertThat(engine.keptStatesBytes()).isZero();
        assertThat(thread.playingBackward()).isTrue();
        assertThat(thread.pendingRequests()).isZero();
    }
}
