package cl.almejo.vsim.core.io.placement;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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

    private final GridOccupancy occupancy;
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

    /** One place and the way the wire arrived there ({@link #START} at the start). */
    private record State(GridPoint point, int heading) {
    }

    private record Step(State state, int cost, int priority) {
    }

    /**
     * The corners of a wire of {@code net} from {@code start} to the first point {@code goal} accepts (that no other
     * net's wire crosses), or empty when there is none nearby.
     */
    public Optional<List<GridPoint>> route(GridPoint start, int net, Predicate<GridPoint> goal) {
        return search(start, net, goal, point -> occupancy.isNear(point, MARGIN), MOST_STATES, point -> 0, strict);
    }

    /**
     * Like {@link #route(GridPoint, int, Predicate)}, but the wire stays inside {@code area}: a search that cannot
     * get out of a small box gives up after looking at no more than the box's places (each way in), so a pin with no
     * way costs little. {@code estimate} never says more steps than a point really needs to reach the goal (zero
     * always works); the closer it is, the fewer places the search looks at, and the wire found is as short.
     */
    public Optional<List<GridPoint>> route(GridPoint start, int net, Predicate<GridPoint> goal, Bounds area,
                                           ToIntFunction<GridPoint> estimate) {
        return route(start, net, goal, area, estimate, strict);
    }

    /** Like {@link #route(GridPoint, int, Predicate, Bounds, ToIntFunction)}, under {@code passage}'s rules. */
    public Optional<List<GridPoint>> route(GridPoint start, int net, Predicate<GridPoint> goal, Bounds area,
                                           ToIntFunction<GridPoint> estimate, Passage passage) {
        long places = (long) (area.width() + 1) * (area.height() + 1) * DIRECTIONS.length + 1;
        return search(start, net, goal, area::contains, (int) Math.min(MOST_STATES, places), estimate, passage);
    }

    private Optional<List<GridPoint>> search(GridPoint start, int net, Predicate<GridPoint> goal,
                                             Predicate<GridPoint> allowed, int mostStates,
                                             ToIntFunction<GridPoint> estimate, Passage passage) {
        Map<State, Integer> costs = new HashMap<>();
        Map<State, State> previous = new HashMap<>();
        PriorityQueue<Step> pending = new PriorityQueue<>(Comparator.comparingInt(Step::priority));
        State first = new State(start, START);
        costs.put(first, 0);
        pending.add(new Step(first, 0, estimate.applyAsInt(start)));
        while (!pending.isEmpty() && costs.size() < mostStates) {
            Step step = pending.poll();
            State current = step.state();
            if (step.cost() > costs.get(current)) {
                continue;
            }
            if (!current.point().equals(start) && goal.test(current.point())
                    && !passage.isCrossing(current.point(), net)) {
                return Optional.of(corners(current, previous));
            }
            boolean crossing = current.heading() != START && passage.isCrossing(current.point(), net);
            for (int direction = 0; direction < DIRECTIONS.length; direction++) {
                if (crossing && direction != current.heading()) {
                    continue;
                }
                GridPoint next = current.point().translate(DIRECTIONS[direction][0], DIRECTIONS[direction][1]);
                int passing = allowed.test(next) ? passage.cost(next, net, direction % 2 == 0) : BLOCKED;
                if (passing < 0) {
                    continue;
                }
                boolean bends = current.heading() != START && direction != current.heading();
                int cost = step.cost() + 1 + passing + (bends ? BEND_COST : 0);
                State nextState = new State(next, direction);
                if (cost < costs.getOrDefault(nextState, Integer.MAX_VALUE)) {
                    costs.put(nextState, cost);
                    previous.put(nextState, current);
                    pending.add(new Step(nextState, cost, cost + estimate.applyAsInt(next)));
                }
            }
        }
        return Optional.empty();
    }

    /** The start, every bend and the goal of the path that ends at {@code last}. */
    private static List<GridPoint> corners(State last, Map<State, State> previous) {
        List<GridPoint> corners = new ArrayList<>();
        corners.add(last.point());
        State current = last;
        State before = previous.get(current);
        while (before != null) {
            if (before.heading() == START || before.heading() != current.heading()) {
                corners.add(before.point());
            }
            current = before;
            before = previous.get(current);
        }
        Collections.reverse(corners);
        return corners;
    }
}
