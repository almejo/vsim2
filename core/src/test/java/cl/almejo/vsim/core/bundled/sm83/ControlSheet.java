package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.ADDER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.LED;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.bundled.sm83.WiredDrawing.End;
import cl.almejo.vsim.core.component.standard.BreakpointTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.WiringTypes;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.Map;

/**
 * «Control»: which row of the microcode this cycle runs, and its word. A priority encoder chooses the row: the one kept
 * when the instruction goes on; else the wait of HALT; else an interrupt; else a fetch, whose row the map gives for the
 * opcode being read. {@link Net#FETCHING} comes from those same three lines and not from the row, so nothing about the
 * address waits for what is read.
 */
final class ControlSheet {

    /** The inputs of the encoder and of the row's multiplexer, the last one wins. */
    private static final int FETCH = 0;
    private static final int INTERRUPT = 1;
    private static final int WAIT = 2;
    private static final int GO_ON = 3;
    private static final int CHOICES = 4;

    private static final int ROW_WIDTH = 8;
    private static final int OUTPUTS = 160;

    private final WiredDrawing drawing = new WiredDrawing(Sheet.CONTROL.title());
    private final Component follows = drawing.box(WhatFollowsSheet.bundle(), 104, 84);
    /** The row of this cycle. */
    private final Component row = drawing.mux(CHOICES, ROW_WIDTH, 76, 20, "Which row?");

    /** The nine bits of the map's address: the opcode and, above it, its page. */
    private final Component address = drawing.joiner(Net.OPCODE.width() + 1, "0-7|8", 44, 23);

    private final Component keptOpcode = drawing.register(Net.OPCODE.width(), 22, 8, "Kept opcode");
    private final Component nextRow = drawing.register(ROW_WIDTH, 114, 60, "Next row");

    private ControlSheet() {
    }

    static CircuitBuilder body() {
        ControlSheet sheet = new ControlSheet();
        sheet.draw();
        return sheet.drawing.builder();
    }

    static DefinitionBundle bundle() {
        return Sheet.CONTROL.define(body());
    }

    private void draw() {
        drawing.explain(0, -16,
                "Every cycle runs one row of the microcode. When an instruction is fetched, «Map» says at which row",
                "it starts; after that the next row follows, until one says «end». «Compute» and «Store» are the same",
                "row in two memories: what is done during the cycle and what is stored at the edge.");
        map(opcode(choice()));
        fixedRows();
        microcode();
        keptRow();
        clocks();
        illegal();
    }

    private End following(String output) {
        return drawing.end(follows, output);
    }

    /** What this cycle begins or goes on with; gives {@link Net#FETCHING}, the choice when nobody else asks. */
    private End choice() {
        Component encoder = drawing.place("priority-encoder", 60, 52,
                Map.of("inputs", String.valueOf(CHOICES)), "The bottom input wins");
        drawing.wire(drawing.constant(1, 1, 58, 54, ""), drawing.end(encoder, "I" + FETCH));
        Component fetches = drawing.gate(OR, 3, true, 60, 70, "Fetch");
        End interrupts = interruptNow();
        drawing.wire(interrupts, drawing.end(encoder, "I" + INTERRUPT));
        drawing.branch(50, 56, interrupts, drawing.end(fetches, "in0"));
        End waiting = drawing.input(Net.WAITING, 0, 72);
        drawing.wire(waiting, drawing.end(fetches, "in1"));
        drawing.branch(52, 72, waiting, drawing.end(encoder, "I" + WAIT));
        End goesOn = following(WhatFollowsSheet.GOES_ON);
        drawing.wire(goesOn, drawing.end(encoder, "I" + GO_ON), 126, 104, 54);
        drawing.branch(54, 74, goesOn, drawing.end(fetches, "in2"));
        drawing.wire(drawing.end(encoder, "A"), drawing.end(row, "S"));
        return drawing.end(fetches, "out");
    }

    /** An interrupt can start here, but never between CB and its second byte. */
    private End interruptNow() {
        Component base = drawing.not(1, 36, 58, "Not CB");
        End page = following(WhatFollowsSheet.PREFIX_PAGE);
        drawing.wire(page, WiredDrawing.group(address, 1), 128, 106, 34, 26);
        drawing.branch(34, 60, page, drawing.end(base, "in"));
        Component now = drawing.gate(AND, 2, false, 44, 54, "Interrupt");
        drawing.wire(drawing.input(Net.INTERRUPT_READY, 0, 54), drawing.end(now, "in0"));
        drawing.wire(drawing.end(base, "out"), drawing.end(now, "in1"), 42);
        return drawing.end(now, "out");
    }

