package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.geometry.GridPoint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * Where each part of a Verilog layout sits: its column's left edge (a column as wide as its widest part or label, a
 * gap after it as wide as its vertical wires need, plus air) and its row (the height lining its pins up with the pins
 * they connect to, the least squares under the column's order).
 */
final class ColumnsAndRows {

    /** Free columns of air in every gap, besides one track per signal crossing it. */
    private static final int GAP_AIR = 3;
    /** Free rows between two parts of a column. */
    private static final int ROW_GAP = 2;
    /** More free rows under a part whose bottom pins are wired, or over one whose top pins are. */
    private static final int EDGE_PIN_ROOM = 2;
    /** Puts the wires to top- and bottom-edge pins above and below every side one when ordering the inputs. */
    private static final double EDGE_KEY = 1_000_000;
    /** Rounds of the up and down sweeps that line the parts up. */
    private static final int ALIGNING_ROUNDS = 6;

    /** The side a sweep starts from, and the side of a part whose partners it lines the part up with. */
    private enum Side { LEFT, RIGHT }

    /** A part's top or bottom edge. */
    private enum Edge { TOP, BOTTOM }

    /** A node is on signal {@code signal} at {@code endpoint}. */
    private record Membership(int signal, BusGlue.Endpoint endpoint) {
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

    private final List<LayoutNode> nodes;
    private final List<List<Integer>> columns;
    private final List<BusGlue.Signal> signals;
    private final VerilogLayout.Room room;
    private final Runnable checkCancelled;
    private final int[] columnOf;
    private final int[] left;
    private final int[] top;
    /** For each node, the signals it is on and its endpoint in each (the sweeps look them up often). */
    private final List<List<Membership>> memberships = new ArrayList<>();

    /**
     * The parts of {@code nodes} in {@code columns} (whose order the placement may change: the inputs' and the
     * outputs' columns are sorted by the pins they feed), joined as {@code signals} say, with {@code room}.
     */
    ColumnsAndRows(List<LayoutNode> nodes, List<List<Integer>> columns, List<BusGlue.Signal> signals,
                   VerilogLayout.Room room, Runnable checkCancelled) {
        this.nodes = nodes;
        this.columns = columns;
        this.signals = signals;
        this.room = room;
        this.checkCancelled = checkCancelled;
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
            for (BusGlue.Endpoint endpoint : VerilogLayout.endpointsOf(signals.get(signal))) {
                memberships.get(endpoint.part()).add(new Membership(signal, endpoint));
            }
        }
    }

    /**
     * Places every part: the columns with a track per signal turning in each gap, the rows, the ends' order, the
     * rows again; with packed gaps, the columns again with the tracks the rows need.
     */
    void place() {
        placeColumns(crossings());
        rowsOf();
        orderTheEnds();
        rowsOf();
        if (room.packedGaps()) {
            placeColumns(tracks());
        }
    }

    List<LayoutNode> nodes() {
        return nodes;
    }

    List<BusGlue.Signal> signals() {
        return signals;
    }

    /** The top left corner of {@code node}'s body. */
    GridPoint position(int node) {
        return new GridPoint(left[node], top[node]);
    }

    GridPoint pinPoint(int node, int pin) {
        return position(node).plus(nodes.get(node).pins().get(pin).position());
    }

    GridPoint pinPoint(BusGlue.Endpoint endpoint) {
        return pinPoint(endpoint.part(), nodes.get(endpoint.part()).pinIndex(endpoint.pin()));
    }

    /** The lowest row a part reaches between columns {@code fromX} and {@code toX}; 0 with none. */
    int lowestPartRow(int fromX, int toX) {
        int lowest = 0;
        for (int node = 0; node < nodes.size(); node++) {
            int right = left[node] + nodes.get(node).footprint();
            if (right >= fromX && left[node] <= toX) {
                lowest = Math.max(lowest, top[node] + nodes.get(node).height());
            }
        }
        return lowest;
    }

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
            x += width + GAP_AIR + room.extraGap() + tracks[column];
        }
    }

    /**
     * Where a part sits across its column: the inputs flush right (their pins in a line), the rest flush left;
     * a label wider than its part pushes the part right by half the difference.
     */
    private static int offsetInColumn(LayoutNode node, int columnWidth, int column) {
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
        return spans.stream().mapToInt(ColumnsAndRows::mostOverlapping).toArray();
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

    /**
     * The rows: sweeps right and left that move each part to the height lining its side pins up with the pins
     * they connect to on one side, keeping the column's order and gaps ({@link #settle}); a last sweep to the
     * right, so the data flow wins. The first sweep stacks each column from the top.
     */
    private void rowsOf() {
        for (int round = 0; round < ALIGNING_ROUNDS; round++) {
            sweep(Side.LEFT);
            sweep(Side.RIGHT);
        }
        sweep(Side.LEFT);
        int highest = IntStream.range(0, nodes.size()).map(node -> top[node] - nodes.get(node).labelRows())
                .min().orElse(0);
        for (int node = 0; node < nodes.size(); node++) {
            top[node] -= highest;
        }
    }

    /** Settles every column, starting from the one on side {@code from}, each against its partners on that side. */
    private void sweep(Side from) {
        checkCancelled.run();
        for (int step = 0; step < columns.size(); step++) {
            int column = from == Side.LEFT ? step : columns.size() - 1 - step;
            settle(columns.get(column), from);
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
            for (BusGlue.Endpoint other : VerilogLayout.endpointsOf(signals.get(membership.signal()))) {
                if (other.part() != node) {
                    sum += meetingKey(other);
                    count++;
                }
            }
        }
        return count == 0 ? Optional.empty() : Optional.of(sum / count);
    }

    private double meetingKey(BusGlue.Endpoint endpoint) {
        LayoutNode node = nodes.get(endpoint.part());
        PinSpec pin = pin(endpoint);
        if (node.isOnSide(pin)) {
            return rowToMeet(endpoint);
        }
        int x = left[endpoint.part()] + pin.position().x();
        return pin.position().y() == 0 ? -EDGE_KEY - x : EDGE_KEY + x;
    }

    /**
     * Moves the parts of {@code column} as near as the order and the gaps allow to their wished heights (the
     * mean of what lines up each side pin with its partners on side {@code partners}): the least squares under
     * «each part at least its gap below the one above», solved by pooling adjacent violators.
     */
    private void settle(List<Integer> column, Side partners) {
        int count = column.size();
        double[] wished = new double[count];
        int[] offsets = new int[count];
        for (int position = 0; position < count; position++) {
            int node = column.get(position);
            if (position > 0) {
                LayoutNode above = nodes.get(column.get(position - 1));
                offsets[position] = offsets[position - 1] + above.height() + spacing(above, nodes.get(node))
                        + room.extraRows();
            }
            wished[position] = wishedTop(node, partners).orElse((double) top[node]) - offsets[position];
        }
        double[] pooled = pooledNonDecreasing(wished);
        for (int position = 0; position < count; position++) {
            top[column.get(position)] = (int) Math.round(pooled[position]) + offsets[position];
        }
    }

    /** The rows between two parts of a column, the lower one's label included. */
    private static int spacing(LayoutNode above, LayoutNode below) {
        int rows = ROW_GAP + below.labelRows();
        if (hasWiredEdgePin(above, Edge.BOTTOM) || hasWiredEdgePin(below, Edge.TOP)) {
            rows += EDGE_PIN_ROOM;
        }
        return rows;
    }

    private static boolean hasWiredEdgePin(LayoutNode node, Edge edge) {
        int row = edge == Edge.TOP ? 0 : node.height();
        return node.pins().stream().anyMatch(pin -> pin.position().y() == row && !node.isOnSide(pin));
    }

    /** The top that lines {@code node}'s side pins up with their partners on side {@code partners}; empty with none. */
    private Optional<Double> wishedTop(int node, Side partners) {
        double sum = 0;
        int count = 0;
        for (Membership membership : memberships.get(node)) {
            PinSpec ownPin = pin(membership.endpoint());
            if (!nodes.get(node).isOnSide(ownPin)) {
                continue;
            }
            for (BusGlue.Endpoint other : VerilogLayout.endpointsOf(signals.get(membership.signal()))) {
                int otherColumn = columnOf[other.part()];
                boolean onSide = partners == Side.LEFT ? otherColumn < columnOf[node] : otherColumn > columnOf[node];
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
        LayoutNode node = nodes.get(endpoint.part());
        PinSpec pin = pin(endpoint);
        int row = top[endpoint.part()] + pin.position().y();
        if (node.isOnSide(pin)) {
            return row;
        }
        return pin.position().y() == 0 ? row - 1 : row + 1;
    }

    private PinSpec pin(BusGlue.Endpoint endpoint) {
        LayoutNode node = nodes.get(endpoint.part());
        return node.pins().get(node.pinIndex(endpoint.pin()));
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
