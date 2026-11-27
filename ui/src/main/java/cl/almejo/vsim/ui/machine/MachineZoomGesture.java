package cl.almejo.vsim.ui.machine;

import cl.almejo.vsim.ui.canvas.Viewport;
import cl.almejo.vsim.ui.canvas.ViewState;
import cl.almejo.vsim.ui.canvas.ZoomTargets;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterSupport;
import cl.almejo.vsim.ui.tools.RubberBand;

import javax.swing.SwingUtilities;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Optional;

/**
 * The toolbar's zoom tool on a machine's diagram, as it works on the circuit's canvas: a click zooms in around the
 * point (Shift, Alt or the right button zoom out), a drag with the left button frames a rectangle that fills the
 * diagram's area on release, and the zoom it would give is written beside the rectangle while it is dragged.
 */
final class MachineZoomGesture {

    /** How far (screen pixels, on either axis) the pointer must move from the press before a rectangle starts. */
    private static final double DRAG_THRESHOLD = 5;
    private static final int BAND_FILL_ALPHA = 40;
    private static final float BAND_WIDTH = 1f;
    private static final double LABEL_GAP = 4;

    private final MachineCanvas canvas;
    /** Where the button went down (screen pixels); null with no press under way. */
    private Point2D pressPoint;
    private int pressButton;
    private boolean zoomsOut;
    private Point2D pointer;
    private boolean movedAway;

    MachineZoomGesture(MachineCanvas canvas) {
        this.canvas = canvas;
    }

    void pressed(MouseEvent event) {
        if (SwingUtilities.isMiddleMouseButton(event)) {
            return;
        }
        pressPoint = event.getPoint();
        pointer = clamped(event.getPoint());
        pressButton = event.getButton();
        zoomsOut = event.getButton() == MouseEvent.BUTTON3 || event.isShiftDown() || event.isAltDown();
        movedAway = false;
    }

    void dragged(MouseEvent event) {
        if (pressPoint == null) {
            return;
        }
        pointer = clamped(event.getPoint());
        if (!movedAway && (Math.abs(event.getX() - pressPoint.getX()) >= DRAG_THRESHOLD
                || Math.abs(event.getY() - pressPoint.getY()) >= DRAG_THRESHOLD)) {
            movedAway = true;
        }
        if (band().isPresent()) {
            canvas.repaint();
        }
    }

    void released(MouseEvent event) {
        if (pressPoint == null) {
            return;
        }
        Optional<Rectangle2D> band = band();
        Point2D clicked = pressPoint;
        boolean click = !movedAway;
        boolean out = zoomsOut;
        drop();
        Viewport viewport = canvas.viewport();
        if (band.isPresent()) {
            Dimension size = canvas.getSize();
            ViewState target = ZoomTargets.region(band.get(), viewport, size.width, size.height);
            viewport.showAt(target.zoom(), target.centerX(), target.centerY(), size.width, size.height);
        } else if (click) {
            double step = out ? 1 / Viewport.ZOOM_STEP : Viewport.ZOOM_STEP;
            viewport.zoomAt(clicked.getX(), clicked.getY(), viewport.zoom() * step);
        }
        canvas.repaint();
    }

    /** Drops the press under way (Esc, or the tool put down); the rectangle goes with it. */
    void drop() {
        boolean hadBand = band().isPresent();
        pressPoint = null;
        pointer = null;
        movedAway = false;
        if (hadBand) {
            canvas.repaint();
        }
    }

    /** The rectangle being dragged, in screen pixels of the canvas; empty when none is. */
    Optional<Rectangle2D> band() {
        if (pressPoint == null || !movedAway || pressButton != MouseEvent.BUTTON1) {
            return Optional.empty();
        }
        return Optional.of(new Rectangle2D.Double(Math.min(pressPoint.getX(), pointer.getX()),
                Math.min(pressPoint.getY(), pointer.getY()), Math.abs(pointer.getX() - pressPoint.getX()),
                Math.abs(pointer.getY() - pressPoint.getY())));
    }

    /** Paints the rectangle and the zoom it would give over the canvas, in screen pixels (colours read now). */
    void paint(Graphics2D screen, ColorScheme scheme, double antsPhase) {
        Optional<Rectangle2D> band = band();
        if (band.isEmpty()) {
            return;
        }
        RubberBand.paint(screen, band.get(), MachineColors.selection(scheme), BAND_FILL_ALPHA, BAND_WIDTH, antsPhase);
        Dimension size = canvas.getSize();
        ViewState target = ZoomTargets.region(band.get(), canvas.viewport(), size.width, size.height);
        String label = Messages.format("zoom.percent", Math.round(target.zoom() * 100));
        FontMetrics metrics = screen.getFontMetrics();
        double width = metrics.stringWidth(label) + 4;
        double height = metrics.getAscent() + metrics.getDescent();
        double left = Math.max(0, Math.min(band.get().getMaxX() + LABEL_GAP, size.width - width));
        double top = Math.max(0, Math.min(band.get().getMaxY() + LABEL_GAP, size.height - height));
        PainterSupport.paintTag(screen, metrics, label, left + 2, top + metrics.getAscent(), scheme.text(),
                scheme.background());
    }

    private Point2D clamped(Point2D point) {
        Dimension size = canvas.getSize();
        return new Point2D.Double(Math.max(0, Math.min(size.width, point.getX())),
                Math.max(0, Math.min(size.height, point.getY())));
    }
}
