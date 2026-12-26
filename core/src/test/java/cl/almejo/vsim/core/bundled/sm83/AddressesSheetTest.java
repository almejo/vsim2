package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.bundled.ExampleChecks;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.Address;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.Base;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.LatchStore;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairSelect;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairSource;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairStore;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.ProgramCounter;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.StackPointer;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.Step;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import java.util.LinkedHashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** «Addresses» against a plain-Java model of the fields of the word. */
class AddressesSheetTest {

    private static final int WORD = 0xFFFF;

    /** Drawn once: drawing the wires is what takes long. */
    private static final CircuitBuilder BODY = AddressesSheet.body();

    /** What the sheet is given in one cycle. */
    private record Inputs(MicroRow row, int opcode, boolean fetching, boolean hold, int result, int carry, int pair,
                          int pairHl, int registerC, int vector) {
    }

    private static final class Model {

        private int programCounter;
        private int stackPointer;
        private int latchLow;
        private int latchHigh;
        private int keptCarry;
        private int last;

        private int base(Inputs inputs) {
            if (inputs.fetching()) {
                return programCounter;
            }
            return switch ((Base) inputs.row().get(MicroField.BASE)) {
                case PROGRAM_COUNTER -> programCounter;
                case STACK_POINTER -> stackPointer;
                case LATCHES -> latchHigh << 8 | latchLow;
                case PAIR -> inputs.pair();
                case HIGH_PAGE_LATCH -> 0xFF00 | latchLow;
                case HIGH_PAGE_C -> 0xFF00 | inputs.registerC();
            };
        }

        private int sum(Inputs inputs) {
            int step = switch ((Step) inputs.row().get(MicroField.STEP)) {
                case ZERO -> 0;
                case PLUS_ONE -> 1;
                case MINUS_ONE -> -1;
                case OFFSET -> (byte) latchLow;
            };
            if (inputs.fetching()) {
                step = inputs.hold() ? 0 : 1;
            }
            return base(inputs) + step & WORD;
        }

        private int address(Inputs inputs) {
            if (inputs.fetching()) {
                return programCounter;
            }
            return switch ((Address) inputs.row().get(MicroField.ADDRESS)) {
                case LAST -> last;
                case BASE -> base(inputs);
                case SUM -> sum(inputs);
            };
        }

        private void edge(Inputs inputs) {
            int sum = sum(inputs);
            int address = address(inputs);
            int nextProgramCounter = switch ((ProgramCounter) inputs.row().get(MicroField.PROGRAM_COUNTER)) {
                case KEEP -> inputs.fetching() ? sum : programCounter;
                case SUM -> sum;
                case LATCHES -> latchHigh << 8 | latchLow;
                case HL -> inputs.pairHl();
                case RESTART -> inputs.opcode() & 0x38;
                case INTERRUPT -> inputs.vector();
            };
            if (inputs.row().get(MicroField.STACK_POINTER) == StackPointer.SUM) {
                stackPointer = sum;
            } else if (inputs.row().get(MicroField.PAIR_STORE) == PairStore.SELECTED
                    && inputs.row().get(MicroField.PAIR_SELECT) != PairSelect.STACK
                    && (inputs.opcode() >> 4 & 3) == 3) {
                stackPointer = inputs.row().get(MicroField.PAIR_SOURCE) == PairSource.SUM ? sum
                        : inputs.result() << 8 | latchLow;
            }
            switch ((LatchStore) inputs.row().get(MicroField.LATCH_STORE)) {
                case LOW -> {
                    latchLow = inputs.result();
                    keptCarry = inputs.carry();
                }
                case HIGH -> latchHigh = inputs.result();
                case NONE -> { }
            }
            programCounter = nextProgramCounter;
            last = address;
        }
    }

    private final NetBench bench = new NetBench(BODY);
    private final Model model = new Model();

    private void present(Inputs inputs) {
        bench.set(inputs.row());
        bench.set(Net.OPCODE, inputs.opcode());
        bench.set(Net.FETCHING, inputs.fetching() ? 1 : 0);
        bench.set(Net.HOLD, inputs.hold() ? 1 : 0);
        bench.set(Net.RESULT, inputs.result());
        bench.set(Net.CARRY, inputs.carry());
        bench.set(Net.PAIR, inputs.pair());
        bench.set(Net.PAIR_HL, inputs.pairHl());
        bench.set(Net.REGISTER_C, inputs.registerC());
        bench.set(Net.VECTOR, inputs.vector());
        bench.settle();
    }

