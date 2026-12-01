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
import cl.almejo.vsim.core.io.placement.GridOccupancy;
import cl.almejo.vsim.core.io.placement.WireRouter;
import cl.almejo.vsim.core.netlist.PinRef;
import cl.almejo.vsim.core.tunnel.TunnelKind;
import cl.almejo.vsim.core.tunnel.Tunnels;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Draws an imported module: parts in the columns {@link LayeredPlacement} gives, wires routed with the shared
 * {@link WireRouter}, and a tunnel only where a wire would be clearly worse. The goals come from what was wrong with
 * the only other Yosys-to-schematic import a professor showed us (wasted space, tunnels everywhere, net numbers as
 * names):
 * <ul>
 *   <li>Compact: a column is as wide as its widest part (or label); the gap after it is as wide as the signals that
 *   turn in it need, one track each, plus a little air.</li>
 *   <li>Straight: each part sits at the height that lines its pins up with the pins they connect to (the least
 *   squares under the column's order), so most wires are straight lines.</li>
 *   <li>Readable: wires never run over a part or its label (bodies are reserved on the grid); a signal that feeds
 *   several parts is one trunk with taps (each pin is routed to the nearest point of its net already drawn); a
 *   register's output going back to the logic before it runs below the parts.</li>
 *   <li>Wires, not tunnels: a tunnel pair is used only when the router finds no way, even after the gaps are widened
 *   ({@value #RETRIES} times), or when the wire would be a long detour ({@link TunnelRule}). The tunnel is named
 *   after the Verilog signal and noted, as information.</li>
 * </ul>
 */
final class VerilogLayout {

    /** When a routed wire is worse than a tunnel: longer than {@code detourFactor} × its straight distance + slack. */
    record TunnelRule(int detourFactor, int slack) {
        static final TunnelRule DEFAULT = new TunnelRule(3, 40);

        boolean prefersTunnel(int wireLength, int straightDistance) {
            return wireLength > detourFactor * straightDistance + slack;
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

    /** Free columns of air in every gap, besides one track per signal crossing it. */
    private static final int GAP_AIR = 3;
    /** Free rows between two parts of a column. */
    private static final int ROW_GAP = 2;
    /** More free rows under a part whose bottom pins are wired, or over one whose top pins are. */
    private static final int EDGE_PIN_ROOM = 2;
    /**
     * How many times the layout is tried again when some pin had no way: the gaps {@value #GAP_STEP} wider each time,
     * and the signals that failed routed first.
     */
    private static final int RETRIES = 3;
    private static final int GAP_STEP = 2;
    /** Rows a part's label takes above it (VSim draws it there, centred). */
    private static final int LABEL_ROWS = 2;
    /** The label font as core estimates it: about 5 px a character, a unit is 8 px (as the Logisim import). */
    private static final int CHARACTER_EIGHTHS = 5;
    private static final int EIGHTHS = 8;
    /** Rows of air between the lowest part and a feedback wire running below. */
    private static final int FEEDBACK_DROP = 2;
    /** How far from its pin a tunnel's tag is looked for, in units. */
    private static final int TUNNEL_SEARCH = 12;
    /** Rounds of the up and down sweeps that line the parts up. */
    private static final int ALIGNING_ROUNDS = 6;

    private final ComponentTypeRegistry registry;
    private final VerilogNames names;
    private final String module;
    private final TunnelRule tunnelRule;

    VerilogLayout(ComponentTypeRegistry registry, VerilogNames names, String module, TunnelRule tunnelRule) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.names = Objects.requireNonNull(names, "names");
        this.module = Objects.requireNonNull(module, "module");
        this.tunnelRule = Objects.requireNonNull(tunnelRule, "tunnelRule");
    }

    /** The pins a part of {@code typeId} has with {@code parameters}, at rotation 0, from its origin. */
    static List<PinSpec> pinsOf(ComponentTypeRegistry registry, String typeId, Map<String, Object> parameters,
                                String label) {
        ComponentType type = registry.require(typeId);
        Component sample = type.newComponent(new ElementId("sample"), GridPoint.ORIGIN, Rotation.R0, parameters,
                label);
        return registry.typeOf(sample).forComponent(sample).pins();
    }

    /** Lays {@code parts}, joined as {@code signals} say, out with the {@code placeholders}. */
    Result layOut(List<VerilogPart> parts, List<BusGlue.Signal> signals, List<Placeholder> placeholders) {
        List<Node> nodes = nodes(parts, placeholders);
        List<List<Integer>> columns = LayeredPlacement.columns(nodes.stream().map(Node::role).toList(),
                edges(signals, placeholders, parts.size()));
        Set<Integer> routedFirst = new LinkedHashSet<>();
        Attempt attempt = null;
        for (int retry = 0; retry <= RETRIES; retry++) {
            attempt = new Attempt(nodes, columns, signals, retry * GAP_STEP, retry == RETRIES, routedFirst);
            attempt.run();
            if (attempt.unrouted.isEmpty()) {
                break;
            }
            routedFirst.addAll(attempt.unrouted);
        }
        return attempt.result(parts.size());
    }

    // --- the parts as boxes ---

    /** A part (or a placeholder text) as the layout sees it: its box, label width, pins and role. */
    private record Node(Optional<VerilogPart> part, String text, int width, int height, int labelWidth,
                        List<PinSpec> pins, LayeredPlacement.Role role) {

        /** The columns it takes: its body, or its label when wider. */
        int footprint() {
            return Math.max(width, labelWidth);
        }

        /** Rows above its body that its label takes. */
        int labelRows() {
            return labelWidth > 0 ? LABEL_ROWS : 0;
        }

        int pinIndex(String name) {
            for (int index = 0; index < pins.size(); index++) {
                if (pins.get(index).name().equals(name)) {
                    return index;
                }
            }
            throw new IllegalArgumentException("no pin " + name);
        }

        boolean isOnSide(PinSpec pin) {
            return pin.position().x() == 0 || pin.position().x() == width;
        }
    }

    private List<Node> nodes(List<VerilogPart> parts, List<Placeholder> placeholders) {
        List<Node> nodes = new ArrayList<>();
        for (VerilogPart part : parts) {
            String typeId = part.typeId();
            ComponentType type = registry.require(typeId);
            Component sample = type.newComponent(new ElementId("sample"), GridPoint.ORIGIN, Rotation.R0,
                    part.parameters(), part.label());
            Bounds box = registry.typeOf(sample).bounds(sample);
            List<PinSpec> pins = registry.typeOf(sample).forComponent(sample).pins();
            nodes.add(new Node(Optional.of(part), "", box.width(), box.height(), labelWidth(part.label()), pins,
                    roleOf(part)));
        }
        for (Placeholder placeholder : placeholders) {
            nodes.add(new Node(Optional.empty(), placeholder.text(), labelWidth(placeholder.text()), LABEL_ROWS, 0,
                    List.of(), LayeredPlacement.Role.OTHER));
        }
        return nodes;
    }

    private static int labelWidth(String text) {
        return text.isBlank() ? 0 : Math.ceilDiv(text.length() * CHARACTER_EIGHTHS, EIGHTHS);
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

    // --- one try at a given gap width ---

    /** One layout of every part and wire, with the gaps {@code extraGap} wider than they need. */
    private final class Attempt {
        private final List<Node> nodes;
        private final List<List<Integer>> columns;
        private final List<BusGlue.Signal> signals;
        private final int extraGap;
        private final boolean last;
        private final CircuitDocument document = new CircuitDocument();
        private final GridOccupancy occupancy = new GridOccupancy();
        private final WireRouter router = new WireRouter(occupancy);
        private final int[] columnOf;
        private final int[] left;
        private final int[] top;
        private final List<ElementId> ids = new ArrayList<>();
        private final List<ImportNote> notes = new ArrayList<>();
        private final Set<String> tunnelNames = new LinkedHashSet<>();
        private final Set<GridPoint> partPoints = new HashSet<>();
        private final Set<Integer> routedFirst;
        /** The signals with a pin the router found no way for (tunnelled on the last try only). */
        private final Set<Integer> unrouted = new LinkedHashSet<>();
        private int nextBodyNet = -1;

        Attempt(List<Node> nodes, List<List<Integer>> columns, List<BusGlue.Signal> signals, int extraGap,
                boolean last, Set<Integer> routedFirst) {
            this.routedFirst = routedFirst;
            this.nodes = nodes;
            this.columns = columns;
            this.signals = signals;
            this.extraGap = extraGap;
            this.last = last;
            this.columnOf = new int[nodes.size()];
            this.left = new int[nodes.size()];
            this.top = new int[nodes.size()];
            for (int column = 0; column < columns.size(); column++) {
                for (int node : columns.get(column)) {
                    columnOf[node] = column;
                }
            }
        }

        void run() {
            placeColumns();
            rowsOf();
            build();
            route();
        }

        // --- columns and rows ---

        /** Each column's left edge: the one before, its width and a gap with a track per signal crossing it. */
        private void placeColumns() {
            int[] crossings = crossings();
            int x = 0;
            for (int column = 0; column < columns.size(); column++) {
                int width = columns.get(column).stream().mapToInt(node -> nodes.get(node).footprint()).max()
                        .orElse(0);
                for (int node : columns.get(column)) {
                    left[node] = x + offsetInColumn(nodes.get(node), width, column);
                }
                x += width + GAP_AIR + extraGap + crossings[column];
            }
        }

        /**
         * Where a part sits across its column: the inputs flush right (their pins in a line), the rest flush left;
         * a label wider than its part pushes the part right by half the difference.
         */
        private int offsetInColumn(Node node, int columnWidth, int column) {
            int labelOverhang = Math.ceilDiv(Math.max(0, node.labelWidth() - node.width()), 2);
            if (column == 0 && node.role() == LayeredPlacement.Role.INPUT) {
                return columnWidth - node.width() - (node.footprint() - node.width() - labelOverhang);
            }
            return labelOverhang;
        }

        /**
         * For each gap (after each column), how many vertical tracks it may need: a signal turns up or down in the
         * gap right after its driver and in the gap right before each part it feeds; where it only passes it runs
         * straight along a row and needs no track.
         */
        private int[] crossings() {
            int[] crossings = new int[columns.size()];
            for (BusGlue.Signal signal : signals) {
                Set<Integer> gaps = new HashSet<>();
                int driverColumn = columnOf[signal.driver().part()];
                gaps.add(driverColumn);
                for (BusGlue.Endpoint consumer : signal.consumers()) {
                    int consumerColumn = columnOf[consumer.part()];
                    if (consumerColumn > 0) {
                        gaps.add(consumerColumn - 1);
                    }
                }
                gaps.forEach(gap -> crossings[gap]++);
            }
            return crossings;
        }

        /**
         * The rows: sweeps right and left that move each part to the height lining its side pins up with the pins
         * they connect to on one side, keeping the column's order and gaps ({@link #settle}); a last sweep to the
         * right, so the data flow wins. The first sweep stacks each column from the top.
         */
        private void rowsOf() {
            for (int round = 0; round < ALIGNING_ROUNDS; round++) {
                sweep(true);
                sweep(false);
            }
            sweep(true);
            int highest = IntStream.range(0, nodes.size()).map(node -> top[node] - nodes.get(node).labelRows())
                    .min().orElse(0);
            for (int node = 0; node < nodes.size(); node++) {
                top[node] -= highest;
            }
        }

        private void sweep(boolean rightwards) {
            for (int step = 0; step < columns.size(); step++) {
                int column = rightwards ? step : columns.size() - 1 - step;
                settle(columns.get(column), rightwards);
            }
        }

        /**
         * Moves the parts of {@code column} as near as the order and the gaps allow to their wished heights (the
         * mean of what lines up each side pin with its partners on the left, or the right): the least squares under
         * «each part at least its gap below the one above», solved by pooling adjacent violators.
         */
        private void settle(List<Integer> column, boolean fromTheLeft) {
            int count = column.size();
            double[] wished = new double[count];
            int[] offsets = new int[count];
            for (int position = 0; position < count; position++) {
                int node = column.get(position);
                if (position > 0) {
                    Node above = nodes.get(column.get(position - 1));
                    offsets[position] = offsets[position - 1] + above.height() + spacing(above, nodes.get(node));
                }
                wished[position] = wishedTop(node, fromTheLeft).orElse((double) top[node]) - offsets[position];
            }
            double[] pooled = pooledNonDecreasing(wished);
            for (int position = 0; position < count; position++) {
                top[column.get(position)] = (int) Math.round(pooled[position]) + offsets[position];
            }
        }

        /** The rows between two parts of a column, the lower one's label included. */
        private int spacing(Node above, Node below) {
            int room = ROW_GAP + below.labelRows();
            if (hasWiredEdgePin(above, false) || hasWiredEdgePin(below, true)) {
                room += EDGE_PIN_ROOM;
            }
            return room;
        }

        private boolean hasWiredEdgePin(Node node, boolean topEdge) {
            return node.pins().stream().anyMatch(pin -> pin.position().y() == (topEdge ? 0 : node.height())
                    && !node.isOnSide(pin));
        }

        /** The top that lines {@code node}'s side pins up with their partners on one side; empty with none. */
        private Optional<Double> wishedTop(int node, boolean fromTheLeft) {
            double sum = 0;
            int count = 0;
            for (BusGlue.Signal signal : signals) {
                List<BusGlue.Endpoint> endpoints = new ArrayList<>(signal.consumers());
                endpoints.add(signal.driver());
                for (BusGlue.Endpoint own : endpoints) {
                    if (own.part() != node) {
                        continue;
                    }
                    PinSpec ownPin = pin(own);
                    if (!nodes.get(node).isOnSide(ownPin)) {
                        continue;
                    }
                    for (BusGlue.Endpoint other : endpoints) {
                        int otherColumn = columnOf[other.part()];
                        boolean onSide = fromTheLeft ? otherColumn < columnOf[node] : otherColumn > columnOf[node];
                        if (other.part() != node && onSide) {
                            sum += rowToMeet(other) - ownPin.position().y();
                            count++;
                        }
                    }
                }
            }
            return count == 0 ? Optional.empty() : Optional.of(sum / count);
        }

        /**
         * The row a wire meets {@code endpoint} along: its own row for a pin on the left or right side; just below a
         * pin on the bottom edge (a clock comes along under the register), just above one on the top edge.
         */
        private int rowToMeet(BusGlue.Endpoint endpoint) {
            Node node = nodes.get(endpoint.part());
            PinSpec pin = pin(endpoint);
            int row = top[endpoint.part()] + pin.position().y();
            if (node.isOnSide(pin)) {
                return row;
            }
            return pin.position().y() == 0 ? row - 1 : row + 1;
        }

        private PinSpec pin(BusGlue.Endpoint endpoint) {
            Node node = nodes.get(endpoint.part());
            return node.pins().get(node.pinIndex(endpoint.pin()));
        }

        // --- the document ---

        /** Every part and placeholder at its place, its body and label reserved on the grid, its pins on their nets. */
        private void build() {
            for (int node = 0; node < nodes.size(); node++) {
                Node current = nodes.get(node);
                GridPoint position = new GridPoint(left[node], top[node]);
                if (current.part().isPresent()) {
                    VerilogPart part = current.part().get();
                    String typeId = part.typeId();
                    Component component = registry.require(typeId).newComponent(document.newComponentId(),
                            position, Rotation.R0, part.parameters(), part.label());
                    document.add(component);
                    ids.add(component.id());
                } else {
                    TextLabel label = new TextLabel(document.newLabelId(), position, current.text());
                    document.add(label);
                    ids.add(label.id());
                }
                reserve(node, current, position);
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
                    GridPoint point = pinPoint(node, pin);
                    int net = nets.getOrDefault(reference, nextBodyNet--);
                    occupancy.addPoint(point, net);
                    partPoints.add(point);
                }
            }
            nets.forEach((reference, net) -> reserveStub(ids.indexOf(reference.componentId()),
                    reference.pinIndex(), net));
        }

        /**
         * The unit just outside a wired pin is kept for its own net: pins one row apart (a splitter's, a joiner's)
         * would otherwise be closed in by the corners of the wires routed before theirs.
         */
        private void reserveStub(int node, int pin, int net) {
            Node current = nodes.get(node);
            GridPoint offset = current.pins().get(pin).position();
            GridPoint outward = offset.x() == 0 ? new GridPoint(-1, 0)
                    : offset.x() == current.width() ? new GridPoint(1, 0)
                    : offset.y() == 0 ? new GridPoint(0, -1) : new GridPoint(0, 1);
            GridPoint stub = pinPoint(node, pin).plus(outward);
            if (occupancy.admitsPoint(stub, net) && !partPoints.contains(stub)) {
                occupancy.addPoint(stub, net);
            }
        }

        /** The body (all of its box but its pins) and the label of a part belong to a net of their own. */
        private void reserve(int node, Node current, GridPoint position) {
            int body = nextBodyNet--;
            Set<GridPoint> pins = new HashSet<>();
            for (int pin = 0; pin < current.pins().size(); pin++) {
                pins.add(pinPoint(node, pin));
            }
            for (int x = 0; x <= current.width(); x++) {
                for (int y = 0; y <= current.height(); y++) {
                    GridPoint point = position.translate(x, y);
                    if (!pins.contains(point)) {
                        occupancy.addPoint(point, body);
                    }
                }
            }
            if (current.labelWidth() > 0) {
                int labelLeft = position.x() + current.width() / 2 - Math.ceilDiv(current.labelWidth(), 2);
                for (int x = labelLeft; x <= labelLeft + current.labelWidth(); x++) {
                    for (int y = 1; y <= LABEL_ROWS; y++) {
                        occupancy.addPoint(new GridPoint(x, position.y() - y), body);
                    }
                }
            }
        }

        private GridPoint pinPoint(int node, int pin) {
            return new GridPoint(left[node], top[node]).plus(nodes.get(node).pins().get(pin).position());
        }

        private GridPoint pinPoint(BusGlue.Endpoint endpoint) {
            return pinPoint(endpoint.part(), nodes.get(endpoint.part()).pinIndex(endpoint.pin()));
        }

        private PinRef pinRef(BusGlue.Endpoint endpoint) {
            return new PinRef(ids.get(endpoint.part()), nodes.get(endpoint.part()).pinIndex(endpoint.pin()));
        }

        private List<BusGlue.Endpoint> endpointsOf(BusGlue.Signal signal) {
            List<BusGlue.Endpoint> endpoints = new ArrayList<>();
            endpoints.add(signal.driver());
            endpoints.addAll(signal.consumers());
            return endpoints;
        }

        // --- wires ---

        /**
         * The signals a try before found no way for first, then the ones going right, the shortest first; then the
         * ones going back (a register's output to the logic before it). Each consumer is routed to the nearest point
         * its net already has.
         */
        private void route() {
            List<Integer> order = new ArrayList<>();
            for (int signal = 0; signal < signals.size(); signal++) {
                order.add(signal);
            }
            order.sort(Comparator.comparing((Integer signal) -> !routedFirst.contains(signal))
                    .thenComparing(signal -> goesBack(signals.get(signal)))
                    .thenComparingInt(signal -> span(signals.get(signal))));
            for (int signal : order) {
                routeSignal(signal);
            }
        }

        private boolean goesBack(BusGlue.Signal signal) {
            int driverX = pinPoint(signal.driver()).x();
            return signal.consumers().stream().anyMatch(consumer -> pinPoint(consumer).x() <= driverX);
        }

        private int span(BusGlue.Signal signal) {
            GridPoint driver = pinPoint(signal.driver());
            return signal.consumers().stream().mapToInt(consumer -> distance(driver, pinPoint(consumer))).max()
                    .orElse(0);
        }

        private void routeSignal(int net) {
            BusGlue.Signal signal = signals.get(net);
            GridPoint driver = pinPoint(signal.driver());
            occupancy.anchor(driver, net);
            List<BusGlue.Endpoint> consumers = new ArrayList<>(signal.consumers());
            consumers.sort(Comparator.comparingInt(consumer -> distance(driver, pinPoint(consumer))));
            List<BusGlue.Endpoint> tunnelled = new ArrayList<>();
            for (BusGlue.Endpoint consumer : consumers) {
                GridPoint point = pinPoint(consumer);
                Optional<List<GridPoint>> path = pathFor(point, driver, net);
                if (path.isPresent() && !tunnelRule.prefersTunnel(length(path.get()), distance(driver, point))) {
                    addPath(path.get(), net);
                } else if (path.isEmpty() && !last) {
                    unrouted.add(net);
                } else {
                    tunnelled.add(consumer);
                }
            }
            if (!tunnelled.isEmpty()) {
                tunnel(net, signal, tunnelled);
            }
        }

        /** A way from {@code point} to its net: below the parts when it goes back, else the router's. */
        private Optional<List<GridPoint>> pathFor(GridPoint point, GridPoint driver, int net) {
            if (point.x() <= driver.x()) {
                Optional<List<GridPoint>> below = feedbackPath(point, driver, net);
                if (below.isPresent()) {
                    return below;
                }
            }
            return router.route(point, net, candidate -> occupancy.isAnchored(candidate, net));
        }

        /**
         * A wire from a pin left of its driver back to it, under the parts: right out of the driver, down below
         * everything between them, left, up to the pin's row and right into the pin. Tried with the first free
         * columns next to each pin and the first free row below; empty when the pins are not on the sides that
         * allows or no such way is free.
         */
        private Optional<List<GridPoint>> feedbackPath(GridPoint consumer, GridPoint driver, int net) {
            int bottom = lowestPartRow(consumer.x(), driver.x()) + FEEDBACK_DROP;
            for (int drop = 0; drop <= TUNNEL_SEARCH; drop++) {
                for (int out = 1; out <= TUNNEL_SEARCH; out++) {
                    for (int in = 1; in <= TUNNEL_SEARCH; in++) {
                        List<GridPoint> corners = List.of(consumer, consumer.translate(-in, 0),
                                new GridPoint(consumer.x() - in, bottom + drop),
                                new GridPoint(driver.x() + out, bottom + drop), driver.translate(out, 0), driver);
                        if (isFree(corners, net)) {
                            return Optional.of(corners);
                        }
                    }
                }
            }
            return Optional.empty();
        }

        private int lowestPartRow(int fromX, int toX) {
            int lowest = 0;
            for (int node = 0; node < nodes.size(); node++) {
                int right = left[node] + nodes.get(node).footprint();
                if (right >= fromX && left[node] <= toX) {
                    lowest = Math.max(lowest, top[node] + nodes.get(node).height());
                }
            }
            return lowest;
        }

        /** Whether a wire along {@code corners} may be drawn for {@code net}. */
        private boolean isFree(List<GridPoint> corners, int net) {
            for (int index = 1; index < corners.size(); index++) {
                GridPoint from = corners.get(index - 1);
                GridPoint to = corners.get(index);
                boolean horizontal = from.y() == to.y();
                for (GridPoint point : GridOccupancy.pointsOf(from, to)) {
                    boolean end = point.equals(from) || point.equals(to);
                    boolean ownPin = point.equals(corners.getFirst()) || point.equals(corners.getLast());
                    if (ownPin) {
                        continue;
                    }
                    if (end ? !occupancy.admitsPoint(point, net) || partPoints.contains(point)
                            : !occupancy.admitsPassage(point, net, horizontal)) {
                        return false;
                    }
                }
            }
            return true;
        }

        private void addPath(List<GridPoint> corners, int net) {
            for (int index = 1; index < corners.size(); index++) {
                if (corners.get(index - 1).equals(corners.get(index))) {
                    continue;
                }
                document.add(new Wire(document.newWireId(), corners.get(index - 1), corners.get(index)));
                occupancy.addAnchoredWire(corners.get(index - 1), corners.get(index), net);
            }
        }

        // --- tunnels ---

        /**
         * The signal's {@code consumers} joined by a tunnel named after it: one entrada near the driver, one salida
         * near each consumer, each with a short wire.
         */
        private void tunnel(int net, BusGlue.Signal signal, List<BusGlue.Endpoint> consumers) {
            String name = tunnelName(signal);
            int color = Tunnels.freeColor(document);
            Map<String, Object> entrance = Map.of(Tunnels.NAME, name, Tunnels.COLOR, color);
            placeTunnel(TunnelKind.ENTRANCE, entrance, pinPoint(signal.driver()), net, true);
            for (BusGlue.Endpoint consumer : consumers) {
                placeTunnel(TunnelKind.EXIT, Map.of(Tunnels.NAME, name), pinPoint(consumer), net, false);
            }
            if (tunnelNames.add(name)) {
                notes.add(ImportNote.about(ImportNote.Kind.APPROXIMATED, module, VerilogNotes.TUNNEL, name));
            }
        }

        /**
         * A tunnel whose pin is joined by a short wire to {@code pin}: the nearest free spot (horizontal, so its name
         * reads; with a unit of air around it, so it never closes another pin's way) from which the router finds a
         * way. With none, the tunnel's pin goes on {@code pin} itself.
         */
        private void placeTunnel(TunnelKind kind, Map<String, Object> parameters, GridPoint pin, int net,
                                 boolean joinsTheNet) {
            String typeId = kind.typeId();
            ComponentType type = registry.require(typeId);
            List<Spot> spots = spotsAround(type, parameters, pin);
            for (Spot spot : spots) {
                if (spot.distance() == 0 || !isEmpty(boxOf(type, parameters, spot))) {
                    continue;
                }
                Optional<List<GridPoint>> path = router.route(pin, net, spot.pin()::equals);
                if (path.isPresent() && staysOutOf(path.get(), boxOf(type, parameters, spot), spot.pin())) {
                    addTunnel(type, parameters, spot, net);
                    addPath(path.get(), net);
                    if (joinsTheNet) {
                        occupancy.anchor(spot.pin(), net);
                    }
                    return;
                }
            }
            addTunnel(type, parameters, spots.getFirst(), net);
        }

        /** Every spot for a tunnel's pin within {@value #TUNNEL_SEARCH} units of {@code pin}, the nearest first. */
        private List<Spot> spotsAround(ComponentType type, Map<String, Object> parameters, GridPoint pin) {
            List<Spot> spots = new ArrayList<>();
            for (Rotation rotation : List.of(Rotation.R0, Rotation.R180)) {
                Component sample = type.newComponent(new ElementId("sample"), GridPoint.ORIGIN, rotation,
                        parameters, "");
                GridPoint offset = registry.typeOf(sample).pinLocation(sample, 0);
                for (int deltaX = -TUNNEL_SEARCH; deltaX <= TUNNEL_SEARCH; deltaX++) {
                    for (int deltaY = -TUNNEL_SEARCH; deltaY <= TUNNEL_SEARCH; deltaY++) {
                        GridPoint tunnelPin = pin.translate(deltaX, deltaY);
                        spots.add(new Spot(tunnelPin.translate(-offset.x(), -offset.y()), rotation, tunnelPin,
                                Math.abs(deltaX) + Math.abs(deltaY)));
                    }
                }
            }
            spots.sort(Comparator.comparingInt(Spot::distance));
            return spots;
        }

        private Bounds boxOf(ComponentType type, Map<String, Object> parameters, Spot spot) {
            Component tunnel = type.newComponent(new ElementId("sample"), spot.position(), spot.rotation(),
                    parameters, "");
            return registry.typeOf(tunnel).bounds(tunnel);
        }

        private void addTunnel(ComponentType type, Map<String, Object> parameters, Spot spot, int net) {
            Component tunnel = type.newComponent(document.newComponentId(), spot.position(), spot.rotation(),
                    parameters, "");
            document.add(tunnel);
            Bounds box = registry.typeOf(tunnel).bounds(tunnel);
            int body = nextBodyNet--;
            for (int x = box.x(); x <= box.maximumX(); x++) {
                for (int y = box.y(); y <= box.maximumY(); y++) {
                    GridPoint point = new GridPoint(x, y);
                    if (!point.equals(spot.pin())) {
                        occupancy.addPoint(point, body);
                    }
                }
            }
            occupancy.addPoint(spot.pin(), net);
            partPoints.add(spot.pin());
        }

        /** Whether a wire along {@code corners} keeps out of {@code box} but for its {@code pin}. */
        private boolean staysOutOf(List<GridPoint> corners, Bounds box, GridPoint pin) {
            for (int index = 1; index < corners.size(); index++) {
                for (GridPoint point : GridOccupancy.pointsOf(corners.get(index - 1), corners.get(index))) {
                    if (box.contains(point) && !point.equals(pin)) {
                        return false;
                    }
                }
            }
            return true;
        }

        /** Whether {@code box} and a unit around it hold nothing drawn (no net's point, no wire). */
        private boolean isEmpty(Bounds box) {
            int probe = nextBodyNet - 1;
            for (int x = box.x() - 1; x <= box.maximumX() + 1; x++) {
                for (int y = box.y() - 1; y <= box.maximumY() + 1; y++) {
                    if (!occupancy.admitsPoint(new GridPoint(x, y), probe)) {
                        return false;
                    }
                }
            }
            return true;
        }

        /** The signal's Verilog name; a made-up one from its driver when it has none, never a Verilog name. */
        private String tunnelName(BusGlue.Signal signal) {
            String name = names.nameOf(signal.bits());
            if (!name.isEmpty()) {
                return name;
            }
            String base = nodes.get(signal.driver().part()).part().map(VerilogPart::typeId).orElse("signal")
                    .replace('-', '_');
            int number = 1;
            while (names.isVerilogName(base + "_" + number) || tunnelNames.contains(base + "_" + number)) {
                number++;
            }
            return base + "_" + number;
        }

        // --- the result ---

        Result result(int partCount) {
            List<Set<PinRef>> intended = signals.stream()
                    .map(signal -> endpointsOf(signal).stream().map(this::pinRef)
                            .collect(Collectors.toSet()))
                    .toList();
            document.setName(module);
            Statistics statistics = new Statistics(document.wires().size(), tunnelNames.size(),
                    areaRatio(document, registry));
            return new Result(document, ids.subList(0, partCount), ids.subList(partCount, ids.size()), statistics,
                    notes, intended);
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
            contents.add(new Bounds(label.position().x(), label.position().y(), labelWidth(label.text()),
                    LABEL_ROWS));
        }
        long contentArea = contents.stream().mapToLong(box -> (long) box.width() * box.height()).sum();
        Optional<Bounds> drawing = contents.stream().reduce(Bounds::union);
        for (Component component : document.components()) {
            if (!component.label().isBlank()) {
                Bounds box = registry.typeOf(component).bounds(component);
                drawing = drawing.map(all -> all.union(new Bounds(box.x(), box.y() - LABEL_ROWS, box.width(),
                        LABEL_ROWS)));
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

    /** Where a tunnel could go: its position and rotation, where its pin lands, and how far that is. */
    private record Spot(GridPoint position, Rotation rotation, GridPoint pin, int distance) {
    }

    private static int distance(GridPoint first, GridPoint second) {
        return Math.abs(first.x() - second.x()) + Math.abs(first.y() - second.y());
    }

    private static int length(List<GridPoint> corners) {
        int length = 0;
        for (int index = 1; index < corners.size(); index++) {
            length += distance(corners.get(index - 1), corners.get(index));
        }
        return length;
    }

    /** The values nearest {@code wished} that never go down (least squares), by pooling adjacent violators. */
    static double[] pooledNonDecreasing(double[] wished) {
        int count = wished.length;
        double[] blockMean = new double[count];
        int[] blockSize = new int[count];
        int blocks = 0;
        for (double value : wished) {
            blockMean[blocks] = value;
            blockSize[blocks] = 1;
            blocks++;
            while (blocks > 1 && blockMean[blocks - 2] > blockMean[blocks - 1]) {
                int size = blockSize[blocks - 2] + blockSize[blocks - 1];
                blockMean[blocks - 2] = (blockMean[blocks - 2] * blockSize[blocks - 2]
                        + blockMean[blocks - 1] * blockSize[blocks - 1]) / size;
                blockSize[blocks - 2] = size;
                blocks--;
            }
        }
        double[] result = new double[count];
        int position = 0;
        for (int block = 0; block < blocks; block++) {
            for (int member = 0; member < blockSize[block]; member++) {
                result[position++] = blockMean[block];
            }
        }
        return result;
    }
}
