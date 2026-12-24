package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.AND;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.REGISTER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TRIGGER;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.TRIGGER_HIGH;
import static cl.almejo.vsim.core.component.standard.StandardComponentTypes.WIDTH;

import cl.almejo.vsim.core.bundled.sm83.WiredDrawing.End;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.library.DefinitionBundle;
import java.util.Map;

/**
 * «Interrupts»: who asks, which one is served, whether they are allowed and whether the CPU waits for one. IRQ is
 * followed while CLK is 1 and kept while it is 0: a write to IF asks before the next instruction, and the cycle does
 * not change its mind half way.
 */
final class InterruptsSheet {

    private static final int OUTPUTS = 134;

    private final WiredDrawing drawing = new WiredDrawing(Sheet.INTERRUPTS.title());
    private final Component priority = drawing.box(PrioritySheet.bundle(), 60, 11);
    private final Component permission = drawing.box(PermissionSheet.bundle(), 60, 42);
    private final Component waiting = drawing.box(WaitingSheet.bundle(), 102, 40);

    private final End clock = drawing.input(Net.CLK, 0, 84);

    private InterruptsSheet() {
    }

    static CircuitBuilder body() {
        InterruptsSheet sheet = new InterruptsSheet();
        sheet.draw();
        return sheet.drawing.builder();
    }

    static DefinitionBundle bundle() {
        return Sheet.INTERRUPTS.define(body());
    }

    private void draw() {
        drawing.explain(0, -6, "An interrupt starts when somebody asks for it (" + Net.INTERRUPT_REQUESTS.text()
                + "), it is enabled (" + Net.INTERRUPT_ENABLE.text() + ") and the general permission (IME) is 1.",
                "«Priority» chooses which one, «Permission» keeps IME and «Waiting» stops the CPU in HALT and STOP.");
        clocks();
        End requests = requests();
        drawing.wire(requests, drawing.end(priority, PrioritySheet.REQUESTS));
        drawing.branch(48, 14, requests, drawing.end(waiting, WaitingSheet.REQUESTS), 33, 92);
        effects();
        End fetching = drawing.input(Net.FETCHING, 0, 74);
        drawing.wire(fetching, drawing.end(waiting, Net.FETCHING.text()), 90);
        drawing.branch(48, 74, fetching, drawing.end(permission, Net.FETCHING.text()));
        ready();
        drawing.wire(drawing.end(permission, PermissionSheet.NOW), drawing.end(waiting, WaitingSheet.ENABLED_NOW), 88);
        drawing.wire(drawing.end(permission, PermissionSheet.JUST_ENABLED),
                drawing.end(waiting, WaitingSheet.JUST_ENABLED), 84);
        outputs();
    }

    /** The clock and the clear, to the three boxes. */
    private void clocks() {
        End clear = drawing.input(Net.CLEAR, 0, 90);
        drawing.wire(clock, drawing.end(waiting, Net.CLK.text()), 96);
        drawing.wire(clear, drawing.end(waiting, Net.CLEAR.text()), 98);
        drawing.branch(52, 84, clock, drawing.end(priority, Net.CLK.text()));
        drawing.branch(54, 90, clear, drawing.end(priority, Net.CLEAR.text()));
        drawing.branch(52, 60, clock, drawing.end(permission, Net.CLK.text()));
        drawing.branch(54, 63, clear, drawing.end(permission, Net.CLEAR.text()));
    }

    /** IRQ as the edge left it, only the lines IE lets through. */
    private End requests() {
        Component taken = drawing.place(REGISTER, 7, 10, Map.of(WIDTH, Net.INTERRUPT_REQUESTS.width(), TRIGGER,
                TRIGGER_HIGH), "Taken while CLK is 1");
        Component enabled = drawing.place(AND, 26, 12, Map.of(WIDTH, Net.INTERRUPT_REQUESTS.width()), "Enabled");
        drawing.wire(drawing.input(Net.INTERRUPT_REQUESTS, 0, 12), drawing.end(taken, "D"));
        drawing.wire(drawing.end(taken, "Q"), drawing.end(enabled, "in0"));
        drawing.branch(17, 84, clock, drawing.end(taken, "CLK"));
        drawing.wire(drawing.input(Net.INTERRUPT_ENABLE, 0, 20), drawing.end(enabled, "in1"), 23);
        return drawing.end(enabled, "out");
    }

    /** What the row does to the interrupts, one line each. */
    private void effects() {
        Component field = drawing.splitter(MicroField.HALF_WIDTH, WiredDrawing.groupOf(MicroField.EFFECT), 6, 36);
        drawing.wire(drawing.input(Net.STORE, 0, 36), drawing.end(field, "bus"));
        Component effect = drawing.decoder(MicroField.EFFECT.width(), 20, 34, "Effect");
        drawing.wire(WiredDrawing.group(field, 0), drawing.end(effect, "A"));
        drawing.wire(line(effect, MicroSignals.Effect.HALT), drawing.end(waiting, WaitingSheet.HALTS), 96);
        drawing.wire(line(effect, MicroSignals.Effect.STOP), drawing.end(waiting, WaitingSheet.STOPS), 48, 36, 94);
        drawing.wire(line(effect, MicroSignals.Effect.DISABLE_INTERRUPTS),
                drawing.end(permission, PermissionSheet.DISABLE), 44);
        drawing.wire(line(effect, MicroSignals.Effect.ENABLE_INTERRUPTS_LATER),
                drawing.end(permission, PermissionSheet.ENABLE_LATER), 42);
        drawing.wire(line(effect, MicroSignals.Effect.ENABLE_INTERRUPTS),
                drawing.end(permission, PermissionSheet.ENABLE), 40);
        End takes = line(effect, MicroSignals.Effect.ACKNOWLEDGE);
        drawing.wire(takes, drawing.end(permission, PermissionSheet.TAKES), 38);
        drawing.branch(34, 48, takes, drawing.end(priority, PrioritySheet.TAKES));
    }

    private End line(Component effect, MicroSignals.Effect value) {
        return drawing.end(effect, "Y" + value.ordinal());
    }

    private void ready() {
        End any = drawing.end(priority, PrioritySheet.ANY);
        Component ready = drawing.gate(AND, 2, false, 108, 14, "Can start");
        drawing.wire(any, drawing.end(ready, "in0"));
        drawing.branch(90, 14, any, drawing.end(waiting, WaitingSheet.ANY));
        drawing.wire(drawing.end(permission, PermissionSheet.STORED), drawing.end(ready, "in1"), 86);
        drawing.wire(drawing.end(ready, "out"), drawing.output(Net.INTERRUPT_READY, OUTPUTS, 16));
    }

    private void outputs() {
        drawing.wire(drawing.end(priority, Net.VECTOR.text()), drawing.output(Net.VECTOR, OUTPUTS, 24), 84);
        drawing.wire(drawing.end(priority, Net.ACKNOWLEDGE.text()), drawing.output(Net.ACKNOWLEDGE, OUTPUTS, 30), 82);
        drawing.wire(drawing.end(waiting, Net.WAITING.text()), drawing.output(Net.WAITING, OUTPUTS, 43));
        drawing.wire(drawing.end(waiting, Net.HOLD.text()), drawing.output(Net.HOLD, OUTPUTS, 50), 126);
    }
}
