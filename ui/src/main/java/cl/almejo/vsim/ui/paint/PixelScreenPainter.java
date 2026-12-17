package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.pixels.PixelFormat;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static cl.almejo.vsim.ui.paint.PainterSupport.UNIT;

/**
 * «Pantalla de píxeles» (spec §3.3, §3.4): its image in a thin frame, the pins with their names as the Terminal's,
 * the line of «Mostrar el cursor» and, after a write outside the image, a warning mark at the bottom right corner. The
 * colours of the image are data of the circuit and never follow the theme; the rest does. Without a simulation (the
 * palette, a ghost) it shows a small figure made of pixels, in the part's own colours.
 *
 * <p>The canvas paints through {@link #paintLive} with the raster its view keeps ({@link #rasterOf}); the plain
 * {@link #paint}, for exports and printed pages, makes one and lets it go.
 */
public final class PixelScreenPainter implements ComponentPainter {

    private static final double CORNER = 4;
    private static final BasicStroke FRAME = new BasicStroke(1f);
    /** The cursor's line is this share of a pixel thick, up to a thickness in the part's own pixels. */
    private static final double CURSOR_SHARE = 0.25;
    private static final double CURSOR_THICKEST = 1.5;
    /** Device pixels the cursor's line has at least, so it is seen at any zoom. */
    private static final double CURSOR_LEAST_THICKNESS = 1.5;
    private static final double CURSOR_LEAST_LENGTH = 3;

    /** The warning mark, in shares of its square's side: the border around the triangle, and the «!» in the middle. */
    private static final double MARK_BORDER = 0.08;
    private static final double EXCLAMATION_WIDTH = 0.12;
    private static final double EXCLAMATION_TOP = 0.36;
    private static final double EXCLAMATION_HEIGHT = 0.28;
    private static final double EXCLAMATION_DOT_TOP = 0.71;
    /** The lower corners go in this many insets, so the border looks as wide along the slanted sides. */
    private static final double MARK_CORNER_INSETS = 1.5;

    /** What the palette's icon shows, a cat's face: # is the last colour and the rest is the colour 0. */
    private static final List<String> FIGURE = List.of(
            "..........",
            ".#......#.",
            ".##....##.",
            ".########.",
            ".#.####.#.",
            ".#.####.#.",
            ".########.",
            ".###..###.",
            "..######..",
            "..........");

    /** The raster of each screen some view shows, by {@link PixelScreenState#owner()}; the views keep them alive. */
    private final Map<Long, WeakReference<PixelScreenRaster>> rasters = new HashMap<>();

    /**
     * The raster of the screen whose behaviour is {@code owner}: the same one for every view that shows it while any
     * of them keeps it. On the EDT.
     */
    public PixelScreenRaster rasterOf(long owner) {
        WeakReference<PixelScreenRaster> known = rasters.get(owner);
        PixelScreenRaster raster = known == null ? null : known.get();
        if (raster == null) {
            rasters.values().removeIf(reference -> reference.get() == null);
            raster = new PixelScreenRaster();
            rasters.put(owner, new WeakReference<>(raster));
        }
        return raster;
    }

    @Override
    public void paint(Graphics2D graphics, ComponentType type, Map<String, Object> parameters, VisibleState state,
                      ColorScheme scheme) {
        paintLive(graphics, type, parameters, state, scheme, MonochromeScheme.isMonochrome(scheme)
                ? new PixelScreenRaster(PixelScreenPainter::grey) : new PixelScreenRaster());
    }

    /** Draws the part with its image kept in {@code raster}. */
    public void paintLive(Graphics2D graphics, ComponentType type, Map<String, Object> parameters,
                          VisibleState state, ColorScheme scheme, PixelScreenRaster raster) {
        Map<String, Object> resolved = type.resolveParameters(parameters);
        Rectangle image = PixelScreenLayout.image(resolved);
        Shape outline = new RoundRectangle2D.Double(0, 0, type.size().width() * UNIT, type.size().height() * UNIT,
                CORNER, CORNER);
        double deviceScale = deviceScale(graphics);
        TerminalPainter.paintBodyAround(graphics, outline, scheme, inside(image, deviceScale));
        PixelFormat format = PixelScreenTypes.format(resolved);
        Optional<PixelScreenState> shown = PixelScreenLayout.shownState(state, resolved);
        if (shown.isPresent()) {
            PixelScreenPicture.paint(graphics, image, shown.get(), format, scheme, raster);
        } else {
            paintWithoutImage(graphics, image, state, format);
        }
        graphics.setColor(scheme.componentStroke());
        graphics.setStroke(FRAME);
        graphics.draw(image);
        if (shown.isPresent() && Boolean.TRUE.equals(resolved.get(PixelScreenTypes.SHOW_CURSOR))) {
            paintCursor(graphics, resolved, shown.get(), scheme, deviceScale);
        }
        PainterSupport.pinDots(graphics, type, scheme);
        TerminalPainter.paintPinNames(graphics, type, scheme);
        if (PixelScreenLayout.hasPointsOutside(state)) {
            paintOutsideMark(graphics, PixelScreenLayout.outsideMark(type,
                    deviceScale / PainterSupport.screenScale(graphics)), scheme);
        }
    }

