package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.RoundRectangle2D;

import static cl.almejo.vsim.ui.paint.PainterSupport.UNIT;

/**
 * What the Game Boy parts (the core, the video and the system) paint alike: the rounded body, a face that reads upright
 * whatever the part's turn (its frame is the body's size, width and height swapped when it is turned a quarter), a red
 * outline when the part has a problem, the pins' dots and their names around the face. Each part paints only its face.
 */
final class GameBoyPartBody {

    private static final double CORNER = 8;
    private static final BasicStroke PROBLEM_STROKE = new BasicStroke(3f);

    private GameBoyPartBody() {
    }

    /**
     * The face being painted: {@code graphics} in its upright frame {@code frame}, {@code faceToBody} mapping that
     * frame onto the body's local pixels, and whether the part is turned a quarter.
     */
    record Face(Graphics2D graphics, GameBoyPinNames.FaceBox frame, AffineTransform faceToBody, boolean sideways) {
    }

    /** What a part paints in its face. */
    @FunctionalInterface
    interface FacePainting {
        void paint(Face face);
    }

    /** The outline of a body {@code width} × {@code height} pixels: the chips' rounded rectangle, or another shape. */
    @FunctionalInterface
    interface Outline {
        Shape of(double width, double height);
    }

    /**
     * Paints {@code type}'s body, its face with {@code painting}, then the red outline (when {@code problem}) and the
     * pins.
     */
    static void paint(Graphics2D graphics, ComponentType type, boolean problem, ColorScheme scheme,
                      FacePainting painting) {
        paint(graphics, type, problem, scheme, GameBoyPartBody::roundedRectangle, painting);
    }

    private static Shape roundedRectangle(double width, double height) {
        return new RoundRectangle2D.Double(0, 0, width, height, CORNER, CORNER);
    }

    /** {@link #paint(Graphics2D, ComponentType, boolean, ColorScheme, FacePainting)} with a body of its own shape. */
    static void paint(Graphics2D graphics, ComponentType type, boolean problem, ColorScheme scheme, Outline shape,
                      FacePainting painting) {
        double width = type.size().width() * UNIT;
        double height = type.size().height() * UNIT;
        Shape outline = shape.of(width, height);
        PainterSupport.body(graphics, outline, scheme);
        boolean sideways = PainterSupport.turnedSideways(graphics);
        GameBoyPinNames.FaceBox frame = new GameBoyPinNames.FaceBox(sideways ? height : width,
                sideways ? width : height);
        AffineTransform faceToBody = PartTransform.uprightAbout(PainterSupport.screenOrientation(graphics),
                width / 2, height / 2);
        faceToBody.translate((width - frame.width()) / 2, (height - frame.height()) / 2);
        Graphics2D face = (Graphics2D) graphics.create();
        try {
            face.transform(faceToBody);
            painting.paint(new Face(face, frame, faceToBody, sideways));
            if (problem) {
                graphics.setColor(GameBoyCorePanels.stopped(scheme));
                graphics.setStroke(PROBLEM_STROKE);
                graphics.draw(outline);
            }
            PainterSupport.pinDots(graphics, type, scheme);
            GameBoyPinNames.paint(face, type, faceToBody, frame, scheme);
        } finally {
            face.dispose();
        }
    }
}
