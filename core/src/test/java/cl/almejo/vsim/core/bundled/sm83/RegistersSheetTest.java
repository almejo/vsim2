package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.bundled.ExampleChecks;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.ByteStore;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairSelect;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairSource;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairStore;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import java.util.LinkedHashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** «Registers» against a plain-Java model of the fields of the word. */
class RegistersSheetTest {

    private static final int ACCUMULATOR = 7;
    private static final int COMPARE = 7;
    private static final int LAST_PAIR = 3;

    /** Drawn once: drawing the wires is what takes long. */
    private static final CircuitBuilder BODY = RegistersSheet.body();

    /** What the sheet is given in one cycle. */
    private record Inputs(MicroRow row, int opcode, int result, int newFlags, int sum, int latch, int stackPointer) {
    }

    /** B C D E H L, nothing, A, by the codes of the opcodes; and F in four bits. */
    private static final class Model {

        private final int[] bytes = new int[8];
        private int flags;

        private int registerPair(int code) {
            return bytes[2 * code] << 8 | bytes[2 * code + 1];
        }

        private int pair(Inputs inputs) {
            int code = inputs.opcode() >> 4 & 3;
            return switch ((PairSelect) inputs.row().get(MicroField.PAIR_SELECT)) {
                case OPCODE -> code == LAST_PAIR ? inputs.stackPointer() : registerPair(code);
                case STACK -> code == LAST_PAIR ? bytes[ACCUMULATOR] << 8 | flags << 4 : registerPair(code);
                case HL -> registerPair(2);
                case SP -> inputs.stackPointer();
            };
        }

        private void edge(Inputs inputs) {
            MicroSignals.Signal store = inputs.row().get(MicroField.PAIR_STORE);
            int code = inputs.opcode() >> 4 & 3;
            boolean popsFlags = store == PairStore.SELECTED && code == LAST_PAIR
                    && inputs.row().get(MicroField.PAIR_SELECT) == PairSelect.STACK;
            if (store != PairStore.NONE) {
                int value = inputs.row().get(MicroField.PAIR_SOURCE) == PairSource.SUM ? inputs.sum()
                        : inputs.result() << 8 | inputs.latch();
                int target = store == PairStore.HL ? 2 : code;
                if (popsFlags) {
                    bytes[ACCUMULATOR] = value >> 8;
                } else if (target != LAST_PAIR) {
                    bytes[2 * target] = value >> 8;
                    bytes[2 * target + 1] = value & 0xFF;
                }
            }
            flags = popsFlags ? inputs.latch() >> 4 : inputs.newFlags();
            int middle = inputs.opcode() >> 3 & 7;
            switch ((ByteStore) inputs.row().get(MicroField.BYTE_STORE)) {
                case ACCUMULATOR -> bytes[ACCUMULATOR] = inputs.result();
                case ACCUMULATOR_UNLESS_COMPARE ->
                        bytes[ACCUMULATOR] = middle == COMPARE ? bytes[ACCUMULATOR] : inputs.result();
                case REGISTER_LOW -> bytes[inputs.opcode() & 7] = inputs.result();
                case REGISTER_MIDDLE -> bytes[middle] = inputs.result();
                case NONE -> { }
            }
        }

        private int register(int code) {
            return code == 6 ? 0 : bytes[code];
        }
    }

    private final NetBench bench = new NetBench(BODY);
    private final Model model = new Model();

    private void present(Inputs inputs) {
        bench.set(inputs.row());
        bench.set(Net.OPCODE, inputs.opcode());
        bench.set(Net.RESULT, inputs.result());
        bench.set(Net.NEW_FLAGS, inputs.newFlags());
        bench.set(Net.SUM, inputs.sum());
        bench.set(Net.LATCH, inputs.latch());
        bench.set(Net.STACK_POINTER, inputs.stackPointer());
        bench.settle();
    }

    private void check(Inputs inputs, String when) {
        assertThat(new long[] {bench.number(Net.ACCUMULATOR), bench.number(Net.FLAGS), bench.number(Net.REGISTER_LOW),
                bench.number(Net.REGISTER_MIDDLE), bench.number(Net.PAIR), bench.number(Net.PAIR_HL),
                bench.number(Net.REGISTER_C)})
                .as("A F R R2 PAIR HL C %s of %s, opcode %02X: %s", when, inputs, inputs.opcode(),
                        inputs.row().text())
                .containsExactly(model.bytes[ACCUMULATOR], model.flags, model.register(inputs.opcode() & 7),
                        model.register(inputs.opcode() >> 3 & 7), model.pair(inputs), model.registerPair(2),
                        model.bytes[1]);
    }

