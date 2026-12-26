package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.data;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.result;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.select;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;

import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Part;
import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.document.Component;
import java.util.List;
import java.util.Optional;

/** «Register with two inputs»: one of 8 bits that takes half of a pair or the ALU's result, which wins. */
final class RegisterCellSheet {

    private final RoutedDrawing drawing = new RoutedDrawing("Register with two inputs");
    private final Component choose = drawing.mux(2, 8, 18, 0, "Which");
    private final Component either = drawing.gate(OR, 2, 18, 16, "Store");
    private final Component kept = drawing.register(8, 34, 6, "Register");

    private RegisterCellSheet() {
    }

    static Part part() {
        RegisterCellSheet sheet = new RegisterCellSheet();
        sheet.draw();
        return sheet.drawing.part("sm83-register", List.of("FROM_PAIR", "RES", "IF_PAIR", "IF_RES", "CLR", "CLK"),
                List.of("Q"), 0, size -> Optional.of(Shapes.register(size, "8 bits")));
    }

    private void draw() {
        drawing.explain(0, -6, "Stores half of a pair or the ALU's result; if both come, the ALU wins.");
        takes();
        keeps();
    }

    /** What it takes and when. */
    private void takes() {
        End pair = drawing.input("FROM_PAIR", 8, 0, 3);
        drawing.wire(pair, data(choose, 0));
        End resultByte = drawing.input("RES", 8, 0, 9);
        drawing.wire(resultByte, data(choose, 1));
        End fromResult = drawing.input("IF_RES", 1, 0, 22);
        drawing.wire(fromResult, select(choose), drawing.end(either, "in1"));
        End fromPair = drawing.input("IF_PAIR", 1, 0, 16);
        drawing.wire(fromPair, drawing.end(either, "in0"));
    }

    /** The register itself. */
    private void keeps() {
        drawing.wire(result(choose), drawing.end(kept, "D"));
        drawing.wire(drawing.end(either, "out"), drawing.end(kept, "EN"));
        End clear = drawing.input("CLR", 1, 0, 28);
        drawing.wire(clear, drawing.end(kept, "CLR"));
        End clock = drawing.input("CLK", 1, 0, 34);
        drawing.wire(clock, drawing.end(kept, "CLK"));
        drawing.wire(drawing.end(kept, "Q"), drawing.output("Q", 8, 58, 8));
    }
}
