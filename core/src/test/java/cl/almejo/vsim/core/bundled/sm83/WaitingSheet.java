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
 * «Waiting»: HALT waits until any interrupt is asked for and STOP until the buttons' one, whether IME is 1 or not. With
 * a request already there HALT does not wait, and if IME is 0 the next fetch does not move PC (the HALT bug).
 */
final class WaitingSheet {

    /** What the row does. */
    static final String HALTS = "HALTS";
    static final String STOPS = "STOPS";
    static final String REQUESTS = PrioritySheet.REQUESTS;
    static final String ANY = PrioritySheet.ANY;
    static final String ENABLED_NOW = PermissionSheet.NOW;
    static final String JUST_ENABLED = PermissionSheet.JUST_ENABLED;

    private static final WiredSubSheet SHEET = new WiredSubSheet("sm83-waiting", "Waiting",
            List.of(Pin.bit(HALTS), Pin.bit(STOPS), new Pin(REQUESTS, Net.INTERRUPT_REQUESTS.width()), Pin.bit(ANY),
                    Pin.bit(ENABLED_NOW), Pin.bit(JUST_ENABLED), Pin.of(Net.FETCHING), Pin.of(Net.CLK),
                    Pin.of(Net.CLEAR)),
            List.of(Pin.of(Net.WAITING), Pin.of(Net.HOLD)));

    /** The buttons' line among the interrupts. */
    private static final String BUTTONS = "4";
    private static final int OUTPUTS = 104;

    private final WiredDrawing drawing = new WiredDrawing(SHEET.title());
    private final End halts = drawing.input(HALTS, 1, 0, 14);
    private final End any = drawing.input(ANY, 1, 0, 22);

    private WaitingSheet() {
    }

    static DefinitionBundle bundle() {
        return SHEET.define(body());
    }

    static CircuitBuilder body() {
        WaitingSheet sheet = new WaitingSheet();
        sheet.draw();
        return sheet.drawing.builder();
    }

    private void draw() {
        drawing.explain(0, -6, "HALT waits until anybody asks for an interrupt, and STOP until the buttons do.",
                "If somebody asks already and IME is 0, HALT does not wait and the next fetch does not move PC:"
                + " the «HALT bug».");
        Component waits = drawing.gate(OR, 2, false, 82, 14, "Waits");
        Component halted = halted(waits);
        Component stopped = stopped(waits);
        drawing.wire(drawing.end(waits, "out"), drawing.output(Net.WAITING, OUTPUTS, 16));
        End atOnce = haltRightAfterEnabling();
        Component noted = bug();
        holds(drawing.end(noted, "Q"), atOnce);
        drawing.clocks(drawing.input(Net.CLEAR, 0, 84), 52, drawing.input(Net.CLK, 0, 90), 54, halted, stopped, noted);
    }

    private Component halted(Component waits) {
        Component wants = drawing.gate(OR, 2, false, 20, 10, "HALT");
        drawing.wire(halts, drawing.end(wants, "in1"));
        Component nobody = drawing.not(1, 24, 20, "Nobody asks");
        drawing.wire(any, drawing.end(nobody, "in"));
        Component still = drawing.gate(AND, 2, false, 34, 12, "Still in HALT");
        drawing.wire(drawing.end(wants, "out"), drawing.end(still, "in0"));
        drawing.wire(drawing.end(nobody, "out"), drawing.end(still, "in1"), 31);
        Component halted = drawing.register(1, 48, 12, "In HALT");
        drawing.wire(drawing.end(still, "out"), drawing.end(halted, "D"));
        End mode = drawing.end(halted, "Q");
        drawing.wire(mode, drawing.end(waits, "in0"));
        drawing.branch(64, 14, mode, drawing.end(wants, "in0"), 6, 16);
        return halted;
    }

    private Component stopped(Component waits) {
        Component buttons = drawing.splitter(Net.INTERRUPT_REQUESTS.width(), BUTTONS, 6, 32);
        drawing.wire(drawing.input(REQUESTS, Net.INTERRUPT_REQUESTS.width(), 0, 32), drawing.end(buttons, "bus"));
        Component released = drawing.not(1, 16, 31, "No buttons");
        drawing.wire(WiredDrawing.group(buttons, 0), drawing.end(released, "in"));
        Component still = drawing.gate(AND, 2, false, 34, 29, "Still in STOP");
        drawing.wire(drawing.end(released, "out"), drawing.end(still, "in1"));
        Component wants = drawing.gate(OR, 2, false, 46, 31, "STOP");
        drawing.wire(drawing.end(still, "out"), drawing.end(wants, "in0"));
        drawing.wire(drawing.input(STOPS, 1, 0, 40), drawing.end(wants, "in1"), 43);
        Component stopped = drawing.register(1, 56, 31, "In STOP");
        drawing.wire(drawing.end(wants, "out"), drawing.end(stopped, "D"));
        End mode = drawing.end(stopped, "Q");
        drawing.wire(mode, drawing.end(waits, "in1"), 78);
        drawing.branch(72, 33, mode, drawing.end(still, "in0"), 26, 30);
        return stopped;
    }

    /** The fetch of a HALT right after EI with a request waiting holds PC at once. */
    private End haltRightAfterEnabling() {
        Component returns = drawing.gate(AND, 3, false, 44, 68, "EI, then HALT");
        drawing.branch(10, 14, halts, drawing.end(returns, "in0"));
        drawing.branch(12, 22, any, drawing.end(returns, "in1"));
        drawing.wire(drawing.input(JUST_ENABLED, 1, 0, 72), drawing.end(returns, "in2"));
        return drawing.end(returns, "out");
    }

    /** HALT with somebody asking and IME at 0: one fetch later it holds PC. */
    private Component bug() {
        Component happens = drawing.gate(AND, 3, false, 44, 50, "HALT bug");
        drawing.branch(10, 50, halts, drawing.end(happens, "in0"));
        drawing.branch(12, 52, any, drawing.end(happens, "in1"));
        Component disabled = drawing.not(1, 24, 58, "IME is 0");
        drawing.wire(drawing.input(ENABLED_NOW, 1, 0, 60), drawing.end(disabled, "in"));
        drawing.wire(drawing.end(disabled, "out"), drawing.end(happens, "in2"), 40);
        Component noted = drawing.register(1, 56, 50, "Bug noted");
        drawing.wire(drawing.end(happens, "out"), drawing.end(noted, "D"));
        return noted;
    }

    private void holds(End bug, End atOnce) {
        Component either = drawing.gate(OR, 2, false, 78, 66, "Either");
        drawing.wire(bug, drawing.end(either, "in0"), 74);
        drawing.wire(atOnce, drawing.end(either, "in1"));
        Component holds = drawing.gate(AND, 2, false, 88, 68, "Hold PC");
        drawing.wire(drawing.end(either, "out"), drawing.end(holds, "in0"));
        drawing.wire(drawing.input(Net.FETCHING, 0, 78), drawing.end(holds, "in1"), 85);
        drawing.wire(drawing.end(holds, "out"), drawing.output(Net.HOLD, OUTPUTS, 70));
    }
}
