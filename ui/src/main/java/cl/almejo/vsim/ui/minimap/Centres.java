package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;

import java.awt.geom.Point2D;

/** The middle of a box in grid units: where a problem's dot goes, and what the hover and the arrows measure from. */
final class Centres {

    private Centres() {
    }

    static Point2D of(Bounds bounds) {
        return new Point2D.Double(bounds.x() + bounds.width() / 2.0, bounds.y() + bounds.height() / 2.0);
    }
}
