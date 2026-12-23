package cl.almejo.vsim.ui.problems;

import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.netlist.Net;
import cl.almejo.vsim.core.netlist.NetId;
import cl.almejo.vsim.core.simulation.ConnectivityProblem;
import cl.almejo.vsim.core.simulation.DisplayBusOverride;
import cl.almejo.vsim.core.simulation.InstancePath;
import cl.almejo.vsim.core.simulation.LinkedFileProblem;
import cl.almejo.vsim.core.simulation.GameBoyCartridgeProblem;
import cl.almejo.vsim.core.simulation.GameBoyCoreProblem;
import cl.almejo.vsim.core.simulation.GameBoySoundProblem;
import cl.almejo.vsim.core.simulation.GameBoySystemProblem;
import cl.almejo.vsim.core.simulation.GameBoyVideoProblem;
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

    /** Where a problem is: a place made of parts of the document, or a net of the document's netlist. */
    sealed interface Location permits Place, NetPlace {
    }

    /**
     * A place made of parts of the document.
     *
     * @param bounds the box that holds them (a lone point for a wire's position)
     * @param parts  the ids of the top-level components, or the wire, to select there
     */
    record Place(Bounds bounds, List<ElementId> parts) implements Location {

        Place {
            parts = List.copyOf(parts);
        }
    }

    /** The net the problem is about: the navigator also blinks and selects its wires; the map uses its box. */
    record NetPlace(Net net) implements Location {
    }

    private ProblemLocator() {
    }

    /**
     * The box {@code problem} is in, in {@code document}'s grid; empty when it has no place here (a problem of the
     * document as a whole, a net that is gone and not inside an instance, a net without points).
     */
    public static Optional<Bounds> boundsOf(Problem problem, OpenDocument document) {
        return locate(problem, document).flatMap(location -> switch (location) {
            case Place place -> Optional.of(place.bounds());
            case NetPlace netPlace -> boundsOf(netPlace.net());
        });
    }

    /**
     * Where {@code problem} is in {@code document}: connectivity problems, linked files and machines first (the piece
     * that holds them), then the tunnels of a tunnel problem, then its net, and last the instances that hold what it
     * names inside them. Pure reads. Empty when none of those exists in this document.
     */
    static Optional<Location> locate(Problem problem, OpenDocument document) {
        return switch (problem) {
            case ConnectivityProblem connectivity -> asLocation(connectivityPlace(connectivity, document));
            case LinkedFileProblem linkedFile ->
                    asLocation(componentPlace(new ElementId(linkedFile.elementId()), document));
            case MachineProblem machine -> asLocation(machinePlace(machine, document));
            default -> locateByTunnelsNetOrInstances(problem, document);
        };
    }

    private static Optional<Location> locateByTunnelsNetOrInstances(Problem problem, OpenDocument document) {
        Optional<Place> tunnels = tunnelsPlace(problem, document);
        if (tunnels.isPresent()) {
            return asLocation(tunnels);
        }
        Optional<Net> net = netOf(problem, document);
        if (net.isPresent()) {
            return Optional.of(new NetPlace(net.get()));
        }
        return asLocation(instancesPlace(problem, document));
    }

    private static Optional<Location> asLocation(Optional<Place> place) {
        return place.map(Location.class::cast);
    }

    /** The box of the points of {@code net}; empty when it has none. */
    static Optional<Bounds> boundsOf(Net net) {
        return net.points().stream().map(point -> Bounds.of(point, point)).reduce(Bounds::union);
    }

    /** The net {@code problem} is about when this document's netlist has it (a top-level net). */
    private static Optional<Net> netOf(Problem problem, OpenDocument document) {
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
    private static Optional<Place> connectivityPlace(ConnectivityProblem problem, OpenDocument document) {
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
    private static Optional<Place> machinePlace(MachineProblem problem, OpenDocument document) {
        return ProblemPlaces.focusOf(problem, document.document())
                .map(InstancePath::topLevel)
                .flatMap(id -> componentPlace(new ElementId(id), document));
    }

    /**
     * The tunnels of a tunnel problem that are in the top circuit (the two entradas of a duplicate, the lone salida);
     * empty for other problems and when none of them is here.
     */
    private static Optional<Place> tunnelsPlace(Problem problem, OpenDocument document) {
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
    private static Optional<Place> instancesPlace(Problem problem, OpenDocument document) {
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
            case GameBoyCoreProblem core -> ids.add(core.componentId());
            case GameBoyVideoProblem video -> ids.add(video.componentId());
            case GameBoySystemProblem system -> ids.add(system.componentId());
            case GameBoyCartridgeProblem cartridge -> ids.add(cartridge.componentId());
            case GameBoySoundProblem sound -> ids.add(sound.componentId());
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
        return components.stream()
                .map(component -> document.registry().findTypeOf(component).map(type -> type.bounds(component)))
                .flatMap(Optional::stream)
                .reduce(Bounds::union)
                .map(bounds -> new Place(bounds, components.stream().map(Component::id).toList()));
    }

    private static Place placeOf(Component component, OpenDocument document) {
        Bounds bounds = document.registry().typeOf(component).bounds(component);
        return new Place(bounds, List.of(component.id()));
    }
}
