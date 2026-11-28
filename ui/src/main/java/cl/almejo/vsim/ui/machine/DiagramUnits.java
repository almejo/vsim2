package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.ui.canvas.GridAreas;

import java.awt.geom.Rectangle2D;

/**
 * A machine diagram's units (pixels at 100 %) and the map's grid units, which are {@link GridPoint#PIXELS_PER_UNIT}
 * diagram pixels each: the one place where the map's content and its travel convert between them.
 */
final class DiagramUnits {

    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;

    private DiagramUnits() {
    }

    /** {@code diagram} as the smallest box of whole grid units that holds it. */
    static Bounds toGrid(Rectangle2D diagram) {
        return GridAreas.covering(diagram, UNIT);
    }

    /** The grid point nearest to the diagram point ({@code diagramX}, {@code diagramY}). */
    static GridPoint toGridPoint(double diagramX, double diagramY) {
        return GridAreas.nearestPoint(diagramX, diagramY, UNIT);
    }

    /** {@code bounds} (grid units) as an area of the diagram. */
    static Rectangle2D toDiagram(Bounds bounds) {
        return GridAreas.inPixels(bounds, UNIT);
    }
}
