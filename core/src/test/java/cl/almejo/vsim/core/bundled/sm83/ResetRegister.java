package cl.almejo.vsim.core.bundled.sm83;

import static cl.almejo.vsim.core.bundled.sm83.CircuitEdit.at;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.component.standard.StandardParameters;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import java.util.Map;

/**
 * The register between the Reset button and RST. A hand lets go of the button at any moment, also just before an edge,
 * when the first instruction has no time to arrive; the register changes RST only when CLK falls, so the CPU always
 * has the whole low half of the clock.
 */
final class ResetRegister {

    private static final GridPoint BUTTON = new GridPoint(180, 77);
    private static final GridPoint TUNNEL = new GridPoint(183, 77);
    /** How far the tunnel RST moves to the right to leave room. */
    private static final int MOVED = 20;

    private ResetRegister() {
    }

    /** Puts it at the right of the button, which has to be where it was when this was drawn. */
    static void addTo(CircuitEdit edit, ConsoleTexts texts) {
        CircuitDocument document = edit.document();
        edit.removeWire(BUTTON, TUNNEL, "The wire of the Reset button");
        Component tunnel = document.components().stream()
                .filter(component -> component.typeId().equals(StandardComponentTypes.TUNNEL_ENTRANCE)
                        && component.position().equals(at(TUNNEL.x(), TUNNEL.y() - 1)))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("The tunnel RST is not where it was"));
        document.replace(tunnel.withPosition(at(TUNNEL.x() + MOVED, TUNNEL.y() - 1)));
        Component register = edit.place(StandardComponentTypes.REGISTER, at(186, 75), Rotation.R0,
                texts.resetRegister(), Map.of(StandardComponentTypes.WIDTH, 1, StandardComponentTypes.TRIGGER,
                        StandardParameters.FALLING));
        Component exit = edit.placeByPin(StandardComponentTypes.TUNNEL_EXIT, at(196, 81), Rotation.R270,
                Map.of("name", "CLK"));
        edit.wire(BUTTON, at(186, 77));
        edit.wire(at(198, 77), at(TUNNEL.x() + MOVED, 77));
        edit.wire(at(196, 79), at(196, 81));
        edit.requireJoined(new CircuitEdit.Pin(edit.only(StandardComponentTypes.PUSH_BUTTON), "out"),
                new CircuitEdit.Pin(register, "D"));
        edit.requireJoined(new CircuitEdit.Pin(edit.only(StandardComponentTypes.CLOCK), "out"),
                new CircuitEdit.Pin(register, "CLK"));
        edit.requireJoined(new CircuitEdit.Pin(exit, "pin"), new CircuitEdit.Pin(register, "CLK"));
        edit.requireJoined(new CircuitEdit.Pin(register, "Q"),
                new CircuitEdit.Pin(edit.only(StandardComponentTypes.GAME_BOY_SYSTEM), "RST"));
    }
}
