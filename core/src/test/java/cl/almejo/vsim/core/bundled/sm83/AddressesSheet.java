package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.data;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.result;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.select;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.ADDER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.BUFFER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.DECODER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.NEGATE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.bundled.sm83.MicroSignals.Address;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.Base;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.LatchStore;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairSelect;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairSource;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairStore;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.ProgramCounter;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.StackPointer;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.Step;
import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Box;
import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Part;
import cl.almejo.vsim.core.bundled.sm83.SheetBody.Pin;
import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * «Addresses»: PC, SP, the latches Z and W, the 16-bit adder and the address of the cycle. The adder, the stack
 * pointer and the program counter have sheets of their own.
 */
final class AddressesSheet {

    private static final int DECODER_OUTPUTS = 2;
    private static final int ADDER_SUM = 3;
    private static final int RESTART_MASK = 0x38;
    private static final int WORD_MASK = 0xFFFF;
    private static final int HIGH_PAGE_BYTE = 0xFF;

    private AddressesSheet() {
    }

    static DefinitionBundle bundle() {
        return Sheet.ADDRESSES.define(body());
    }

    static CircuitBuilder body() {
        RoutedDrawing drawing = new RoutedDrawing(Sheet.ADDRESSES.title());
        drawing.explain(0, -26, "PC, SP and WZ keep addresses; the adder takes one of them and adds 0, +1, −1 or Z. "
                + "At the right leaves the address of this cycle; SUM goes back to PC and SP.");
        End compute = drawing.input(Net.COMPUTE, 0, -12);
        End hold = drawing.input(Net.HOLD, 0, -7);
        End fetching = drawing.input(Net.FETCHING, 0, 0);
        End pairHl = drawing.input(Net.PAIR_HL, 0, 15);
        End vector = drawing.input(Net.VECTOR, 0, 21);
        End opcode = drawing.input(Net.OPCODE, 0, 27);
        End store = drawing.input(Net.STORE, 0, 59);
        End resultByte = drawing.input(Net.RESULT, 0, 98);
        End carry = drawing.input(Net.CARRY, 0, 126);
        End pair = drawing.input(Net.PAIR, 0, 138);
        End registerC = drawing.input(Net.REGISTER_C, 0, 144);
        End clock = drawing.input(Net.CLK, 0, 152);
        End clear = drawing.input(Net.CLEAR, 0, 158);

        Box counter = drawing.box(counter(), 56, 6, "Counter PC");
        Box stack = drawing.box(stack(), 56, 50, "Pointer SP");
        Component low = drawing.register(8, 60, 96, "Z");
        Component high = drawing.register(8, 60, 110, "W");
        Component kept = drawing.register(1, 60, 124, "KEPT");
        Component latches = drawing.joiner(16, "8-15|0-7", 84, 104, "WZ");
        Box adder = drawing.box(adder(), 112, 30, "Adder");
        Component chosen = drawing.mux(4, 16, 150, 32, "Address");
        Component address = drawing.mux(2, 16, 170, 30, "FETCH");
        Component last = drawing.register(16, 158, 56, "Last");

        Component stored = drawing.fields(20, 59, "STORE", MicroField.PROGRAM_COUNTER, MicroField.PAIR_STORE,
                MicroField.PAIR_SOURCE, MicroField.STACK_POINTER, MicroField.LATCH_STORE);
        drawing.wire(store, new End(stored, 0));
        drawing.wire(new End(stored, 1), counter.pin("LOAD"));
        drawing.wire(new End(stored, 2), stack.pin("PAIR"));
        drawing.wire(new End(stored, 3), stack.pin("SOURCE"));
        drawing.wire(new End(stored, 4), stack.pin("SP_SUM"));
        Component latchKind = drawing.place(DECODER, 34, 104, Map.of("inputBits", MicroField.LATCH_STORE.width()),
                "Latch");
        drawing.wire(new End(stored, 5), new End(latchKind, 0));
        drawing.wire(new End(latchKind, DECODER_OUTPUTS + LatchStore.LOW.ordinal()), new End(low, 1),
                new End(kept, 1));
        drawing.wire(new End(latchKind, DECODER_OUTPUTS + LatchStore.HIGH.ordinal()), new End(high, 1));
        drawing.wire(resultByte, new End(low, 0), new End(high, 0), stack.pin("RES"));
        drawing.wire(carry, new End(kept, 0));
        drawing.wire(new End(high, 4), new End(latches, 1));
        drawing.wire(new End(low, 4), new End(latches, 2), stack.pin("Z"), adder.pin("Z"));

        Component computed = drawing.fields(94, -12, "COMPUTE", MicroField.ADDRESS, MicroField.BASE, MicroField.STEP);
        Component which = drawing.fields(20, 48, "COMPUTE", MicroField.PAIR_SELECT);
        drawing.wire(compute, new End(computed, 0), new End(which, 0));
        drawing.wire(new End(which, 1), stack.pin("WHICH"));
        drawing.wire(new End(computed, 1), select(chosen));
        drawing.wire(new End(computed, 2), adder.pin("BASE"));
        drawing.wire(new End(computed, 3), adder.pin("STEP"));
        drawing.wire(fetching, counter.pin("FETCH"), adder.pin("FETCH"), select(address));
        drawing.wire(hold, adder.pin("HOLD"));
        drawing.wire(pairHl, counter.pin("HL"));
        drawing.wire(vector, counter.pin("VECTOR"));
        drawing.wire(opcode, counter.pin("IR"), stack.pin("IR"));

        drawing.wire(counter.pin("PC"), adder.pin("PC"), data(address, 1));
        drawing.wire(stack.pin("SP"), adder.pin("SP"));
        drawing.wire(new End(latches, 0), adder.pin("WZ"), counter.pin("WZ"));
        drawing.wire(pair, adder.pin("PAIR"));
        drawing.wire(registerC, adder.pin("C"));

        drawing.wire(adder.pin("BASE_OUT"), data(chosen, Address.BASE.ordinal()), data(chosen, 3));
        drawing.wire(adder.pin("SUM"), data(chosen, Address.SUM.ordinal()), counter.pin("SUM"), stack.pin("SUM"));
        drawing.wire(new End(last, 4), data(chosen, Address.LAST.ordinal()));
        drawing.wire(result(chosen), data(address, 0));
        drawing.wire(result(address), new End(last, 0));

        drawing.wire(clock, new End(low, 3), new End(high, 3), new End(kept, 3), counter.pin("CLK"),
                stack.pin("CLK"), new End(last, 3));
        drawing.wire(clear, new End(low, 2), new End(high, 2), new End(kept, 2), counter.pin("CLR"),
                stack.pin("CLR"), new End(last, 2));

        drawing.wire(result(address), drawing.output(Net.ADDRESS, 194, 34));
        drawing.wire(counter.pin("PC"), drawing.output(Net.PROGRAM_COUNTER, 194, 9));
        drawing.wire(adder.pin("SUM"), drawing.output(Net.SUM, 194, 70));
        drawing.wire(stack.pin("SP"), drawing.output(Net.STACK_POINTER, 194, 80));
        drawing.wire(new End(low, 4), drawing.output(Net.LATCH, 194, 98));
        drawing.wire(new End(kept, 4), drawing.output(Net.KEPT_CARRY, 194, 126));
        return drawing.finish();
    }

