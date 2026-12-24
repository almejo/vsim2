package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.COMPARATOR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.XOR;

import cl.almejo.vsim.core.bundled.sm83.WiredDrawing.End;
import cl.almejo.vsim.core.bundled.sm83.WiredSubSheet.Pin;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;
import java.util.Map;

/**
 * «What follows»: from what a row says comes next (NEXT) and the condition of a jump, whether the instruction goes on
 * in the next cycle, whether the next opcode is of the CB page, and whether the row number moves. All three things it
 * remembers are taken at the edge; {@link #ADVANCES} is of this cycle.
 */
final class WhatFollowsSheet {

    /** 1 while an instruction is not over; 0, what a clear leaves, begins something new. */
    static final String GOES_ON = "GOES ON";
    /** The next fetch is the second byte of a CB instruction. */
    static final String PREFIX_PAGE = "CB";
    /** The row to remember is this one plus one; 0 only in a row that stays. */
    static final String ADVANCES = "ADVANCE";
    /** An opcode that does not exist was read: 1 from the edge on, until the clear. */
    static final String ILLEGAL = "ILLEGAL";

    private static final WiredSubSheet SHEET = new WiredSubSheet("sm83-what-follows", "What follows",
            List.of(Pin.of(Net.CLK), Pin.of(Net.CLEAR), Pin.of(Net.STORE), Pin.of(Net.OPCODE), Pin.of(Net.FLAGS)),
            List.of(Pin.bit(GOES_ON), Pin.bit(PREFIX_PAGE), Pin.bit(ADVANCES), Pin.bit(ILLEGAL)));

    /** Bit 3 of the opcode says which value of the flag is wanted, and bit 4 which flag. */
    private static final String CONDITION_BITS = "3|4";
    /** C and Z in F. */
    private static final String CARRY_AND_ZERO = "0|3";

    private final WiredDrawing drawing = new WiredDrawing(SHEET.title());

    private WhatFollowsSheet() {
    }

    static DefinitionBundle bundle() {
        return SHEET.define(body());
    }

    static CircuitBuilder body() {
        WhatFollowsSheet sheet = new WhatFollowsSheet();
        sheet.draw();
        return sheet.drawing.builder();
    }

    private void draw() {
        drawing.explain(0, -8,
                "NEXT says what comes after this cycle. A conditional jump goes on only if its condition holds:",
                "bits 4 and 3 of the opcode choose NZ, Z, NC or C, with the flags as they are before the edge.");
        End word = drawing.input(Net.STORE, 0, 10);
        Component fields = drawing.splitter(MicroField.HALF_WIDTH,
                WiredDrawing.groupOf(MicroField.NEXT) + "|" + WiredDrawing.groupOf(MicroField.EFFECT), 6, 10);
        drawing.wire(word, drawing.end(fields, "bus"));
        Component next = drawing.decoder(MicroField.NEXT.width(), 20, 8, "What follows?");
        drawing.wire(WiredDrawing.group(fields, 0), drawing.end(next, "A"));
        Component goesOn = goesOn(next, condition());
        Component page = prefixPage(next);
        advances(next);
        Component illegal = illegal(WiredDrawing.group(fields, 1));
        drawing.clocks(drawing.input(Net.CLEAR, 0, 64), 57, drawing.input(Net.CLK, 0, 70), 59, goesOn, page, illegal);
    }

    /** The line of the decoder for one value of NEXT. */
    private End line(Component next, MicroSignals.Next value) {
        return drawing.end(next, "Y" + value.ordinal());
    }

    /** Whether the flag of bit 4 has the value of bit 3. */
    private End condition() {
        End flags = drawing.input(Net.FLAGS, 0, 24);
        Component flagBits = drawing.splitter(Net.FLAGS.width(), CARRY_AND_ZERO, 6, 24);
        drawing.wire(flags, drawing.end(flagBits, "bus"));
        End opcode = drawing.input(Net.OPCODE, 0, 30);
        Component opcodeBits = drawing.splitter(Net.OPCODE.width(), CONDITION_BITS, 6, 30);
        drawing.wire(opcode, drawing.end(opcodeBits, "bus"));
        Component flag = drawing.mux(2, 1, 20, 29, "Z or C");
        drawing.wire(WiredDrawing.group(flagBits, 1), drawing.end(flag, "D0"), 16);
        drawing.wire(WiredDrawing.group(flagBits, 0), drawing.end(flag, "D1"), 18);
        drawing.wire(WiredDrawing.group(opcodeBits, 1), drawing.end(flag, "S"), 11, 39);
        Component holds = drawing.gate(XOR, 2, true, 32, 31, "It holds");
        drawing.wire(drawing.end(flag, "Y"), drawing.end(holds, "in0"), 29);
        drawing.wire(WiredDrawing.group(opcodeBits, 0), drawing.end(holds, "in1"), 12, 40, 30);
        return drawing.end(holds, "out");
    }

    private Component goesOn(Component next, End condition) {
        Component conditional = drawing.gate(AND, 2, false, 42, 14, "Jumps");
        drawing.wire(line(next, MicroSignals.Next.END_UNLESS_CONDITION), drawing.end(conditional, "in0"));
        drawing.wire(condition, drawing.end(conditional, "in1"), 39);
        Component any = drawing.gate(OR, 3, false, 52, 14, "Goes on");
        drawing.wire(line(next, MicroSignals.Next.CONTINUE), drawing.end(any, "in0"), 49);
        drawing.wire(drawing.end(conditional, "out"), drawing.end(any, "in1"));
        drawing.wire(line(next, MicroSignals.Next.STAY), drawing.end(any, "in2"), 36, 22, 49);
        return remember(drawing.end(any, "out"), 14, "The instruction goes on", GOES_ON);
    }

    private Component prefixPage(Component next) {
        return remember(line(next, MicroSignals.Next.PREFIXED_FETCH), 30, "CB page", PREFIX_PAGE, 33, 26, 55);
    }

    /** A one-bit register with {@code source}, and the output of its name. */
    private Component remember(End source, int top, String label, String output, int... lanes) {
        Component register = drawing.register(1, 62, top, label);
        drawing.wire(source, drawing.end(register, "D"), lanes);
        drawing.wire(drawing.end(register, "Q"), drawing.output(output, 1, 80, top + 2));
        return register;
    }

    private void advances(Component next) {
        Component moves = drawing.not(1, 47, 43, "Advance");
        drawing.branch(44, 22, line(next, MicroSignals.Next.STAY), drawing.end(moves, "in"));
        drawing.wire(drawing.end(moves, "out"), drawing.output(ADVANCES, 1, 80, 45));
    }

    private Component illegal(End effect) {
        Component isIllegal = drawing.place(COMPARATOR, 30, 48, Map.of(WIDTH, MicroField.EFFECT.width()), "Illegal?");
        drawing.wire(effect, drawing.end(isIllegal, "A"), 14);
        End illegal = drawing.constant(MicroField.EFFECT.width(), MicroSignals.Effect.ILLEGAL.ordinal(), 26, 54,
                "Illegal");
        drawing.wire(illegal, drawing.end(isIllegal, "B"));
        return remember(drawing.end(isIllegal, "A=B"), 50, "Illegal instruction", ILLEGAL);
    }
}
