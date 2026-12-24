package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.data;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.result;
import static cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.select;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.DECODER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.NEGATE;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;

import cl.almejo.vsim.core.bundled.sm83.MicroSignals.ByteStore;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairSelect;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairSource;
import cl.almejo.vsim.core.bundled.sm83.MicroSignals.PairStore;
import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Box;
import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Part;
import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Pin;
import cl.almejo.vsim.core.bundled.sm83.RoutedDrawing.Port;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * «Registers»: A, F, B, C, D, E, H and L. The sheet splits the fields of the word, «Targets» says which register is
 * written, «Bank» keeps them and «Reading» picks what leaves.
 */
final class RegistersSheet {

    private static final List<String> NAMES = List.of("B", "C", "D", "E", "H", "L", "A");
    /** The code of the opcodes of each name of {@link #NAMES}. */
    private static final int[] CODES = {0, 1, 2, 3, 4, 5, 7};
    /** The pair that writes each name of {@link #NAMES}, and whether it takes its high byte. */
    private static final List<String> PAIRS = List.of("BC", "BC", "DE", "DE", "HL", "HL", "AF");
    private static final boolean[] HIGH = {true, false, true, false, true, false, true};
    /** The first output of a decoder. */
    private static final int DECODER_OUTPUTS = 2;
    /** How many rows lower the outputs of «Reading» begin, to leave by the middle of its shape. */
    private static final int READING_ROWS = 4;

    private RegistersSheet() {
    }

    static DefinitionBundle bundle() {
        return Sheet.REGISTERS.define(body());
    }

    static CircuitBuilder body() {
        RoutedDrawing drawing = new RoutedDrawing(Sheet.REGISTERS.title());
        drawing.note(0, -6, "The registers: when CLK rises they store the ALU's result or a 16-bit pair.");
        Port clock = drawing.input(Net.CLK, 0, 0);
        Port clear = drawing.input(Net.CLEAR, 0, 6);
        Port compute = drawing.input(Net.COMPUTE, 0, 16);
        Port store = drawing.input(Net.STORE, 0, 28);
        Port opcode = drawing.input(Net.OPCODE, 0, 40);
        Port resultByte = drawing.input(Net.RESULT, 0, 50);
        Port newFlags = drawing.input(Net.NEW_FLAGS, 0, 56);
        Port sum = drawing.input(Net.SUM, 0, 66);
        Port latch = drawing.input(Net.LATCH, 0, 76);
        Port stackPointer = drawing.input(Net.STACK_POINTER, 0, 90);

        Component computed = drawing.fields(10, 14, "COMPUTE", MicroField.PAIR_SELECT, MicroField.BYTE_STORE);
        Component stored = drawing.fields(10, 26, "STORE", MicroField.PAIR_STORE, MicroField.PAIR_SOURCE);
        drawing.wire(compute, new Port(computed, 0));
        drawing.wire(store, new Port(stored, 0));
        Component halves = drawing.splitter(16, "8-15|0-7", 14, 64, "SUM");
        drawing.wire(sum, new Port(halves, 0));

        Component high = drawing.mux(2, 8, 30, 58, "High byte");
        Component low = drawing.mux(2, 8, 30, 74, "Low byte");
        drawing.wire(new Port(stored, 2), select(high), select(low));
        drawing.wire(new Port(halves, 1), data(high, PairSource.SUM.ordinal()));
        drawing.wire(new Port(halves, 2), data(low, PairSource.SUM.ordinal()));
        drawing.wire(resultByte, data(high, PairSource.RESULT_AND_LATCH.ordinal()));
        drawing.wire(latch, data(low, PairSource.RESULT_AND_LATCH.ordinal()));

        Box targets = drawing.box(targets(), 48, 0, "Targets");
        drawing.wire(new Port(computed, 2), targets.pin("BYTE"));
        drawing.wire(new Port(stored, 1), targets.pin("PAIR"));
        drawing.wire(new Port(computed, 1), targets.pin("WHICH"));
        drawing.wire(opcode, targets.pin("IR"));

        Box bank = drawing.box(bank(), 92, 6, "Bank");
        drawing.tunnel("CLK", clock, bank.pin("CLK"));
        drawing.tunnel("CLR", clear, bank.pin("CLR"));
        drawing.wire(resultByte, bank.pin("RES"));
        drawing.wire(result(high), bank.pin("HIGH"));
        drawing.wire(result(low), bank.pin("LOW"));
        for (String name : NAMES) {
            drawing.wire(targets.pin("RES_" + name), bank.pin("RES_" + name));
        }
        for (String pair : List.of("BC", "DE", "HL", "AF")) {
            drawing.wire(targets.pin("PAIR_" + pair), bank.pin("PAIR_" + pair));
        }
        drawing.wire(latch, bank.pin("Z"));
        drawing.wire(newFlags, bank.pin("FLAGS"));

        Box reading = drawing.box(reading(), 130, 8, "Reading");
        for (String name : NAMES) {
            drawing.wire(bank.pin(name), reading.pin(name));
        }
        drawing.wire(bank.pin("F"), reading.pin("F"));
        drawing.wire(stackPointer, reading.pin("SP"));
        drawing.wire(opcode, reading.pin("IR"));
        drawing.wire(new Port(computed, 1), reading.pin("WHICH"));

        Port accumulator = drawing.output(Net.ACCUMULATOR, 172, 54);
        Port flags = drawing.output(Net.FLAGS, 172, 62);
        Port registerC = drawing.output(Net.REGISTER_C, 172, 70);
        drawing.wire(bank.pin("A"), accumulator);
        drawing.wire(bank.pin("F"), flags);
        drawing.wire(bank.pin("C"), registerC);
        drawing.wire(reading.pin("R"), drawing.output(Net.REGISTER_LOW, 172, 10));
        drawing.wire(reading.pin("R2"), drawing.output(Net.REGISTER_MIDDLE, 172, 18));
        drawing.wire(reading.pin("PAIR"), drawing.output(Net.PAIR, 172, 26));
        drawing.wire(reading.pin("HL"), drawing.output(Net.PAIR_HL, 172, 34));
        return drawing.finish();
    }

