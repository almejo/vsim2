package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.data;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.result;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.select;
import static cl.almejo.vsim.core.bundled.sm83.SheetParts.bus;
import static cl.almejo.vsim.core.bundled.sm83.SheetParts.group;

import cl.almejo.vsim.core.bundled.sm83.MicroSignals.Address;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.LatchStore;
import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Box;
import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;

/**
 * «Addresses»: PC, SP, the latches Z and W, the 16-bit adder and the address of the cycle. The adder, the stack
 * pointer and the program counter have sheets of their own.
 */
final class AddressesSheet {

    private final RoutedDrawing drawing = new RoutedDrawing(Sheet.ADDRESSES.title());
    private final Box counter = drawing.box(ProgramCounterSheet.part(), 56, 6, "Counter PC");
    private final Box stack = drawing.box(StackPointerSheet.part(), 56, 50, "Pointer SP");
    private final Component low = drawing.register(8, 60, 96, "Z");
    private final Component high = drawing.register(8, 60, 110, "W");
    private final Component kept = drawing.register(1, 60, 124, "KEPT");
    private final Component latches = drawing.joiner(16, "8-15|0-7", 84, 104, "WZ");
    private final Box adder = drawing.box(AddressAdderSheet.part(), 112, 30, "Adder");
    private final Component chosen = drawing.mux(4, 16, 150, 32, "Address");
    private final Component address = drawing.mux(2, 16, 170, 30, "FETCH");
    private final Component last = drawing.register(16, 158, 56, "Last");
    private final Component stored = drawing.fields(20, 59, "STORE", MicroField.PROGRAM_COUNTER, MicroField.PAIR_STORE,
        MicroField.PAIR_SOURCE, MicroField.STACK_POINTER, MicroField.LATCH_STORE);

    private AddressesSheet() {
    }

    static DefinitionBundle bundle() {
        return Sheet.ADDRESSES.define(body());
    }

    static CircuitBuilder body() {
        AddressesSheet sheet = new AddressesSheet();
        sheet.draw();
        return sheet.drawing.finish();
    }

    private void draw() {
        drawing.explain(0, -26, "PC, SP and WZ keep addresses; the adder takes one of them and adds 0, +1, −1 or Z. "
                + "At the right leaves the address of this cycle; SUM goes back to PC and SP.");
        stores();
        latches();
        orders();
        bases();
        address();
        clocks();
        outputs();
    }

    /** What the edge stores: PC and SP, as STORE says. */
    private void stores() {
        End store = drawing.input(Net.STORE, 0, 59);
        drawing.wire(store, bus(stored));
        drawing.wire(group(stored, 0), counter.pin("LOAD"));
        drawing.wire(group(stored, 1), stack.pin("PAIR"));
        drawing.wire(group(stored, 2), stack.pin("SOURCE"));
        drawing.wire(group(stored, 3), stack.pin("SP_SUM"));
    }

    /** Z and W keep a byte each and KEPT the carry of the last sum. */
    private void latches() {
        Component latchKind = drawing.decoder(MicroField.LATCH_STORE.width(), 34, 104, "Latch");
        drawing.wire(group(stored, 4), drawing.end(latchKind, "A"));
        drawing.wire(drawing.line(latchKind, LatchStore.LOW), drawing.end(low, "EN"),
                drawing.end(kept, "EN"));
        drawing.wire(drawing.line(latchKind, LatchStore.HIGH), drawing.end(high, "EN"));
        End resultByte = drawing.input(Net.RESULT, 0, 98);
        drawing.wire(resultByte, drawing.end(low, "D"), drawing.end(high, "D"), stack.pin("RES"));
        End carry = drawing.input(Net.CARRY, 0, 126);
        drawing.wire(carry, drawing.end(kept, "D"));
        drawing.wire(drawing.end(high, "Q"), group(latches, 0));
        drawing.wire(drawing.end(low, "Q"), group(latches, 1), stack.pin("Z"), adder.pin("Z"));
    }

