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
import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Pin;
import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Port;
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
        drawing.note(0, -6, "Which address leaves and what PC, SP and the intermediate registers Z and W store.");
        Port clock = drawing.input(Net.CLK, 0, 0);
        Port clear = drawing.input(Net.CLEAR, 0, 6);
        Port compute = drawing.input(Net.COMPUTE, 0, 16);
        Port store = drawing.input(Net.STORE, 0, 30);
        Port opcode = drawing.input(Net.OPCODE, 0, 46);
        Port fetching = drawing.input(Net.FETCHING, 0, 54);
        Port hold = drawing.input(Net.HOLD, 0, 60);
        Port resultByte = drawing.input(Net.RESULT, 0, 68);
        Port carry = drawing.input(Net.CARRY, 0, 76);
        Port pair = drawing.input(Net.PAIR, 0, 84);
        Port pairHl = drawing.input(Net.PAIR_HL, 0, 92);
        Port registerC = drawing.input(Net.REGISTER_C, 0, 100);
        Port vector = drawing.input(Net.VECTOR, 0, 108);

        Component computed = drawing.fields(10, 14, "COMPUTE", MicroField.BASE, MicroField.STEP,
                MicroField.ADDRESS, MicroField.PAIR_SELECT);
        Component stored = drawing.fields(10, 28, "STORE", MicroField.PAIR_STORE, MicroField.PAIR_SOURCE,
                MicroField.STACK_POINTER, MicroField.PROGRAM_COUNTER, MicroField.LATCH_STORE);
        drawing.wire(compute, new Port(computed, 0));
        drawing.wire(store, new Port(stored, 0));

        Component latchKind = drawing.place(DECODER, 24, 114, Map.of("inputBits", MicroField.LATCH_STORE.width()),
                "Latch");
        drawing.wire(new Port(stored, 5), new Port(latchKind, 0));
        Component low = drawing.register(8, 44, 112, "Z");
        Component high = drawing.register(8, 44, 128, "W");
        Component kept = drawing.register(1, 44, 144, "KEPT");
        drawing.wire(resultByte, new Port(low, 0), new Port(high, 0));
        drawing.wire(carry, new Port(kept, 0));
        drawing.wire(new Port(latchKind, DECODER_OUTPUTS + LatchStore.LOW.ordinal()), new Port(low, 1),
                new Port(kept, 1));
        drawing.wire(new Port(latchKind, DECODER_OUTPUTS + LatchStore.HIGH.ordinal()), new Port(high, 1));
        Component latches = drawing.joiner(16, "8-15|0-7", 66, 118, "WZ");
        drawing.wire(new Port(high, 4), new Port(latches, 1));
        drawing.wire(new Port(low, 4), new Port(latches, 2));

        Box adder = drawing.box(adder(), 74, 2, "Adder");
        drawing.wire(new Port(computed, 1), adder.pin("BASE"));
        drawing.wire(new Port(computed, 2), adder.pin("STEP"));
        drawing.wire(fetching, adder.pin("FETCH"));
        drawing.wire(hold, adder.pin("HOLD"));
        drawing.wire(new Port(latches, 0), adder.pin("WZ"));
        drawing.wire(pair, adder.pin("PAIR"));
        drawing.wire(new Port(low, 4), adder.pin("Z"));
        drawing.wire(registerC, adder.pin("C"));

        Box counter = drawing.box(counter(), 120, 56, "Counter PC");
        drawing.wire(new Port(stored, 4), counter.pin("LOAD"));
        drawing.wire(fetching, counter.pin("FETCH"));
        drawing.wire(adder.pin("SUM"), counter.pin("SUM"));
        drawing.wire(new Port(latches, 0), counter.pin("WZ"));
        drawing.wire(pairHl, counter.pin("HL"));
        drawing.wire(opcode, counter.pin("IR"));
        drawing.wire(vector, counter.pin("VECTOR"));
        drawing.wire(counter.pin("PC"), adder.pin("PC"));

        Box stack = drawing.box(stack(), 120, 100, "Pointer SP");
        drawing.wire(new Port(stored, 3), stack.pin("SP_SUM"));
        drawing.wire(new Port(stored, 1), stack.pin("PAIR"));
        drawing.wire(new Port(computed, 4), stack.pin("WHICH"));
        drawing.wire(new Port(stored, 2), stack.pin("SOURCE"));
        drawing.wire(opcode, stack.pin("IR"));
        drawing.wire(adder.pin("SUM"), stack.pin("SUM"));
        drawing.wire(resultByte, stack.pin("RES"));
        drawing.wire(new Port(low, 4), stack.pin("Z"));
        drawing.wire(stack.pin("SP"), adder.pin("SP"));
        Component chosen = drawing.mux(4, 16, 152, 14, "Address");
        Component address = drawing.mux(2, 16, 168, 14, "FETCH");
        Component last = drawing.register(16, 160, 34, "Last");
        drawing.wire(new Port(last, 4), data(chosen, Address.LAST.ordinal()));
        drawing.wire(adder.pin("BASE_OUT"), data(chosen, Address.BASE.ordinal()), data(chosen, 3));
        drawing.wire(adder.pin("SUM"), data(chosen, Address.SUM.ordinal()));
        drawing.wire(new Port(computed, 3), select(chosen));
        drawing.wire(result(chosen), data(address, 0));
        drawing.wire(counter.pin("PC"), data(address, 1));
        drawing.wire(fetching, select(address));
        drawing.wire(result(address), new Port(last, 0));
        drawing.tunnel("CLK", clock, new Port(low, 3), new Port(high, 3), new Port(kept, 3), counter.pin("CLK"),
                stack.pin("CLK"), new Port(last, 3));
        drawing.tunnel("CLR", clear, new Port(low, 2), new Port(high, 2), new Port(kept, 2), counter.pin("CLR"),
                stack.pin("CLR"), new Port(last, 2));

        drawing.wire(counter.pin("PC"), drawing.output(Net.PROGRAM_COUNTER, 194, 60));
        drawing.wire(stack.pin("SP"), drawing.output(Net.STACK_POINTER, 194, 104));
        drawing.wire(new Port(low, 4), drawing.output(Net.LATCH, 194, 118));
        drawing.wire(new Port(kept, 4), drawing.output(Net.KEPT_CARRY, 194, 138));
        drawing.wire(adder.pin("SUM"), drawing.output(Net.SUM, 194, 8));
        drawing.wire(result(address), drawing.output(Net.ADDRESS, 194, 24));
        return drawing.finish();
    }

    /** The base of the address and what is added to it. */
    private static Part adder() {
        RoutedDrawing drawing = new RoutedDrawing("Address adder");
        drawing.note(0, -8, "A single adder: a base plus 0, +1, −1 or the signed byte Z. In a fetch: PC plus 1.");
        Port programCounter = drawing.input("PC", 16, 0, 2);
        Port stackPointer = drawing.input("SP", 16, 0, 8);
        Port latches = drawing.input("WZ", 16, 0, 14);
        Port pair = drawing.input("PAIR", 16, 0, 20);
        Port low = drawing.input("Z", 8, 0, 28);
        Port registerC = drawing.input("C", 8, 0, 38);
        Port base = drawing.input("BASE", MicroField.BASE.width(), 0, 48);
        Port step = drawing.input("STEP", MicroField.STEP.width(), 0, 58);
        Port fetching = drawing.input("FETCH", 1, 0, 68);
        Port hold = drawing.input("HOLD", 1, 0, 78);

        Port page = drawing.constant(8, HIGH_PAGE_BYTE, 14, 46);
        Component pageLatch = drawing.joiner(16, "8-15|0-7", 30, 28, "FF00+Z");
        Component pageC = drawing.joiner(16, "8-15|0-7", 30, 38, "FF00+C");
        drawing.wire(page, new Port(pageLatch, 1), new Port(pageC, 1));
        drawing.wire(low, new Port(pageLatch, 2));
        drawing.wire(registerC, new Port(pageC, 2));
        Port noBase = drawing.constant(16, 0, 30, 52);
        Component bases = drawing.mux(8, 16, 50, 4, "Base");
        drawing.wire(programCounter, data(bases, Base.PROGRAM_COUNTER.ordinal()));
        drawing.wire(stackPointer, data(bases, Base.STACK_POINTER.ordinal()));
        drawing.wire(latches, data(bases, Base.LATCHES.ordinal()));
        drawing.wire(pair, data(bases, Base.PAIR.ordinal()));
        drawing.wire(new Port(pageLatch, 0), data(bases, Base.HIGH_PAGE_LATCH.ordinal()));
        drawing.wire(new Port(pageC, 0), data(bases, Base.HIGH_PAGE_C.ordinal()));
        drawing.wire(noBase, data(bases, 6), data(bases, 7));
        drawing.wire(base, select(bases));
        Component fetchBase = drawing.mux(2, 16, 66, 8, "Fetch: PC");
        drawing.wire(result(bases), data(fetchBase, 0));
        drawing.wire(programCounter, data(fetchBase, 1));

        Port zero = drawing.constant(16, 0, 18, 58);
        Port one = drawing.constant(16, 1, 18, 62);
        Port minusOne = drawing.constant(16, WORD_MASK, 18, 66);
        Component signed = drawing.extender(8, 16, true, 26, 72, "Signed Z");
        drawing.wire(low, new Port(signed, 0));
        Component steps = drawing.mux(4, 16, 44, 58, "Step");
        drawing.wire(zero, data(steps, Step.ZERO.ordinal()));
        drawing.wire(one, data(steps, Step.PLUS_ONE.ordinal()));
        drawing.wire(minusOne, data(steps, Step.MINUS_ONE.ordinal()));
        drawing.wire(new Port(signed, 1), data(steps, Step.OFFSET.ordinal()));
        drawing.wire(step, select(steps));
        Component keep = drawing.place(BUFFER, 14, 80, Map.of(NEGATE, true), "Not held");
        drawing.wire(hold, new Port(keep, 0));
        Component advance = drawing.extender(1, 16, false, 30, 84, "0 or 1");
        drawing.wire(new Port(keep, 1), new Port(advance, 0));
        Component fetchStep = drawing.mux(2, 16, 66, 60, "Fetch: +1");
        drawing.wire(result(steps), data(fetchStep, 0));
        drawing.wire(new Port(advance, 1), data(fetchStep, 1));
        drawing.wire(fetching, select(fetchBase), select(fetchStep));

        Component sum = drawing.place(ADDER, 86, 30, Map.of(WIDTH, 16), "Sum");
        drawing.wire(result(fetchBase), new Port(sum, 0));
        drawing.wire(result(fetchStep), new Port(sum, 1));
        drawing.wire(result(fetchBase), drawing.output("BASE_OUT", 16, 102, 14));
        drawing.wire(new Port(sum, ADDER_SUM), drawing.output("SUM", 16, 102, 36));
        return RoutedDrawing.define("sm83-adder", "Address adder",
                List.of(new Pin("PC", 16), new Pin("SP", 16), new Pin("WZ", 16), new Pin("PAIR", 16), new Pin("Z", 8),
                        new Pin("C", 8), new Pin("BASE", MicroField.BASE.width()),
                        new Pin("STEP", MicroField.STEP.width()), new Pin("FETCH", 1), new Pin("HOLD", 1)),
                List.of(new Pin("BASE_OUT", 16), new Pin("SUM", 16)), drawing.finish(), 0,
                size -> Optional.of(Shapes.adder(size)));
    }

    /** PC and everything it can take. */
    private static Part counter() {
        RoutedDrawing drawing = new RoutedDrawing("Program counter");
        drawing.note(0, -8, "PC takes the sum (in a fetch), WZ, HL, the vector of an RST or that of an interrupt.");
        Port clock = drawing.input("CLK", 1, 0, 68);
        Port clear = drawing.input("CLR", 1, 0, 74);
        Port load = drawing.input("LOAD", MicroField.PROGRAM_COUNTER.width(), 0, 50);
        Port fetching = drawing.input("FETCH", 1, 0, 60);
        Port sum = drawing.input("SUM", 16, 0, 2);
        Port latches = drawing.input("WZ", 16, 0, 8);
        Port pairHl = drawing.input("HL", 16, 0, 14);
        Port opcode = drawing.input("IR", 8, 0, 24);
        Port vector = drawing.input("VECTOR", 8, 0, 36);

        Port mask = drawing.constant(8, RESTART_MASK, 14, 30);
        Component restart = drawing.place(AND, 28, 24, Map.of(WIDTH, 8), "IR and 38h");
        drawing.wire(opcode, new Port(restart, 0));
        drawing.wire(mask, new Port(restart, 1));
        Component wideRestart = drawing.extender(8, 16, false, 40, 24, "RST");
        drawing.wire(new Port(restart, 2), new Port(wideRestart, 0));
        Component wideVector = drawing.extender(8, 16, false, 40, 36, "Vector");
        drawing.wire(vector, new Port(wideVector, 0));
        Port nothing = drawing.constant(16, 0, 40, 46);

        Component source = drawing.mux(8, 16, 58, 4, "What loads");
        drawing.wire(sum, data(source, ProgramCounter.KEEP.ordinal()), data(source, ProgramCounter.SUM.ordinal()));
        drawing.wire(latches, data(source, ProgramCounter.LATCHES.ordinal()));
        drawing.wire(pairHl, data(source, ProgramCounter.HL.ordinal()));
        drawing.wire(new Port(wideRestart, 1), data(source, ProgramCounter.RESTART.ordinal()));
        drawing.wire(new Port(wideVector, 1), data(source, ProgramCounter.INTERRUPT.ordinal()));
        drawing.wire(nothing, data(source, 6), data(source, 7));
        drawing.wire(load, select(source));

        Component bits = drawing.splitter(MicroField.PROGRAM_COUNTER.width(), "", 20, 52, "Load");
        drawing.wire(load, new Port(bits, 0));
        Component either = drawing.gate(OR, 4, 36, 54, "Loads?");
        drawing.wire(fetching, new Port(either, 0));
        for (int bit = 0; bit < MicroField.PROGRAM_COUNTER.width(); bit++) {
            drawing.wire(new Port(bits, 1 + bit), new Port(either, 1 + bit));
        }
        Component programCounter = drawing.register(16, 72, 32, "PC");
        drawing.wire(result(source), new Port(programCounter, 0));
        drawing.wire(new Port(either, 4), new Port(programCounter, 1));
        drawing.wire(clear, new Port(programCounter, 2));
        drawing.wire(clock, new Port(programCounter, 3));
        drawing.wire(new Port(programCounter, 4), drawing.output("PC", 16, 96, 34));
        return RoutedDrawing.define("sm83-counter", "Program counter",
                List.of(new Pin("CLK", 1), new Pin("CLR", 1), new Pin("LOAD", MicroField.PROGRAM_COUNTER.width()),
                        new Pin("FETCH", 1), new Pin("SUM", 16), new Pin("WZ", 16), new Pin("HL", 16),
                        new Pin("IR", 8), new Pin("VECTOR", 8)),
                List.of(new Pin("PC", 16)), drawing.finish(), 0,
                size -> Optional.of(Shapes.register(size, "PC")));
    }

    /** SP, which also is the fourth pair of the opcodes. */
    private static Part stack() {
        RoutedDrawing drawing = new RoutedDrawing("Stack pointer");
        drawing.note(0, -8, "SP takes the sum (PUSH, POP) or the value of a pair when the digits in IR say SP.");
        Port clock = drawing.input("CLK", 1, 0, 62);
        Port clear = drawing.input("CLR", 1, 0, 68);
        Port fromSum = drawing.input("SP_SUM", 1, 0, 54);
        Port pairStore = drawing.input("PAIR", MicroField.PAIR_STORE.width(), 0, 4);
        Port pairSelect = drawing.input("WHICH", MicroField.PAIR_SELECT.width(), 0, 14);
        Port origin = drawing.input("SOURCE", 1, 0, 46);
        Port opcode = drawing.input("IR", 8, 0, 24);
        Port sum = drawing.input("SUM", 16, 0, 30);
        Port resultByte = drawing.input("RES", 8, 0, 36);
        Port low = drawing.input("Z", 8, 0, 40);

        Component kind = drawing.place(DECODER, 16, 2, Map.of("inputBits", MicroField.PAIR_STORE.width()), "Pair");
        drawing.wire(pairStore, new Port(kind, 0));
        Component selection = drawing.place(DECODER, 16, 16, Map.of("inputBits", MicroField.PAIR_SELECT.width()),
                "Which pair");
        drawing.wire(pairSelect, new Port(selection, 0));
        Component notStack = drawing.place(BUFFER, 30, 20, Map.of(NEGATE, true), "Not AF");
        drawing.wire(new Port(selection, DECODER_OUTPUTS + PairSelect.STACK.ordinal()), new Port(notStack, 0));
        Component digits = drawing.splitter(8, "4|5", 20, 40, "IR 5-4");
        drawing.wire(opcode, new Port(digits, 0));
        Component pair = drawing.gate(AND, 4, 44, 20, "Is SP");
        drawing.wire(new Port(kind, DECODER_OUTPUTS + PairStore.SELECTED.ordinal()), new Port(pair, 0));
        drawing.wire(new Port(notStack, 1), new Port(pair, 1));
        drawing.wire(new Port(digits, 1), new Port(pair, 2));
        drawing.wire(new Port(digits, 2), new Port(pair, 3));

        Component joined = drawing.joiner(16, "8-15|0-7", 30, 36, "RES:Z");
        drawing.wire(resultByte, new Port(joined, 1));
        drawing.wire(low, new Port(joined, 2));
        Component value = drawing.mux(2, 16, 46, 34, "Value");
        drawing.wire(sum, data(value, PairSource.SUM.ordinal()));
        drawing.wire(new Port(joined, 0), data(value, PairSource.RESULT_AND_LATCH.ordinal()));
        drawing.wire(origin, select(value));
        Component chosen = drawing.mux(2, 16, 62, 34, "Sum or pair");
        drawing.wire(result(value), data(chosen, StackPointer.KEEP.ordinal()));
        drawing.wire(sum, data(chosen, StackPointer.SUM.ordinal()));
        drawing.wire(fromSum, select(chosen));
        Component either = drawing.gate(OR, 2, 62, 54, "Loads?");
        drawing.wire(new Port(pair, 4), new Port(either, 0));
        drawing.wire(fromSum, new Port(either, 1));
        Component stackPointer = drawing.register(16, 78, 40, "SP");
        drawing.wire(result(chosen), new Port(stackPointer, 0));
        drawing.wire(new Port(either, 2), new Port(stackPointer, 1));
        drawing.wire(clear, new Port(stackPointer, 2));
        drawing.wire(clock, new Port(stackPointer, 3));
        drawing.wire(new Port(stackPointer, 4), drawing.output("SP", 16, 100, 42));
        return RoutedDrawing.define("sm83-stack", "Stack pointer",
                List.of(new Pin("CLK", 1), new Pin("CLR", 1), new Pin("SP_SUM", 1),
                        new Pin("PAIR", MicroField.PAIR_STORE.width()), new Pin("WHICH",
                                MicroField.PAIR_SELECT.width()), new Pin("SOURCE", 1), new Pin("IR", 8),
                        new Pin("SUM", 16), new Pin("RES", 8), new Pin("Z", 8)),
                List.of(new Pin("SP", 16)), drawing.finish(), 0,
                size -> Optional.of(Shapes.register(size, "SP")));
    }
}
