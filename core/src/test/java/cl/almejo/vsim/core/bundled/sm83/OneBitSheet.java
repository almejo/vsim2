package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.XOR;

import cl.almejo.vsim.core.bundled.sm83.SheetDrawing.End;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;
import java.util.Map;

/**
 * «Un bit»: one bit of the ALU, made of gates. The full adder of the books, whose inner wires already say a XOR b and
 * a Y b; one more gate gives a O b, and a multiplexer picks the answer. The ALU has eight of these.
 */
final class OneBitSheet {

    /** What «ELIGE» picks, each at its input of the multiplexer. */
    enum Choice { SUM, XOR, AND, OR }

    /** The carry enters above and leaves below, so that the eight bits chain in a column. */
    static final InnerSheet SHEET = new InnerSheet("sm83-un-bit", "Un bit", new GridSize(12, 10), List.of(
            PinSpec.input("A", 0, 2), PinSpec.input("B", 0, 4), PinSpec.input("RESTA", 0, 6),
            PinSpec.input("ELIGE", 0, 8, 2), PinSpec.input("ENTRA", 10, 0),
            PinSpec.output("RES", 12, 4), PinSpec.output("SALE", 10, 10)));

    private static final int LEFT_LANE = 18;
    private static final int OPERAND_LANE = 16;
    private static final int CARRY_LANE = 28;

    private OneBitSheet() {
    }

    static CircuitBuilder body() {
        SheetDrawing drawing = new SheetDrawing(SHEET.title());
        End carryIn = drawing.pin(SHEET, "ENTRA", 4, 4);
        End left = drawing.pin(SHEET, "A", 4, 10);
        End right = drawing.pin(SHEET, "B", 4, 18);
        End subtract = drawing.pin(SHEET, "RESTA", 4, 24);
        End choice = drawing.pin(SHEET, "ELIGE", 4, 50);

        Component invert = drawing.part(XOR, 10, 18, Map.of(), "invierte b");
        drawing.wire(right, drawing.end(invert, "in0"));
        drawing.wire(subtract, drawing.end(invert, "in1"), 8);
        End operand = drawing.end(invert, "out");
        Component different = drawing.part(XOR, 20, 10, Map.of(), "a XOR b");
        drawing.wire(left, drawing.end(different, "in0"));
        drawing.wire(operand, drawing.end(different, "in1"), OPERAND_LANE);
        Component sum = drawing.part(XOR, 30, 8, Map.of(), "suma");
        drawing.wire(carryIn, drawing.end(sum, "in0"), CARRY_LANE);
        drawing.wire(drawing.end(different, "out"), drawing.end(sum, "in1"));

        Component both = drawing.part(AND, 30, 20, Map.of(), "a Y b");
        drawing.wire(left, drawing.end(both, "in0"), LEFT_LANE);
        drawing.wire(operand, drawing.end(both, "in1"), OPERAND_LANE);
        Component passes = drawing.part(AND, 30, 30, Map.of(), "pasa");
        drawing.wire(drawing.end(different, "out"), drawing.end(passes, "in0"), 26);
        drawing.wire(carryIn, drawing.end(passes, "in1"), CARRY_LANE);
        Component either = drawing.part(OR, 30, 40, Map.of(), "a O b");
        drawing.wire(left, drawing.end(either, "in0"), LEFT_LANE);
        drawing.wire(operand, drawing.end(either, "in1"), OPERAND_LANE);

        Component carry = drawing.part(OR, 44, 24, Map.of(), "acarreo");
        drawing.wire(drawing.end(both, "out"), drawing.end(carry, "in0"), 40);
        drawing.wire(drawing.end(passes, "out"), drawing.end(carry, "in1"), 42);
        drawing.wire(drawing.end(carry, "out"), drawing.pin(SHEET, "SALE", 68, 26));

        Component chosen = drawing.mux(4, 1, 56, 7, "elige");
        drawing.wire(drawing.end(sum, "out"), drawing.data(chosen, Choice.SUM));
        drawing.wire(drawing.end(different, "out"), drawing.data(chosen, Choice.XOR), 26, 15, 38);
        drawing.wire(drawing.end(both, "out"), drawing.data(chosen, Choice.AND), 40);
        drawing.wire(drawing.end(either, "out"), drawing.data(chosen, Choice.OR), 52);
        drawing.wire(choice, drawing.end(chosen, "S"));
        drawing.wire(drawing.end(chosen, "Y"), drawing.pin(SHEET, "RES", 68, 11));

        drawing.text(2, 55, """
                Un sumador de un bit: a + b + lo que entra. Hay acarreo si a y b son 1, o si uno de los dos es 1 y entra
                otro («pasa»). Para restar, RESTA da vuelta b, y al primer bit le entra un 1.
                ELIGE: 0 suma, 1 a XOR b, 2 a Y b, 3 a O b. La ALU tiene ocho hojas como esta, una por bit.""");
        return drawing.finish();
    }

    static DefinitionBundle bundle() {
        return SHEET.define(body());
    }
}