    /** The base of the address and what is added to it. */
    private static Part adder() {
        RoutedDrawing drawing = new RoutedDrawing("Address adder");
        drawing.explain(0, -8, "A single adder: a base plus 0, +1, −1 or the signed byte Z. In a fetch: PC plus 1.");
        End programCounter = drawing.input("PC", 16, 0, 2);
        End stackPointer = drawing.input("SP", 16, 0, 8);
        End latches = drawing.input("WZ", 16, 0, 14);
        End pair = drawing.input("PAIR", 16, 0, 20);
        End low = drawing.input("Z", 8, 0, 28);
        End registerC = drawing.input("C", 8, 0, 38);
        End base = drawing.input("BASE", MicroField.BASE.width(), 0, 48);
        End step = drawing.input("STEP", MicroField.STEP.width(), 0, 58);
        End fetching = drawing.input("FETCH", 1, 0, 68);
        End hold = drawing.input("HOLD", 1, 0, 78);

        End page = drawing.constant(8, HIGH_PAGE_BYTE, 14, 46);
        Component pageLatch = drawing.joiner(16, "8-15|0-7", 30, 28, "FF00+Z");
        Component pageC = drawing.joiner(16, "8-15|0-7", 30, 38, "FF00+C");
        drawing.wire(page, new End(pageLatch, 1), new End(pageC, 1));
        drawing.wire(low, new End(pageLatch, 2));
        drawing.wire(registerC, new End(pageC, 2));
        End noBase = drawing.constant(16, 0, 30, 52);
        Component bases = drawing.mux(8, 16, 50, 4, "Base");
        drawing.wire(programCounter, data(bases, Base.PROGRAM_COUNTER.ordinal()));
        drawing.wire(stackPointer, data(bases, Base.STACK_POINTER.ordinal()));
        drawing.wire(latches, data(bases, Base.LATCHES.ordinal()));
        drawing.wire(pair, data(bases, Base.PAIR.ordinal()));
        drawing.wire(new End(pageLatch, 0), data(bases, Base.HIGH_PAGE_LATCH.ordinal()));
        drawing.wire(new End(pageC, 0), data(bases, Base.HIGH_PAGE_C.ordinal()));
        drawing.wire(noBase, data(bases, 6), data(bases, 7));
        drawing.wire(base, select(bases));
        Component fetchBase = drawing.mux(2, 16, 66, 8, "Fetch: PC");
        drawing.wire(result(bases), data(fetchBase, 0));
        drawing.wire(programCounter, data(fetchBase, 1));

        End zero = drawing.constant(16, 0, 18, 58);
        End one = drawing.constant(16, 1, 18, 62);
        End minusOne = drawing.constant(16, WORD_MASK, 18, 66);
        Component signed = drawing.extender(8, 16, true, 26, 72, "Signed Z");
        drawing.wire(low, new End(signed, 0));
        Component steps = drawing.mux(4, 16, 44, 58, "Step");
        drawing.wire(zero, data(steps, Step.ZERO.ordinal()));
        drawing.wire(one, data(steps, Step.PLUS_ONE.ordinal()));
        drawing.wire(minusOne, data(steps, Step.MINUS_ONE.ordinal()));
        drawing.wire(new End(signed, 1), data(steps, Step.OFFSET.ordinal()));
        drawing.wire(step, select(steps));
        Component keep = drawing.place(BUFFER, 14, 80, Map.of(NEGATE, true), "Not held");
        drawing.wire(hold, new End(keep, 0));
        Component advance = drawing.extender(1, 16, false, 30, 84, "0 or 1");
        drawing.wire(new End(keep, 1), new End(advance, 0));
        Component fetchStep = drawing.mux(2, 16, 66, 60, "Fetch: +1");
        drawing.wire(result(steps), data(fetchStep, 0));
        drawing.wire(new End(advance, 1), data(fetchStep, 1));
        drawing.wire(fetching, select(fetchBase), select(fetchStep));

        Component sum = drawing.place(ADDER, 86, 30, Map.of(WIDTH, 16), "Sum");
        drawing.wire(result(fetchBase), new End(sum, 0));
        drawing.wire(result(fetchStep), new End(sum, 1));
        drawing.wire(result(fetchBase), drawing.output("BASE_OUT", 16, 102, 14));
        drawing.wire(new End(sum, ADDER_SUM), drawing.output("SUM", 16, 102, 36));
        return RoutedDrawing.define("sm83-adder", "Address adder",
                List.of(new Pin("BASE", MicroField.BASE.width()), new Pin("STEP", MicroField.STEP.width()),
                        new Pin("FETCH", 1), new Pin("HOLD", 1), new Pin("PC", 16), new Pin("SP", 16),
                        new Pin("WZ", 16), new Pin("Z", 8), new Pin("PAIR", 16), new Pin("C", 8)),
                List.of(new Pin("BASE_OUT", 16), new Pin("SUM", 16)), drawing.finish(), 0,
                size -> Optional.of(Shapes.adder(size)));
    }

