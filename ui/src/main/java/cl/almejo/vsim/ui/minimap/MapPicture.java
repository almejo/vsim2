package cl.almejo.vsim.ui.minimap;

import cl.almejo.vsim.core.geometry.Bounds;
import cl.almejo.vsim.ui.paint.PainterSupport;
import cl.almejo.vsim.ui.panels.CardLook;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The map's picture of the whole circuit: built once from a {@link MapContent} into an image and kept until the
 * structure, the picture's size, the screen's scale, the colours or the interface font change, so a frame of the map
 * is one {@code drawImage} plus {@link #paintViewBox the view box} and {@link #paintProblems the red dots} — never
 * the circuit painted again (painting a big CPU costs 91–423 ms, spec §4.3).
 *
 * <p>Coordinates on the map are logical pixels from the picture's top-left corner, worked out by a {@link Layout}
 * of the content's extent and the picture's size: the circuit keeps its proportions, centred, with a small margin; the
 * rest of the picture is background. The layout is a pure function of those two, so the picture keeps none: whoever
 * asks (a click, a hover, the overlays) computes it with {@link Layout#fitting}.
 */
final class MapPicture {

    /** The background left around the circuit on each side, in logical pixels. */
    static final int MARGIN = 4;
    /* A view box narrower or lower than this is lost among the parts, so a ring marks it. */
    private static final double RING_BELOW = 10;
    private static final double RING_RADIUS = 8;
    private static final double RING_TICK_START = 9;
    private static final double RING_TICK_END = 13;
    private static final float VIEW_BOX_LINE = 1.5f;
    private static final int VIEW_BOX_FILL_ALPHA = 60;
    /* A problem's dot is this wide whatever its box (spec §2: at least 5 px; the user chose a fixed 7 px). */
    static final double PROBLEM_DOT = 7;
    /* The titles are the map's only text, a little smaller and bolder than the interface's labels. */
    private static final float TITLE_FONT_SHARE = 0.8f;
    private static final float LEAST_TITLE_POINTS = 9f;

    private Optional<CachedImage> cached = Optional.empty();

    /**
     * The picture of {@code content} for a map of {@code size} logical pixels, drawn at {@code deviceScale} device
     * pixels per logical pixel (2.0 on a 200 % screen, the {@code Graphics2D} transform's scale) so it stays sharp on
     * HiDPI screens; draw it scaled back to {@code size}. The same image comes back while nothing it depends on
     * changed.
     */
    BufferedImage image(MapContent content, Dimension size, double deviceScale, MapColours colours) {
        Key key = new Key(Objects.requireNonNull(content, "content"), content.revision(), new Dimension(size),
                deviceScale, Objects.requireNonNull(colours, "colours"), titleFont());
        if (cached.isEmpty() || !cached.get().key().equals(key)) {
            cached = Optional.of(new CachedImage(key, build(key)));
        }
        return cached.get().image();
    }

    /**
     * Paints the part of the circuit the pane shows ({@code viewInGrid}, in grid units) as a translucent box, with a
     * ring around it when it is too small to find ({@link #needsRing}); {@code graphics} is in map coordinates and
     * {@code layout} is the one the picture was built with.
     */
    void paintViewBox(Graphics2D graphics, Layout layout, Rectangle2D viewInGrid, MapColours colours) {
        Rectangle2D box = layout.toMap(viewInGrid);
        Graphics2D smooth = smoothCopy(graphics);
        try {
            Color outline = colours.viewBox();
            smooth.setColor(PainterSupport.withAlpha(outline, VIEW_BOX_FILL_ALPHA));
            smooth.fill(box);
            smooth.setColor(outline);
            smooth.setStroke(new BasicStroke(VIEW_BOX_LINE));
            smooth.draw(box);
            if (needsRing(box)) {
                paintRing(smooth, box.getCenterX(), box.getCenterY());
            }
        } finally {
            smooth.dispose();
        }
    }

    /**
     * Paints a red dot 7 px across at the centre of each problem's box, over everything: a short circuit spread over a
     * wide area of wires stays a dot, like a one-pin problem. {@code layout} is the one the picture was built with.
     */
    void paintProblems(Graphics2D graphics, Layout layout, List<MapProblem> problems, MapColours colours) {
        Graphics2D smooth = smoothCopy(graphics);
        try {
            smooth.setColor(colours.problem());
            for (MapProblem problem : problems) {
                Point2D centre = Centres.of(problem.bounds());
                smooth.fill(new Ellipse2D.Double(layout.toMapX(centre.getX()) - PROBLEM_DOT / 2,
                        layout.toMapY(centre.getY()) - PROBLEM_DOT / 2, PROBLEM_DOT, PROBLEM_DOT));
            }
        } finally {
            smooth.dispose();
        }
    }

    /** Whether the view box ({@code viewBoxOnMap}, in map pixels) is too small to see without a ring around it. */
    static boolean needsRing(Rectangle2D viewBoxOnMap) {
        return viewBoxOnMap.getWidth() < RING_BELOW || viewBoxOnMap.getHeight() < RING_BELOW;
    }

    private BufferedImage build(Key key) {
        Dimension size = key.size();
        Layout layout = Layout.fitting(key.content().extent(), size);
        BufferedImage image = new BufferedImage(Math.max(1, (int) Math.ceil(size.width * key.deviceScale())),
                Math.max(1, (int) Math.ceil(size.height * key.deviceScale())), BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(key.colours().background());
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            new MapDrawing(graphics, layout, key.deviceScale(), key.colours()).draw(key.content(), key.titleFont());
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private static void paintRing(Graphics2D graphics, double centerX, double centerY) {
        graphics.draw(new Ellipse2D.Double(centerX - RING_RADIUS, centerY - RING_RADIUS, 2 * RING_RADIUS,
                2 * RING_RADIUS));
        for (int side = -1; side <= 1; side += 2) {
            graphics.draw(new Line2D.Double(centerX + side * RING_TICK_START, centerY,
                    centerX + side * RING_TICK_END, centerY));
            graphics.draw(new Line2D.Double(centerX, centerY + side * RING_TICK_START,
                    centerX, centerY + side * RING_TICK_END));
        }
    }

    private static Graphics2D smoothCopy(Graphics2D graphics) {
        Graphics2D copy = (Graphics2D) graphics.create();
        copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        return copy;
    }

    /** The interface's label font, read now (it follows the interface size), made a little smaller and bold. */
    private static Font titleFont() {
        Font base = CardLook.textFont();
        return base.deriveFont(Font.BOLD, Math.max(LEAST_TITLE_POINTS, base.getSize2D() * TITLE_FONT_SHARE));
    }

    /** Everything the cached image depends on; a different key rebuilds it. */
    private record Key(MapContent content, long revision, Dimension size, double deviceScale, MapColours colours,
                       Font titleFont) {
    }

    private record CachedImage(Key key, BufferedImage image) {
    }

    /** Grid units to map pixels: {@code map = offset + grid × scale}. */
    record Layout(double scale, double offsetX, double offsetY) {

        static final Layout IDENTITY = new Layout(1, 0, 0);

        /** The circuit's {@code extent} as large as it fits in {@code size} inside the margin, centred. */
        static Layout fitting(Optional<Bounds> extent, Dimension size) {
            if (extent.isEmpty()) {
                return IDENTITY;
            }
            Bounds bounds = extent.get();
            double width = Math.max(1, bounds.width());
            double height = Math.max(1, bounds.height());
            double scale = Math.min(Math.max(1, size.width - 2 * MARGIN) / width,
                    Math.max(1, size.height - 2 * MARGIN) / height);
            return new Layout(scale, size.width / 2.0 - (bounds.x() + width / 2) * scale,
                    size.height / 2.0 - (bounds.y() + height / 2) * scale);
        }

        double toMapX(double gridX) {
            return offsetX + gridX * scale;
        }

        double toMapY(double gridY) {
            return offsetY + gridY * scale;
        }

        /** The grid point under map pixel ({@code mapX}, {@code mapY}). */
        Point2D toGrid(double mapX, double mapY) {
            return new Point2D.Double((mapX - offsetX) / scale, (mapY - offsetY) / scale);
        }

        Rectangle2D toMap(Bounds bounds) {
            return mapped(bounds.x(), bounds.y(), bounds.width(), bounds.height());
        }

        Rectangle2D toMap(Rectangle2D gridArea) {
            return mapped(gridArea.getX(), gridArea.getY(), gridArea.getWidth(), gridArea.getHeight());
        }

        private Rectangle2D mapped(double gridX, double gridY, double gridWidth, double gridHeight) {
            return new Rectangle2D.Double(toMapX(gridX), toMapY(gridY), gridWidth * scale, gridHeight * scale);
        }
    }
}
