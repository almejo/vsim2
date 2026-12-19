package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.GameBoyCoreState;
import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Map;

import static cl.almejo.vsim.ui.paint.PainterSupport.UNIT;

/**
 * The «Núcleo Game Boy (SM83)» (spec §6, drawing approved 2026-12-19): a body with its pins named with their width
 * (the clock with its triangle) and, inside, the face {@link GameBoyCoreFace} draws. «Mostrar el bus» takes the bus
 * line out of the instruction panel and «Mostrar registros» leaves only that panel (the part is shorter). A stopped
 * core has a red outline. Not mirrorable; turned a quarter it is drawn folded (title and instruction only), as the
 * memories are.
 */
public final class GameBoyCorePainter implements ComponentPainter {

    private static final double CORNER = 8;
    private static final double PIN_NAME_INSET = 7;
    private static final double CLOCK_TRIANGLE_HALF = 6;
    private static final double CLOCK_TRIANGLE_DEPTH = 9;
    private static final float PIN_NAME_SIZE = 7.5f;
    private static final BasicStroke STOPPED_STROKE = new BasicStroke(3f);
    private static final BasicStroke CLOCK_STROKE = new BasicStroke(1.5f);

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme) {
        Map<String, Object> resolved = type.resolveParameters(parameters);
        GameBoyCoreState shown = state instanceof GameBoyCoreState core ? core : GameBoyCoreFace.sample();
        double width = type.size().width() * UNIT;
        double height = type.size().height() * UNIT;
        Shape outline = new RoundRectangle2D.Double(0, 0, width, height, CORNER, CORNER);
        PainterSupport.body(graphics, outline, scheme);
        String title = Messages.componentName(type.id());
        if (PainterSupport.turnedSideways(graphics)) {
            GameBoyCoreFace.paintFolded(graphics, title, height, shown, scheme);
        } else {
            GameBoyCoreFace.paint(graphics, title, height, !Boolean.FALSE.equals(resolved.get(
                    GameBoyCoreTypes.SHOW_BUS)), shown, scheme);
        }
        if (shown.state().problem() != null) {
            graphics.setColor(GameBoyCorePanels.stopped(scheme));
            graphics.setStroke(STOPPED_STROKE);
            graphics.draw(outline);
        }
        PainterSupport.pinDots(graphics, type, scheme);
        pinNames(graphics, type, scheme);
    }

    /** Each pin's name with its width («DI[8]») just inside the body, and the clock's triangle on CLK. */
    private static void pinNames(Graphics2D graphics, ComponentType type, ColorScheme scheme) {
        boolean sideways = PainterSupport.turnedSideways(graphics);
        for (PinSpec pin : type.pins()) {
            double pinX = pin.position().x() * UNIT;
            double pinY = pin.position().y() * UNIT;
            boolean left = pin.position().x() == 0;
            String name = pin.width() > 1 ? pin.name() + "[" + pin.width() + "]" : pin.name();
            double inset = sideways ? PIN_NAME_INSET * 2 : PIN_NAME_INSET;
            if (GameBoyCoreTypes.PIN_CLK.equals(pin.name())) {
                clockTriangle(graphics, pinX, pinY, scheme);
                inset += CLOCK_TRIANGLE_DEPTH - 1;
            }
            double alignment = left ? PainterSupport.ALIGN_LEFT : PainterSupport.ALIGN_RIGHT;
            GameBoyCorePanels.text(graphics, name, left ? pinX + inset : pinX - inset, pinY, PIN_NAME_SIZE,
                    scheme.text(), sideways ? PainterSupport.ALIGN_CENTER : alignment, false);
        }
    }

    /** The little triangle that marks an input as a clock, on the body's edge. */
    private static void clockTriangle(Graphics2D graphics, double pinX, double pinY, ColorScheme scheme) {
        Path2D.Double triangle = new Path2D.Double();
        triangle.moveTo(pinX, pinY - CLOCK_TRIANGLE_HALF);
        triangle.lineTo(pinX + CLOCK_TRIANGLE_DEPTH, pinY);
        triangle.lineTo(pinX, pinY + CLOCK_TRIANGLE_HALF);
        graphics.setColor(scheme.componentStroke());
        graphics.setStroke(CLOCK_STROKE);
        graphics.draw(triangle);
    }
}
