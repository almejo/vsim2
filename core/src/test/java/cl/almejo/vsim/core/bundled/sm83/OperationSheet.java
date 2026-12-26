package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.XOR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUFFER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.GATE_INPUTS;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.NEGATE;

import cl.almejo.vsim.core.bundled.sm83.MicroSignals.Operation;
import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;
import java.util.Map;

/**
 * «Which operation»: turns the field of the microcode, and the opcode when the field leaves it to it, into the orders
 * of the eight bits: whether b is inverted, what carry enters and which gate answers.
 */
final class OperationSheet {

    static final InnerSheet SHEET = new InnerSheet("sm83-which-operation", "Which operation", new GridSize(20, 18),
            List.of(PinSpec.input("COMPUTE", 0, 3, MicroField.HALF_WIDTH), PinSpec.input("IR", 0, 7, 8),
            PinSpec.input("F", 0, 11, 4), PinSpec.input("KEPT", 0, 15),
            PinSpec.output("SUB", 20, 3), PinSpec.output("CIN", 20, 7), PinSpec.output("PICK", 20, 11, 2),
            PinSpec.output("OP", 20, 15, MicroField.OPERATION.width())));

    private static final int BIT0_LANE = 18;
    private static final int BIT1_LANE = 16;
    private static final int BIT2_LANE = 14;
    private static final int SUBTRACT_FLAG_LANE = 49;
    private static final int OPERATION_LANE = 56;
    private static final int ZERO_LANE = 58;
    private static final int MUX_COLUMN = 60;
    private static final int OUTPUT_COLUMN = 78;

    private final SheetDrawing drawing = new SheetDrawing(SHEET.title());
    /** Bits 3, 4 and 5 of the opcode: which of the eight operations. */
    private final Component opcode = drawing.splitter(8, "3|4|5", 10, 10);
    private final Component flags = drawing.splitter(4, "0|2", 8, 27);
    private final Component subtracts = drawing.mux(8, 1, MUX_COLUMN, 4, "invert b?");
    private final Component carryIn = drawing.mux(8, 1, MUX_COLUMN, 34, "carry in");
    private final Component choice = drawing.mux(8, 2, MUX_COLUMN, 64, "which gate");

    private OperationSheet() {
    }

    static CircuitBuilder body() {
        return new OperationSheet().draw();
    }

    private CircuitBuilder draw() {
        drawing.wire(drawing.pin(SHEET, "IR", 4, 10), drawing.end(opcode, "bus"));
        drawing.wire(drawing.pin(SHEET, "F", 4, 27), drawing.end(flags, "bus"));
        selectByOperation();
        fixedOrders();
        ordersOfArithmetic();
        ordersOfLogic();
        drawing.wire(drawing.end(subtracts, "Y"), drawing.pin(SHEET, "SUB", OUTPUT_COLUMN, 8));
        drawing.wire(drawing.end(carryIn, "Y"), drawing.pin(SHEET, "CIN", OUTPUT_COLUMN, 38));
        drawing.wire(drawing.end(choice, "Y"), drawing.pin(SHEET, "PICK", OUTPUT_COLUMN, 68));
        drawing.explain(2, 94, """
                Each input of a selector is an operation of the microcode: a + b, a + b + 1, with the kept carry, XOR,
                DAA, the one of the instruction, rotations and bits. In the sixth, bits 5 to 3 of the instruction
                decide: ADD ADC SUB SBC AND XOR OR CP. To subtract is to add b inverted plus 1; SBC and ADC use the
                flag C.""");
        return drawing.finish();
    }

    private void selectByOperation() {
        Component fields = drawing.splitter(MicroField.HALF_WIDTH, SheetDrawing.bitsOf(MicroField.OPERATION), 8, 88);
        drawing.wire(drawing.pin(SHEET, "COMPUTE", 4, 88), drawing.end(fields, "bus"));
        End operation = drawing.group(fields, SheetDrawing.bitsOf(MicroField.OPERATION));
        drawing.wire(operation, drawing.end(choice, "S"));
        drawing.wire(operation, drawing.end(carryIn, "S"), OPERATION_LANE, 57);
        drawing.wire(operation, drawing.end(subtracts, "S"), OPERATION_LANE, 27);
        drawing.wire(operation, drawing.pin(SHEET, "OP", OUTPUT_COLUMN, 89));
    }

