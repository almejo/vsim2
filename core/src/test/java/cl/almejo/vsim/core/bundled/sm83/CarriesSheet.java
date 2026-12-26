package cl.almejo.vsim.core.bundled.sm83;


import cl.almejo.vsim.core.bundled.sm83.MicroSignals.Operation;
import cl.almejo.vsim.core.bundled.sm83.OneBitSheet.Choice;
import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;

/** «Carries»: which carry out of bit 3 and of bit 7 counts, after the operation that was done. */
final class CarriesSheet {

    static final InnerSheet SHEET = new InnerSheet("sm83-carries", "Carries", new GridSize(20, 26), List.of(
            PinSpec.input("COUT3", 0, 3), PinSpec.input("COUT7", 0, 7), PinSpec.input("ROT_OUT", 0, 11),
            PinSpec.input("ADDS60", 0, 15), PinSpec.input("PICK", 0, 19, 2),
            PinSpec.input("OP", 0, 23, MicroField.OPERATION.width()),
            PinSpec.output("HALF", 20, 3), PinSpec.output("CARRY", 20, 7)));

    private static final int ZERO_LANE = 36;
    private static final int CHOICE_LANE = 24;
    private static final int ADDER_LANE = 64;

    private CarriesSheet() {
    }

    static CircuitBuilder body() {
        SheetDrawing drawing = new SheetDrawing(SHEET.title());
        End choice = drawing.pin(SHEET, "PICK", 4, 20);
        Component half = drawing.mux(4, 1, 40, 4, "from bit 3");
        drawing.wire(drawing.pin(SHEET, "COUT3", 4, 7), drawing.data(half, Choice.SUM));
        End zero = drawing.constant("0", 1, 32, 9);
        drawing.wire(zero, drawing.data(half, Choice.XOR));
        drawing.wire(zero, drawing.data(half, Choice.OR), ZERO_LANE);
        drawing.wire(drawing.constant("1", 1, 32, 11), drawing.data(half, Choice.AND));
        drawing.wire(choice, drawing.end(half, "S"), CHOICE_LANE, 18);
        drawing.wire(drawing.end(half, "Y"), drawing.pin(SHEET, "HALF", 92, 8));

        Component adder = drawing.mux(4, 1, 40, 28, "from bit 7");
        drawing.wire(drawing.pin(SHEET, "COUT7", 4, 31), drawing.data(adder, Choice.SUM));
        End logicZero = drawing.constant("0", 1, 32, 33);
        for (Choice logic : List.of(Choice.XOR, Choice.AND, Choice.OR)) {
            drawing.wire(logicZero, drawing.data(adder, logic), ZERO_LANE);
        }
        drawing.wire(choice, drawing.end(adder, "S"), CHOICE_LANE, 42);

        Component carry = drawing.mux(8, 1, 70, 28, "carry");
        for (Operation operation : List.of(Operation.ADD, Operation.ADD_ONE, Operation.ADD_KEPT_CARRY, Operation.XOR,
                Operation.OPCODE)) {
            drawing.wire(drawing.end(adder, "Y"), drawing.data(carry, operation), 50, 31, ADDER_LANE);
        }
        drawing.wire(drawing.pin(SHEET, "ADDS60", 4, 48), drawing.data(carry, Operation.DECIMAL), 54);
        drawing.wire(drawing.pin(SHEET, "ROT_OUT", 4, 52), drawing.data(carry, Operation.ROTATE), 56);
        drawing.wire(drawing.constant("0", 1, 62, 45), drawing.data(carry, Operation.BITS));
        drawing.wire(drawing.pin(SHEET, "OP", 4, 58), drawing.end(carry, "S"));
        drawing.wire(drawing.end(carry, "Y"), drawing.pin(SHEET, "CARRY", 92, 32));
        drawing.explain(2, 63, """
                Only a sum or a subtraction leaves carries: AND, OR and XOR leave 0, except that AND always turns H on
                (the real CPU does so). DAA tells if it corrected with 60, and a rotation gives the bit that left.""");
        return drawing.finish();
    }

    static DefinitionBundle bundle() {
        return SHEET.define(body());
    }
}
