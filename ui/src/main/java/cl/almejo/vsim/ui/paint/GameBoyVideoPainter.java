package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyVideoPartState;
import cl.almejo.vsim.core.component.standard.GameBoyVideoTypes;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideo;
import cl.almejo.vsim.core.computer.gameboy.GameBoyVideoEvent;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Map;

import static cl.almejo.vsim.ui.paint.PainterSupport.UNIT;

/**
 * The «Video Game Boy» (mockup 2026-12-21): a body with its title, the pins named with their width (the clock with
 * its triangle, «pantalla» over the screen's pins) and, centred inside, the face {@link GameBoyVideoFace} draws.
 * Whatever its turn, the title and the face read upright; turned a quarter, the names of the side pins go along the
 * top and bottom edges.
 */
public final class GameBoyVideoPainter implements ComponentPainter {

    private static final double CORNER = 8;
    private static final double TITLE_ROW = 13;
    /** A part turned a quarter has its pins' names along the top: the title goes under them. */
    private static final double STACKED_TITLE_ROW = GameBoyCoreFace.LABEL_STRIP + 8;
    private static final float TITLE_SIZE = 11f;
    private static final float GROUP_SIZE = 7f;
    private static final double GROUP_INSET = 7;
    /** Turned a quarter, «pantalla» goes inside the names along the edge, not over them. */
    private static final double STACKED_GROUP_INSET = 20;
    /** Where the face sits below the title's row. */
    private static final double FACE_BELOW_TITLE = 14;
    /** What the palette and a part nobody simulates show: the video as it starts. */
    private static final GameBoyVideoPartState SAMPLE = new GameBoyVideoPartState(GameBoyVideoEvent.NONE, 0,
            new GameBoyVideo().state());

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme) {
        GameBoyVideoPartState shown = state instanceof GameBoyVideoPartState video ? video : SAMPLE;
        double width = type.size().width() * UNIT;
        double height = type.size().height() * UNIT;
        Shape outline = new RoundRectangle2D.Double(0, 0, width, height, CORNER, CORNER);
        PainterSupport.body(graphics, outline, scheme);
        boolean sideways = PainterSupport.turnedSideways(graphics);
        double frameWidth = sideways ? height : width;
        double frameHeight = sideways ? width : height;
        AffineTransform faceToBody = PartTransform.uprightAbout(PainterSupport.screenOrientation(graphics),
                width / 2, height / 2);
        faceToBody.translate((width - frameWidth) / 2, (height - frameHeight) / 2);
        Graphics2D face = (Graphics2D) graphics.create();
        try {
            face.transform(faceToBody);
            double titleRow = sideways ? STACKED_TITLE_ROW : TITLE_ROW;
            GameBoyCorePanels.text(face, Messages.componentName(type.id()), frameWidth / 2, titleRow, TITLE_SIZE,
                    scheme.text(), PainterSupport.ALIGN_CENTER, false);
            Graphics2D content = (Graphics2D) face.create();
            content.translate((frameWidth - GameBoyVideoFace.WIDTH) / 2, titleRow + FACE_BELOW_TITLE);
            GameBoyVideoFace.paint(content, shown, scheme);
            content.dispose();
            PainterSupport.pinDots(graphics, type, scheme);
            GameBoyCorePinNames.paint(face, type, faceToBody,
                    new GameBoyCorePinNames.FaceBox(frameWidth, frameHeight), scheme);
            screenGroup(face, type, faceToBody, sideways, scheme);
        } finally {
            face.dispose();
        }
    }

    /** «pantalla» over the screen's pins, on the right edge (or along the edge they are on, turned a quarter). */
    private static void screenGroup(Graphics2D face, ComponentType type, AffineTransform faceToBody,
                                    boolean sideways, ColorScheme scheme) {
        Point2D at;
        Point2D centre;
        try {
            at = faceToBody.inverseTransform(new Point2D.Double(type.size().width() * UNIT,
                    GameBoyVideoTypes.SCREEN_GROUP_ROW * UNIT), null);
            centre = faceToBody.inverseTransform(new Point2D.Double(type.size().width() * UNIT / 2,
                    type.size().height() * UNIT / 2), null);
        } catch (java.awt.geom.NoninvertibleTransformException exception) {
            throw new IllegalStateException("the face's frame cannot be undone", exception);
        }
        boolean right = at.getX() > GameBoyVideoFace.WIDTH;
        double x = sideways ? at.getX() : at.getX() + (right ? -GROUP_INSET : GROUP_INSET);
        double inward = at.getY() > centre.getY() ? -STACKED_GROUP_INSET : STACKED_GROUP_INSET;
        double y = sideways ? at.getY() + inward : at.getY();
        GameBoyCorePanels.text(face, Messages.text("gameBoyVideo.face.screenGroup"), x, y, GROUP_SIZE,
                GameBoyCorePanels.dim(scheme), right || sideways ? PainterSupport.ALIGN_RIGHT
                        : PainterSupport.ALIGN_LEFT, false);
    }
}
