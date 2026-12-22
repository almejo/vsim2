package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.standard.GameBoyCoreTypes;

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
 * The pins' names of the «Núcleo Game Boy (SM83)» and of the «Video Game Boy» with their width («DI[8]») just inside
 * the body, and the clock's triangle on CLK, painted in the face's upright frame wherever the part's turn put each
 * pin: beside it on the left or right edge, along the top or bottom edge of a part turned a quarter, where
 * neighbouring names that would touch go on a second line so that every one reads.
 */
final class GameBoyCorePinNames {

    private static final double INSET = 7;
    /** How near an edge of the frame a pin is to be on it, in pixels (the transforms are not exact). */
    private static final double ON_EDGE = 0.5;
    private static final double CLOCK_TRIANGLE_HALF = 6;
    private static final double CLOCK_TRIANGLE_DEPTH = 9;
    private static final double CLOCK_LABEL_GAP = 3;
    private static final double FIRST_LINE = 7;
    private static final double LINE_STEP = 11;
    private static final double EDGE_MARGIN = 3;
    private static final double NAMES_GAP = 2;
    private static final int LINES = 2;
    private static final float NAME_SIZE = 7.5f;
    private static final BasicStroke CLOCK_STROKE = new BasicStroke(1.5f);

    private GameBoyCorePinNames() {
    }

    /** A pin on the face: where, its text and whether it is the clock. */
    private record Placed(PinSpec pin, Point2D at, String text, double width) {

        boolean clock() {
            return GameBoyCoreTypes.PIN_CLK.equals(pin.name());
        }
    }

    /**
     * The upright frame the names are painted in, {@code width} × {@code height} pixels: a pin on its top or bottom
     * edge (every side pin of a part turned a quarter, the bottom pins of an upright one) is named along that edge, the
     * others beside theirs.
     */
    record FaceBox(double width, double height) {
    }

    /**
     * Paints the names of {@code type}'s pins on {@code graphics}, which is in the face's frame; {@code faceToBody}
     * is the transform that maps that frame onto the body's local pixels.
     */
    static void paint(Graphics2D graphics, ComponentType type, AffineTransform faceToBody,
                      GameBoyCoreFace.Frame frame, ColorScheme scheme) {
        paint(graphics, type, faceToBody, new FaceBox(frame.width(), frame.height()), scheme);
    }

    /** The same for any part whose face is painted upright in {@code frame} (the «Video Game Boy» too). */
    static void paint(Graphics2D graphics, ComponentType type, AffineTransform faceToBody, FaceBox frame,
                      ColorScheme scheme) {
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
            Placed placed = new Placed(pin, at, text, GameBoyCorePanels.width(graphics, text, NAME_SIZE, false));
            boolean onTopOrBottom = Math.abs(at.getY()) < ON_EDGE || Math.abs(at.getY() - frame.height()) < ON_EDGE;
            if (onTopOrBottom) {
                (at.getY() < frame.height() / 2 ? top : bottom).add(placed);
            } else {
                besideEdge(graphics, placed, at.getX() < frame.width() / 2, scheme);
            }
        }
        alongEdge(graphics, top, frame, true, scheme);
        alongEdge(graphics, bottom, frame, false, scheme);
    }

    /** A pin on the left or right edge: its name inside the body at its row, the clock after its triangle. */
    private static void besideEdge(Graphics2D graphics, Placed placed, boolean left, ColorScheme scheme) {
        double inset = INSET;
        double direction = left ? 1 : -1;
        if (placed.clock()) {
            Path2D.Double triangle = new Path2D.Double();
            triangle.moveTo(placed.at().getX(), placed.at().getY() - CLOCK_TRIANGLE_HALF);
            triangle.lineTo(placed.at().getX() + direction * CLOCK_TRIANGLE_DEPTH, placed.at().getY());
            triangle.lineTo(placed.at().getX(), placed.at().getY() + CLOCK_TRIANGLE_HALF);
            strokeTriangle(graphics, triangle, scheme);
            inset += CLOCK_TRIANGLE_DEPTH - 1;
        }
        GameBoyCorePanels.text(graphics, placed.text(), placed.at().getX() + direction * inset, placed.at().getY(),
                NAME_SIZE, scheme.text(), left ? PainterSupport.ALIGN_LEFT : PainterSupport.ALIGN_RIGHT, false);
    }

    /**
     * The pins of one edge of a stacked face, from one end to the other: each name centred under (or over) its pin
     * and kept inside the body, on the first line where it touches no other, else on the second. The clock's name
     * sits beside its triangle.
     */
    private static void alongEdge(Graphics2D graphics, List<Placed> pins, FaceBox frame,
                                  boolean top, ColorScheme scheme) {
        GameBoyCoreNameLines lines = new GameBoyCoreNameLines(LINES, NAMES_GAP);
        for (Placed placed : pins.stream().sorted(Comparator.comparingDouble(each -> each.at().getX())).toList()) {
            double start = nameStart(placed, frame.width());
            int line = lines.place(new GameBoyCoreNameLines.Span(start, start + placed.width()));
            double y = top ? FIRST_LINE + line * LINE_STEP : frame.height() - FIRST_LINE - line * LINE_STEP;
            if (placed.clock()) {
                triangleOnTopOrBottom(graphics, placed, top, scheme);
            }
            GameBoyCorePanels.text(graphics, placed.text(), start, y, NAME_SIZE, scheme.text(),
                    PainterSupport.ALIGN_LEFT, false);
        }
    }

    /** Where a name starts along the edge: centred on its pin and inside the body, the clock's beside its triangle. */
    private static double nameStart(Placed placed, double faceWidth) {
        double pinX = placed.at().getX();
        if (placed.clock()) {
            double right = pinX + CLOCK_TRIANGLE_HALF + CLOCK_LABEL_GAP;
            return right + placed.width() <= faceWidth - EDGE_MARGIN ? right
                    : pinX - CLOCK_TRIANGLE_HALF - CLOCK_LABEL_GAP - placed.width();
        }
        return Math.max(EDGE_MARGIN, Math.min(faceWidth - EDGE_MARGIN - placed.width(), pinX - placed.width() / 2));
    }

    private static void triangleOnTopOrBottom(Graphics2D graphics, Placed placed, boolean top, ColorScheme scheme) {
        double direction = top ? 1 : -1;
        Path2D.Double triangle = new Path2D.Double();
        triangle.moveTo(placed.at().getX() - CLOCK_TRIANGLE_HALF, placed.at().getY());
        triangle.lineTo(placed.at().getX(), placed.at().getY() + direction * CLOCK_TRIANGLE_DEPTH);
        triangle.lineTo(placed.at().getX() + CLOCK_TRIANGLE_HALF, placed.at().getY());
        strokeTriangle(graphics, triangle, scheme);
    }

    private static void strokeTriangle(Graphics2D graphics, Path2D.Double triangle, ColorScheme scheme) {
        graphics.setColor(scheme.componentStroke());
        graphics.setStroke(CLOCK_STROKE);
        graphics.draw(triangle);
    }
}
