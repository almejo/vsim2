package cl.almejo.vsim.core.bundled.sm83;


import cl.almejo.vsim.core.bundled.sm83.MicroSignals.OperandA;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.OperandB;
import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridSize;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;

/** «Operands»: what enters the ALU as a and as b, as two fields of the microcode say. */
final class OperandsSheet {

    static final InnerSheet SHEET = new InnerSheet("sm83-operands", "Operands", new GridSize(20, 50), List.of(
            PinSpec.input("DATA", 0, 3, 8), PinSpec.input("Z", 0, 7, 8), PinSpec.input("R", 0, 11, 8),
            PinSpec.input("R2", 0, 15, 8), PinSpec.input("PAIR", 0, 19, 16), PinSpec.input("HL", 0, 23, 16),
            PinSpec.input("PC", 0, 27, 16), PinSpec.input("SP", 0, 31, 16), PinSpec.input("ACC", 0, 35, 8),
            PinSpec.input("COMPUTE", 0, 39, MicroField.HALF_WIDTH), PinSpec.input("FIX", 0, 47, 8),
            PinSpec.output("A", 20, 18, 8), PinSpec.output("B", 20, 32, 8)));

    private static final String LOW = "0-7";
    private static final String HIGH = "8-15";
    /** The bit of {@link MicroField#OPERAND_B} that leaves the first eight sources and goes to the last two. */
    private static final int LAST_SOURCES = 8;
    private static final int ACCUMULATOR_LANE = 30;
    private static final int ZERO_LANE = 57;
    private static final int SOURCE_LANE = 55;

    private final SheetDrawing drawing = new SheetDrawing(SHEET.title());
    private final End accumulator = drawing.pin(SHEET, "ACC", 4, 25);
    private final Component fields = drawing.splitter(MicroField.HALF_WIDTH,
            SheetDrawing.bitsOf(MicroField.OPERAND_A) + "|" + SheetDrawing.bitsOf(MicroField.OPERAND_B), 8, 84);

    private OperandsSheet() {
    }

    static CircuitBuilder body() {
        return new OperandsSheet().draw();
    }

    private CircuitBuilder draw() {
        drawing.wire(drawing.pin(SHEET, "COMPUTE", 4, 84), drawing.end(fields, "bus"));
        chooseB();
        chooseA();
        drawing.explain(2, 96, """
                What is read from memory also goes through the ALU, as 0 + data: so everything that reaches an 8-bit
                register always comes from the same place. b has ten sources, so it is picked in two steps.""");
        return drawing.finish();
    }

    /** {@code bus} split in two, the high byte below. */
    private Component halves(String name, String groups, int row) {
        Component halves = drawing.splitter(16, groups, 10, row);
        drawing.wire(drawing.pin(SHEET, name, 4, row), drawing.end(halves, "bus"));
        return halves;
    }

    private void chooseB() {
        Component first = drawing.mux(8, 8, 60, 6, "sources of b");
        drawing.wire(drawing.pin(SHEET, "DATA", 4, 9), drawing.data(first, OperandB.DATA));
        drawing.wire(drawing.pin(SHEET, "Z", 4, 13), drawing.data(first, OperandB.LATCH), 38);
        drawing.wire(drawing.pin(SHEET, "R", 4, 17), drawing.data(first, OperandB.REGISTER_LOW), 40);
        drawing.wire(drawing.pin(SHEET, "R2", 4, 21), drawing.data(first, OperandB.REGISTER_MIDDLE), 42);
        drawing.wire(accumulator, drawing.data(first, OperandB.ACCUMULATOR), 44);
        Component pair = halves("PAIR", LOW + "|" + HIGH, 30);
        drawing.wire(drawing.group(pair, LOW), drawing.data(first, OperandB.PAIR_LOW), 46);
        drawing.wire(drawing.group(pair, HIGH), drawing.data(first, OperandB.PAIR_HIGH), 48);
        Component programCounter = halves("PC", LOW + "|" + HIGH, 36);
        drawing.wire(drawing.group(programCounter, LOW), drawing.data(first, OperandB.PROGRAM_COUNTER_LOW), 50);

        Component last = drawing.mux(2, 8, 60, 36, "the other two");
        drawing.wire(drawing.group(programCounter, HIGH), lastSource(last, OperandB.PROGRAM_COUNTER_HIGH));
        drawing.wire(drawing.pin(SHEET, "FIX", 4, 43), lastSource(last, OperandB.DECIMAL_CORRECTION), 40);
        Component chosen = drawing.mux(2, 8, 80, 7, "b");
        drawing.wire(drawing.end(first, "Y"), drawing.end(chosen, "D0"));
        drawing.wire(drawing.end(last, "Y"), drawing.end(chosen, "D1"), 74);
        drawing.wire(drawing.end(chosen, "Y"), drawing.pin(SHEET, "B", 98, 11));
        selectB(first, last, chosen);
    }

    private End lastSource(Component mux, OperandB source) {
        return drawing.end(mux, "D" + (source.ordinal() - LAST_SOURCES));
    }

    private void selectB(Component first, Component last, Component chosen) {
        Component code = drawing.splitter(MicroField.OPERAND_B.width(), "0-2|3", 30, 87);
        drawing.wire(drawing.group(fields, SheetDrawing.bitsOf(MicroField.OPERAND_B)), drawing.end(code, "bus"));
        drawing.wire(drawing.group(code, "0-2"), drawing.end(first, "S"), SOURCE_LANE, 28);
        Component lowest = drawing.splitter(3, "0", 57, 46);
        drawing.wire(drawing.group(code, "0-2"), drawing.end(lowest, "bus"), SOURCE_LANE);
        drawing.wire(drawing.group(lowest, "0"), drawing.end(last, "S"));
        drawing.wire(drawing.group(code, "3"), drawing.end(chosen, "S"));
    }

    private void chooseA() {
        Component chosen = drawing.mux(8, 8, 60, 54, "a");
        End zero = drawing.constant("0", 8, 52, 57);
        drawing.wire(zero, drawing.data(chosen, OperandA.ZERO));
        drawing.wire(drawing.constant("0xFF", 8, 52, 59), drawing.data(chosen, OperandA.ONES));
        drawing.wire(accumulator, drawing.data(chosen, OperandA.ACCUMULATOR), ACCUMULATOR_LANE);
        Component pair = halves("HL", HIGH + "|" + LOW, 63);
        drawing.wire(drawing.group(pair, HIGH), drawing.data(chosen, OperandA.H), 40);
        drawing.wire(drawing.group(pair, LOW), drawing.data(chosen, OperandA.L), 42);
        Component stackPointer = halves("SP", LOW, 70);
        drawing.wire(drawing.group(stackPointer, LOW), drawing.data(chosen, OperandA.STACK_POINTER_LOW), 44);
        for (int unused = OperandA.values().length; unused < 1 << MicroField.OPERAND_A.width(); unused++) {
            drawing.wire(zero, drawing.end(chosen, "D" + unused), ZERO_LANE);
        }
        drawing.wire(drawing.group(fields, SheetDrawing.bitsOf(MicroField.OPERAND_A)), drawing.end(chosen, "S"));
        drawing.wire(drawing.end(chosen, "Y"), drawing.pin(SHEET, "A", 98, 58));
    }

    static DefinitionBundle bundle() {
        return SHEET.shaped(Shapes.selector(SHEET.size())).define(body());
    }
}
