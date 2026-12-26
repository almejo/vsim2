package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.data;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.result;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.select;
import static cl.almejo.vsim.core.bundled.sm83.SheetParts.bus;
import static cl.almejo.vsim.core.bundled.sm83.SheetParts.group;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUFFER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.NEGATE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;

import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairSelect;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairSource;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairStore;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.StackPointer;
import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Part;
import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.document.Component;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** «Stack pointer»: SP, which also is the fourth pair of the opcodes. */
final class StackPointerSheet {

    private final RoutedDrawing drawing = new RoutedDrawing("Stack pointer");
    private final End fromSum = drawing.input("SP_SUM", 1, 0, 54);
    private final Component pair = drawing.gate(AND, 4, 44, 20, "Is SP");
    private final Component chosen = drawing.mux(2, 16, 62, 34, "Sum or pair");

    private StackPointerSheet() {
    }

    static Part part() {
        StackPointerSheet sheet = new StackPointerSheet();
        sheet.draw();
        return sheet.drawing.part("sm83-stack",
                List.of("IR", "SUM", "WHICH", "PAIR", "SOURCE", "SP_SUM", "RES", "Z", "CLR", "CLK"),
                List.of("SP"), 0, size -> Optional.of(Shapes.register(size, "SP")));
    }

    private void draw() {
        drawing.explain(0, -8, "SP takes the sum (PUSH, POP) or the value of a pair when the digits in IR say SP.");
        selection();
        value();
        pointer();
    }

    /** Whether the pair the opcode names is SP. */
    private void selection() {
        Component kind = drawing.decoder(MicroField.PAIR_STORE.width(), 16, 2, "Pair");
        End pairStore = drawing.input("PAIR", MicroField.PAIR_STORE.width(), 0, 4);
        drawing.wire(pairStore, drawing.end(kind, "A"));
        Component selection = drawing.decoder(MicroField.PAIR_SELECT.width(), 16, 16, "Which pair");
        End pairSelect = drawing.input("WHICH", MicroField.PAIR_SELECT.width(), 0, 14);
        drawing.wire(pairSelect, drawing.end(selection, "A"));
        Component notStack = drawing.place(BUFFER, 30, 20, Map.of(NEGATE, true), "Not AF");
        drawing.wire(drawing.line(selection, PairSelect.STACK), drawing.end(notStack, "in"));
        Component digits = drawing.splitter(8, "4|5", 20, 40, "IR 5-4");
        End opcode = drawing.input("IR", 8, 0, 24);
        drawing.wire(opcode, bus(digits));
        drawing.wire(drawing.line(kind, PairStore.SELECTED), drawing.end(pair, "in0"));
        drawing.wire(drawing.end(notStack, "out"), drawing.end(pair, "in1"));
        drawing.wire(group(digits, 0), drawing.end(pair, "in2"));
        drawing.wire(group(digits, 1), drawing.end(pair, "in3"));
    }

    /** What SP takes: the sum, or the two bytes of a pair. */
    private void value() {
        Component joined = drawing.joiner(16, "8-15|0-7", 30, 36, "RES:Z");
        End resultByte = drawing.input("RES", 8, 0, 36);
        drawing.wire(resultByte, group(joined, 0));
        End low = drawing.input("Z", 8, 0, 40);
        drawing.wire(low, group(joined, 1));
        Component value = drawing.mux(2, 16, 46, 34, "Value");
        End sum = drawing.input("SUM", 16, 0, 30);
        drawing.wire(sum, drawing.data(value, PairSource.SUM));
        drawing.wire(bus(joined), drawing.data(value, PairSource.RESULT_AND_LATCH));
        End origin = drawing.input("SOURCE", 1, 0, 46);
        drawing.wire(origin, select(value));
        drawing.wire(result(value), drawing.data(chosen, StackPointer.KEEP));
        drawing.wire(sum, drawing.data(chosen, StackPointer.SUM));
        drawing.wire(fromSum, select(chosen));
    }

    /** SP, which stores in either case. */
    private void pointer() {
        Component either = drawing.gate(OR, 2, 62, 54, "Loads?");
        drawing.wire(drawing.end(pair, "out"), drawing.end(either, "in0"));
        drawing.wire(fromSum, drawing.end(either, "in1"));
        Component stackPointer = drawing.register(16, 78, 40, "SP");
        drawing.wire(result(chosen), drawing.end(stackPointer, "D"));
        drawing.wire(drawing.end(either, "out"), drawing.end(stackPointer, "EN"));
        End clear = drawing.input("CLR", 1, 0, 68);
        drawing.wire(clear, drawing.end(stackPointer, "CLR"));
        End clock = drawing.input("CLK", 1, 0, 62);
        drawing.wire(clock, drawing.end(stackPointer, "CLK"));
        drawing.wire(drawing.end(stackPointer, "Q"), drawing.output("SP", 16, 100, 42));
    }
}
