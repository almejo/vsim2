package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.bundled.ExampleChecks;
import cl.almejo.vsim.core.memory.MemoryContents;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** «Interrupts» against what the interpreter keeps about them, cycle by cycle. */
class InterruptsSheetTest {

    private static final MemoryContents STORE = MicrocodeRoms.store();
    private static final int LINES = 5;
    private static final int ALL = (1 << LINES) - 1;
    private static final int BUTTONS = 0b10000;
    private static final int FIRST_VECTOR = 0x40;
    private static final int VECTOR_STEP = 8;
    private static final int NOP = 0x00;
    private static final int STOP = 0x10;
    private static final int HALT = 0x76;
    private static final int RETI = 0xD9;
    private static final int DI = 0xF3;
    private static final int EI = 0xFB;
    /** What a random program is made of: mostly what touches this sheet, with a long instruction among it. */
    private static final int[] OPCODES = {NOP, NOP, HALT, HALT, STOP, DI, EI, EI, EI, RETI, 0x36, 0x20};

    private final Random random = new Random(20261224);
    private final WiredSheetBench bench = new WiredSheetBench(InterruptsSheet.body());
    private final Expected expected = new Expected();

    private enum Mode { RUNNING, HALTED, STOPPED }

    /** The part of the interpreter about interrupts, with a row to run instead of a whole instruction. */
    private static final class Expected {

        private int row = -1;
        private Mode mode = Mode.RUNNING;
        private boolean enabled;
        private boolean enableScheduled;
        private boolean haltBug;
        private int taken;
        private int served;
        private int requests;

        // of the cycle being announced
        private boolean ready;
        private boolean waits;
        private boolean fetching;
        private boolean enabledNow;

        /** Chooses the row of the cycle, with {@code opcode} for a fetch. */
        void begin(int enable, int opcode) {
            requests = taken & enable;
            ready = enabled && requests != 0;
            waits = mode != Mode.RUNNING;
            fetching = row < 0 && !waits && !ready;
            if (row < 0) {
                row = waits ? Microcode.WAIT : ready ? Microcode.INTERRUPT : Microcode.rowOf(false, opcode);
            }
            enabledNow = fetching && enableScheduled;
        }

        MicroSignals.Effect effect() {
            return (MicroSignals.Effect) Microcode.rows().get(row).get(MicroField.EFFECT);
        }

        boolean holds() {
            return fetching && haltBug
                    || enabledNow && requests != 0 && effect() == MicroSignals.Effect.HALT;
        }

        int acknowledged() {
            return effect() == MicroSignals.Effect.ACKNOWLEDGE ? Integer.lowestOneBit(requests) : 0;
        }

        int vector() {
            return FIRST_VECTOR + VECTOR_STEP * Integer.numberOfTrailingZeros(served);
        }

        /** The rising edge, after which IRQ is {@code lines}. */
        void edge(int lines, boolean goesOn) {
            if (waits && row == Microcode.WAIT) {
                mode = (requests & (mode == Mode.STOPPED ? BUTTONS : ALL)) != 0 ? Mode.RUNNING : mode;
            }
            if (enabledNow) {
                enabled = true;
                enableScheduled = false;
            }
            if (fetching) {
                haltBug = false;
            }
            apply();
            MicroSignals.Next next = (MicroSignals.Next) Microcode.rows().get(row).get(MicroField.NEXT);
            boolean continues = next == MicroSignals.Next.CONTINUE
                    || next == MicroSignals.Next.END_UNLESS_CONDITION && goesOn;
            row = continues ? row + 1 : -1;
            taken = lines;
        }

        private void apply() {
            switch (effect()) {
                case NONE, ILLEGAL -> { }
                case HALT -> {
                    mode = requests == 0 ? Mode.HALTED : mode;
                    haltBug = requests != 0 && !enabled;
                }
                case STOP -> mode = Mode.STOPPED;
                case DISABLE_INTERRUPTS -> enabled = false;
                case ENABLE_INTERRUPTS_LATER -> enableScheduled = true;
                case ENABLE_INTERRUPTS -> enabled = true;
                case ACKNOWLEDGE -> {
                    served = Integer.lowestOneBit(requests);
                    enabled = false;
                    enableScheduled = false;
                }
            }
        }

        /** Clears everything but the lines, which nobody keeps. */
        void clear(int lines) {
            row = -1;
            mode = Mode.RUNNING;
            enabled = false;
            enableScheduled = false;
            haltBug = false;
            taken = lines;
        }
    }

    /**
     * One cycle, in which IE is {@code enable}, a fetch reads {@code opcode} and IRQ is {@code lines} after the edge.
     */
    private void cycle(int enable, int opcode, int lines) {
        expected.begin(enable, opcode);
        bench.set(Net.INTERRUPT_ENABLE, enable).set(Net.FETCHING, expected.fetching)
                .set(Net.STORE, STORE.word(expected.row)).settle();
        check();
        // the lines may move until the edge: only what they are after it counts
        bench.set(Net.INTERRUPT_REQUESTS, random.nextInt(ALL + 1)).settle();
        check();
        if (random.nextBoolean()) {
            bench.set(Net.INTERRUPT_REQUESTS, lines).settle();
        }
        expected.edge(lines, random.nextBoolean());
        bench.rise();
        // what the edge did to IF comes with its outputs, while CLK is still 1
        bench.set(Net.INTERRUPT_REQUESTS, lines).settle();
        bench.fall();
    }

