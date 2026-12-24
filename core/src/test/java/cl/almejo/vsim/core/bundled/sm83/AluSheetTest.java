package cl.almejo.vsim.core.bundled.sm83;

import static org.assertj.core.api.Assertions.assertThat;

import cl.almejo.vsim.core.bundled.ExampleChecks;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.DefinitionBundle;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The ALU's sheet on the engine, against {@link AluModel}. Every test uses the same simulation. */
class AluSheetTest {

    private static final int BYTES = 256;
    private static final int FLAG_VALUES = 16;
    private static final int ADC = 1;
    private static final int SBC = 3;
    private static final int ALU_OPERATIONS = 8;
    private static final int DAA = 0x27;
    private static final int CPL = 0x2F;
    private static final int SCF = 0x37;
    private static final int CCF = 0x3F;
    private static final int RANDOM_PAIRS = 1_000;
    private static final int INPUTS_PER_ROW = 150;
    private static final long COMPUTE_MASK = (1L << MicroField.HALF_WIDTH) - 1;
    /** Measured: 26 at the most over 60 000 random changes and every ADC carry. */
    private static final int LONGEST_SETTLING = 30;
    /** Values where carries, borrows and signs change. */
    private static final int[] EDGES = {0x00, 0x01, 0x07, 0x08, 0x09, 0x0F, 0x10, 0x11, 0x55, 0x66, 0x7F, 0x80, 0x81,
        0x99, 0x9A, 0xAA, 0xF0, 0xF7, 0xFE, 0xFF};

    private static SheetBench bench;

    private final Random random = new Random(83);

    @BeforeAll
    static void build() {
        bench = new SheetBench(AluSheet.body());
    }

    private static AluModel.Outcome run(MicroRow row, AluModel.Inputs inputs) {
        long word = row.encode();
        bench.set(Net.COMPUTE.text(), word & COMPUTE_MASK)
                .set(Net.STORE.text(), word >> MicroField.HALF_WIDTH)
                .set(Net.OPCODE.text(), inputs.opcode())
                .set(Net.DATA.text(), inputs.data())
                .set(Net.LATCH.text(), inputs.latch())
                .set(Net.ACCUMULATOR.text(), inputs.accumulator())
                .set(Net.REGISTER_LOW.text(), inputs.registerLow())
                .set(Net.REGISTER_MIDDLE.text(), inputs.registerMiddle())
                .set(Net.PAIR.text(), inputs.pair())
                .set(Net.PAIR_HL.text(), inputs.pairHl())
                .set(Net.PROGRAM_COUNTER.text(), inputs.programCounter())
                .set(Net.STACK_POINTER.text(), inputs.stackPointer())
                .set(Net.FLAGS.text(), inputs.flags())
                .set(Net.KEPT_CARRY.text(), inputs.keptCarry())
                .settle();
        return new AluModel.Outcome((int) bench.output(Net.RESULT.text()), (int) bench.output(Net.NEW_FLAGS.text()),
                (int) bench.output(Net.CARRY.text()));
    }

    private static void check(MicroRow row, AluModel.Inputs inputs) {
        AluModel.Outcome expected = AluModel.of(row, inputs);
        AluModel.Outcome actual = run(row, inputs);
        if (!actual.equals(expected)) {
            assertThat(actual).as("%s with %s", row.text(), inputs).isEqualTo(expected);
        }
    }

    private static MicroRow row(boolean prefixed, int opcode) {
        return Microcode.rows().get(Microcode.rowOf(prefixed, opcode));
    }

    /** Every register with the same byte, so a one-cycle opcode works on it whichever it names. */
    private static AluModel.Inputs registers(int opcode, int accumulator, int register, int flags) {
        return new AluModel.Inputs(opcode, 0, 0, accumulator, register, register, 0, 0, 0, 0, flags, 0);
    }

    private static void checkOpcode(boolean prefixed, int opcode, int accumulator, int register, int flags) {
        check(row(prefixed, opcode), registers(opcode, accumulator, register, flags));
    }

