package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.XOR;

import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;
import java.util.Map;

/**
 * «One bit»: one bit of the ALU, made of gates. The full adder of the books, whose inner wires already say a XOR b and
 * a Y b; one more gate gives a O b, and a multiplexer picks the answer. The ALU has eight of these.
 */
final class OneBitSheet {

    /** What «PICK» picks, each at its input of the multiplexer. */
    enum Choice { SUM, XOR, AND, OR }

    /** The carry enters above and leaves below, so that the eight bits chain in a column. */
    static final InnerSheet SHEET = new InnerSheet("sm83-one-bit", "One bit", new GridSize(12, 10), List.of(
            PinSpec.input("A", 0, 2), PinSpec.input("B", 0, 4), PinSpec.input("SUB", 0, 6),
            PinSpec.input("PICK", 0, 8, 2), PinSpec.input("CIN", 10, 0),
            PinSpec.output("RES", 12, 4), PinSpec.output("COUT", 10, 10)));

    private static final int LEFT_LANE = 18;
    private static final int OPERAND_LANE = 16;
    private static final int CARRY_LANE = 28;

    private OneBitSheet() {
    }

    static CircuitBuilder body() {
        SheetDrawing drawing = new SheetDrawing(SHEET.title());
        End carryIn = drawing.pin(SHEET, "CIN", 4, 4);
        End left = drawing.pin(SHEET, "A", 4, 10);
        End right = drawing.pin(SHEET, "B", 4, 18);
        End subtract = drawing.pin(SHEET, "SUB", 4, 24);
        End choice = drawing.pin(SHEET, "PICK", 4, 50);

        Component invert = drawing.place(XOR, 10, 18, Map.of(), "invert b");
        drawing.wire(right, drawing.end(invert, "in0"));
        drawing.wire(subtract, drawing.end(invert, "in1"), 8);
        End operand = drawing.end(invert, "out");
        Component different = drawing.place(XOR, 20, 10, Map.of(), "a XOR b");
        drawing.wire(left, drawing.end(different, "in0"));
        drawing.wire(operand, drawing.end(different, "in1"), OPERAND_LANE);
        Component sum = drawing.place(XOR, 30, 8, Map.of(), "sum");
        drawing.wire(carryIn, drawing.end(sum, "in0"), CARRY_LANE);
        drawing.wire(drawing.end(different, "out"), drawing.end(sum, "in1"));

        Component both = drawing.place(AND, 30, 20, Map.of(), "a AND b");
        drawing.wire(left, drawing.end(both, "in0"), LEFT_LANE);
        drawing.wire(operand, drawing.end(both, "in1"), OPERAND_LANE);
        Component passes = drawing.place(AND, 30, 30, Map.of(), "passes");
        drawing.wire(drawing.end(different, "out"), drawing.end(passes, "in0"), 26);
        drawing.wire(carryIn, drawing.end(passes, "in1"), CARRY_LANE);
        Component either = drawing.place(OR, 30, 40, Map.of(), "a OR b");
        drawing.wire(left, drawing.end(either, "in0"), LEFT_LANE);
        drawing.wire(operand, drawing.end(either, "in1"), OPERAND_LANE);

        Component carry = drawing.place(OR, 44, 24, Map.of(), "carry");
        drawing.wire(drawing.end(both, "out"), drawing.end(carry, "in0"), 40);
        drawing.wire(drawing.end(passes, "out"), drawing.end(carry, "in1"), 42);
        drawing.wire(drawing.end(carry, "out"), drawing.pin(SHEET, "COUT", 68, 26));

        Component chosen = drawing.mux(4, 1, 56, 7, "pick");
        drawing.wire(drawing.end(sum, "out"), drawing.data(chosen, Choice.SUM));
        drawing.wire(drawing.end(different, "out"), drawing.data(chosen, Choice.XOR), 26, 15, 38);
        drawing.wire(drawing.end(both, "out"), drawing.data(chosen, Choice.AND), 40);
        drawing.wire(drawing.end(either, "out"), drawing.data(chosen, Choice.OR), 52);
        drawing.wire(choice, drawing.end(chosen, "S"));
        drawing.wire(drawing.end(chosen, "Y"), drawing.pin(SHEET, "RES", 68, 11));

        drawing.explain(2, 55, """
                A one-bit adder: a + b + what comes in. There is a carry if a and b are 1, or if one of them is 1 and
                a carry comes in («passes»). To subtract, SUB inverts b, and a 1 enters the first bit.
                PICK: 0 sum, 1 a XOR b, 2 a AND b, 3 a OR b. The ALU has eight sheets like this one, one per bit.""");
        return drawing.finish();
    }

    static DefinitionBundle bundle() {
        return SHEET.define(body());
    }
}
