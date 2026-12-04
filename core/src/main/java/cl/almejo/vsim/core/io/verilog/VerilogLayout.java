package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.document.CircuitDocument;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.ElementId;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.io.importing.ImportNote;
import cl.almejo.vsim.core.library.SubcircuitTypes;
import cl.almejo.vsim.core.io.placement.WireRouter;
import cl.almejo.vsim.core.netlist.PinRef;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

/**
 * Draws an imported module: parts in the columns {@link LayeredPlacement} gives ({@link ColumnsAndRows}), wires
 * routed with the shared
 * {@link WireRouter}, and a tunnel only where a wire would be clearly worse. The goals answer what goes wrong in
 * other Yosys-to-schematic imports we studied (wasted space, tunnels everywhere, net numbers as names):
 * <ul>
 *   <li>Compact: a column is as wide as its widest part (or label); the gap after it is as wide as the vertical
 *   wires in it need once the rows are known (wires that share no row share a track), plus a little air. When that
 *   leaves a wire without a way, the module is laid out again with a track for every signal turning in each gap.</li>
 *   <li>Straight: each part sits at the height that lines its pins up with the pins they connect to (the least
 *   squares under the column's order), so most wires are straight lines.</li>
 *   <li>Readable: wires never run over a part or its label (bodies are reserved on the grid); a signal that feeds
 *   several parts is one trunk with taps (each pin is routed to the nearest point of its net already drawn); a
 *   register's output going back to the logic before it runs below the parts.</li>
 *   <li>Wires, not tunnels: a tunnel pair is used only when the router finds no way, even on a second pass with a
 *   wider search and a third through a few other wires (taken back and routed again), or when the wire would be a
 *   long detour ({@link TunnelRule}). A big module that needs a tunnel is laid out again with a free row more
 *   between its parts. The tunnel is named after the Verilog signal and noted, as information; it never lies over
 *   a wire or a part.</li>
 *   <li>Quick: each wire tries a straight or Z-shaped way first and searches only a box around its pins, so a module
 *   of hundreds of gates takes seconds; the layout checks whether the import was cancelled as it goes.</li>
 *   <li>Bounded: a wire whose search would go over several screens, or look at too many places, gets a tunnel, and
 *   each try has a budget for all its searches, so the import always ends: a 32-bit design in gates (about a
 *   thousand parts) takes seconds instead of more than twenty minutes.</li>
 * </ul>
 */
final class VerilogLayout {

    /** When a routed wire is worse than a tunnel: longer than {@code detourFactor} × its straight distance + slack. */
    record TunnelRule(int detourFactor, int slack) {
        static final TunnelRule DEFAULT = new TunnelRule(3, 40);

        boolean prefersTunnel(int wireLength, int straightDistance) {
            return wireLength > longestWire(straightDistance);
        }

        /** The longest wire worth drawing between two pins {@code straightDistance} apart. */
        int longestWire(int straightDistance) {
            return detourFactor * straightDistance + slack;
        }
    }

    /** The layout's numbers: wires drawn, tunnel names used, the bounding box against the parts' own area. */
    record Statistics(int wires, int tunnels, double areaRatio) {
    }

    /** A text standing where a cell that could not be translated would be, between the parts it connects. */
    record Placeholder(String text, Set<Integer> feeders, Set<Integer> readers) {
        Placeholder {
            feeders = Set.copyOf(feeders);
            readers = Set.copyOf(readers);
        }
    }

    /** The drawn module: the document, each part's and placeholder's element, the numbers and the notes. */
    record Result(CircuitDocument document, List<ElementId> partIds, List<ElementId> placeholderIds,
                  Statistics statistics, List<ImportNote> notes, List<Set<PinRef>> intendedNets) {
        Result {
            partIds = List.copyOf(partIds);
            placeholderIds = List.copyOf(placeholderIds);
            notes = List.copyOf(notes);
            intendedNets = List.copyOf(intendedNets);
        }
    }