    private void check() {
        String cycle = "row " + expected.row + ", " + expected.mode + ", asked " + expected.requests;
        assertThat(bench.isOn(Net.WAITING)).as("waiting, %s", cycle).isEqualTo(expected.waits);
        assertThat(bench.isOn(Net.INTERRUPT_READY)).as("can start, %s", cycle).isEqualTo(expected.ready);
        assertThat(bench.isOn(Net.HOLD)).as("hold, %s", cycle).isEqualTo(expected.holds());
        assertThat(bench.number(Net.ACKNOWLEDGE)).as("IACK, %s", cycle).isEqualTo(expected.acknowledged());
        MicroSignals.Signal jump = Microcode.rows().get(expected.row).get(MicroField.PROGRAM_COUNTER);
        if (jump == MicroSignals.ProgramCounter.INTERRUPT) {
            assertThat(bench.number(Net.VECTOR)).as("VECTOR, %s", cycle).isEqualTo(expected.vector());
        }
    }

    @Test
    void itIsDrawnCleanly() {
        ExampleChecks.assertCleanBody(InterruptsSheet.body());
        ExampleChecks.assertCleanBody(PrioritySheet.body());
        ExampleChecks.assertCleanBody(PermissionSheet.body());
        ExampleChecks.assertCleanBody(WaitingSheet.body());
    }

    /** Every combination of lines and masks, taken and served whole. */
    @Test
    void theLowestLineAskedForAndEnabledIsServed() {
        for (int lines = 0; lines <= ALL; lines++) {
            for (int enable = 0; enable <= ALL; enable++) {
                clear();
                cycle(0, EI, 0);
                cycle(0, NOP, lines);
                int first = lines & enable;
                cycle(enable, NOP, 0);
                if (first == 0) {
                    assertThat(expected.row).as("no interrupt").isEqualTo(-1);
                    continue;
                }
                assertThat(expected.served).isEqualTo(Integer.lowestOneBit(first));
                while (expected.row >= 0) {
                    cycle(random.nextInt(ALL + 1), NOP, random.nextInt(ALL + 1));
                }
            }
        }
    }

    @Test
    void randomProgramsWithRandomLines() {
        for (int cycles = 0; cycles < 20_000; cycles++) {
            int lines = random.nextInt(3) == 0 ? random.nextInt(ALL + 1) & random.nextInt(ALL + 1) : 0;
            int enable = random.nextInt(4) == 0 ? 0 : random.nextInt(ALL + 1);
            cycle(enable, OPCODES[random.nextInt(OPCODES.length)], lines);
            if (random.nextInt(300) == 0) {
                clear();
            }
        }
    }

    private void clear() {
        int lines = random.nextInt(ALL + 1);
        bench.set(Net.INTERRUPT_REQUESTS, lines).set(Net.INTERRUPT_ENABLE, 0);
        bench.clearAtEdge();
        expected.clear(lines);
    }

    @Test
    void enablingActsOneInstructionLate() {
        cycle(ALL, EI, 1);
        assertThat(bench.isOn(Net.INTERRUPT_READY)).as("right after EI").isFalse();
        cycle(ALL, NOP, 1);
        cycle(ALL, NOP, 1);
        assertThat(expected.row).as("the interrupt's second cycle").isEqualTo(Microcode.INTERRUPT + 1);
    }

    @Test
    void haltWithARequestAndInterruptsOffHoldsTheNextFetch() {
        cycle(ALL, NOP, 1);
        cycle(ALL, HALT, 1);
        bench.set(Net.FETCHING, 1).set(Net.STORE, 0).settle();
        assertThat(bench.isOn(Net.WAITING)).isFalse();
        assertThat(bench.isOn(Net.HOLD)).isTrue();
        cycle(ALL, NOP, 1);
        bench.settle();
        assertThat(bench.isOn(Net.HOLD)).as("one fetch only").isFalse();
    }

    @Test
    void haltRightAfterEnablingWithARequestHoldsItsOwnFetch() {
        cycle(ALL, NOP, 1);
        cycle(ALL, EI, 1);
        expected.begin(ALL, HALT);
        assertThat(expected.holds()).isTrue();
        expected.row = -1;
        cycle(ALL, HALT, 1);
        assertThat(bench.isOn(Net.INTERRUPT_READY)).as("then the interrupt starts").isTrue();
        assertThat(bench.isOn(Net.WAITING)).isFalse();
    }

    @Test
    void stopWaitsForTheButtonsOnly() {
        cycle(ALL, STOP, ALL & ~BUTTONS);
        for (int cycles = 0; cycles < 5; cycles++) {
            assertThat(bench.isOn(Net.WAITING)).isTrue();
            cycle(ALL, NOP, ALL & ~BUTTONS);
        }
        cycle(ALL, NOP, BUTTONS);
        assertThat(bench.isOn(Net.WAITING)).as("the wait ends at the edge of the cycle that sees it").isTrue();
        cycle(ALL, NOP, 0);
        assertThat(bench.isOn(Net.WAITING)).isFalse();
    }
}
