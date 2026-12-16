package cl.almejo.vsim.core.netlist;

import cl.almejo.vsim.core.document.ElementId;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public record Netlist(List<Net> nets, Map<NetId, Net> byId, Map<PinRef, Net> byPin, Map<ElementId, Net> byWire) {

    /** How the id of a pin's private net starts ({@link #privateNetId}). */
    static final String PRIVATE_NET_PREFIX = "p:";

    public static final Netlist EMPTY = of(List.of());

    public static Netlist of(List<Net> nets) {
        Map<NetId, Net> byId = new HashMap<>();
        Map<PinRef, Net> byPin = new HashMap<>();
        Map<ElementId, Net> byWire = new HashMap<>();
        for (Net net : nets) {
            byId.put(net.id(), net);
            net.pins().forEach(pin -> byPin.put(pin, net));
            net.wires().forEach(wire -> byWire.put(wire, net));
        }
        return new Netlist(List.copyOf(nets), Map.copyOf(byId), Map.copyOf(byPin), Map.copyOf(byWire));
    }

    public Optional<Net> net(NetId id) {
        return Optional.ofNullable(byId.get(id));
    }

    public Optional<Net> netForPin(PinRef pin) {
        return Optional.ofNullable(byPin.get(pin));
    }

    /**
     * The id of the simulation net {@code pin} is on: its net's or, for a pin no wire or other pin touches, the
     * private net the engine gives it ({@link #privateNetId}).
     */
    public String netIdOf(PinRef pin) {
        return netForPin(pin).map(net -> net.id().value())
                .orElseGet(() -> privateNetId(pin.componentId().value(), pin.pinIndex()));
    }

    /**
     * The id of the private net of pin {@code pinIndex} of component {@code componentId}: the net the engine gives a
     * pin no net lists, and the text a net id is anchored on. Saved nowhere, but tests and tools read it, so its
     * format ({@code p:<component>#<pin>}) stays.
     */
    public static String privateNetId(String componentId, int pinIndex) {
        return PRIVATE_NET_PREFIX + componentId + "#" + pinIndex;
    }

    public Optional<Net> netForWire(ElementId wireId) {
        return Optional.ofNullable(byWire.get(wireId));
    }
}