    /** ADD ADC SUB SBC AND XOR OR CP with B. */
    private static int aluOpcode(int operation) {
        return 0x80 | operation << 3;
    }

    private static void checkEveryPair(int operation) {
        for (int flags : new int[] {0, AluModel.CARRY}) {
            for (int left = 0; left < BYTES; left++) {
                for (int right = 0; right < BYTES; right++) {
                    checkOpcode(false, aluOpcode(operation), left, right, flags);
                }
            }
        }
    }

    @Test
    void isDrawnCleanly() {
        ExampleChecks.assertCleanBody(AluSheet.body());
    }

    @Test
    void addsWithCarryEveryPairOfBytes() {
        checkEveryPair(ADC);
    }

    @Test
    void subtractsWithBorrowEveryPairOfBytes() {
        checkEveryPair(SBC);
    }

    @Test
    void doesTheEightOperationsOnEdgesAndRandomBytes() {
        for (int operation = 0; operation < ALU_OPERATIONS; operation++) {
            for (int flags = 0; flags < FLAG_VALUES; flags++) {
                for (int left : EDGES) {
                    for (int right : EDGES) {
                        checkOpcode(false, aluOpcode(operation), left, right, flags);
                    }
                }
            }
            for (int pair = 0; pair < RANDOM_PAIRS; pair++) {
                checkOpcode(false, aluOpcode(operation), random.nextInt(BYTES), random.nextInt(BYTES),
                        random.nextInt(FLAG_VALUES));
            }
        }
    }

    @Test
    void rotatesEveryByteInTheEightWays() {
        for (int operation = 0; operation < ALU_OPERATIONS; operation++) {
            for (int flags = 0; flags < FLAG_VALUES; flags++) {
                for (int value = 0; value < BYTES; value++) {
                    checkOpcode(true, operation << 3, 0, value, flags);
                }
            }
        }
    }

    @Test
    void theRotationsOfTheAccumulatorClearZero() {
        for (int operation = 0; operation < ALU_OPERATIONS / 2; operation++) {
            for (int value = 0; value < BYTES; value++) {
                checkOpcode(false, operation << 3 | 7, value, 0, value % FLAG_VALUES);
            }
        }
    }

    @Test
    void looksAtClearsAndSetsEveryBitOfEveryByte() {
        for (int opcode = 0x40; opcode < BYTES; opcode += ALU_OPERATIONS) {
            for (int value = 0; value < BYTES; value++) {
                checkOpcode(true, opcode, 0, value, value % FLAG_VALUES);
            }
        }
    }

    @Test
    void correctsEveryDecimalResult() {
        for (int flags = 0; flags < FLAG_VALUES; flags++) {
            for (int accumulator = 0; accumulator < BYTES; accumulator++) {
                checkOpcode(false, DAA, accumulator, 0, flags);
            }
        }
    }

    /** The model itself on facts anyone can check by hand: 15 + 27 = 42, and 42 − 15 = 27. */
    @Test
    void decimalSumsAreRight() {
        AluModel.Outcome sum = run(row(false, aluOpcode(0)), registers(aluOpcode(0), 0x15, 0x27, 0));
        assertThat(run(row(false, DAA), registers(DAA, sum.result(), 0, sum.flags())).result()).isEqualTo(0x42);
        AluModel.Outcome difference = run(row(false, aluOpcode(2)), registers(aluOpcode(2), 0x42, 0x15, 0));
        assertThat(run(row(false, DAA), registers(DAA, difference.result(), 0, difference.flags())).result())
                .isEqualTo(0x27);
    }

    @Test
    void incrementsAndDecrementsEveryByte() {
        for (int value = 0; value < BYTES; value++) {
            checkOpcode(false, 0x04, 0, value, value % FLAG_VALUES);
            checkOpcode(false, 0x05, 0, value, value % FLAG_VALUES);
        }
    }

    @Test
    void invertsTheAccumulatorAndChangesTheCarryFlag() {
        for (int opcode : new int[] {CPL, SCF, CCF}) {
            for (int value = 0; value < BYTES; value++) {
                checkOpcode(false, opcode, value, 0, value % FLAG_VALUES);
            }
        }
    }