    /** One 8-bit register with its two ways in: a half of a pair, or the ALU's result, which wins. */
    private static Part register() {
        RoutedDrawing drawing = new RoutedDrawing("Register with two inputs");
        drawing.note(0, -6, "Stores half of a pair or the ALU's result; if both come, the ALU wins.");
        Port clock = drawing.input("CLK", 1, 0, 34);
        Port clear = drawing.input("CLR", 1, 0, 28);
        Port pair = drawing.input("FROM_PAIR", 8, 0, 3);
        Port resultByte = drawing.input("RES", 8, 0, 9);
        Port fromPair = drawing.input("IF_PAIR", 1, 0, 16);
        Port fromResult = drawing.input("IF_RES", 1, 0, 22);
        Component choose = drawing.mux(2, 8, 18, 0, "Which");
        Component either = drawing.gate(OR, 2, 18, 16, "Store");
        Component kept = drawing.register(8, 34, 6, "Register");
        drawing.wire(pair, data(choose, 0));
        drawing.wire(resultByte, data(choose, 1));
        drawing.wire(fromResult, select(choose), new Port(either, 1));
        drawing.wire(fromPair, new Port(either, 0));
        drawing.wire(result(choose), new Port(kept, 0));
        drawing.wire(new Port(either, 2), new Port(kept, 1));
        drawing.wire(clear, new Port(kept, 2));
        drawing.wire(clock, new Port(kept, 3));
        drawing.wire(new Port(kept, 4), drawing.output("Q", 8, 58, 8));
        return RoutedDrawing.define("sm83-register", "Register with two inputs",
                List.of(new Pin("CLK", 1), new Pin("CLR", 1), new Pin("FROM_PAIR", 8), new Pin("RES", 8),
                        new Pin("IF_PAIR", 1), new Pin("IF_RES", 1)),
                List.of(new Pin("Q", 8)), drawing.finish());
    }

