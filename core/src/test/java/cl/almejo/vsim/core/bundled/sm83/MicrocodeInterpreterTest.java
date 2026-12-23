package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.computer.sm83.Sm83Access;
import cl.almejo.vsim.core.computer.sm83.Sm83Bus;
import cl.almejo.vsim.core.computer.sm83.Sm83Core;
import cl.almejo.vsim.core.computer.sm83.Sm83HighRam;
import cl.almejo.vsim.core.computer.sm83.Sm83Options;
import cl.almejo.vsim.core.computer.sm83.Sm83State;
import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * The microcode against the Java core, cycle by cycle: the same bus access, registers, IME, mode and acknowledged
 * interrupt after every cycle, each with its own memory.
 */
class MicrocodeInterpreterTest {

    private static final int OPCODES = 256;
    private static final int PREFIX = 0xCB;
    private static final int FLAG_VALUES = 16;
    private static final int STARTS_PER_FLAGS = 12;
    private static final int LONGEST_INSTRUCTION = 6;
    private static final int PROGRAMS = 1_500;
    private static final int PROGRAM_CYCLES = 400;
    /** Values where carries, borrows and signs change. */
    private static final int[] EDGES = {0x00, 0x01, 0x09, 0x0F, 0x10, 0x7F, 0x80, 0x99, 0x9A, 0xF0, 0xFE, 0xFF};

    /** 64 KB where A000–BFFF answers nobody. */
    private static final class Memory implements Sm83Bus {
        private final int[] bytes = new int[0x10000];

        @Override
        public int read(int address) {
            return address >= 0xA000 && address < 0xC000 ? UNANSWERED : bytes[address];
        }

        @Override
        public void write(int address, int value) {
            bytes[address] = value;
        }
    }

    /** What must be equal after a cycle. */
    private record Observed(Sm83Access access, Sm83State.Registers registers, boolean interruptsEnabled,
                            Sm83State.Mode mode, int interruptTaken) {
    }

    /** Both processors from one start. */
    private static final class Pair {
        private final Memory coreMemory = new Memory();
        private final Memory interpreterMemory = new Memory();
        private final Sm83Core core = new Sm83Core(new Sm83Options(0, Sm83Options.StartRegisters.ZERO, true, true));
        private final MicrocodeInterpreter interpreter = new MicrocodeInterpreter();
        private String firstInstruction = "";

        void store(int address, int value) {
            coreMemory.bytes[address & 0xFFFF] = value;
            interpreterMemory.bytes[address & 0xFFFF] = value;
        }

        void start(Sm83State.Registers registers, boolean interruptsEnabled, Sm83HighRam highRam) {
            Sm83State.Progress progress = new Sm83State.Progress(false, false, -1, -1, 0, 0,
                    Sm83Access.none(registers.pc()), 0);
            core.restore(new Sm83State(registers, interruptsEnabled, Sm83State.Mode.RUNNING, null,
                    new Sm83State.Instruction(registers.pc(), 0, false, 0, 0), progress, highRam,
                    Sm83State.NO_ADDRESS));
            interpreter.start(registers, interruptsEnabled, highRam);
        }

        void cycle(int requests, boolean busReleased) {
            core.cycle(coreMemory, requests, busReleased);
            interpreter.cycle(interpreterMemory, requests, busReleased);
            Sm83State state = core.state();
            Observed expected = new Observed(core.lastAccess(), state.registers(), state.ime(), state.mode(),
                    core.interruptTaken());
            Observed actual = new Observed(interpreter.lastAccess(), interpreter.registers(),
                    interpreter.interruptsEnabled(), interpreter.mode(), interpreter.interruptTaken());
            if (!actual.equals(expected)) {
                assertThat(actual).as("%s, %s", firstInstruction, state.instruction()).isEqualTo(expected);
            }
        }

        void sameMemory() {
            assertThat(Arrays.equals(interpreterMemory.bytes, coreMemory.bytes)).as(firstInstruction).isTrue();
            assertThat(interpreter.highRam()).as(firstInstruction).isEqualTo(core.state().highRam());
        }

        boolean stoppedByProblem() {
            return core.state().mode() == Sm83State.Mode.STOPPED_BY_PROBLEM;
        }
    }

    private static int edge(Random random) {
        return random.nextInt(3) == 0 ? random.nextInt(256) : EDGES[random.nextInt(EDGES.length)];
    }

