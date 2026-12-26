package cl.almejo.vsim.core.computer.riscv;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Random programs with random interrupts and bytes nobody gives: a core saved and put in a new one at every clock does
 * exactly what the straight run does. The seed is fixed.
 */
class Rv32RandomRunTest {

    private static final long SEED = 32;
    private static final int PROGRAMS = 60;
    private static final int EDGES = 2500;
    private static final int WORDS = 0x4000;
    private static final int WORDS_WITH_A_BAD_BYTE = 600;
    private static final int HANDLER = 0x2000;
    private static final int[] OPCODES = {0x03, 0x0F, 0x13, 0x17, 0x23, 0x2F, 0x2F, 0x33, 0x37, 0x63, 0x67, 0x6F,
        0x73, 0x73};
    private static final int[] REGISTERS_TO_WRITE = {Rv32Csr.MSTATUS, Rv32Csr.MIE, Rv32Csr.MSCRATCH,
        Rv32Csr.MCYCLE, Rv32Csr.MINSTRETH, Rv32Csr.MIP, Rv32Csr.CYCLE, Rv32Csr.MCOUNTEREN};
    private static final int EVERY_INTERRUPT = 0x888;
    /** A stopped core is reset after this many edges in a row, to see that it stays stopped and then starts. */
    private static final int EDGES_STOPPED = 3;

    private final Set<Rv32State.Stage> stages = EnumSet.noneOf(Rv32State.Stage.class);
    private final Set<Rv32MachineState.Mode> modes = EnumSet.noneOf(Rv32MachineState.Mode.class);
    private final Set<Integer> causes = new HashSet<>();

    @Test
    void savingAndRestoringAtEveryClockIsTheStraightRun() {
        Random random = new Random(SEED);
        for (int program = 0; program < PROGRAMS; program++) {
            Rv32Options.UnansweredRead unanswered = program % 5 == 0 ? Rv32Options.UnansweredRead.STOP
                    : Rv32Options.UnansweredRead.ACCESS_FAULT;
            runBoth(random, unanswered);
        }
        assertThat(stages).isEqualTo(EnumSet.allOf(Rv32State.Stage.class));
        assertThat(modes).isEqualTo(EnumSet.allOf(Rv32MachineState.Mode.class));
        assertThat(causes).containsAll(List.of(1, 2, 3, 4, 5, 6, 7, 8, 11, Rv32Cause.INTERRUPT | 3,
                Rv32Cause.INTERRUPT | 7, Rv32Cause.INTERRUPT | 11));
    }

    private void runBoth(Random random, Rv32Options.UnansweredRead unanswered) {
        Rv32Bench straight = new Rv32Bench(unanswered);
        Rv32Bench restored = new Rv32Bench(unanswered);
        fill(random, straight);
        restored.bus.restoreContents(straight.bus.contents());
        for (int index = 0; index < WORDS_WITH_A_BAD_BYTE; index++) {
            int address = random.nextInt(WORDS) * 4;
            straight.bus.leaveUndefined(address, 0b0100);
            restored.bus.leaveUndefined(address, 0b0100);
        }
        prepare(random, straight);
        restored.core.restore(straight.state());
        int stopped = 0;
        for (int edge = 0; edge < EDGES; edge++) {
            Rv32Inputs inputs = new Rv32Inputs(random.nextInt(60) == 0, random.nextInt(30) == 0,
                    random.nextInt(30) == 0);
            stopped = straight.core.isStopped() ? stopped + 1 : 0;
            if (stopped > EDGES_STOPPED) {
                straight.core.reset();
                restored.core.reset();
            }
            straight.core.step(straight.bus, inputs);
            Rv32Core other = new Rv32Core(new Rv32Options(0, unanswered));
            other.restore(restored.state());
            other.step(restored.bus, inputs);
            restored.core.restore(other.state());
            Rv32State state = straight.state();
            assertThat(restored.state()).as("edge %d", edge).isEqualTo(state);
            note(state);
        }
        assertThat(restored.bus.contents()).isEqualTo(straight.bus.contents());
    }

    private void note(Rv32State state) {
        stages.add(state.stage());
        modes.add(state.machine().mode());
        causes.add(state.machine().trap().mcause());
    }

    private static void prepare(Random random, Rv32Bench bench) {
        bench.csr(Rv32Csr.MTVEC, HANDLER).csr(Rv32Csr.MIE, EVERY_INTERRUPT);
        for (int register = 1; register < Rv32Registers.COUNT; register++) {
            bench.register(register, random.nextInt() & ~(random.nextInt(8)));
        }
        if (random.nextBoolean()) {
            bench.mode(Rv32MachineState.Mode.USER);
        }
    }

    /** Random instructions everywhere, and a handler that goes on after the instruction that trapped. */
    private static void fill(Random random, Rv32Bench bench) {
        for (int index = 0; index < WORDS; index++) {
            bench.bus.load(index * 4, random.nextInt(3) == 0 ? random.nextInt() : instruction(random));
        }
        int register = Rv32Assembler.T0;
        bench.bus.load(HANDLER, Rv32Assembler.csrRead(register, Rv32Csr.MEPC),
                Rv32Assembler.addi(register, register, 4), Rv32Assembler.csrWrite(Rv32Csr.MEPC, register),
                Rv32Assembler.MRET);
    }

    private static int instruction(Random random) {
        int word = random.nextInt() & ~0x7F | OPCODES[random.nextInt(OPCODES.length)];
        return switch (word & 0x7F) {
            case 0x33 -> word & 0x01FFFFFF | (random.nextBoolean() ? 1 << 25 : 0);
            case 0x2F -> word & ~0x7000 | 0x2000;
            case 0x73 -> system(random, word);
            default -> word;
        };
    }

    private static int system(Random random, int word) {
        return switch (random.nextInt(6)) {
            case 0 -> Rv32Assembler.ECALL;
            case 1 -> Rv32Assembler.EBREAK;
            case 2 -> Rv32Assembler.WFI;
            case 3 -> Rv32Assembler.MRET;
            default -> word & 0xFFFFF
                    | REGISTERS_TO_WRITE[random.nextInt(REGISTERS_TO_WRITE.length)] << 20;
        };
    }
}
