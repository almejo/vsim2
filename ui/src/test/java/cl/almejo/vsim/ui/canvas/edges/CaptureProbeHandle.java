package cl.almejo.vsim.ui.canvas.edges;

import cl.almejo.vsim.ui.canvas.CircuitCanvas;
import cl.almejo.vsim.ui.tools.CanvasMouseEvent;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Shape;

/**
 * A handle that fills a square of the canvas with one flat colour and notes whether the canvas was being printed
 * (captured) at that moment, to test what captures show of the edge chrome.
 */
public final class CaptureProbeHandle implements EdgeHandle {

    /** The square the handle fills, from the canvas's top-left corner. */
    public static final Rectangle AREA = new Rectangle(20, 20, 40, 40);

    private final CircuitCanvas canvas;
    private final Color color;
    private final boolean inCaptures;
    private boolean paintedOnScreen;
    private boolean paintedInCapture;

    public CaptureProbeHandle(CircuitCanvas canvas, Color color, boolean inCaptures) {
        this.canvas = canvas;
        this.color = color;
        this.inCaptures = inCaptures;
    }

    public boolean paintedOnScreen() {
        return paintedOnScreen;
    }

    public boolean paintedInCapture() {
        return paintedInCapture;
    }

    @Override
    public Shape hitArea(Dimension canvasSize) {
        return AREA;
    }

    @Override
    public int priority() {
        return 1;
    }

    @Override
    public Cursor cursor() {
        return Cursor.getDefaultCursor();
    }

    @Override
    public String tooltip() {
        return "";
    }

    @Override
    public boolean shownInCaptures() {
        return inCaptures;
    }

    @Override
    public void paint(Graphics2D screenGraphics, Dimension canvasSize, boolean hovered) {
        if (canvas.isPaintingForPrint()) {
            paintedInCapture = true;
        } else {
            paintedOnScreen = true;
        }
        screenGraphics.setColor(color);
        screenGraphics.fill(AREA);
    }

    @Override
    public EdgeGesture press(CanvasMouseEvent event) {
        return null;
    }
}
