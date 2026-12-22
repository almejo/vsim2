package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoySystemState;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.RoundRectangle2D;
import java.util.Map;

import static cl.almejo.vsim.ui.paint.PainterSupport.UNIT;

/**
 * The «Sistema Game Boy» (mockup 2026-12-21): a body with its pins named with their width (the clock with its
 * triangle) and, inside, the face {@link GameBoySystemFace} draws. A part with an input it cannot read has a red
 * outline. Whatever its turn, the face reads upright: the pins' names go around the face where the turn put the pins.
 */
public final class GameBoySystemPainter implements ComponentPainter {

    private static final double CORNER = 8;
    private static final BasicStroke PROBLEM_STROKE = new BasicStroke(3f);

    // CPD-OFF: the twin of GameBoyCorePainter's paint (another task's file, not touched here); unify at merge
    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme) {
        GameBoySystemState shown = state instanceof GameBoySystemState system ? system : GameBoySystemFace.sample();
        double width = type.size().width() * UNIT;
        double height = type.size().height() * UNIT;
        Shape outline = new RoundRectangle2D.Double(0, 0, width, height, CORNER, CORNER);
        PainterSupport.body(graphics, outline, scheme);
        boolean sideways = PainterSupport.turnedSideways(graphics);
        GameBoySystemFace.Frame frame = new GameBoySystemFace.Frame(sideways ? height : width,
                sideways ? width : height);
        AffineTransform faceToBody = PartTransform.uprightAbout(PainterSupport.screenOrientation(graphics),
                width / 2, height / 2);
        faceToBody.translate((width - frame.width()) / 2, (height - frame.height()) / 2);
        Graphics2D face = (Graphics2D) graphics.create();
        try {
            face.transform(faceToBody);
            GameBoySystemFace.paint(face, Messages.componentName(type.id()), frame, shown, scheme);
            if (!GameBoySystemTexts.notes(shown).isEmpty()) {
                graphics.setColor(GameBoyCorePanels.stopped(scheme));
                graphics.setStroke(PROBLEM_STROKE);
                graphics.draw(outline);
            }
            PainterSupport.pinDots(graphics, type, scheme);
            GameBoySystemPinNames.paint(face, type, faceToBody, frame, scheme);
        } finally {
            face.dispose();
        }
    }
    // CPD-ON
}