    /** Which registers the edge writes. */
    private static Part targets() {
        RoutedDrawing drawing = new RoutedDrawing("Targets");
        drawing.note(0, -8, "Which registers are written: by the field and by the digits of the opcode in IR.");
        Port byteStore = drawing.input("BYTE", MicroField.BYTE_STORE.width(), 0, 4);
        Port opcode = drawing.input("IR", 8, 0, 20);
        Port pairStore = drawing.input("PAIR", MicroField.PAIR_STORE.width(), 0, 66);
        Port pairSelect = drawing.input("WHICH", MicroField.PAIR_SELECT.width(), 0, 84);

        Component kind = drawing.place(DECODER, 14, 2, Map.of("inputBits", MicroField.BYTE_STORE.width()), "Byte");
        drawing.wire(byteStore, new Port(kind, 0));
        Component fields = drawing.splitter(8, "0-2|3-5", 12, 24, "Digits");
        drawing.wire(opcode, new Port(fields, 0));
        Component low = drawing.place(DECODER, 32, 14, Map.of("inputBits", 3), "IR 2-0");
        Component middle = drawing.place(DECODER, 32, 38, Map.of("inputBits", 3), "IR 5-3");
        drawing.wire(new Port(fields, 1), new Port(low, 0));
        drawing.wire(new Port(fields, 2), new Port(middle, 0));
        drawing.wire(outputOf(kind, ByteStore.REGISTER_LOW), new Port(low, 1));
        drawing.wire(outputOf(kind, ByteStore.REGISTER_MIDDLE), new Port(middle, 1));

        Component bits = drawing.splitter(8, "3|4|5", 12, 56, "IR 5-3");
        drawing.wire(opcode, new Port(bits, 0));
        Component notCompare = drawing.place(AND, 30, 62, Map.of("inputs", 3, NEGATE, true), "Not CP");
        for (int bit = 0; bit < 3; bit++) {
            drawing.wire(new Port(bits, 1 + bit), new Port(notCompare, bit));
        }
        Component unless = drawing.gate(AND, 2, 44, 60, "Except CP");
        drawing.wire(outputOf(kind, ByteStore.ACCUMULATOR_UNLESS_COMPARE), new Port(unless, 0));
        drawing.wire(new Port(notCompare, 3), new Port(unless, 1));

        List<Pin> outputs = new ArrayList<>();
        for (int index = 0; index < NAMES.size() - 1; index++) {
            Component either = drawing.gate(OR, 2, 60, 2 + 8 * index, "Write " + NAMES.get(index));
            drawing.wire(new Port(low, DECODER_OUTPUTS + CODES[index]), new Port(either, 0));
            drawing.wire(new Port(middle, DECODER_OUTPUTS + CODES[index]), new Port(either, 1));
            drawing.wire(new Port(either, 2), drawing.output("RES_" + NAMES.get(index), 1, 96, 4 + 8 * index));
        }
        Component accumulator = drawing.gate(OR, 4, 60, 52, "Write A");
        drawing.wire(new Port(low, DECODER_OUTPUTS + 7), new Port(accumulator, 0));
        drawing.wire(new Port(middle, DECODER_OUTPUTS + 7), new Port(accumulator, 1));
        drawing.wire(outputOf(kind, ByteStore.ACCUMULATOR), new Port(accumulator, 2));
        drawing.wire(new Port(unless, 2), new Port(accumulator, 3));
        drawing.wire(new Port(accumulator, 4), drawing.output("RES_A", 1, 96, 54));
        NAMES.forEach(name -> outputs.add(new Pin("RES_" + name, 1)));

        Component pairKind = drawing.place(DECODER, 14, 68, Map.of("inputBits", MicroField.PAIR_STORE.width()),
                "Pair");
        drawing.wire(pairStore, new Port(pairKind, 0));
        Component code = drawing.splitter(8, "4-5", 12, 81, "IR 5-4");
        drawing.wire(opcode, new Port(code, 0));
        Component which = drawing.place(DECODER, 32, 68, Map.of("inputBits", 2), "rr");
        drawing.wire(new Port(code, 1), new Port(which, 0));
        drawing.wire(outputOf(pairKind, PairStore.SELECTED), new Port(which, 1));
        Component selection = drawing.place(DECODER, 14, 86, Map.of("inputBits", MicroField.PAIR_SELECT.width()),
                "Which pair");
        drawing.wire(pairSelect, new Port(selection, 0));

        drawing.wire(new Port(which, DECODER_OUTPUTS), drawing.output("PAIR_BC", 1, 96, 66));
        drawing.wire(new Port(which, DECODER_OUTPUTS + 1), drawing.output("PAIR_DE", 1, 96, 72));
        Component pairHl = drawing.gate(OR, 2, 60, 74, "Write HL");
        drawing.wire(new Port(which, DECODER_OUTPUTS + 2), new Port(pairHl, 0));
        drawing.wire(outputOf(pairKind, PairStore.HL), new Port(pairHl, 1));
        drawing.wire(new Port(pairHl, 2), drawing.output("PAIR_HL", 1, 96, 78));
        Component pops = drawing.gate(AND, 2, 60, 84, "POP AF");
        drawing.wire(new Port(which, DECODER_OUTPUTS + 3), new Port(pops, 0));
        drawing.wire(outputOf(selection, PairSelect.STACK), new Port(pops, 1));
        drawing.wire(new Port(pops, 2), drawing.output("PAIR_AF", 1, 96, 86));
        List.of("BC", "DE", "HL", "AF").forEach(pair -> outputs.add(new Pin("PAIR_" + pair, 1)));
        return RoutedDrawing.define("sm83-targets", "Targets",
                List.of(new Pin("BYTE", MicroField.BYTE_STORE.width()), new Pin("PAIR", MicroField.PAIR_STORE.width()),
                        new Pin("WHICH", MicroField.PAIR_SELECT.width()), new Pin("IR", 8)),
                outputs, drawing.finish());
    }

