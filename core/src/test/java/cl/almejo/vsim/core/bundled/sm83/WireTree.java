package cl.almejo.vsim.core.bundled.sm83;

import cl.almejo.vsim.core.examples.CircuitBuilder;
import cl.almejo.vsim.core.geometry.GridPoint;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * All the wires that leave one pin, kept as steps of one grid unit so that two branches on the same path are drawn
 * once. The drawn wires end at every corner, branch and pin, as if drawn by hand.
 */
final class WireTree {

    private static final Comparator<GridPoint> BY_ROW = Comparator.comparingInt(GridPoint::y)
            .thenComparingInt(GridPoint::x);
    private static final Comparator<GridPoint> BY_COLUMN = Comparator.comparingInt(GridPoint::x)
            .thenComparingInt(GridPoint::y);

    /** The left end of every horizontal step. */
    private final Set<GridPoint> horizontal = new TreeSet<>(BY_ROW);
    /** The upper end of every vertical step. */
    private final Set<GridPoint> vertical = new TreeSet<>(BY_COLUMN);
    private final Set<GridPoint> pins = new HashSet<>();

    WireTree(GridPoint source) {
        pins.add(source);
    }

    /** Goes in a straight line and answers where it got. */
    GridPoint lineTo(GridPoint start, GridPoint end) {
        if (start.x() != end.x() && start.y() != end.y()) {
            throw new IllegalArgumentException("Not a straight line: " + start + " to " + end);
        }
        for (int x = Math.min(start.x(), end.x()); x < Math.max(start.x(), end.x()); x++) {
            horizontal.add(new GridPoint(x, start.y()));
        }
        for (int y = Math.min(start.y(), end.y()); y < Math.max(start.y(), end.y()); y++) {
            vertical.add(new GridPoint(start.x(), y));
        }
        return end;
    }

    /** A pin at {@code point}: no wire goes over it. */
    void stopAt(GridPoint point) {
        pins.add(point);
    }

    void draw(CircuitBuilder builder) {
        drawRuns(builder, horizontal, 1, 0);
        drawRuns(builder, vertical, 0, 1);
    }

    private void drawRuns(CircuitBuilder builder, Set<GridPoint> steps, int stepX, int stepY) {
        GridPoint start = null;
        GridPoint end = null;
        for (GridPoint step : List.copyOf(steps)) {
            if (!step.equals(end) || endsAt(step)) {
                route(builder, start, end);
                start = step;
            }
            end = step.translate(stepX, stepY);
        }
        route(builder, start, end);
    }

    private static void route(CircuitBuilder builder, GridPoint start, GridPoint end) {
        if (start != null) {
            builder.route(start, end);
        }
    }

    private boolean endsAt(GridPoint point) {
        boolean inRow = horizontal.contains(point) || horizontal.contains(point.translate(-1, 0));
        boolean inColumn = vertical.contains(point) || vertical.contains(point.translate(0, -1));
        return pins.contains(point) || inRow && inColumn;
    }
}
