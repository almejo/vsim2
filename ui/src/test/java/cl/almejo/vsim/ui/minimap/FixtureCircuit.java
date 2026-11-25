package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Frame;
import cl.almejo.vsim.core.document.FrameTint;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.CircuitFormat;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.SubcircuitTypes;

import java.util.Map;

/**
 * A small builder for the minimap sample circuits (layout and size samples, not working circuits): parts by top-left
 * corner, frames, texts, and wires drawn as one elbow between two pins.
 */
final class FixtureCircuit {

    private static final int SWITCH_PIN = 0;
    private static final int GATE_FIRST_INPUT = 0;
    private static final int GATE_SECOND_INPUT = 1;
    private static final int GATE_OUTPUT = 2;
    private static final Map<String, Object> OFF = Map.of("value", "0");
    private static final Map<String, Object> ON = Map.of("value", "1");

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private final CircuitDocument document = new CircuitDocument();

    FixtureCircuit(String name) {
        document.setName(name);
        registry.addResolver(SubcircuitTypes.resolverFor(document));
    }

    /** Embeds a definition (a state machine) so its instances can be placed. */
    void define(ComponentDefinition definition) {
        document.putDefinition(definition);
    }

    Component part(String typeId, int left, int top, Map<String, Object> parameters, String label) {
        Component component = registry.require(typeId).newComponent(document.newComponentId(),
                new GridPoint(left, top), Rotation.R0, parameters, label);
        document.add(component);
        return component;
    }

    Component gate(String typeId, int left, int top) {
        return part(typeId, left, top, Map.of(), "");
    }

    Component switchPart(int left, int top, String label) {
        return part(StandardComponentTypes.SWITCH, left, top, OFF, label);
    }

    Component led(int left, int top, String label) {
        return part(StandardComponentTypes.LED, left, top, Map.of(), label);
    }

    private GridPoint pin(Component component, int pinIndex) {
        return registry.typeOf(component).pinLocation(component, pinIndex);
    }

    /** The last pin of a part: the output of a gate, the output side of a block. */
    int lastPin(Component component) {
        return registry.typeOf(component).pins().size() - 1;
    }

    /** One wire in an elbow (across, up or down, across) from a pin to another, bending halfway. */
    void link(Component from, int fromPin, Component to, int toPin) {
        GridPoint start = pin(from, fromPin);
        GridPoint end = pin(to, toPin);
        int bend = (start.x() + end.x()) / 2;
        route(start, new GridPoint(bend, start.y()), new GridPoint(bend, end.y()), end);
    }

    /** Wires through the given points, as plain straight pieces (long wires of the sparse sample). */
    void route(GridPoint... points) {
        for (int index = 1; index < points.length; index++) {
            if (!points[index - 1].equals(points[index])) {
                document.add(new Wire(document.newWireId(), points[index - 1], points[index]));
            }
        }
    }

    /**
     * The deliberate problem: an OR gate whose inputs both come from a switch at 0 and whose output is wired to
     * a switch at 1, so two drivers fight on its output. Three parts, about 28 by 4 units from {@code left}.
     */
    void shortedGate(int left, int top) {
        Component low = switchPart(left, top, "");
        Component gate = gate(StandardComponentTypes.OR, left + 8, top);
        Component high = part(StandardComponentTypes.SWITCH, left + 16, top, ON, "");
        link(low, SWITCH_PIN, gate, GATE_FIRST_INPUT);
        link(low, SWITCH_PIN, gate, GATE_SECOND_INPUT);
        link(gate, GATE_OUTPUT, high, SWITCH_PIN);
    }

    void frame(int left, int top, int width, int height, String title) {
        document.add(new Frame(document.newFrameId(), new GridPoint(left, top), width, height, title, FrameTint.NONE,
                false));
    }

    void text(int left, int top, String text) {
        document.add(new TextLabel(document.newLabelId(), new GridPoint(left, top), text));
    }

    CircuitDocument document() {
        return document;
    }

    ComponentTypeRegistry registry() {
        return registry;
    }

    /** The file's text, as the editor would save it. */
    String content() {
        return new CircuitFormat(registry).write(document) + "\n";
    }
}