    /** PC and everything it can take. */
    private static Part counter() {
        RoutedDrawing drawing = new RoutedDrawing("Program counter");
        drawing.explain(0, -8, "PC takes the sum (in a fetch), WZ, HL, the vector of an RST or that of an interrupt.");
        End clock = drawing.input("CLK", 1, 0, 68);
        End clear = drawing.input("CLR", 1, 0, 74);
        End load = drawing.input("LOAD", MicroField.PROGRAM_COUNTER.width(), 0, 50);
        End fetching = drawing.input("FETCH", 1, 0, 60);
        End sum = drawing.input("SUM", 16, 0, 2);
        End latches = drawing.input("WZ", 16, 0, 8);
        End pairHl = drawing.input("HL", 16, 0, 14);
        End opcode = drawing.input("IR", 8, 0, 24);
        End vector = drawing.input("VECTOR", 8, 0, 36);

        End mask = drawing.constant(8, RESTART_MASK, 14, 30);
        Component restart = drawing.place(AND, 28, 24, Map.of(WIDTH, 8), "IR and 38h");
        drawing.wire(opcode, new End(restart, 0));
        drawing.wire(mask, new End(restart, 1));
        Component wideRestart = drawing.extender(8, 16, false, 40, 24, "RST");
        drawing.wire(new End(restart, 2), new End(wideRestart, 0));
        Component wideVector = drawing.extender(8, 16, false, 40, 36, "Vector");
        drawing.wire(vector, new End(wideVector, 0));
        End nothing = drawing.constant(16, 0, 40, 46);

        Component source = drawing.mux(8, 16, 58, 4, "What loads");
        drawing.wire(sum, data(source, ProgramCounter.KEEP.ordinal()), data(source, ProgramCounter.SUM.ordinal()));
        drawing.wire(latches, data(source, ProgramCounter.LATCHES.ordinal()));
        drawing.wire(pairHl, data(source, ProgramCounter.HL.ordinal()));
        drawing.wire(new End(wideRestart, 1), data(source, ProgramCounter.RESTART.ordinal()));
        drawing.wire(new End(wideVector, 1), data(source, ProgramCounter.INTERRUPT.ordinal()));
        drawing.wire(nothing, data(source, 6), data(source, 7));
        drawing.wire(load, select(source));

        Component bits = drawing.splitter(MicroField.PROGRAM_COUNTER.width(), "", 20, 52, "Load");
        drawing.wire(load, new End(bits, 0));
        Component either = drawing.gate(OR, 4, 36, 54, "Loads?");
        drawing.wire(fetching, new End(either, 0));
        for (int bit = 0; bit < MicroField.PROGRAM_COUNTER.width(); bit++) {
            drawing.wire(new End(bits, 1 + bit), new End(either, 1 + bit));
        }
        Component programCounter = drawing.register(16, 72, 32, "PC");
        drawing.wire(result(source), new End(programCounter, 0));
        drawing.wire(new End(either, 4), new End(programCounter, 1));
        drawing.wire(clear, new End(programCounter, 2));
        drawing.wire(clock, new End(programCounter, 3));
        drawing.wire(new End(programCounter, 4), drawing.output("PC", 16, 96, 34));
        return RoutedDrawing.define("sm83-counter", "Program counter",
                List.of(new Pin("FETCH", 1), new Pin("SUM", 16), new Pin("HL", 16), new Pin("VECTOR", 8),
                        new Pin("IR", 8), new Pin("LOAD", MicroField.PROGRAM_COUNTER.width()), new Pin("WZ", 16),
                        new Pin("CLR", 1), new Pin("CLK", 1)),
                List.of(new Pin("PC", 16)), drawing.finish(), 0,
                size -> Optional.of(Shapes.register(size, "PC")));
    }

