package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.ui.tools.CanvasMouseEvent;

import javax.swing.SwingUtilities;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;

/**
 * A Swing mouse event as the tools and the edge handles see it ({@link CanvasMouseEvent}): its button, its keys and
 * the pointer in grid units, snapped and in screen pixels through a canvas's {@link Viewport}. One conversion for the
 * circuit's panes and the machines' diagrams.
 */
public final class CanvasMouseEvents {

    private CanvasMouseEvents() {
    }

    /** {@code event} where it happened, through {@code viewport}. */
    public static CanvasMouseEvent of(Viewport viewport, MouseEvent event) {
        return of(viewport, event, event.getX(), event.getY());
    }

    /**
     * {@code event}'s buttons and keys with the pointer at ({@code x}, {@code y}) of the canvas of {@code viewport}.
     */
    public static CanvasMouseEvent of(Viewport viewport, MouseEvent event, int x, int y) {
        int button = SwingUtilities.isRightMouseButton(event) ? CanvasMouseEvent.SECONDARY
                : SwingUtilities.isMiddleMouseButton(event) ? CanvasMouseEvent.MIDDLE
                : CanvasMouseEvent.PRIMARY;
        return new CanvasMouseEvent(viewport.screenToGrid(x, y), viewport.snap(x, y), new Point2D.Double(x, y),
                button, event.isShiftDown(), event.isControlDown(), event.isAltDown(), event.getClickCount());
    }
}
