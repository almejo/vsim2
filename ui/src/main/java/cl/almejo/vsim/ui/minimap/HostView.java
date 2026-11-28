package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;

import java.awt.Dimension;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Optional;

/**
 * What a {@link MapHost}'s pane shows now, in grid units, and the rule both widgets follow (spec §1 «State, never
 * movement»): the arrows and the map are there only while the circuit does not fit in the pane.
 */
final class HostView {

    private HostView() {
    }

    /** The part of the grid the pane shows; empty while the pane has no size yet. */
    static Optional<Rectangle2D> viewInGrid(MapHost host) {
        Dimension size = host.size();
        if (size.width <= 0 || size.height <= 0) {
            return Optional.empty();
        }
        Point2D corner = host.viewport().screenToGrid(0, 0);
        Point2D end = host.viewport().screenToGrid(size.width, size.height);
        return Optional.of(new Rectangle2D.Double(corner.getX(), corner.getY(), end.getX() - corner.getX(),
                end.getY() - corner.getY()));
    }

    /**
     * Whether something of the circuit lies outside the pane: false for an empty circuit, for one that fits whole and
     * for a pane with no size.
     */
    static boolean circuitOverflows(MapHost host) {
        Optional<Bounds> extent = host.content().extent();
        Optional<Rectangle2D> view = viewInGrid(host);
        if (extent.isEmpty() || view.isEmpty()) {
            return false;
        }
        Bounds box = extent.get();
        return !view.get().contains(box.x(), box.y(), box.width(), box.height());
    }
}
