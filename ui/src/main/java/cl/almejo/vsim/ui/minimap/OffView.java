package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What lies behind the edges of the view: for each of the eight {@link Direction}s, the parts that are completely
 * outside the view that way. A part that touches or straddles the view counts as visible. Only {@code PART} items
 * count. Pure (no painting); the caller caches the answer per viewport and content revision.
 */
final class OffView {

    private OffView() {
    }

    /**
     * One group per direction that has parts or a problem behind it, in {@link Direction} order. A problem where no
     * part lies (a short circuit on a far wire) still gets its group, with no parts, so it is never hidden.
     */
    static List<OffViewGroup> of(Rectangle2D viewInGrid, MapContent content, List<MapProblem> problems) {
        Point2D viewCentre = new Point2D.Double(viewInGrid.getCenterX(), viewInGrid.getCenterY());
        Map<Direction, Accumulator> accumulators = new EnumMap<>(Direction.class);
        for (MapItem item : content.items()) {
            if (item.kind() == MapItem.Kind.PART) {
                directionOf(viewInGrid, item.bounds()).ifPresent(direction ->
                        accumulatorFor(accumulators, direction, viewCentre).add(item.bounds()));
            }
        }
        for (MapProblem problem : problems) {
            directionOf(viewInGrid, problem.bounds()).ifPresent(direction ->
                    accumulatorFor(accumulators, direction, viewCentre).addProblem(problem.bounds()));
        }
        return accumulators.values().stream().map(Accumulator::toGroup).toList();
    }

    private static Accumulator accumulatorFor(Map<Direction, Accumulator> accumulators, Direction direction,
                                              Point2D viewCentre) {
        return accumulators.computeIfAbsent(direction, key -> new Accumulator(key, viewCentre));
    }

    private static Optional<Direction> directionOf(Rectangle2D view, Bounds bounds) {
        int horizontal = side(bounds.x(), bounds.maximumX(), view.getMinX(), view.getMaxX());
        int vertical = side(bounds.y(), bounds.maximumY(), view.getMinY(), view.getMaxY());
        if (horizontal == 0 && vertical == 0) {
            return Optional.empty();
        }
        return Optional.of(Direction.of(horizontal, vertical));
    }

    /** -1 when a box on one axis lies wholly before the view, 1 when wholly after it, 0 when it touches the view. */
    private static int side(double minimum, double maximum, double viewMinimum, double viewMaximum) {
        if (maximum < viewMinimum) {
            return -1;
        }
        return minimum > viewMaximum ? 1 : 0;
    }

    private static final class Accumulator {
        private final Direction direction;
        private final Point2D viewCentre;
        private int partCount;
        private double spanStart = Double.MAX_VALUE;
        private double spanEnd = -Double.MAX_VALUE;
        private int problemCount;
        private Bounds nearest;
        private double nearestSquaredDistance = Double.MAX_VALUE;

        Accumulator(Direction direction, Point2D viewCentre) {
            this.direction = direction;
            this.viewCentre = viewCentre;
        }

        void add(Bounds bounds) {
            partCount++;
            reach(bounds);
        }

        /** A problem that way; it places the arrow and its travel only where no part does. */
        void addProblem(Bounds bounds) {
            problemCount++;
            if (partCount == 0) {
                reach(bounds);
            }
        }

        private void reach(Bounds bounds) {
            if (direction.horizontal() == 0) {
                spanStart = Math.min(spanStart, bounds.x());
                spanEnd = Math.max(spanEnd, bounds.maximumX());
            } else if (direction.vertical() == 0) {
                spanStart = Math.min(spanStart, bounds.y());
                spanEnd = Math.max(spanEnd, bounds.maximumY());
            } else {
                spanStart = 0;
                spanEnd = 0;
            }
            double squaredDistance = Centres.of(bounds).distanceSq(viewCentre);
            if (squaredDistance < nearestSquaredDistance) {
                nearestSquaredDistance = squaredDistance;
                nearest = bounds;
            }
        }

        OffViewGroup toGroup() {
            return new OffViewGroup(direction, partCount, spanStart, spanEnd, problemCount, nearest);
        }
    }
}