    private static Port outputOf(Component decoder, MicroSignals.Signal signal) {
        return new Port(decoder, DECODER_OUTPUTS + signal.ordinal());
    }

    /** The eight registers. */
    private static Part bank() {
        RoutedDrawing drawing = new RoutedDrawing("Register bank");
        drawing.note(0, -8, "Eight registers. F holds the flags Z N H C; with POP AF it takes them from Z.");
        Port clock = drawing.input("CLK", 1, 0, 0);
        Port clear = drawing.input("CLR", 1, 0, 6);
        Port resultByte = drawing.input("RES", 8, 0, 14);
        Port high = drawing.input("HIGH", 8, 0, 20);
        Port low = drawing.input("LOW", 8, 0, 26);
        List<Pin> inputs = new ArrayList<>(List.of(new Pin("CLK", 1), new Pin("CLR", 1), new Pin("RES", 8),
                new Pin("HIGH", 8), new Pin("LOW", 8)));
        List<Pin> outputs = new ArrayList<>();
        Part register = register();
        List<Box> boxes = new ArrayList<>();
        for (int index = 0; index < NAMES.size(); index++) {
            boxes.add(drawing.box(register, 40, 2 + 26 * index, NAMES.get(index)));
        }
        List<Port> pairSelects = new ArrayList<>();
        for (int index = 0; index < NAMES.size(); index++) {
            Port byteWrite = drawing.input("RES_" + NAMES.get(index), 1, 0, 40 + 8 * index);
            inputs.add(new Pin("RES_" + NAMES.get(index), 1));
            drawing.wire(byteWrite, boxes.get(index).pin("IF_RES"));
        }
        List<String> pairs = List.of("BC", "DE", "HL", "AF");
        for (int index = 0; index < pairs.size(); index++) {
            pairSelects.add(drawing.input("PAIR_" + pairs.get(index), 1, 0, 102 + 8 * index));
            inputs.add(new Pin("PAIR_" + pairs.get(index), 1));
        }
        List<Port> clocked = new ArrayList<>();
        List<Port> cleared = new ArrayList<>();
        for (int index = 0; index < NAMES.size(); index++) {
            Box box = boxes.get(index);
            clocked.add(box.pin("CLK"));
            cleared.add(box.pin("CLR"));
            drawing.wire(resultByte, box.pin("RES"));
            drawing.wire(HIGH[index] ? high : low, box.pin("FROM_PAIR"));
            drawing.wire(pairSelects.get(pairs.indexOf(PAIRS.get(index))), box.pin("IF_PAIR"));
            drawing.wire(box.pin("Q"), drawing.output(NAMES.get(index), 8, 74, 8 + 26 * index));
            outputs.add(new Pin(NAMES.get(index), 8));
        }

        Port latch = drawing.input("Z", 8, 0, 142);
        Port newFlags = drawing.input("FLAGS", 4, 0, 150);
        inputs.add(new Pin("Z", 8));
        inputs.add(new Pin("FLAGS", 4));
        Component top = drawing.splitter(8, "4-7", 12, 184, "Z high");
        Component choose = drawing.mux(2, 4, 26, 182, "POP AF");
        Component flags = drawing.register(4, 46, 186, "F");
        drawing.wire(latch, new Port(top, 0));
        drawing.wire(newFlags, data(choose, 0));
        drawing.wire(new Port(top, 1), data(choose, 1));
        drawing.wire(pairSelects.get(pairs.indexOf("AF")), select(choose));
        drawing.wire(result(choose), new Port(flags, 0));
        cleared.add(new Port(flags, 2));
        clocked.add(new Port(flags, 3));
        drawing.tunnel("CLK", clock, clocked.toArray(Port[]::new));
        drawing.tunnel("CLR", clear, cleared.toArray(Port[]::new));
        drawing.wire(new Port(flags, 4), drawing.output("F", 4, 74, 190));
        outputs.add(new Pin("F", 4));
        return RoutedDrawing.define("sm83-bank", "Register bank", inputs, outputs, drawing.finish());
    }