    /** While fetching, the opcode is what is being read; after it, the one kept at the edge. */
    private End opcode(End fetching) {
        Component choice = drawing.mux(2, Net.OPCODE.width(), 14, 20, "Opcode");
        drawing.wire(drawing.input(Net.DATA, 0, 25), drawing.end(choice, "D1"));
        drawing.wire(fetching, drawing.end(choice, "S"), 67, 80);
        drawing.branch(67, 76, fetching, drawing.output(Net.FETCHING, OUTPUTS, 76));
        End opcode = drawing.end(choice, "Y");
        drawing.wire(opcode, WiredDrawing.group(address, 0));
        drawing.branch(21, 24, opcode, drawing.end(keptOpcode, "D"));
        drawing.wire(drawing.end(keptOpcode, "Q"), drawing.end(choice, "D0"), 37, 4, 11);
        return opcode;
    }

    private void map(End opcode) {
        drawing.branch(40, 24, opcode, drawing.output(Net.OPCODE, OUTPUTS, 2));
        drawing.branch(41, 24, opcode, following(Net.OPCODE.text()));
        drawing.wire(drawing.input(Net.FLAGS, 0, 99), following(Net.FLAGS.text()));
        Component map = drawing.rom(MicrocodeRoms.MAP_WORDS, ROW_WIDTH, MicrocodeRoms.map().encode(), 52, 19, "Map");
        drawing.wire(drawing.end(address, "bus"), drawing.end(map, "A"));
        drawing.wire(drawing.end(map, "Q"), rowOf(FETCH));
    }

    private End rowOf(int choice) {
        return drawing.end(row, "D" + choice);
    }

    /** The rows that no opcode has. */
    private void fixedRows() {
        drawing.wire(drawing.constant(ROW_WIDTH, Microcode.INTERRUPT, 70, 36, "Interrupt"), rowOf(INTERRUPT), 73);
        drawing.wire(drawing.constant(ROW_WIDTH, Microcode.WAIT, 70, 41, "Wait"), rowOf(WAIT), 74);
    }

    private void microcode() {
        End number = drawing.end(row, "Y");
        Component compute = microcodeRom(MicrocodeRoms.compute().encode(), 20, "Compute");
        drawing.wire(number, drawing.end(compute, "A"));
        drawing.wire(drawing.end(compute, "Q"), drawing.output(Net.COMPUTE, OUTPUTS, 24));
        Component store = microcodeRom(MicrocodeRoms.store().encode(), 38, "Store");
        drawing.branch(90, 24, number, drawing.end(store, "A"));
        End stored = drawing.end(store, "Q");
        drawing.wire(stored, drawing.output(Net.STORE, OUTPUTS, 42));
        drawing.branch(138, 42, stored, following(Net.STORE.text()), 80, 94);
    }

    private Component microcodeRom(String contents, int top, String label) {
        return drawing.rom(MicrocodeRoms.MICROCODE_WORDS, MicroField.HALF_WIDTH, contents, 96, top, label);
    }

    /** The row to go on with: this one plus one, or plus nothing when it stays. */
    private void keptRow() {
        Component step = drawing.place(WiringTypes.BIT_EXTENDER, 94, 66,
                Map.of(WiringTypes.INPUT_WIDTH, 1, WiringTypes.OUTPUT_WIDTH, ROW_WIDTH), "Add 0 or 1");
        drawing.wire(following(WhatFollowsSheet.ADVANCES), drawing.end(step, "in"), 130, 78, 91);
        Component sum = drawing.place(ADDER, 104, 58, Map.of(WIDTH, ROW_WIDTH), "Row + 1");
        drawing.branch(88, 24, drawing.end(row, "Y"), drawing.end(sum, "A"));
        drawing.wire(drawing.end(step, "out"), drawing.end(sum, "B"), 102);
        drawing.wire(drawing.end(sum, "S"), drawing.end(nextRow, "D"));
        drawing.wire(drawing.end(nextRow, "Q"), rowOf(GO_ON), 129, 53, 75);
    }

    /** The clock and the clear, along the lower edge and up to the three that remember. */
    private void clocks() {
        End clear = drawing.input(Net.CLEAR, 0, 112);
        End clock = drawing.input(Net.CLK, 0, 118);
        drawing.wire(clear, drawing.end(nextRow, "CLR"), 132, 68);
        drawing.wire(clock, drawing.end(nextRow, "CLK"), 134, 66);
        drawing.branch(30, 112, clear, drawing.end(keptOpcode, "CLR"));
        drawing.branch(32, 118, clock, drawing.end(keptOpcode, "CLK"));
        drawing.branch(100, 112, clear, following(Net.CLEAR.text()));
        drawing.branch(98, 118, clock, following(Net.CLK.text()));
    }

    /** The light, and the pause of the simulation: both after the edge, so what passes by before it never stops it. */
    private void illegal() {
        End illegal = following(WhatFollowsSheet.ILLEGAL);
        Component pause = drawing.place(BreakpointTypes.BREAKPOINT, 156, 95,
                Map.of(WIDTH, 1, StandardComponentTypes.VALUE, "1"), "Pauses the simulation");
        drawing.wire(illegal, drawing.end(pause, "in"));
        Component light = drawing.place(LED, 143, 91, Map.of(), "Illegal instruction");
        drawing.branch(144, 96, illegal, drawing.end(light, "in"));
    }
}