    private void check(Inputs inputs, String when) {
        assertThat(new long[] {bench.number(Net.PROGRAM_COUNTER), bench.number(Net.STACK_POINTER),
                bench.number(Net.LATCH), bench.number(Net.KEPT_CARRY), bench.number(Net.SUM),
                bench.number(Net.ADDRESS)})
                .as("PC SP Z GUARDADO SUMA DIR %s of %s: %s", when, inputs, inputs.row().text())
                .containsExactly(model.programCounter, model.stackPointer, model.latchLow, model.keptCarry,
                        model.sum(inputs), model.address(inputs));
    }

    private void cycle(Inputs inputs) {
        present(inputs);
        check(inputs, "before the edge");
        bench.edge();
        model.edge(inputs);
        check(inputs, "after the edge");
    }

    private static Inputs random(Random random, MicroRow row, boolean fetching, boolean hold) {
        return new Inputs(row, random.nextInt(256), fetching, hold, random.nextInt(256), random.nextInt(2),
                random.nextInt(65536), random.nextInt(65536), random.nextInt(256), 0x40 + 8 * random.nextInt(5));
    }

    /** Puts {@code value} in Z, and in W when {@code latch} is HIGH. */
    private void load(LatchStore latch, int value) {
        cycle(new Inputs(MicroRow.of(latch), 0, false, false, value, 1, 0, 0, 0, 0x40));
    }

    /** Puts {@code value} in SP, through the pair of the opcode. */
    private void loadStackPointer(int value) {
        load(LatchStore.LOW, value & 0xFF);
        cycle(new Inputs(MicroRow.of(PairStore.SELECTED, PairSource.RESULT_AND_LATCH), 0x31, false, false,
                value >> 8, 0, 0, 0, 0, 0x40));
    }

    @Test
    void theSheetIsCleanlyDrawn() {
        ExampleChecks.assertCleanBody(BODY);
    }

    @Test
    void theAdderWrapsBothWaysAndTakesZAsASignedByte() {
        loadStackPointer(0xFFFF);
        cycle(new Inputs(MicroRow.of(Base.STACK_POINTER, Step.PLUS_ONE, Address.SUM), 0, false, false, 0, 0, 0, 0, 0,
                0x40));
        assertThat(bench.number(Net.SUM)).isZero();
        loadStackPointer(0x0000);
        cycle(new Inputs(MicroRow.of(Base.STACK_POINTER, Step.MINUS_ONE, Address.SUM), 0, false, false, 0, 0, 0, 0, 0,
                0x40));
        assertThat(bench.number(Net.SUM)).isEqualTo(WORD);
        MicroRow offset = MicroRow.of(Base.PAIR, Step.OFFSET, Address.SUM);
        load(LatchStore.LOW, 0x80);
        cycle(new Inputs(offset, 0, false, false, 0, 0, 0x0010, 0, 0, 0x40));
        assertThat(bench.number(Net.SUM)).isEqualTo(0xFF90);
        load(LatchStore.LOW, 0x7F);
        cycle(new Inputs(offset, 0, false, false, 0, 0, 0xFFF0, 0, 0, 0x40));
        assertThat(bench.number(Net.SUM)).isEqualTo(0x006F);
    }

    @Test
    void theAddressIsTheBaseTheSumOrTheLastOne() {
        load(LatchStore.HIGH, 0xC0);
        load(LatchStore.LOW, 0x23);
        cycle(new Inputs(MicroRow.of(Base.LATCHES, Step.PLUS_ONE, Address.BASE), 0, false, false, 0, 0, 0, 0, 0, 0x40));
        assertThat(bench.number(Net.ADDRESS)).isEqualTo(0xC023);
        for (int times = 0; times < 2; times++) {
            cycle(new Inputs(MicroRow.of(Base.PAIR), 0, false, false, 0, 0, 0x1234, 0, 0, 0x40));
            assertThat(bench.number(Net.ADDRESS)).isEqualTo(0xC023);
        }
        cycle(new Inputs(MicroRow.of(Base.HIGH_PAGE_C, Step.PLUS_ONE, Address.SUM), 0, false, false, 0, 0, 0, 0, 0x44,
                0x40));
        assertThat(bench.number(Net.ADDRESS)).isEqualTo(0xFF45);
    }