    /** SP, which also is the fourth pair of the opcodes. */
    private static Part stack() {
        RoutedDrawing drawing = new RoutedDrawing("Stack pointer");
        drawing.explain(0, -8, "SP takes the sum (PUSH, POP) or the value of a pair when the digits in IR say SP.");
        End clock = drawing.input("CLK", 1, 0, 62);
        End clear = drawing.input("CLR", 1, 0, 68);
        End fromSum = drawing.input("SP_SUM", 1, 0, 54);
        End pairStore = drawing.input("PAIR", MicroField.PAIR_STORE.width(), 0, 4);
        End pairSelect = drawing.input("WHICH", MicroField.PAIR_SELECT.width(), 0, 14);
        End origin = drawing.input("SOURCE", 1, 0, 46);
        End opcode = drawing.input("IR", 8, 0, 24);
        End sum = drawing.input("SUM", 16, 0, 30);
        End resultByte = drawing.input("RES", 8, 0, 36);
        End low = drawing.input("Z", 8, 0, 40);

        Component kind = drawing.place(DECODER, 16, 2, Map.of("inputBits", MicroField.PAIR_STORE.width()), "Pair");
        drawing.wire(pairStore, new End(kind, 0));
        Component selection = drawing.place(DECODER, 16, 16, Map.of("inputBits", MicroField.PAIR_SELECT.width()),
                "Which pair");
        drawing.wire(pairSelect, new End(selection, 0));
        Component notStack = drawing.place(BUFFER, 30, 20, Map.of(NEGATE, true), "Not AF");
        drawing.wire(new End(selection, DECODER_OUTPUTS + PairSelect.STACK.ordinal()), new End(notStack, 0));
        Component digits = drawing.splitter(8, "4|5", 20, 40, "IR 5-4");
        drawing.wire(opcode, new End(digits, 0));
        Component pair = drawing.gate(AND, 4, 44, 20, "Is SP");
        drawing.wire(new End(kind, DECODER_OUTPUTS + PairStore.SELECTED.ordinal()), new End(pair, 0));
        drawing.wire(new End(notStack, 1), new End(pair, 1));
        drawing.wire(new End(digits, 1), new End(pair, 2));
        drawing.wire(new End(digits, 2), new End(pair, 3));

        Component joined = drawing.joiner(16, "8-15|0-7", 30, 36, "RES:Z");
        drawing.wire(resultByte, new End(joined, 1));
        drawing.wire(low, new End(joined, 2));
        Component value = drawing.mux(2, 16, 46, 34, "Value");
        drawing.wire(sum, data(value, PairSource.SUM.ordinal()));
        drawing.wire(new End(joined, 0), data(value, PairSource.RESULT_AND_LATCH.ordinal()));
        drawing.wire(origin, select(value));
        Component chosen = drawing.mux(2, 16, 62, 34, "Sum or pair");
        drawing.wire(result(value), data(chosen, StackPointer.KEEP.ordinal()));
        drawing.wire(sum, data(chosen, StackPointer.SUM.ordinal()));
        drawing.wire(fromSum, select(chosen));
        Component either = drawing.gate(OR, 2, 62, 54, "Loads?");
        drawing.wire(new End(pair, 4), new End(either, 0));
        drawing.wire(fromSum, new End(either, 1));
        Component stackPointer = drawing.register(16, 78, 40, "SP");
        drawing.wire(result(chosen), new End(stackPointer, 0));
        drawing.wire(new End(either, 2), new End(stackPointer, 1));
        drawing.wire(clear, new End(stackPointer, 2));
        drawing.wire(clock, new End(stackPointer, 3));
        drawing.wire(new End(stackPointer, 4), drawing.output("SP", 16, 100, 42));
        return RoutedDrawing.define("sm83-stack", "Stack pointer",
                List.of(new Pin("IR", 8), new Pin("SUM", 16), new Pin("WHICH", MicroField.PAIR_SELECT.width()),
                        new Pin("PAIR", MicroField.PAIR_STORE.width()), new Pin("SOURCE", 1), new Pin("SP_SUM", 1),
                        new Pin("RES", 8), new Pin("Z", 8), new Pin("CLR", 1), new Pin("CLK", 1)),
                List.of(new Pin("SP", 16)), drawing.finish(), 0,
                size -> Optional.of(Shapes.register(size, "SP")));
    }
}
