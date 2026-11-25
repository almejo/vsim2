package cl.almejo.vsim.ui.problems;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.netlist.Net;
import cl.almejo.vsim.core.netlist.NetId;
import cl.almejo.vsim.core.simulation.ConnectivityProblem;
import cl.almejo.vsim.core.simulation.DisplayBusOverride;
import cl.almejo.vsim.core.simulation.InstancePath;
import cl.almejo.vsim.core.simulation.LinkedFileProblem;
import cl.almejo.vsim.core.simulation.MachineProblem;
import cl.almejo.vsim.core.simulation.Problem;
import cl.almejo.vsim.core.simulation.ShortCircuit;
import cl.almejo.vsim.core.simulation.TunnelProblem;
import cl.almejo.vsim.core.simulation.WidthMismatch;
import cl.almejo.vsim.ui.app.OpenDocument;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Where a {@link Problem} is in the coordinates of one open document (a circuit or the body of a definition): the one
 * place that resolves it, for the navigator that travels there and for the minimap that marks it. A problem inside a
 * component instance is where that instance is in this document. Pure reads: nothing is selected, moved or blinked.
 */
public final class ProblemLocator {

    /**
     * A place made of parts of the document.
     *
     * @param bounds the box that holds them (a lone point for a wire's position)
     * @param parts  the ids of the top-level components, or the wire, to select there
     */
    public record Place(Bounds bounds, List<ElementId> parts) {
    }

    private ProblemLocator() {
    }

    /**
     * The box {@code problem} is in, in {@code document}'s grid; empty when it has no place here (a problem of the
     * document as a whole, a net that is gone and not inside an instance, a net without points).
     */
    public static Optional<Bounds> boundsOf(Problem problem, OpenDocument document) {
        switch (problem) {
            case ConnectivityProblem connectivity -> {
                return connectivityPlace(connectivity, document).map(Place::bounds);
            }
            case LinkedFileProblem linkedFile -> {
                return componentPlace(new ElementId(linkedFile.elementId()), document).map(Place::bounds);
            }
            case MachineProblem machine -> {
                return machinePlace(machine, document).map(Place::bounds);
            }
            default -> {
                Optional<Place> direct = tunnelsPlace(problem, document);
                if (direct.isPresent()) {
                    return direct.map(Place::bounds);
                }
                Optional<Net> net = netOf(problem, document);
                if (net.isPresent()) {
                    return Optional.ofNullable(boundsOf(net.get()));
                }
                return instancesPlace(problem, document).map(Place::bounds);
            }
        }
    }

    /** The box of the top-level component {@code componentId}; empty when the circuit has no such component. */
    public static Optional<Bounds> boundsOfComponent(ElementId componentId, OpenDocument document) {
        return componentPlace(componentId, document).map(Place::bounds);
    }

    /** The box of the points of {@code net}, or null when it has none. */
    public static Bounds boundsOf(Net net) {
        Bounds result = null;
        for (GridPoint point : net.points()) {
            Bounds single = Bounds.of(point, point);
            result = result == null ? single : result.union(single);
        }
        return result;
    }

    /** The net {@code problem} is about when this document's netlist has it (a top-level net). */
    static Optional<Net> netOf(Problem problem, OpenDocument document) {
        return document.netlist().net(new NetId(problem.netId()));
    }

    /** The top-level component {@code componentId} as a place. */
    static Optional<Place> componentPlace(ElementId componentId, OpenDocument document) {
        return document.document().component(componentId).map(component -> placeOf(component, document));
    }

    /**
     * A connectivity problem on a top-level component or wire, or on a part inside an instance (that instance). Empty
     * for a problem of the document as a whole.
     */
    static Optional<Place> connectivityPlace(ConnectivityProblem problem, OpenDocument document) {
        if (problem.elementId().equals(ConnectivityProblem.NO_ELEMENT)) {
            return Optional.empty();
        }
        CircuitDocument circuit = document.document();
        ElementId visibleId = new ElementId(InstancePath.topLevel(problem.elementId()));
        Optional<Component> component = circuit.component(visibleId);
        if (component.isPresent()) {
            return Optional.of(placeOf(component.get(), document));
        }
        if (!InstancePath.isNested(problem.elementId()) && circuit.wire(visibleId).isPresent()) {
            return Optional.of(new Place(Bounds.of(problem.position(), problem.position()), List.of(visibleId)));
        }
        return Optional.empty();
    }

    /**
     * A machine's problem: the piece that holds its copy (the running copy, else the machine's first one); empty
     * when no piece of this circuit holds one.
     */
    static Optional<Place> machinePlace(MachineProblem problem, OpenDocument document) {
        return ProblemPlaces.focusOf(problem, document.document())
                .map(InstancePath::topLevel)
                .flatMap(id -> componentPlace(new ElementId(id), document));
    }

    /**
     * The tunnels of a tunnel problem that are in the top circuit (the two entradas of a duplicate, the lone salida);
     * empty for other problems and when none of them is here.
     */
    static Optional<Place> tunnelsPlace(Problem problem, OpenDocument document) {
        if (!(problem instanceof TunnelProblem tunnelProblem)) {
            return Optional.empty();
        }
        List<Component> tunnels = tunnelProblem.tunnels().stream()
                .filter(id -> !InstancePath.isNested(id))
                .map(id -> document.document().component(new ElementId(id)))
                .flatMap(Optional::stream)
                .toList();
        return unionOf(tunnels, document);
    }

    /**
     * The top-level instances that hold the net, drivers, pins or parts {@code problem} names inside them; empty when
     * it names none in this document.
     */
    static Optional<Place> instancesPlace(Problem problem, OpenDocument document) {
        Set<String> ids = new LinkedHashSet<>();
        ids.add(problem.netId());
        switch (problem) {
            case ShortCircuit shortCircuit -> shortCircuit.drivers().forEach(driver -> ids.add(driver.componentId()));
            case WidthMismatch mismatch -> mismatch.pins().forEach(pin -> ids.add(pin.componentId()));
            case DisplayBusOverride display -> ids.add(display.componentId());
            case TunnelProblem tunnel -> ids.addAll(tunnel.tunnels());
            case ConnectivityProblem connectivity -> ids.add(connectivity.elementId());
            case LinkedFileProblem linkedFile -> ids.add(linkedFile.elementId());
            case MachineProblem machine -> machine.instancePath().ifPresent(ids::add);
        }
        List<Component> instances = ids.stream()
                .filter(InstancePath::isNested)
                .map(InstancePath::topLevel)
                .distinct()
                .map(id -> document.document().component(new ElementId(id)))
                .flatMap(Optional::stream)
                .toList();
        return unionOf(instances, document);
    }

    private static Optional<Place> unionOf(List<Component> components, OpenDocument document) {
        Bounds result = null;
        for (Component component : components) {
            Optional<ComponentType> type = document.registry().findTypeOf(component);
            if (type.isPresent()) {
                Bounds bounds = type.get().bounds(component);
                result = result == null ? bounds : result.union(bounds);
            }
        }
        if (result == null) {
            return Optional.empty();
        }
        return Optional.of(new Place(result, components.stream().map(Component::id).toList()));
    }

    private static Place placeOf(Component component, OpenDocument document) {
        Bounds bounds = document.registry().typeOf(component).bounds(component);
        return new Place(bounds, List.of(component.id()));
    }
}
