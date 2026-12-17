package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.PinSpec;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.geometry.GridPoint;
import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import cl.almejo.vsim.core.value.Value;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import java.util.Optional;

/** Shared drawing style: shadowed bodies with screen-aligned light, round strokes, pin dots. */
public final class PainterSupport {

    static final double UNIT = GridPoint.PIXELS_PER_UNIT;
    static final BasicStroke STROKE = new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    public static final double PIN_DOT_RADIUS = 1.6;
    /** Half the side of the square that marks a pin wider than one bit. */
    public static final double BUS_PIN_HALF_SIDE = 2.2;
    private static final double SHADOW_DISTANCE = 2.0;
    /** The font of every text drawn by painters (sized per use); also for measuring a text before drawing it. */
    static final Font BASE_FONT = new Font(Font.SANS_SERIF, Font.BOLD, 10);
    /** The distance between the baselines of two lines of a text, in sizes of its font. */
    static final double LINE_HEIGHT = 1.2;
    /** The air between a text and its border box, and the box's rounded corner, in local pixels. */
    private static final double BORDER_PADDING = 2;
    private static final double BORDER_CORNER = 4;
    private static final String ELLIPSIS = "…";
    static final double ALIGN_LEFT = 0;
    static final double ALIGN_CENTER = 0.5;
    static final double ALIGN_RIGHT = 1;

    /** Opacity of the board-colored backdrop behind a tag. */
    public static final int TAG_BACKDROP_ALPHA = 200;

    private static final double PIXEL_CENTRE = 0.5;

    private PainterSupport() {
    }

    /** The HiDPI scale of the screen {@code graphics} paints on, 1 where it has no device configuration. */
    public static double screenScale(Graphics2D graphics) {
        GraphicsConfiguration configuration = graphics.getDeviceConfiguration();
        double scale = configuration == null ? 1 : configuration.getDefaultTransform().getScaleX();
        return scale > 0 ? scale : 1;
    }

    /** Text on a translucent backdrop of {@code backgroundColor}, so it stays legible over wires. */
    public static void paintTag(Graphics2D graphics, FontMetrics metrics, String text, double left, double baseline,
                                Color textColor, Color backgroundColor) {
        double textWidth = metrics.stringWidth(text);
        graphics.setColor(new Color(backgroundColor.getRed(), backgroundColor.getGreen(), backgroundColor.getBlue(),
                TAG_BACKDROP_ALPHA));
        graphics.fill(new RoundRectangle2D.Double(left - 2, baseline - metrics.getAscent(), textWidth + 4,
                metrics.getAscent() + metrics.getDescent(), 4, 4));
        graphics.setColor(textColor);
        graphics.drawString(text, (float) left, (float) baseline);
    }

    /** Fills {@code shape} with a shadow and a top-lit gradient, then outlines it. */
    static void body(Graphics2D graphics, Shape shape, ColorScheme scheme) {
        body(graphics, shape, scheme, STROKE);
    }

    /** Like {@link #body(Graphics2D, Shape, ColorScheme)} but with a flat fill when {@code flatFill} is not null. */
    static void body(Graphics2D graphics, Shape shape, ColorScheme scheme, Color flatFill) {
        body(graphics, shape, scheme, flatFill, STROKE);
    }

    /** Like {@link #body(Graphics2D, Shape, ColorScheme)} with an explicit outline stroke and the gradient fill. */
    static void body(Graphics2D graphics, Shape shape, ColorScheme scheme, BasicStroke stroke) {
        body(graphics, shape, scheme, null, stroke);
    }

    /** Like the flat-fill overload with an explicit outline stroke (a zoomed view keeps its width on screen). */
    static void body(Graphics2D graphics, Shape shape, ColorScheme scheme, Color flatFill, BasicStroke stroke) {
        Point2D shadowOffset = localDirection(graphics, 1, 1, SHADOW_DISTANCE);
        graphics.setColor(scheme.shadow());
        graphics.fill(AffineTransform.getTranslateInstance(shadowOffset.getX(), shadowOffset.getY())
                .createTransformedShape(shape));
        if (flatFill != null) {
            graphics.setColor(flatFill);
        } else {
            graphics.setPaint(bodyGradient(graphics, shape, scheme));
        }
        graphics.fill(shape);
        outline(graphics, shape, scheme, stroke);
    }

