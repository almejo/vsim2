package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.bundled.sm83.RegistersSheet.CODES;
import static cl.almejo.vsim.core.bundled.sm83.RegistersSheet.NAMES;
import static cl.almejo.vsim.core.bundled.sm83.RegistersSheet.PAIRS;
import static cl.almejo.vsim.core.bundled.sm83.SheetParts.bus;
import static cl.almejo.vsim.core.bundled.sm83.SheetParts.group;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.NEGATE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;

import cl.almejo.vsim.core.bundled.sm83.MicroSignals.ByteStore;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairSelect;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairStore;
import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Part;
import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.document.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** «Targets»: which registers the edge writes. */
final class RegisterTargetsSheet {

    /** The code of A in the opcodes. */
    private static final int ACCUMULATOR = 7;

    private final RoutedDrawing drawing = new RoutedDrawing("Targets");
    private final End opcode = drawing.input("IR", 8, 0, 20);
    private final Component kind = drawing.decoder(MicroField.BYTE_STORE.width(), 14, 2, "Byte");
    private final Component low = drawing.decoder(3, 32, 14, "IR 2-0");
    private final Component middle = drawing.decoder(3, 32, 38, "IR 5-3");
    private final Component unless = drawing.gate(AND, 2, 44, 60, "Except CP");

    private RegisterTargetsSheet() {
    }

    static Part part() {
        RegisterTargetsSheet sheet = new RegisterTargetsSheet();
        sheet.draw();
        List<String> outputs = new ArrayList<>();
        NAMES.forEach(name -> outputs.add("RES_" + name));
        PAIRS.forEach(pair -> outputs.add("PAIR_" + pair));
        return sheet.drawing.part("sm83-targets", List.of("PAIR", "BYTE", "WHICH", "IR"), outputs);
    }

    private void draw() {
        drawing.explain(0, -8, "Which registers are written: by the field and by the digits of the opcode in IR.");
        digits();
        exceptCompare();
        bytes();
        pairs();
    }

    /** The two digits of the opcode, each open when BYTE asks for it. */
    private void digits() {
        End byteStore = drawing.input("BYTE", MicroField.BYTE_STORE.width(), 0, 4);
        drawing.wire(byteStore, drawing.end(kind, "A"));
        Component fields = drawing.splitter(8, "0-2|3-5", 12, 24, "Digits");
        drawing.wire(opcode, bus(fields));
        drawing.wire(group(fields, 0), drawing.end(low, "A"));
        drawing.wire(group(fields, 1), drawing.end(middle, "A"));
        drawing.wire(drawing.line(kind, ByteStore.REGISTER_LOW), drawing.end(low, "EN"));
        drawing.wire(drawing.line(kind, ByteStore.REGISTER_MIDDLE), drawing.end(middle, "EN"));
    }

    /** The operations write A, except CP. */
    private void exceptCompare() {
        Component bits = drawing.splitter(8, "3|4|5", 12, 56, "IR 5-3");
        drawing.wire(opcode, bus(bits));
        Component notCompare = drawing.place(AND, 30, 62, Map.of("inputs", 3, NEGATE, true), "Not CP");
        for (int bit = 0; bit < 3; bit++) {
            drawing.wire(group(bits, bit), drawing.end(notCompare, "in" + bit));
        }
        drawing.wire(drawing.line(kind, ByteStore.ACCUMULATOR_UNLESS_COMPARE), drawing.end(unless, "in0"));
        drawing.wire(drawing.end(notCompare, "out"), drawing.end(unless, "in1"));
    }

    /** The registers of one byte, by either digit of the opcode; A has more ways. */
    private void bytes() {
        for (int index = 0; index < NAMES.size() - 1; index++) {
            Component either = drawing.gate(OR, 2, 60, 2 + 8 * index, "Write " + NAMES.get(index));
            drawing.wire(drawing.end(low, "Y" + CODES.get(index)), drawing.end(either, "in0"));
            drawing.wire(drawing.end(middle, "Y" + CODES.get(index)), drawing.end(either, "in1"));
            drawing.wire(drawing.end(either, "out"), drawing.output("RES_" + NAMES.get(index), 1, 96, 4 + 8 * index));
        }
        Component accumulator = drawing.gate(OR, 4, 60, 52, "Write A");
        drawing.wire(drawing.end(low, "Y" + ACCUMULATOR), drawing.end(accumulator, "in0"));
        drawing.wire(drawing.end(middle, "Y" + ACCUMULATOR), drawing.end(accumulator, "in1"));
        drawing.wire(drawing.line(kind, ByteStore.ACCUMULATOR), drawing.end(accumulator, "in2"));
        drawing.wire(drawing.end(unless, "out"), drawing.end(accumulator, "in3"));
        drawing.wire(drawing.end(accumulator, "out"), drawing.output("RES_A", 1, 96, 54));
    }

    /** The pairs, by the digits of the opcode or by the row. */
    private void pairs() {
        Component pairKind = drawing.decoder(MicroField.PAIR_STORE.width(), 14, 68, "Pair");
        End pairStore = drawing.input("PAIR", MicroField.PAIR_STORE.width(), 0, 66);
        drawing.wire(pairStore, drawing.end(pairKind, "A"));
        Component code = drawing.splitter(8, "4-5", 12, 81, "IR 5-4");
        drawing.wire(opcode, bus(code));
        Component which = drawing.decoder(2, 32, 68, "rr");
        drawing.wire(group(code, 0), drawing.end(which, "A"));
        drawing.wire(drawing.line(pairKind, PairStore.SELECTED), drawing.end(which, "EN"));
        Component selection = drawing.decoder(MicroField.PAIR_SELECT.width(), 14, 86, "Which pair");
        End pairSelect = drawing.input("WHICH", MicroField.PAIR_SELECT.width(), 0, 84);
        drawing.wire(pairSelect, drawing.end(selection, "A"));
        drawing.wire(drawing.end(which, "Y0"), drawing.output("PAIR_BC", 1, 96, 66));
        drawing.wire(drawing.end(which, "Y1"), drawing.output("PAIR_DE", 1, 96, 72));
        Component pairHl = drawing.gate(OR, 2, 60, 74, "Write HL");
        drawing.wire(drawing.end(which, "Y2"), drawing.end(pairHl, "in0"));
        drawing.wire(drawing.line(pairKind, PairStore.HL), drawing.end(pairHl, "in1"));
        drawing.wire(drawing.end(pairHl, "out"), drawing.output("PAIR_HL", 1, 96, 78));
        Component pops = drawing.gate(AND, 2, 60, 84, "POP AF");
        drawing.wire(drawing.end(which, "Y3"), drawing.end(pops, "in0"));
        drawing.wire(drawing.line(selection, PairSelect.STACK), drawing.end(pops, "in1"));
        drawing.wire(drawing.end(pops, "out"), drawing.output("PAIR_AF", 1, 96, 86));
    }
}
