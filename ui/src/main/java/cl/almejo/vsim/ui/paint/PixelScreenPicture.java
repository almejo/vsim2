package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.pixels.PixelFormat;

import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

/**
 * Draws the image of a pixel screen where its part has it: the raster's picture over a hatch in the scheme's unknown
 * colour, which shows through where a pixel is unknown. The hatch is made on every paint, so a new theme shows at once.
 *
 * <p>On a screen or a picture file the image starts and ends on whole device pixels: from {@link #SHARP_ENLARGEMENT}
 * device pixels per pixel on, straight from the picture with sharp edges; smaller, from one averaged to that size. A
 * PDF, an SVG and a printer have no pixels of their own: they get one picture of {@link #EMBEDDED_ENLARGEMENT} points
 * per pixel, as an image where a Terminal has vectors (a rectangle per pixel would be up to 307 200 of them).
 */
final class PixelScreenPicture {

    /**
     * From this many device pixels per pixel on, two pixels that differ in one device pixel look even, and a pixel has
     * room for the hatch.
     */
    static final int SHARP_ENLARGEMENT = 4;
    /** Enough for a viewer that smooths images to leave the edges sharp, and for a hatch inside each pixel. */
    static final int EMBEDDED_ENLARGEMENT = 4;
    /** The side of the hatch's tile: half of it is the unknown colour. */
    private static final int HATCH = FittedPixels.SMALLEST_HOLE;
    private static final int LARGE_HATCH = 2 * HATCH;

    private PixelScreenPicture() {
    }

    /** Draws the image of {@code state} on {@code screen} (the part's own pixels, whole numbers). */
    static void paint(Graphics2D graphics, Rectangle screen, PixelScreenState state, PixelFormat format,
                      ColorScheme scheme, PixelScreenRaster raster) {
        if (hasDevicePixels(graphics)) {
            paintOnDevice(graphics, screen, state, format, scheme, raster);
        } else {
            BufferedImage embedded = embedded(state, format, scheme, raster);
            graphics.drawImage(embedded, screen.x, screen.y, screen.width, screen.height, null);
        }
    }

    /** Not a PDF, an SVG or a printed sheet, whose coordinates are not the pixels it will be seen with. */
    private static boolean hasDevicePixels(Graphics2D graphics) {
        GraphicsConfiguration configuration = graphics.getDeviceConfiguration();
        return configuration != null && configuration.getDevice().getType() != GraphicsDevice.TYPE_PRINTER;
    }

    private static void paintOnDevice(Graphics2D graphics, Rectangle screen, PixelScreenState state,
                                      PixelFormat format, ColorScheme scheme, PixelScreenRaster raster) {
        Placement placement = Placement.of(graphics.getTransform(), screen);
        double enlargement = Math.min((double) placement.columns() / state.image().width(),
                (double) placement.rows() / state.image().height());
        boolean fromPicture = enlargement >= SHARP_ENLARGEMENT
                || (long) placement.columns() * placement.rows() > PixelScreenRaster.MAXIMUM_PIXELS;
        BufferedImage picture = fromPicture ? raster.picture(state, format)
                : raster.fitted(state, format, placement.columns(), placement.rows());
        Graphics2D device = (Graphics2D) graphics.create();
        try {
            device.setTransform(new AffineTransform());
            if (raster.hasUnknown()) {
                Rectangle box = placement.box();
                device.setPaint(hatch(scheme, enlargement >= LARGE_HATCH ? LARGE_HATCH : HATCH, box.x, box.y));
                device.fillRect(box.x, box.y, box.width, box.height);
            }
            device.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            device.drawImage(picture, placement.of(picture), null);
        } finally {
            device.dispose();
        }
    }

    /** The image with its hatch, opaque, {@link #EMBEDDED_ENLARGEMENT} points per pixel. */
    private static BufferedImage embedded(PixelScreenState state, PixelFormat format, ColorScheme scheme,
                                          PixelScreenRaster raster) {
        BufferedImage picture = raster.picture(state, format);
        BufferedImage embedded = new BufferedImage(picture.getWidth() * EMBEDDED_ENLARGEMENT,
                picture.getHeight() * EMBEDDED_ENLARGEMENT, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = embedded.createGraphics();
        try {
            graphics.setPaint(hatch(scheme, HATCH, 0, 0));
            graphics.fillRect(0, 0, embedded.getWidth(), embedded.getHeight());
            graphics.drawImage(picture, 0, 0, embedded.getWidth(), embedded.getHeight(), null);
        } finally {
            graphics.dispose();
        }
        return embedded;
    }

    /** Diagonal lines of the unknown colour on the board's, from the corner ({@code left}, {@code top}). */
    private static TexturePaint hatch(ColorScheme scheme, int side, int left, int top) {
        BufferedImage tile = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < side; y++) {
            for (int x = 0; x < side; x++) {
                boolean onLine = (x + y) % side < side / 2;
                tile.setRGB(x, y, (onLine ? scheme.wireUnknown() : scheme.background()).getRGB());
            }
        }
        return new TexturePaint(tile, new Rectangle(left, top, side, side));
    }

    /**
     * Where the device has the image: the whole device pixels {@code box}, and how many of them its rows
     * ({@code columns}) and its columns ({@code rows}) take. The image is as large wherever it is, so moving the
     * sheet by part of a pixel does not change its size.
     */
    private record Placement(Rectangle box, int columns, int rows, AffineTransform partToDevice) {

        static Placement of(AffineTransform partToDevice, Rectangle screen) {
            Rectangle2D onDevice = partToDevice.createTransformedShape(screen).getBounds2D();
            Rectangle box = new Rectangle((int) Math.round(onDevice.getX()), (int) Math.round(onDevice.getY()),
                    Math.max(1, (int) Math.round(onDevice.getWidth())),
                    Math.max(1, (int) Math.round(onDevice.getHeight())));
            boolean sideways = Math.abs(partToDevice.getShearY()) > Math.abs(partToDevice.getScaleX());
            return new Placement(box, sideways ? box.height : box.width, sideways ? box.width : box.height,
                    partToDevice);
        }

        /** From the points of {@code picture} to the device: the part's turn (and mirror), filling the box. */
        AffineTransform of(BufferedImage picture) {
            double across = (double) columns / picture.getWidth();
            double down = (double) rows / picture.getHeight();
            AffineTransform turned = new AffineTransform(
                    across * direction(partToDevice.getScaleX(), partToDevice.getShearY()),
                    across * direction(partToDevice.getShearY(), partToDevice.getScaleX()),
                    down * direction(partToDevice.getShearX(), partToDevice.getScaleY()),
                    down * direction(partToDevice.getScaleY(), partToDevice.getShearX()), 0, 0);
            Rectangle2D reach = turned.createTransformedShape(new Rectangle(picture.getWidth(), picture.getHeight()))
                    .getBounds2D();
            turned.preConcatenate(AffineTransform.getTranslateInstance(box.x - reach.getX(), box.y - reach.getY()));
            return turned;
        }

        /** −1, 0 or 1: where an axis of the part points on the device, whose other component there is {@code other}. */
        private static double direction(double component, double other) {
            return Math.abs(component) > Math.abs(other) ? Math.signum(component) : 0;
        }
    }
}