    /** The device pixels whose centre is in {@code area}, the ones Java 2D fills without antialiasing. */
    static Rectangle pixelsOf(Rectangle2D area) {
        int left = (int) Math.ceil(area.getMinX() - PIXEL_CENTRE);
        int top = (int) Math.ceil(area.getMinY() - PIXEL_CENTRE);
        return new Rectangle(left, top, (int) Math.ceil(area.getMaxX() - PIXEL_CENTRE) - left,
                (int) Math.ceil(area.getMaxY() - PIXEL_CENTRE) - top);
    }

    /** The gradient that fills a body of {@code shape}: lighter at its top on screen, darker at its bottom. */
    static GradientPaint bodyGradient(Graphics2D graphics, Shape shape, ColorScheme scheme) {
        Rectangle2D box = shape.getBounds2D();
        double reach = Math.hypot(box.getWidth(), box.getHeight()) / 2;
        Point2D down = localDirection(graphics, 0, 1, reach);
        return new GradientPaint(
                (float) (box.getCenterX() - down.getX()), (float) (box.getCenterY() - down.getY()),
                scheme.componentFill(),
                (float) (box.getCenterX() + down.getX()), (float) (box.getCenterY() + down.getY()),
                scheme.componentShade());
    }

    static void outline(Graphics2D graphics, Shape shape, ColorScheme scheme) {
        outline(graphics, shape, scheme, STROKE);
    }

    private static void outline(Graphics2D graphics, Shape shape, ColorScheme scheme, BasicStroke stroke) {
        graphics.setColor(scheme.componentStroke());
        graphics.setStroke(stroke);
        graphics.draw(shape);
    }

    /** A pin wire from the pin tip to the body. */
    static void lead(Graphics2D graphics, double startX, double startY, double endX, double endY, ColorScheme scheme) {
        graphics.setColor(scheme.componentStroke());
        graphics.setStroke(STROKE);
        graphics.draw(new Line2D.Double(startX, startY, endX, endY));
    }

    private static final BasicStroke BUS_LEAD_STROKE = new BasicStroke(3.5f, BasicStroke.CAP_ROUND,
            BasicStroke.JOIN_ROUND);

    /** A pin wire, thick when {@code bus} (the pin is wider than one bit). */
    static void pinLead(Graphics2D graphics, boolean bus, double startX, double startY, double endX, double endY,
                        ColorScheme scheme) {
        if (!bus) {
            lead(graphics, startX, startY, endX, endY, scheme);
            return;
        }
        graphics.setColor(scheme.componentStroke());
        graphics.setStroke(BUS_LEAD_STROKE);
        graphics.draw(new Line2D.Double(startX, startY, endX, endY));
    }

    /** The wire of {@code pin}: thick for a bus pin. */
    static void pinLead(Graphics2D graphics, PinSpec pin, double startX, double startY, double endX, double endY,
                        ColorScheme scheme) {
        pinLead(graphics, pin.width() > 1, startX, startY, endX, endY, scheme);
    }

    /** A round dot on each 1-bit pin and a square on each wider (bus) pin, in the scheme's pin colour. */
    static void pinDots(Graphics2D graphics, ComponentType type, ColorScheme scheme) {
        pinDots(graphics, type, scheme, 1);
    }

    /** Pin dots at {@code scale} times their real size (a zoomed view keeps them a constant size on screen). */
    static void pinDots(Graphics2D graphics, ComponentType type, ColorScheme scheme, double scale) {
        double busHalfSide = BUS_PIN_HALF_SIDE * scale;
        double dotRadius = PIN_DOT_RADIUS * scale;
        graphics.setColor(scheme.pad());
        for (PinSpec pin : type.pins()) {
            double x = pin.position().x() * UNIT;
            double y = pin.position().y() * UNIT;
            if (pin.width() > 1) {
                graphics.fill(new Rectangle2D.Double(x - busHalfSide, y - busHalfSide, 2 * busHalfSide,
                        2 * busHalfSide));
            } else {
                graphics.fill(new Ellipse2D.Double(x - dotRadius, y - dotRadius, 2 * dotRadius, 2 * dotRadius));
            }
        }
    }

