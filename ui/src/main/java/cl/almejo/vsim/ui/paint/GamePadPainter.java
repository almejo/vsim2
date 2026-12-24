package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.GamePadTypes;
import cl.almejo.vsim.core.value.Value;
import cl.almejo.vsim.ui.i18n.Messages;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RectangularShape;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.paint.PainterSupport.UNIT;

/**
 * «Control de juego»: a title bar (the part is moved from there and from between the buttons), a cross of four arrows,
 * the round A and B, and Select and Start below, each where {@link GamePadLayout} says. A released button stands out
 * with a shadow; a held one sinks onto it, gets a thick outline and fills with the colour of 1. With one pin per button
 * each pin has its arrow or name beside it. While it has the window's keyboard ({@link #paintPlaying}) it takes the
 * Teclado's capture look and its title says «Jugando… Esc para salir». Colours come from the scheme at paint time.
 */
public final class GamePadPainter implements ComponentPainter {

    private static final String BUTTON_KEY_PREFIX = "gamePad.button.";
    static final float TITLE_TEXT_SIZE = 7f;
    /** The body stops one unit before the pins, which hang from it by their leads. */
    private static final double BODY_WIDTH = (GamePadTypes.SIZE.width() - 1) * UNIT;
    private static final double BODY_HEIGHT = GamePadTypes.SIZE.height() * UNIT;
    private static final double TITLE_MARGIN = 4;
    static final double TITLE_TEXT_WIDTH = BODY_WIDTH - 2 * TITLE_MARGIN;
    /** How far a held button sinks: as deep as the shadow of a released one. */
    private static final double TRAVEL = 1.5;
    private static final float RELEASED_STROKE = 1f;
    private static final float HELD_STROKE = 2.2f;
    private static final double ARROW_SIZE = 6.5;
    private static final float LETTER_SIZE = 9f;
    private static final float NAME_SIZE = 6f;
    /** How far below the middle of Select and Start their names are. */
    private static final double NAME_DROP = 10;
    private static final double NAME_WIDTH = 27;
    private static final double PIN_ARROW_SIZE = 4.5;
    private static final float PIN_NAME_SIZE = 5f;
    private static final double PIN_NAME_INSET = 3;
    private static final double PIN_NAME_WIDTH = 18;

