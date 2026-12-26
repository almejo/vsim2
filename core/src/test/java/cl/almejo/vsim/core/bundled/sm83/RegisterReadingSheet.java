package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.bundled.sm83.RegistersSheet.CODES;
import static cl.almejo.vsim.core.bundled.sm83.RegistersSheet.NAMES;
import static cl.almejo.vsim.core.bundled.sm83.RegistersSheet.PAIRS;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.data;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.result;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.select;
import static cl.almejo.vsim.core.bundled.sm83.SheetParts.bus;
import static cl.almejo.vsim.core.bundled.sm83.SheetParts.group;

import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairSelect;
import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Part;
import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.document.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/** «Register reading»: what leaves the registers, the two of the opcode's digits and the pairs. */
final class RegisterReadingSheet {

    /** How many rows lower the outputs begin, to leave by the middle of its shape. */
    private static final int OUTPUT_ROWS = 4;
    /** The pairs of two registers that an opcode can name: BC, DE and HL. */
    private static final int OPCODE_PAIRS = 3;
    private static final int HL = 2;

    private final RoutedDrawing drawing = new RoutedDrawing("Register reading");
    private final List<End> registers = IntStream.range(0, NAMES.size())
            .mapToObj(index -> drawing.input(NAMES.get(index), 8, 0, 4 + 10 * index)).toList();
    private final End stackPointer = drawing.input("SP", 16, 0, 90);
    private final End opcode = drawing.input("IR", 8, 0, 104);
    private final End pairSelect = drawing.input("WHICH", MicroField.PAIR_SELECT.width(), 0, 118);
    private final Component low = drawing.mux(8, 8, 40, 2, "R");
    private final Component middle = drawing.mux(8, 8, 40, 30, "R2");
    private final List<Component> pairs = IntStream.range(0, OPCODE_PAIRS)
            .mapToObj(index -> drawing.joiner(16, "8-15|0-7", 68, 2 + 10 * index, PAIRS.get(index))).toList();
    private final Component last = drawing.mux(2, 16, 82, 60, "SP or AF");
    private final Component selected = drawing.mux(4, 16, 118, 42, "PAIR");

    private RegisterReadingSheet() {
    }

    static Part part() {
        RegisterReadingSheet sheet = new RegisterReadingSheet();
        sheet.draw();
        List<String> inputs = new ArrayList<>(NAMES);
        inputs.addAll(List.of("F", "SP", "IR", "WHICH"));
        return sheet.drawing.part("sm83-reading", inputs, List.of("R", "R2", "PAIR", "HL"), OUTPUT_ROWS,
                size -> Optional.of(Shapes.selector(size)));
    }

    private void draw() {
        drawing.explain(0, -8, "Picks what leaves: a register, as IR says, and a 16-bit pair, as the row says.");
        registersOfTheOpcode();
        pairs();
        selectedPair();
        outputs();
    }

    /** R and R2: the registers the two digits of the opcode name. */
    private void registersOfTheOpcode() {
        Component digits = drawing.splitter(8, "0-2|3-5", 20, 102, "Digits");
        drawing.wire(opcode, bus(digits));
        for (int index = 0; index < NAMES.size(); index++) {
            drawing.wire(registers.get(index), data(low, CODES.get(index)), data(middle, CODES.get(index)));
        }
        End nothing = drawing.constant(8, 0, 30, 76);
        drawing.wire(nothing, data(low, 6), data(middle, 6));
        drawing.wire(group(digits, 0), select(low));
        drawing.wire(group(digits, 1), select(middle));
    }

    /** BC, DE and HL, and the fourth pair: SP or, for PUSH and POP, AF. */
    private void pairs() {
        for (int index = 0; index < OPCODE_PAIRS; index++) {
            drawing.wire(registers.get(2 * index), group(pairs.get(index), 0));
            drawing.wire(registers.get(2 * index + 1), group(pairs.get(index), 1));
        }
        Component accumulatorAndFlags = drawing.joiner(16, "8-15|4-7|0-3", 68, 40, "AF");
        drawing.wire(registers.getLast(), group(accumulatorAndFlags, 0));
        End flags = drawing.input("F", 4, 0, 76);
        drawing.wire(flags, group(accumulatorAndFlags, 1));
        drawing.wire(drawing.constant(4, 0, 58, 50), group(accumulatorAndFlags, 2));
        Component selection = drawing.decoder(MicroField.PAIR_SELECT.width(), 30, 116, "Which pair");
        drawing.wire(pairSelect, drawing.end(selection, "A"));
        drawing.wire(stackPointer, data(last, 0));
        drawing.wire(bus(accumulatorAndFlags), data(last, 1));
        drawing.wire(drawing.line(selection, PairSelect.STACK), select(last));
    }

    /** The pair the opcode names, and the one the row asks for. */
    private void selectedPair() {
        Component digitsOfPair = drawing.splitter(8, "4-5", 80, 104, "IR 5-4");
        drawing.wire(opcode, bus(digitsOfPair));
        Component byOpcode = drawing.mux(4, 16, 98, 40, "Pair rr");
        for (int index = 0; index < OPCODE_PAIRS; index++) {
            drawing.wire(bus(pairs.get(index)), data(byOpcode, index));
        }
        drawing.wire(result(last), data(byOpcode, 3));
        drawing.wire(group(digitsOfPair, 0), select(byOpcode));
        drawing.wire(result(byOpcode), drawing.data(selected, PairSelect.OPCODE),
                drawing.data(selected, PairSelect.STACK));
        drawing.wire(bus(pairs.get(HL)), drawing.data(selected, PairSelect.HL));
        drawing.wire(stackPointer, drawing.data(selected, PairSelect.SP));
        drawing.wire(pairSelect, select(selected));
    }

    /** What leaves the sheet. */
    private void outputs() {
        drawing.wire(result(low), drawing.output("R", 8, 140, 6));
        drawing.wire(result(middle), drawing.output("R2", 8, 140, 22));
        drawing.wire(result(selected), drawing.output("PAIR", 16, 140, 46));
        drawing.wire(bus(pairs.get(HL)), drawing.output("HL", 16, 140, 70));
    }
}