    /** The height of the base font's capitals at {@code size}, as {@code graphics} measures them (ascent - descent). */
    static double capHeight(Graphics2D graphics, float size) {
        FontMetrics metrics = graphics.getFontMetrics(BASE_FONT.deriveFont(size));
        return metrics.getAscent() - metrics.getDescent();
    }

    /** Draws {@code text} centered on the local point, but always upright on screen whatever the rotation. */
    static void centeredText(Graphics2D graphics, String text, double centerX, double centerY, float size,
            Color color) {
        uprightText(graphics, text, centerX, centerY, size, color, ALIGN_CENTER);
    }

    /**
     * Draws {@code text} upright on screen whatever the orientation, vertically centered on the local anchor point.
     * {@code alignment} is the part of the text, measured along the screen's horizontal, that sits on the anchor:
     * {@link #ALIGN_LEFT} its left end, {@link #ALIGN_CENTER} its middle, {@link #ALIGN_RIGHT} its right end. On a
     * mirrored part left and right swap ({@code onScreen}), so a text keeps running away from the side it ran away
     * from unmirrored (a pin name stays inside the body); a turn alone keeps the screen's meaning, and a painter that
     * anchors a text on a local edge turned half a turn uses {@link #alongLocalX}. Painters must draw every text
     * through this method (or the other upright helpers) so no text is ever upside down or mirrored.
     */
    static void uprightText(Graphics2D graphics, String text, double anchorX, double anchorY, float size, Color color,
                            double alignment) {
        uprightText(graphics, text, anchorX, anchorY, size, color, alignment, BASE_FONT);
    }

    /** Upright text using an explicitly supplied current or export-frozen font. */
    static void uprightText(Graphics2D graphics, String text, double anchorX, double anchorY, float size, Color color,
                            double alignment, Font font) {
        double screenAlignment = onScreen(graphics, alignment);
        Graphics2D upright = (Graphics2D) graphics.create();
        try {
            turnUpright(upright, anchorX, anchorY);
            upright.setFont(font.deriveFont(size));
            upright.setColor(color);
            FontMetrics metrics = upright.getFontMetrics();
            double textWidth = FallbackText.width(metrics, text, upright);
            FallbackText.draw(upright, text, (float) (anchorX - textWidth * screenAlignment),
                    (float) (anchorY + (metrics.getAscent() - metrics.getDescent()) / 2.0));
        } finally {
            upright.dispose();
        }
    }

    /**
     * {@code text}, cut with «…» when it is wider than {@code available} pixels. The cut falls between characters
     * (a code point is never split), and only «…» is left when not even one fits.
     */
    public static String ellipsized(String text, FontMetrics metrics, double available) {
        if (FallbackText.stringWidth(metrics, text) <= available) {
            return text;
        }
        int codePoints = text.codePointCount(0, text.length());
        while (codePoints > 0) {
            codePoints--;
            String cut = text.substring(0, text.offsetByCodePoints(0, codePoints)) + ELLIPSIS;
            if (FallbackText.stringWidth(metrics, cut) <= available) {
                return cut;
            }
        }
        return ELLIPSIS;
    }

    /**
     * Draws {@code glyphs}, already placed and coloured, with its origin at ({@code left}, {@code baseline}) and
     * upright on screen whatever the rotation: turned about ({@code centerX}, {@code centerY}). A Terminal draws a run
     * of cells with one call (a turned Terminal draws one cell per call, turned about the cell's centre).
     */
    static void uprightGlyphs(Graphics2D graphics, GlyphVector glyphs, float left, float baseline, double centerX,
                              double centerY) {
        if (screenOrientation(graphics).equals(Orientation.UPRIGHT)) {
            graphics.drawGlyphVector(glyphs, left, baseline);
            return;
        }
        AffineTransform saved = graphics.getTransform();
        turnUpright(graphics, centerX, centerY);
        graphics.drawGlyphVector(glyphs, left, baseline);
        graphics.setTransform(saved);
    }

