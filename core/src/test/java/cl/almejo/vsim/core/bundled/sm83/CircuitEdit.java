package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.netlist.Netlist;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.netlist.PinRef;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Changes in a circuit that was drawn by hand: its parts are found by type, and new ones go at a point.
 *
 * @param joins the pins {@link #recordJoined} found on one net, by pairs
 */
record CircuitEdit(CircuitDocument document, ComponentTypeRegistry registry, List<List<PinRef>> joins) {

    CircuitEdit(CircuitDocument document, ComponentTypeRegistry registry) {
        this(document, registry, new ArrayList<>());
    }

    @Override
    public List<List<PinRef>> joins() {
        return List.copyOf(joins);
    }

    /** A pin of a placed part. */
    record Pin(Component component, String name) {
    }

    static GridPoint at(int x, int y) {
        return new GridPoint(x, y);
    }

    /** The one part of type {@code typeId}; a circuit with none or with more is refused. */
    Component only(String typeId) {
        List<Component> found = document.components().stream()
                .filter(component -> component.typeId().equals(typeId)).toList();
        if (found.size() != 1) {
            throw new IllegalArgumentException("The circuit has " + found.size() + " parts " + typeId + ", not one");
        }
        return found.getFirst();
    }

    Component place(String typeId, GridPoint corner, Rotation rotation, String label, Map<String, Object> parameters) {
        Component component = registry.require(typeId).newComponent(document.newComponentId(), corner, rotation,
                parameters, label);
        document.add(component);
        return component;
    }

    /** The same with its first pin, turned with it, at {@code pin}. */
    Component placeByPin(String typeId, GridPoint pin, Rotation rotation, Map<String, Object> parameters) {
        GridPoint turned = rotation.apply(registry.require(typeId).specializedFor(parameters).pin(0).position());
        return place(typeId, at(pin.x() - turned.x(), pin.y() - turned.y()), rotation, "", parameters);
    }

    void wire(GridPoint... points) {
        for (int index = 1; index < points.length; index++) {
            document.add(new Wire(document.newWireId(), points[index - 1], points[index]));
        }
    }

    /** Takes out the wire between two points, drawn either way; {@code what} it is, for when it is not there. */
    void removeWire(GridPoint one, GridPoint other, String what) {
        Wire found = document.wires().stream()
                .filter(wire -> wire.start().equals(one) && wire.end().equals(other)
                        || wire.start().equals(other) && wire.end().equals(one))
                .findFirst().orElseThrow(() -> new IllegalArgumentException(what + " is not where it was"));
        document.remove(found.id());
    }

    /** Adds the two pins to {@link #joins}, and refuses the circuit if they are not on one net. */
    void recordJoined(Pin one, Pin other) {
        Netlist netlist = new NetlistCompiler(registry).compile(document);
        if (!netlist.netIdOf(reference(one)).equals(netlist.netIdOf(reference(other)))) {
            throw new IllegalArgumentException(one.name() + " of " + one.component().label() + " is not joined to "
                    + other.name() + " of " + other.component().label());
        }
        joins.add(List.of(reference(one), reference(other)));
    }

    PinRef reference(Pin pin) {
        return new PinRef(pin.component().id(), registry.typeOf(pin.component())
                .specializedFor(pin.component().parameters()).pinIndexOf(pin.name()).orElseThrow());
    }
}
