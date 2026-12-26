package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUFFER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.DECODER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.NEGATE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;
import java.util.Map;

/** «Bits»: BIT, RES and SET with a mask that has a single 1, at the bit the opcode names. */
final class BitsSheet {

    static final InnerSheet SHEET = new InnerSheet("sm83-bits", "Bits", new GridSize(20, 10), List.of(
            PinSpec.input("B", 0, 3, 8), PinSpec.input("IR", 0, 7, 8), PinSpec.output("BITS", 20, 3, 8)));

    /** The lane of each output of the decoder on its way to the mask, so that none crosses another. */
    private static final int[] MASK_LANES = {37, 35, 33, 31, 30, 33, 35, 37};
    private static final int OPERAND_LANE = 48;
    private static final int MASK_LANE = 52;
    private static final Map<String, Object> BYTE = Map.of(WIDTH, 8);

    private BitsSheet() {
    }

    static CircuitBuilder body() {
        SheetDrawing drawing = new SheetDrawing(SHEET.title());
        Component opcode = drawing.splitter(8, "3-5|6-7", 8, 10);
        drawing.wire(drawing.pin(SHEET, "IR", 4, 10), drawing.end(opcode, "bus"));
        End mask = drawMask(drawing, drawing.group(opcode, "3-5"));

        End operand = drawing.pin(SHEET, "B", 4, 40);
        Component look = drawing.place(AND, 66, 20, BYTE, "BIT: looks");
        drawing.wire(operand, drawing.end(look, "in0"), OPERAND_LANE);
        drawing.wire(mask, drawing.end(look, "in1"), MASK_LANE);
        Component others = drawing.place(BUFFER, 56, 32, Map.of(WIDTH, 8, NEGATE, true), "");
        drawing.wire(mask, drawing.end(others, "in"), MASK_LANE);
        Component clear = drawing.place(AND, 66, 30, BYTE, "RES: clears");
        drawing.wire(operand, drawing.end(clear, "in0"), OPERAND_LANE);
        drawing.wire(drawing.end(others, "out"), drawing.end(clear, "in1"));
        Component set = drawing.place(OR, 66, 40, BYTE, "SET: sets");
        drawing.wire(operand, drawing.end(set, "in0"));
        drawing.wire(mask, drawing.end(set, "in1"), MASK_LANE);

        Component chosen = drawing.mux(4, 8, 90, 20, "which");
        drawing.wire(drawing.end(set, "out"), drawing.end(chosen, "D0"), 84);
        drawing.wire(drawing.end(look, "out"), drawing.end(chosen, "D1"), 80);
        drawing.wire(drawing.end(clear, "out"), drawing.end(chosen, "D2"), 82);
        drawing.wire(drawing.end(set, "out"), drawing.end(chosen, "D3"), 84);
        drawing.wire(drawing.group(opcode, "6-7"), drawing.end(chosen, "S"), 16, 50);
        drawing.wire(drawing.end(chosen, "Y"), drawing.pin(SHEET, "BITS", 106, 24));
        drawing.explain(2, 55, """
                Bits 5 to 3 of the instruction say which bit, and the mask has a single 1, right there. With AND only
                that bit stays (if it is 0, the flag Z turns on); with the mask inverted, all but that one; with OR,
                all of them and that one at 1. Bits 7 and 6 say which of the three: 1 BIT, 2 RES, 3 SET.""");
        return drawing.finish();
    }

    private static End drawMask(SheetDrawing drawing, End bitNumber) {
        Component decoder = drawing.place(DECODER, 20, 8, Map.of("inputBits", 3), "which bit");
        drawing.wire(bitNumber, drawing.end(decoder, "A"));
        Component mask = drawing.joiner(8, "", 40, 13);
        for (int bit = 0; bit < MASK_LANES.length; bit++) {
            drawing.wire(drawing.end(decoder, "Y" + bit), drawing.group(mask, String.valueOf(bit)), MASK_LANES[bit]);
        }
        return drawing.end(mask, "bus");
    }

    static DefinitionBundle bundle() {
        return SHEET.define(body());
    }
}
