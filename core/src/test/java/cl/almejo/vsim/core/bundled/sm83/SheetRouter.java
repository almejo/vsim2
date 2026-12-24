package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.TextLabel;
import cl.almejo.vsim.core.document.Wire;
import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.netlist.PinRef;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Draws the wires of a sheet: for every net the cheapest orthogonal path (short, few corners, few crossings, away
 * from other wires) that goes around the parts and their labels and never touches another net. A net that cannot be
 * drawn goes first on the next try. The sheet is a grid of cells, one per grid point, and nets are numbered from 1.
 */
final class SheetRouter {

    private static final int MARGIN = 14;
    private static final int TURN_COST = 4;
    private static final int CROSS_COST = 3;
    private static final int CROWD_COST = 2;
    private static final int TRIES = 80;
    /** Grid units a character of a label takes, on the generous side. */
    private static final double CHARACTER_WIDTH = 0.85;
    private static final int LABEL_HEIGHT = 2;
    /** East, south, west and north, numbered 0 to 3. */
    private static final int DIRECTIONS = 4;


    private final CircuitBuilder builder;
    private final Map<PinRef, List<PinRef>> nets = new LinkedHashMap<>();
    private final Map<PinRef, GridPoint> pinPoints = new HashMap<>();
    private final Map<PinRef, Integer> outwards = new HashMap<>();
    private final List<int[]> areas = new ArrayList<>();
    private final Map<PinRef, Integer> numbers = new HashMap<>();
    private int left = Integer.MAX_VALUE;
    private int top = Integer.MAX_VALUE;
    private int right = Integer.MIN_VALUE;
    private int bottom = Integer.MIN_VALUE;
    private int width;
    private int[] offsets;
    /** Cells no wire enters: parts, labels and pins. */
    private boolean[] closed;

    /** What is drawn so far in one try: which net runs through each cell each way, and ends or turns there. */
    private static final class Drawn {
        private final int[] horizontal;
        private final int[] vertical;
        private final boolean[] vertex;
        private final boolean[] rightEdge;
        private final boolean[] downEdge;
        private final Map<Integer, List<Integer>> trees = new HashMap<>();
        private final List<List<GridPoint>> paths = new ArrayList<>();

        private Drawn(int cells) {
            horizontal = new int[cells];
            vertical = new int[cells];
            vertex = new boolean[cells];
            rightEdge = new boolean[cells];
            downEdge = new boolean[cells];
        }

        private boolean has(int net, int cell) {
            return horizontal[cell] == net || vertical[cell] == net;
        }

        private boolean foreign(int net, int cell) {
            return horizontal[cell] != 0 && horizontal[cell] != net || vertical[cell] != 0 && vertical[cell] != net;
        }
    }

    SheetRouter(CircuitBuilder builder) {
        this.builder = builder;
    }

    /** Means to join the two pins; all the targets of one source make one net. */
    void join(Component source, int sourcePin, Component target, int targetPin) {
        nets.computeIfAbsent(new PinRef(source.id(), sourcePin), ignored -> new ArrayList<>())
                .add(new PinRef(target.id(), targetPin));
        builder.link(source, sourcePin, target, targetPin);
    }

    /** Draws every net. */
    void routeAll() {
        survey();
        List<PinRef> order = new ArrayList<>(nets.keySet());
        order.sort(Comparator.comparingInt(this::span));
        order.forEach(source -> numbers.put(source, numbers.size() + 1));
        PinRef failed = null;
        for (int attempt = 0; attempt < TRIES; attempt++) {
            Drawn drawn = stubs();
            failed = draw(drawn, order);
            if (failed == null) {
                drawn.paths.forEach(path -> builder.route(path.toArray(GridPoint[]::new)));
                return;
            }
            order.remove(failed);
            order.addFirst(failed);
        }
        throw new IllegalStateException(builder.document().name() + ": no way to draw the net of " + describe(failed)
                + " to " + nets.get(failed).stream().map(this::describe).toList());
    }

    private String describe(PinRef pin) {
        Component component = builder.document().component(pin.componentId()).orElseThrow();
        return component.typeId() + " «" + component.label() + "» pin " + pin.pinIndex() + " at " + pinPoints.get(pin);
    }

    private int span(PinRef source) {
        GridPoint start = pinPoints.get(source);
        return nets.get(source).stream().map(pinPoints::get)
                .mapToInt(point -> Math.abs(point.x() - start.x()) + Math.abs(point.y() - start.y())).sum();
    }

