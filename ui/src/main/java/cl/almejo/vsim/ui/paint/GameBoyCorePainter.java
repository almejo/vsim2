package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.RoundRectangle2D;
import java.util.Map;

import static cl.almejo.vsim.ui.paint.PainterSupport.UNIT;

/**
 * The «Núcleo Game Boy (SM83)» (spec §6, drawing approved 2026-12-19): a body with its pins named with their width
 * (the clock with its triangle) and, inside, the face {@link GameBoyCoreFace} draws. «Mostrar el bus» takes the bus
 * lines out of the instruction panel and «Mostrar registros» leaves only that panel (the part is shorter). A stopped
 * core has a red outline. Whatever its turn, the face reads upright: turned a quarter, its panels are stacked in the
 * tall body (spec §12).
 */
public final class GameBoyCorePainter implements ComponentPainter {

    private static final double CORNER = 8;
    private static final BasicStroke STOPPED_STROKE = new BasicStroke(3f);

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme) {
        Map<String, Object> resolved = type.resolveParameters(parameters);
        GameBoyCoreState shown = state instanceof GameBoyCoreState core ? core : GameBoyCoreFace.sample();
        double width = type.size().width() * UNIT;
        double height = type.size().height() * UNIT;
        Shape outline = new RoundRectangle2D.Double(0, 0, width, height, CORNER, CORNER);
        PainterSupport.body(graphics, outline, scheme);
        boolean sideways = PainterSupport.turnedSideways(graphics);
        GameBoyCoreFace.Frame frame = new GameBoyCoreFace.Frame(sideways ? height : width, sideways ? width : height,
                GameBoyCoreTypes.showsRegisters(resolved), !Boolean.FALSE.equals(resolved.get(
                GameBoyCoreTypes.SHOW_BUS)));
        AffineTransform faceToBody = faceToBody(graphics, width, height, frame);
        Graphics2D face = (Graphics2D) graphics.create();
        try {
            face.transform(faceToBody);
            GameBoyCoreFace.paint(face, Messages.componentName(type.id()), frame, shown, scheme);
            if (shown.state().problem() != null) {
                graphics.setColor(GameBoyCorePanels.stopped(scheme));
                graphics.setStroke(STOPPED_STROKE);
                graphics.draw(outline);
            }
            PainterSupport.pinDots(graphics, type, scheme);
            GameBoyCorePinNames.paint(face, type, faceToBody, frame, scheme);
        } finally {
            face.dispose();
        }
    }

    /**
     * Maps the face's frame, always upright on screen, onto the body: the part's turn and mirror undone about its
     * centre, and a face that is taller than wide (turned a quarter) centred in the body.
     */
    private static AffineTransform faceToBody(Graphics2D graphics, double width, double height,
                                              GameBoyCoreFace.Frame frame) {
        AffineTransform faceToBody = PartTransform.uprightAbout(PainterSupport.screenOrientation(graphics),
                width / 2, height / 2);
        faceToBody.translate((width - frame.width()) / 2, (height - frame.height()) / 2);
        return faceToBody;
    }
}
