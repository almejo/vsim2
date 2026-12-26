package cl.almejo.vsim.core.bundled.sm83;


import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.ArrayList;
import java.util.List;

/** «8 times One bit»: the only adder of the ALU, eight {@link OneBitSheet} in a column with the carry going down. */
final class EightBitsSheet {

    static final InnerSheet SHEET = new InnerSheet("sm83-eight-bits", "Eight bits", new GridSize(20, 24), List.of(
            PinSpec.input("A", 0, 5, 8), PinSpec.input("B", 0, 19, 8), PinSpec.input("SUB", 4, 24),
            PinSpec.input("CIN", 9, 24), PinSpec.input("PICK", 14, 24, 2),
            PinSpec.output("RES", 20, 8, 8), PinSpec.output("COUT3", 20, 12), PinSpec.output("COUT7", 20, 16)));

    private static final int BITS = 8;
    /** The bit whose carry is the half carry. */
    private static final int TOP_OF_LOW_DIGIT = 3;
    private static final int COLUMN = 44;
    private static final int FIRST_ROW = 34;
    private static final int PITCH = 13;
    private static final int LAST_ROW = FIRST_ROW + (BITS - 1) * PITCH;
    /** The lane of bit 0 of each bus; the other bits go beside it. */
    private static final int LEFT_LANE = 22;
    private static final int RIGHT_LANE = 35;
    private static final int RESULT_LANE = 60;
    private static final int OUTPUT_COLUMN = 80;

    private EightBitsSheet() {
    }

    static CircuitBuilder body() {
        SheetDrawing drawing = new SheetDrawing(SHEET.title());
        DefinitionBundle oneBit = OneBitSheet.bundle();
        List<Component> bits = new ArrayList<>();
        for (int bit = 0; bit < BITS; bit++) {
            bits.add(drawing.box(oneBit, COLUMN, FIRST_ROW + bit * PITCH, "bit " + bit));
        }
        joinBuses(drawing, bits);
        joinControls(drawing, bits);
        joinCarries(drawing, bits);
        drawing.explain(2, LAST_ROW + 28, """
                The carry goes down from one bit to the next, as when adding by hand. The one that leaves bit 3 is the
                half carry (the flag H), and the one that leaves bit 7 is the carry (the flag C).""");
        return drawing.finish();
    }

    private static void joinBuses(SheetDrawing drawing, List<Component> bits) {
        Component left = drawing.splitter(BITS, "", 10, 8);
        drawing.wire(drawing.pin(SHEET, "A", 4, 8), drawing.end(left, "bus"));
        Component right = drawing.splitter(BITS, "", 24, 20);
        drawing.wire(drawing.pin(SHEET, "B", 4, 20), drawing.end(right, "bus"));
        Component result = drawing.joiner(BITS, "", 72, 20);
        drawing.wire(drawing.end(result, "bus"), drawing.pin(SHEET, "RES", OUTPUT_COLUMN, 20));
        for (int bit = 0; bit < BITS; bit++) {
            String pin = String.valueOf(bit);
            drawing.wire(drawing.group(left, pin), drawing.end(bits.get(bit), "A"), LEFT_LANE - bit);
            drawing.wire(drawing.group(right, pin), drawing.end(bits.get(bit), "B"), RIGHT_LANE - bit);
            drawing.wire(drawing.end(bits.get(bit), "RES"), drawing.group(result, pin), RESULT_LANE + bit);
        }
    }

    private static void joinControls(SheetDrawing drawing, List<Component> bits) {
        End subtract = drawing.pin(SHEET, "SUB", 4, LAST_ROW + 6);
        End choice = drawing.pin(SHEET, "PICK", 4, LAST_ROW + 14);
        for (Component bit : bits) {
            drawing.wire(subtract, drawing.end(bit, "SUB"), 38);
            drawing.wire(choice, drawing.end(bit, "PICK"), 40);
        }
    }

    private static void joinCarries(SheetDrawing drawing, List<Component> bits) {
        End carry = drawing.pin(SHEET, "CIN", 4, 2);
        for (int bit = 0; bit < BITS; bit++) {
            drawing.wire(carry, drawing.end(bits.get(bit), "CIN"));
            carry = drawing.end(bits.get(bit), "COUT");
            if (bit == TOP_OF_LOW_DIGIT) {
                int row = FIRST_ROW + (bit + 1) * PITCH - 2;
                drawing.wireDown(carry, drawing.pin(SHEET, "COUT3", OUTPUT_COLUMN, row), row);
            }
        }
        int row = LAST_ROW + PITCH;
        drawing.wireDown(carry, drawing.pin(SHEET, "COUT7", OUTPUT_COLUMN, row), row);
    }

    static DefinitionBundle bundle() {
        return SHEET.shaped(Shapes.alu(SHEET.size(), SHEET.pins(), "+")).define(body());
    }
}
