package cl.almejo.vsim.core.machine.infer;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.netlist.Net;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.tunnel.Tunnels;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The selection as a document of its own, where it stands (spec §1: «wires entering the selection» are inputs and
 * «wires leaving it» outputs). A net that crosses the selection's edge becomes an interface pin on the pin of the part
 * inside it touches: an input pin where only parts outside drive it, an output pin where a part inside drives it and a
 * part outside reads it (unless an LED or an output pin inside shows it already). The pin takes the label of the
 * switch, button, input pin or clock it comes from, or of the LED or output pin it goes to. The user's document is
 * only read.
 */
final class SelectionCopy {

    /** Parts a wire entering the selection can be named after. */
    private static final Set<String> SOURCES = Set.of(StandardComponentTypes.SWITCH,
            StandardComponentTypes.PUSH_BUTTON, InterfacePins.INPUT_PIN, StandardComponentTypes.CLOCK);
    /** Parts that show a value: a wire leaving the selection can be named after them. */
    private static final Set<String> SHOWN_BY = Set.of(StandardComponentTypes.LED, InterfacePins.OUTPUT_PIN);

    private final CircuitDocument document;
    private final Set<ElementId> ids;
    private final ComponentTypeRegistry registry;
    private final CircuitDocument copy = new CircuitDocument();

    private SelectionCopy(CircuitDocument document, Set<ElementId> ids, ComponentTypeRegistry registry) {
        this.document = document;
        this.ids = ids;
        this.registry = registry;
    }

    /** The copy of {@code selection} in {@code document}; an empty selection is the whole circuit (no edge). */
    static CircuitDocument of(CircuitDocument document, Set<ElementId> selection, ComponentTypeRegistry registry) {
        Set<ElementId> ids = selection.isEmpty() ? allIds(document) : selection;
        SelectionCopy selectionCopy = new SelectionCopy(document, ids,
                registry.extendedWith(SubcircuitTypes.resolverFor(document)));
        selectionCopy.copyElements();
        if (!selection.isEmpty()) {
            selectionCopy.addCrossingPins();
        }
        return selectionCopy.copy;
    }

    private static Set<ElementId> allIds(CircuitDocument document) {
        Set<ElementId> all = new HashSet<>();
        document.elements().forEach(element -> all.add(element.id()));
        return all;
    }

    private void copyElements() {
        document.definitions().forEach(copy::putDefinition);
        for (DocumentElement element : document.elements()) {
            if (ids.contains(element.id())) {
                copy.add(element);
            }
        }
    }

    private void addCrossingPins() {
        for (Net net : new NetlistCompiler(registry).compile(document).nets()) {
            addCrossingPin(net);
        }
    }

    /** The pins of one net, split by side and by what they do; tunnels only join, so they count on no side. */
    private record Sides(List<PinRef> insideDrivers, List<PinRef> insideReaders, List<PinRef> outsideDrivers,
                         List<PinRef> outsideReaders) {
    }

    private void addCrossingPin(Net net) {
        Sides sides = sidesOf(net);
        int width = Math.max(1, net.width());
        if (sides.insideDrivers().isEmpty() && !sides.outsideDrivers().isEmpty()
                && !sides.insideReaders().isEmpty()) {
            add(InterfacePins.INPUT_PIN, sides.insideReaders().getFirst(), width,
                    labelAmong(sides.outsideDrivers(), SOURCES));
        } else if (!sides.insideDrivers().isEmpty() && !sides.outsideReaders().isEmpty()
                && !isShownInside(sides.insideReaders()) && !onlySources(sides.insideDrivers())) {
            add(InterfacePins.OUTPUT_PIN, sides.insideDrivers().getFirst(), width,
                    labelAmong(sides.outsideReaders(), SHOWN_BY));
        }
    }

    private Sides sidesOf(Net net) {
        Sides sides = new Sides(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for (PinRef pin : net.pinsInOrderOf(document)) {
            Component component = document.component(pin.componentId()).orElseThrow();
            if (Tunnels.isTunnel(component.typeId())) {
                continue;
            }
            PinSpec spec = registry.typeOf(component).pin(pin.pinIndex());
            boolean inside = ids.contains(component.id());
            if (spec.isDriver()) {
                (inside ? sides.insideDrivers() : sides.outsideDrivers()).add(pin);
            }
            if (spec.isInput()) {
                (inside ? sides.insideReaders() : sides.outsideReaders()).add(pin);
            }
        }
        return sides;
    }

    private boolean isShownInside(List<PinRef> insideReaders) {
        return insideReaders.stream().anyMatch(pin -> SHOWN_BY.contains(typeIdOf(pin)));
    }

    private boolean onlySources(List<PinRef> drivers) {
        return drivers.stream().allMatch(pin -> SOURCES.contains(typeIdOf(pin)));
    }

    private String typeIdOf(PinRef pin) {
        return document.component(pin.componentId()).orElseThrow().typeId();
    }

    /** The label of the first of {@code pins}' parts whose type is in {@code types}; blank when none has one. */
    private String labelAmong(List<PinRef> pins, Set<String> types) {
        return pins.stream()
                .map(pin -> document.component(pin.componentId()).orElseThrow())
                .filter(component -> types.contains(component.typeId()))
                .map(component -> component.label().strip())
                .filter(label -> !label.isEmpty())
                .findFirst()
                .orElse("");
    }

    /** An interface pin of {@code typeId} on {@code touched}, the pin of a part inside. */
    private void add(String typeId, PinRef touched, int width, String label) {
        Component part = document.component(touched.componentId()).orElseThrow();
        ComponentType type = registry.require(typeId);
        copy.add(type.newComponentWithPinOn(copy.newComponentId(),
                registry.typeOf(part).pinLocation(part, touched.pinIndex()), Orientation.UPRIGHT,
                Map.of(InterfacePins.WIDTH, width), label));
    }
}
