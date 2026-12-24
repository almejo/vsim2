package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.bundled.ExampleChecks;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** The whole CPU made of parts against the Java core, pin by pin and register by register. */
class PartsCpuTest {

    private static final int ADDRESSES = 0x10000;
    private static final int PROGRAMS = 6;
    private static final int PROGRAM_CYCLES = 1_500;
    /** What the circuit around it may take to answer a read: its address decoder and the memory. */
    private static final int MEMORY_TIME = 10;
    private static final int RESETS = 4;
    /** DI; LD HL,FFFE; XOR A; then LD (HL−),A; BIT 7,L; JR NZ until FF80 is 0. */
    private static final int[] CLEAR_HIGH_RAM = {0xF3, 0x21, 0xFE, 0xFF, 0xAF, 0x32, 0xCB, 0x7D, 0x20, 0xFB};
    /** What that takes: 5 cycles, 127 rounds of 7 and one less for the last jump. */
    private static final int CLEARING_CYCLES = 5 + 127 * 7 - 1;

    private static int[] program(int... bytes) {
        int[] memory = new int[ADDRESSES];
        System.arraycopy(bytes, 0, memory, 0, bytes.length);
        return memory;
    }

    @Test
    void itsSheetIsDrawnCleanlyWithWiresInSight() {
        assertThat(ExampleChecks.wiringProblems(PartsCpu.body())).isEmpty();
    }

    /** 0 + 1 + … + 10 in a loop, kept in memory and read back. */
    @Test
    void aShortProgramRunsLikeTheJavaCore() {
        CoreComparison comparison = new CoreComparison(program(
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
        long longest = 0;
        for (int program = 0; program < PROGRAMS; program++) {
            CoreComparison comparison = new CoreComparison(RandomProgram.memory(random));
            runWithInterruptsAndDma(comparison, random, PROGRAM_CYCLES);
            longest = Math.max(longest, comparison.longestCycle());
        }
        assertThat(longest).as("from an edge to quiet, inside the time the clock gives")
                .isLessThan(PartsCpuFile.CLOCK_LOW - MEMORY_TIME);
    }

    /**
     * RST in the middle of anything starts again at 0000. The Java core also forgets its high RAM, which the RAM of
     * the CPU made of parts keeps as real ones do, so the program begins by clearing it, as a start ROM would.
     */
    @Test
    void aResetStartsAgainLikeTheJavaCore() {
        Random random = new Random(31);
        int[] memory = RandomProgram.memory(random);
        System.arraycopy(CLEAR_HIGH_RAM, 0, memory, 0, CLEAR_HIGH_RAM.length);
        CoreComparison comparison = new CoreComparison(memory);
        for (int reset = 0; reset < RESETS; reset++) {
            comparison.run(CLEARING_CYCLES);
            runWithInterruptsAndDma(comparison, random, 20 + random.nextInt(100));
            comparison.cycle(0, false, true);
            assertThat(comparison.state().registers().pc()).isZero();
        }
    }

    /** Stops earlier at an illegal opcode, where the Java core gives up. */
    private static void runWithInterruptsAndDma(CoreComparison comparison, Random random, int cycles) {
        int requests = 0;
        boolean busReleased = false;
        for (int cycle = 0; cycle < cycles && !comparison.stoppedByProblem(); cycle++) {
            requests = random.nextInt(8) == 0 ? random.nextInt(32) : requests;
            busReleased = random.nextInt(40) == 0 ? !busReleased : busReleased;
            comparison.cycle(requests, busReleased, false);
        }
    }
}