    private static void drawTextBorder(Graphics2D upright, Color borderColor, float borderWidth, Rectangle2D box) {
        upright.setColor(borderColor);
        upright.setStroke(new BasicStroke(borderWidth));
        upright.draw(new RoundRectangle2D.Double(box.getX(), box.getY(), box.getWidth(), box.getHeight(),
                BORDER_CORNER, BORDER_CORNER));
    }

    /** Where a block of text goes: its anchor, font size and the part of each line, from its left, on the anchor. */
    record TextPlace(double anchorX, double anchorY, float size, double alignment) { }

    /**
     * The lines of a text upright on screen whatever the rotation, the block centred vertically on the anchor and
     * every line keeping the alignment (a right-aligned text ends every line at the anchor), inside a rounded box of
     * {@code border} when there is one. The same placement as {@link #uprightText} for a single line.
     */
    static void uprightLines(Graphics2D graphics, List<String> lines, Font font, TextPlace place, Color color,
                             Optional<Color> border, float borderWidth) {
        double alignment = onScreen(graphics, place.alignment());
        Graphics2D upright = (Graphics2D) graphics.create();
        try {
            turnUpright(upright, place.anchorX(), place.anchorY());
            upright.setFont(font.deriveFont(place.size()));
            FontMetrics metrics = upright.getFontMetrics();
            double lineHeight = place.size() * LINE_HEIGHT;
            double top = place.anchorY() - lines.size() * lineHeight / 2;
            double widest = lines.stream().mapToDouble(line -> FallbackText.width(metrics, line, upright))
                    .max().orElse(0);
            border.ifPresent(borderColor -> drawTextBorder(upright, borderColor, borderWidth,
                    new Rectangle2D.Double(place.anchorX() - widest * alignment - BORDER_PADDING,
                            top - BORDER_PADDING, widest + 2 * BORDER_PADDING,
                            lines.size() * lineHeight + 2 * BORDER_PADDING)));
            upright.setColor(color);
            for (int index = 0; index < lines.size(); index++) {
                double width = FallbackText.width(metrics, lines.get(index), upright);
                FallbackText.draw(upright, lines.get(index), (float) (place.anchorX() - width * alignment),
                        (float) (top + (index + 0.5) * lineHeight + (metrics.getAscent() - metrics.getDescent())
                        / 2.0));
            }
        } finally {
            upright.dispose();
        }
    }

    /**
     * Draws {@code text} centred in the local {@code box}, along the box's local x axis and readable on screen: left to
     * right when that axis is horizontal on screen (never upside down), bottom to top when it is vertical (a tunnel
     * turned 90° or 270°). The font shrinks below {@code size} when the text would not fit the box's length.
     */
    static void textAlong(Graphics2D graphics, String text, Rectangle2D box, float size, Color color) {
        double centerX = box.getCenterX();
        double centerY = box.getCenterY();
        Graphics2D along = (Graphics2D) graphics.create();
        try {
            turnUpright(along, centerX, centerY);
            if (turnedSideways(graphics)) {
                along.rotate(-Math.PI / 2, centerX, centerY);
            }
            Font font = BASE_FONT.deriveFont(size);
            double width = along.getFontMetrics(font).getStringBounds(text, along).getWidth();
            if (width > box.getWidth()) {
                font = BASE_FONT.deriveFont((float) (size * box.getWidth() / width));
            }
            along.setFont(font);
            along.setColor(color);
            FontMetrics metrics = along.getFontMetrics();
            along.drawString(text, (float) (centerX - metrics.getStringBounds(text, along).getWidth() / 2),
                    (float) (centerY + (metrics.getAscent() - metrics.getDescent()) / 2.0));
        } finally {
            along.dispose();
        }
    }

    /**
     * How the axes of {@code graphics} sit on screen: the turn and mirror of the part being painted, together with any
     * the view adds (a print rotated to landscape). Read from the whole linear part of the transform
     * ({@link PartTransform#orientationOf}), so a mirror is never taken for half a turn.
     */
    static Orientation screenOrientation(Graphics2D graphics) {
        return PartTransform.orientationOf(graphics.getTransform());
    }