    /** What leaves the registers: the two registers of the opcode's digits and the pairs. */
    private static Part reading() {
        RoutedDrawing drawing = new RoutedDrawing("Register reading");
        drawing.note(0, -8, "Picks what leaves: a register, as IR says, and a 16-bit pair, as the row says.");
        List<Pin> inputs = new ArrayList<>();
        List<Port> registers = new ArrayList<>();
        for (int index = 0; index < NAMES.size(); index++) {
            registers.add(drawing.input(NAMES.get(index), 8, 0, 4 + 10 * index));
            inputs.add(new Pin(NAMES.get(index), 8));
        }
        Port flags = drawing.input("F", 4, 0, 76);
        Port stackPointer = drawing.input("SP", 16, 0, 90);
        Port opcode = drawing.input("IR", 8, 0, 104);
        Port pairSelect = drawing.input("WHICH", MicroField.PAIR_SELECT.width(), 0, 118);
        inputs.addAll(List.of(new Pin("F", 4), new Pin("SP", 16), new Pin("IR", 8),
                new Pin("WHICH", MicroField.PAIR_SELECT.width())));

        Port nothing = drawing.constant(8, 0, 30, 76);
        Component digits = drawing.splitter(8, "0-2|3-5", 20, 102, "Digits");
        drawing.wire(opcode, new Port(digits, 0));
        Component low = drawing.mux(8, 8, 40, 2, "R");
        Component middle = drawing.mux(8, 8, 40, 30, "R2");
        for (int index = 0; index < NAMES.size(); index++) {
            drawing.wire(registers.get(index), data(low, CODES[index]), data(middle, CODES[index]));
        }
        drawing.wire(nothing, data(low, 6), data(middle, 6));
        drawing.wire(new Port(digits, 1), select(low));
        drawing.wire(new Port(digits, 2), select(middle));

        List<Component> pairs = new ArrayList<>();
        for (int index = 0; index < 3; index++) {
            Component pair = drawing.joiner(16, "8-15|0-7", 68, 2 + 10 * index, PAIRS.get(2 * index));
            drawing.wire(registers.get(2 * index), new Port(pair, 1));
            drawing.wire(registers.get(2 * index + 1), new Port(pair, 2));
            pairs.add(pair);
        }
        Component accumulatorAndFlags = drawing.joiner(16, "8-15|4-7|0-3", 68, 40, "AF");
        drawing.wire(registers.get(6), new Port(accumulatorAndFlags, 1));
        drawing.wire(flags, new Port(accumulatorAndFlags, 2));
        drawing.wire(drawing.constant(4, 0, 58, 50), new Port(accumulatorAndFlags, 3));

        Component selection = drawing.place(DECODER, 30, 116, Map.of("inputBits", MicroField.PAIR_SELECT.width()),
                "Which pair");
        drawing.wire(pairSelect, new Port(selection, 0));
        Component last = drawing.mux(2, 16, 82, 60, "SP or AF");
        drawing.wire(stackPointer, data(last, 0));
        drawing.wire(new Port(accumulatorAndFlags, 0), data(last, 1));
        drawing.wire(new Port(selection, DECODER_OUTPUTS + PairSelect.STACK.ordinal()), select(last));
        Component digitsOfPair = drawing.splitter(8, "4-5", 80, 104, "IR 5-4");
        drawing.wire(opcode, new Port(digitsOfPair, 0));
        Component byOpcode = drawing.mux(4, 16, 98, 40, "Pair rr");
        for (int index = 0; index < 3; index++) {
            drawing.wire(new Port(pairs.get(index), 0), data(byOpcode, index));
        }
        drawing.wire(result(last), data(byOpcode, 3));
        drawing.wire(new Port(digitsOfPair, 1), select(byOpcode));
        Component selected = drawing.mux(4, 16, 118, 42, "PAIR");
        drawing.wire(result(byOpcode), data(selected, PairSelect.OPCODE.ordinal()),
                data(selected, PairSelect.STACK.ordinal()));
        drawing.wire(new Port(pairs.get(2), 0), data(selected, PairSelect.HL.ordinal()));
        drawing.wire(stackPointer, data(selected, PairSelect.SP.ordinal()));
        drawing.wire(pairSelect, select(selected));

        drawing.wire(result(low), drawing.output("R", 8, 140, 6));
        drawing.wire(result(middle), drawing.output("R2", 8, 140, 22));
        drawing.wire(result(selected), drawing.output("PAIR", 16, 140, 46));
        drawing.wire(new Port(pairs.get(2), 0), drawing.output("HL", 16, 140, 70));
        return RoutedDrawing.define("sm83-reading", "Register reading", inputs,
                List.of(new Pin("R", 8), new Pin("R2", 8), new Pin("PAIR", 16), new Pin("HL", 16)), drawing.finish(),
                READING_ROWS, size -> Optional.of(Shapes.selector(size)));
    }
}
