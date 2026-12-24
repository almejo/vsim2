package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.XOR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUFFER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.GATE_INPUTS;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.NEGATE;

import cl.almejo.vsim.core.bundled.sm83.MicroSignals.CarryFlag;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.HalfCarryFlag;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.SubtractFlag;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.ZeroFlag;
import cl.almejo.vsim.core.bundled.sm83.SheetDrawing.End;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;
import java.util.Map;

/** «Banderas»: the whole new F. Each flag keeps its value, takes a fixed one or takes the one of the result. */
final class FlagsSheet {

    static final InnerSheet SHEET = new InnerSheet("sm83-banderas", "Banderas", new GridSize(20, 26), List.of(
            PinSpec.input("RES", 0, 3, 8), PinSpec.input("MEDIO", 0, 7), PinSpec.input("ACARREO", 0, 11),
            PinSpec.input("RESTA", 0, 15), PinSpec.input("F", 0, 19, 4),
            PinSpec.input("GUARDA", 0, 23, MicroField.HALF_WIDTH), PinSpec.output("BANDERAS", 20, 3, 4)));

    /** Z N H C from the top, as F is written. */
    private static final String FLAGS_FROM_THE_TOP = "3|2|1|0";
    private static final int SUBTRACT_LANE = 50;
    private static final int SUBTRACT_FIELD_LANE = 26;
    /** The lane of bit 0 of the result; each higher bit turns one lane before, where its gate input is lower. */
    private static final int RESULT_BIT_LANE = 40;
    private static final int MUX_COLUMN = 84;

    private final SheetDrawing drawing = new SheetDrawing(SHEET.title());
    private final Component kept = drawing.splitter(4, FLAGS_FROM_THE_TOP, 8, 4);
    private final Component fields = drawing.splitter(MicroField.HALF_WIDTH, String.join("|",
            SheetDrawing.bitsOf(MicroField.ZERO_FLAG), SheetDrawing.bitsOf(MicroField.SUBTRACT_FLAG),
            SheetDrawing.bitsOf(MicroField.HALF_CARRY_FLAG), SheetDrawing.bitsOf(MicroField.CARRY_FLAG)), 8, 84);
    private final Component zero = drawing.mux(4, 1, MUX_COLUMN, 4, "Z");
    private final Component subtract = drawing.mux(4, 1, 40, 28, "N");
    private final Component halfCarry = drawing.mux(4, 1, MUX_COLUMN, 43, "H");
    private final Component carry = drawing.mux(4, 1, MUX_COLUMN, 63, "C");

    private FlagsSheet() {
    }

    static CircuitBuilder body() {
        return new FlagsSheet().draw();
    }

    private CircuitBuilder draw() {
        drawing.wire(drawing.pin(SHEET, "F", 4, 4), drawing.end(kept, "bus"));
        drawing.wire(drawing.pin(SHEET, "GUARDA", 4, 84), drawing.end(fields, "bus"));
        drawZero();
        drawSubtract();
        drawHalfCarry();
        drawCarry();
        Component flags = drawing.joiner(4, FLAGS_FROM_THE_TOP, 104, 30);
        drawing.wire(drawing.end(zero, "Y"), drawing.group(flags, "3"), 100);
        drawing.wire(drawing.end(subtract, "Y"), drawing.group(flags, "2"));
        drawing.wire(drawing.end(halfCarry, "Y"), drawing.group(flags, "1"), 98);
        drawing.wire(drawing.end(carry, "Y"), drawing.group(flags, "0"), 100);
        drawing.wire(drawing.end(flags, "bus"), drawing.pin(SHEET, "BANDERAS", 114, 30));
        drawing.text(2, 96, """
                Z: el resultado es 0. N: fue una resta. H y C: el acarreo que salió del bit 3 y del bit 7. Al restar se
                suma b al revés, y entonces no tener acarreo es haber pedido prestado: por eso H y C se dan vuelta.
                El microcódigo dice, para cada bandera, si se queda igual (0), toma un valor fijo o toma el nuevo.""");
        return drawing.finish();
    }

    private End field(MicroField field) {
        return drawing.group(fields, SheetDrawing.bitsOf(field));
    }

