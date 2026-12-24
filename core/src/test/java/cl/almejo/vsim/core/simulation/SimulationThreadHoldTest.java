package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.simulation.history.HistoryLimits;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A held simulation (a circuit nobody is looking at): nothing in it moves by itself, whatever was going on goes on from
 * the same place when it is let go, and whether it runs or is paused is not touched.
 */
class SimulationThreadHoldTest {

    private static final long MILLISECOND = 1_000_000L;
    private static final long LONG_STEP = 2_000_000;
    private static final long EVENT_BUDGET = 1_000_000;
    private static final long LIVED = 2_000;
    private static final HistoryLimits HISTORY = new HistoryLimits(64L * 1024 * 1024, 300);
    private static final String CHIP = "chip";
    private static final ComponentTypeRegistry STANDARD = StandardComponentTypes.registry();

    private final AtomicLong nanos = new AtomicLong();
    /** How much every reading of the clock moves it on: with some, a step or a search takes several ticks. */
    private long nanosPerReading;
    private final SimulationEngine engine = new SimulationEngine();
    private final SimulationThread thread = new SimulationThread(engine, () -> nanos.addAndGet(nanosPerReading));

    /** Clock k changes net n at every unit; switch s is alone on net d. */
    private static FlatCircuit fastClock() {
        return new FlatCircuit(List.of(
                new FlatComponent("k", STANDARD.require(StandardComponentTypes.CLOCK),
                        Map.of("time-up", 1, "time-down", 1)),
                new FlatComponent("s", STANDARD.require(StandardComponentTypes.SWITCH),
                        Map.of(StandardComponentTypes.VALUE, "0"))),
                List.of(new FlatNet("n", List.of(new FlatPinRef("k", 0)), 1, false),
                        new FlatNet("d", List.of(new FlatPinRef("s", 0)), 1, false)));
    }

    private void tickAfter(long milliseconds) {
        nanos.addAndGet(milliseconds * MILLISECOND);
        thread.tick();
    }

    private void ticks(int count) {
        for (int tick = 0; tick < count; tick++) {
            tickAfter(10);
        }
    }

    private long time() {
        return thread.latestSnapshot().time();
    }

    private void running() {
        thread.update(fastClock());
        thread.setSpeed(1);
        thread.resume();
        ticks(3);
        assertThat(time()).isPositive();
    }

    private void pausedAfterLiving() {
        thread.update(fastClock(), Map.of("n", "n", "d", "d"));
        thread.setHistory(true, HISTORY);
        thread.pause();
        thread.tick();
        thread.stepWithin(LIVED, EVENT_BUDGET);
        thread.tick();
        assertThat(time()).isEqualTo(LIVED);
    }

    /** Holds it, and checks that nothing moves and the processor is left alone, still said as moving by itself. */
    private long hold() {
        thread.setHeld(true);
        tickAfter(10);
        long held = time();
        long events = engine.eventsRun();
        ticks(5);
        assertThat(time()).as("nothing moves while held").isEqualTo(held);
        assertThat(engine.eventsRun()).isEqualTo(events);
        assertThat(thread.saturated()).as("the processor is left alone").isFalse();
        assertThat(thread.latestSnapshot().running()).as("what it was doing is not touched").isTrue();
        return held;
    }

    @Test
    void aHeldRunStaysWhereItIsAndGoesOnWithoutCatchingUp() {
        running();

        long held = hold();
        assertThat(thread.achievedUnitsPerMillisecond()).isZero();
        ticks(100);
        thread.setHeld(false);
        tickAfter(10);

        assertThat(time() - held).as("only the time since it was let go").isBetween(1L, 11L);
    }

    @Test
    void aPauseWhileHeldIsShownAtOnceAndStaysAfterwards() {
        running();
        long held = hold();

        thread.pause();
        thread.tick();
        assertThat(thread.latestSnapshot().running()).isFalse();

        thread.setHeld(false);
        ticks(3);
        assertThat(time()).isEqualTo(held);
        assertThat(thread.latestSnapshot().running()).isFalse();
    }

