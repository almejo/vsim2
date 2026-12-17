package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.GamePadTypes;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.value.Value;

import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.util.Map;

/**
 * «Control de juego», a plain first drawing: a rounded body with one dot per button, filled with the colour of 1 while
 * the button is held, and a lead from the body to each output pin. The real drawing (arrows, A, B, Select, Start, held
 * buttons that sink) replaces it.
 */
public final class GamePadPainter implements ComponentPainter {

    private static final double UNIT = GridPoint.PIXELS_PER_UNIT;
    private static final double BODY_WIDTH = (GamePadTypes.SIZE.width() - 2) * UNIT;
    private static final double BODY_HEIGHT = GamePadTypes.SIZE.height() * UNIT - 1;
    private static final double CORNER = 10;
    private static final double DOT_RADIUS = 5;
    private static final double DOT_SPACING = 4 * UNIT / 2;

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme) {
        long held = state instanceof VisibleState.SwitchState switchState && switchState.value().isFullyDefined()
                ? switchState.value().bits() : 0L;
        for (int pin = 0; pin < type.pinCount(); pin++) {
            double pinY = type.pin(pin).position().y() * UNIT;
            PainterSupport.lead(graphics, BODY_WIDTH, pinY, type.pin(pin).position().x() * UNIT, pinY, scheme);
        }
        PainterSupport.body(graphics, new RoundRectangle2D.Double(0.5, 0.5, BODY_WIDTH, BODY_HEIGHT, CORNER, CORNER),
                scheme);
        for (int button = 0; button < GamePadTypes.WIDTH; button++) {
            double centreX = BODY_WIDTH / 2 + (button % 4 - 1.5) * DOT_SPACING;
            double centreY = BODY_HEIGHT / 2 + (button / 4 == 0 ? -1 : 1) * DOT_SPACING / 2;
            Ellipse2D dot = new Ellipse2D.Double(centreX - DOT_RADIUS, centreY - DOT_RADIUS, 2 * DOT_RADIUS,
                    2 * DOT_RADIUS);
            boolean isHeld = ((held >> button) & 1L) == 1L;
            graphics.setColor(isHeld ? SignalColors.valueColor(Value.ONE, scheme) : scheme.componentFill());
            graphics.fill(dot);
            PainterSupport.outline(graphics, dot, scheme);
        }
        PainterSupport.pinDots(graphics, type, scheme);
    }
}
