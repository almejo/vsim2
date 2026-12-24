package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUFFER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.COMPARATOR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.NEGATE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.bundled.sm83.SheetDrawing.End;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;
import java.util.Map;

/** «Corrección DAA»: what DAA adds to A, or takes from it after a subtraction, to have two decimal digits again. */
final class DecimalCorrectionSheet {

    static final InnerSheet SHEET = new InnerSheet("sm83-correccion", "Corrección DAA", new GridSize(16, 10), List.of(
            PinSpec.input("ACUM", 0, 3, 8), PinSpec.input("F", 0, 7, 4),
            PinSpec.output("CORRECCION", 16, 3, 8), PinSpec.output("LLEVA60", 16, 7)));

    private static final int LOW_LANE = 56;
    private static final int HIGH_LANE = 58;

    private DecimalCorrectionSheet() {
    }

    static CircuitBuilder body() {
        SheetDrawing drawing = new SheetDrawing(SHEET.title());
        End accumulator = drawing.pin(SHEET, "ACUM", 4, 6);
        Component lowDigit = drawing.splitter(8, "0-3", 10, 6);
        drawing.wire(accumulator, drawing.end(lowDigit, "bus"));
        Component overNine = drawing.part(COMPARATOR, 24, 5, Map.of(WIDTH, 4), "¿pasa de 9?");
        drawing.wire(drawing.group(lowDigit, "0-3"), drawing.end(overNine, "A"));
        drawing.wire(drawing.constant("9", 4, 20, 11), drawing.end(overNine, "B"));
        Component overNinetyNine = drawing.part(COMPARATOR, 24, 23, Map.of(WIDTH, 8), "¿pasa de 99?");
        drawing.wire(accumulator, drawing.end(overNinetyNine, "A"), 8);
        drawing.wire(drawing.constant("0x99", 8, 20, 29), drawing.end(overNinetyNine, "B"));

        Component flags = drawing.splitter(4, "0|1|2", 8, 40);
        drawing.wire(drawing.pin(SHEET, "F", 4, 40), drawing.end(flags, "bus"));
        Component afterAddition = drawing.part(BUFFER, 18, 41, Map.of(NEGATE, true), "¿fue suma?");
        drawing.wire(drawing.group(flags, "2"), drawing.end(afterAddition, "in"));
        Component lowWrong = drawing.part(AND, 40, 11, Map.of(), "");
        drawing.wire(drawing.end(overNine, "A>B"), drawing.end(lowWrong, "in0"));
        drawing.wire(drawing.end(afterAddition, "out"), drawing.end(lowWrong, "in1"), 36);
        Component highWrong = drawing.part(AND, 40, 29, Map.of(), "");
        drawing.wire(drawing.end(overNinetyNine, "A>B"), drawing.end(highWrong, "in0"));
        drawing.wire(drawing.end(afterAddition, "out"), drawing.end(highWrong, "in1"), 36);

        Component six = drawing.part(OR, 48, 13, Map.of(), "¿06?");
        drawing.wire(drawing.end(lowWrong, "out"), drawing.end(six, "in0"));
        drawing.wire(drawing.group(flags, "1"), drawing.end(six, "in1"), 14, 36, 46);
        Component sixty = drawing.part(OR, 48, 31, Map.of(), "¿60?");
        drawing.wire(drawing.end(highWrong, "out"), drawing.end(sixty, "in0"));
        drawing.wire(drawing.group(flags, "0"), drawing.end(sixty, "in1"), 12, 38, 44);
        joinDigits(drawing, drawing.end(six, "out"), drawing.end(sixty, "out"));
        drawing.text(2, 50, """
                Dos dígitos decimales en un byte: si el de abajo pasó de 9 se corrige con 06, y si el número pasó de 99
                con 60. H y C recuerdan que el dígito ya se había pasado. Después de una resta solo cuentan H y C.""");
        return drawing.finish();
    }

    /** 0110 in a digit is its two middle bits at 1; the pins are grouped by who drives them, not by weight. */
    private static void joinDigits(SheetDrawing drawing, End six, End sixty) {
        Component byteOfDigits = drawing.joiner(8, "0|3|4|7|1|2|5|6", 66, 14);
        End zero = drawing.constant("0", 1, 62, 9);
        for (String bit : List.of("0", "3", "4", "7")) {
            drawing.wire(zero, drawing.group(byteOfDigits, bit), 64);
        }
        for (String bit : List.of("1", "2")) {
            drawing.wire(six, drawing.group(byteOfDigits, bit), LOW_LANE);
        }
        for (String bit : List.of("5", "6")) {
            drawing.wire(sixty, drawing.group(byteOfDigits, bit), HIGH_LANE);
        }
        drawing.wire(drawing.end(byteOfDigits, "bus"), drawing.pin(SHEET, "CORRECCION", 74, 14));
        drawing.wire(sixty, drawing.pin(SHEET, "LLEVA60", 74, 33));
    }

    static DefinitionBundle bundle() {
        return SHEET.define(body());
    }
}