    private void survey() {
        for (Component component : builder.document().components()) {
            ComponentType type = builder.registry().typeOf(component);
            Bounds body = type.bounds(component);
            block(body.x(), body.y(), body.x() + body.width(), body.y() + body.height());
            if (!component.label().isBlank()) {
                double half = component.label().length() * CHARACTER_WIDTH / 2;
                double center = body.x() + body.width() / 2.0;
                block((int) Math.floor(center - half), body.y() - LABEL_HEIGHT,
                        (int) Math.ceil(center + half), body.y() - 1);
            }
            for (int index = 0; index < type.pinCount(); index++) {
                GridPoint point = type.pinLocation(component, index);
                PinRef pin = new PinRef(component.id(), index);
                pinPoints.put(pin, point);
                outwards.put(pin, outward(body, point));
            }
        }
        for (TextLabel label : builder.document().labels()) {
            GridPoint point = label.position();
            block(point.x(), point.y() - 1, point.x() + (int) Math.ceil(label.text().length() * CHARACTER_WIDTH),
                    point.y() + LABEL_HEIGHT);
        }
        width = right - left + 1;
        closed = new boolean[width * (bottom - top + 1)];
        offsets = new int[] {1, width, -1, -width};
        areas.forEach(area -> {
            for (int y = area[1]; y <= area[3]; y++) {
                Arrays.fill(closed, cell(area[0], y), cell(area[2], y) + 1, true);
            }
        });
        pinPoints.values().forEach(point -> closed[cell(point)] = true);
    }

    private void block(int fromX, int fromY, int toX, int toY) {
        areas.add(new int[] {fromX, fromY, toX, toY});
        left = Math.min(left, fromX - MARGIN);
        top = Math.min(top, fromY - MARGIN);
        right = Math.max(right, toX + MARGIN);
        bottom = Math.max(bottom, toY + MARGIN);
    }

    private int cell(int x, int y) {
        return (y - top) * width + x - left;
    }

    private int cell(GridPoint point) {
        return cell(point.x(), point.y());
    }

    private GridPoint pointOf(int cell) {
        return new GridPoint(cell % width + left, cell / width + top);
    }

    private static int outward(Bounds body, GridPoint point) {
        if (point.x() == body.x()) {
            return 2;
        }
        if (point.x() == body.x() + body.width()) {
            return 0;
        }
        return point.y() == body.y() ? 3 : 1;
    }

    /** The wires already there (to tunnels): each belongs to the net of the pin it leaves. */
    private Drawn stubs() {
        Drawn drawn = new Drawn(closed.length);
        nets.keySet().forEach(source -> drawn.trees.put(numbers.get(source),
                new ArrayList<>(List.of(cell(pinPoints.get(source))))));
        int others = nets.size();
        for (Wire wire : builder.document().wires()) {
            int number = 0;
            for (PinRef source : nets.keySet()) {
                GridPoint point = pinPoints.get(source);
                if (wire.start().equals(point) || wire.end().equals(point)) {
                    number = numbers.get(source);
                }
            }
            occupy(drawn, number == 0 ? ++others : number, List.of(wire.start(), wire.end()));
        }
        return drawn;
    }

    private PinRef draw(Drawn drawn, List<PinRef> order) {
        for (PinRef source : order) {
            for (PinRef target : nets.get(source)) {
                List<GridPoint> path = search(drawn, source, target);
                if (path == null) {
                    return source;
                }
                drawn.paths.add(path);
                occupy(drawn, numbers.get(source), path);
            }
        }
        return null;
    }

    private void occupy(Drawn drawn, int net, List<GridPoint> corners) {
        for (int index = 1; index < corners.size(); index++) {
            int from = cell(corners.get(index - 1));
            int to = cell(corners.get(index));
            boolean flat = corners.get(index - 1).y() == corners.get(index).y();
            int step = flat ? 1 : width;
            drawn.vertex[from] = true;
            drawn.vertex[to] = true;
            for (int cell = Math.min(from, to); cell <= Math.max(from, to); cell += step) {
                (flat ? drawn.horizontal : drawn.vertical)[cell] = net;
                if (cell < Math.max(from, to)) {
                    (flat ? drawn.rightEdge : drawn.downEdge)[cell] = true;
                }
                if (drawn.trees.containsKey(net)) {
                    drawn.trees.get(net).add(cell);
                }
            }
        }
    }

