package cl.almejo.vsim.ui.canvas;

import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;

/**
 * How far a view may pan, so its drawing never leaves it and the user always knows where it is (hand test of the
 * state machines' hitos 5–7: «si queda vacío no sabemos dónde está el grafo»). Two strengths, each side on its own:
 * <ul>
 * <li>{@linkplain #toFill filling}, for a view nobody draws in: a drawing that fits stays in the middle and cannot be
 * moved; a larger one keeps covering the view, its edges coming in no further than a margin;</li>
 * <li>{@linkplain #toKeepInSight keeping in sight}, for an editing view that needs room beside the drawing: at least a
 * quarter of the view of it stays shown, or all of it when it is smaller than that.</li>
 * </ul>
 * Each answers the pan (screen pixels) that brings the drawing back, zero when it is where it may be.
 */
public final class PanLimits {

    /** The share of the view (each side) of a drawing an editing view keeps shown. */
    static final double IN_SIGHT_SHARE = 0.25;

    private PanLimits() {
    }

    /** Where {@code document} (document coordinates, what painters draw in) is on the screen of {@code viewport}. */
    public static Rectangle2D onScreen(Viewport viewport, Rectangle2D document) {
        return viewport.documentTransform().createTransformedShape(document).getBounds2D();
    }

    /**
     * The pan that brings {@code content} (on screen) back to filling a view of {@code viewWidth} × {@code viewHeight}:
     * centred on a side where it fits, else covering that side with its edges no further in than {@code margin}.
     */
    public static Point2D toFill(Rectangle2D content, double viewWidth, double viewHeight, double margin) {
        return new Point2D.Double(fillOneSide(content.getMinX(), content.getMaxX(), viewWidth, margin),
                fillOneSide(content.getMinY(), content.getMaxY(), viewHeight, margin));
    }

    /**
     * The pan that brings {@code content} (on screen) back into sight in a view of {@code viewWidth} ×
     * {@code viewHeight}: {@value #IN_SIGHT_SHARE} of the view of it on each side, or all of it when it is smaller.
     */
    public static Point2D toKeepInSight(Rectangle2D content, double viewWidth, double viewHeight) {
        return new Point2D.Double(keepOneSideInSight(content.getMinX(), content.getMaxX(), viewWidth),
                keepOneSideInSight(content.getMinY(), content.getMaxY(), viewHeight));
    }

    /** Whether {@code content} (on screen) is larger than the view on some side: there is something to pan. */
    public static boolean canPan(Rectangle2D content, double viewWidth, double viewHeight) {
        return content.getWidth() > viewWidth || content.getHeight() > viewHeight;
    }

    /** Pans {@code viewport} so that {@code document} fills its view ({@link #toFill}). */
    public static void keepFilling(Viewport viewport, Rectangle2D document, double viewWidth, double viewHeight,
                                   double margin) {
        panBy(viewport, toFill(onScreen(viewport, document), viewWidth, viewHeight, margin));
    }

    /** Pans {@code viewport} so that {@code document} stays in sight in its view ({@link #toKeepInSight}). */
    public static void keepInSight(Viewport viewport, Rectangle2D document, double viewWidth, double viewHeight) {
        panBy(viewport, toKeepInSight(onScreen(viewport, document), viewWidth, viewHeight));
    }

    private static void panBy(Viewport viewport, Point2D correction) {
        if (correction.getX() != 0 || correction.getY() != 0) {
            viewport.panBy(correction.getX(), correction.getY());
        }
    }

    private static double fillOneSide(double minimum, double maximum, double view, double margin) {
        if (maximum - minimum <= view) {
            return view / 2 - (minimum + maximum) / 2;
        }
        if (minimum > margin) {
            return margin - minimum;
        }
        if (maximum < view - margin) {
            return view - margin - maximum;
        }
        return 0;
    }

    private static double keepOneSideInSight(double minimum, double maximum, double view) {
        double needed = Math.min(maximum - minimum, view * IN_SIGHT_SHARE);
        if (maximum < needed) {
            return needed - maximum;
        }
        if (minimum > view - needed) {
            return view - needed - minimum;
        }
        return 0;
    }
}
