package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;

import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Point2D;

/**
 * The transform from a part's own pixels (unturned, unmirrored, 8 px per grid unit, origin at its local corner) to
 * the document's: moved to its position, turned and, when mirrored, flipped inside its own box before the turn, as
 * {@link Orientation#apply} places its pins. This is the one place it is built: the painting
 * ({@link ComponentDrawing#paintPlaced}) and every hit area inside a part (a memory's fold square, a push button's cap,
 * a value box, a multi-bit cell, a Terminal's screen, a resize tab) use it, so a click lands where the part is drawn.
 * <p>
 * It also reads the orientation back from a graphics' transform ({@link #orientationOf}) and builds the turn that
 * makes what is drawn about a point upright on screen again ({@link #uprightAbout}), for the upright texts of
 * {@link PainterSupport}.
 */
public final class PartTransform {

    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;
    /** A quarter turn, in radians. */
    private static final double QUARTER = Math.PI / 2;

    private PartTransform() {
    }

    /** Local pixels of {@code component}, whose type with its parameters is {@code type}, to document pixels. */
    public static AffineTransform placement(ComponentType type, Component component) {
        double boxWidth = component.mirrored() ? type.placedSize(component).width() * UNIT : 0;
        return placement(component, boxWidth);
    }

    /**
     * Local pixels of {@code component} to document pixels, for a part whose unturned box is {@code boxWidth} local
     * pixels wide (only a mirrored part needs it: the mirror flips the part inside that width). For a part whose width
     * its painter knows better than its type (a tunnel's, from its name).
     */
    public static AffineTransform placement(Component component, double boxWidth) {
        AffineTransform placement = AffineTransform.getTranslateInstance(component.position().x() * UNIT,
                component.position().y() * UNIT);
        placement.concatenate(oriented(component.orientation(), boxWidth));
        return placement;
    }

    /**
     * Local pixels to pixels relative to the part's position: turned as {@code orientation} says, after the mirror
     * inside a box {@code boxWidth} wide (x becomes boxWidth − x). Like {@link Orientation#apply}, in pixels.
     */
    public static AffineTransform oriented(Orientation orientation, double boxWidth) {
        // Rotation.apply matches Java2D's quadrant rotation (clockwise on a y-down screen)
        AffineTransform oriented = AffineTransform.getQuadrantRotateInstance(orientation.rotation().quarterTurns());
        if (orientation.mirrored()) {
            oriented.translate(boxWidth, 0);
            oriented.scale(-1, 1);
        }
        return oriented;
    }

    /** {@code gridPosition} (document grid units) in the own pixels of {@code component}: the inverse of placement. */
    public static Point2D toLocal(ComponentType type, Component component, Point2D gridPosition) {
        try {
            return placement(type, component).inverseTransform(
                    new Point2D.Double(gridPosition.getX() * UNIT, gridPosition.getY() * UNIT), null);
        } catch (NoninvertibleTransformException exception) {
            throw new IllegalStateException("a turn, a mirror and a move are always invertible", exception);
        }
    }

    /** A point in the own pixels of {@code component}, in document grid units. */
    public static Point2D toDocumentGrid(ComponentType type, Component component, Point2D localPixels) {
        Point2D document = placement(type, component).transform(localPixels, null);
        return new Point2D.Double(document.getX() / UNIT, document.getY() / UNIT);
    }

    /** A vector along the own axes of a part in {@code orientation}, as the document shows it (a turn, a mirror). */
    public static Point2D toDocumentVector(Orientation orientation, double deltaX, double deltaY) {
        return oriented(orientation, 0).deltaTransform(new Point2D.Double(deltaX, deltaY), null);
    }

    /** A vector of the document along the own axes of a part in {@code orientation}: the inverse of the above. */
    public static Point2D toLocalVector(Orientation orientation, double deltaX, double deltaY) {
        try {
            return oriented(orientation, 0).createInverse().deltaTransform(new Point2D.Double(deltaX, deltaY), null);
        } catch (NoninvertibleTransformException exception) {
            throw new IllegalStateException("a turn and a mirror are always invertible", exception);
        }
    }

    /**
     * How the axes of {@code transform} sit on screen, as an orientation: mirrored when its linear part flips
     * (negative determinant), turned as its x axis points once the flip is taken out. A zoom or a print scale does
     * not change it. Reading only the turn (as an {@code atan2} of the x axis) would take a mirror for half a turn.
     */
    public static Orientation orientationOf(AffineTransform transform) {
        boolean mirrored = transform.getDeterminant() < 0;
        double unflip = mirrored ? -1 : 1;
        int quarterTurns = (int) Math.round(Math.atan2(unflip * transform.getShearY(),
                unflip * transform.getScaleX()) / QUARTER);
        return new Orientation(Rotation.fromQuarterTurns(quarterTurns), mirrored);
    }

    /**
     * The transform that undoes {@code orientation} about ({@code centerX}, {@code centerY}): concatenated to a
     * graphics whose axes sit in {@code orientation}, what is then drawn about that point reads upright on screen
     * (left to right, not mirrored) and the point stays where it was.
     */
    public static AffineTransform uprightAbout(Orientation orientation, double centerX, double centerY) {
        AffineTransform upright = AffineTransform.getTranslateInstance(centerX, centerY);
        if (orientation.mirrored()) {
            upright.scale(-1, 1);
        }
        upright.quadrantRotate(-orientation.rotation().quarterTurns());
        upright.translate(-centerX, -centerY);
        return upright;
    }
}
