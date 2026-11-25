package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What lies behind the edges of the view: for each of the eight {@link Direction}s, the parts that are completely
 * outside the view that way. A part that touches or straddles the view counts as visible. Only {@code PART} items
 * count. Pure (no painting); the caller caches the answer per viewport and content revision.
 */
public final class OffView {

    private OffView() {
    }

    /**
     * One group per direction that has parts or a problem behind it, in {@link Direction} order. A problem where no
     * part lies (a short circuit on a far wire) still gets its group, with no parts, so it is never hidden.
     */
    public static List<OffViewGroup> of(Rectangle2D viewInGrid, MapContent content, List<MapProblem> problems) {
        Map<Direction, Accumulator> accumulators = new EnumMap<>(Direction.class);
        double centerX = viewInGrid.getCenterX();
        double centerY = viewInGrid.getCenterY();
        for (MapItem item : content.items()) {
            if (item.kind() == MapItem.Kind.PART) {
                directionOf(viewInGrid, item.bounds()).ifPresent(direction ->
                        accumulators.computeIfAbsent(direction, Accumulator::new)
                                .add(item.bounds(), centerX, centerY));
            }
        }
        for (MapProblem problem : problems) {
            directionOf(viewInGrid, problem.bounds()).ifPresent(direction ->
                    accumulators.computeIfAbsent(direction, Accumulator::new)
                            .addProblem(problem.bounds(), centerX, centerY));
        }
        List<OffViewGroup> groups = new ArrayList<>();
        accumulators.values().forEach(accumulator -> groups.add(accumulator.toGroup()));
        return groups;
    }

    private static Optional<Direction> directionOf(Rectangle2D view, Bounds bounds) {
        int horizontal = bounds.maximumX() < view.getMinX() ? -1 : bounds.x() > view.getMaxX() ? 1 : 0;
        int vertical = bounds.maximumY() < view.getMinY() ? -1 : bounds.y() > view.getMaxY() ? 1 : 0;
        if (horizontal == 0 && vertical == 0) {
            return Optional.empty();
        }
        return Optional.of(Direction.of(horizontal, vertical));
    }

    private static final class Accumulator {
        private final Direction direction;
        private int count;
        private double spanStart = Double.MAX_VALUE;
        private double spanEnd = -Double.MAX_VALUE;
        private int problemCount;
        private Bounds nearest;
        private double nearestDistance = Double.MAX_VALUE;

        Accumulator(Direction direction) {
            this.direction = direction;
        }

        void add(Bounds bounds, double centerX, double centerY) {
            count++;
            reach(bounds, centerX, centerY);
        }

        /** A problem that way; it places the arrow and its travel only where no part does. */
        void addProblem(Bounds bounds, double centerX, double centerY) {
            problemCount++;
            if (count == 0) {
                reach(bounds, centerX, centerY);
            }
        }

        private void reach(Bounds bounds, double centerX, double centerY) {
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
            double deltaX = bounds.x() + bounds.width() / 2.0 - centerX;
            double deltaY = bounds.y() + bounds.height() / 2.0 - centerY;
            double distance = deltaX * deltaX + deltaY * deltaY;
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = bounds;
            }
        }

        OffViewGroup toGroup() {
            return new OffViewGroup(direction, count, spanStart, spanEnd, problemCount, nearest);
        }
    }
}
