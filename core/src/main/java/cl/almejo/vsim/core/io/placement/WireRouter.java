package cl.almejo.vsim.core.io.placement;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Finds the wire that joins a pin to its net on VSim's grid without touching another net ({@link GridOccupancy}):
 * the cheapest path in grid steps, each bend costing {@link #BEND_COST} more, that may cross other wires only at a
 * right angle and goes straight through a crossing. The result is the path's corners, from the start to the goal.
 */
public final class WireRouter {

    /** A bend costs as much as this many steps, so the wire takes few of them (an L where it can). */
    private static final int BEND_COST = 3;
    /** How far beyond what is drawn a wire may go around something. */
    private static final int MARGIN = 10;
    /** A search that has looked at this many places gives up (the pin is left unconnected and noted). */
    private static final int MOST_STATES = 400_000;
    private static final int[][] DIRECTIONS = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
    private static final int START = DIRECTIONS.length;
    /** {@link Passage#cost} of a place a wire may not pass. */
    public static final int BLOCKED = -1;

    /**
     * The order places are looked at in: the cheapest estimate first (a step's {@code priority}) and, among equal
     * ones, the farthest along. Every L-shaped way across an empty box costs the same, so without the second rule
     * the search looked at the whole box before reaching the goal (a quarter of a million places for one long wire
     * of a 32-bit design in gates); with it, it follows one way to the end. A search with no estimate (zero) is not
     * changed by it: its priority is its cost.
     */
    private static final Comparator<Step> BEST_FIRST = Comparator.comparingInt(Step::priority)
            .thenComparing(Comparator.comparingInt(Step::cost).reversed());

    private final GridOccupancy occupancy;
    private long statesSearched;
    /** The grid's own rules: a place another net takes may not be passed. */
    private final Passage strict;

    public WireRouter(GridOccupancy occupancy) {
        this.occupancy = occupancy;
        this.strict = new Passage() {
            @Override
            public int cost(GridPoint point, int net, boolean horizontal) {
                return occupancy.admitsPassage(point, net, horizontal) ? 0 : BLOCKED;
            }

            @Override
            public boolean isCrossing(GridPoint point, int net) {
                return occupancy.isCrossing(point, net);
            }
        };
    }

    /**
     * What a wire may pass and at what extra cost: the grid's rules, or looser ones that let a wire through others
     * at a price (the wires it goes through are then taken back and routed again).
     */
    public interface Passage {
        /** The extra steps passing {@code point} {@code horizontal}ly costs a wire of {@code net}; {@link #BLOCKED}. */
        int cost(GridPoint point, int net, boolean horizontal);

        /** Whether another net's wire crosses {@code point}: a wire there goes straight on and may not end. */
        boolean isCrossing(GridPoint point, int net);
    }

    /**
     * How far one search may go: a wire longer than {@code longestWire} steps is not wanted (a tunnel is better, so
     * the search does not look past it), and the search gives up after looking at {@code mostStates} places (each
     * place counted once per way in), so a pin with no way costs a known amount however big the drawing is.
     */
    public record Limits(int longestWire, int mostStates) {
        /** The longest wire and the most places of a search that is only bounded by its area. */
        public static final Limits NONE = new Limits(Integer.MAX_VALUE, MOST_STATES);

        public Limits {
            if (longestWire < 0 || mostStates < 1) {
                throw new IllegalArgumentException("limits " + longestWire + ", " + mostStates);
            }
        }
    }

    /**
     * One wire to look for: from {@code start}, a wire of {@code net}, to the first point {@code goal} accepts (that
     * no other net's wire crosses), inside {@code area}, under {@code passage}'s rules and within {@code limits}.
     * {@code estimate} never says more steps than a point really needs to reach the goal (zero always works), nor
     * more than the wire still needs, since the search leaves out the places from which the wire would be too long;
     * the closer it is, the fewer places the search looks at, and the wire found is as short.
     */
    public record Search(GridPoint start, int net, Predicate<GridPoint> goal, Bounds area,
                         ToIntFunction<GridPoint> estimate, Passage passage, Limits limits) {
        public Search {
            Objects.requireNonNull(start, "start");
            Objects.requireNonNull(goal, "goal");
            Objects.requireNonNull(area, "area");
            Objects.requireNonNull(estimate, "estimate");
            Objects.requireNonNull(passage, "passage");
            Objects.requireNonNull(limits, "limits");
        }
    }

    /**
     * What one search found: the wire's corners, from the start to the goal, or empty; how many places it looked at;
     * and whether it found no way because it reached its {@link Limits#mostStates()} with places still to look at
     * (rather than having looked at every place it could reach).
     */
    public record Outcome(Optional<List<GridPoint>> corners, int states, boolean stoppedAtItsBudget) {
        public Outcome {
            Objects.requireNonNull(corners, "corners");
        }
    }

    /** A place the search reached: its slot in the {@link StateTable}, its cost so far and its estimate. */
    private record Step(int slot, int cost, int length, int priority) {
    }

    /** One search as the loop runs it: {@code allowed} says which places it may enter. */
    private record Walk(GridPoint start, int net, Predicate<GridPoint> goal, Predicate<GridPoint> allowed,
                        Limits limits, ToIntFunction<GridPoint> estimate, Passage passage) {
    }

    /**
     * The corners of a wire of {@code net} from {@code start} to the first point {@code goal} accepts (that no other
     * net's wire crosses), or empty when there is none nearby.
     */
    public Optional<List<GridPoint>> route(GridPoint start, int net, Predicate<GridPoint> goal) {
        return walk(new Walk(start, net, goal, point -> occupancy.isNear(point, MARGIN), Limits.NONE, point -> 0,
                strict)).corners();
    }

    /**
     * Like {@link #route(GridPoint, int, Predicate)}, but the wire stays inside {@code area}: a search that cannot
     * get out of a small box gives up after looking at no more than the box's places (each way in), so a pin with no
     * way costs little. {@code estimate} is as {@link Search} says.
     */
    public Optional<List<GridPoint>> route(GridPoint start, int net, Predicate<GridPoint> goal, Bounds area,
                                           ToIntFunction<GridPoint> estimate) {
        return route(start, net, goal, area, estimate, strict);
    }

    /** Like {@link #route(GridPoint, int, Predicate, Bounds, ToIntFunction)}, under {@code passage}'s rules. */
    public Optional<List<GridPoint>> route(GridPoint start, int net, Predicate<GridPoint> goal, Bounds area,
                                           ToIntFunction<GridPoint> estimate, Passage passage) {
        return search(new Search(start, net, goal, area, estimate, passage, Limits.NONE)).corners();
    }

    /**
     * The wire {@code search} asks for, staying inside its area: no corners when the only ways are longer than
     * {@link Limits#longestWire()} or the search looked at {@link Limits#mostStates()} places (or every place of the
     * area, each way in) without finding one.
     */
    public Outcome search(Search search) {
        Bounds area = search.area();
        long places = (long) (area.width() + 1) * (area.height() + 1) * DIRECTIONS.length + 1;
        Limits limits = search.limits();
        Outcome outcome = walk(new Walk(search.start(), search.net(), search.goal(), area::contains,
                new Limits(limits.longestWire(), (int) Math.min(limits.mostStates(), places)), search.estimate(),
                search.passage()));
        return new Outcome(outcome.corners(), outcome.states(),
                outcome.corners().isEmpty() && outcome.states() >= limits.mostStates());
    }

    /** The grid's own rules ({@link GridOccupancy}): a place another net takes may not be passed. */
    public Passage gridRules() {
        return strict;
    }

    /** How many places the searches of this router have looked at, all together. */
    public long statesSearched() {
        return statesSearched;
    }

    /** The search {@code walk} asks for; whether it stopped at its budget is for {@link #search} to say. */
    private Outcome walk(Walk walk) {
        StateTable states = new StateTable();
        Optional<List<GridPoint>> corners;
        try {
            corners = walk(walk, states);
        } finally {
            statesSearched += states.size();
        }
        return new Outcome(corners, states.size(), false);
    }

    // Loops and a table of primitives, not maps of records: a long wire of a big design looks at tens of thousands
    // of places. The order the places are looked at in is the same as with maps (the same queue, the same steps).
    private Optional<List<GridPoint>> walk(Walk walk, StateTable states) {
        GridPoint start = walk.start();
        int net = walk.net();
        Predicate<GridPoint> goal = walk.goal();
        int mostStates = walk.limits().mostStates();
        Passage passage = walk.passage();
        PriorityQueue<Step> pending = new PriorityQueue<>(BEST_FIRST);
        int first = states.add(start, START, 0, StateTable.NONE);
        pending.add(new Step(first, 0, 0, walk.estimate().applyAsInt(start)));
        while (!pending.isEmpty() && states.size() < mostStates) {
            Step step = pending.poll();
            int slot = step.slot();
            if (step.cost() > states.cost(slot)) {
                continue;
            }
            GridPoint point = states.point(slot);
            if (!point.equals(start) && goal.test(point) && !passage.isCrossing(point, net)) {
                return Optional.of(corners(slot, states));
            }
            expand(walk, states, pending, step, point);
        }
        return Optional.empty();
    }

    /** Queues the places next to {@code point}, the place {@code step} reached, that a wire may go on to. */
    private static void expand(Walk walk, StateTable states, PriorityQueue<Step> pending, Step step,
                               GridPoint point) {
        int net = walk.net();
        Predicate<GridPoint> allowed = walk.allowed();
        int longestWire = walk.limits().longestWire();
        ToIntFunction<GridPoint> estimate = walk.estimate();
        Passage passage = walk.passage();
        int slot = step.slot();
        int heading = states.heading(slot);
        boolean crossing = heading != START && passage.isCrossing(point, net);
        for (int direction = 0; direction < DIRECTIONS.length; direction++) {
            if (crossing && direction != heading) {
                continue;
            }
            GridPoint next = point.translate(DIRECTIONS[direction][0], DIRECTIONS[direction][1]);
            int passing = allowed.test(next) ? passage.cost(next, net, direction % 2 == 0) : BLOCKED;
            if (passing < 0) {
                continue;
            }
            int left = estimate.applyAsInt(next);
            int length = step.length() + 1;
            if ((long) length + left > longestWire) {
                continue;
            }
            boolean bends = heading != START && direction != heading;
            int cost = step.cost() + 1 + passing + (bends ? BEND_COST : 0);
            int nextSlot = states.slotOf(next, direction);
            if (nextSlot == StateTable.NONE) {
                nextSlot = states.add(next, direction, cost, slot);
            } else if (cost < states.cost(nextSlot)) {
                states.update(nextSlot, cost, slot);
            } else {
                continue;
            }
            pending.add(new Step(nextSlot, cost, length, cost + left));
        }
    }

    /** The start, every bend and the goal of the path that ends at {@code last}. */
    private static List<GridPoint> corners(int last, StateTable states) {
        List<GridPoint> corners = new ArrayList<>();
        corners.add(states.point(last));
        int current = last;
        int before = states.previous(current);
        while (before != StateTable.NONE) {
            if (states.heading(before) == START || states.heading(before) != states.heading(current)) {
                corners.add(states.point(before));
            }
            current = before;
            before = states.previous(current);
        }
        Collections.reverse(corners);
        return corners;
    }

    /**
     * The places one search reached, each with the way in, its cheapest cost so far and the place it came from: an
     * open-addressing table of primitives, which a search fills and reads millions of times in a big design.
     */
    private static final class StateTable {
        /** No slot: a place not reached yet, or the start's previous place. */
        static final int NONE = -1;
        private static final int FIRST_CAPACITY = 1 << 10;
        /** Spreads the keys over the table (the golden ratio's 64-bit constant, as Fibonacci hashing uses). */
        private static final long SPREAD = 0x9E3779B97F4A7C15L;
        /** Bits of the key that hold the heading (a direction, or the start). */
        private static final int HEADING_BITS = 3;
        /** Bits of the key that hold the row, above the heading. */
        private static final int ROW_BITS = 31;

        /** For each bucket of the hash, the slot of the place it holds, or {@link #NONE}. */
        private int[] buckets = filledBuckets(FIRST_CAPACITY);
        private long[] keys = new long[FIRST_CAPACITY / 2];
        private GridPoint[] points = new GridPoint[FIRST_CAPACITY / 2];
        private int[] costs = new int[FIRST_CAPACITY / 2];
        private int[] previous = new int[FIRST_CAPACITY / 2];
        private int size;

        int size() {
            return size;
        }

        GridPoint point(int slot) {
            return points[slot];
        }

        int heading(int slot) {
            return (int) (keys[slot] & ((1 << HEADING_BITS) - 1));
        }

        int cost(int slot) {
            return costs[slot];
        }

        int previous(int slot) {
            return previous[slot];
        }

        /** The slot of {@code point} entered {@code heading}-wise, or {@link #NONE}. */
        int slotOf(GridPoint point, int heading) {
            long key = keyOf(point, heading);
            for (int bucket = bucketOf(key); ; bucket = (bucket + 1) & (buckets.length - 1)) {
                int slot = buckets[bucket];
                if (slot == NONE || keys[slot] == key) {
                    return slot;
                }
            }
        }

        /** Adds a place not in the table yet; its slot. */
        int add(GridPoint point, int heading, int cost, int from) {
            if (size == keys.length) {
                grow();
            }
            int slot = size++;
            keys[slot] = keyOf(point, heading);
            points[slot] = point;
            costs[slot] = cost;
            previous[slot] = from;
            place(slot);
            return slot;
        }

        void update(int slot, int cost, int from) {
            costs[slot] = cost;
            previous[slot] = from;
        }

        private void place(int slot) {
            int bucket = bucketOf(keys[slot]);
            while (buckets[bucket] != NONE) {
                bucket = (bucket + 1) & (buckets.length - 1);
            }
            buckets[bucket] = slot;
        }

        /** Twice the room; the table is kept at most half full, so a probe finds a free bucket soon. */
        private void grow() {
            int capacity = keys.length * 2;
            keys = Arrays.copyOf(keys, capacity);
            points = Arrays.copyOf(points, capacity);
            costs = Arrays.copyOf(costs, capacity);
            previous = Arrays.copyOf(previous, capacity);
            buckets = filledBuckets(capacity * 2);
            for (int slot = 0; slot < size; slot++) {
                place(slot);
            }
        }

        private int bucketOf(long key) {
            return (int) ((key * SPREAD) >>> (Long.SIZE - Integer.numberOfTrailingZeros(buckets.length)));
        }

        /** Column, row and heading in one number (a drawing is far smaller than 2²⁸ units across). */
        private static long keyOf(GridPoint point, int heading) {
            return ((long) point.x() << (ROW_BITS + HEADING_BITS))
                    + ((long) point.y() << HEADING_BITS) + heading;
        }

        private static int[] filledBuckets(int capacity) {
            int[] buckets = new int[capacity];
            Arrays.fill(buckets, NONE);
            return buckets;
        }
    }
}