    /**
     * The turn of {@code graphics}' axes on screen in quarter turns, from -1 to 2 (0 and 2: texts run along local x),
     * with any mirror taken out first ({@link #screenOrientation}). A painter that only asks whether the part is
     * sideways or upside down may use it; one that turns a copy upright uses {@link #turnUpright}, which also undoes
     * the mirror.
     */
    static int quarterTurns(Graphics2D graphics) {
        int quarterTurns = screenOrientation(graphics).rotation().quarterTurns();
        return quarterTurns == Rotation.R270.quarterTurns() ? -1 : quarterTurns;
    }

    /** True when the local x axis is vertical on screen (R90, R270), so an upright text runs along local y. */
    static boolean turnedSideways(Graphics2D graphics) {
        return Math.abs(quarterTurns(graphics)) % 2 == 1;
    }

    /** True when what is drawn through {@code graphics} comes out mirrored on screen (the part is mirrored). */
    static boolean mirroredOnScreen(Graphics2D graphics) {
        return screenOrientation(graphics).mirrored();
    }

    /**
     * Turns and unmirrors {@code graphics} about the local point ({@code centerX}, {@code centerY}): from here on its
     * local x and y run like the screen's (left to right, top to bottom) and that point stays where it was, so what is
     * drawn there reads upright. The one way a painter turns a copy upright; a plain {@code rotate} by
     * {@link #quarterTurns} would leave a mirrored part's texts mirrored.
     */
    static void turnUpright(Graphics2D graphics, double centerX, double centerY) {
        graphics.transform(PartTransform.uprightAbout(screenOrientation(graphics), centerX, centerY));
    }

    /**
     * {@code alignment} as the upright helpers apply it on screen: left and right swap when the part is mirrored, so
     * a mirrored part's text extends to the same side of its anchor, in the part's own frame, as unmirrored.
     */
    private static double onScreen(Graphics2D graphics, double alignment) {
        return mirroredOnScreen(graphics) ? 1 - alignment : alignment;
    }

    /**
     * The alignment to give the upright helpers for a text that must extend along the part's own x axis from its
     * anchor ({@code alignment} as if the part were upright): swapped when the part is upside down, where the local
     * x axis runs right to left on screen. The helpers add the swap for a mirror, so the text extends the same way in
     * all eight orientations (a title at a bar's start, a name inset from a pin).
     */
    static double alongLocalX(Graphics2D graphics, double alignment) {
        return screenOrientation(graphics).rotation() == Rotation.R180 ? 1 - alignment : alignment;
    }

    /** Like {@link #centeredText} but nothing is drawn outside {@code area} (local coordinates). */
    static void centeredText(Graphics2D graphics, Shape area, String text, double centerX, double centerY, float size,
                             Color color) {
        Graphics2D clipped = (Graphics2D) graphics.create();
        try {
            clipped.clip(area);
            centeredText(clipped, text, centerX, centerY, size, color);
        } finally {
            clipped.dispose();
        }
    }

    static Value valueOf(VisibleState state) {
        return switch (state) {
            case VisibleState.LedState led -> led.value();
            case VisibleState.SwitchState switchState -> switchState.value();
            case VisibleState.ClockState clock -> clock.value();
            case VisibleState.SevenSegmentsState display -> display.value();
            default -> Value.HIGH_IMPEDANCE;
        };
    }

    public static Color withAlpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }

    /** The local vector that points like the screen vector (screenX, screenY), scaled to {@code length}. */
    static Point2D localDirection(Graphics2D graphics, double screenX, double screenY, double length) {
        try {
            Point2D local = graphics.getTransform().createInverse()
                    .deltaTransform(new Point2D.Double(screenX, screenY), null);
            double norm = Math.hypot(local.getX(), local.getY());
            return new Point2D.Double(local.getX() / norm * length, local.getY() / norm * length);
        } catch (NoninvertibleTransformException exception) {
            double norm = Math.hypot(screenX, screenY);
            return new Point2D.Double(screenX / norm * length, screenY / norm * length);
        }
    }
}
