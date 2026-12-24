package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.computer.sm83.Sm83State;
import cl.almejo.vsim.core.simulation.SimulationEngine;
import cl.almejo.vsim.core.simulation.history.RewindKind;
import cl.almejo.vsim.core.value.Value;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * «Volver atrás» in the CPU made of parts, from the middle of an instruction, of an interrupt's dispatch and after
 * writes to its high RAM: going forward again gives the same pins of both CPUs and the same registers at every instant.
 *
 * <p>Going forward by itself, the history gives DI the bytes it logged, so the memories outside, which are not in it,
 * play no part. Driving the cycles again after going back does use them, and they are put back first.
 */
class PartsCpuHistoryTest {

    private static final long HISTORY_BYTES = 512L * 1024 * 1024;
    private static final int EVENTS_PER_PHOTO = 2_000;
    private static final int CYCLES = 160;
    /** A request for the LCD every this many cycles, held until it is taken. */
    private static final int CYCLES_BETWEEN_REQUESTS = 37;
    private static final int LCD = 0x02;
    /** Time with nothing happening between two cycles, so that each has moments of its own. */
    private static final long GAP = 10;
    private static final int CALL = 0xCD;
    private static final int INCREMENT_AT_HL = 0x34;

    /** One cycle of the first run: when it began and ended, what was written before it and the state after it. */
    private record Cycle(long start, long end, int writesBefore, int requests, Sm83State state) {
    }

    private static final CoreComparison COMPARISON = new CoreComparison(ProgramImage.of());

    private final SimulationEngine engine = COMPARISON.engine();
    private final NavigableMap<Long, List<Value>> trace = new TreeMap<>();
    private final List<Cycle> run = new ArrayList<>();
    private int pending;

    /**
     * A loop that counts at FF90, pushes, writes and counts outside and calls, interrupted by the LCD; run once with
     * the history on and every instant noted.
     */
    @BeforeEach
    void runOnce() {
        ProgramImage image = ProgramImage.withClearedMemory().emit(0x31).word(0xD000);
        image.emit(0x3E, LCD, 0xE0, 0xFF, 0xFB);
        int start = image.address();
        image.emit(0x21).word(0xFF90);
        image.emit(INCREMENT_AT_HL, 0x7E, 0xF5, 0xEA).word(0xC000);
        image.emit(CALL).word(start + 18);
        image.emit(0x21).word(0xC001);
        image.emit(INCREMENT_AT_HL, 0x18, 0xEE, 0xC9);
        COMPARISON.load(image.memory());
        while (COMPARISON.state().instruction().address() != start) {
            COMPARISON.cycle(0, false, false);
        }
        engine.setEventsPerPhoto(EVENTS_PER_PHOTO);
        engine.setHistoryEnabled(true, HISTORY_BYTES);
        COMPARISON.onInstant(() -> trace.put(engine.now(), COMPARISON.signals()));
        for (int cycle = 0; cycle < CYCLES; cycle++) {
            pending |= cycle % CYCLES_BETWEEN_REQUESTS == CYCLES_BETWEEN_REQUESTS - 1 ? LCD : 0;
            run.add(cycleOnce(pending));
        }
        COMPARISON.onInstant(() -> {
        });
    }

    /** Back to the newest instant, between two cycles, so the next test starts from there, and no history. */
    @AfterEach
    void leaveNoHistory() {
        engine.goToTime(Long.MAX_VALUE);
        engine.setHistoryEnabled(false, HISTORY_BYTES);
        COMPARISON.onInstant(() -> {
        });
    }

    private Cycle cycleOnce(int requests) {
        long start = engine.now();
        int writes = COMPARISON.writes();
        COMPARISON.cycle(requests, false, false);
        Sm83State state = COMPARISON.state();
        pending &= ~state.progress().interruptTaken();
        engine.advance(GAP);
        return new Cycle(start, engine.now(), writes, requests, state);
    }

    /** The first cycle after the tenth whose state passes {@code wanted}. */
    private int cycleWhere(Predicate<Sm83State> wanted) {
        for (int index = 10; index < run.size(); index++) {
            if (wanted.test(run.get(index).state())) {
                return index;
            }
        }
        throw new AssertionError("no such cycle");
    }

    /** An instant in the middle of the cycle, with the ALU and the wires still at work. */
    private long middleOf(int cycle) {
        List<Long> instants = new ArrayList<>(trace.subMap(run.get(cycle).start(), false,
                run.get(cycle).end(), false).keySet());
        assertThat(instants).hasSizeGreaterThan(3);
        return instants.get(instants.size() / 2);
    }

