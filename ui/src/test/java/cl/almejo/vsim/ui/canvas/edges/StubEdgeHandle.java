package cl.almejo.vsim.ui.canvas.edges;

import cl.almejo.vsim.ui.tools.CanvasMouseEvent;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;

/** A handle over a rectangle that paints and does nothing; a test overrides the one thing it watches. */
public class StubEdgeHandle implements EdgeHandle {

    private final Rectangle area;
    private final int priority;

    public StubEdgeHandle(Rectangle area, int priority) {
        this.area = area;
        this.priority = priority;
    }

    @Override
    public Shape hitArea(Dimension canvasSize) {
        return area;
    }

    @Override
    public int priority() {
        return priority;
    }

    @Override
    public Cursor cursor() {
        return Cursor.getDefaultCursor();
    }

    @Override
    public void paint(Graphics2D screenGraphics, Dimension canvasSize, boolean hovered) {
        // paints nothing
    }

    @Override
    public EdgeGesture press(CanvasMouseEvent event) {
        return EdgeGestures.NONE;
    }
}
