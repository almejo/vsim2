package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.bundled.sm83.MicroSignals.Operation;
import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;

/**
 * «ALU»: picks the two operands, does every operation at once and lets the microcode choose which result leaves. Its
 * sheets go down to gates in {@link OneBitSheet}. No tunnels: every signal can be followed with a finger.
 */
final class AluSheet {

    private static final int INPUT_COLUMN = 4;
    private static final int OUTPUT_COLUMN = 204;
    private static final int COMPUTE_LANE = 8;
    private static final int FLAGS_LANE = 10;
    private static final int ACCUMULATOR_LANE = 12;
    private static final int OPCODE_LANE = 14;
    private static final int SUBTRACT_LANE = 64;
    private static final int CHOICE_LANE = 68;
    private static final int OPERATION_LANE = 70;
    private static final int OPERAND_LANE = 72;
    private static final int RESULT_LANE = 162;

    private final SheetDrawing drawing = new SheetDrawing(Sheet.ALU.title());
    private final Component operands = drawing.box(OperandsSheet.bundle(), 40, 6, "Operands");
    private final Component correction = drawing.box(DecimalCorrectionSheet.bundle(), 18, 50, "DAA correction");
    private final Component operation = drawing.box(OperationSheet.bundle(), 40, 68, "Which operation");
    private final Component adder = drawing.box(EightBitsSheet.bundle(), 90, 19, "8 times «One bit»");
    private final Component rotations = drawing.box(RotationsSheet.bundle(), 90, 56, "Rotations");
    private final Component bits = drawing.box(BitsSheet.bundle(), 90, 74, "Bits");
    private final Component result = drawing.mux(Operation.values().length, Net.RESULT.width(), 130, 6, "result");
    private final Component carries = drawing.box(CarriesSheet.bundle(), 130, 76, "Carries");
    private final Component flags = drawing.box(FlagsSheet.bundle(), 168, 72, "Flags");

    private AluSheet() {
    }

    static CircuitBuilder body() {
        return new AluSheet().draw();
    }

    private CircuitBuilder draw() {
        int row = 9;
        for (Net net : List.of(Net.DATA, Net.LATCH, Net.REGISTER_LOW, Net.REGISTER_MIDDLE, Net.PAIR, Net.PAIR_HL,
                Net.PROGRAM_COUNTER, Net.STACK_POINTER)) {
            drawing.wire(drawing.input(net, INPUT_COLUMN, row), drawing.end(operands, net.text()));
            row += 4;
        }
        joinSharedInputs();
        joinOrders();
        joinOperands();
        joinResult();
        joinCarriesAndFlags();
        drawing.explain(2, 122, """
                Everything is computed always: the sum, the rotations and the bits. The microcode only picks which
                leaves. To subtract is to add b inverted plus 1, so one adder is enough, and that adder is eight times
                «One bit»: go in there to reach the gates.""");
        return drawing.finish();
    }

    private void joinSharedInputs() {
        End accumulator = drawing.input(Net.ACCUMULATOR, INPUT_COLUMN, 41);
        drawing.wire(accumulator, drawing.end(operands, "ACC"));
        drawing.wire(accumulator, drawing.end(correction, "ACC"), ACCUMULATOR_LANE);
        End compute = drawing.input(Net.COMPUTE, INPUT_COLUMN, 45);
        drawing.wire(compute, drawing.end(operands, "COMPUTE"));
        drawing.wire(compute, drawing.end(operation, "COMPUTE"), COMPUTE_LANE);
        End currentFlags = drawing.input(Net.FLAGS, INPUT_COLUMN, 57);
        drawing.wire(currentFlags, drawing.end(correction, "F"));
        drawing.wire(currentFlags, drawing.end(operation, "F"), FLAGS_LANE);
        drawing.wire(currentFlags, drawing.end(rotations, "F"), FLAGS_LANE, 61, 76);
        drawing.wire(currentFlags, drawing.end(flags, "F"), FLAGS_LANE, 110, 156);
        End opcode = drawing.input(Net.OPCODE, INPUT_COLUMN, 75);
        drawing.wire(opcode, drawing.end(operation, "IR"));
        drawing.wire(opcode, drawing.end(rotations, "IR"), OPCODE_LANE, 63, 78);
        drawing.wire(opcode, drawing.end(bits, "IR"), OPCODE_LANE, 63, 78);
        drawing.wire(drawing.input(Net.KEPT_CARRY, INPUT_COLUMN, 83), drawing.end(operation, "KEPT"));
        drawing.wire(drawing.input(Net.STORE, INPUT_COLUMN, 114), drawing.end(flags, "STORE"), 158);
    }

