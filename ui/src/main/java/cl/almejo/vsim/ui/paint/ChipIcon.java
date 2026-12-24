package cl.almejo.vsim.ui.paint;

import java.awt.BasicStroke;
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

    private static final Shape BODY = new RoundRectangle2D.Double(3.5, 2.5, 17, 19, 3, 3);
    private static final double[] PIN_ROWS = {7, 12, 17};
    private static final double PIN_LENGTH = 2;
    private static final double PIN_MARGIN = 1;

    private static final int MAXIMUM_LINES = 2;
    private static final BasicStroke EMBOLDEN = new BasicStroke(0.9f);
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
        graphics.setStroke(IconInk.OUTLINE);
        double right = SIZE - PIN_MARGIN;
        for (double row : PIN_ROWS) {
            graphics.draw(new Line2D.Double(PIN_MARGIN, row, PIN_MARGIN + PIN_LENGTH, row));
            graphics.draw(new Line2D.Double(right - PIN_LENGTH, row, right, row));
        }
        IconInk.paintBody(graphics, BODY, scheme);
        sign.paint(graphics, scheme);
    }

    private static void paintName(Graphics2D graphics, List<String> lines, ColorScheme scheme) {
        graphics.setColor(IconInk.signColor(scheme));
        if (lines.size() == 1) {
            // three letters in one line are thin at 16 pixels: their outline is stroked too, to thicken them
            Shape name = letters(graphics, lines.getFirst(), ONE_LINE);
            graphics.fill(name);
            graphics.setStroke(EMBOLDEN);
            graphics.draw(name);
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