    private static int grey(int rgb) {
        return MonochromeScheme.grey(new Color(rgb)).getRGB();
    }

    /** {@code image} less what its edge may leave uncovered when it goes to whole device pixels. */
    private static Rectangle2D inside(Rectangle image, double deviceScale) {
        double edge = Math.max(1, 1 / deviceScale);
        return new Rectangle2D.Double(image.x + edge, image.y + edge, image.width - 2 * edge,
                image.height - 2 * edge);
    }

    /** Device pixels in one of the part's own. */
    private static double deviceScale(Graphics2D graphics) {
        return Math.sqrt(Math.abs(graphics.getTransform().getDeterminant()));
    }

    /** Colour 0 and, without any state, the figure, centred. */
    private static void paintWithoutImage(Graphics2D graphics, Rectangle image, VisibleState state,
                                          PixelFormat format) {
        graphics.setColor(new Color(format.colorOf(0)));
        graphics.fill(image);
        if (!(state instanceof VisibleState.None)) {
            return;
        }
        double side = (double) Math.min(image.width, image.height) / FIGURE.size();
        double left = image.getCenterX() - side * FIGURE.size() / 2;
        double top = image.getCenterY() - side * FIGURE.size() / 2;
        Path2D.Double figure = new Path2D.Double(); // one shape: no seams between its pixels
        for (int row = 0; row < FIGURE.size(); row++) {
            for (int column = 0; column < FIGURE.size(); column++) {
                if (FIGURE.get(row).charAt(column) == '#') {
                    figure.append(new Rectangle2D.Double(left + column * side, top + row * side, side, side), false);
                }
            }
        }
        graphics.setColor(new Color(format.colorOf(format.numberMask())));
        graphics.fill(figure);
    }

    /**
     * A thin line under the pixels the next write changes, in the selection's colour with the board's around it, so it
     * is seen on an image of any colour.
     */
    private static void paintCursor(Graphics2D graphics, Map<String, Object> resolved, PixelScreenState state,
                                    ColorScheme scheme, double deviceScale) {
        if (state.cursorColumn() < 0) {
            return;
        }
        Rectangle image = PixelScreenLayout.image(resolved);
        int side = PixelScreenLayout.pixelSide(resolved);
        int pixels = PixelScreenTypes.pixelsPerWrite(resolved);
        double thickness = Math.max(CURSOR_LEAST_THICKNESS / deviceScale,
                Math.min(CURSOR_THICKEST, side * CURSOR_SHARE));
        double length = Math.max(pixels * side, CURSOR_LEAST_LENGTH / deviceScale);
        double left = image.x + state.cursorColumn() * side;
        double bottom = image.y + (state.cursorRow() + 1) * side;
        double around = 1 / deviceScale;
        Graphics2D sharp = (Graphics2D) graphics.create();
        try {
            sharp.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            sharp.setColor(scheme.background());
            sharp.fill(new Rectangle2D.Double(left - around, bottom - thickness - around, length + 2 * around,
                    thickness + 2 * around));
            sharp.setColor(scheme.selection());
            sharp.fill(new Rectangle2D.Double(left, bottom - thickness, length, thickness));
        } finally {
            sharp.dispose();
        }
    }

    /** A warning triangle with its «!», upright whatever the rotation. */
    private static void paintOutsideMark(Graphics2D graphics, Rectangle2D square, ColorScheme scheme) {
        Graphics2D upright = (Graphics2D) graphics.create();
        try {
            PainterSupport.turnUpright(upright, square.getCenterX(), square.getCenterY());
            upright.translate(square.getX(), square.getY());
            upright.scale(square.getWidth(), square.getHeight());
            upright.setColor(scheme.background());
            upright.fill(triangle(0));
            upright.setColor(scheme.warning());
            upright.fill(triangle(MARK_BORDER));
            upright.setColor(scheme.background());
            upright.fill(new Rectangle2D.Double((1 - EXCLAMATION_WIDTH) / 2, EXCLAMATION_TOP, EXCLAMATION_WIDTH,
                    EXCLAMATION_HEIGHT));
            upright.fill(new Rectangle2D.Double((1 - EXCLAMATION_WIDTH) / 2, EXCLAMATION_DOT_TOP, EXCLAMATION_WIDTH,
                    EXCLAMATION_WIDTH));
        } finally {
            upright.dispose();
        }
    }

    /** The mark's triangle in a square of side 1, {@code inset} inside its edges. */
    private static Shape triangle(double inset) {
        Path2D.Double triangle = new Path2D.Double();
        triangle.moveTo(0.5, 2 * inset);
        triangle.lineTo(1 - MARK_CORNER_INSETS * inset, 1 - inset);
        triangle.lineTo(MARK_CORNER_INSETS * inset, 1 - inset);
        triangle.closePath();
        return triangle;
    }
}
