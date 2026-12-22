package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.GameBoySystemTypes;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static cl.almejo.vsim.ui.paint.PainterSupport.UNIT;

/**
 * The pins' names of the «Sistema Game Boy» with their width («A[16]») just inside the body, painted in the face's
 * upright frame wherever the part's turn put each pin: beside it on a left or right edge, along the top or bottom edge
 * (names that would touch go on a second line) otherwise. The clock gets its triangle.
 */
final class GameBoySystemPinNames {

    private static final double INSET = 7;
    private static final double TRIANGLE_HALF = 6;
    private static final double TRIANGLE_DEPTH = 9;
    private static final double LABEL_GAP = 3;
    private static final double FIRST_LINE = 7;
    private static final double LINE_STEP = 11;
    private static final double EDGE_MARGIN = 3;
    private static final double NAMES_GAP = 2;
    private static final int LINES = 2;
    private static final float NAME_SIZE = 7.5f;
    private static final BasicStroke TRIANGLE_STROKE = new BasicStroke(1.5f);

    private GameBoySystemPinNames() {
    }

    /** The edge of the face a pin is on, seen upright. */
    private enum Edge { LEFT, RIGHT, TOP, BOTTOM }

    /** A pin on the face: where, on which edge, its text and its width in pixels. */
    private record Placed(Point2D at, Edge edge, String text, double width, boolean clock) {
    }

    // CPD-OFF: the twin of GameBoyCorePinNames (another task's file, not touched here); unify the two at merge
    /**
     * Paints the names of {@code type}'s pins on {@code graphics}, which is in the face's frame of {@code frameSize};
     * {@code faceToBody} maps that frame onto the body's local pixels.
     */
    static void paint(Graphics2D graphics, ComponentType type, AffineTransform faceToBody,
                      GameBoySystemFace.Frame frameSize, ColorScheme scheme) {
        AffineTransform bodyToFace;
        try {
            bodyToFace = faceToBody.createInverse();
        } catch (NoninvertibleTransformException exception) {
            throw new IllegalStateException("the face's frame cannot be undone", exception);
        }
        List<Placed> top = new ArrayList<>();
        List<Placed> bottom = new ArrayList<>();
        for (PinSpec pin : type.pins()) {
            Point2D at = bodyToFace.transform(new Point2D.Double(pin.position().x() * UNIT,
                    pin.position().y() * UNIT), null);
            String text = pin.width() > 1 ? pin.name() + "[" + pin.width() + "]" : pin.name();
            Placed placed = new Placed(at, edgeOf(at, frameSize), text,
                    GameBoyCorePanels.width(graphics, text, NAME_SIZE, false),
                    GameBoySystemTypes.PIN_CLK.equals(pin.name()));
            switch (placed.edge()) {
                case TOP -> top.add(placed);
                case BOTTOM -> bottom.add(placed);
                default -> besideEdge(graphics, placed, scheme);
            }
        }
        alongEdge(graphics, top, frameSize, true, scheme);
        alongEdge(graphics, bottom, frameSize, false, scheme);
    }

    private static Edge edgeOf(Point2D at, GameBoySystemFace.Frame frame) {
        double[] distances = {at.getX(), frame.width() - at.getX(), at.getY(), frame.height() - at.getY()};
        int nearest = 0;
        for (int index = 1; index < distances.length; index++) {
            if (distances[index] < distances[nearest]) {
                nearest = index;
            }
        }
        return Edge.values()[nearest];
    }

    /** A pin on the left or right edge: its name inside the body at its row, the clock after its triangle. */
    private static void besideEdge(Graphics2D graphics, Placed placed, ColorScheme scheme) {
        boolean left = placed.edge() == Edge.LEFT;
        double direction = left ? 1 : -1;
        double inset = INSET;
        if (placed.clock()) {
            strokeTriangle(graphics, placed, direction, 0, scheme);
            inset += TRIANGLE_DEPTH - 1;
        }
        GameBoyCorePanels.text(graphics, placed.text(), placed.at().getX() + direction * inset, placed.at().getY(),
                NAME_SIZE, scheme.text(), left ? PainterSupport.ALIGN_LEFT : PainterSupport.ALIGN_RIGHT, false);
    }

    /** The pins of one top or bottom edge, left to right, each name centred on its pin on the first free line. */
    private static void alongEdge(Graphics2D graphics, List<Placed> pins, GameBoySystemFace.Frame frame,
                                  boolean top, ColorScheme scheme) {
        GameBoyCoreNameLines lines = new GameBoyCoreNameLines(LINES, NAMES_GAP);
        for (Placed placed : pins.stream().sorted(Comparator.comparingDouble(each -> each.at().getX())).toList()) {
            double start = nameStart(placed, frame.width());
            int line = lines.place(new GameBoyCoreNameLines.Span(start, start + placed.width()));
            double y = top ? FIRST_LINE + line * LINE_STEP : frame.height() - FIRST_LINE - line * LINE_STEP;
            if (placed.clock()) {
                strokeTriangle(graphics, placed, 0, top ? 1 : -1, scheme);
            }
            GameBoyCorePanels.text(graphics, placed.text(), start, y, NAME_SIZE, scheme.text(),
                    PainterSupport.ALIGN_LEFT, false);
        }
    }

    /** Where a name starts along the edge: centred on its pin and inside the body, the clock's beside its triangle. */
    private static double nameStart(Placed placed, double faceWidth) {
        double pinX = placed.at().getX();
        if (placed.clock()) {
            double right = pinX + TRIANGLE_HALF + LABEL_GAP;
            return right + placed.width() <= faceWidth - EDGE_MARGIN ? right
                    : pinX - TRIANGLE_HALF - LABEL_GAP - placed.width();
        }
        return Math.max(EDGE_MARGIN, Math.min(faceWidth - EDGE_MARGIN - placed.width(), pinX - placed.width() / 2));
    }

    /** The clock's triangle, its tip inward: along x when {@code alongX} is not 0, else along y by {@code alongY}. */
    private static void strokeTriangle(Graphics2D graphics, Placed placed, double alongX, double alongY,
                                       ColorScheme scheme) {
        double x = placed.at().getX();
        double y = placed.at().getY();
        Path2D.Double triangle = new Path2D.Double();
        if (alongX != 0) {
            triangle.moveTo(x, y - TRIANGLE_HALF);
            triangle.lineTo(x + alongX * TRIANGLE_DEPTH, y);
            triangle.lineTo(x, y + TRIANGLE_HALF);
        } else {
            triangle.moveTo(x - TRIANGLE_HALF, y);
            triangle.lineTo(x, y + alongY * TRIANGLE_DEPTH);
            triangle.lineTo(x + TRIANGLE_HALF, y);
        }
        graphics.setColor(scheme.componentStroke());
        graphics.setStroke(TRIANGLE_STROKE);
        graphics.draw(triangle);
    }
    // CPD-ON
}