    /** Random bytes at FF80–FFFE and in IE. */
    private static Sm83HighRam highRam(Random random) {
        Sm83HighRam contents = Sm83HighRam.empty();
        for (int address = Sm83HighRam.FIRST_ADDRESS; address <= Sm83HighRam.INTERRUPT_ENABLE_ADDRESS; address++) {
            contents = contents.with(address, edge(random));
        }
        return contents;
    }

    private static Sm83State.Registers registers(Random random, int flags, int programCounter) {
        return new Sm83State.Registers(edge(random), flags, edge(random), edge(random), edge(random), edge(random),
                edge(random), edge(random), edge(random) << 8 | edge(random), programCounter);
    }

    private static void everyOpcodeRuns(boolean prefixed) {
        Random random = new Random(20261223);
        for (int opcode = 0; opcode < OPCODES; opcode++) {
            for (int flags = 0; flags < FLAG_VALUES; flags++) {
                for (int start = 0; start < STARTS_PER_FLAGS; start++) {
                    runOne(random, prefixed, opcode, flags << 4);
                }
            }
        }
    }

    private static void runOne(Random random, boolean prefixed, int opcode, int flags) {
        Pair pair = new Pair();
        pair.firstInstruction = (prefixed ? "CB " : "") + Integer.toHexString(opcode);
        Sm83State.Registers registers = registers(random, flags, 0x4000);
        int address = 0x4000;
        if (prefixed) {
            pair.store(address++, PREFIX);
        }
        pair.store(address++, opcode);
        pair.store(address++, edge(random));
        pair.store(address, edge(random));
        for (int offset = 0; offset < 4; offset++) {
            pair.store((registers.h() << 8 | registers.l()) + offset, edge(random));
            pair.store(registers.sp() + offset, edge(random));
        }
        pair.start(registers, random.nextBoolean(), highRam(random));
        for (int cycle = 0; cycle < LONGEST_INSTRUCTION; cycle++) {
            pair.cycle(0, false);
        }
        pair.sameMemory();
    }

    @Test
    void everyBaseOpcodeRunsLikeTheJavaCore() {
        everyOpcodeRuns(false);
    }

    @Test
    void everyPrefixedOpcodeRunsLikeTheJavaCore() {
        everyOpcodeRuns(true);
    }

    /** Random bytes as a program, with interrupts coming and going and the video's DMA taking the bus at times. */
    @Test
    void randomProgramsWithInterruptsAndDmaRunLikeTheJavaCore() {
        Random random = new Random(83);
        int[] choices = programBytes(random);
        int[] cyclesByMode = new int[Sm83State.Mode.values().length];
        int interruptsTaken = 0;
        for (int program = 0; program < PROGRAMS; program++) {
            Pair pair = new Pair();
            pair.firstInstruction = "program " + program;
            for (int address = 0; address < 0x10000; address++) {
                pair.store(address, choices[random.nextInt(choices.length)]);
            }
            pair.start(registers(random, random.nextInt(FLAG_VALUES) << 4, random.nextInt(0x10000)),
                    random.nextBoolean(), highRam(random));
            int requests = 0;
            boolean busReleased = false;
            for (int cycle = 0; cycle < PROGRAM_CYCLES && !pair.stoppedByProblem(); cycle++) {
                requests = random.nextInt(8) == 0 ? random.nextInt(32) : requests;
                busReleased = random.nextInt(40) == 0 ? !busReleased : busReleased;
                pair.cycle(requests, busReleased);
                cyclesByMode[pair.core.state().mode().ordinal()]++;
                interruptsTaken += pair.core.interruptTaken() == 0 ? 0 : 1;
            }
            pair.cycle(requests, busReleased);
            pair.sameMemory();
        }
        assertThat(cyclesByMode).as("cycles in each mode").doesNotContain(0);
        assertThat(interruptsTaken).isGreaterThan(1_000);
    }

    /**
     * 4 096 bytes to pick a program's from: mostly any byte; EI, DI, HALT, STOP and writes to IE more often than
     * chance, and few illegal opcodes.
     */
    private static int[] programBytes(Random random) {
        int[] favourites = {0xFB, 0xFB, 0xF3, 0x76, 0x10, 0xE0, 0xFF, 0xD9};
        int[] choices = new int[4096];
        for (int index = 0; index < choices.length; index++) {
            int value = random.nextInt(12) == 0 ? favourites[random.nextInt(favourites.length)]
                    : random.nextInt(256);
            boolean illegal = Microcode.rowOf(false, value) == Microcode.ILLEGAL;
            choices[index] = illegal && random.nextInt(10) != 0 ? 0 : value;
        }
        return choices;
    }
}
