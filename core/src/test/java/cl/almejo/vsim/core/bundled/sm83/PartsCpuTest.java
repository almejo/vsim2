package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.bundled.ExampleChecks;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** The whole CPU made of parts against the Java core, pin by pin and register by register. */
class PartsCpuTest {

    private static final int PROGRAMS = 12;
    private static final int PROGRAM_CYCLES = 1_500;
    /** What the circuit around it may take to answer a read: its address decoder and the memory. */
    private static final int MEMORY_TIME = 10;
    private static final int RESETS = 4;
    /** A program that waits this long is given up: nothing it asked for will come. */
    private static final int LONGEST_WAIT = 100;
    private static final int ENOUGH_CYCLES = 5_000;
    private static final int ENOUGH_INTERRUPTS = 50;

    @Test
    void itsSheetIsDrawnCleanlyWithWiresInSight() {
        assertThat(ExampleChecks.wiringProblems(PartsCpu.body())).isEmpty();
    }

    /** 0 + 1 + … + 10 in a loop, kept in memory and read back. */
    @Test
    void aShortProgramRunsLikeTheJavaCore() {
        CoreComparison comparison = new CoreComparison(ProgramImage.of(
                0x31, 0xFE, 0xFF, 0x3E, 0x00, 0x06, 0x0A, 0x80, 0x05, 0x20, 0xFC, 0xEA, 0x00, 0xC0, 0xAF, 0xFA, 0x00,
                0xC0, 0xF5, 0xC1, 0x76));
        comparison.run(120);
        Sm83State state = comparison.state();
        assertThat(state.registers().a()).isEqualTo(55);
        assertThat(state.registers().b()).isEqualTo(55);
        assertThat(state.mode()).isEqualTo(Sm83State.Mode.HALTED);
    }

    /** Random bytes as programs, with interrupts and the video's DMA coming and going. */
    @Test
    void randomProgramsRunLikeTheJavaCore() {
        Random random = new Random(20261224);
        Tally tally = new Tally();
        long longest = 0;
        for (int program = 0; program < PROGRAMS; program++) {
            CoreComparison comparison = new CoreComparison(programWithInterrupts(random));
            RandomProgram.Surroundings around = new RandomProgram.Surroundings(random);
            run(comparison, tally, PROGRAM_CYCLES, () -> {
                around.next();
                comparison.cycle(around.requests(), around.busReleased(), false);
            });
            assertThat(comparison.sameMemories()).as("memory of program %d", program).isTrue();
            longest = Math.max(longest, comparison.longestCycle());
        }
        tally.assertEnough();
        assertThat(longest).as("from an edge to quiet, inside the time the clock gives")
                .isLessThan(PartsCpuFile.CLOCK_LOW - MEMORY_TIME);
    }

    /** The same at the circuit's clock, whose halves do not wait until everything is quiet. */
    @Test
    void randomProgramsRunLikeTheJavaCoreAtTheClockOfTheCircuit() {
        Random random = new Random(20261225);
        Tally tally = new Tally();
        for (int program = 0; program < PROGRAMS; program++) {
            CoreComparison comparison = new CoreComparison(programWithInterrupts(random));
            RandomProgram.Surroundings around = new RandomProgram.Surroundings(random);
            run(comparison, tally, PROGRAM_CYCLES, () -> {
                around.next();
                comparison.cycleWithTheClockOfTheCircuit(around.requests(), around.busReleased());
            });
            assertThat(comparison.sameMemories()).as("memory of program %d", program).isTrue();
        }
        tally.assertEnough();
    }

    /** RST, IRQ or DMA that no wire reaches counts as 0, as in the Java core. */
    @ParameterizedTest
    @EnumSource(value = Net.class, names = {"RST", "INTERRUPT_REQUESTS", "DMA"})
    void aFreePinCountsAsZero(Net net) {
        int[] memory = ProgramImage.of(RandomProgram.ENABLE_INTERRUPTS);
        ProgramImage.write(memory, RandomProgram.ENABLE_INTERRUPTS.length, 0x3C, 0x18, 0xFD); // INC A; JR to it
        CoreComparison comparison = new CoreComparison(memory);
        comparison.leaveFree(net);
        comparison.run(60);
        assertThat(comparison.state().registers().a()).as("A, counting").isGreaterThan(0x25);
        assertThat(comparison.state().registers().sp()).as("SP, with no interrupt taken").isEqualTo(0xDFF0);
    }

    /**
     * RST in the middle of anything starts again at 0000. The Java core also forgets its high RAM, which the RAM of
     * the CPU made of parts keeps as real ones do, so the program begins by clearing it, as a start ROM would.
     */
    @Test
    void aResetStartsAgainLikeTheJavaCore() {
        Random random = new Random(31);
        int[] memory = RandomProgram.memory(random);
        ProgramImage.write(memory, 0, ProgramImage.CLEAR_HIGH_RAM);
        ProgramImage.write(memory, ProgramImage.CLEAR_HIGH_RAM.length, RandomProgram.ENABLE_INTERRUPTS);
        CoreComparison comparison = new CoreComparison(memory);
        Tally tally = new Tally();
        for (int reset = 0; reset < RESETS; reset++) {
            comparison.run(ProgramImage.CLEARING_CYCLES);
            RandomProgram.Surroundings around = new RandomProgram.Surroundings(random);
            run(comparison, tally, 20 + random.nextInt(100), () -> {
                around.next();
                comparison.cycle(around.requests(), around.busReleased(), false);
            });
            comparison.cycle(0, false, true);
            assertThat(comparison.state().registers().pc()).isZero();
        }
        assertThat(tally.interrupts).as("interrupts taken before the resets").isPositive();
    }

    private static int[] programWithInterrupts(Random random) {
        int[] memory = RandomProgram.memory(random);
        ProgramImage.write(memory, 0, RandomProgram.ENABLE_INTERRUPTS);
        return memory;
    }

    /** What the programs did, for a test that means something. */
    private static final class Tally {

        private int running;
        private int interrupts;

        private void assertEnough() {
            assertThat(running).as("cycles that ran instructions").isGreaterThan(ENOUGH_CYCLES);
            assertThat(interrupts).as("interrupts taken").isGreaterThan(ENOUGH_INTERRUPTS);
        }
    }

    /** Stops earlier at an illegal opcode, where the Java core gives up, and in a program that only waits. */
    private static void run(CoreComparison comparison, Tally tally, int cycles, Runnable cycle) {
        int waited = 0;
        for (int count = 0; count < cycles && !comparison.stoppedByProblem() && waited < LONGEST_WAIT; count++) {
            cycle.run();
            Sm83State state = comparison.state();
            waited = state.mode() == Sm83State.Mode.RUNNING ? 0 : waited + 1;
            tally.running += waited == 0 ? 1 : 0;
            tally.interrupts += state.progress().interruptTaken() == 0 ? 0 : 1;
        }
    }
}
