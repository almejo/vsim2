package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What a sound chip makes reaches the listener of the simulation thread while the simulation runs, and only then: a
 * step, a rewind or a pause leaves it silent.
 */
class SimulationThreadSoundTest {

    private static final long MILLISECOND = 1_000_000L;
    /** Of the clock of five units per cycle, 5 243 units are a real millisecond: this machine does 0.95 of them. */
    private static final long MACHINE_NANOS_PER_UNIT = 200;
    private static final double REAL_UNITS_PER_MILLISECOND = 5_243;
    private static final String CHIP = "chip";
    private static final ComponentTypeRegistry STANDARD = StandardComponentTypes.registry();

    private final AtomicLong nanos = new AtomicLong();
    private final SimulationEngine engine = new SimulationEngine();
    /** What a simulated unit costs of real time: none, so the engine is as fast as it likes, unless a test sets it. */
    private long nanosPerUnit;
    private final SimulationThread thread = new SimulationThread(engine,
            () -> nanos.get() + engine.now() * nanosPerUnit);
    private final List<Map<String, int[]>> heard = new ArrayList<>();

    private void chipOnAClock() {
        thread.update(new FlatCircuit(List.of(
                new FlatComponent("k", STANDARD.require(StandardComponentTypes.CLOCK),
                        Map.of("time-up", 2, "time-down", 3)),
                new FlatComponent(CHIP, STANDARD.require(StandardComponentTypes.GAME_BOY_SOUND), Map.of())),
                List.of(new FlatNet("clock", List.of(new FlatPinRef("k", 0), new FlatPinRef(CHIP, 0)), 1, false))));
        thread.setSoundListener(heard::add);
        thread.setSpeed(10_000);
    }

    private void tickAfter(long milliseconds) {
        nanos.addAndGet(milliseconds * MILLISECOND);
        thread.tick();
    }

    private int frameCount() {
        return heard.stream().mapToInt(frames -> frames.get(CHIP).length).sum();
    }

    @Test
    void whileItRunsTheListenerHearsTheChipsFrames() {
        chipOnAClock();
        thread.resume();
        tickAfter(0);
        tickAfter(10);
        tickAfter(10);

        assertThat(frameCount()).isPositive();
    }

    @Test
    void aStepAndAPauseAreSilent() {
        chipOnAClock();
        thread.pause();
        tickAfter(0);

        thread.step(100_000);
        for (int tick = 0; tick < 5; tick++) {
            tickAfter(10);
        }
        thread.advanceToNextEvent();
        tickAfter(10);

        assertThat(heard).isEmpty();
    }

    private void findTheShare() {
        for (int tick = 0; tick < 1_000 && thread.steadySoundShare().isEmpty(); tick++) {
            tickAfter(1);
        }
    }

    /** The machine is twice as fast from here on, its clock going on from where it was. */
    private void giveTheMachineTimeToSpare() {
        nanosPerUnit = MACHINE_NANOS_PER_UNIT / 2;
        nanos.addAndGet(engine.now() * nanosPerUnit);
    }