    /** A* from the target to any cell of the net; a state is a cell and the way it was entered. */
    private List<GridPoint> search(Drawn drawn, PinRef source, PinRef target) {
        int net = numbers.get(source);
        int sourceCell = cell(pinPoints.get(source));
        int[] goal = boundsOf(drawn.trees.get(net));
        int first = cell(pinPoints.get(target)) * DIRECTIONS + outwards.get(target);
        int[] costs = new int[closed.length * DIRECTIONS];
        int[] previous = new int[closed.length * DIRECTIONS];
        Arrays.fill(costs, Integer.MAX_VALUE);
        costs[first] = 0;
        previous[first] = -1;
        PriorityQueue<long[]> queue = new PriorityQueue<>(Comparator.comparingLong((long[] entry) -> entry[0]));
        queue.add(new long[] {0, 0, first});
        while (!queue.isEmpty()) {
            long[] entry = queue.poll();
            int state = (int) entry[2];
            if (entry[1] > costs[state]) {
                continue;
            }
            int cell = state / DIRECTIONS;
            int entered = state % DIRECTIONS;
            if (state != first && (drawn.has(net, cell) || cell == sourceCell)) {
                return corners(previous, state);
            }
            boolean crossing = drawn.foreign(net, cell);
            for (int direction = 0; direction < DIRECTIONS; direction++) {
                boolean turn = direction != entered;
                if (direction == (entered + 2) % DIRECTIONS || turn && (crossing || state == first)) {
                    continue;
                }
                int next = cell + offsets[direction];
                if (!canEnter(drawn, net, source, cell, next, direction)) {
                    continue;
                }
                int reached = next * DIRECTIONS + direction;
                int cost = costs[state] + 1 + (turn ? TURN_COST : 0) + crowding(drawn, net, next, direction)
                        + (drawn.foreign(net, next) ? CROSS_COST : 0);
                if (cost < costs[reached]) {
                    costs[reached] = cost;
                    previous[reached] = state;
                    queue.add(new long[] {cost + distance(goal, next), cost, reached});
                }
            }
        }
        return null;
    }

    private int[] boundsOf(List<Integer> cells) {
        int[] bounds = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (int cell : cells) {
            bounds[0] = Math.min(bounds[0], cell % width);
            bounds[1] = Math.min(bounds[1], cell / width);
            bounds[2] = Math.max(bounds[2], cell % width);
            bounds[3] = Math.max(bounds[3], cell / width);
        }
        return bounds;
    }

    private int distance(int[] bounds, int cell) {
        int x = cell % width;
        int y = cell / width;
        return Math.max(0, Math.max(bounds[0] - x, x - bounds[2]))
                + Math.max(0, Math.max(bounds[1] - y, y - bounds[3]));
    }

    private boolean canEnter(Drawn drawn, int net, PinRef source, int from, int next, int direction) {
        boolean flat = direction % 2 == 0;
        int column = from % width + (flat ? 1 - direction : 0);
        if (column < 0 || column >= width || next < 0 || next >= closed.length
                || (flat ? drawn.rightEdge : drawn.downEdge)[Math.min(from, next)]) {
            return false;
        }
        boolean atSource = next == cell(pinPoints.get(source));
        if (atSource || drawn.has(net, next)) {
            return !drawn.foreign(net, next) && (!atSource || direction == (outwards.get(source) + 2) % DIRECTIONS);
        }
        if (closed[next]) {
            return false;
        }
        return !drawn.foreign(net, next)
                || !drawn.vertex[next] && (flat ? drawn.horizontal : drawn.vertical)[next] == 0;
    }

    /** A cost for running right next to another wire or a part: two units of air read better. */
    private int crowding(Drawn drawn, int net, int cell, int direction) {
        boolean flat = direction % 2 == 0;
        int[] along = flat ? drawn.horizontal : drawn.vertical;
        for (int side : new int[] {offsets[(direction + 1) % DIRECTIONS], offsets[(direction + 3) % DIRECTIONS]}) {
            int beside = cell + side;
            if (beside >= 0 && beside < closed.length
                    && (closed[beside] || along[beside] != 0 && along[beside] != net)) {
                return CROWD_COST;
            }
        }
        return 0;
    }

    private List<GridPoint> corners(int[] previous, int last) {
        List<GridPoint> path = new ArrayList<>();
        path.add(pointOf(last / DIRECTIONS));
        int state = last;
        while (previous[state] >= 0) {
            int before = previous[state];
            if (previous[before] < 0 || before % DIRECTIONS != state % DIRECTIONS) {
                path.add(pointOf(before / DIRECTIONS));
            }
            state = before;
        }
        return path;
    }
}
