package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;

import java.awt.Rectangle;
import java.awt.geom.Point2D;

/** The pointer events and points the widget tests share: only the screen position matters to the minimap. */
final class MapPointer {

    private MapPointer() {
    }

    /** A primary-button event at screen point {@code screen}. */
    static CanvasMouseEvent at(Point2D screen) {
        return event(screen, false);
    }

    static CanvasMouseEvent at(double screenX, double screenY) {
        return at(new Point2D.Double(screenX, screenY));
    }

    /** An event at {@code screen} with Shift held: a sideways swipe of the wheel. */
    static CanvasMouseEvent sidewaysAt(Point2D screen) {
        return event(screen, true);
    }

    static Point2D centerOf(Rectangle area) {
        return new Point2D.Double(area.getCenterX(), area.getCenterY());
    }

    private static CanvasMouseEvent event(Point2D screen, boolean shift) {
        return new CanvasMouseEvent(new Point2D.Double(0, 0), new GridPoint(0, 0), screen, CanvasMouseEvent.PRIMARY,
                shift, false, 1);
    }
}