    /** What does not depend on the opcode: constants, the kept carry, and N for DAA. */
    private void fixedOrders() {
        zeros(subtracts, 7, 1, Operation.ADD, Operation.ADD_ONE, Operation.ADD_KEPT_CARRY, Operation.XOR,
                Operation.ROTATE, Operation.BITS);
        zeros(carryIn, 37, 1, Operation.ADD, Operation.XOR, Operation.ROTATE, Operation.BITS);
        zeros(choice, 67, 2, Operation.ADD, Operation.ADD_ONE, Operation.ADD_KEPT_CARRY, Operation.DECIMAL,
                Operation.ROTATE, Operation.BITS);
        drawing.wire(drawing.constant("1", 1, 54, 39), drawing.data(carryIn, Operation.ADD_ONE));
        drawing.wire(drawing.pin(SHEET, "KEPT", 4, 41), drawing.data(carryIn, Operation.ADD_KEPT_CARRY));
        drawing.wire(drawing.constant(String.valueOf(OneBitSheet.Choice.XOR.ordinal()), 2, 54, 73),
                drawing.data(choice, Operation.XOR));
        End subtractFlag = drawing.group(flags, "2");
        drawing.wire(subtractFlag, drawing.data(subtracts, Operation.DECIMAL), 12, 34, SUBTRACT_FLAG_LANE);
        drawing.wire(subtractFlag, drawing.data(carryIn, Operation.DECIMAL), 12, 34, SUBTRACT_FLAG_LANE);
    }

    private void zeros(Component mux, int row, int width, Operation... operations) {
        End zero = drawing.constant("0", width, 54, row);
        for (Operation operation : operations) {
            drawing.wire(zero, drawing.data(mux, operation), ZERO_LANE);
        }
    }

    /** SUB, SBC and CP subtract; ADC and SBC use C, and a borrow enters the other way round. */
    private void ordersOfArithmetic() {
        End bit0 = drawing.group(opcode, "3");
        Component notLogic = drawing.place(BUFFER, 24, 16, Map.of(NEGATE, true), "");
        drawing.wire(drawing.group(opcode, "5"), drawing.end(notLogic, "in"), BIT2_LANE);
        Component candidate = drawing.place(OR, 34, 14, Map.of(), "");
        drawing.wire(bit0, drawing.end(candidate, "in0"), BIT0_LANE);
        drawing.wire(drawing.end(notLogic, "out"), drawing.end(candidate, "in1"));
        Component subtraction = drawing.place(AND, 42, 12, Map.of(), "subtract?");
        drawing.wire(drawing.group(opcode, "4"), drawing.end(subtraction, "in0"));
        drawing.wire(drawing.end(candidate, "out"), drawing.end(subtraction, "in1"));
        Component usesCarry = drawing.place(AND, 34, 24, Map.of(GATE_INPUTS, 3), "uses C");
        drawing.wire(bit0, drawing.end(usesCarry, "in0"), BIT0_LANE);
        drawing.wire(drawing.end(notLogic, "out"), drawing.end(usesCarry, "in1"), 30);
        drawing.wire(drawing.group(flags, "0"), drawing.end(usesCarry, "in2"));
        Component enters = drawing.place(XOR, 50, 22, Map.of(), "");
        drawing.wire(drawing.end(subtraction, "out"), drawing.end(enters, "in0"), 48);
        drawing.wire(drawing.end(usesCarry, "out"), drawing.end(enters, "in1"));
        drawing.wire(drawing.end(subtraction, "out"), drawing.data(subtracts, Operation.OPCODE), 48);
        drawing.wire(drawing.end(enters, "out"), drawing.data(carryIn, Operation.OPCODE), 55);
    }

    /** From 4, 5, 6 and 7 (AND, XOR, OR, CP) to the {@link OneBitSheet.Choice} of each; below 4, the sum. */
    private void ordersOfLogic() {
        End bit0 = drawing.group(opcode, "3");
        End bit2 = drawing.group(opcode, "5");
        Component different = drawing.place(XOR, 24, 62, Map.of(), "");
        drawing.wire(drawing.group(opcode, "4"), drawing.end(different, "in0"), BIT1_LANE);
        drawing.wire(bit0, drawing.end(different, "in1"), BIT0_LANE);
        Component low = drawing.place(AND, 34, 64, Map.of(), "");
        drawing.wire(drawing.end(different, "out"), drawing.end(low, "in0"));
        drawing.wire(bit2, drawing.end(low, "in1"), BIT2_LANE);
        Component even = drawing.place(BUFFER, 24, 72, Map.of(NEGATE, true), "");
        drawing.wire(bit0, drawing.end(even, "in"), BIT0_LANE);
        Component high = drawing.place(AND, 34, 70, Map.of(), "");
        drawing.wire(bit2, drawing.end(high, "in0"), BIT2_LANE, 68, 32);
        drawing.wire(drawing.end(even, "out"), drawing.end(high, "in1"));
        Component code = drawing.joiner(2, "", 46, 67);
        drawing.wire(drawing.end(low, "out"), drawing.group(code, "0"), 42);
        drawing.wire(drawing.end(high, "out"), drawing.group(code, "1"), 44);
        drawing.wire(drawing.end(code, "bus"), drawing.data(choice, Operation.OPCODE), SUBTRACT_FLAG_LANE);
    }

    static DefinitionBundle bundle() {
        return SHEET.define(body());
    }
}
