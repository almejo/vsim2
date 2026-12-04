package cl.almejo.vsim.core.io.verilog;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;

import java.util.List;

/** Distances and boxes on the grid, in units, as the Verilog layout measures its wires. */
final class GridDistances {

    private GridDistances() {
    }

    /** The steps from {@code first} to {@code second}, along the grid. */
    static int distance(GridPoint first, GridPoint second) {
        return Math.abs(first.x() - second.x()) + Math.abs(first.y() - second.y());
    }

    /** The steps from {@code point} to the nearest point of {@code box}. */
    static int distanceTo(Bounds box, GridPoint point) {
        int outsideX = Math.max(0, Math.max(box.x() - point.x(), point.x() - box.maximumX()));
        int outsideY = Math.max(0, Math.max(box.y() - point.y(), point.y() - box.maximumY()));
        return outsideX + outsideY;
    }

    /** The box around two points, {@code margin} units bigger on every side. */
    static Bounds grown(GridPoint first, GridPoint second, int margin) {
        Bounds box = Bounds.of(first, second);
        return new Bounds(box.x() - margin, box.y() - margin, box.width() + 2 * margin, box.height() + 2 * margin);
    }

    /** The length of the wire along {@code corners}. */
    static int length(List<GridPoint> corners) {
        int length = 0;
        for (int index = 1; index < corners.size(); index++) {
            length += distance(corners.get(index - 1), corners.get(index));
        }
        return length;
    }
}
