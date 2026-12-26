package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.data;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.result;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.select;
import static cl.almejo.vsim.core.bundled.sm83.SheetParts.bus;
import static cl.almejo.vsim.core.bundled.sm83.SheetParts.group;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.bundled.sm83.MicroSignals.ProgramCounter;
import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Part;
import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.document.Component;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** «Program counter»: PC and everything it can take. */
final class ProgramCounterSheet {

    private static final int RESTART_MASK = 0x38;

    private final RoutedDrawing drawing = new RoutedDrawing("Program counter");
    private final End load = drawing.input("LOAD", MicroField.PROGRAM_COUNTER.width(), 0, 50);
    private final Component wideRestart = drawing.extender(8, 16, false, 40, 24, "RST");
    private final Component wideVector = drawing.extender(8, 16, false, 40, 36, "Vector");
    private final Component source = drawing.mux(8, 16, 58, 4, "What loads");

    private ProgramCounterSheet() {
    }

    static Part part() {
        ProgramCounterSheet sheet = new ProgramCounterSheet();
        sheet.draw();
        return sheet.drawing.part("sm83-counter",
                List.of("FETCH", "SUM", "HL", "VECTOR", "IR", "LOAD", "WZ", "CLR", "CLK"),
                List.of("PC"), 0, size -> Optional.of(Shapes.register(size, "PC")));
    }

    private void draw() {
        drawing.explain(0, -8, "PC takes the sum (in a fetch), WZ, HL, the vector of an RST or that of an interrupt.");
        vectors();
        source();
        counter();
    }

    /** The address of an RST, from its opcode, and the one of an interrupt. */
    private void vectors() {
        End mask = drawing.constant(8, RESTART_MASK, 14, 30);
        Component restart = drawing.place(AND, 28, 24, Map.of(WIDTH, 8), "IR and 38h");
        End opcode = drawing.input("IR", 8, 0, 24);
        drawing.wire(opcode, drawing.end(restart, "in0"));
        drawing.wire(mask, drawing.end(restart, "in1"));
        drawing.wire(drawing.end(restart, "out"), drawing.end(wideRestart, "in"));
        End vector = drawing.input("VECTOR", 8, 0, 36);
        drawing.wire(vector, drawing.end(wideVector, "in"));
    }

    /** What loads, as LOAD says. */
    private void source() {
        End nothing = drawing.constant(16, 0, 40, 46);
        End sum = drawing.input("SUM", 16, 0, 2);
        drawing.wire(sum, drawing.data(source, ProgramCounter.KEEP), drawing.data(source, ProgramCounter.SUM));
        End latches = drawing.input("WZ", 16, 0, 8);
        drawing.wire(latches, drawing.data(source, ProgramCounter.LATCHES));
        End pairHl = drawing.input("HL", 16, 0, 14);
        drawing.wire(pairHl, drawing.data(source, ProgramCounter.HL));
        drawing.wire(drawing.end(wideRestart, "out"), drawing.data(source, ProgramCounter.RESTART));
        drawing.wire(drawing.end(wideVector, "out"), drawing.data(source, ProgramCounter.INTERRUPT));
        drawing.wire(nothing, data(source, 6), data(source, 7));
        drawing.wire(load, select(source));
    }

    /** PC, which stores in a fetch or when LOAD says something. */
    private void counter() {
        Component bits = drawing.splitter(MicroField.PROGRAM_COUNTER.width(), "", 20, 52, "Load");
        drawing.wire(load, bus(bits));
        Component either = drawing.gate(OR, 4, 36, 54, "Loads?");
        End fetching = drawing.input("FETCH", 1, 0, 60);
        drawing.wire(fetching, drawing.end(either, "in0"));
        for (int bit = 0; bit < MicroField.PROGRAM_COUNTER.width(); bit++) {
            drawing.wire(group(bits, bit), drawing.end(either, "in" + (1 + bit)));
        }
        Component programCounter = drawing.register(16, 72, 32, "PC");
        drawing.wire(result(source), drawing.end(programCounter, "D"));
        drawing.wire(drawing.end(either, "out"), drawing.end(programCounter, "EN"));
        End clear = drawing.input("CLR", 1, 0, 74);
        drawing.wire(clear, drawing.end(programCounter, "CLR"));
        End clock = drawing.input("CLK", 1, 0, 68);
        drawing.wire(clock, drawing.end(programCounter, "CLK"));
        drawing.wire(drawing.end(programCounter, "Q"), drawing.output("PC", 16, 96, 34));
    }
}