    @Test
    void aStartWhileHeldIsShownAtOnceAndRunsAfterwards() {
        thread.update(fastClock());
        thread.setSpeed(1);
        thread.pause();
        thread.setHeld(true);
        thread.tick();

        thread.resume();
        ticks(3);
        assertThat(thread.latestSnapshot().running()).isTrue();
        assertThat(time()).isZero();

        thread.setHeld(false);
        ticks(2);
        assertThat(time()).isPositive();
    }

    @Test
    void aLongStepGoesOnWhereItWasAndNobodyWaitsForItWhileHeld() {
        nanosPerReading = MILLISECOND;
        thread.update(fastClock());
        thread.tick();
        thread.step(LONG_STEP);
        thread.tick();

        long held = hold();
        assertThat(held).isBetween(1L, LONG_STEP - 1);
        CompletableFuture<SimulationSnapshot> published = thread.published();
        thread.tick();
        assertThat(published).isCompleted();
        assertThat(thread.latestStep()).as("the step has not ended").isEmpty();

        thread.setHeld(false);
        for (int tick = 0; tick < 5_000 && thread.latestStep().isEmpty(); tick++) {
            thread.tick();
        }
        StepResult step = thread.latestStep().orElseThrow().result();
        assertThat(step.fromTime()).isZero();
        assertThat(step.time()).isEqualTo(LONG_STEP);
    }

    @Test
    void aStepAskedWhileHeldWaits() {
        thread.update(fastClock());
        thread.setHeld(true);
        thread.tick();

        thread.step(5);
        ticks(3);
        assertThat(time()).isZero();

        thread.setHeld(false);
        thread.tick();
        assertThat(time()).isEqualTo(5);
    }

    @Test
    void aPlaybackBackwardGoesOnWhereItWas() {
        pausedAfterLiving();
        thread.setSpeed(1);
        thread.playBackward();
        ticks(3);

        long held = hold();
        assertThat(held).isLessThan(LIVED);
        assertThat(thread.playingBackward()).isTrue();

        thread.setHeld(false);
        tickAfter(10);
        assertThat(time()).as("one tick further back, no more").isBetween(held - 12, held - 1);
    }

    @Test
    void aSearchForAWiresChangeGoesOn() {
        nanosPerReading = MILLISECOND;
        pausedAfterLiving();
        thread.searchNetChange(new NetChangeRequest("d", "d", false));
        ticks(3);
        assertThat(thread.netChangeProgress()).isPresent();

        long held = hold();
        assertThat(thread.netChangeProgress()).as("still looking").isPresent();

        thread.setHeld(false);
        ticks(3);
        assertThat(thread.netChangeProgress()).isPresent();
        assertThat(time()).isGreaterThan(held);
    }

    @Test
    void aBudgetedStepOfAPausedCircuitWorksWhileHeld() {
        thread.update(fastClock());
        thread.setHeld(true);
        thread.tick();

        CompletableFuture<RequestReport> report = thread.stepWithin(7, EVENT_BUDGET);
        thread.tick();

        assertThat(report.join().status()).isEqualTo(RequestReport.Status.COMPLETED);
        assertThat(time()).isEqualTo(7);
    }

    @Test
    void aHeldSoundChipIsSilentAndSoundsAgainAfterwards() {
        List<Map<String, int[]>> heard = new ArrayList<>();
        thread.update(new FlatCircuit(List.of(
                new FlatComponent("k", STANDARD.require(StandardComponentTypes.CLOCK),
                        Map.of("time-up", 2, "time-down", 3)),
                new FlatComponent(CHIP, STANDARD.require(StandardComponentTypes.GAME_BOY_SOUND), Map.of())),
                List.of(new FlatNet("clock", List.of(new FlatPinRef("k", 0), new FlatPinRef(CHIP, 0)), 1, false))));
        thread.setSoundListener(heard::add);
        thread.setSpeed(10_000);
        thread.resume();
        ticks(3);
        assertThat(heard).isNotEmpty();

        thread.setHeld(true);
        thread.tick();
        heard.clear();
        ticks(5);
        assertThat(heard).isEmpty();

        thread.setHeld(false);
        ticks(3);
        assertThat(heard).isNotEmpty();
    }
}
