package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.COMPARATOR;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.RAM;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.bundled.sm83.SheetBody.Pin;
import cl.almejo.vsim.core.bundled.sm83.SheetParts.End;
import cl.almejo.vsim.core.component.standard.MemoryTypes;
import cl.almejo.vsim.core.component.standard.StandardParameters;
import cl.almejo.vsim.core.computer.sm83.Sm83HighRam;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;
import java.util.Map;

/**
 * «Inside memory»: the high RAM (FF80 to FFFE) and the interrupt enable register (FFFF), which the CPU reaches without
 * the bus. The RAM has 128 words: its last one takes what is written at FFFF too, and nobody ever reads it, because
 * there the register answers. While DMA is 1 FFFF counts as the bus, as in the Java core.
 */
final class InsideMemorySheet {

    /** The cycle writes, wherever it is. */
    static final String WRITES = "WRITES";
    /** The address is one of these. */
    static final String INSIDE = "INSIDE";
    /** What is kept at the address; it says nothing when it is not inside. */
    static final String KEPT = "KEPT";

    private static final WiredSubSheet SHEET = new WiredSubSheet("sm83-inside-memory", "Inside memory",
            List.of(Pin.bit(WRITES), Pin.of(Net.ADDRESS), Pin.of(Net.RESULT), Pin.of(Net.DMA), Pin.of(Net.RST),
                    Pin.of(Net.CLK), Pin.of(Net.CLEAR)),
            List.of(Pin.bit(INSIDE), new Pin(KEPT, Net.DATA.width()), Pin.of(Net.INTERRUPT_ENABLE)));

    private static final int LAST_OUTSIDE = 0xFF7F;
    private static final int WORDS = 128;
    private static final String WORD_BITS = "0-6";
    private static final String INTERRUPT_BITS = "0-4";
    /** The row of the address's wire, straight to the first comparator. */
    private static final int ADDRESS_ROW = 10;
    private static final int OUTPUTS = 130;
    /** The column of the pin CLK of the RAM. */
    private static final int MEMORY_CLOCK = 81;

    private final WiredDrawing drawing = new WiredDrawing(SHEET.title());
    private final End address = drawing.input(Net.ADDRESS, 0, ADDRESS_ROW);
    private final End result = drawing.input(Net.RESULT, 0, 58);

    /** The labels of the two parts that keep something. */
    static final String HIGH_RAM = "High RAM";
    static final String ENABLE_LABEL = "Interrupt enable";

    private InsideMemorySheet() {
    }

    static DefinitionBundle bundle() {
        return SHEET.define(body());
    }

    static CircuitBuilder body() {
        InsideMemorySheet sheet = new InsideMemorySheet();
        sheet.draw();
        return sheet.drawing.finish();
    }

    private void draw() {
        drawing.explain(0, -4,
                "FF80 to FFFE is a small RAM inside the CPU, and FFFF is the register that enables each interrupt.",
                "An access to them never goes out to the bus.");
        End above = compare(8, LAST_OUTSIDE, "Above FF7F?", "A>B");
        End isEnable = compare(24, Sm83HighRam.INTERRUPT_ENABLE_ADDRESS, "Is it FFFF?", "A=B");
        End inside = inside(above, isEnable);
        End writes = writesInside(inside);
        Component memory = highRam();
        Component enable = enable(writes, isEnable);
        drawing.branch(64, 68, writes, drawing.end(memory, "WE"));
        answer(memory, enable, isEnable);
        End clock = drawing.input(Net.CLK, 0, 102);
        drawing.wire(drawing.input(Net.CLEAR, 0, 96), drawing.end(enable, "CLR"));
        drawing.wire(clock, drawing.end(enable, "CLK"));
        drawing.branch(MEMORY_CLOCK, 102, clock, drawing.end(memory, "CLK"));
    }

