package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.ui.theme.ReadableColors;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;

/** How every {@link IconDrawing} draws: its line, its body and colours that stand out in any scheme. */
final class IconInk {

    static final BasicStroke OUTLINE = new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    /** WCAG's minimum contrast for a graphical object (1.4.11). */
    private static final double MINIMUM_CONTRAST = 3;

    private IconInk() {
    }

    /** A body like the canvas's, without its shadow (at this size it would only blur the outline). */
    static void paintBody(Graphics2D graphics, Shape shape, ColorScheme scheme) {
        graphics.setPaint(PainterSupport.bodyGradient(graphics, shape, scheme));
        graphics.fill(shape);
        PainterSupport.outline(graphics, shape, scheme, OUTLINE);
    }

    /** What is drawn on a body: the outlines' colour, or the nearest that reads as text where that one is too faint. */
    static Color signColor(ColorScheme scheme) {
        return ReadableColors.readableOn(scheme.componentStroke(), scheme.componentFill());
    }

    /** {@code color}, or the nearest colour that stands out from {@code background} whatever the scheme is. */
    static Color standingOut(Color color, Color background) {
        return ReadableColors.readableOn(color, background, MINIMUM_CONTRAST);
    }
}
