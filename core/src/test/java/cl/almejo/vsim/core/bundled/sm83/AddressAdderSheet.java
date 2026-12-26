package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.data;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.result;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.select;
import static cl.almejo.vsim.core.bundled.sm83.SheetParts.bus;
import static cl.almejo.vsim.core.bundled.sm83.SheetParts.group;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.ADDER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUFFER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.NEGATE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.bundled.sm83.MicroSignals.Address;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.Base;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.Step;
import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Part;
import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.document.Component;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** «Address adder»: the base of the address and what is added to it. */
final class AddressAdderSheet {

    private static final int WORD_MASK = 0xFFFF;
    private static final int HIGH_PAGE_BYTE = 0xFF;

    private final RoutedDrawing drawing = new RoutedDrawing("Address adder");
    private final End low = drawing.input("Z", 8, 0, 28);
    private final Component fetchBase = drawing.mux(2, 16, 66, 8, "Fetch: PC");
    private final Component fetchStep = drawing.mux(2, 16, 66, 60, "Fetch: +1");

    private AddressAdderSheet() {
    }

    static Part part() {
        AddressAdderSheet sheet = new AddressAdderSheet();
        sheet.draw();
        return sheet.drawing.part("sm83-adder",
                List.of("BASE", "STEP", "FETCH", "HOLD", "PC", "SP", "WZ", "Z", "PAIR", "C"),
                List.of("BASE_OUT", "SUM"), 0, size -> Optional.of(Shapes.adder(size)));
    }

    private void draw() {
        drawing.explain(0, -8, "A single adder: a base plus 0, +1, −1 or the signed byte Z. In a fetch: PC plus 1.");
        bases();
        steps();
        sum();
    }

    /** The base the row asks for; in a fetch, PC. */
    private void bases() {
        End page = drawing.constant(8, HIGH_PAGE_BYTE, 14, 46);
        Component pageLatch = drawing.joiner(16, "8-15|0-7", 30, 28, "FF00+Z");
        Component pageC = drawing.joiner(16, "8-15|0-7", 30, 38, "FF00+C");
        drawing.wire(page, group(pageLatch, 0), group(pageC, 0));
        drawing.wire(low, group(pageLatch, 1));
        End registerC = drawing.input("C", 8, 0, 38);
        drawing.wire(registerC, group(pageC, 1));
        End noBase = drawing.constant(16, 0, 30, 52);
        Component bases = drawing.mux(8, 16, 50, 4, "Base");
        End programCounter = drawing.input("PC", 16, 0, 2);
        drawing.wire(programCounter, drawing.data(bases, Base.PROGRAM_COUNTER));
        End stackPointer = drawing.input("SP", 16, 0, 8);
        drawing.wire(stackPointer, drawing.data(bases, Base.STACK_POINTER));
        End latches = drawing.input("WZ", 16, 0, 14);
        drawing.wire(latches, drawing.data(bases, Base.LATCHES));
        End pair = drawing.input("PAIR", 16, 0, 20);
        drawing.wire(pair, drawing.data(bases, Base.PAIR));
        drawing.wire(bus(pageLatch), drawing.data(bases, Base.HIGH_PAGE_LATCH));
        drawing.wire(bus(pageC), drawing.data(bases, Base.HIGH_PAGE_C));
        drawing.wire(noBase, data(bases, 6), data(bases, 7));
        End base = drawing.input("BASE", MicroField.BASE.width(), 0, 48);
        drawing.wire(base, select(bases));
        drawing.wire(result(bases), data(fetchBase, 0));
        drawing.wire(programCounter, data(fetchBase, 1));
    }

    /** What is added: nothing, one, minus one or the signed byte; in a fetch, one unless PC is held. */
    private void steps() {
        End zero = drawing.constant(16, 0, 18, 58);
        End one = drawing.constant(16, 1, 18, 62);
        End minusOne = drawing.constant(16, WORD_MASK, 18, 66);
        Component signed = drawing.extender(8, 16, true, 26, 72, "Signed Z");
        drawing.wire(low, drawing.end(signed, "in"));
        Component steps = drawing.mux(4, 16, 44, 58, "Step");
        drawing.wire(zero, drawing.data(steps, Step.ZERO));
        drawing.wire(one, drawing.data(steps, Step.PLUS_ONE));
        drawing.wire(minusOne, drawing.data(steps, Step.MINUS_ONE));
        drawing.wire(drawing.end(signed, "out"), drawing.data(steps, Step.OFFSET));
        End step = drawing.input("STEP", MicroField.STEP.width(), 0, 58);
        drawing.wire(step, select(steps));
        Component keep = drawing.place(BUFFER, 14, 80, Map.of(NEGATE, true), "Not held");
        End hold = drawing.input("HOLD", 1, 0, 78);
        drawing.wire(hold, drawing.end(keep, "in"));
        Component advance = drawing.extender(1, 16, false, 30, 84, "0 or 1");
        drawing.wire(drawing.end(keep, "out"), drawing.end(advance, "in"));
        drawing.wire(result(steps), data(fetchStep, 0));
        drawing.wire(drawing.end(advance, "out"), data(fetchStep, 1));
        End fetching = drawing.input("FETCH", 1, 0, 68);
        drawing.wire(fetching, select(fetchBase), select(fetchStep));
    }

    /** The sum of both, and the base alone. */
    private void sum() {
        Component sum = drawing.place(ADDER, 86, 30, Map.of(WIDTH, 16), "Sum");
        drawing.wire(result(fetchBase), drawing.end(sum, "A"));
        drawing.wire(result(fetchStep), drawing.end(sum, "B"));
        drawing.wire(result(fetchBase), drawing.output("BASE_OUT", 16, 102, 14));
        drawing.wire(drawing.end(sum, "S"), drawing.output("SUM", 16, 102, 36));
    }
}