    /**
     * A module of at most this many parts whose layout needed a tunnel is laid out again, up to
     * {@value #SMALL_MODULE_RETRIES} times, with the gaps {@value #GAP_STEP} wider each time and the tunnelled signals
     * routed first: at that size a try takes milliseconds, and the small examples need no tunnel at all. A bigger
     * module keeps its tunnels (each try of an 8-bit ALU in gates takes seconds).
     */
    private static final int SMALL_MODULE = 60;
    private static final int SMALL_MODULE_RETRIES = 3;
    private static final int GAP_STEP = 2;
    /** Units outside a wired pin kept for its own net, so other wires cannot close the pin in. */
    private static final int STUB_UNITS = 1;
    /** Layouts tried again, with the nets whose tunnel found no place routed first, before giving up. */
    private static final int SQUEEZED_RETRIES = 2;
    /**
     * A layout with more nets squeezed than this is not tried again: a few nets routed first find room (a module of
     * shifts in gates went from 2 to none), but dozens do not (a 32-bit design in gates went from 27 to 19 in two
     * more tries, two thirds of its import time), most of them pins of a joiner one row apart.
     */
    private static final int MOST_SQUEEZED_TO_RETRY = 4;
    /**
     * Free rows added between the parts of every column when a big module's layout needs a tunnel: its second and
     * last try (an 8-bit ALU in gates went from 5 tunnels to none for a sixth more height, and routes faster).
     */
    private static final int ROOMIER_ROWS = 1;

    private final ComponentTypeRegistry registry;
    private final VerilogNames names;
    private final String module;
    private final TunnelRule tunnelRule;
    private final BooleanSupplier cancelled;

