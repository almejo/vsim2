package cl.almejo.vsim.core.machine.infer;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.tunnel.Tunnels;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Small sequential circuits for the inference tests. Parts stand far apart on the grid and are joined by tunnels put on
 * their pins (every tunnel of one name is one net), so no wire has to be routed around the others.
 */
final class InferenceCircuits {

    /** Grid units between two parts placed side by side: no pin of one touches a pin of the other. */
    static final int SPACING = 20;

    final ComponentTypeRegistry registry;
    final CircuitDocument document = new CircuitDocument();
    private int nextColumn;

    InferenceCircuits() {
        this(StandardComponentTypes.registry());
    }

    InferenceCircuits(ComponentTypeRegistry registry) {
        this.registry = registry;
    }

    /** A new part of {@code typeId} in the next free column, at {@code row} (rows {@value #SPACING} units apart). */
    Component place(String typeId, int row, String label) {
        return place(typeId, row, label, Map.of());
    }

    Component place(String typeId, int row, String label, Map<String, Object> parameters) {
        Component component = registry.require(typeId).newComponent(document.newComponentId(),
                new GridPoint(SPACING * nextColumn++, SPACING * row), Rotation.R0, parameters, label);
        document.add(component);
        return component;
    }

    /** Joins pin {@code pinIndex} of {@code component} to the net {@code netName}; returns the tunnel. */
    Component join(String netName, Component component, int pinIndex) {
        GridPoint pin = registry.typeOf(component).pinLocation(component, pinIndex);
        Component tunnel = registry.require(StandardComponentTypes.TUNNEL_ENTRANCE).newComponentWithPinOn(
                document.newComponentId(), pin, Orientation.UPRIGHT, Map.of(Tunnels.NAME, netName), "");
        document.add(tunnel);
        return tunnel;
    }

    Set<ElementId> ids() {
        Set<ElementId> ids = new LinkedHashSet<>();
        for (DocumentElement element : document.elements()) {
            ids.add(element.id());
        }
        return ids;
    }

    /** A clock on the net {@code CLK}. */
    void clock() {
        join("CLK", place(StandardComponentTypes.CLOCK, 0, ""), 0);
    }

    /** A D flip-flop labelled {@code label}: D on net {@code data}, Q on {@code label}, Q̅ on {@code label + "n"}. */
    Component dataFlipFlop(String label, int row, String data) {
        Component flipFlop = place(StandardComponentTypes.FLIP_FLOP_DATA, row, label);
        join(data, flipFlop, 0);
        join(label, flipFlop, 1);
        join("CLK", flipFlop, 2);
        join(label + "n", flipFlop, 3);
        return flipFlop;
    }

    /** A two-input gate of {@code typeId} reading nets {@code first} and {@code second} and driving {@code output}. */
    Component gate(String typeId, String first, String second, String output) {
        Component gate = place(typeId, 0, "");
        join(first, gate, 0);
        join(second, gate, 1);
        join(output, gate, 2);
        return gate;
    }

    /** A switch labelled {@code label} on the net of the same name. */
    Component switchOn(String label) {
        Component part = place(StandardComponentTypes.SWITCH, 2, label);
        join(label, part, 0);
        return part;
    }

    /** An LED labelled {@code label} reading the net {@code net}. */
    Component led(String label, String net) {
        Component part = place(StandardComponentTypes.LED, 3, label);
        join(net, part, 0);
        return part;
    }

    /** Q1 Q0 counting 00, 01, 10, 11 on each edge (D0 = Q̅0, D1 = Q1 xor Q0), LEDs «A» on Q1 and «B» on Q0. */
    static InferenceCircuits twoBitCounter() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.clock();
        circuits.dataFlipFlop("Q1", 0, "D1");
        circuits.dataFlipFlop("Q0", 1, "Q0n");
        circuits.gate(StandardComponentTypes.XOR, "Q1", "Q0", "D1");
        circuits.led("A", "Q1");
        circuits.led("B", "Q0");
        return circuits;
    }

    /** A Moore «11» detector: Q0 keeps the last x, Q1 the one before; Z = Q1·Q0 on an LED. */
    static InferenceCircuits mooreDetector() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.clock();
        circuits.switchOn("x");
        circuits.dataFlipFlop("Q1", 0, "Q0");
        circuits.dataFlipFlop("Q0", 1, "x");
        circuits.gate(StandardComponentTypes.AND, "Q1", "Q0", "Zgate");
        circuits.led("Z", "Zgate");
        return circuits;
    }

    /** A Mealy «11» detector: Q keeps the last x and Z = Q·x on an LED, without waiting for the edge. */
    static InferenceCircuits mealyDetector() {
        InferenceCircuits circuits = new InferenceCircuits();
        circuits.clock();
        circuits.switchOn("x");
        circuits.dataFlipFlop("Q", 0, "x");
        circuits.gate(StandardComponentTypes.AND, "Q", "x", "Zgate");
        circuits.led("Z", "Zgate");
        return circuits;
    }
}