    /** One answer of a comparator between the address and {@code other}. */
    private End compare(int top, int other, String label, String answer) {
        Component comparator = drawing.place(COMPARATOR, 20, top, Map.of(WIDTH, Net.ADDRESS.width()), label);
        drawing.wire(drawing.constant(Net.ADDRESS.width(), other, 18, top + 6, ""), drawing.end(comparator, "B"));
        End read = drawing.end(comparator, "A");
        if (top + 2 == ADDRESS_ROW) {
            drawing.wire(address, read);
        } else {
            drawing.branch(6, ADDRESS_ROW, address, read);
        }
        return drawing.end(comparator, answer);
    }

    /** From FF80 on, but not FFFF while the bus is the copy's. */
    private End inside(End above, End isEnable) {
        Component allowed = drawing.negatedGate(AND, 2, 38, 28, "Not FFFF in DMA");
        drawing.wire(isEnable, drawing.end(allowed, "in0"));
        drawing.wire(drawing.input(Net.DMA, 0, 38), drawing.end(allowed, "in1"), 34);
        Component inside = drawing.gate(AND, 2, 52, 14, "Inside");
        drawing.wire(above, drawing.end(inside, "in0"));
        drawing.wire(drawing.end(allowed, "out"), drawing.end(inside, "in1"), 47);
        End answer = drawing.end(inside, "out");
        drawing.wire(answer, drawing.output(INSIDE, 1, OUTPUTS, 16));
        return answer;
    }

    /** Nothing is written at an edge that starts over. */
    private End writesInside(End inside) {
        Component writes = drawing.gate(AND, 3, 54, 34, "Writes");
        drawing.branch(60, 16, inside, drawing.end(writes, "in0"), 24, 51);
        Component running = drawing.not(1, 38, 40, "Runs");
        drawing.wire(drawing.input(Net.RST, 0, 42), drawing.end(running, "in"));
        drawing.wire(drawing.end(running, "out"), drawing.end(writes, "in1"), 46);
        drawing.wire(drawing.input(WRITES, 1, 0, 48), drawing.end(writes, "in2"), 49);
        return drawing.end(writes, "out");
    }

    private Component highRam() {
        Component memory = drawing.place(RAM, 72, 52, Map.of(MemoryTypes.WORDS, String.valueOf(WORDS),
                MemoryTypes.WIDTH, Net.DATA.width(), StandardParameters.EDGE.name(), StandardParameters.RISING),
                HIGH_RAM);
        Component word = drawing.splitter(Net.ADDRESS.width(), WORD_BITS, 40, 55);
        drawing.branch(4, ADDRESS_ROW, address, drawing.end(word, "bus"));
        drawing.wire(WiredDrawing.group(word, 0), drawing.end(memory, "A"));
        drawing.wire(result, drawing.end(memory, "D"));
        return memory;
    }

    /** IE: eight bits that read back whole; the interrupts look at five. */
    private Component enable(End writes, End isEnable) {
        Component enable = drawing.register(Net.DATA.width(), 98, 72, ENABLE_LABEL);
        drawing.branch(10, 58, result, drawing.end(enable, "D"));
        Component stores = drawing.gate(AND, 2, 90, 86, "Writes FFFF");
        drawing.wire(writes, drawing.end(stores, "in0"), 64);
        drawing.branch(31, 28, isEnable, drawing.end(stores, "in1"));
        drawing.wire(drawing.end(stores, "out"), drawing.end(enable, "EN"));
        Component lines = drawing.splitter(Net.DATA.width(), INTERRUPT_BITS, 116, 74);
        drawing.wire(drawing.end(enable, "Q"), drawing.end(lines, "bus"));
        drawing.wire(WiredDrawing.group(lines, 0), drawing.output(Net.INTERRUPT_ENABLE, OUTPUTS, 75));
        return enable;
    }

    private void answer(Component memory, Component enable, End isEnable) {
        Component kept = drawing.mux(2, Net.DATA.width(), 102, 52, "Which one?");
        drawing.wire(drawing.end(memory, "Q"), drawing.end(kept, "D0"), 93);
        drawing.branch(112, 74, drawing.end(enable, "Q"), drawing.end(kept, "D1"), 66, 96);
        drawing.branch(31, 46, isEnable, drawing.end(kept, "S"), 90, 63);
        drawing.wire(drawing.end(kept, "Y"), drawing.output(KEPT, Net.DATA.width(), OUTPUTS, 56));
    }
}
