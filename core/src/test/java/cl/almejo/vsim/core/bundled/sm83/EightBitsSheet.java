package cl.almejo.vsim.core.bundled.sm83;


import cl.almejo.vsim.core.bundled.sm83.SheetDrawing.End;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.ArrayList;
import java.util.List;

/** «8 veces Un bit»: the only adder of the ALU, eight {@link OneBitSheet} in a column with the carry going down. */
final class EightBitsSheet {

    static final InnerSheet SHEET = new InnerSheet("sm83-ocho-bits", "Ocho bits", new GridSize(20, 22), List.of(
            PinSpec.input("A", 0, 3, 8), PinSpec.input("B", 0, 7, 8), PinSpec.input("RESTA", 0, 11),
            PinSpec.input("ENTRA", 0, 15), PinSpec.input("ELIGE", 0, 19, 2),
            PinSpec.output("RES", 20, 3, 8), PinSpec.output("SALE3", 20, 11), PinSpec.output("SALE7", 20, 15)));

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
        drawing.text(2, LAST_ROW + 28, """
                El acarreo baja de un bit al siguiente, como al sumar a mano. El que sale del bit 3 es el medio acarreo
                (la bandera H), y el que sale del bit 7 es el acarreo (la bandera C).""");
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
        End subtract = drawing.pin(SHEET, "RESTA", 4, LAST_ROW + 6);
        End choice = drawing.pin(SHEET, "ELIGE", 4, LAST_ROW + 14);
        for (Component bit : bits) {
            drawing.wire(subtract, drawing.end(bit, "RESTA"), 38);
            drawing.wire(choice, drawing.end(bit, "ELIGE"), 40);
        }
    }

    private static void joinCarries(SheetDrawing drawing, List<Component> bits) {
        End carry = drawing.pin(SHEET, "ENTRA", 4, 2);
        for (int bit = 0; bit < BITS; bit++) {
            drawing.wire(carry, drawing.end(bits.get(bit), "ENTRA"));
            carry = drawing.end(bits.get(bit), "SALE");
            if (bit == TOP_OF_LOW_DIGIT) {
                int row = FIRST_ROW + (bit + 1) * PITCH - 2;
                drawing.wireDown(carry, drawing.pin(SHEET, "SALE3", OUTPUT_COLUMN, row), row);
            }
        }
        int row = LAST_ROW + PITCH;
        drawing.wireDown(carry, drawing.pin(SHEET, "SALE7", OUTPUT_COLUMN, row), row);
    }

    static DefinitionBundle bundle() {
        return SHEET.define(body());
    }
}