    VerilogLayout(ComponentTypeRegistry registry, VerilogNames names, String module, TunnelRule tunnelRule,
                  BooleanSupplier cancelled) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.names = Objects.requireNonNull(names, "names");
        this.module = Objects.requireNonNull(module, "module");
        this.tunnelRule = Objects.requireNonNull(tunnelRule, "tunnelRule");
        this.cancelled = Objects.requireNonNull(cancelled, "cancelled");
    }

    /** Stops the layout when the import was cancelled. */
    private void checkCancelled() {
        if (cancelled.getAsBoolean()) {
            throw new CancellationException("the Verilog import was cancelled");
        }
    }

    /** The pins a part of {@code typeId} has with {@code parameters}, at rotation 0, from its origin. */
    static List<PinSpec> pinsOf(ComponentTypeRegistry registry, String typeId, Map<String, Object> parameters,
                                String label) {
        ComponentType type = registry.require(typeId);
        Component sample = type.newComponent(new ElementId("sample"), GridPoint.ORIGIN, Rotation.R0, parameters,
                label);
        return registry.typeOf(sample).forComponent(sample).pins();
    }

    /**
     * Lays {@code parts}, joined as {@code signals} say, out with the {@code placeholders}: first with the gaps as
     * narrow as their wires need ({@link Room#PACKED}); when that needs a tunnel, again with a track per signal in
     * every gap and the retries with more room that follow.
     */
    Result layOut(List<VerilogPart> parts, List<BusGlue.Signal> signals, List<Placeholder> placeholders) {
        List<LayoutNode> nodes = nodes(parts, placeholders);
        List<List<Integer>> columns = LayeredPlacement.columns(nodes.stream().map(LayoutNode::role).toList(),
                edges(signals, placeholders, parts.size())).stream()
                .map(column -> (List<Integer>) new ArrayList<>(column)).toList();
        Tries tries = new Tries(nodes, columns, signals);
        Attempt compact = tries.run(Room.PACKED, Set.of());
        if (compact.isClean()) {
            return compact.result(parts.size());
        }
        Attempt attempt = tries.run(Room.A_TRACK_PER_SIGNAL, Set.of());
        attempt = retryWithWiderGaps(tries, attempt);
        attempt = retryWithRoomierRows(tries, attempt);
        attempt = retrySqueezed(tries, attempt);
        return attempt.result(parts.size());
    }

    /** A small module that needed a tunnel, again with wider gaps, its tunnelled signals routed first. */
    private static Attempt retryWithWiderGaps(Tries tries, Attempt first) {
        Attempt attempt = first;
        for (int retry = 1; retry <= SMALL_MODULE_RETRIES && tries.nodes.size() <= SMALL_MODULE
                && !attempt.tunnelled().isEmpty(); retry++) {
            attempt = tries.run(Room.A_TRACK_PER_SIGNAL.withExtraGap(retry * GAP_STEP), attempt.tunnelled().keySet());
        }
        return attempt;
    }

    /** A big module whose first try stopped at its first tunnel, again with a free row more between its parts. */
    private static Attempt retryWithRoomierRows(Tries tries, Attempt attempt) {
        if (!attempt.gaveUp()) {
            return attempt;
        }
        return tries.run(Room.A_TRACK_PER_SIGNAL.withExtraRows(ROOMIER_ROWS), attempt.tunnelled().keySet());
    }

    /** A layout with a few tunnels that found no free place, again with those nets routed first. */
    private static Attempt retrySqueezed(Tries tries, Attempt first) {
        Attempt attempt = first;
        for (int retry = 1; retry <= SQUEEZED_RETRIES && !attempt.squeezed().isEmpty()
                && attempt.squeezed().size() <= MOST_SQUEEZED_TO_RETRY; retry++) {
            attempt = tries.run(attempt.room, attempt.squeezed());
        }
        return attempt;
    }

    /**
     * The tries of one module's layout: the same parts, columns and signals each time; the signals any try before
     * had to tunnel, or squeezed, are routed first in every try after.
     */
    private final class Tries {
        private final List<LayoutNode> nodes;
        private final List<List<Integer>> columns;
        private final List<BusGlue.Signal> signals;
        private final Set<Integer> routedFirst = new LinkedHashSet<>();

        Tries(List<LayoutNode> nodes, List<List<Integer>> columns, List<BusGlue.Signal> signals) {
            this.nodes = nodes;
            this.columns = columns;
            this.signals = signals;
        }

        /** A try with {@code room}, the signals {@code alsoFirst} added to the ones routed first. */
        Attempt run(Room room, Collection<Integer> alsoFirst) {
            routedFirst.addAll(alsoFirst);
            Attempt attempt = new Attempt(nodes, columns, signals, room, routedFirst);
            attempt.run();
            return attempt;
        }
    }


    private List<LayoutNode> nodes(List<VerilogPart> parts, List<Placeholder> placeholders) {
        List<LayoutNode> nodes = new ArrayList<>();
        for (VerilogPart part : parts) {
            String typeId = part.typeId();
            ComponentType type = registry.require(typeId);
            Component sample = type.newComponent(new ElementId("sample"), GridPoint.ORIGIN, Rotation.R0,
                    part.parameters(), part.label());
            Bounds box = registry.typeOf(sample).bounds(sample);
            List<PinSpec> pins = registry.typeOf(sample).forComponent(sample).pins();
            nodes.add(new LayoutNode(Optional.of(part), "", box.width(), box.height(),
                    LayoutNode.labelWidth(part.label()), pins, roleOf(part)));
        }
        for (Placeholder placeholder : placeholders) {
            nodes.add(new LayoutNode(Optional.empty(), placeholder.text(), LayoutNode.labelWidth(placeholder.text()),
                    LayoutNode.LABEL_ROWS, 0, List.of(), LayeredPlacement.Role.OTHER));
        }
        return nodes;
    }
    private static LayeredPlacement.Role roleOf(VerilogPart part) {
        return switch (part.typeId()) {
            case StandardComponentTypes.INPUT_PIN -> LayeredPlacement.Role.INPUT;
            case StandardComponentTypes.OUTPUT_PIN -> LayeredPlacement.Role.OUTPUT;
            case StandardComponentTypes.REGISTER, StandardComponentTypes.FLIP_FLOP_DATA ->
                    LayeredPlacement.Role.SEQUENTIAL;
            case StandardComponentTypes.CONSTANT -> LayeredPlacement.Role.CONSTANT;
            default -> part.typeId().startsWith(SubcircuitTypes.PREFIX) ? LayeredPlacement.Role.SEQUENTIAL
                    : LayeredPlacement.Role.OTHER;
        };
    }

    private static List<LayeredPlacement.Edge> edges(List<BusGlue.Signal> signals, List<Placeholder> placeholders,
                                                     int partCount) {
        Set<LayeredPlacement.Edge> edges = new LinkedHashSet<>();
        for (BusGlue.Signal signal : signals) {
            for (BusGlue.Endpoint consumer : signal.consumers()) {
                edges.add(new LayeredPlacement.Edge(signal.driver().part(), consumer.part()));
            }
        }
        for (int index = 0; index < placeholders.size(); index++) {
            int node = partCount + index;
            placeholders.get(index).feeders().forEach(feeder -> edges.add(new LayeredPlacement.Edge(feeder, node)));
            placeholders.get(index).readers().forEach(reader -> edges.add(new LayeredPlacement.Edge(node, reader)));
        }
        return List.copyOf(edges);
    }

    /** A signal's driver, then its consumers. */
    static List<BusGlue.Endpoint> endpointsOf(BusGlue.Signal signal) {
        List<BusGlue.Endpoint> endpoints = new ArrayList<>();
        endpoints.add(signal.driver());
        endpoints.addAll(signal.consumers());
        return endpoints;
    }


    /**
     * One layout of every part and wire: the parts placed ({@link ColumnsAndRows}), put in the document with their
     * bodies and labels reserved on the grid, then the wires and tunnels ({@link SignalRouting}).
     */
    private final class Attempt {
        private final List<LayoutNode> nodes;
        private final List<BusGlue.Signal> signals;
        /** How much room the gaps and the rows get. */
        private final Room room;
        private final ColumnsAndRows placement;
        private final LayoutDrawing drawing = new LayoutDrawing(registry);
        private final SignalRouting routing;
        private final List<ElementId> ids = new ArrayList<>();
        private final Map<ElementId, Integer> nodeOfId = new HashMap<>();

        Attempt(List<LayoutNode> nodes, List<List<Integer>> columns, List<BusGlue.Signal> signals, Room room,
                Set<Integer> routedFirst) {
            this.nodes = nodes;
            this.signals = signals;
            this.room = room;
            this.placement = new ColumnsAndRows(nodes, columns, signals, room, VerilogLayout.this::checkCancelled);
            // Wires may take back others in a big module, and in a small one's last try only (its tries with wider
            // gaps draw cleaner than wires routed again around others). A big module's first try stops at its first
            // tunnel: a try with a row more between its parts follows, which routes faster and needs fewer tunnels
            // (finishing the first was most of the time of an 8-bit ALU in gates).
            boolean wiresMayTakeBack = nodes.size() > SMALL_MODULE
                    || room.extraGap() >= SMALL_MODULE_RETRIES * GAP_STEP;
            boolean stopsAtTheFirstTunnel = nodes.size() > SMALL_MODULE && room.extraRows() == 0;
            SignalRouting.Rules rules = new SignalRouting.Rules(tunnelRule, routedFirst, wiresMayTakeBack,
                    stopsAtTheFirstTunnel);
            this.routing = new SignalRouting(placement, drawing, rules,
                    ripUp -> new TunnelPlacer(drawing, ripUp, placement, names, module),
                    VerilogLayout.this::checkCancelled);
        }

        void run() {
            placement.place();
            build();
            routing.route();
        }

        /** Whether every wire found its way: no tunnel, none given up on. */
        boolean isClean() {
            return tunnelled().isEmpty() && squeezed().isEmpty() && !gaveUp();
        }

        /** The consumers that got a tunnel, by signal. */
        Map<Integer, List<BusGlue.Endpoint>> tunnelled() {
            return routing.tunnelled();
        }

        /** The nets one of whose tunnels found no free place. */
        Set<Integer> squeezed() {
            return routing.tunnels().squeezed();
        }

        /** Whether this try stopped at its first tunnel. */
        boolean gaveUp() {
            return routing.gaveUp();
        }


        /** Every part and placeholder at its place, its body and label reserved on the grid, its pins on their nets. */
        private void build() {
            for (int node = 0; node < nodes.size(); node++) {
                addToTheDocument(node);
            }
            Map<PinRef, Integer> nets = new HashMap<>();
            for (int signal = 0; signal < signals.size(); signal++) {
                for (BusGlue.Endpoint endpoint : endpointsOf(signals.get(signal))) {
                    nets.put(pinRef(endpoint), signal);
                }
            }
            for (int node = 0; node < nodes.size(); node++) {
                for (int pin = 0; pin < nodes.get(node).pins().size(); pin++) {
                    PinRef reference = new PinRef(ids.get(node), pin);
                    GridPoint point = placement.pinPoint(node, pin);
                    int net = nets.containsKey(reference) ? nets.get(reference) : drawing.newBodyNet();
                    drawing.occupancy().addPoint(point, net);
                    drawing.addPartPoint(point);
                    if (net >= 0) {
                        drawing.fix(point, net);
                    }
                }
            }
            nets.forEach((reference, net) -> reserveStub(nodeOfId.get(reference.componentId()),
                    reference.pinIndex(), net));
        }

        /** Node {@code node}'s part (or placeholder text) in the document, its body and label reserved. */
        private void addToTheDocument(int node) {
            LayoutNode current = nodes.get(node);
            GridPoint position = placement.position(node);
            CircuitDocument document = drawing.document();
            if (current.part().isPresent()) {
                VerilogPart part = current.part().get();
                String typeId = part.typeId();
                Component component = registry.require(typeId).newComponent(document.newComponentId(), position,
                        Rotation.R0, part.parameters(), part.label());
                document.add(component);
                ids.add(component.id());
            } else {
                TextLabel label = new TextLabel(document.newLabelId(), position, current.text());
                document.add(label);
                ids.add(label.id());
            }
            nodeOfId.put(ids.getLast(), node);
            reserve(node, current, position);
        }

        /**
         * The unit just outside a wired pin is kept for its own net: pins one row apart (a splitter's, a joiner's)
         * would otherwise be closed in by the corners of the wires routed before theirs.
         */
        private void reserveStub(int node, int pin, int net) {
            LayoutNode current = nodes.get(node);
            GridPoint offset = current.pins().get(pin).position();
            GridPoint outward = offset.x() == 0 ? new GridPoint(-1, 0)
                    : offset.x() == current.width() ? new GridPoint(1, 0)
                    : offset.y() == 0 ? new GridPoint(0, -1) : new GridPoint(0, 1);
            GridPoint stub = placement.pinPoint(node, pin);
            for (int unit = 1; unit <= STUB_UNITS; unit++) {
                stub = stub.plus(outward);
                if (!drawing.occupancy().admitsPoint(stub, net) || drawing.isPartPoint(stub)) {
                    return;
                }
                drawing.occupancy().addPoint(stub, net);
                drawing.fix(stub, net);
            }
        }

        /** The body (all of its box but its pins) and the label of a part belong to a net of their own. */
        private void reserve(int node, LayoutNode current, GridPoint position) {
            int body = drawing.newBodyNet();
            Set<GridPoint> pins = new HashSet<>();
            for (int pin = 0; pin < current.pins().size(); pin++) {
                pins.add(placement.pinPoint(node, pin));
            }
            for (int x = 0; x <= current.width(); x++) {
                for (int y = 0; y <= current.height(); y++) {
                    GridPoint point = position.translate(x, y);
                    if (!pins.contains(point)) {
                        drawing.occupancy().addPoint(point, body);
                    }
                }
            }
            if (current.labelWidth() > 0) {
                int labelLeft = position.x() + current.width() / 2 - Math.ceilDiv(current.labelWidth(), 2);
                for (int x = labelLeft; x <= labelLeft + current.labelWidth(); x++) {
                    for (int y = 1; y <= LayoutNode.LABEL_ROWS; y++) {
                        drawing.occupancy().addPoint(new GridPoint(x, position.y() - y), body);
                    }
                }
            }
        }

        private PinRef pinRef(BusGlue.Endpoint endpoint) {
            return new PinRef(ids.get(endpoint.part()), nodes.get(endpoint.part()).pinIndex(endpoint.pin()));
        }


        Result result(int partCount) {
            List<Set<PinRef>> intended = signals.stream()
                    .map(signal -> endpointsOf(signal).stream().map(this::pinRef)
                            .collect(Collectors.toSet()))
                    .toList();
            CircuitDocument document = drawing.document();
            document.setName(module);
            Statistics statistics = new Statistics(document.wires().size(), routing.tunnels().tunnelNames().size(),
                    areaRatio(document, registry));
            return new Result(document, ids.subList(0, partCount), ids.subList(partCount, ids.size()), statistics,
                    routing.tunnels().notes(), intended);
        }
    }

    /**
     * The box around every part, label, text and wire, against the area of the parts and texts themselves: how
     * much of the drawing is air.
     */
    static double areaRatio(CircuitDocument document, ComponentTypeRegistry registry) {
        List<Bounds> contents = new ArrayList<>();
        for (Component component : document.components()) {
            contents.add(registry.typeOf(component).bounds(component));
        }
        for (TextLabel label : document.labels()) {
            contents.add(new Bounds(label.position().x(), label.position().y(),
                    LayoutNode.labelWidth(label.text()), LayoutNode.LABEL_ROWS));
        }
        long contentArea = contents.stream().mapToLong(box -> (long) box.width() * box.height()).sum();
        Optional<Bounds> drawing = contents.stream().reduce(Bounds::union);
        for (Component component : document.components()) {
            if (!component.label().isBlank()) {
                Bounds box = registry.typeOf(component).bounds(component);
                drawing = drawing.map(all -> all.union(new Bounds(box.x(), box.y() - LayoutNode.LABEL_ROWS,
                        box.width(), LayoutNode.LABEL_ROWS)));
            }
        }
        for (Wire wire : document.wires()) {
            Bounds line = new Bounds(Math.min(wire.start().x(), wire.end().x()),
                    Math.min(wire.start().y(), wire.end().y()), Math.abs(wire.end().x() - wire.start().x()),
                    Math.abs(wire.end().y() - wire.start().y()));
            drawing = drawing.map(all -> all.union(line));
        }
        if (contentArea == 0 || drawing.isEmpty()) {
            return 0;
        }
        return (double) drawing.get().width() * drawing.get().height() / contentArea;
    }

    /**
     * The room an attempt gives: gaps as narrow as the wires in them need once the rows are known
     * ({@code packedGaps}), or a track for every signal turning in each; plus free columns in every gap and free rows
     * between the parts of a column.
     */
    record Room(boolean packedGaps, int extraGap, int extraRows) {
        static final Room PACKED = new Room(true, 0, 0);
        static final Room A_TRACK_PER_SIGNAL = new Room(false, 0, 0);

        Room withExtraGap(int columns) {
            return new Room(packedGaps, columns, extraRows);
        }

        Room withExtraRows(int rows) {
            return new Room(packedGaps, extraGap, rows);
        }
    }

}
