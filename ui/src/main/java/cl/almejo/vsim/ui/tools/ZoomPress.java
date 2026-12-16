package cl.almejo.vsim.ui.tools;

import cl.almejo.vsim.ui.canvas.ViewState;
import cl.almejo.vsim.ui.canvas.Viewport;
import cl.almejo.vsim.ui.canvas.ZoomTargets;
import cl.almejo.vsim.ui.i18n.Messages;
import cl.almejo.vsim.ui.paint.PainterSupport;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.Optional;

/**
 * One press of the zoom tool, whatever it is pressed on (the circuit's canvas, {@link ZoomTool}, or a machine's
 * diagram): a click zooms one step in around the point, Shift, Alt or the secondary button one step out; a primary
 * drag past {@link #DRAG_THRESHOLD} frames a rectangle whose release fills the pane with it, and the zoom it would give
 * is written beside it. Screen pixels of the pane throughout; it holds no component, so both canvases share it.
 */
public final class ZoomPress {

    /** How far (screen pixels, on either axis) the pointer must move from the press before a rectangle starts. */
    public static final double DRAG_THRESHOLD = 5;
    /** The gap between the rectangle's bottom-right corner and its label, in screen pixels. */
    private static final double LABEL_GAP = 4;
    /** Room on each side of the label's text inside its tag, in screen pixels. */
    private static final double LABEL_PADDING = 2;

    /** What a release does. */
    public sealed interface Release {

        /** Show {@code target}: the rectangle fills the pane. */
        record Region(ViewState target) implements Release {
        }

        /** Zoom to {@code zoom} keeping the point {@code at} where it is (a click). */
        record Step(Point2D at, double zoom) implements Release {
        }
    }

    private final Point2D pressPoint;
    private final int button;
    private final boolean zoomsOut;
    /** The pointer, clamped to the pane. */
    private Point2D pointer;
    /** True once the pointer went past the threshold: the press is a rectangle (primary) or nothing (secondary). */
    private boolean movedAway;

    private ZoomPress(Point2D pressPoint, int button, boolean zoomsOut, Point2D pointer) {
        this.pressPoint = pressPoint;
        this.button = button;
        this.zoomsOut = zoomsOut;
        this.pointer = pointer;
    }

    /** Whether a press of {@code button} with these modifiers zooms out: Shift, Alt or the secondary button do. */
    public static boolean zoomsOut(int button, boolean shiftDown, boolean altDown) {
        return button == CanvasMouseEvent.SECONDARY || shiftDown || altDown;
    }

    /**
     * A press of {@code button} ({@link CanvasMouseEvent#PRIMARY} or {@link CanvasMouseEvent#SECONDARY}, the same
     * numbers as {@link java.awt.event.MouseEvent}'s buttons 1 and 3) at {@code at}; {@code zoomsOut} is what
     * {@link #zoomsOut} says for it.
     */
    public static ZoomPress start(Point2D at, int button, boolean zoomsOut, Dimension pane) {
        Point2D pressed = new Point2D.Double(at.getX(), at.getY());
        return new ZoomPress(pressed, button, zoomsOut, clamped(pressed, pane));
    }

    /** The pointer moved to {@code at}. */
    public void drag(Point2D at, Dimension pane) {
        pointer = clamped(at, pane);
        if (Math.abs(at.getX() - pressPoint.getX()) >= DRAG_THRESHOLD
                || Math.abs(at.getY() - pressPoint.getY()) >= DRAG_THRESHOLD) {
            movedAway = true;
        }
    }

    /** Whether the press frames a rectangle once it moves (only the primary button does). */
    public boolean isPrimary() {
        return button == CanvasMouseEvent.PRIMARY;
    }

    /** The rectangle being dragged, clamped to the pane; empty before the threshold and for the secondary button. */
    public Optional<Rectangle2D> band() {
        if (!movedAway || !isPrimary()) {
            return Optional.empty();
        }
        return Optional.of(new Rectangle2D.Double(Math.min(pressPoint.getX(), pointer.getX()),
                Math.min(pressPoint.getY(), pointer.getY()), Math.abs(pointer.getX() - pressPoint.getX()),
                Math.abs(pointer.getY() - pressPoint.getY())));
    }

    /** What releasing now does with {@code viewport}; empty for a secondary drag. */
    public Optional<Release> release(Viewport viewport, Dimension pane) {
        Optional<Rectangle2D> band = band();
        if (band.isPresent()) {
            return Optional.of(new Release.Region(ZoomTargets.region(band.get(), viewport, pane.width, pane.height)));
        }
        if (movedAway) {
            return Optional.empty();
        }
        double zoom = viewport.zoom();
        return Optional.of(new Release.Step(pressPoint, zoomsOut ? zoom / Viewport.ZOOM_STEP
                : zoom * Viewport.ZOOM_STEP));
    }

    /** «250 %»: the zoom the release would give, while a rectangle is dragged. */
    public Optional<String> targetLabel(Viewport viewport, Dimension pane) {
        return band().map(band -> ZoomTargets.region(band, viewport, pane.width, pane.height))
                .map(target -> Messages.format("zoom.percent", Math.round(target.zoom() * 100)));
    }

    /**
     * Writes {@link #targetLabel} on a tag just outside the rectangle's bottom-right corner, kept inside the pane;
     * {@code screen} draws in screen pixels.
     */
    public void paintTargetLabel(Graphics2D screen, Viewport viewport, Dimension pane, Color text,
                                 Color background) {
        Optional<Rectangle2D> band = band();
        Optional<String> label = targetLabel(viewport, pane);
        if (band.isEmpty() || label.isEmpty()) {
            return;
        }
        screen.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        FontMetrics metrics = screen.getFontMetrics();
        double width = metrics.stringWidth(label.get()) + 2 * LABEL_PADDING;
        double height = metrics.getAscent() + metrics.getDescent();
        Rectangle2D box = labelBounds(band.get(), width, height, pane);
        PainterSupport.paintTag(screen, metrics, label.get(), box.getX() + LABEL_PADDING,
                box.getY() + metrics.getAscent(), text, background);
    }

    /**
     * Where the label of {@code band} goes: just outside its bottom-right corner, moved back inside {@code pane}
     * when it would leave it.
     */
    static Rectangle2D labelBounds(Rectangle2D band, double labelWidth, double labelHeight, Dimension pane) {
        double left = Math.max(0, Math.min(band.getMaxX() + LABEL_GAP, pane.width - labelWidth));
        double top = Math.max(0, Math.min(band.getMaxY() + LABEL_GAP, pane.height - labelHeight));
        return new Rectangle2D.Double(left, top, labelWidth, labelHeight);
    }

    private static Point2D clamped(Point2D point, Dimension pane) {
        return new Point2D.Double(Math.max(0, Math.min(pane.width, point.getX())),
                Math.max(0, Math.min(pane.height, point.getY())));
    }
}