    private void runFor(int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            tickAfter(10);
        }
    }

    private long unitsIn(int ticks) {
        long before = thread.latestSnapshot().time();
        runFor(ticks);
        return thread.latestSnapshot().time() - before;
    }

    @Test
    void theSteadySoundFindsItsShareAndTellsItAndTheChosenSpeedComesBack() {
        List<Double> shares = new ArrayList<>();
        chipOnAClock();
        nanosPerUnit = MACHINE_NANOS_PER_UNIT;
        thread.setSpeed(100);
        thread.setSteadySoundListener(shares::add);
        thread.setSteadySound(true);
        thread.resume();
        tickAfter(0);
        assertThat(thread.steadySoundShare()).isEmpty();
        findTheShare();

        assertThat(shares).allSatisfy(share -> assertThat(share).isBetween(0.85, 0.95)).hasSize(1);
        assertThat(thread.steadySoundShare()).hasValue(shares.getFirst());
        assertThat(thread.speed()).isEqualTo(100);

        thread.setSteadySound(false);
        runFor(5);
        assertThat(thread.steadySoundShare()).isEmpty();
        assertThat(unitsIn(10)).isBetween(9_000L, 11_000L);
    }

    @Test
    void aShortReserveLowersTheShareOfAMachineWithoutRoomAndTellsIt() {
        List<Double> shares = new ArrayList<>();
        chipOnAClock();
        nanosPerUnit = MACHINE_NANOS_PER_UNIT;
        thread.setSteadySoundListener(shares::add);
        thread.setSteadySound(true);
        thread.resume();
        findTheShare();
        double before = thread.steadySoundShare().orElseThrow();
        shares.clear();

        nanosPerUnit = MACHINE_NANOS_PER_UNIT + 7; // it can still hold the share, but only just
        thread.soundReserveShort();
        for (int tick = 0; tick < 100_000 && shares.isEmpty(); tick++) {
            nanos.addAndGet(MILLISECOND / 10);
            thread.tick();
        }

        assertThat(shares).hasSize(1);
        assertThat(shares.getFirst()).isBetween(before - 0.06, before - 0.01);
    }

    @Test
    void aLateTickIsMadeUpForSoTheSteadySpeedHolds() {
        chipOnAClock();
        nanosPerUnit = MACHINE_NANOS_PER_UNIT;
        thread.setSteadySound(true);
        thread.resume();
        findTheShare();
        double share = thread.steadySoundShare().orElseThrow();
        giveTheMachineTimeToSpare();
        long start = nanos.get() + engine.now() * nanosPerUnit;
        long before = engine.now();
        for (int round = 0; round < 100; round++) {
            tickAfter(25);
            for (int tick = 0; tick < 20; tick++) {
                tickAfter(1);
            }
        }

        double milliseconds = (nanos.get() + engine.now() * nanosPerUnit - start) / (double) MILLISECOND;
        double unitsPerMillisecond = (engine.now() - before) / milliseconds;
        assertThat(thread.steadySoundShare().orElseThrow()).isGreaterThanOrEqualTo(share);
        assertThat(unitsPerMillisecond).isGreaterThan(0.98 * share * REAL_UNITS_PER_MILLISECOND);
    }

    @Test
    void aHoldKeepsTheSteadyShare() {
        chipOnAClock();
        nanosPerUnit = MACHINE_NANOS_PER_UNIT;
        thread.setSteadySound(true);
        thread.resume();
        findTheShare();
        double share = thread.steadySoundShare().orElseThrow();

        thread.setHeld(true);
        runFor(50);
        thread.setHeld(false);
        runFor(5);

        assertThat(thread.steadySoundShare()).hasValue(share);
    }

    @Test
    void aPauseForgetsWhatTheSteadySpeedStillOwed() {
        chipOnAClock();
        nanosPerUnit = MACHINE_NANOS_PER_UNIT;
        thread.setSteadySound(true);
        thread.resume();
        findTheShare();
        double share = thread.steadySoundShare().orElseThrow();
        tickAfter(100); // more than one tick can run: the rest is owed
        thread.pause();
        tickAfter(1);
        giveTheMachineTimeToSpare();
        thread.resume();

        assertThat(unitsIn(1)).isLessThan((long) (1.2 * 10 * share * REAL_UNITS_PER_MILLISECOND));
    }

    private void searchTheNextInstruction() {
        thread.searchNetChange(new InstructionRequest("cpu", "Núcleo", false));
        tickAfter(1);
        for (int tick = 0; tick < 1_000 && thread.netChangeProgress().isPresent(); tick++) {
            tickAfter(1);
        }
        assertThat(thread.netChangeProgress()).isEmpty();
    }

    @Test
    void aCpuButtonsSearchAndPlayKeepTheSteadySpeedWithoutLookingForItAgain() {
        List<Double> shares = new ArrayList<>();
        thread.update(new FlatCircuit(List.of(
                new FlatComponent("k", STANDARD.require(StandardComponentTypes.CLOCK),
                        Map.of("time-up", 2, "time-down", 3)),
                new FlatComponent(CHIP, STANDARD.require(StandardComponentTypes.GAME_BOY_SOUND), Map.of()),
                TestCpu.of("cpu", 0, 4)),
                List.of(new FlatNet("clock", List.of(new FlatPinRef("k", 0), new FlatPinRef(CHIP, 0),
                        new FlatPinRef("cpu", 0)), 1, false))));
        thread.setSoundListener(heard::add);
        nanosPerUnit = MACHINE_NANOS_PER_UNIT;
        thread.setSteadySoundListener(shares::add);
        thread.setSteadySound(true);
        thread.resume();
        findTheShare();
        double share = thread.steadySoundShare().orElseThrow();
        shares.clear();

        searchTheNextInstruction();
        assertThat(thread.steadySoundShare()).hasValue(share);
        thread.resume();
        tickAfter(10);

        assertThat(thread.steadySoundShare()).hasValue(share);
        assertThat(shares).isEmpty();
    }
}
