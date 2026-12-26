package cl.almejo.vsim.core.bundled.sm83;


import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;

/** «Rotations»: no gate at all. A rotation is the same eight wires in another place, and a multiplexer picks it. */
final class RotationsSheet {

    static final InnerSheet SHEET = new InnerSheet("sm83-rotations", "Rotations", new GridSize(20, 14), List.of(
            PinSpec.input("B", 0, 3, 8), PinSpec.input("IR", 0, 7, 8), PinSpec.input("F", 0, 11, 4),
            PinSpec.output("ROT", 20, 3, 8), PinSpec.output("COUT", 20, 7)));

    private static final int TOP_BIT_LANE = 20;
    private static final int BOTTOM_BIT_LANE = 22;
    private static final int CARRY_LANE = 24;
    private static final int KIND_LANE = 32;
    private static final int ZERO_LANE = 34;
    private static final int ENTERING_LANE = 56;

    private final SheetDrawing drawing = new SheetDrawing(SHEET.title());
    private final End operand = drawing.pin(SHEET, "B", 4, 10);
    private final Component leftSource = drawing.splitter(8, "0-6|7", 14, 10);
    private final Component rightSource = drawing.splitter(8, "1-7|0", 14, 38);
    private final Component swapSource = drawing.splitter(8, "0-3|4-7", 14, 62);
    private final Component shiftedLeft = drawing.joiner(8, "1-7|0", 60, 10);
    private final Component shiftedRight = drawing.joiner(8, "0-6|7", 60, 38);
    private final Component swapped = drawing.joiner(8, "4-7|0-3", 60, 62);
    private final Component entersBelow = drawing.mux(4, 1, 36, 14, "in at bottom");
    private final Component entersAbove = drawing.mux(4, 1, 36, 42, "in at top");
    private final Component turned = drawing.mux(8, 8, 90, 14, "which one");
    private final Component leaving = drawing.mux(8, 1, 90, 44, "what leaves");
    private final End topBit = drawing.group(leftSource, "7");
    private final End bottomBit = drawing.group(rightSource, "0");

    private RotationsSheet() {
    }

    static CircuitBuilder body() {
        return new RotationsSheet().draw();
    }

    private CircuitBuilder draw() {
        for (Component source : List.of(leftSource, rightSource, swapSource)) {
            drawing.wire(operand, drawing.end(source, "bus"), 8);
        }
        drawing.wire(drawing.group(leftSource, "0-6"), drawing.group(shiftedLeft, "1-7"));
        drawing.wire(drawing.group(rightSource, "1-7"), drawing.group(shiftedRight, "0-6"));
        drawing.wire(drawing.group(swapSource, "0-3"), drawing.group(swapped, "4-7"));
        drawing.wire(drawing.group(swapSource, "4-7"), drawing.group(swapped, "0-3"));
        chooseWhatEnters();
        chooseTheRotation();
        chooseWhatLeaves();
        drawing.explain(2, 92, """
                To the left (RLC, RL, SLA) each bit goes up one place, and to the right (RRC, RR, SRA, SRL) it goes
                down one. SWAP exchanges the two halves. All that is left is which bit enters the empty place: the one
                that left at the other side, the flag C, a 0, or bit 7 itself (SRA). The bit that leaves goes to the
                flag C.""");
        return drawing.finish();
    }

    /** Bits 5 and 4 of the opcode: around, through C, shifting with the sign, shifting with a 0. */
    private void chooseWhatEnters() {
        Component flags = drawing.splitter(4, "0", 10, 30);
        drawing.wire(drawing.pin(SHEET, "F", 4, 30), drawing.end(flags, "bus"));
        End carry = drawing.group(flags, "0");
        drawing.wire(topBit, drawing.end(entersBelow, "D0"), TOP_BIT_LANE);
        drawing.wire(carry, drawing.end(entersBelow, "D1"), CARRY_LANE);
        End zeroBelow = drawing.constant("0", 1, 30, 21);
        drawing.wire(zeroBelow, drawing.end(entersBelow, "D2"));
        drawing.wire(zeroBelow, drawing.end(entersBelow, "D3"), ZERO_LANE);
        drawing.wire(bottomBit, drawing.end(entersAbove, "D0"), BOTTOM_BIT_LANE);
        drawing.wire(carry, drawing.end(entersAbove, "D1"), CARRY_LANE);
        drawing.wire(topBit, drawing.end(entersAbove, "D2"), TOP_BIT_LANE);
        drawing.wire(drawing.constant("0", 1, 30, 51), drawing.end(entersAbove, "D3"));
        drawing.wire(drawing.end(entersBelow, "Y"), drawing.group(shiftedLeft, "0"), ENTERING_LANE);
        drawing.wire(drawing.end(entersAbove, "Y"), drawing.group(shiftedRight, "7"), ENTERING_LANE);
    }

    private void chooseTheRotation() {
        Component opcode = drawing.splitter(8, "3-5", 8, 84);
        drawing.wire(drawing.pin(SHEET, "IR", 4, 84), drawing.end(opcode, "bus"));
        End operation = drawing.group(opcode, "3-5");
        Component kind = drawing.splitter(3, "1-2", 22, 85);
        drawing.wire(operation, drawing.end(kind, "bus"));
        drawing.wire(drawing.group(kind, "1-2"), drawing.end(entersBelow, "S"), KIND_LANE, 28);
        drawing.wire(drawing.group(kind, "1-2"), drawing.end(entersAbove, "S"), KIND_LANE, 56);
        drawing.wire(operation, drawing.end(turned, "S"), 18, 89, 100, 36);
        drawing.wire(operation, drawing.end(leaving, "S"), 18, 89);
        for (int code = 0; code < 8; code++) {
            boolean right = code % 2 == 1;
            Component source = code == 6 ? swapped : right ? shiftedRight : shiftedLeft;
            drawing.wire(drawing.end(source, "bus"), drawing.end(turned, "D" + code),
                    code == 6 ? 82 : right ? 84 : 80);
        }
        drawing.wire(drawing.end(turned, "Y"), drawing.pin(SHEET, "ROT", 110, 18));
    }

    private void chooseWhatLeaves() {
        for (int code = 0; code < 8; code++) {
            End data = drawing.end(leaving, "D" + code);
            if (code == 6) {
                drawing.wire(drawing.constant("0", 1, 76, 59), data);
            } else if (code % 2 == 1) {
                drawing.wire(bottomBit, data, BOTTOM_BIT_LANE, 76, 86);
            } else {
                drawing.wire(topBit, data, TOP_BIT_LANE, 73, 78);
            }
        }
        drawing.wire(drawing.end(leaving, "Y"), drawing.pin(SHEET, "COUT", 110, 48));
    }

    static DefinitionBundle bundle() {
        return SHEET.shaped(Shapes.rotation(SHEET.size())).define(body());
    }
}
