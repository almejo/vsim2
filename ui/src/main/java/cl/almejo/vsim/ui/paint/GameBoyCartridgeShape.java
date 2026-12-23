package cl.almejo.vsim.ui.paint;

import java.awt.Shape;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

/**
 * The look of a cartridge, drawn by our own code from the general shape of a Game Boy cartridge (mockup 2026-12-23): an
 * upright body with a small notch at the top right and rounded bottom corners, a band of grip ridges across the top, a
 * big label with rounded corners and an embossed arrow under it pointing down. All in local pixels, for a body
 * {@code width} × {@code height}.
 */
final class GameBoyCartridgeShape {

    /** The notch's size, as a share of the body's width and in pixels. */
    private static final double NOTCH_SHARE = 0.1;
    private static final double NOTCH_DEPTH = 8;
    private static final double BOTTOM_CORNER = 10;
    private static final double SIDE = 8;
    private static final double GRIP_TOP = 12;
    private static final double GRIP_HEIGHT = 20;
    /** The grip band's ridges: how many and how thick. */
    static final int RIDGES = 4;
    private static final double LABEL_TOP = 40;
    private static final double LABEL_CORNER = 10;
    private static final double ARROW_HEIGHT = 12;
    private static final double ARROW_HALF_WIDTH = 10;
    private static final double ARROW_GAP = 10;
    /** The room under the label for the arrow, and above the pins' names. */
    private static final double BELOW_LABEL = 44;

    private GameBoyCartridgeShape() {
    }

    /** The body: square top left, a notch top right, square sides, rounded bottom corners. */
    static Shape outline(double width, double height) {
        double notch = width * NOTCH_SHARE;
        Path2D.Double path = new Path2D.Double();
        path.moveTo(0, 0);
        path.lineTo(width - notch, 0);
        path.lineTo(width - notch, NOTCH_DEPTH);
        path.lineTo(width, NOTCH_DEPTH);
        path.lineTo(width, height - BOTTOM_CORNER);
        path.quadTo(width, height, width - BOTTOM_CORNER, height);
        path.lineTo(BOTTOM_CORNER, height);
        path.quadTo(0, height, 0, height - BOTTOM_CORNER);
        path.closePath();
        return path;
    }

    /** The band the grip ridges are on. */
    static Rectangle2D gripBand(double width) {
        return new Rectangle2D.Double(SIDE, GRIP_TOP, width - 2 * SIDE, GRIP_HEIGHT);
    }

    /** The y of ridge {@code index} (0 … {@link #RIDGES} - 1) inside the band. */
    static double ridgeY(int index) {
        return GRIP_TOP + GRIP_HEIGHT * (index + 1) / (RIDGES + 1);
    }

    /** The label's recess: all the width between the sides, from under the grip band to above the arrow. */
    static RoundRectangle2D label(double width, double height) {
        return new RoundRectangle2D.Double(SIDE, LABEL_TOP, width - 2 * SIDE, height - LABEL_TOP - BELOW_LABEL,
                LABEL_CORNER, LABEL_CORNER);
    }

    /** The arrow under the label, pointing down: a triangle's three corners as x, y pairs. */
    static double[] arrow(double width, double height) {
        double middle = width / 2;
        double top = height - BELOW_LABEL + ARROW_GAP;
        return new double[]{middle - ARROW_HALF_WIDTH, top, middle + ARROW_HALF_WIDTH, top, middle,
                top + ARROW_HEIGHT};
    }
}
