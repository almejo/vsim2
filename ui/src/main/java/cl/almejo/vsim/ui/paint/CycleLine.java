package cl.almejo.vsim.ui.paint;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;

/**
 * What the instruction panel of a CPU part says of its cycles, drawn where its caller says: one dot per cycle of the
 * instruction in progress, and the small tag («BUS») before what the bus did in this one.
 */
final class CycleLine {

    /** How far the centre of the last dot is from the right edge of its panel. */
    static final double DOTS_RIGHT = 12;
    /** How far the tag is from the left edge of its panel. */
    static final double TAG_LEFT = 8;
    private static final double TAG_WIDTH = 30;
    private static final double TAG_HEIGHT = 14;
    private static final double TAG_ARC = 3;
    private static final float TAG_SIZE = 7f;
    private static final double DOT_RADIUS = 4.5;
    private static final double DOT_STEP = 14;
    private static final BasicStroke STROKE = new BasicStroke(1f);

    private CycleLine() {
    }

    /** The room {@code cycles} dots take from the right edge of their panel. */
    static double dotsWidth(int cycles) {
        return cycles * DOT_STEP + DOTS_RIGHT;
    }

    /**
     * One dot per cycle, the last one centred on {@code lastX}: done ones filled dim, the current ({@code cycle},
     * 1-based) lit, the rest of the {@code cycles} hollow.
     */
    static void dots(Graphics2D graphics, double lastX, double centerY, int cycle, int cycles, ColorScheme scheme) {
        graphics.setStroke(STROKE);
        for (int number = 1; number <= cycles; number++) {
            double centerX = lastX - (cycles - number) * DOT_STEP;
            Ellipse2D dot = new Ellipse2D.Double(centerX - DOT_RADIUS, centerY - DOT_RADIUS, 2 * DOT_RADIUS,
                    2 * DOT_RADIUS);
            graphics.setColor(number == cycle ? PartPanels.lit(scheme) : PartPanels.dim(scheme));
            if (number <= cycle) {
                graphics.fill(dot);
            }
            graphics.draw(dot);
        }
    }

    /** {@code text} in a small rounded tag that starts at {@code left}, its middle at {@code centerY}. */
    static void tag(Graphics2D graphics, String text, double left, double centerY, ColorScheme scheme) {
        graphics.setColor(PartPanels.dim(scheme));
        graphics.setStroke(STROKE);
        graphics.draw(new RoundRectangle2D.Double(left, centerY - TAG_HEIGHT / 2 + 1, TAG_WIDTH, TAG_HEIGHT, TAG_ARC,
                TAG_ARC));
        PartPanels.text(graphics, text, left + TAG_WIDTH / 2, centerY + 1, TAG_SIZE, PartPanels.dim(scheme),
                PainterSupport.ALIGN_CENTER, false);
    }
}
