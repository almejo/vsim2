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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Draws an imported module: parts in the columns {@link LayeredPlacement} gives, wires routed with the shared
 * {@link WireRouter}, and a tunnel only where a wire would be clearly worse. The goals come from what was wrong with
 * the only other Yosys-to-schematic import a professor showed us (wasted space, tunnels everywhere, net numbers as
 * names):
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

    /** Free columns of air in every gap, besides one track per signal crossing it. */
    private static final int GAP_AIR = 3;
    /** Free rows between two parts of a column. */
    private static final int ROW_GAP = 2;
    /** More free rows under a part whose bottom pins are wired, or over one whose top pins are. */
    private static final int EDGE_PIN_ROOM = 2;
    /**
     * How far around its two pins a wire's search may go on the first pass: a pin with no way nearby costs little
     * (a search over the whole drawing took minutes on an 8-bit ALU in gates).
     */
    private static final int NEAR_MARGIN = 6;
    /** The same on the second pass, for the few pins the first left without a wire. */
    private static final int FAR_MARGIN = 24;
    /**
     * A module of at most this many parts whose layout needed a tunnel is laid out again, up to
     * {@value #SMALL_MODULE_RETRIES} times, with the gaps {@value #GAP_STEP} wider each time and the tunnelled signals
     * routed first: at that size a try takes milliseconds, and the small examples need no tunnel at all. A bigger
     * module keeps its tunnels (each try of an 8-bit ALU in gates takes seconds).
     */
    private static final int SMALL_MODULE = 60;
    /** Puts the wires to top- and bottom-edge pins above and below every side one when ordering the inputs. */
    private static final double EDGE_KEY = 1_000_000;
    /** The tries for a tunnel's place: how far its short wire may go around, and the units of air it needs. */
    private static final int[][] TUNNEL_ROUNDS = {{2, 1}, {6, 1}, {6, 0}};
    /** Units outside a wired pin kept for its own net, so other wires cannot close the pin in. */
    private static final int STUB_UNITS = 1;
    private static final int SMALL_MODULE_RETRIES = 3;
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
    /**
     * Extra cost of each place a wire takes from another net's wire when no way is free: high, so it goes through
     * as few as it can (those wires are then taken back and routed again).
     */
    private static final int RIP_COST = 12;
    /** The most nets one wire, or one tunnel, may take back to make its way. */
    private static final int MOST_RIPPED = 3;
    /** How many times a net may be taken back and routed again. */
    private static final int MOST_RIPS_PER_NET = 2;
    /** How deep routing again may go: a net routed again may take back others, those no more. */
    private static final int MOST_RIP_DEPTH = 2;
    /** How far from its pin a tunnel taking back other wires is looked for. */
    private static final int RIP_TUNNEL_SEARCH = 4;
    /** Units between the points of a net's wires an entrada may hang from, and how many of them are tried. */
    private static final int ANCHOR_SPACING = 4;
    private static final int MOST_ANCHORS = 16;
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
    /**
     * The most places one wire's search may look at before the pin takes a tunnel. The longest search of the
     * fixtures looks at about 43 000 (an 8-bit ALU in gates); a long wire across a 32-bit design in gates looked at up
     * to 400 000, the old limit, and hundreds of them took the import past twenty minutes.
     */
    private static final int MOST_STATES_PER_WIRE = 60_000;
    /**
     * The most places all the wire searches of one attempt may look at; past it every wire still to draw is a
     * straight or Z-shaped one, or a tunnel, so the import always ends (an 8-bit ALU in gates spends about 1.3
     * million).
     */
    private static final int MOST_ROUTING_STATES = 8_000_000;
    /**
     * A pin farther than this from every point of its net gets its wire only when a straight or Z-shaped one is free,
     * else a tunnel: a wire searched for over several screens is hard to follow, slow to find, and takes the tracks
     * other wires need. The longest wire searched for in the fixtures is 349 units long (an 8-bit ALU in gates, 501
     * units wide); a 32-bit design in gates, 1 500 units wide, had hundreds of 400 to 1 700, most of which found no
     * way anyway.
     */
    private static final int LONGEST_SEARCHED_WIRE = 400;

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
        List<Node> nodes = nodes(parts, placeholders);
        List<List<Integer>> columns = LayeredPlacement.columns(nodes.stream().map(Node::role).toList(),
                edges(signals, placeholders, parts.size())).stream().map(column -> (List<Integer>) new ArrayList<>(column))
                .toList();
        Attempt compact = new Attempt(nodes, columns, signals, Room.PACKED, new LinkedHashSet<>());
        compact.run();
        if (compact.isClean()) {
            return compact.result(parts.size());
        }
        Set<Integer> routedFirst = new LinkedHashSet<>();
        Attempt attempt = new Attempt(nodes, columns, signals, Room.A_TRACK_PER_SIGNAL, routedFirst);
        attempt.run();
        for (int retry = 1; retry <= SMALL_MODULE_RETRIES && nodes.size() <= SMALL_MODULE
                && !attempt.tunnelled.isEmpty(); retry++) {
            routedFirst.addAll(attempt.tunnelled.keySet());
            attempt = new Attempt(nodes, columns, signals, Room.A_TRACK_PER_SIGNAL.withExtraGap(retry * GAP_STEP),
                    routedFirst);
            attempt.run();
        }
        if (attempt.gaveUp) {
            routedFirst.addAll(attempt.tunnelled.keySet());
            attempt = new Attempt(nodes, columns, signals, Room.A_TRACK_PER_SIGNAL.withExtraRows(ROOMIER_ROWS),
                    routedFirst);
            attempt.run();
        }
        for (int retry = 1; retry <= SQUEEZED_RETRIES && !attempt.squeezed.isEmpty()
                && attempt.squeezed.size() <= MOST_SQUEEZED_TO_RETRY; retry++) {
            routedFirst.addAll(attempt.squeezed);
            attempt = new Attempt(nodes, columns, signals, attempt.room, routedFirst);
            attempt.run();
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

    /** One layout of every part and wire. */
    private final class Attempt {
        private final List<Node> nodes;
        private final List<List<Integer>> columns;
        private final List<BusGlue.Signal> signals;
        /** How much room the gaps and the rows get. */
        private final Room room;
        /** Free columns added to every gap (a small module's retry). */
        private final int extraGap;
        /** Free rows added between every two parts of a column (a big module's second try, with more room). */
        private final int extraRows;
        /** The signals a try before had to tunnel: routed first. */
        private final Set<Integer> routedFirst;
        /**
         * Whether a wire with no free way may take back other wires: in a big module, and in a small one's last try
         * only (its tries with wider gaps draw cleaner than wires routed again around others).
         */
        private final boolean wiresMayTakeBack;
        /**
         * A big module's first try stops at its first tunnel: a try with a row more between its parts follows, which
         * routes faster and needs fewer tunnels (finishing the first was most of the time of an 8-bit ALU in gates).
         */
        private final boolean stopsAtTheFirstTunnel;
        /** Whether this try stopped at its first tunnel ({@link #stopsAtTheFirstTunnel}). */
        private boolean gaveUp;
        /** The consumers that got a tunnel, by signal. */
        private final Map<Integer, List<BusGlue.Endpoint>> tunnelled = new LinkedHashMap<>();
        /** For each node, the signals it is on and its endpoint in each (the sweeps look them up often). */
        private final List<List<Membership>> memberships = new ArrayList<>();
        private final CircuitDocument document = new CircuitDocument();
        private final GridOccupancy occupancy = new GridOccupancy();
        private final WireRouter router = new WireRouter(occupancy);
        /** The places the wire searches of this attempt have looked at (not the tunnels' short wires). */
        private long wireStates;
        private final int[] columnOf;
        private final int[] left;
        private final int[] top;
        private final List<ElementId> ids = new ArrayList<>();
        private final List<ImportNote> notes = new ArrayList<>();
        private final Set<String> tunnelNames = new LinkedHashSet<>();
        private final TunnelNaming naming;
        private final Set<GridPoint> partPoints = new HashSet<>();
        private final Map<ElementId, Integer> nodeOfId = new HashMap<>();
        /** The box around the points each net has joined so far (the router heads for it). */
        private final Map<Integer, Bounds> netBoxes = new HashMap<>();
        /** The wires drawn for each net, so they can be taken back and routed again. */
        private final Map<Integer, List<Wire>> wiresOf = new HashMap<>();
        /** Each net's pins, the units kept outside them and its tunnels' pins: what taking it back leaves. */
        private final Map<Integer, List<GridPoint>> fixedOf = new HashMap<>();
        /** The net each of those points belongs to (a wire never goes through one of another net). */
        private final Map<GridPoint, Integer> fixedOwner = new HashMap<>();
        /** The nets being routed right now (never taken back while they are). */
        private final Set<Integer> busy = new LinkedHashSet<>();
        /** How many times each net was taken back. */
        private final Map<Integer, Integer> rips = new HashMap<>();
        /** What a wire may go through when no way is free: wires of nets that may be taken back. */
        private final WireRouter.Passage loose = new WireRouter.Passage() {
            @Override
            public int cost(GridPoint point, int net, boolean horizontal) {
                if (occupancy.admitsPassage(point, net, horizontal)) {
                    return 0;
                }
                Integer owner = fixedOwner.get(point);
                if (owner != null && owner != net) {
                    return WireRouter.BLOCKED;
                }
                return occupancy.admitsPassageIgnoring(point, net, horizontal, Attempt.this::mayRip) ? RIP_COST
                        : WireRouter.BLOCKED;
            }

            @Override
            public boolean isCrossing(GridPoint point, int net) {
                return occupancy.isCrossingIgnoring(point, net, Attempt.this::mayRip);
            }
        };
        /** The nets one of whose tunnels found no free place and lies over other things (the layout tries again). */
        private final Set<Integer> squeezed = new LinkedHashSet<>();
        private int nextBodyNet = -1;

        Attempt(List<Node> nodes, List<List<Integer>> columns, List<BusGlue.Signal> signals, Room room,
                Set<Integer> routedFirst) {
            this.room = room;
            this.extraGap = room.extraGap();
            this.extraRows = room.extraRows();
            this.wiresMayTakeBack = nodes.size() > SMALL_MODULE || extraGap >= SMALL_MODULE_RETRIES * GAP_STEP;
            this.stopsAtTheFirstTunnel = nodes.size() > SMALL_MODULE && extraRows == 0;
            this.routedFirst = routedFirst;
            this.nodes = nodes;
            this.columns = columns;
            this.signals = signals;
            this.naming = new TunnelNaming(signals, names::nameOf);
            this.columnOf = new int[nodes.size()];
            this.left = new int[nodes.size()];
            this.top = new int[nodes.size()];
            for (int column = 0; column < columns.size(); column++) {
                for (int node : columns.get(column)) {
                    columnOf[node] = column;
                }
            }
            for (int node = 0; node < nodes.size(); node++) {
                memberships.add(new ArrayList<>());
            }
            for (int signal = 0; signal < signals.size(); signal++) {
                for (BusGlue.Endpoint endpoint : endpointsOf(signals.get(signal))) {
                    memberships.get(endpoint.part()).add(new Membership(signal, endpoint));
                }
            }
        }

        void run() {
            placeColumns(crossings());
            rowsOf();
            orderTheEnds();
            rowsOf();
            if (room.packedGaps()) {
                placeColumns(tracks());
            }
            build();
            route();
        }

        /** Whether every wire found its way: no tunnel, none given up on. */
        boolean isClean() {
            return tunnelled.isEmpty() && squeezed.isEmpty() && !gaveUp;
        }

        // --- columns and rows ---

        /**
         * Each column's left edge: the one before, its width and a gap with {@code tracks} vertical tracks (for the
         * gap after each column) and a little air.
         */
        private void placeColumns(int[] tracks) {
            int x = 0;
            for (int column = 0; column < columns.size(); column++) {
                int width = columns.get(column).stream().mapToInt(node -> nodes.get(node).footprint()).max()
                        .orElse(0);
                for (int node : columns.get(column)) {
                    left[node] = x + offsetInColumn(nodes.get(node), width, column);
                }
                x += width + GAP_AIR + extraGap + tracks[column];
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
         * For each gap, the tracks its vertical wires need once the rows are known: a signal's wires in a gap are one
         * vertical stretch (its trunk) over the rows they join, and stretches that share no row share a track (the
         * most stretches over any one row, as the left-edge packing of intervals gives). A wire to a part ahead turns
         * in the gap right before the part, between the part's row and the driver's; a wire going back runs from
         * the driver's row, and from the part's, down under the parts. A straight wire needs none.
         */
        private int[] tracks() {
            int bottom = IntStream.range(0, nodes.size()).map(node -> top[node] + nodes.get(node).height()).max()
                    .orElse(0) + 1;
            List<List<Span>> spans = new ArrayList<>();
            for (int gap = 0; gap < columns.size(); gap++) {
                spans.add(new ArrayList<>());
            }
            for (BusGlue.Signal signal : signals) {
                Map<Integer, Span> byGap = new HashMap<>();
                int driverColumn = columnOf[signal.driver().part()];
                int driverRow = rowToMeet(signal.driver());
                for (BusGlue.Endpoint consumer : signal.consumers()) {
                    int consumerColumn = columnOf[consumer.part()];
                    int consumerRow = rowToMeet(consumer);
                    if (consumerColumn > driverColumn) {
                        byGap.merge(consumerColumn - 1, new Span(consumerRow, driverRow), Span::union);
                    } else {
                        byGap.merge(driverColumn, new Span(driverRow, bottom), Span::union);
                        if (consumerColumn > 0) {
                            byGap.merge(consumerColumn - 1, new Span(consumerRow, bottom), Span::union);
                        }
                    }
                }
                byGap.forEach((gap, span) -> spans.get(gap).add(span));
            }
            return spans.stream().mapToInt(VerilogLayout::mostOverlapping).toArray();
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
            checkCancelled();
            for (int step = 0; step < columns.size(); step++) {
                int column = rightwards ? step : columns.size() - 1 - step;
                settle(columns.get(column), rightwards);
            }
        }

        /**
         * The inputs' column in the order of the pins they feed, top to bottom, and the outputs' in the order of the
         * pins that drive them: the part's own order of pins wins over the barycentre of whole parts, so three inputs
         * feeding x, RST and CLK of one machine do not cross on their way.
         */
        private void orderTheEnds() {
            orderByPartnerRows(columns.getFirst(), LayeredPlacement.Role.INPUT);
            orderByPartnerRows(columns.getLast(), LayeredPlacement.Role.OUTPUT);
        }

        private void orderByPartnerRows(List<Integer> column, LayeredPlacement.Role role) {
            if (column.stream().anyMatch(node -> nodes.get(node).role() != role)) {
                return;
            }
            Map<Integer, Double> rows = new HashMap<>();
            for (int node : column) {
                rows.put(node, partnerRow(node).orElse((double) top[node]));
            }
            column.sort(Comparator.comparingDouble(rows::get));
        }

        /**
         * Where {@code node}'s partners meet its wires, as a sorting key (the mean over its partners); empty when it
         * is on no signal. A pin on a side meets its wire at its row. A pin on the bottom edge (a clock, a reset, a
         * select) is met from a row below the parts, so such wires go under every side one, and the farther right
         * the pin, the lower its wire, so they nest without crossing; top-edge pins mirror that above.
         */
        private Optional<Double> partnerRow(int node) {
            double sum = 0;
            int count = 0;
            for (Membership membership : memberships.get(node)) {
                for (BusGlue.Endpoint other : endpointsOf(signals.get(membership.signal()))) {
                    if (other.part() != node) {
                        sum += meetingKey(other);
                        count++;
                    }
                }
            }
            return count == 0 ? Optional.empty() : Optional.of(sum / count);
        }

        private double meetingKey(BusGlue.Endpoint endpoint) {
            Node node = nodes.get(endpoint.part());
            PinSpec pin = pin(endpoint);
            if (node.isOnSide(pin)) {
                return rowToMeet(endpoint);
            }
            int x = left[endpoint.part()] + pin.position().x();
            return pin.position().y() == 0 ? -EDGE_KEY - x : EDGE_KEY + x;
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
                    offsets[position] = offsets[position - 1] + above.height() + spacing(above, nodes.get(node))
                            + extraRows;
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
            for (Membership membership : memberships.get(node)) {
                PinSpec ownPin = pin(membership.endpoint());
                if (!nodes.get(node).isOnSide(ownPin)) {
                    continue;
                }
                for (BusGlue.Endpoint other : endpointsOf(signals.get(membership.signal()))) {
                    int otherColumn = columnOf[other.part()];
                    boolean onSide = fromTheLeft ? otherColumn < columnOf[node] : otherColumn > columnOf[node];
                    if (other.part() != node && onSide) {
                        sum += rowToMeet(other) - ownPin.position().y();
                        count++;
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
                nodeOfId.put(ids.getLast(), node);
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
                    int net = nets.containsKey(reference) ? nets.get(reference) : newBodyNet();
                    occupancy.addPoint(point, net);
                    partPoints.add(point);
                    if (net >= 0) {
                        fix(point, net);
                    }
                }
            }
            nets.forEach((reference, net) -> reserveStub(nodeOfId.get(reference.componentId()),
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
            GridPoint stub = pinPoint(node, pin);
            for (int unit = 1; unit <= STUB_UNITS; unit++) {
                stub = stub.plus(outward);
                if (!occupancy.admitsPoint(stub, net) || partPoints.contains(stub)) {
                    return;
                }
                occupancy.addPoint(stub, net);
                fix(stub, net);
            }
        }

        /** {@code point} is {@code net}'s for good: a pin, a unit kept outside one, a tunnel's pin. */
        private void fix(GridPoint point, int net) {
            fixedOf.computeIfAbsent(net, key -> new ArrayList<>()).add(point);
            fixedOwner.put(point, net);
        }

        /** The body (all of its box but its pins) and the label of a part belong to a net of their own. */
        private void reserve(int node, Node current, GridPoint position) {
            int body = newBodyNet();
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

        /** A net of its own, never a signal's: for a part's body, or a pin no signal reaches. */
        private int newBodyNet() {
            return nextBodyNet--;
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
         * The signals going right first, the shortest first, then the ones going back (a register's output to the
         * logic before it); on a small module's retry, the signals the try before had to tunnel come first. Each
         * consumer is joined to the nearest point its net already has ({@link #routeSignal}).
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
                if (!tunnelled.isEmpty() && stopsAtTheFirstTunnel) {
                    gaveUp = true;
                    return;
                }
            }
        }

        /**
         * The router's wire from {@code point} to the nearest point already joined to {@code net}, inside the box
         * around {@code point} and the driver grown by {@code margin}; it heads for the box around the net's points.
         */
        private Searched routeToTheNet(GridPoint point, GridPoint driver, int net, int margin) {
            return searchToTheNet(point, driver, net, margin, router.gridRules());
        }

        /**
         * {@link #routeToTheNet} under {@code passage}'s rules, within a wire's limits: never longer than the tunnel
         * rule allows, never more than {@value #MOST_STATES_PER_WIRE} places looked at; no search at all once the
         * attempt has spent its {@value #MOST_ROUTING_STATES}, or for a pin farther than
         * {@value #LONGEST_SEARCHED_WIRE} from its net ({@link Searched#tooCostly()} then says so).
         */
        private Searched searchToTheNet(GridPoint point, GridPoint driver, int net, int margin,
                                        WireRouter.Passage passage) {
            Bounds netBox = netBoxes.get(net);
            if (wireStates >= MOST_ROUTING_STATES || distanceTo(netBox, point) > LONGEST_SEARCHED_WIRE) {
                return Searched.TOO_COSTLY;
            }
            Bounds area = grown(point, driver, margin);
            WireRouter.Outcome outcome = router.search(new WireRouter.Search(point, net,
                    candidate -> occupancy.isAnchored(candidate, net), area, candidate -> distanceTo(netBox, candidate),
                    passage, new WireRouter.Limits(tunnelRule.longestWire(distance(driver, point)),
                    MOST_STATES_PER_WIRE)));
            wireStates += outcome.states();
            return new Searched(outcome.corners(), outcome.stoppedAtItsBudget());
        }

        private void anchor(GridPoint point, int net) {
            occupancy.anchor(point, net);
            joinTheBox(net, point);
        }

        private void joinTheBox(int net, GridPoint point) {
            netBoxes.merge(net, new Bounds(point.x(), point.y(), 0, 0), Bounds::union);
        }

        private boolean goesBack(BusGlue.Signal signal) {
            GridPoint driver = pinPoint(signal.driver());
            return signal.consumers().stream().anyMatch(consumer -> goesBack(pinPoint(consumer), driver));
        }

        private int span(BusGlue.Signal signal) {
            GridPoint driver = pinPoint(signal.driver());
            return signal.consumers().stream().mapToInt(consumer -> distance(driver, pinPoint(consumer))).max()
                    .orElse(0);
        }

        /** Whether a wire from {@code driver} to the pin at {@code point} goes back to it, under the parts. */
        private static boolean goesBack(GridPoint point, GridPoint driver) {
            return point.x() <= driver.x();
        }

        /**
         * The order of a signal's consumers: the ones ahead nearest first, so the wire is a trunk with taps; the ones
         * behind farthest first, so the first loop under the parts runs the whole way and the others only drop to it
         * ({@link #feedbackTap}).
         */
        private static int routingDistance(GridPoint point, GridPoint driver) {
            int distance = distance(driver, point);
            return goesBack(point, driver) ? -distance : distance;
        }

        /**
         * Each consumer of signal {@code net} in {@link #routingDistance}'s order ({@link #connect}); the ones left without a wire (or
         * whose wire is a long detour) get a tunnel, placed right away while there is still room around the pins.
         */
        private void routeSignal(int net) {
            busy.add(net);
            BusGlue.Signal signal = signals.get(net);
            GridPoint driver = pinPoint(signal.driver());
            anchor(driver, net);
            List<BusGlue.Endpoint> consumers = new ArrayList<>(signal.consumers());
            consumers.sort(Comparator.comparing((BusGlue.Endpoint consumer) -> goesBack(pinPoint(consumer), driver))
                    .thenComparingInt(consumer -> routingDistance(pinPoint(consumer), driver)));
            List<BusGlue.Endpoint> tunnelledHere = new ArrayList<>();
            for (BusGlue.Endpoint consumer : consumers) {
                checkCancelled();
                if (!connect(net, pinPoint(consumer), driver)) {
                    tunnelledHere.add(consumer);
                }
            }
            if (!tunnelledHere.isEmpty()) {
                tunnelled.put(net, tunnelledHere);
                tunnel(net, signal, tunnelledHere);
            }
            busy.remove(net);
        }

        /**
         * Joins the pin at {@code point} to its net with a wire: a free way (simple, near, far); failing that, one
         * through a few other nets' wires, which are then taken back and routed again. False when it takes a tunnel.
         */
        private boolean connect(int net, GridPoint point, GridPoint driver) {
            Searched near = pathFor(point, driver, net);
            Searched found = near.path().isEmpty() && !near.tooCostly()
                    ? routeToTheNet(point, driver, net, FAR_MARGIN) : near;
            if (found.path().isPresent()) {
                List<GridPoint> path = found.path().get();
                if (tunnelRule.prefersTunnel(length(path), distance(driver, point))) {
                    return false;
                }
                addPath(path, net);
                return true;
            }
            if (found.tooCostly() || !wiresMayTakeBack || busy.size() > MOST_RIP_DEPTH) {
                return false;
            }
            Optional<List<GridPoint>> through = searchToTheNet(point, driver, net, NEAR_MARGIN, loose).path();
            if (through.isEmpty() || tunnelRule.prefersTunnel(length(through.get()), distance(driver, point))) {
                return false;
            }
            return drawTakingBack(through.get(), net, Set.of(), () -> addPath(through.get(), net));
        }

        /** Whether {@code net}'s wires may be taken back now to make way for another net. */
        private boolean mayRip(int net) {
            return net >= 0 && !busy.contains(net) && !tunnelled.containsKey(net)
                    && rips.getOrDefault(net, 0) < MOST_RIPS_PER_NET && wiresOf.containsKey(net);
        }

        /**
         * Takes back the nets in the way of {@code corners} (and {@code alsoInTheWay}), draws ({@code draw}) and routes
         * those nets again; false, drawing nothing, when too many nets are in the way or one may not be taken back.
         */
        private boolean drawTakingBack(List<GridPoint> corners, int net, Set<Integer> alsoInTheWay, Runnable draw) {
            Optional<Set<Integer>> inTheWay = netsInTheWay(corners, net);
            if (inTheWay.isEmpty()) {
                return false;
            }
            Set<Integer> ripped = new LinkedHashSet<>(inTheWay.get());
            ripped.addAll(alsoInTheWay);
            if (ripped.size() > MOST_RIPPED || !ripped.stream().allMatch(this::mayRip)) {
                return false;
            }
            ripped.forEach(this::takeBack);
            if (!isFree(corners, net)) {
                ripped.forEach(this::routeSignal);
                return false;
            }
            draw.run();
            ripped.forEach(this::routeSignal);
            return true;
        }

        /**
         * The nets whose wires stand where {@code corners} would go for {@code net}; empty when something that is not
         * a wire (a part, a pin) is in the way.
         */
        private Optional<Set<Integer>> netsInTheWay(List<GridPoint> corners, int net) {
            Set<Integer> inTheWay = new LinkedHashSet<>();
            for (int index = 1; index < corners.size(); index++) {
                GridPoint from = corners.get(index - 1);
                GridPoint to = corners.get(index);
                boolean horizontal = from.y() == to.y();
                for (GridPoint point : GridOccupancy.pointsOf(from, to)) {
                    boolean own = point.equals(corners.getFirst()) || point.equals(corners.getLast());
                    boolean end = point.equals(from) || point.equals(to);
                    boolean free = own || (end ? occupancy.admitsPoint(point, net)
                            : occupancy.admitsPassage(point, net, horizontal));
                    if (!free) {
                        Set<Integer> here = occupancy.netsAt(point);
                        here.remove(net);
                        if (here.isEmpty() || !here.stream().allMatch(this::mayRip)) {
                            return Optional.empty();
                        }
                        inTheWay.addAll(here);
                    }
                }
            }
            return Optional.of(inTheWay);
        }

        /** Takes {@code net}'s wires off the drawing, keeping its pins, to route it again. */
        private void takeBack(int net) {
            rips.merge(net, 1, Integer::sum);
            for (Wire wire : wiresOf.remove(net)) {
                document.remove(wire.id());
                occupancy.removeNet(GridOccupancy.pointsOf(wire.start(), wire.end()), net);
            }
            for (GridPoint point : fixedOf.getOrDefault(net, List.of())) {
                occupancy.addPoint(point, net);
            }
            netBoxes.remove(net);
        }

        /**
         * A way from {@code point} to its net: below the parts when it goes back, else a straight or Z-shaped wire;
         * failing those, the router's inside a box around the two pins.
         */
        private Searched pathFor(GridPoint point, GridPoint driver, int net) {
            Optional<List<GridPoint>> simple = goesBack(point, driver)
                    ? feedbackTap(point, net).or(() -> feedbackPath(point, driver, net))
                    : directPath(point, driver, net);
            if (simple.isPresent()) {
                return new Searched(simple, false);
            }
            return routeToTheNet(point, driver, net, NEAR_MARGIN);
        }

        /**
         * A wire from a pin right of its driver: a straight line when they share a row, else left along the pin's
         * row, up or down in a free column (the nearest to the pin first) and left along the driver's row. It stops
         * at the first point of its net it meets, so a signal feeding several parts is one trunk with taps.
         */
        private Optional<List<GridPoint>> directPath(GridPoint consumer, GridPoint driver, int net) {
            if (consumer.y() == driver.y()) {
                return freeUpToTheNet(List.of(consumer, driver), net);
            }
            int stop = firstStopOnThePinsRow(consumer, driver, net);
            RowPassage driverRow = new RowPassage(driver.y(), driver.x(), consumer.x(), net);
            for (int x = consumer.x() - 1; x > stop; x--) {
                Optional<List<GridPoint>> path = turningAt(consumer, x, driver, net, driverRow);
                if (path.isPresent()) {
                    return path;
                }
            }
            if (stop > driver.x()) {
                return freeUpToTheNet(List.of(consumer, new GridPoint(stop, consumer.y()),
                        new GridPoint(stop, driver.y()), driver), net);
            }
            return Optional.empty();
        }

        /**
         * The column of the first point, left along the pin's row, where {@link #directPath} stops looking: a point
         * of the net (every wire turning farther left is cut there, the same wire as turning there) or one the wire
         * may not run along (every wire turning farther left runs over it); the driver's column when there is none.
         * Trying each column across a 32-bit design in gates, each wire walked whole, was most of a long import once
         * the router was quick.
         */
        private int firstStopOnThePinsRow(GridPoint consumer, GridPoint driver, int net) {
            for (int x = consumer.x() - 1; x > driver.x(); x--) {
                GridPoint point = new GridPoint(x, consumer.y());
                if (joins(point, net) || !occupancy.admitsPassage(point, net, true)) {
                    return x;
                }
            }
            return driver.x();
        }

        /**
         * {@link #freeUpToTheNet} of the Z-shaped wire turning in column {@code x}, for a column right of where the
         * pin's row stops ({@link #firstStopOnThePinsRow}): the stretch along the pin's row is known free and without
         * a point of the net, and the stretch along the driver's row is read from {@code driverRow}, so only the
         * stretch up or down is walked.
         */
        private Optional<List<GridPoint>> turningAt(GridPoint consumer, int x, GridPoint driver, int net,
                                                     RowPassage driverRow) {
            GridPoint turn = new GridPoint(x, consumer.y());
            GridPoint corner = new GridPoint(x, driver.y());
            List<GridPoint> across = GridOccupancy.pointsOf(turn, corner);
            for (GridPoint point : across.subList(1, across.size())) {
                if (joins(point, net)) {
                    return isFree(List.of(turn, point), net, Set.of(point))
                            ? Optional.of(List.of(consumer, turn, point)) : Optional.empty();
                }
            }
            OptionalInt joint = driverRow.lastJoinLeftOf(x);
            if (joint.isEmpty() || !driverRow.isClearBetween(joint.getAsInt(), x)
                    || !isFree(List.of(turn, corner), net, Set.of())) {
                return Optional.empty();
            }
            return Optional.of(List.of(consumer, turn, corner, new GridPoint(joint.getAsInt(), driver.y())));
        }

        /** Whether a wire of {@code net} reaching {@code point} joins its net there (no other net's wire crosses). */
        private boolean joins(GridPoint point, int net) {
            return occupancy.isAnchored(point, net) && !occupancy.isCrossing(point, net);
        }

        /**
         * One row between two columns as a wire of a net sees it, read once: where the wire would join its net, and
         * how many of the points it may not run along lie left of each column.
         */
        private final class RowPassage {
            private final int firstColumn;
            /** For each column, the nearest column left of it where the wire joins its net, or -1 for none. */
            private final int[] lastJoin;
            /** For each column, how many columns left of it, from the first, the wire may not run along. */
            private final int[] blockedBefore;

            RowPassage(int row, int firstColumn, int lastColumn, int net) {
                this.firstColumn = firstColumn;
                int count = lastColumn - firstColumn + 1;
                lastJoin = new int[count + 1];
                blockedBefore = new int[count + 1];
                int join = -1;
                for (int index = 0; index < count; index++) {
                    lastJoin[index] = join;
                    GridPoint point = new GridPoint(firstColumn + index, row);
                    blockedBefore[index + 1] = blockedBefore[index]
                            + (occupancy.admitsPassage(point, net, true) ? 0 : 1);
                    if (joins(point, net)) {
                        join = index;
                    }
                }
                lastJoin[count] = join;
            }

            /** The nearest column left of {@code column} where the wire joins its net. */
            OptionalInt lastJoinLeftOf(int column) {
                int join = lastJoin[column - firstColumn];
                return join < 0 ? OptionalInt.empty() : OptionalInt.of(firstColumn + join);
            }

            /** Whether the wire may run along every point strictly between columns {@code from} and {@code to}. */
            boolean isClearBetween(int from, int to) {
                return blockedBefore[to - firstColumn] - blockedBefore[from + 1 - firstColumn] == 0;
            }
        }

        /** {@code corners} cut at the first point already joined to {@code net}, when that wire may be drawn. */
        private Optional<List<GridPoint>> freeUpToTheNet(List<GridPoint> corners, int net) {
            List<GridPoint> cut = new ArrayList<>();
            cut.add(corners.getFirst());
            for (int index = 1; index < corners.size(); index++) {
                List<GridPoint> points = GridOccupancy.pointsOf(corners.get(index - 1), corners.get(index));
                for (GridPoint point : points.subList(1, points.size())) {
                    if (occupancy.isAnchored(point, net) && !occupancy.isCrossing(point, net)) {
                        cut.add(point);
                        return isFree(cut, net) ? Optional.of(cut) : Optional.empty();
                    }
                }
                cut.add(corners.get(index));
            }
            return Optional.empty();
        }

        /**
         * A wire from a pin left of its driver back to it, under the parts and under the wires already drawn there
         * (so it does not run tight along a clock or a reset): right out of the driver, down, left, up to the pin's
         * row and right into the pin. Tried with the first free columns next to each pin and the first free row
         * below; empty when the pins are not on the sides that allows or no such way is free.
         */
        private Optional<List<GridPoint>> feedbackPath(GridPoint consumer, GridPoint driver, int net) {
            int bottom = lowestRow(consumer.x(), driver.x()) + FEEDBACK_DROP;
            WayDown consumerSide = new WayDown(consumer, -1, bottom + TUNNEL_SEARCH, net);
            WayDown driverSide = new WayDown(driver, 1, bottom + TUNNEL_SEARCH, net);
            for (int drop = 0; drop <= TUNNEL_SEARCH; drop++) {
                int row = bottom + drop;
                RowPassage under = null; // read only when both sides fit somewhere on this row
                for (int out = 1; out <= TUNNEL_SEARCH; out++) {
                    if (!driverSide.isFree(out, row)) {
                        continue;
                    }
                    for (int in = 1; in <= TUNNEL_SEARCH; in++) {
                        if (!consumerSide.isFree(in, row)) {
                            continue;
                        }
                        if (under == null) {
                            under = new RowPassage(row, consumer.x() - TUNNEL_SEARCH, driver.x() + TUNNEL_SEARCH,
                                    net);
                        }
                        // The two sides were checked; the stretch under the parts is the rest of the wire.
                        if (under.isClearBetween(consumer.x() - in, driver.x() + out)) {
                            return Optional.of(List.of(consumer, consumer.translate(-in, 0),
                                    new GridPoint(consumer.x() - in, row), new GridPoint(driver.x() + out, row),
                                    driver.translate(out, 0), driver));
                        }
                    }
                }
            }
            return Optional.empty();
        }

        /**
         * A short wire from a pin behind its driver down to its net's wires below it, mostly the loop an earlier pin
         * of the signal already runs under the parts: left out of the pin, then straight down to the first point of
         * the net, tried with the first free columns next to the pin. Empty when nothing of the net lies below.
         */
        private Optional<List<GridPoint>> feedbackTap(GridPoint consumer, int net) {
            int lowest = netBoxes.get(net).maximumY();
            if (lowest <= consumer.y()) {
                return Optional.empty();
            }
            for (int in = 1; in <= TUNNEL_SEARCH; in++) {
                GridPoint turn = consumer.translate(-in, 0);
                Optional<List<GridPoint>> tap = freeUpToTheNet(List.of(consumer, turn,
                        new GridPoint(turn.x(), lowest)), net);
                if (tap.isPresent()) {
                    return tap;
                }
            }
            return Optional.empty();
        }

        /**
         * The side of a {@link #feedbackPath} at one of its pins, read once: out from the pin along its row for a
         * few units, then down to a row under the parts. Asked for every row and every number of units, as the
         * whole stretch walked each time, it was most of the time of a 32-bit design's feedback wires.
         */
        private final class WayDown {
            private final GridPoint pin;
            private final int step;
            private final int net;
            /** For each number of units out: the stretch along the pin's row is free and the wire may turn there. */
            private final boolean[] turns;
            /** For each number of units out: the first row below the pin's the wire may not run down through. */
            private final int[] firstBlockedRow;

            WayDown(GridPoint pin, int step, int lowestRow, int net) {
                this.pin = pin;
                this.step = step;
                this.net = net;
                turns = new boolean[TUNNEL_SEARCH + 1];
                firstBlockedRow = new int[TUNNEL_SEARCH + 1];
                boolean alongFree = true;
                for (int units = 1; units <= TUNNEL_SEARCH; units++) {
                    GridPoint turn = pin.translate(step * units, 0);
                    if (units > 1) {
                        alongFree &= occupancy.admitsPassage(pin.translate(step * (units - 1), 0), net, true);
                    }
                    turns[units] = alongFree && admitsAnEnd(turn, net);
                    firstBlockedRow[units] = Integer.MAX_VALUE;
                    for (int row = pin.y() + 1; row < lowestRow; row++) {
                        if (!occupancy.admitsPassage(new GridPoint(turn.x(), row), net, false)) {
                            firstBlockedRow[units] = row;
                            break;
                        }
                    }
                }
            }

            /** Whether the side {@code units} out and down to {@code row} may be drawn ({@link #isFree}'s rules). */
            boolean isFree(int units, int row) {
                GridPoint turn = pin.translate(step * units, 0);
                if (row <= pin.y()) {
                    return Attempt.this.isFree(List.of(new GridPoint(turn.x(), row), turn, pin), net,
                            Set.of(pin));
                }
                return turns[units] && row <= firstBlockedRow[units]
                        && admitsAnEnd(new GridPoint(turn.x(), row), net);
            }
        }

        /** The lowest row a part, or a wire, reaches between columns {@code fromX} and {@code toX}. */
        private int lowestRow(int fromX, int toX) {
            int lowest = 0;
            for (int node = 0; node < nodes.size(); node++) {
                int right = left[node] + nodes.get(node).footprint();
                if (right >= fromX && left[node] <= toX) {
                    lowest = Math.max(lowest, top[node] + nodes.get(node).height());
                }
            }
            for (Wire wire : document.wires()) {
                if (Math.max(wire.start().x(), wire.end().x()) >= fromX
                        && Math.min(wire.start().x(), wire.end().x()) <= toX) {
                    lowest = Math.max(lowest, Math.max(wire.start().y(), wire.end().y()));
                }
            }
            return lowest;
        }

        /** Whether a wire along {@code corners} may be drawn for {@code net}, from one of its pins to another. */
        private boolean isFree(List<GridPoint> corners, int net) {
            return isFree(corners, net, Set.of(corners.getFirst(), corners.getLast()));
        }

        /** Whether a wire of {@code net} may end or turn at {@code point} ({@link #isFree}'s rule for corners). */
        private boolean admitsAnEnd(GridPoint point, int net) {
            return occupancy.admitsPoint(point, net) && !partPoints.contains(point);
        }

        /** Whether a wire along {@code corners} may be drawn for {@code net}; {@code ownPins} are not checked. */
        private boolean isFree(List<GridPoint> corners, int net, Set<GridPoint> ownPins) {
            for (int index = 1; index < corners.size(); index++) {
                GridPoint from = corners.get(index - 1);
                GridPoint to = corners.get(index);
                boolean horizontal = from.y() == to.y();
                for (GridPoint point : GridOccupancy.pointsOf(from, to)) {
                    if (ownPins.contains(point)) {
                        continue;
                    }
                    boolean end = point.equals(from) || point.equals(to);
                    if (end ? !admitsAnEnd(point, net) : !occupancy.admitsPassage(point, net, horizontal)) {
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
                Wire wire = new Wire(document.newWireId(), corners.get(index - 1), corners.get(index));
                document.add(wire);
                wiresOf.computeIfAbsent(net, key -> new ArrayList<>()).add(wire);
                occupancy.addAnchoredWire(corners.get(index - 1), corners.get(index), net);
                joinTheBox(net, corners.get(index - 1));
                joinTheBox(net, corners.get(index));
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
                notes.add(ImportNote.about(ImportNote.Kind.INFORMATION, module, VerilogNotes.TUNNEL, name));
            }
        }

        /**
         * A tunnel whose pin is joined by a short wire to {@code pin}: the nearest free spot (horizontal, so its name
         * reads; with a unit of air around it, so it never closes another pin's way) from which the router finds a
         * way. With none (a pin walled in by other wires, seen only in big gate-level modules): an entrada hangs from
         * any point of its net's wires; failing that, the tunnel takes the place of a few other nets' wires, which
         * are routed again. Only when even that fails does the tunnel's pin go on {@code pin} itself, over wires; the
         * net is then {@linkplain #squeezed noted} and the whole layout tried again with it routed first.
         */
        private void placeTunnel(TunnelKind kind, Map<String, Object> parameters, GridPoint pin, int net,
                                 boolean joinsTheNet) {
            String typeId = kind.typeId();
            ComponentType type = registry.require(typeId);
            List<Spot> spots = spotsAround(type, parameters, pin);
            // Tried with a unit of air around the tunnel and a short wire first; then a longer wire; then, where the
            // wires are dense, without the air.
            for (int round = 0; round < TUNNEL_ROUNDS.length; round++) {
                for (Spot spot : spots) {
                    if (spot.distance() > 0 && joinedTunnel(type, parameters, spot, pin, net, TUNNEL_ROUNDS[round][0],
                            TUNNEL_ROUNDS[round][1], joinsTheNet)) {
                        return;
                    }
                }
            }
            if (joinsTheNet && entranceOnTheWires(type, parameters, pin, net)) {
                return;
            }
            for (Spot spot : spots) {
                if (spot.distance() > 0 && spot.distance() <= RIP_TUNNEL_SEARCH
                        && tunnelTakingBack(type, parameters, spot, pin, net, joinsTheNet)) {
                    return;
                }
            }
            squeezed.add(net);
            addTunnel(type, parameters, spots.getFirst(), net);
        }

        /**
         * An entrada by any point of its net's wires when there is no room by the driver: the net already reaches
         * other parts, and the entrada may hang from it anywhere (the points nearest the driver first, a few units
         * apart, never where another net's wire crosses).
         */
        private boolean entranceOnTheWires(ComponentType type, Map<String, Object> parameters, GridPoint driver,
                                           int net) {
            List<GridPoint> anchors = new ArrayList<>();
            for (Wire wire : wiresOf.getOrDefault(net, List.of())) {
                for (GridPoint point : GridOccupancy.pointsOf(wire.start(), wire.end())) {
                    if (occupancy.admitsPoint(point, net) && !partPoints.contains(point)
                            && anchors.stream().noneMatch(other -> distance(other, point) < ANCHOR_SPACING)) {
                        anchors.add(point);
                    }
                }
            }
            anchors.sort(Comparator.comparingInt(point -> distance(point, driver)));
            for (GridPoint anchor : anchors.subList(0, Math.min(MOST_ANCHORS, anchors.size()))) {
                for (Spot spot : spotsAround(type, parameters, anchor)) {
                    if (spot.distance() > 0 && spot.distance() <= RIP_TUNNEL_SEARCH && joinedTunnel(type, parameters,
                            spot, anchor, net, TUNNEL_ROUNDS[0][0], TUNNEL_ROUNDS[0][1], true)) {
                        return true;
                    }
                }
            }
            return false;
        }

        /**
         * A tunnel at {@code spot} joined to {@code pin} by a short wire, taking back the few nets whose wires stand
         * on its place or its way (they are routed again after); false when anything else is in the way.
         */
        private boolean tunnelTakingBack(ComponentType type, Map<String, Object> parameters, Spot spot, GridPoint pin,
                                         int net, boolean joinsTheNet) {
            Bounds box = boxOf(type, parameters, spot);
            Optional<Set<Integer>> onThePlace = netsOn(box);
            if (onThePlace.isEmpty()) {
                return false;
            }
            Optional<List<GridPoint>> path = router.route(pin, net, spot.pin()::equals, grown(pin, spot.pin(), 2),
                    point -> distance(point, spot.pin()), loose);
            if (path.isEmpty() || !staysOutOf(path.get(), box, spot.pin())) {
                return false;
            }
            return drawTakingBack(path.get(), net, onThePlace.get(),
                    () -> drawTunnel(type, parameters, spot, path.get(), net, joinsTheNet));
        }

        /** A tunnel at {@code spot} and its short wire {@code path}; the tunnel's pin joins the net when it leads out. */
        private void drawTunnel(ComponentType type, Map<String, Object> parameters, Spot spot, List<GridPoint> path,
                                int net, boolean joinsTheNet) {
            addTunnel(type, parameters, spot, net);
            addPath(path, net);
            if (joinsTheNet) {
                anchor(spot.pin(), net);
            }
        }

        /** The nets whose wires lie in {@code box}; empty when a part, a pin or a net that stays lies there. */
        private Optional<Set<Integer>> netsOn(Bounds box) {
            Set<Integer> nets = new LinkedHashSet<>();
            for (int x = box.x(); x <= box.maximumX(); x++) {
                for (int y = box.y(); y <= box.maximumY(); y++) {
                    GridPoint point = new GridPoint(x, y);
                    Set<Integer> here = occupancy.netsAt(point);
                    if (fixedOwner.containsKey(point) || !here.stream().allMatch(this::mayRip)) {
                        return Optional.empty();
                    }
                    nets.addAll(here);
                }
            }
            return Optional.of(nets);
        }

        /**
         * Whether a tunnel fits at {@code spot} with a unit of air around it and a short wire (within {@code margin}
         * of the two pins) from {@code pin}; if so, both are drawn.
         */
        private boolean joinedTunnel(ComponentType type, Map<String, Object> parameters, Spot spot, GridPoint pin,
                                     int net, int margin, int air, boolean joinsTheNet) {
            Bounds box = boxOf(type, parameters, spot);
            if (!isEmpty(box, air)) {
                return false;
            }
            Optional<List<GridPoint>> path = router.route(pin, net, spot.pin()::equals,
                    grown(pin, spot.pin(), margin), point -> distance(point, spot.pin()));
            if (path.isEmpty() || !staysOutOf(path.get(), box, spot.pin())) {
                return false;
            }
            drawTunnel(type, parameters, spot, path.get(), net, joinsTheNet);
            return true;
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
            int body = newBodyNet();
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
            fix(spot.pin(), net);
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
        private boolean isEmpty(Bounds box, int air) {
            int probe = nextBodyNet - 1;
            for (int x = box.x() - air; x <= box.maximumX() + air; x++) {
                for (int y = box.y() - air; y <= box.maximumY() + air; y++) {
                    if (!occupancy.admitsPoint(new GridPoint(x, y), probe)) {
                        return false;
                    }
                }
            }
            return true;
        }

        /**
         * The signal's Verilog name; with none (a gate-level net Yosys did not name), {@code y[3]·1} after the nearest
         * signal that has one ({@link TunnelNaming}); a made-up one from its driver only when none is near. Never a
         * Verilog name, never one already taken by another tunnel.
         */
        private String tunnelName(BusGlue.Signal signal) {
            String name = names.nameOf(signal.bits());
            if (!name.isEmpty()) {
                return name;
            }
            Optional<String> near = naming.nearestPublicName(signal);
            String base = near.orElseGet(() ->
                    nodes.get(signal.driver().part()).part().map(VerilogPart::typeId).orElse("signal")
                            .replace('-', '_'));
            String separator = near.isPresent() ? "·" : "_";
            int number = 1;
            while (names.isVerilogName(base + separator + number) || tunnelNames.contains(base + separator + number)) {
                number++;
            }
            return base + separator + number;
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

    /**
     * A wire looked for, or empty; and whether it costs more than a tunnel is worth: it would be longer than
     * {@value #LONGEST_SEARCHED_WIRE}, its search gave up at its budget, or the attempt has spent its whole budget for
     * wires. A wider search, or one through other wires, would cost more still, so the pin gets a tunnel right away.
     */
    private record Searched(Optional<List<GridPoint>> path, boolean tooCostly) {
        static final Searched TOO_COSTLY = new Searched(Optional.empty(), true);
    }

    /** Where a tunnel could go: its position and rotation, where its pin lands, and how far that is. */
    private record Spot(GridPoint position, Rotation rotation, GridPoint pin, int distance) {
    }

    /**
     * The room an attempt gives: gaps as narrow as the wires in them need once the rows are known
     * ({@code packedGaps}), or a track for every signal turning in each; plus free columns in every gap and free rows
     * between the parts of a column.
     */
    private record Room(boolean packedGaps, int extraGap, int extraRows) {
        static final Room PACKED = new Room(true, 0, 0);
        static final Room A_TRACK_PER_SIGNAL = new Room(false, 0, 0);

        Room withExtraGap(int columns) {
            return new Room(packedGaps, columns, extraRows);
        }

        Room withExtraRows(int rows) {
            return new Room(packedGaps, extraGap, rows);
        }
    }

    /** The rows a vertical wire runs over, both ends included; one row is a straight wire, which needs no track. */
    private record Span(int first, int last) {
        Span(int first, int last) {
            this.first = Math.min(first, last);
            this.last = Math.max(first, last);
        }

        Span union(Span other) {
            return new Span(Math.min(first, other.first), Math.max(last, other.last));
        }

        boolean isStraight() {
            return first == last;
        }
    }

    /**
     * The most of {@code spans} over any one row: the tracks they need side by side, since spans that share no row
     * fit in one track (the left-edge packing of intervals uses exactly that many). Spans that only touch end to end
     * share a row, so a corner of one never meets the other's.
     */
    private static int mostOverlapping(List<Span> spans) {
        List<int[]> changes = new ArrayList<>();
        for (Span span : spans) {
            if (!span.isStraight()) {
                changes.add(new int[] {span.first(), 1});
                changes.add(new int[] {span.last() + 1, -1});
            }
        }
        changes.sort(Comparator.<int[]>comparingInt(change -> change[0]).thenComparingInt(change -> change[1]));
        int most = 0;
        int current = 0;
        for (int[] change : changes) {
            current += change[1];
            most = Math.max(most, current);
        }
        return most;
    }

    /** A node is on signal {@code signal} at {@code endpoint}. */
    private record Membership(int signal, BusGlue.Endpoint endpoint) {
    }

    /** The steps from {@code point} to the nearest point of {@code box}. */
    private static int distanceTo(Bounds box, GridPoint point) {
        int outsideX = Math.max(0, Math.max(box.x() - point.x(), point.x() - box.maximumX()));
        int outsideY = Math.max(0, Math.max(box.y() - point.y(), point.y() - box.maximumY()));
        return outsideX + outsideY;
    }

    /** The box around two points, {@code margin} units bigger on every side. */
    private static Bounds grown(GridPoint first, GridPoint second, int margin) {
        Bounds box = Bounds.of(first, second);
        return new Bounds(box.x() - margin, box.y() - margin, box.width() + 2 * margin, box.height() + 2 * margin);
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
