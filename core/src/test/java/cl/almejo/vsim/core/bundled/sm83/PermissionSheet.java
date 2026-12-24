package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.OR;

import cl.almejo.vsim.core.bundled.sm83.WiredDrawing.End;
import cl.almejo.vsim.core.bundled.sm83.WiredSubSheet.Pin;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.List;

/**
 * «Permission»: IME, whether interrupts may start. EI does not set it: it leaves a note for one cycle, and the fetch
 * that comes right after it sets IME, already true for all that cycle decides. When an interrupt starts instead of that
 * fetch, the note is lost, as the acknowledge asks.
 */
final class PermissionSheet {

    static final String DISABLE = "DI";
    static final String ENABLE_LATER = "EI";
    static final String ENABLE = "RETI";
    static final String TAKES = PrioritySheet.TAKES;
    /** IME as the last edge left it: the one an interrupt needs to start. */
    static final String STORED = "IME";
    /** IME for what this cycle does. */
    static final String NOW = "NOW";
    /** This fetch is the one that makes an EI act. */
    static final String JUST_ENABLED = "EI ACTS";

    private static final WiredSubSheet SHEET = new WiredSubSheet("sm83-permission", "Permission (IME)",
            List.of(Pin.bit(DISABLE), Pin.bit(ENABLE_LATER), Pin.bit(ENABLE), Pin.bit(TAKES), Pin.of(Net.FETCHING),
                    Pin.of(Net.CLK), Pin.of(Net.CLEAR)),
            List.of(Pin.bit(STORED), Pin.bit(NOW), Pin.bit(JUST_ENABLED)));

    private static final int OUTPUTS = 112;

    private final WiredDrawing drawing = new WiredDrawing(SHEET.title());

    private PermissionSheet() {
    }

    static DefinitionBundle bundle() {
        return SHEET.define(body());
    }

    static CircuitBuilder body() {
        PermissionSheet sheet = new PermissionSheet();
        sheet.draw();
        return sheet.drawing.builder();
    }

    private void draw() {
        drawing.explain(0, -6,
                "IME at 1 lets interrupts start. EI acts one instruction late: it is noted for one cycle, and the next",
                "fetch is what sets IME. DI and taking an interrupt clear it; RETI sets it.");
        Component noted = drawing.register(1, 8, 8, "EI noted");
        drawing.wire(drawing.input(ENABLE_LATER, 1, 0, 10), drawing.end(noted, "D"));
        Component acts = drawing.gate(AND, 2, false, 30, 10, "EI acts");
        drawing.wire(drawing.end(noted, "Q"), drawing.end(acts, "in0"));
        drawing.wire(drawing.input(Net.FETCHING, 0, 24), drawing.end(acts, "in1"), 26);
        Component now = drawing.gate(OR, 2, false, 44, 12, "IME now");
        End justEnabled = drawing.end(acts, "out");
        drawing.wire(justEnabled, drawing.end(now, "in0"));
        drawing.branch(37, 12, justEnabled, drawing.output(JUST_ENABLED, 1, OUTPUTS, 31));
        Component stored = stored(drawing.end(now, "out"), drawing.end(now, "in1"));
        End clear = drawing.input(Net.CLEAR, 0, 50);
        End clock = drawing.input(Net.CLK, 0, 56);
        drawing.wire(clear, drawing.end(stored, "CLR"));
        drawing.wire(clock, drawing.end(stored, "CLK"));
        drawing.branch(16, 50, clear, drawing.end(noted, "CLR"));
        drawing.branch(18, 56, clock, drawing.end(noted, "CLK"));
    }

    /** IME after the edge; it goes back to {@code previous}, the OR of this cycle's one. */
    private Component stored(End now, End previous) {
        Component keeps = drawing.gate(AND, 2, false, 58, 14, "Stays");
        drawing.wire(now, drawing.end(keeps, "in0"));
        drawing.branch(52, 14, now, drawing.output(NOW, 1, OUTPUTS, 7), 7);
        Component nobodyClears = drawing.gate(OR, 2, true, 40, 34, "Nobody clears it");
        drawing.wire(drawing.input(DISABLE, 1, 0, 34), drawing.end(nobodyClears, "in0"));
        drawing.wire(drawing.input(TAKES, 1, 0, 38), drawing.end(nobodyClears, "in1"));
        drawing.wire(drawing.end(nobodyClears, "out"), drawing.end(keeps, "in1"), 54);
        Component next = drawing.gate(OR, 2, false, 72, 16, "New IME");
        drawing.wire(drawing.end(keeps, "out"), drawing.end(next, "in0"));
        drawing.wire(drawing.input(ENABLE, 1, 0, 44), drawing.end(next, "in1"), 68);
        Component stored = drawing.register(1, 84, 16, "IME");
        drawing.wire(drawing.end(next, "out"), drawing.end(stored, "D"));
        End kept = drawing.end(stored, "Q");
        drawing.wire(kept, drawing.output(STORED, 1, OUTPUTS, 18));
        drawing.branch(100, 18, kept, previous, 4, 40);
        return stored;
    }
}
