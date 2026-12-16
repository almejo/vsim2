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
 * The handle of «now» in the waveforms: a solid pentagon (a body whose lower side ends in a point inside the plot, on
 * the line of now) with three grip marks, hung from the ruler. Geometry and painting here, pure of any window; every
 * size goes through {@link WaveformPainter#scaled}.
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

    /**
     * Where the handle is, in the ruler's pixels: the middle of the line of now, the plot's width (the body stays
     * inside it at the right edge) and the ruler's height, which the handle hangs from.
     */
    record Place(int nowMiddle, int plotWidth, int rulerHeight) {

        /** Where the body is centred: on the line, or whole inside the plot when the line is at its right edge. */
        private int bodyCentre() {
            int half = WaveformPainter.scaled(HALF_WIDTH);
            return nowMiddle < plotWidth ? Math.min(nowMiddle, plotWidth - half) : nowMiddle;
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

    /**
     * The pentagon in the ruler's coordinates (its top-left is the ruler's): its point is on the line of now, a little
     * under the ruler's bottom; at the right edge the body moves inside the plot and the point stays on the line.
     */
    static Shape outline(Place place) {
        int half = WaveformPainter.scaled(HALF_WIDTH);
        int centre = place.bodyCentre();
        int rulerHeight = place.rulerHeight();
        int top = rulerHeight - WaveformPainter.scaled(BODY_TOP_ABOVE_RULER_BOTTOM);
        int shoulder = rulerHeight - WaveformPainter.scaled(BODY_BOTTOM_ABOVE_RULER_BOTTOM);
        Path2D.Double pentagon = new Path2D.Double();
        pentagon.moveTo(centre - half, top);
        pentagon.lineTo(centre + half, top);
        pentagon.lineTo(centre + half, shoulder);
        pentagon.lineTo(place.nowMiddle(), rulerHeight + WaveformPainter.scaled(POINT_INTO_PLOT));
        pentagon.lineTo(centre - half, shoulder);
        pentagon.closePath();
        return pentagon;
    }

    /**
     * Whether a press at {@code point} takes now: near enough to it, as much as {@code zone} allows (more in the ruler,
     * where the handle is wide, than in the rows). Only the horizontal distance matters.
     */
    static boolean grabs(int nowMiddle, Point point, Zone zone) {
        return Math.abs(point.x - nowMiddle) <= WaveformPainter.scaled(zone.reach);
    }

    /**
     * Paints the handle on {@code graphics}, whose origin is the ruler's top-left (the plot paints the point's last
     * pixels with its origin moved up by the ruler's height). Usable: solid in {@link ColorScheme#waveNow} with the
     * grip in the waves' background; not usable: a grey outline over the background, with a grey grip, never hidden.
     */
    static void paint(Graphics2D graphics, ColorScheme scheme, WaveMarks marks, Place place) {
        Graphics2D copy = (Graphics2D) graphics.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            copy.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            Shape pentagon = outline(place);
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
            paintGrip(copy, gripColor, place);
        } finally {
            copy.dispose();
        }
    }

    private static void paintGrip(Graphics2D graphics, Color color, Place place) {
        int centre = place.bodyCentre();
        int rulerHeight = place.rulerHeight();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        graphics.setColor(color);
        int top = rulerHeight - WaveformPainter.scaled(GRIP_TOP_ABOVE_RULER_BOTTOM);
        int height = WaveformPainter.scaled(GRIP_TOP_ABOVE_RULER_BOTTOM - BODY_BOTTOM_ABOVE_RULER_BOTTOM);
        int width = WaveformPainter.thinLine();
        for (int mark = -1; mark <= 1; mark++) {
            graphics.fillRect(centre + mark * WaveformPainter.scaled(GRIP_SPACING), top, width, height);
        }
    }
}
