package cl.almejo.vsim.core.simulation;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.WireLines;
import cl.almejo.vsim.core.library.ComponentDefinition;
import cl.almejo.vsim.core.library.InterfacePins;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.netlist.Net;
import cl.almejo.vsim.core.netlist.Netlist;
import cl.almejo.vsim.core.netlist.NetlistCompiler;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.tunnel.Tunnels;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Checks geometry at every instance level, independently of signal values and simulation state.
 * <p>
 * {@link #problems} uses the canvas rule at every level (the user, 2026-11-04): a loose pin of a part inside a
 * component's body is not a problem, as it would not be one on the canvas, and neither is a loose wire end there. An
 * outer terminal whose interface element reaches nothing inside is ({@link
 * ConnectivityProblem.Cause#UNCONNECTED_INTERFACE}); tunnels and shorts are checked elsewhere, at every level too.
 * {@link #everyLooseEnd} still finds every loose pin and wire end inside the bodies: an update of a definition is
 * judged by the inner connections it would loosen ({@link OutdatedPieceChecks}).
 * <p>
 * One loose wire end is a problem at every level, the circuit included ({@link
 * ConnectivityProblem.Cause#WIRE_AT_PIECE_EDGE}, M6, the user 2026-11-07): a wire that reaches a user component's
 * box from outside, at a point of its edge where no pin is, and touches nothing else there. It is the shape a pin
 * removed by an edit inside the component leaves, found from the circuit itself so it is listed again after
 * reopening. Only user components count (their pins can be removed; a standard part's box need not hold its pins),
 * and the corners do not (a pin is never put on one).
 * <p>
 * A state machine's body is never visited: the simulation runs the machine from its diagram, and its generated body
 * holds only loose interface pins, which are not faults.
 */
public final class ConnectivityChecks {

    // Match the flattener's safety bound; valid definitions form an acyclic graph.
    private static final int MAXIMUM_DEPTH = 32;
    private static final GridPoint LEFT = new GridPoint(-1, 0);
    private static final GridPoint RIGHT = new GridPoint(1, 0);
    private static final GridPoint UP = new GridPoint(0, -1);
    private static final GridPoint DOWN = new GridPoint(0, 1);

    private ConnectivityChecks() {
    }

    /**
     * The problems the editor shows: one per outer terminal whose interface element is unconnected inside, at any
     * depth, and one per wire end left at a user component's edge where no pin is; a fresh immutable list. Definitions
     * are compiled once and reported separately per instance.
     */
    public static List<ConnectivityProblem> problems(CircuitDocument document, ComponentTypeRegistry registry) {
        return check(document, registry, false);
    }

    /**
     * {@link #problems} plus every loose pin of a part and every loose wire end inside a component's body ({@link
     * ConnectivityProblem.Cause#INNER_PIN}, {@link ConnectivityProblem.Cause#LOOSE_WIRE_END}): not shown as problems,
     * but they tell whether updating a definition would loosen connections that were made.
     */
    public static List<ConnectivityProblem> everyLooseEnd(CircuitDocument document, ComponentTypeRegistry registry) {
        return check(document, registry, true);
    }

    private static List<ConnectivityProblem> check(CircuitDocument document, ComponentTypeRegistry registry,
                                                   boolean innerEnds) {
        Objects.requireNonNull(document, "document");
        Objects.requireNonNull(registry, "registry");
        Check check = new Check(registry, innerEnds);
        check.visit(document, "", 0);
        return List.copyOf(check.problems);
    }

    private record Level(CircuitDocument document, Netlist netlist, Netlist asDrawn) {
    }

    /** A wire end at the edge of piece {@code piece} where no pin is. */
    private record EdgeWire(String piece, GridPoint end) {
    }

    /** A single traversal's compiled definitions and collected instance-specific diagnostics. */
    private static final class Check {
        private final ComponentTypeRegistry registry;
        private final NetlistCompiler compiler;
        private final Map<ComponentDefinition, Level> bodies = new IdentityHashMap<>();
        /** The wire ends at a user component's edge of each level, found once per body however often it is used. */
        private final Map<Level, List<EdgeWire>> edgeWires = new IdentityHashMap<>();
        private final List<ConnectivityProblem> problems = new ArrayList<>();
        /** Whether loose pins and wire ends inside the bodies are collected too ({@link #everyLooseEnd}). */
        private final boolean innerEnds;

        Check(ComponentTypeRegistry registry, boolean innerEnds) {
            this.registry = registry;
            this.innerEnds = innerEnds;
            this.compiler = new NetlistCompiler(registry);
        }

        private void visit(CircuitDocument document, String prefix, int depth) {
            visit(compileLevel(document), prefix, depth);
        }

        private void visit(Level level, String prefix, int depth) {
            if (depth > MAXIMUM_DEPTH) {
                throw new IllegalStateException("sub-circuits nest more than " + MAXIMUM_DEPTH + " levels");
            }
            Set<GridPoint> pinPositions = new HashSet<>();
            for (Component component : level.document().components()) {
                ComponentType type = registry.typeOf(component);
                if (innerEnds) {
                    checkPins(level, component, type, prefix, pinPositions);
                }
                // A state machine runs natively from its diagram: its body is only its pins, nothing to check.
                SubcircuitTypes.definitionOf(type).filter(definition -> !definition.isMachine())
                        .ifPresent(definition -> {
                    Level body = bodies.computeIfAbsent(definition, this::compileBody);
                    checkInterface(body, definition, component, type, prefix);
                    visit(body, prefix + component.id().value() + InstancePath.SEPARATOR, depth + 1);
                });
            }
            // The circuit itself is the user's work in progress: its loose wire ends are not faults, only those
            // inside a component's body are.
            if (innerEnds && !prefix.isEmpty()) {
                checkWireEnds(level, prefix, pinPositions);
            }
            if (!innerEnds) {
                for (EdgeWire edge : edgeWires.computeIfAbsent(level, this::findEdgeWires)) {
                    String elementId = prefix + edge.piece();
                    problems.add(new ConnectivityProblem(ConnectivityProblem.EDGE_WIRE_PREFIX + elementId + ":"
                            + edge.end().x() + "," + edge.end().y(), elementId, -1, edge.end(),
                            ConnectivityProblem.Cause.WIRE_AT_PIECE_EDGE));
                }
            }
        }

        /**
         * The wire ends of {@code level} that reach a user component's box from outside, straight into a point of its
         * edge that is no corner and holds no pin, touching no other wire there: the piece's id and the end.
         */
        private List<EdgeWire> findEdgeWires(Level level) {
            List<Component> pieces = level.document().components().stream()
                    .filter(component -> SubcircuitTypes.definitionOf(registry.typeOf(component)).isPresent())
                    .toList();
            if (pieces.isEmpty() || level.document().wires().isEmpty()) {
                return List.of();
            }
            Set<GridPoint> pinPositions = new HashSet<>();
            for (Component component : level.document().components()) {
                ComponentType type = registry.typeOf(component);
                for (int pinIndex = 0; pinIndex < type.pinCount(); pinIndex++) {
                    pinPositions.add(type.pinLocation(component, pinIndex));
                }
            }
            Map<GridPoint, Set<GridPoint>> directions = wireDirections(level.document().wires());
            List<EdgeWire> found = new ArrayList<>();
            Set<GridPoint> checked = new HashSet<>();
            for (Wire wire : level.document().wires()) {
                for (GridPoint end : List.of(wire.start(), wire.end())) {
                    Set<GridPoint> ways = directions.get(end);
                    if (!checked.add(end) || pinPositions.contains(end) || ways.size() != 1) {
                        continue;
                    }
                    GridPoint outward = ways.iterator().next();
                    for (Component piece : pieces) {
                        if (entersEdge(registry.typeOf(piece).bounds(piece), end, outward)) {
                            found.add(new EdgeWire(piece.id().value(), end));
                        }
                    }
                }
            }
            return List.copyOf(found);
        }

        /**
         * True when {@code end}, with its wire going away in direction {@code outward}, is a point of an edge of
         * {@code box} (corners excluded) and the wire leaves that edge straight outwards.
         */
        private static boolean entersEdge(Bounds box, GridPoint end, GridPoint outward) {
            boolean betweenTopAndBottom = end.y() > box.y() && end.y() < box.maximumY();
            boolean betweenLeftAndRight = end.x() > box.x() && end.x() < box.maximumX();
            return betweenTopAndBottom && end.x() == box.x() && outward.equals(LEFT)
                    || betweenTopAndBottom && end.x() == box.maximumX() && outward.equals(RIGHT)
                    || betweenLeftAndRight && end.y() == box.y() && outward.equals(UP)
                    || betweenLeftAndRight && end.y() == box.maximumY() && outward.equals(DOWN);
        }

        private Level compileBody(ComponentDefinition definition) {
            return compileLevel(definition.bodyDocument());
        }

        private Level compileLevel(CircuitDocument document) {
            Netlist netlist = compiler.compile(document);
            boolean hasTunnels = document.components().stream()
                    .anyMatch(component -> Tunnels.isTunnel(component.typeId()));
            return new Level(document, netlist, hasTunnels ? compiler.compileAsDrawn(document) : netlist);
        }

        private void checkPins(Level level, Component component, ComponentType type, String prefix,
                               Set<GridPoint> pinPositions) {
            for (int pinIndex = 0; pinIndex < type.pinCount(); pinIndex++) {
                GridPoint position = type.pinLocation(component, pinIndex);
                pinPositions.add(position);
                // Open terminals on the canvas and a definition's interface are not faults inside its body.
                if (prefix.isEmpty() || InterfacePins.isInterface(type.id())) {
                    continue;
                }
                PinRef reference = new PinRef(component.id(), pinIndex);
                Optional<Net> net = level.netlist().netForPin(reference);
                Optional<Net> physical = Tunnels.isTunnel(type.id()) ? level.asDrawn().netForPin(reference) : net;
                // Interface pins and tunnel links are real peers in the local netlist. Merely touching a wire is not.
                // A tunnel's own pin must reach something on its drawn side, not just a namesake tunnel.
                if (physical.isEmpty() || physical.get().pins().size() < 2) {
                    String netId = net.map(found -> found.id().value()).orElse(component.id().value());
                    problems.add(new ConnectivityProblem(prefix + netId, prefix + component.id().value(),
                            pinIndex, position));
                }
            }
        }

        /**
         * A terminal of {@code component} whose interface element ({@code input-pin} / {@code output-pin}) touches
         * nothing inside the body leads nowhere: the outer terminal is marked, on the piece itself. The element is
         * not a fault inside the body, and a terminal left free outside is not one either.
         */
        private void checkInterface(Level body, ComponentDefinition definition, Component component,
                                    ComponentType type, String prefix) {
            for (int pinIndex = 0; pinIndex < definition.pinout().size() && pinIndex < type.pinCount(); pinIndex++) {
                PinRef element = new PinRef(definition.pinout().get(pinIndex).source(), 0);
                Optional<Net> net = body.netlist().netForPin(element);
                if (net.isEmpty() || net.get().pins().size() < 2) {
                    problems.add(new ConnectivityProblem(
                            prefix + net.map(found -> found.id().value()).orElse(element.componentId().value()),
                            prefix + component.id().value(), pinIndex, type.pinLocation(component, pinIndex),
                            ConnectivityProblem.Cause.UNCONNECTED_INTERFACE));
                }
            }
        }

        private void checkWireEnds(Level level, String prefix, Set<GridPoint> pinPositions) {
            Set<GridPoint> checked = new LinkedHashSet<>();
            Map<GridPoint, Set<GridPoint>> directions = wireDirections(level.document().wires());
            for (Wire wire : level.document().wires()) {
                for (GridPoint endpoint : List.of(wire.start(), wire.end())) {
                    if (!checked.add(endpoint) || pinPositions.contains(endpoint)
                            || directions.get(endpoint).size() > 1) {
                        continue;
                    }
                    String netId = level.netlist().netForWire(wire.id())
                            .map(net -> net.id().value()).orElse(wire.id().value());
                    problems.add(new ConnectivityProblem(prefix + netId, prefix + wire.id().value(), -1, endpoint));
                }
            }
        }

        /** Distinct rays distinguish a real corner/junction from overlapping wires ending on the same side. */
        private Map<GridPoint, Set<GridPoint>> wireDirections(List<Wire> wires) {
            Map<GridPoint, Set<GridPoint>> directions = new HashMap<>();
            WireLines wireLines = new WireLines();
            for (Wire wire : wires) {
                for (GridPoint point : List.of(wire.start(), wire.end())) {
                    directions.computeIfAbsent(point, unused -> new HashSet<>());
                    wireLines.add(point);
                }
            }
            for (Wire wire : wires) {
                for (GridPoint point : wireLines.pointsOn(wire)) {
                    addDirection(directions.get(point), point, wire.start());
                    addDirection(directions.get(point), point, wire.end());
                }
            }
            return directions;
        }

        private void addDirection(Set<GridPoint> directions, GridPoint from, GridPoint to) {
            if (!from.equals(to)) {
                directions.add(new GridPoint(Integer.compare(to.x(), from.x()), Integer.compare(to.y(), from.y())));
            }
        }
    }
}
