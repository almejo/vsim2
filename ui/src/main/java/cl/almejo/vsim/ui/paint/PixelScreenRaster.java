package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.pixels.PixelFormat;
import cl.almejo.vsim.core.pixels.PixelImage;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * The picture of one pixel screen: each pixel of its image in its colour ({@link #picture}), and the same picture at
 * the sizes it is shown at now ({@link #fitted}). Only the rows whose object changed since the last time are converted
 * ({@link PixelImage#rowIdentity}), all of them when the size or the format changes. It does not depend on the zoom or
 * the theme, so the views of one screen share it ({@link PixelScreenPainter#rasterOf}): an unknown pixel is a hole,
 * and whoever draws the picture puts the hatch under it. Used on one thread at a time (the canvas's, on the EDT).
 */
public final class PixelScreenRaster {

    /** The most device pixels kept in fitted pictures: 16 MB. */
    static final long MAXIMUM_PIXELS = 4_000_000;
    /** Sizes kept at once: two panes at different zooms, or a pane and the magnifier over it. */
    private static final int MAXIMUM_SIZES = 3;
    private static final int OPAQUE = 0xFF000000;
    private static final int HOLE = 0;

    private final IntUnaryOperator tone;
    private BufferedImage picture;
    private PixelFormat format;
    /** The opaque colour of each number in {@link #format}. */
    private int[] colors = {};
    /** The row objects the picture shows. */
    private Object[] shownRows = {};
    private boolean[] rowsWithUnknown = {};
    private int[] line = {};
    /** The fitted pictures, the one used last at the end. */
    private final List<FittedPixels> sizes = new ArrayList<>();
    private int convertedRows;
    private int fittedRows;

    public PixelScreenRaster() {
        this(IntUnaryOperator.identity());
    }

    /** A picture whose colours ({@code 0xRRGGBB}) all go through {@code tone}: greys, for «Blanco y negro». */
    PixelScreenRaster(IntUnaryOperator tone) {
        this.tone = tone;
    }

    /** The image of {@code state} in the colours of {@code format}, a point for each pixel; not to be written. */
    public BufferedImage picture(PixelScreenState state, PixelFormat format) {
        PixelImage image = state.image();
        if (picture == null || picture.getWidth() != image.width() || picture.getHeight() != image.height()
                || !format.equals(this.format)) {
            start(image, format);
        }
        for (int row = 0; row < shownRows.length; row++) {
            Object identity = image.rowIdentity(row);
            if (identity != shownRows[row]) {
                convert(image, row);
                shownRows[row] = identity;
            }
        }
        return picture;
    }

    /**
     * {@link #picture} enlarged or reduced to {@code columns} × {@code rows}: each point is the average of what it
     * covers, so no pixel is left out or looks larger than the others, and by a whole number the edges stay sharp.
     */
    BufferedImage fitted(PixelScreenState state, PixelFormat format, int columns, int rows) {
        BufferedImage source = picture(state, format);
        FittedPixels fitted = sizes.stream().filter(size -> size.isFor(source, columns, rows)).findFirst()
                .orElseGet(() -> new FittedPixels(source, columns, rows));
        sizes.remove(fitted);
        sizes.add(fitted);
        while (sizes.size() > 1 && (sizes.size() > MAXIMUM_SIZES || fittedPoints() > MAXIMUM_PIXELS)) {
            sizes.removeFirst();
        }
        fittedRows += fitted.show(state.image());
        return fitted.picture();
    }

    /** Whether the image shown last has an unknown pixel, so there is a hatch to draw. */
    boolean hasUnknown() {
        for (boolean unknown : rowsWithUnknown) {
            if (unknown) {
                return true;
            }
        }
        return false;
    }

    /** How many rows were converted: tests check that a write costs its row. */
    int convertedRows() {
        return convertedRows;
    }

    /** How many rows of points of the fitted pictures were worked out. */
    int fittedRows() {
        return fittedRows;
    }

    private long fittedPoints() {
        return sizes.stream().mapToLong(size -> (long) size.picture().getWidth() * size.picture().getHeight()).sum();
    }

    /** A new picture, so the fitted ones, which follow the old one, are worked out again too. */
    private void start(PixelImage image, PixelFormat newFormat) {
        picture = new BufferedImage(image.width(), image.height(), BufferedImage.TYPE_INT_ARGB);
        format = newFormat;
        colors = new int[1 << newFormat.bits()];
        Arrays.setAll(colors, number -> OPAQUE | tone.applyAsInt(newFormat.colorOf(number)));
        shownRows = new Object[image.height()];
        rowsWithUnknown = new boolean[image.height()];
        line = new int[image.width()];
        sizes.clear();
    }

    private void convert(PixelImage image, int row) {
        // an image published before a change of bits may have larger numbers for a moment: they wrap
        int mask = colors.length - 1;
        boolean anyUnknown = false;
        for (int column = 0; column < line.length; column++) {
            boolean unknown = image.unknown(column, row);
            anyUnknown |= unknown;
            line[column] = unknown ? HOLE : colors[image.number(column, row) & mask];
        }
        rowsWithUnknown[row] = anyUnknown;
        // through the raster, never its array: Java 2D stops accelerating an image whose array was taken
        picture.getRaster().setDataElements(0, row, line.length, 1, line);
        convertedRows++;
    }
}