    @Test
    void aFetchPutsPcOnTheAddressWhateverTheRowSays() {
        Random random = new Random(1);
        for (Base base : Base.values()) {
            for (Address address : Address.values()) {
                cycle(random(random, MicroRow.of(base, address, Step.MINUS_ONE), true, false));
                cycle(random(random, MicroRow.of(base, address, Step.MINUS_ONE), true, true));
            }
        }
    }

    /** Nothing that comes from the byte being read may reach the address: that would be a loop. */
    @Test
    void theAddressOfAFetchDoesNotDependOnTheWordNorOnTheOpcode() {
        cycle(new Inputs(MicroRow.of(ProgramCounter.HL), 0, false, false, 0, 0, 0, 0xC123, 0, 0x40));
        bench.release(Net.COMPUTE);
        bench.release(Net.STORE);
        bench.release(Net.OPCODE);
        bench.set(Net.FETCHING, 1);
        bench.set(Net.HOLD, 0);
        bench.settle();
        assertThat(bench.number(Net.ADDRESS)).isEqualTo(0xC123);
        assertThat(bench.number(Net.SUM)).isEqualTo(0xC124);
    }

    @Test
    void jumpHlWorksInAFetchThatDoesNotAddOne() {
        cycle(new Inputs(MicroRow.of(ProgramCounter.HL), 0xE9, true, true, 0, 0, 0, 0xBEEF, 0, 0x40));
        assertThat(bench.number(Net.PROGRAM_COUNTER)).isEqualTo(0xBEEF);
        cycle(new Inputs(MicroRow.of(), 0, true, true, 0, 0, 0, 0, 0, 0x40));
        assertThat(bench.number(Net.PROGRAM_COUNTER)).isEqualTo(0xBEEF);
    }

    /** With RETIENE the sheet's SUMA is PC itself, so no first row may store the sum in anything but PC. */
    @Test
    void noFirstRowStoresTheSum() {
        for (Microcode.Family family : Microcode.families()) {
            if (family.hasOpcode()) {
                MicroRow first = family.rows().getFirst();
                assertThat(first.get(MicroField.STACK_POINTER)).as(family.name()).isEqualTo(StackPointer.KEEP);
                assertThat(first.get(MicroField.PAIR_STORE) == PairStore.NONE
                        || first.get(MicroField.PAIR_SOURCE) != PairSource.SUM).as(family.name()).isTrue();
                assertThat(first.get(MicroField.PROGRAM_COUNTER)).as(family.name())
                        .isNotEqualTo(ProgramCounter.SUM);
            }
        }
    }

    @Test
    void clearPutsEveryRegisterAtZeroAfterTheEdge() {
        load(LatchStore.HIGH, 0x12);
        loadStackPointer(0x3456);
        cycle(new Inputs(MicroRow.of(ProgramCounter.HL), 0, false, false, 0, 0, 0, 0x789A, 0, 0x40));
        bench.set(Net.CLEAR, 1);
        bench.settle();
        assertThat(bench.number(Net.PROGRAM_COUNTER) | bench.number(Net.STACK_POINTER) | bench.number(Net.LATCH)
                | bench.number(Net.KEPT_CARRY)).isZero();
        bench.set(Net.CLEAR, 0);
        bench.settle();
        assertThat(bench.number(Net.ADDRESS)).isZero();
    }

    @Test
    void theSheetCanBePlacedAsAComponentWithItsOwnSheets() {
        NetBench.place(Sheet.ADDRESSES.define(BODY));
    }

    @Test
    void everyRowOfTheMicrocodeDoesWhatTheModelDoes() {
        Random random = new Random(2);
        Set<MicroRow> rows = new LinkedHashSet<>(Microcode.rows());
        Set<MicroRow> firstRows = new LinkedHashSet<>();
        Microcode.families().stream().filter(Microcode.Family::hasOpcode)
                .forEach(family -> firstRows.add(family.rows().getFirst()));
        for (int round = 0; round < 6; round++) {
            for (MicroRow row : rows) {
                boolean fetching = firstRows.contains(row) && random.nextBoolean();
                cycle(random(random, row, fetching, random.nextInt(4) == 0));
            }
        }
        System.out.println("Direcciones: " + rows.size() + " rows, settles in " + bench.longestSettling());
    }
}
