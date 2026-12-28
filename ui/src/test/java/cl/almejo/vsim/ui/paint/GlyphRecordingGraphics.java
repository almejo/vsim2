package cl.almejo.vsim.ui.paint;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.text.AttributedCharacterIterator;
import java.util.ArrayList;
import java.util.List;

/**
 * A graphics that paints into an image and remembers, for every text it draws (a «glyph run»: one drawString or
 * drawGlyphVector call) and every shape it fills or outlines, the transform it was drawn with. Every graphics
 * {@link #create()}d from it records into the same lists, so a painter's turned copies are seen too. The mirror
 * check uses it: a text drawn with a transform whose determinant is negative comes out mirrored on screen.
 */
final class GlyphRecordingGraphics extends ForwardingGraphics {

    /**
     * A text drawn with {@code transform} (its whole linear part as the screen sees it) at {@code anchor}, its x, y on
     * the image, with {@code localBounds} its estimated ink box before the transform, in {@code color}.
     */
    record GlyphRun(String text, AffineTransform transform, Point2D anchor, Rectangle2D localBounds, Color color) {

        /** Where the text's ink box sits on screen. */
        Rectangle2D screenBounds() {
            return transform.createTransformedShape(localBounds).getBounds2D();
        }


        /** True when the text comes out mirrored on screen: the transform flips it. */
        boolean mirrored() {
            return transform.getDeterminant() < 0;
        }

        /** True when the text runs left to right on screen and is not mirrored (neither turned nor upside down). */
        boolean upright() {
            return !mirrored() && transform.getScaleX() > 0 && Math.abs(transform.getShearY()) < 1e-9;
        }
    }

    /** A shape filled with {@code color}: its kind and where it sits on screen. */
    record Fill(Class<? extends Shape> kind, Rectangle2D bounds, Color color) {
    }

    /** The highest and the lowest a text reaches; a font's own ascent and descent add each system's air. */
    private static final String TALL_LETTERS = "Ágjpq|";

    private final List<GlyphRun> glyphRuns;
    private final List<AffineTransform> shapeTransforms;

    private final List<Fill> fills;

    private GlyphRecordingGraphics(Graphics2D delegate, List<GlyphRun> glyphRuns,
                                   List<AffineTransform> shapeTransforms, List<Fill> fills) {
        super(delegate);
        this.fills = fills;
        this.glyphRuns = glyphRuns;
        this.shapeTransforms = shapeTransforms;
    }

    /** A recorder painting into a fresh image of {@code width} × {@code height} pixels. */
    static GlyphRecordingGraphics onImage(int width, int height) {
        Graphics2D image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB).createGraphics();
        return new GlyphRecordingGraphics(image, new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    }

    /** Every text drawn so far, by this graphics and every graphics created from it, in drawing order. */
    List<GlyphRun> glyphRuns() {
        return List.copyOf(glyphRuns);
    }

    /** The transform of every shape filled or outlined so far (the body, leads, pin dots...). */
    List<AffineTransform> shapeTransforms() {
        return List.copyOf(shapeTransforms);
    }

    /** Every shape filled so far, in drawing order. */
    List<Fill> fills() {
        return List.copyOf(fills);
    }

    /** Where every rounded rectangle filled so far sits on screen, in drawing order: the cells and panels. */
    List<Rectangle2D> roundedFills() {
        return fills.stream().filter(fill -> RoundRectangle2D.class.isAssignableFrom(fill.kind())).map(Fill::bounds)
                .toList();
    }

    @Override
    protected Graphics2D wrap(Graphics2D created) {
        return new GlyphRecordingGraphics(created, glyphRuns, shapeTransforms, fills);
    }

    private void recordText(String text, double x, double y) {
        Rectangle2D letters = getFont().createGlyphVector(getFontRenderContext(), TALL_LETTERS).getVisualBounds();
        recordRun(text, x, y, new Rectangle2D.Double(x, y + letters.getY(), getFontMetrics().stringWidth(text),
                letters.getHeight()));
    }

    private void recordRun(String text, double x, double y, Rectangle2D localBounds) {
        AffineTransform current = getTransform();
        glyphRuns.add(new GlyphRun(text, current, current.transform(new Point2D.Double(x, y), null), localBounds,
                getColor()));
    }

    @Override
    public void drawString(String text, int x, int y) {
        recordText(text, x, y);
        super.drawString(text, x, y);
    }

    @Override
    public void drawString(String text, float x, float y) {
        recordText(text, x, y);
        super.drawString(text, x, y);
    }

    @Override
    public void drawString(AttributedCharacterIterator iterator, int x, int y) {
        recordText(textOf(iterator), x, y);
        super.drawString(iterator, x, y);
    }

    @Override
    public void drawString(AttributedCharacterIterator iterator, float x, float y) {
        recordText(textOf(iterator), x, y);
        super.drawString(iterator, x, y);
    }

    @Override
    public void drawGlyphVector(GlyphVector glyphs, float x, float y) {
        Rectangle2D visual = glyphs.getVisualBounds();
        recordRun("glyphs×" + glyphs.getNumGlyphs(), x, y, new Rectangle2D.Double(x + visual.getX(), y + visual.getY(),
                visual.getWidth(), visual.getHeight()));
        super.drawGlyphVector(glyphs, x, y);
    }

    @Override
    public void fill(Shape shape) {
        shapeTransforms.add(getTransform());
        fills.add(new Fill(shape.getClass(), getTransform().createTransformedShape(shape).getBounds2D(), getColor()));
        super.fill(shape);
    }

    @Override
    public void draw(Shape shape) {
        shapeTransforms.add(getTransform());
        super.draw(shape);
    }

    private static String textOf(AttributedCharacterIterator iterator) {
        StringBuilder text = new StringBuilder();
        for (char character = iterator.first(); character != AttributedCharacterIterator.DONE;
             character = iterator.next()) {
            text.append(character);
        }
        iterator.first();
        return text.toString();
    }
}
