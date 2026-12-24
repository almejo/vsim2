package cl.almejo.vsim.ui.canvas;

import cl.almejo.vsim.core.document.Component;
import cl.almejo.vsim.core.document.DocumentElement;
import cl.almejo.vsim.ui.app.OpenDocument;
import cl.almejo.vsim.ui.paint.ColorScheme;
import cl.almejo.vsim.ui.paint.PainterRegistry;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Optional;

/** A canvas and the picture a screen would have of it: painted whole or by pieces, as Swing would. */
final class PaintedCanvas {

    /** Wide enough for what a test paints and no wider: each picture is compared pixel by pixel. */
    static final int WIDTH = 720;
    static final int HEIGHT = 520;
    /**
     * The most a channel of an antialiased edge may be off when its curve is cut by a clip: Java2D leaves out what is
     * outside before it flattens the curve (11 of 255 seen).
     */
    private static final int UNSEEN = 16;
    /** A colour no scheme has: what is left of it was not painted. */
    private static final Color NEVER_PAINTED = new Color(0xFF00FE);

    private final PainterRegistry painters = PainterRegistry.standard();
    final CircuitRenderer renderer;
    final CircuitCanvas canvas;
    final double deviceScale;
    private final BufferedImage screen;
    private long nanos = 1_000_000_000L;
    /** What each look at the clock takes: a real one never stands still while a pane is painted. */
    private long nanosPerLook;

    PaintedCanvas(OpenDocument openDocument) {
        this(openDocument, 1);
    }

    /** On a screen with {@code deviceScale} device pixels in each logical one. */
    PaintedCanvas(OpenDocument openDocument, double deviceScale) {
        this.deviceScale = deviceScale;
        renderer = new CircuitRenderer(openDocument.registry(), painters, ColorScheme.LIGHT);
        renderer.useMemoryClock(this::look);
        renderer.useAfterglowClock(this::look);
        renderer.useTerminalClock(this::look);
        canvas = new CircuitCanvas(openDocument, renderer, new CanvasHost() {
            @Override
            public void showContextMenu(CircuitCanvas source, Optional<DocumentElement> target,
                                        Point2D screenPosition) {
            }

            @Override
            public void configure(Component component) {
            }
        });
        canvas.setSize(WIDTH, HEIGHT);
        screen = new BufferedImage((int) Math.ceil(WIDTH * deviceScale), (int) Math.ceil(HEIGHT * deviceScale),
                BufferedImage.TYPE_INT_RGB);
        cover(new Rectangle(WIDTH, HEIGHT));
    }

    /** The painters the pane draws with; a test adds its own. */
    PainterRegistry painters() {
        return painters;
    }

    /** Something else was drawn over {@code area}. */
    void cover(Rectangle area) {
        Graphics2D graphics = screen.createGraphics();
        graphics.scale(deviceScale, deviceScale);
        graphics.setColor(NEVER_PAINTED);
        graphics.fill(area);
        graphics.dispose();
    }

    /** Shows the whole circuit, then {@code zoom} times that large around its middle. */
    void show(double zoom, double shift) {
        CircuitBounds.of(canvas.openDocument().document(), canvas.openDocument().registry())
                .ifPresent(bounds -> canvas.viewport().center(bounds, WIDTH, HEIGHT));
        canvas.viewport().zoomAt(WIDTH / 2.0, HEIGHT / 2.0, canvas.viewport().zoom() * zoom);
        canvas.viewport().panBy(shift, shift / 2);
    }

    /** From now on time passes while the canvas paints. */
    void letTimePass() {
        nanosPerLook = 50_000;
    }

    private long look() {
        nanos += nanosPerLook;
        return nanos;
    }

    void passTime(long milliseconds) {
        nanos += milliseconds * 1_000_000;
    }

    void paintWhole() {
        paintArea(new Rectangle(WIDTH, HEIGHT));
    }

    /** What Swing does with a dirty {@code area}: the canvas painted with it as the clip, over what was there. */
    void paintArea(Rectangle area) {
        Graphics2D graphics = screen.createGraphics();
        try {
            graphics.scale(deviceScale, deviceScale);
            graphics.clipRect(area.x, area.y, area.width, area.height);
            canvas.paint(graphics);
        } finally {
            graphics.dispose();
        }
    }

    BufferedImage screen() {
        return screen;
    }

    private static int[] pixels(BufferedImage image) {
        return ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    }

    /**
     * The first pixel (from the top) where this picture and {@code other}'s differ to the eye; a curve cut by a clip
     * may have an antialiased edge a few levels off ({@link #UNSEEN}).
     */
    Optional<Point> differenceWith(PaintedCanvas other) {
        int[] mine = pixels(screen);
        int[] theirs = pixels(other.screen);
        for (int index = 0; index < mine.length; index++) {
            if (mine[index] != theirs[index] && distance(mine[index], theirs[index]) > UNSEEN) {
                return Optional.of(new Point(index % screen.getWidth(), index / screen.getWidth()));
            }
        }
        return Optional.empty();
    }

    /** The largest difference of two colours in one of their three channels. */
    private static int distance(int first, int second) {
        int largest = 0;
        for (int shift = 0; shift < 24; shift += 8) {
            largest = Math.max(largest, Math.abs((first >> shift & 0xFF) - (second >> shift & 0xFF)));
        }
        return largest;
    }

    void close() {
        canvas.dispose();
    }
}
