package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.SequentialTypes;

import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static cl.almejo.vsim.ui.paint.PainterSupport.UNIT;

/**
 * Every flip-flop (D, JK, T, SR) in its 4 x 4 box: inputs on the left with their letters, Q and Q̅ on the right, the
 * clock triangle at the pin in the middle of the bottom edge. The letters come from the pin names, so one painter
 * serves every kind; the symbols (D, J, K, T, S, R, Q, Q̅) are the same in every language. With «CLR y PRE» on, PRE
 * enters at the top edge and CLR at the bottom one, each named in small letters just outside the body.
 */
public final class FlipFlopPainter implements ComponentPainter {

    private static final String CLOCK_PIN = "clock";
    /** How far beside its pin's lead the name of PRE or CLR starts. */
    private static final double EDGE_LABEL_GAP = 3;
    /**
     * How far outside the body's top edge the name of PRE is centred; CLR the same distance below the body edge, past
     * its 2 px lead.
     */
    private static final double EDGE_LABEL_OUTSET = 1.5;
    private static final float EDGE_LABEL_SIZE = 4.5f;
    private static final String NOT_OUTPUT_LABEL = "Q̅";
    private static final double BODY_LEFT = 4;
    private static final double BODY_TOP = 2;
    private static final double BODY_RIGHT = 28;
    private static final double BODY_BOTTOM = 30;
    private static final double LABEL_INSET = 5.5;
    private static final float LABEL_SIZE = 8f;
    /** Q over Q̅ one grid unit (8 px) apart: small enough that the bar of Q̅ clears the Q above it. */
    private static final float CLOSE_LABEL_SIZE = 6.5f;

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme) {
        for (PinSpec pin : type.pins()) {
            paintLead(graphics, pin, scheme);
        }
        PainterSupport.body(graphics, new RoundRectangle2D.Double(BODY_LEFT, BODY_TOP, BODY_RIGHT - BODY_LEFT,
                BODY_BOTTOM - BODY_TOP, 4, 4), scheme);
        for (PinSpec pin : type.pins()) {
            if (pin.name().equals(CLOCK_PIN)) {
                paintClockMark(graphics, pin.position().x() * UNIT, scheme);
            }
        }
        for (Label label : labels(graphics, type)) {
            PainterSupport.uprightText(graphics, label.text(), label.anchorX(), label.anchorY(), label.size(),
                    scheme.text(), label.alignment());
        }
        PainterSupport.pinDots(graphics, type, scheme);
    }

    private static void paintLead(Graphics2D graphics, PinSpec pin, ColorScheme scheme) {
        double pinX = pin.position().x() * UNIT;
        double pinY = pin.position().y() * UNIT;
        if (pin.position().x() == 0) {
            PainterSupport.lead(graphics, pinX, pinY, BODY_LEFT, pinY, scheme);
        } else if (pin.position().y() == 0) {
            PainterSupport.lead(graphics, pinX, pinY, pinX, BODY_TOP, scheme);
        } else if (pinX >= BODY_RIGHT) {
            PainterSupport.lead(graphics, BODY_RIGHT, pinY, pinX, pinY, scheme);
        } else {
            PainterSupport.lead(graphics, pinX, pinY, pinX, BODY_BOTTOM, scheme);
        }
    }

    private static boolean isOnTopOrBottomEdge(PinSpec pin) {
        return pin.position().x() != 0 && pin.position().x() * UNIT < BODY_RIGHT;
    }

    /** A text of the flip-flop: where it is anchored (local pixels), its size and the part of it on the anchor. */
    record Label(String pinName, String text, double anchorX, double anchorY, float size, double alignment) { }

    /** Every letter the flip-flop draws, for its pins. */
    static List<Label> labels(Graphics2D graphics, ComponentType type) {
        List<Label> labels = new ArrayList<>();
        for (PinSpec pin : type.pins()) {
            if (pin.name().equals(CLOCK_PIN)) {
                continue;
            }
            if (isOnTopOrBottomEdge(pin)) {
                labels.add(edgeLabel(graphics, pin));
            } else {
                labels.add(sideLabel(type, pin));
            }
        }
        return labels;
    }

    /** The box of {@code label} as {@code graphics} measures its text, in local pixels. */
    static Rectangle2D boxOf(Graphics2D graphics, Label label) {
        FontMetrics metrics = graphics.getFontMetrics(PainterSupport.BASE_FONT.deriveFont(label.size()));
        double width = FallbackText.width(metrics, label.text(), graphics);
        double height = metrics.getAscent() - metrics.getDescent();
        return new Rectangle2D.Double(label.anchorX() - width * label.alignment(),
                label.anchorY() - height / 2, width, height);
    }

    /** The clock triangle at the bottom edge, for the clock pin at {@code pinX}. */
    static Path2D clockMark(double pinX) {
        Path2D clockMark = new Path2D.Double();
        clockMark.moveTo(pinX - 4, BODY_BOTTOM);
        clockMark.lineTo(pinX, BODY_BOTTOM - 5);
        clockMark.lineTo(pinX + 4, BODY_BOTTOM);
        return clockMark;
    }

    /** The body's outline rectangle. */
    static Rectangle2D bodyBox() {
        return new Rectangle2D.Double(BODY_LEFT, BODY_TOP, BODY_RIGHT - BODY_LEFT,
                BODY_BOTTOM - BODY_TOP);
    }

    /**
     * The name of PRE (top edge) or CLR (bottom edge) in small letters just outside the body, beside the pin's lead:
     * PRE to the right of its pin above the body, CLR to the left of its pin below it. Inside the body there is no
     * room: the inputs, Q and the clock triangle fill it.
     */
    private static Label edgeLabel(Graphics2D graphics, PinSpec pin) {
        boolean top = pin.position().y() == 0;
        String text = pin.name().toUpperCase(Locale.ROOT);
        FontMetrics metrics = graphics.getFontMetrics(PainterSupport.BASE_FONT.deriveFont(EDGE_LABEL_SIZE));
        double halfWidth = FallbackText.width(metrics, text, graphics) / 2;
        double anchorX = pin.position().x() * UNIT + (top ? 1 : -1) * (EDGE_LABEL_GAP + halfWidth);
        double anchorY = top ? -EDGE_LABEL_OUTSET : BODY_BOTTOM + 1 + EDGE_LABEL_OUTSET;
        return new Label(pin.name(), text, anchorX, anchorY, EDGE_LABEL_SIZE, PainterSupport.ALIGN_CENTER);
    }

    private static void paintClockMark(Graphics2D graphics, double pinX, ColorScheme scheme) {
        PainterSupport.outline(graphics, clockMark(pinX), scheme);
    }

    /** How a pin's name reads for the user: the flip-flop's {@code nQ} is Q̅, every other name as it is. */
    public static String shownPinName(String pinName) {
        return pinName.equals(SequentialTypes.NOT_OUTPUT_PIN) ? NOT_OUTPUT_LABEL : pinName;
    }

    /** An input's letter inside the body next to its pin, Q or Q̅ next to an output. */
    private static Label sideLabel(ComponentType type, PinSpec pin) {
        boolean left = pin.position().x() == 0;
        String text = pin.name().equals(SequentialTypes.NOT_OUTPUT_PIN) ? NOT_OUTPUT_LABEL
                : pin.name().toUpperCase(Locale.ROOT);
        double centerX = left ? BODY_LEFT + LABEL_INSET : BODY_RIGHT - LABEL_INSET;
        return new Label(pin.name(), text, centerX, pin.position().y() * UNIT, labelSize(type, pin),
                PainterSupport.ALIGN_CENTER);
    }

    /** {@link #LABEL_SIZE}, smaller when a pin on the same side is one grid unit away (D's Q and Q̅). */
    private static float labelSize(ComponentType type, PinSpec pin) {
        int nearest = type.pins().stream().filter(other -> other != pin)
                .filter(other -> other.position().x() == pin.position().x())
                .mapToInt(other -> Math.abs(other.position().y() - pin.position().y())).min()
                .orElse(Integer.MAX_VALUE);
        return nearest > 1 ? LABEL_SIZE : CLOSE_LABEL_SIZE;
    }
}
