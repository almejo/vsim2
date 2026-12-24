package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.bundled.sm83.WiredDrawing.End;
import cl.almejo.vsim.core.bundled.sm83.WiredSubSheet.Pin;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * «Priority»: which of the interrupts asked for is served, the lowest one. VSim's encoder prefers its highest input,
 * so the lines enter it upside down and its answer comes out inverted: 7 − n, whose NOT is n.
 */
final class PrioritySheet {

    /** The interrupts asked for and enabled. */
    static final String REQUESTS = "REQUESTS";
    /** 1 in the cycle that starts to serve one. */
    static final String TAKES = "TAKE";
    /** Somebody asks. */
    static final String ANY = "ANY";

    private static final WiredSubSheet SHEET = new WiredSubSheet("sm83-priority", "Priority",
            List.of(new Pin(REQUESTS, Net.INTERRUPT_REQUESTS.width()), Pin.bit(TAKES), Pin.of(Net.CLK),
                    Pin.of(Net.CLEAR)),
            List.of(Pin.bit(ANY), Pin.of(Net.VECTOR), Pin.of(Net.ACKNOWLEDGE)));

    private static final int LINES = Net.INTERRUPT_REQUESTS.width();
    private static final int NUMBER_WIDTH = 3;
    private static final int ENCODER_INPUTS = 1 << NUMBER_WIDTH;
    /** The vector is 40 + 8 × n: n in bits 5–3 and, of the other five bits, only bit 6 at 1. */
    private static final String VECTOR_GROUPS = "3-5|0-2,6-7";
    private static final int VECTOR_BASE_WIDTH = 5;
    private static final int VECTOR_BASE = 0b01000;

    private final WiredDrawing drawing = new WiredDrawing(SHEET.title());

    private PrioritySheet() {
    }

    static DefinitionBundle bundle() {
        return SHEET.define(body());
    }

    static CircuitBuilder body() {
        PrioritySheet sheet = new PrioritySheet();
        sheet.draw();
        return sheet.drawing.builder();
    }

    private void draw() {
        drawing.explain(0, -6,
                "When several ask at once, the lowest number wins. The encoder prefers its highest input, so the",
                "lines enter upside down and the number comes out inverted. The vector is 40 + 8 × number.");
        End takes = drawing.input(TAKES, 1, 0, 40);
        Component encoder = drawing.place("priority-encoder", 24, 6, Map.of("inputs", String.valueOf(ENCODER_INPUTS)),
                "The lowest");
        lines(encoder);
        drawing.wire(drawing.end(encoder, "V"), drawing.output(ANY, 1, 96, 46), 33);
        Component upright = drawing.not(NUMBER_WIDTH, 36, 6, "Number");
        drawing.wire(drawing.end(encoder, "A"), drawing.end(upright, "in"));
        End number = drawing.end(upright, "out");
        vector(number, takes);
        acknowledge(number, takes);
    }

    /** Line n to the encoder's input 7 − n; the inputs nobody has are 0. */
    private void lines(Component encoder) {
        String upsideDown = IntStream.rangeClosed(1, LINES).mapToObj(index -> String.valueOf(LINES - index))
                .collect(Collectors.joining("|"));
        Component bits = drawing.splitter(LINES, upsideDown, 6, 10);
        drawing.wire(drawing.input(REQUESTS, LINES, 0, 10), drawing.end(bits, "bus"));
        int free = ENCODER_INPUTS - LINES;
        for (int index = 0; index < LINES; index++) {
            drawing.wire(WiredDrawing.group(bits, index), drawing.end(encoder, "I" + (free + index)), 20 - 2 * index);
        }
        End zero = drawing.constant(1, 0, 16, 8, "");
        drawing.wire(zero, drawing.end(encoder, "I0"));
        drawing.branch(22, 8, zero, drawing.end(encoder, "I1"));
        drawing.branch(21, 8, zero, drawing.end(encoder, "I2"));
    }

    /** Kept from the cycle that takes the interrupt until the one that jumps. */
    private void vector(End number, End takes) {
        Component joined = drawing.joiner(Net.VECTOR.width(), VECTOR_GROUPS, 56, 7);
        drawing.wire(number, WiredDrawing.group(joined, 0));
        drawing.wire(drawing.constant(VECTOR_BASE_WIDTH, VECTOR_BASE, 50, 15, "Base 40"),
                WiredDrawing.group(joined, 1), 53);
        Component kept = drawing.register(Net.VECTOR.width(), 70, 5, "Kept vector");
        drawing.wire(drawing.end(joined, "bus"), drawing.end(kept, "D"));
        drawing.wire(takes, drawing.end(kept, "EN"));
        drawing.wire(drawing.end(kept, "Q"), drawing.output(Net.VECTOR, 96, 7));
        drawing.wire(drawing.input(Net.CLEAR, 0, 52), drawing.end(kept, "CLR"));
        drawing.wire(drawing.input(Net.CLK, 0, 58), drawing.end(kept, "CLK"));
    }

    /** One line at 1, only in the cycle that takes it. */
    private void acknowledge(End number, End takes) {
        Component decoder = drawing.decoder(NUMBER_WIDTH, 50, 19, "Answer");
        drawing.branch(42, 8, number, drawing.end(decoder, "A"));
        drawing.branch(53, 40, takes, drawing.end(decoder, "EN"));
        Component joined = drawing.joiner(LINES, "", 66, 22);
        int[] lanes = {63, 60, 0, 60, 63};
        for (int line = 0; line < LINES; line++) {
            End served = drawing.end(decoder, "Y" + line);
            if (lanes[line] == 0) {
                drawing.wire(served, WiredDrawing.group(joined, line));
            } else {
                drawing.wire(served, WiredDrawing.group(joined, line), lanes[line]);
            }
        }
        drawing.wire(drawing.end(joined, "bus"), drawing.output(Net.ACKNOWLEDGE, 96, 22));
    }
}