    @Override
    public Optional<IconDrawing> iconDrawing() {
        return Optional.of(GameBoyIcons.GAME_PAD);
    }

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme) {
        paint(graphics, type, parameters, state, scheme, new KeyboardPainter.Capture(scheme.selection(), false));
    }

    /** Draws the control as {@link #paint} does, while it has the window's keyboard. */
    public void paintPlaying(Graphics2D graphics, ComponentType type, Map<String, Object> parameters,
                             VisibleState state, ColorScheme scheme) {
        paint(graphics, type, parameters, state, scheme, new KeyboardPainter.Capture(scheme.selection(), true));
    }

    private static void paint(Graphics2D graphics, ComponentType baseOrPlacedType, Map<String, Object> parameters,
                              VisibleState state, ColorScheme scheme, KeyboardPainter.Capture capture) {
        ComponentType type = baseOrPlacedType.pinCount() == 1 ? baseOrPlacedType.specializedFor(parameters)
                : baseOrPlacedType;
        for (PinSpec pin : type.pins()) {
            double pinY = pin.position().y() * UNIT;
            PainterSupport.pinLead(graphics, pin, BODY_WIDTH, pinY, pin.position().x() * UNIT, pinY, scheme);
        }
        KeyboardPainter.paintFrame(graphics, BODY_WIDTH, BODY_HEIGHT, scheme, capture);
        paintTitle(graphics, type, scheme, capture);
        GamePadLayout layout = GamePadLayout.of(type);
        graphics.setColor(scheme.componentShade());
        graphics.fill(layout.hub());
        long held = state instanceof VisibleState.SwitchState switchState && switchState.value().isFullyDefined()
                ? switchState.value().bits() : 0L;
        for (int button = 0; button < GamePadTypes.WIDTH; button++) {
            paintButton(graphics, layout, button, (held >> button & 1L) == 1L, scheme);
        }
        if (type.pinCount() > 1) {
            paintPinNames(graphics, type, scheme);
        }
        PainterSupport.pinDots(graphics, type, scheme);
    }

    private static void paintTitle(Graphics2D graphics, ComponentType type, ColorScheme scheme,
                                   KeyboardPainter.Capture capture) {
        String title = capture.capturing() ? Messages.text("gamePad.painter.playing")
                : Messages.componentName(type.id());
        Rectangle2D box = new Rectangle2D.Double(TITLE_MARGIN, 0, TITLE_TEXT_WIDTH, KeyboardPainter.TITLE_HEIGHT);
        PainterSupport.textAlong(graphics, title, box, TITLE_TEXT_SIZE,
                capture.capturing() ? KeyboardPainter.textOn(capture.accent()) : scheme.text());
    }

    /** The cap of button {@code button} as it is drawn: a held one sinks. */
    static Shape capOf(GamePadLayout layout, int button, boolean held) {
        return lowered(layout.shapeOf(button), held ? TRAVEL : 0);
    }

    private static Shape lowered(RectangularShape shape, double distance) {
        shape.setFrame(shape.getX(), shape.getY() + distance, shape.getWidth(), shape.getHeight());
        return shape;
    }

    private static void paintButton(Graphics2D graphics, GamePadLayout layout, int button, boolean held,
                                    ColorScheme scheme) {
        if (!held) {
            graphics.setColor(scheme.shadow());
            graphics.fill(capOf(layout, button, true));
        }
        Color fill = held ? SignalColors.valueColor(Value.ONE, scheme) : scheme.componentFill();
        Shape cap = capOf(layout, button, held);
        graphics.setColor(fill);
        graphics.fill(cap);
        graphics.setColor(scheme.componentStroke());
        graphics.setStroke(new BasicStroke(held ? HELD_STROKE : RELEASED_STROKE));
        graphics.draw(cap);
        paintMark(graphics, layout, button, held ? TRAVEL : 0, held ? SwitchPainter.textColor(fill) : scheme.text());
        if (button >= GamePadTypes.SELECT) {
            Point2D centre = layout.centreOf(button);
            PainterSupport.textAlong(graphics, nameOf(button), boxAround(centre.getX(), centre.getY() + NAME_DROP,
                    NAME_WIDTH), NAME_SIZE, scheme.text());
        }
    }

    /** The arrow or the letter on the cap of {@code button}, {@code lowered} with it; Select and Start have none. */
    private static void paintMark(Graphics2D graphics, GamePadLayout layout, int button, double lowered,
                                  Color color) {
        Point2D centre = layout.centreOf(button);
        Point2D shown = new Point2D.Double(centre.getX(), centre.getY() + lowered);
        if (GamePadTypes.isArrow(button)) {
            graphics.setColor(color);
            graphics.fill(GamePadLayout.arrowHead(button, shown, ARROW_SIZE));
        } else if (button < GamePadTypes.SELECT) {
            PainterSupport.centeredText(graphics, nameOf(button), shown.getX(), shown.getY(), LETTER_SIZE, color);
        }
    }

    /** Beside each pin, inside the body, which button it is: its arrow, turned with the part, or its name. */
    private static void paintPinNames(Graphics2D graphics, ComponentType type, ColorScheme scheme) {
        for (int button = 0; button < type.pinCount(); button++) {
            double pinY = type.pin(button).position().y() * UNIT;
            if (GamePadTypes.isArrow(button)) {
                Point2D centre = new Point2D.Double(BODY_WIDTH - PIN_NAME_INSET - PIN_ARROW_SIZE / 2, pinY);
                graphics.setColor(scheme.text());
                graphics.fill(GamePadLayout.arrowHead(button, centre, PIN_ARROW_SIZE));
            } else if (PainterSupport.turnedSideways(graphics)) {
                // the pins are side by side: upright names would run over each other
                PainterSupport.textAlong(graphics, nameOf(button), boxAround(BODY_WIDTH - PIN_NAME_INSET
                        - PIN_NAME_WIDTH / 2, pinY, PIN_NAME_WIDTH), PIN_NAME_SIZE, scheme.text());
            } else {
                PainterSupport.uprightText(graphics, nameOf(button), BODY_WIDTH - PIN_NAME_INSET, pinY,
                        PIN_NAME_SIZE, scheme.text(), PainterSupport.alongLocalX(graphics, PainterSupport.ALIGN_RIGHT));
            }
        }
    }

    /** The place of a one-line name {@code width} pixels long at most, centred there. */
    private static Rectangle2D boxAround(double centreX, double centreY, double width) {
        return new Rectangle2D.Double(centreX - width / 2, centreY - UNIT / 2, width, UNIT);
    }

    private static String nameOf(int button) {
        return Messages.text(BUTTON_KEY_PREFIX + GamePadTypes.BUTTON_NAMES.get(button));
    }
}
