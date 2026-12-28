package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.ui.paint.ForwardingGraphics;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.font.GlyphVector;
import java.awt.font.TextLayout;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.text.AttributedCharacterIterator;
import java.util.function.Consumer;

/**
 * A graphics that paints nothing that is kept and remembers where the shapes and texts it was given reach: what a part
 * really draws, for one whose texts may stick out of its box. A clip is not looked at, so what it would cut counts.
 */
final class InkBounds extends ForwardingGraphics {

    /**
     * How much of a text's width to allow for on each side: letters are placed on whole pixels of the screen, so in a
     * view from afar a text is wider, in the circuit's measures, than at 100 %.
     */
    private static final double TEXT_SLACK = 0.5;

    /** The box so far, shared with the children. */
    private static final class Reach {
        private Rectangle2D box = new Rectangle2D.Double();

        private void add(Rectangle2D more) {
            box = box.isEmpty() ? more : box.createUnion(more);
        }
    }

    private final Reach reach;

    private InkBounds(Graphics2D delegate, Reach reach) {
        super(delegate);
        this.reach = reach;
    }

    /** The box around what {@code painting} draws, in the coordinates of its graphics; empty for nothing. */
    static Rectangle2D of(Consumer<Graphics2D> painting) {
        Reach reach = new Reach();
        Graphics2D scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
        try {
            painting.accept(new InkBounds(scratch, reach));
        } finally {
            scratch.dispose();
        }
        return reach.box;
    }

    /** How far, on each side, the letters of a text {@code width} wide may go past it. */
    static double textSlack(double width) {
        return width * TEXT_SLACK;
    }

    @Override
    protected Graphics2D wrap(Graphics2D created) {
        return new InkBounds(created, reach);
    }

    private void add(Rectangle2D box, double marginX, double marginY) {
        reach.add(getTransform().createTransformedShape(new Rectangle2D.Double(box.getX() - marginX,
                box.getY() - marginY, box.getWidth() + 2 * marginX, box.getHeight() + 2 * marginY)).getBounds2D());
    }

    private void addText(Rectangle2D box, float x, float y) {
        add(new Rectangle2D.Double(x + box.getX(), y + box.getY(), box.getWidth(), box.getHeight()),
                textSlack(box.getWidth()), 0);
    }

    @Override
    public void draw(Shape shape) {
        double width = getStroke() instanceof BasicStroke stroke ? stroke.getLineWidth() : 1;
        add(shape.getBounds2D(), width, width);
    }

    @Override
    public void fill(Shape shape) {
        add(shape.getBounds2D(), 0, 0);
    }

    @Override
    public void drawString(String text, int x, int y) {
        drawString(text, (float) x, (float) y);
    }

    @Override
    public void drawString(String text, float x, float y) {
        addText(getFont().getStringBounds(text, getFontRenderContext()), x, y);
    }

    @Override
    public void drawString(AttributedCharacterIterator iterator, int x, int y) {
        drawString(iterator, (float) x, (float) y);
    }

    @Override
    public void drawString(AttributedCharacterIterator iterator, float x, float y) {
        TextLayout layout = new TextLayout(iterator, getFontRenderContext());
        addText(new Rectangle2D.Double(0, -layout.getAscent(), layout.getAdvance(),
                layout.getAscent() + layout.getDescent()), x, y);
    }

    @Override
    public void drawGlyphVector(GlyphVector glyphs, float x, float y) {
        addText(glyphs.getLogicalBounds(), x, y);
    }
}
