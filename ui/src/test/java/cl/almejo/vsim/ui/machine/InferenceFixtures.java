package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.tunnel.Tunnels;
import cl.almejo.vsim.ui.app.OpenDocument;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Small sequential circuits for the «¿Qué máquina es?» tests: parts far apart on the grid, joined by tunnels put on
 * their pins (every tunnel of one name is one net).
 */
final class InferenceFixtures {

    private static final int SPACING = 20;

    private final OpenDocument openDocument;
    private int nextColumn;

    private InferenceFixtures(OpenDocument openDocument) {
        this.openDocument = openDocument;
    }

    /** Q1 Q0 counting 00, 01, 10, 11 on each edge, LEDs «A» on Q1 and «B» on Q0, in {@code openDocument}. */
    static InferenceFixtures twoBitCounter(OpenDocument openDocument) {
        InferenceFixtures fixtures = new InferenceFixtures(openDocument);
        fixtures.join("CLK", fixtures.place(StandardComponentTypes.CLOCK, 0, ""), 0);
        fixtures.dataFlipFlop("Q1", 0, "D1");
        fixtures.dataFlipFlop("Q0", 1, "Q0n");
        Component xor = fixtures.place(StandardComponentTypes.XOR, 0, "");
        fixtures.join("Q1", xor, 0);
        fixtures.join("Q0", xor, 1);
        fixtures.join("D1", xor, 2);
        fixtures.join("Q1", fixtures.place(StandardComponentTypes.LED, 3, "A"), 0);
        fixtures.join("Q0", fixtures.place(StandardComponentTypes.LED, 3, "B"), 0);
        return fixtures;
    }

    /** A switch and an LED only: gates alone, no flip-flop. */
    static InferenceFixtures noFlipFlop(OpenDocument openDocument) {
        InferenceFixtures fixtures = new InferenceFixtures(openDocument);
        fixtures.join("x", fixtures.place(StandardComponentTypes.SWITCH, 2, "x"), 0);
        fixtures.join("x", fixtures.place(StandardComponentTypes.LED, 3, "Z"), 0);
        return fixtures;
    }

    /** A register next to the rest: a part with a state of its own. */
    InferenceFixtures withARegister() {
        place(StandardComponentTypes.REGISTER, 5, "");
        return this;
    }

    Set<ElementId> ids() {
        Set<ElementId> ids = new LinkedHashSet<>();
        openDocument.document().elements().forEach(element -> ids.add(element.id()));
        return ids;
    }

    private void dataFlipFlop(String label, int row, String data) {
        Component flipFlop = place(StandardComponentTypes.FLIP_FLOP_DATA, row, label);
        join(data, flipFlop, 0);
        join(label, flipFlop, 1);
        join("CLK", flipFlop, 2);
        join(label + "n", flipFlop, 3);
    }

    private Component place(String typeId, int row, String label) {
        CircuitDocument document = openDocument.document();
        Component component = openDocument.registry().require(typeId).newComponent(document.newComponentId(),
                new GridPoint(SPACING * nextColumn++, SPACING * row), Rotation.R0, Map.of(), label);
        document.add(component);
        return component;
    }

    private void join(String netName, Component component, int pinIndex) {
        CircuitDocument document = openDocument.document();
        GridPoint pin = openDocument.registry().typeOf(component).pinLocation(component, pinIndex);
        document.add(openDocument.registry().require(StandardComponentTypes.TUNNEL_ENTRANCE)
                .newComponentWithPinOn(document.newComponentId(), pin, Orientation.UPRIGHT,
                        Map.of(Tunnels.NAME, netName), ""));
    }
}