    private void joinOrders() {
        drawing.wire(drawing.end(operation, "SUB"), drawing.end(adder, "SUB"), SUBTRACT_LANE, 45);
        drawing.wire(drawing.end(operation, "SUB"), drawing.end(flags, "SUB"), SUBTRACT_LANE, 106, 154);
        drawing.wire(drawing.end(operation, "CIN"), drawing.end(adder, "CIN"), 66, 47);
        drawing.wire(drawing.end(operation, "PICK"), drawing.end(adder, "PICK"), CHOICE_LANE, 49);
        drawing.wire(drawing.end(operation, "PICK"), drawing.end(carries, "PICK"), CHOICE_LANE);
        End code = drawing.end(operation, "OP");
        drawing.wire(code, drawing.end(carries, "OP"), OPERATION_LANE);
        drawing.wire(code, drawing.end(result, "S"), OPERATION_LANE, 99, 126, 28);
    }

    private void joinOperands() {
        drawing.wire(drawing.end(correction, "FIX"), drawing.end(operands, "FIX"));
        drawing.wire(drawing.end(operands, "A"), drawing.end(adder, "A"));
        for (Component user : List.of(adder, rotations, bits)) {
            drawing.wire(drawing.end(operands, "B"), drawing.end(user, "B"), OPERAND_LANE);
        }
    }

    /** One input of the multiplexer for each operation of the microcode. */
    private void joinResult() {
        for (Operation chosen : Operation.values()) {
            switch (chosen) {
                case ROTATE -> drawing.wire(drawing.end(rotations, "ROT"), drawing.data(result, chosen), 122);
                case BITS -> drawing.wire(drawing.end(bits, "BITS"), drawing.data(result, chosen), 124);
                default -> drawing.wire(drawing.end(adder, "RES"), drawing.data(result, chosen), 128);
            }
        }
        drawing.wire(drawing.end(result, "Y"), drawing.output(Net.RESULT, OUTPUT_COLUMN, 10));
        drawing.wire(drawing.end(result, "Y"), drawing.end(flags, "RES"), RESULT_LANE);
    }

    private void joinCarriesAndFlags() {
        drawing.wire(drawing.end(adder, "COUT3"), drawing.end(carries, "COUT3"), 118);
        drawing.wire(drawing.end(adder, "COUT7"), drawing.end(carries, "COUT7"), 116);
        drawing.wire(drawing.end(rotations, "COUT"), drawing.end(carries, "ROT_OUT"), 114);
        drawing.wire(drawing.end(correction, "ADDS60"), drawing.end(carries, "ADDS60"), 36);
        drawing.wire(drawing.end(carries, "HALF"), drawing.end(flags, "HALF"));
        End carry = drawing.end(carries, "CARRY");
        drawing.wire(carry, drawing.end(flags, "CARRY"));
        drawing.wire(carry, drawing.output(Net.CARRY, OUTPUT_COLUMN, 62), 152);
        drawing.wire(drawing.end(flags, "FLAGS"), drawing.output(Net.NEW_FLAGS, OUTPUT_COLUMN, 75));
    }

    static DefinitionBundle bundle() {
        return Sheet.ALU.define(body());
    }
}
