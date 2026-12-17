package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.standard.GamePadTypes;

import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RectangularShape;
import java.awt.geom.RoundRectangle2D;
import java.util.OptionalInt;

/**
 * Where each button of a «Control de juego» is, in the part's own pixels: the painter draws these shapes and the mouse
 * asks which one it is on, so a button is pressed exactly where it is seen. Buttons are named by their bit (0 = right …
 * 7 = start, {@link GamePadTypes#BUTTON_NAMES}).
 *
 * @param left how far from the left edge the buttons start: centred, or leaving the right side to the pins' names
 */
public record GamePadLayout(double left) {

    /** The bits of the arrows, right, left, up and down, come first. */
    static final int ARROWS = 4;
    static final int A = 4;
    static final int B = 5;
    static final int SELECT = 6;

    /** The hub of the cross, half its side, and how far each arm reaches from its middle. */
    private static final double CROSS_X = 26;
    private static final double CROSS_Y = 47;
    private static final double HALF_ARM = 6.5;
    private static final double ARM_REACH = 20;
    private static final double ARM_CORNER = 3;
    private static final double ROUND_RADIUS = 8.5;
    private static final Point2D A_CENTRE = new Point2D.Double(79, 42);
    private static final Point2D B_CENTRE = new Point2D.Double(60.5, 53);
    private static final double PILL_Y = 78;
    private static final double SELECT_X = 34;
    private static final double START_X = 62;
    private static final double PILL_WIDTH = 20;
    private static final double PILL_HEIGHT = 7;
    /** Half of what the pins' names take: with one pin the buttons are centred in the body. */
    private static final double CENTRED_LEFT = 11;

    /** The layout of a control of {@code type} (already specialized: its pins decide it). */
    public static GamePadLayout of(ComponentType type) {
        return new GamePadLayout(type.pinCount() == 1 ? CENTRED_LEFT : 0);
    }

    /** The shape of button {@code button}, released. */
    RectangularShape shapeOf(int button) {
        if (button < ARROWS) {
            return armOf(button);
        }
        Point2D centre = centreOf(button);
        if (button < SELECT) {
            return new Ellipse2D.Double(centre.getX() - ROUND_RADIUS, centre.getY() - ROUND_RADIUS,
                    2 * ROUND_RADIUS, 2 * ROUND_RADIUS);
        }
        return new RoundRectangle2D.Double(centre.getX() - PILL_WIDTH / 2, centre.getY() - PILL_HEIGHT / 2,
                PILL_WIDTH, PILL_HEIGHT, PILL_HEIGHT, PILL_HEIGHT);
    }

    /** The middle of button {@code button}. */
    public Point2D centreOf(int button) {
        if (button < ARROWS) {
            Rectangle2D arm = armOf(button).getFrame();
            return new Point2D.Double(arm.getCenterX(), arm.getCenterY());
        }
        return switch (button) {
            case A -> new Point2D.Double(left + A_CENTRE.getX(), A_CENTRE.getY());
            case B -> new Point2D.Double(left + B_CENTRE.getX(), B_CENTRE.getY());
            case SELECT -> new Point2D.Double(left + SELECT_X, PILL_Y);
            default -> new Point2D.Double(left + START_X, PILL_Y);
        };
    }

    /** The button drawn at {@code local} (the part's own pixels); empty between the buttons. */
    public OptionalInt buttonAt(Point2D local) {
        for (int button = 0; button < GamePadTypes.WIDTH; button++) {
            if (shapeOf(button).contains(local)) {
                return OptionalInt.of(button);
            }
        }
        return OptionalInt.empty();
    }

    /** The middle of the cross, which joins its arms and presses nothing. */
    Rectangle2D hub() {
        return new Rectangle2D.Double(left + CROSS_X - HALF_ARM, CROSS_Y - HALF_ARM, 2 * HALF_ARM, 2 * HALF_ARM);
    }

    /** The arm of the cross that arrow {@code arrow} presses: from the hub outwards. */
    private RoundRectangle2D armOf(int arrow) {
        Point2D direction = directionOf(arrow);
        double middle = (HALF_ARM + ARM_REACH) / 2;
        double halfLength = (ARM_REACH - HALF_ARM) / 2;
        double centreX = left + CROSS_X + direction.getX() * middle;
        double centreY = CROSS_Y + direction.getY() * middle;
        double halfWidth = direction.getX() == 0 ? HALF_ARM : halfLength;
        double halfHeight = direction.getX() == 0 ? halfLength : HALF_ARM;
        return new RoundRectangle2D.Double(centreX - halfWidth, centreY - halfHeight, 2 * halfWidth, 2 * halfHeight,
                ARM_CORNER, ARM_CORNER);
    }

    /** A triangle of {@code size} pixels centred on {@code centre} that points where arrow {@code arrow} does. */
    static Path2D arrowHead(int arrow, Point2D centre, double size) {
        Path2D triangle = new Path2D.Double();
        triangle.moveTo(size / 2, 0);
        triangle.lineTo(-size / 2, size / 2);
        triangle.lineTo(-size / 2, -size / 2);
        triangle.closePath();
        Point2D direction = directionOf(arrow);
        AffineTransform placing = AffineTransform.getTranslateInstance(centre.getX(), centre.getY());
        placing.rotate(direction.getX(), direction.getY());
        triangle.transform(placing);
        return triangle;
    }

    private static Point2D directionOf(int arrow) {
        return switch (arrow) {
            case 0 -> new Point2D.Double(1, 0);
            case 1 -> new Point2D.Double(-1, 0);
            case 2 -> new Point2D.Double(0, -1);
            default -> new Point2D.Double(0, 1);
        };
    }
}
