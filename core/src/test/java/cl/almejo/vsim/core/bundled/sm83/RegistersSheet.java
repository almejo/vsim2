package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.data;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.result;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.select;
import static cl.almejo.vsim.core.bundled.sm83.SheetParts.bus;
import static cl.almejo.vsim.core.bundled.sm83.SheetParts.group;

import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairSource;
import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Box;
import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;

/**
 * «Registers»: A, F, B, C, D, E, H and L. The sheet splits the fields of the word, «Targets» says which register is
 * written, «Bank» keeps them and «Reading» picks what leaves.
 */
final class RegistersSheet {

    /** The registers of 8 bits, as the bank has them. */
    static final List<String> NAMES = List.of("B", "C", "D", "E", "H", "L", "A");
    /** The code of the opcodes of each name of {@link #NAMES}. */
    static final List<Integer> CODES = List.of(0, 1, 2, 3, 4, 5, 7);
    static final List<String> PAIRS = List.of("BC", "DE", "HL", "AF");

    private final RoutedDrawing drawing = new RoutedDrawing(Sheet.REGISTERS.title());
    private final Component stored = drawing.fields(20, 32, "STORE", MicroField.PAIR_SOURCE, MicroField.PAIR_STORE);
    private final Component computed = drawing.fields(20, 42, "COMPUTE", MicroField.BYTE_STORE, MicroField.PAIR_SELECT);
    private final Component high = drawing.mux(2, 8, 54, 0, "High byte");
    private final Component low = drawing.mux(2, 8, 54, 14, "Low byte");
    private final Box targets = drawing.box(RegisterTargetsSheet.part(), 54, 32, "Targets");
    private final Box bank = drawing.box(RegisterBankSheet.part(), 98, 20, "Bank");
    private final Box reading = drawing.box(RegisterReadingSheet.part(), 138, 20, "Reading");

    private RegistersSheet() {
    }

    static DefinitionBundle bundle() {
        return Sheet.REGISTERS.define(body());
    }

    static CircuitBuilder body() {
        RegistersSheet sheet = new RegistersSheet();
        sheet.draw();
        return sheet.drawing.finish();
    }

    private void draw() {
        drawing.explain(0, -16, "«Targets» says which registers store, «Bank» keeps them and «Reading» picks "
                + "what leaves. When CLK rises they store the ALU's result (RES) or a 16-bit pair.");
        pairBytes();
        bank();
        orders();
        outputs();
    }

    /** The two bytes a pair takes: the halves of the sum, or the result and Z. */
    private void pairBytes() {
        Component halves = drawing.splitter(16, "8-15|0-7", 20, 2, "SUM");
        End sum = drawing.input(Net.SUM, 0, 2);
        drawing.wire(sum, bus(halves));
        End store = drawing.input(Net.STORE, 0, 32);
        drawing.wire(store, bus(stored));
        End compute = drawing.input(Net.COMPUTE, 0, 42);
        drawing.wire(compute, bus(computed));
        drawing.wire(group(stored, 0), select(high), select(low));
        drawing.wire(group(halves, 0), drawing.data(high, PairSource.SUM));
        drawing.wire(group(halves, 1), drawing.data(low, PairSource.SUM));
        End resultByte = drawing.input(Net.RESULT, 0, -6);
        drawing.wire(resultByte, drawing.data(high, PairSource.RESULT_AND_LATCH), bank.pin("RES"));
        End latch = drawing.input(Net.LATCH, 0, 23);
        drawing.wire(latch, drawing.data(low, PairSource.RESULT_AND_LATCH), bank.pin("Z"));
    }

    /** Which registers store, and what they keep. */
    private void bank() {
        for (String name : NAMES) {
            drawing.wire(targets.pin("RES_" + name), bank.pin("RES_" + name));
        }
        for (String pair : PAIRS) {
            drawing.wire(targets.pin("PAIR_" + pair), bank.pin("PAIR_" + pair));
        }
        for (String name : NAMES) {
            drawing.wire(bank.pin(name), reading.pin(name));
        }
        drawing.wire(bank.pin("F"), reading.pin("F"));
    }

    /** What each box needs besides. */
    private void orders() {
        drawing.wire(group(stored, 1), targets.pin("PAIR"));
        drawing.wire(group(computed, 0), targets.pin("BYTE"));
        drawing.wire(group(computed, 1), targets.pin("WHICH"), reading.pin("WHICH"));
        End opcode = drawing.input(Net.OPCODE, 0, 52);
        drawing.wire(opcode, targets.pin("IR"), reading.pin("IR"));
        drawing.wire(result(high), bank.pin("HIGH"));
        drawing.wire(result(low), bank.pin("LOW"));
        End newFlags = drawing.input(Net.NEW_FLAGS, 0, 70);
        drawing.wire(newFlags, bank.pin("FLAGS"));
        End clear = drawing.input(Net.CLEAR, 0, 76);
        drawing.wire(clear, bank.pin("CLR"));
        End clock = drawing.input(Net.CLK, 0, 82);
        drawing.wire(clock, bank.pin("CLK"));
        End stackPointer = drawing.input(Net.STACK_POINTER, 0, 94);
        drawing.wire(stackPointer, reading.pin("SP"));
    }

    /** What leaves the sheet. */
    private void outputs() {
        drawing.wire(reading.pin("R"), drawing.output(Net.REGISTER_LOW, 180, 31));
        drawing.wire(reading.pin("R2"), drawing.output(Net.REGISTER_MIDDLE, 180, 38));
        drawing.wire(reading.pin("PAIR"), drawing.output(Net.PAIR, 180, 45));
        drawing.wire(reading.pin("HL"), drawing.output(Net.PAIR_HL, 180, 52));
        drawing.wire(bank.pin("F"), drawing.output(Net.FLAGS, 180, 64));
        drawing.wire(bank.pin("A"), drawing.output(Net.ACCUMULATOR, 180, 72));
        drawing.wire(bank.pin("C"), drawing.output(Net.REGISTER_C, 180, 80));
    }
}
