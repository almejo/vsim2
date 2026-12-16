package cl.almejo.vsim.ui.waveform;

import cl.almejo.vsim.ui.paint.ColorScheme;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Path2D;

/**
 * The handle of «now» in the waveforms: a solid pentagon 16 px wide and 18 tall (a 16 × 9 body whose lower side ends
 * in a point 3 px inside the plot, on the line of now) with three grip marks, hung from the ruler. Geometry and
 * painting here, pure of any window; every size goes through {@link WaveformPainter#scaled}.
 */
final class NowHandle {

    /** Where now can be grabbed, and how far from it (px): its handle in the ruler, its line in a row of the plot. */
    enum Zone {
        RULER(18), ROWS(6);

        private final int reach;

        Zone(int reach) {
            this.reach = reach;
        }
    }

    private static final int HALF_WIDTH = 8;
    /** From the top of the body to the bottom of the ruler. */
    private static final int BODY_TOP_ABOVE_RULER_BOTTOM = 15;
    private static final int BODY_BOTTOM_ABOVE_RULER_BOTTOM = 6;
    private static final int POINT_INTO_PLOT = 3;
    private static final int GRIP_SPACING = 3;
    private static final int GRIP_TOP_ABOVE_RULER_BOTTOM = 12;
    private static final float OUTLINE_WIDTH = 1.5f;

    private NowHandle() {
    }

    /** Where the body is centred: on the line, or whole inside the plot when the line is at its right edge. */
    private static int bodyCentre(int nowMiddle, int plotWidth) {
        int half = WaveformPainter.scaled(HALF_WIDTH);
        return nowMiddle < plotWidth ? Math.min(nowMiddle, plotWidth - half) : nowMiddle;
    }

    /**
     * The pentagon in the ruler's coordinates (its top-left is the ruler's): its point is at {@code nowMiddle}, 3 px
     * under the ruler's bottom; at the right edge the body moves inside the plot and the point stays on the line.
     */
    static Shape outline(int nowMiddle, int plotWidth, int rulerHeight) {
        int half = WaveformPainter.scaled(HALF_WIDTH);
        int centre = bodyCentre(nowMiddle, plotWidth);
        int top = rulerHeight - WaveformPainter.scaled(BODY_TOP_ABOVE_RULER_BOTTOM);
        int shoulder = rulerHeight - WaveformPainter.scaled(BODY_BOTTOM_ABOVE_RULER_BOTTOM);
        Path2D.Double pentagon = new Path2D.Double();
        pentagon.moveTo(centre - half, top);
        pentagon.lineTo(centre + half, top);
        pentagon.lineTo(centre + half, shoulder);
        pentagon.lineTo(nowMiddle, rulerHeight + WaveformPainter.scaled(POINT_INTO_PLOT));
        pentagon.lineTo(centre - half, shoulder);
        pentagon.closePath();
        return pentagon;
    }

    /**
     * Whether a press at {@code point} takes now: 18 px to each side of it in the ruler, 6 px in any row of the plot.
     * Only the horizontal distance matters; {@code zone} says in which of the two the point is.
     */
    static boolean grabs(int nowMiddle, Point point, Zone zone) {
        return Math.abs(point.x - nowMiddle) <= WaveformPainter.scaled(zone.reach);
    }

    /**
     * Paints the handle on {@code graphics}, whose origin is the ruler's top-left (the plot paints the point's last
     * pixels with its origin moved up by the ruler's height). Usable: solid in {@link ColorScheme#waveNow} with the
     * grip in the waves' background; not usable: a grey outline over the background, with a grey grip, never hidden.
     */
    static void paint(Graphics2D graphics, ColorScheme scheme, WaveMarks marks, int nowMiddle, int plotWidth,
                      int rulerHeight) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            copy.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            Shape pentagon = outline(nowMiddle, plotWidth, rulerHeight);
            Color gripColor;
            if (marks.usable()) {
                copy.setColor(scheme.waveNow());
                copy.fill(pentagon);
                gripColor = scheme.diagramBackground();
            } else {
                copy.setColor(scheme.diagramBackground());
                copy.fill(pentagon);
                copy.setColor(scheme.waveNowOff());
                copy.setStroke(new BasicStroke(Math.max(1f, WaveformPainter.scaled(1) * OUTLINE_WIDTH)));
                copy.draw(pentagon);
                gripColor = scheme.waveNowOff();
            }
            paintGrip(copy, gripColor, bodyCentre(nowMiddle, plotWidth), rulerHeight);
        } finally {
            copy.dispose();
        }
    }

    private static void paintGrip(Graphics2D graphics, Color color, int centre, int rulerHeight) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        graphics.setColor(color);
        int top = rulerHeight - WaveformPainter.scaled(GRIP_TOP_ABOVE_RULER_BOTTOM);
        int height = WaveformPainter.scaled(GRIP_TOP_ABOVE_RULER_BOTTOM - BODY_BOTTOM_ABOVE_RULER_BOTTOM);
        int width = Math.max(1, WaveformPainter.scaled(1));
        for (int mark = -1; mark <= 1; mark++) {
            graphics.fillRect(centre + mark * WaveformPainter.scaled(GRIP_SPACING), top, width, height);
        }
    }
}
