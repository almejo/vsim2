package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Point2D;

import static cl.almejo.vsim.ui.paint.PainterSupport.UNIT;

/** «pantalla» over the screen's pins of a part that draws: the «Video Game Boy» and the «DMG-CPU». */
final class ScreenPinsName {

    private static final float SIZE = 7f;
    private static final double INSET = 7;
    /** Turned a quarter, «pantalla» goes inside the names along the edge, not over them. */
    private static final double STACKED_INSET = 20;

    private ScreenPinsName() {
    }

    /**
     * Over the pins that start under unit {@code row} of the right edge (or along the edge they are on, turned a
     * quarter), in the body's upright frame.
     */
    static void paint(PartBody.Face face, ComponentType type, int row, ColorScheme scheme) {
        Point2D at;
        Point2D centre;
        try {
            AffineTransform faceToBody = face.faceToBody();
            at = faceToBody.inverseTransform(new Point2D.Double(type.size().width() * UNIT, row * UNIT), null);
            centre = faceToBody.inverseTransform(new Point2D.Double(type.size().width() * UNIT / 2,
                    type.size().height() * UNIT / 2), null);
        } catch (NoninvertibleTransformException exception) {
            throw new IllegalStateException("the face's frame cannot be undone", exception);
        }
        boolean sideways = face.sideways();
        boolean right = at.getX() > GameBoyVideoFace.WIDTH;
        double x = sideways ? at.getX() : at.getX() + (right ? -INSET : INSET);
        double inward = at.getY() > centre.getY() ? -STACKED_INSET : STACKED_INSET;
        double y = sideways ? at.getY() + inward : at.getY();
        PartPanels.text(face.graphics(), Messages.text("gameBoyVideo.face.screenGroup"), x, y, SIZE,
                PartPanels.dim(scheme), right || sideways ? PainterSupport.ALIGN_RIGHT : PainterSupport.ALIGN_LEFT,
                false);
    }
}