    /** Lets the history take the engine forward through every instant after now, comparing each with the first run. */
    private void assertGoingForwardRepeats() {
        long from = engine.now();
        assertThat(trace.tailMap(from, false)).as("something to repeat").isNotEmpty();
        trace.tailMap(from, false).forEach((instant, signals) -> {
            engine.runUntil(instant);
            engine.takePauseRequest();
            assertThat(COMPARISON.signals()).as("at %d, gone back to %d", instant, from).isEqualTo(signals);
        });
    }

    private void goBackInto(int cycle) {
        long instant = middleOf(cycle);
        engine.goToTime(instant);
        assertThat(engine.now()).isEqualTo(instant);
        assertThat(COMPARISON.signals()).isEqualTo(trace.get(instant));
        assertThat(COMPARISON.signals()).isNotEqualTo(trace.lastEntry().getValue());
    }

    private static boolean isCallInItsFourthCycle(Sm83State state) {
        return state.instruction().opcode() == CALL && state.instruction().cycle() == 4;
    }

    private static boolean isHalfWayThroughADispatch(Sm83State state) {
        return state.servedInterrupt() != 0 && state.instruction().cycle() == 3;
    }

    private static boolean isWritingTheHighRam(Sm83State state) {
        return state.instruction().opcode() == INCREMENT_AT_HL && state.instruction().cycle() == 3
                && state.progress().lastAccess().address() == 0xFF90;
    }

    @Test
    void goingBackIntoAnInstructionAnInterruptOrAfterAHighRamWriteRepeatsTheSameTrace() {
        for (Predicate<Sm83State> point : List.<Predicate<Sm83State>>of(PartsCpuHistoryTest::isCallInItsFourthCycle,
                PartsCpuHistoryTest::isHalfWayThroughADispatch, PartsCpuHistoryTest::isWritingTheHighRam)) {
            int cycle = cycleWhere(point);
            goBackInto(cycle);
            assertGoingForwardRepeats();
            goBackInto(cycle + 1);
            assertGoingForwardRepeats();
        }
    }

    @Test
    void steppingBackByEventsRepeatsTheSameTrace() {
        for (int steps : new int[] {2, 7, 300, 3_000}) {
            long before = engine.now();
            assertThat(engine.rewind(RewindKind.EVENT, steps)).isPresent();
            assertThat(engine.now()).isLessThan(before);
            assertGoingForwardRepeats();
        }
    }

    /** Back to just before a cycle and then clicking on: the future is dropped and the cycles run anew. */
    @Test
    void drivingTheCyclesAgainAfterGoingBackRepeatsThemInBothCpus() {
        for (Predicate<Sm83State> point : List.<Predicate<Sm83State>>of(PartsCpuHistoryTest::isWritingTheHighRam,
                PartsCpuHistoryTest::isHalfWayThroughADispatch, PartsCpuHistoryTest::isCallInItsFourthCycle)) {
            int first = cycleWhere(point);
            engine.goToTime(run.get(first).start() - 1);
            COMPARISON.undoWrites(run.get(first).writesBefore());
            NavigableMap<Long, List<Value>> again = new TreeMap<>();
            COMPARISON.onInstant(() -> again.put(engine.now(), COMPARISON.signals()));
            engine.advance(run.get(first).start() - engine.now());
            for (Cycle cycle : run.subList(first, run.size())) {
                assertThat(cycleOnce(cycle.requests()).state()).isEqualTo(cycle.state());
            }
            COMPARISON.onInstant(() -> {
            });
            assertThat(again).containsExactlyEntriesOf(trace.tailMap(run.get(first).start(), false));
        }
    }

    /** After going back something else happens: an interrupt that was not there. Both CPUs still agree. */
    @Test
    void anInterruptAskedAfterGoingBackReachesBothCpusAlike() {
        int first = cycleWhere(PartsCpuHistoryTest::isCallInItsFourthCycle);
        engine.goToTime(run.get(first).start() - 1);
        COMPARISON.undoWrites(run.get(first).writesBefore());
        engine.advance(run.get(first).start() - engine.now());
        pending = LCD;
        boolean taken = false;
        for (int cycle = 0; cycle < CYCLES_BETWEEN_REQUESTS; cycle++) {
            taken |= cycleOnce(pending).state().progress().interruptTaken() == LCD;
        }
        assertThat(taken).isTrue();
    }
}