    private void drawZero() {
        drawing.wire(drawing.group(kept, "3"), drawing.data(zero, ZeroFlag.KEEP), 20);
        End never = drawing.constant("0", 1, 76, 9);
        drawing.wire(never, drawing.data(zero, ZeroFlag.CLEAR));
        drawing.wire(never, drawing.end(zero, "D3"), 80);
        Component result = drawing.splitter(8, "", 30, 11);
        drawing.wire(drawing.pin(SHEET, "RES", 4, 11), drawing.end(result, "bus"));
        Component allZeros = drawing.part(OR, 40, 12, Map.of(GATE_INPUTS, 8, NEGATE, true), "¿todos en 0?");
        for (int bit = 0; bit < 8; bit++) {
            drawing.wire(drawing.group(result, String.valueOf(bit)), drawing.end(allZeros, "in" + bit),
                    RESULT_BIT_LANE - bit);
        }
        drawing.wire(drawing.end(allZeros, "out"), drawing.data(zero, ZeroFlag.RESULT), 56);
        drawing.wire(field(MicroField.ZERO_FLAG), drawing.end(zero, "S"), 24, 22);
    }

    private void drawSubtract() {
        drawing.wire(drawing.group(kept, "2"), drawing.data(subtract, SubtractFlag.KEEP), 18);
        drawing.wire(drawing.constant("0", 1, 32, 33), drawing.data(subtract, SubtractFlag.CLEAR));
        drawing.wire(drawing.constant("1", 1, 32, 35), drawing.data(subtract, SubtractFlag.SET));
        drawing.wire(drawing.pin(SHEET, "RESTA", 4, 37), drawing.data(subtract, SubtractFlag.RESULT));
        drawing.wire(field(MicroField.SUBTRACT_FLAG), drawing.end(subtract, "S"), SUBTRACT_FIELD_LANE, 42);
    }

    private void drawHalfCarry() {
        drawing.wire(drawing.group(kept, "1"), drawing.data(halfCarry, HalfCarryFlag.KEEP), 16);
        drawing.wire(drawing.constant("0", 1, 76, 48), drawing.data(halfCarry, HalfCarryFlag.CLEAR));
        drawing.wire(drawing.constant("1", 1, 76, 50), drawing.data(halfCarry, HalfCarryFlag.SET));
        Component borrow = drawing.part(XOR, 60, 50, Map.of(), "¿presta?");
        drawing.wire(drawing.end(subtract, "Y"), drawing.end(borrow, "in0"), SUBTRACT_LANE);
        drawing.wire(drawing.pin(SHEET, "MEDIO", 4, 54), drawing.end(borrow, "in1"));
        drawing.wire(drawing.end(borrow, "out"), drawing.data(halfCarry, HalfCarryFlag.RESULT));
        drawing.wire(field(MicroField.HALF_CARRY_FLAG), drawing.end(halfCarry, "S"), 28, 57);
    }

    /** Only the opcodes that take N from their operation turn C into a borrow: DAA's C stays as it is. */
    private void drawCarry() {
        drawing.wire(drawing.group(kept, "0"), drawing.data(carry, CarryFlag.KEEP), 14);
        drawing.wire(drawing.constant("1", 1, 76, 68), drawing.data(carry, CarryFlag.SET));
        Component flipped = drawing.part(BUFFER, 66, 60, Map.of(NEGATE, true), "");
        drawing.wire(drawing.group(kept, "0"), drawing.end(flipped, "in"), 14, 66, 62);
        drawing.wire(drawing.end(flipped, "out"), drawing.data(carry, CarryFlag.FLIP), 78);
        Component code = drawing.splitter(2, "", 44, 69);
        drawing.wire(field(MicroField.SUBTRACT_FLAG), drawing.end(code, "bus"), SUBTRACT_FIELD_LANE);
        Component subtraction = drawing.part(AND, 56, 68, Map.of(GATE_INPUTS, 3), "");
        drawing.wire(drawing.end(subtract, "Y"), drawing.end(subtraction, "in0"), SUBTRACT_LANE);
        drawing.wire(drawing.group(code, "0"), drawing.end(subtraction, "in1"));
        drawing.wire(drawing.group(code, "1"), drawing.end(subtraction, "in2"), 54);
        Component borrow = drawing.part(XOR, 66, 70, Map.of(), "");
        drawing.wire(drawing.end(subtraction, "out"), drawing.end(borrow, "in0"));
        drawing.wire(drawing.pin(SHEET, "ACARREO", 4, 74), drawing.end(borrow, "in1"));
        drawing.wire(drawing.end(borrow, "out"), drawing.data(carry, CarryFlag.RESULT));
        drawing.wire(field(MicroField.CARRY_FLAG), drawing.end(carry, "S"), 30, 77);
    }

    static DefinitionBundle bundle() {
        return SHEET.define(body());
    }
}
