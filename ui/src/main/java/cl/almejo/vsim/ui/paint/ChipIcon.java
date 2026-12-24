package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.ui.theme.ReadableColors;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;

/**
 * The icon of a part that is a whole chip: a body with three pins on each side and, inside, a short name (a CPU:
 * {@code named("65", "02")}) or a sign (a loudspeaker). A new big part only gives its name.
 */
final class ChipIcon implements IconDrawing {

    static final BasicStroke OUTLINE = new BasicStroke(1.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    /** WCAG's minimum contrast for a graphical object (1.4.11). */
    private static final double MINIMUM_CONTRAST = 3;
    private static final Shape BODY = new RoundRectangle2D.Double(3.5, 2.5, 17, 19, 3, 3);
    private static final double[] PIN_ROWS = {7, 12, 17};
    private static final double PIN_LENGTH = 2;
    private static final double PIN_MARGIN = 1;

    private static final int MAXIMUM_LINES = 2;
    private static final Rectangle2D ONE_LINE = new Rectangle2D.Double(5.5, 8, 13, 8);
    private static final List<Rectangle2D> TWO_LINES = List.of(new Rectangle2D.Double(6, 4.7, 12, 6.6),
            new Rectangle2D.Double(6, 13.1, 12, 6.6));

    private final IconDrawing sign;

    private ChipIcon(IconDrawing sign) {
        this.sign = sign;
    }

    /** A chip with {@code sign} drawn on its body, in the same square of {@link IconDrawing#SIZE} units. */
    static ChipIcon with(IconDrawing sign) {
        return new ChipIcon(sign);
    }

    /** A chip with its name in one line or two, of two or three letters each so that they read at 16 pixels. */
    static ChipIcon named(String... lines) {
        if (lines.length == 0 || lines.length > MAXIMUM_LINES) {
            throw new IllegalArgumentException("a chip's name has one line or two: " + lines.length);
        }
        List<String> name = List.of(lines);
        return new ChipIcon((graphics, scheme) -> paintName(graphics, name, scheme));
    }

    @Override
    public void paint(Graphics2D graphics, ColorScheme scheme) {
        graphics.setColor(scheme.componentStroke());
        graphics.setStroke(OUTLINE);
        double right = SIZE - PIN_MARGIN;
        for (double row : PIN_ROWS) {
            graphics.draw(new Line2D.Double(PIN_MARGIN, row, PIN_MARGIN + PIN_LENGTH, row));
            graphics.draw(new Line2D.Double(right - PIN_LENGTH, row, right, row));
        }
        paintBody(graphics, BODY, scheme);
        sign.paint(graphics, scheme);
    }

    /** Fills {@code shape} like the parts of the canvas and outlines it. */
    static void paintBody(Graphics2D graphics, Shape shape, ColorScheme scheme) {
        graphics.setPaint(PainterSupport.bodyGradient(graphics, shape, scheme));
        graphics.fill(shape);
        graphics.setColor(scheme.componentStroke());
        graphics.setStroke(OUTLINE);
        graphics.draw(shape);
    }

    /** What is drawn on a body: the outlines' colour, or the nearest that reads as text where that one is too faint. */
    static Color signColor(ColorScheme scheme) {
        return ReadableColors.readableOn(scheme.componentStroke(), scheme.componentFill());
    }

    /** {@code color}, or the nearest colour that stands out from {@code background} whatever the scheme is. */
    static Color standingOut(Color color, Color background) {
        return ReadableColors.readableOn(color, background, MINIMUM_CONTRAST);
    }

    private static void paintName(Graphics2D graphics, List<String> lines, ColorScheme scheme) {
        graphics.setColor(signColor(scheme));
        if (lines.size() == 1) {
            graphics.fill(letters(graphics, lines.getFirst(), ONE_LINE));
            return;
        }
        for (int index = 0; index < lines.size(); index++) {
            graphics.fill(letters(graphics, lines.get(index), TWO_LINES.get(index)));
        }
    }

    /** The outline of {@code text} stretched to fill {@code box}: at this size the letters need all the room. */
    private static Shape letters(Graphics2D graphics, String text, Rectangle2D box) {
        Font font = PainterSupport.BASE_FONT;
        Shape outline = font.createGlyphVector(graphics.getFontRenderContext(), text).getOutline();
        Rectangle2D bounds = outline.getBounds2D();
        AffineTransform fit = AffineTransform.getTranslateInstance(box.getX(), box.getY());
        fit.scale(box.getWidth() / bounds.getWidth(), box.getHeight() / bounds.getHeight());
        fit.translate(-bounds.getX(), -bounds.getY());
        return fit.createTransformedShape(outline);
    }
}