    /** What the row asks for in this cycle, and what a fetch changes. */
    private void orders() {
        Component computed = drawing.fields(94, -12, "COMPUTE", MicroField.ADDRESS, MicroField.BASE, MicroField.STEP);
        Component which = drawing.fields(20, 48, "COMPUTE", MicroField.PAIR_SELECT);
        End compute = drawing.input(Net.COMPUTE, 0, -12);
        drawing.wire(compute, bus(computed), bus(which));
        drawing.wire(group(which, 0), stack.pin("WHICH"));
        drawing.wire(group(computed, 0), select(chosen));
        drawing.wire(group(computed, 1), adder.pin("BASE"));
        drawing.wire(group(computed, 2), adder.pin("STEP"));
        End fetching = drawing.input(Net.FETCHING, 0, 0);
        drawing.wire(fetching, counter.pin("FETCH"), adder.pin("FETCH"), select(address));
        End hold = drawing.input(Net.HOLD, 0, -7);
        drawing.wire(hold, adder.pin("HOLD"));
        End pairHl = drawing.input(Net.PAIR_HL, 0, 15);
        drawing.wire(pairHl, counter.pin("HL"));
        End vector = drawing.input(Net.VECTOR, 0, 21);
        drawing.wire(vector, counter.pin("VECTOR"));
        End opcode = drawing.input(Net.OPCODE, 0, 27);
        drawing.wire(opcode, counter.pin("IR"), stack.pin("IR"));
    }

    /** The values the adder can take. */
    private void bases() {
        drawing.wire(counter.pin("PC"), adder.pin("PC"), data(address, 1));
        drawing.wire(stack.pin("SP"), adder.pin("SP"));
        drawing.wire(bus(latches), adder.pin("WZ"), counter.pin("WZ"));
        End pair = drawing.input(Net.PAIR, 0, 138);
        drawing.wire(pair, adder.pin("PAIR"));
        End registerC = drawing.input(Net.REGISTER_C, 0, 144);
        drawing.wire(registerC, adder.pin("C"));
    }

    /** The address: a base, a sum, the one of the last cycle or, in a fetch, PC. */
    private void address() {
        drawing.wire(adder.pin("BASE_OUT"), drawing.data(chosen, Address.BASE), data(chosen, 3));
        drawing.wire(adder.pin("SUM"), drawing.data(chosen, Address.SUM), counter.pin("SUM"), stack.pin("SUM"));
        drawing.wire(drawing.end(last, "Q"), drawing.data(chosen, Address.LAST));
        drawing.wire(result(chosen), data(address, 0));
        drawing.wire(result(address), drawing.end(last, "D"));
    }

    /** The clock and the clear of everything that stores. */
    private void clocks() {
        End clock = drawing.input(Net.CLK, 0, 152);
        drawing.wire(clock, drawing.end(low, "CLK"), drawing.end(high, "CLK"), drawing.end(kept, "CLK"),
                counter.pin("CLK"), stack.pin("CLK"), drawing.end(last, "CLK"));
        End clear = drawing.input(Net.CLEAR, 0, 158);
        drawing.wire(clear, drawing.end(low, "CLR"), drawing.end(high, "CLR"), drawing.end(kept, "CLR"),
                counter.pin("CLR"), stack.pin("CLR"), drawing.end(last, "CLR"));
    }

    /** What leaves the sheet. */
    private void outputs() {
        drawing.wire(result(address), drawing.output(Net.ADDRESS, 194, 34));
        drawing.wire(counter.pin("PC"), drawing.output(Net.PROGRAM_COUNTER, 194, 9));
        drawing.wire(adder.pin("SUM"), drawing.output(Net.SUM, 194, 70));
        drawing.wire(stack.pin("SP"), drawing.output(Net.STACK_POINTER, 194, 80));
        drawing.wire(drawing.end(low, "Q"), drawing.output(Net.LATCH, 194, 98));
        drawing.wire(drawing.end(kept, "Q"), drawing.output(Net.KEPT_CARRY, 194, 126));
    }
}