    /** The carry of ADC through the eight bits, from a quiet FF + 0: the longest way there is, in simulation units. */
    @Test
    void settlesSoonEvenWhenTheCarryCrossesTheEightBits() {
        checkOpcode(false, aluOpcode(ADC), 0xFF, 0, 0);
        checkOpcode(false, aluOpcode(ADC), 0xFF, 0, AluModel.CARRY);
        assertThat(bench.worstSettling()).isLessThanOrEqualTo(LONGEST_SETTLING);
    }

    /** What the CPU's sheet will do with it. */
    @Test
    void canBePlacedAsABoxWithEverythingItIsMadeOf() {
        DefinitionBundle bundle = AluSheet.bundle();
        assertThat(bundle.all()).extracting(ComponentDefinition::id).doesNotHaveDuplicates()
                .allMatch(id -> id.startsWith("sm83-")).contains(OneBitSheet.SHEET.id());
        CircuitBuilder builder = new CircuitBuilder("prueba");
        bundle.all().forEach(builder::define);
        Component box = builder.placeByBox(SubcircuitTypes.typeIdOf(bundle.root().id()), 0, 0, Rotation.R0, Map.of(),
                "ALU");
        for (Net net : List.of(Net.ACCUMULATOR, Net.REGISTER_LOW, Net.OPCODE, Net.COMPUTE, Net.STORE, Net.FLAGS)) {
            builder.attach(box, Sheet.ALU.pinIndex(net), InterfacePins.INPUT_PIN, Map.of(InterfacePins.WIDTH,
                    net.width()), net.text(), 2);
        }
        builder.attach(box, Sheet.ALU.pinIndex(Net.RESULT), InterfacePins.OUTPUT_PIN, Map.of(InterfacePins.WIDTH,
                Net.RESULT.width()), Net.RESULT.text(), 2);
        long word = row(false, aluOpcode(0)).encode();
        SheetBench boxed = new SheetBench(builder).set(Net.ACCUMULATOR.text(), 0x3C).set(Net.REGISTER_LOW.text(), 5)
                .set(Net.OPCODE.text(), aluOpcode(0)).set(Net.COMPUTE.text(), word & COMPUTE_MASK)
                .set(Net.STORE.text(), word >> MicroField.HALF_WIDTH).set(Net.FLAGS.text(), 0);
        boxed.settle();
        assertThat(boxed.output(Net.RESULT.text())).isEqualTo(0x41);
    }

    private AluModel.Inputs randomInputs() {
        return new AluModel.Inputs(random.nextInt(BYTES), random.nextInt(BYTES), random.nextInt(BYTES),
                random.nextInt(BYTES), random.nextInt(BYTES), random.nextInt(BYTES), random.nextInt(BYTES * BYTES),
                random.nextInt(BYTES * BYTES), random.nextInt(BYTES * BYTES), random.nextInt(BYTES * BYTES),
                random.nextInt(FLAG_VALUES), random.nextInt(2));
    }

    @Test
    void everyOperandReachesTheAdderWithAndWithoutTheKeptCarry() {
        for (MicroSignals.OperandA left : MicroSignals.OperandA.values()) {
            for (MicroSignals.OperandB right : MicroSignals.OperandB.values()) {
                for (int times = 0; times < 20; times++) {
                    check(MicroRow.of(left, right), randomInputs());
                    check(MicroRow.of(left, right, MicroSignals.Operation.ADD_KEPT_CARRY), randomInputs());
                }
            }
        }
    }

    /** With any opcode, not only the row's own: the sheet obeys the fields. */
    @Test
    void everyRowOfTheMicrocodeGivesWhatItsFieldsSay() {
        Set<MicroRow> rows = new LinkedHashSet<>(Microcode.rows());
        for (MicroRow row : rows) {
            for (int times = 0; times < INPUTS_PER_ROW; times++) {
                check(row, randomInputs());
            }
        }
    }
}