    private void cycle(Inputs inputs) {
        present(inputs);
        check(inputs, "before the edge");
        bench.edge();
        model.edge(inputs);
        check(inputs, "after the edge");
    }

    private static Inputs random(Random random, MicroRow row, int opcode) {
        return new Inputs(row, opcode, random.nextInt(256), random.nextInt(16), random.nextInt(65536),
                random.nextInt(256), random.nextInt(65536));
    }

    @Test
    void theSheetIsCleanlyDrawn() {
        ExampleChecks.assertCleanBody(BODY);
    }

    @Test
    void everyEightBitDestinationWritesOnlyItself() {
        Random random = new Random(1);
        for (int code = 0; code < 8; code++) {
            cycle(random(random, MicroRow.of(ByteStore.REGISTER_LOW), code));
            cycle(random(random, MicroRow.of(ByteStore.REGISTER_MIDDLE), code << 3));
        }
        cycle(random(random, MicroRow.of(ByteStore.ACCUMULATOR), 0));
        cycle(random(random, MicroRow.of(ByteStore.ACCUMULATOR_UNLESS_COMPARE), 0));
        cycle(random(random, MicroRow.of(ByteStore.ACCUMULATOR_UNLESS_COMPARE), COMPARE << 3));
    }

    @Test
    void everyPairTakesTheSumOrTheResultAndTheLatch() {
        Random random = new Random(2);
        for (PairSource source : PairSource.values()) {
            for (PairSelect select : PairSelect.values()) {
                for (int code = 0; code < 4; code++) {
                    cycle(random(random, MicroRow.of(PairStore.SELECTED, source, select), code << 4));
                }
            }
            cycle(random(random, MicroRow.of(PairStore.HL, source), 0x30));
        }
    }

    @Test
    void theAccumulatorTakesTheResultAndHlTheSumAtTheSameEdge() {
        Random random = new Random(3);
        cycle(random(random, MicroRow.of(ByteStore.ACCUMULATOR, PairStore.HL, PairSource.SUM), 0x22));
    }

    @Test
    void popAfKeepsFourBitsOfFlags() {
        Random random = new Random(4);
        MicroRow pop = MicroRow.of(PairStore.SELECTED, PairSource.RESULT_AND_LATCH, PairSelect.STACK);
        cycle(new Inputs(pop, 0xF1, 0x12, 0x5, 0, 0xAF, 0));
        assertThat(bench.number(Net.ACCUMULATOR)).isEqualTo(0x12);
        assertThat(bench.number(Net.FLAGS)).isEqualTo(0xA);
        assertThat(bench.number(Net.PAIR)).isEqualTo(0x12A0);
        cycle(random(random, MicroRow.of(), 0xF1));
    }

    @Test
    void clearPutsEveryRegisterAtZeroAndNothingIsStoredWithoutAnEdge() {
        Random random = new Random(5);
        cycle(random(random, MicroRow.of(PairStore.SELECTED, PairSource.SUM), 0x00));
        cycle(random(random, MicroRow.of(ByteStore.ACCUMULATOR), 0x00));
        Inputs waiting = random(random, MicroRow.of(ByteStore.ACCUMULATOR, PairStore.HL), 0);
        present(waiting);
        check(waiting, "without an edge");
        bench.set(Net.CLEAR, 1);
        bench.settle();
        assertThat(bench.number(Net.ACCUMULATOR) | bench.number(Net.FLAGS) | bench.number(Net.PAIR_HL)
                | bench.number(Net.PAIR) | bench.number(Net.REGISTER_C)).isZero();
    }

    @Test
    void theSheetCanBePlacedAsAComponentWithItsOwnSheets() {
        NetBench.place(Sheet.REGISTERS.define(BODY));
    }

    @Test
    void everyRowOfTheMicrocodeDoesWhatTheModelDoes() {
        Random random = new Random(6);
        Set<MicroRow> rows = new LinkedHashSet<>(Microcode.rows());
        for (int round = 0; round < 6; round++) {
            for (MicroRow row : rows) {
                cycle(random(random, row, random.nextInt(256)));
            }
        }
        assertThat(bench.longestSettling()).as("from a change to quiet").isLessThan(PartsCpuFile.CLOCK_LOW);
    }
}
