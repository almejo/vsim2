package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.geometry.Orientation;

import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Point2D;

/**
 * The face of a part that reads upright whatever the part's turn: {@code width} × {@code height} pixels (the body's,
 * swapped when it is turned a quarter) and how it maps onto the body's own pixels. The one place where painting a
 * face and finding what a click hits on it agree.
 */
record UprightFace(double width, double height, AffineTransform faceToBody, boolean sideways) {

    /** The face of a part of {@code type} turned as {@code orientation}. */
    static UprightFace of(ComponentType type, Orientation orientation) {
        return of(type.size().width() * PainterSupport.UNIT, type.size().height() * PainterSupport.UNIT, orientation);
    }

    /** The face of a body of {@code bodyWidth} × {@code bodyHeight} pixels turned as {@code orientation}. */
    static UprightFace of(double bodyWidth, double bodyHeight, Orientation orientation) {
        boolean sideways = orientation.rotation().quarterTurns() % 2 != 0;
        double width = sideways ? bodyHeight : bodyWidth;
        double height = sideways ? bodyWidth : bodyHeight;
        AffineTransform faceToBody = PartTransform.uprightAbout(orientation, bodyWidth / 2, bodyHeight / 2);
        faceToBody.translate((bodyWidth - width) / 2, (bodyHeight - height) / 2);
        return new UprightFace(width, height, faceToBody, sideways);
    }

    /** {@code bodyPixels} in the face's pixels. */
    Point2D toFace(Point2D bodyPixels) {
        return toContent(bodyPixels, new AffineTransform());
    }

    /** {@code bodyPixels} in the pixels of a block that {@code contentInFace} places on the face. */
    Point2D toContent(Point2D bodyPixels, AffineTransform contentInFace) {
        AffineTransform contentToBody = new AffineTransform(faceToBody);
        contentToBody.concatenate(contentInFace);
        try {
            return contentToBody.inverseTransform(bodyPixels, null);
        } catch (NoninvertibleTransformException exception) {
            throw new IllegalStateException("a turn, a mirror and a scale are always invertible", exception);
        }
    }
}
