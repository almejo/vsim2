package cl.almejo.vsim.core.pixels;

import java.util.Arrays;
import java.util.BitSet;

/**
 * The image a pixel screen draws on, kept by rows that are copied on write: {@link #share} hands out an image that
 * never changes and copies no row; the next write copies only its own. Belongs to the simulation thread.
 */
public final class PixelRows {

    private final int width;
    private final int bits;
    private final PixelRow[] rows;
    /** The rows no image has: only those are written in place. */
    private final BitSet own = new BitSet();
    private PixelRow blank;
    /** The image as it is now; null once something was written after the last one. */
    private PixelImage shared;

    /** A {@code width} × {@code height} image of {@code bits} ({@link PixelFormat#BITS}) per pixel, all 0. */
    public PixelRows(int width, int height, int bits) {
        if (width < 1 || height < 1 || !PixelFormat.BITS.contains(bits)) {
            throw new IllegalArgumentException("not an image: " + width + " x " + height + ", " + bits + " bits");
        }
        this.width = width;
        this.bits = bits;
        this.rows = new PixelRow[height];
        this.blank = PixelRow.blank(width, bits);
        Arrays.fill(rows, blank);
    }

    /** Writes one pixel; an {@code unknown} one has no number. Writing what is there already changes nothing. */
    public void write(int row, int column, int number, boolean unknown) {
        PixelRow target = rows[row];
        boolean same = unknown == target.unknown(column) && (unknown || number == target.number(column, bits));
        if (same) {
            return;
        }
        if (!own.get(row)) {
            target = target.copy();
            rows[row] = target;
            own.set(row);
        }
        target.write(column, bits, number, unknown);
        shared = null;
    }

    /** Every pixel at 0 again; whether there was anything to clear. */
    public boolean clear() {
        boolean drawn = false;
        for (PixelRow row : rows) {
            drawn |= row != blank;
        }
        if (drawn) {
            Arrays.fill(rows, blank);
            own.clear();
            shared = null;
        }
        return drawn;
    }

    /** The image as it is now, which never changes: the same object while nothing is written. */
    public PixelImage share() {
        if (shared == null) {
            shared = new PixelImage(width, bits, rows.clone(), blank);
            own.clear();
        }
        return shared;
    }

    /** Goes back to {@code image}, one of this size and bits, sharing its rows. */
    public void restore(PixelImage image) {
        if (image.width() != width || image.height() != rows.length || image.bits() != bits) {
            throw new IllegalArgumentException("an image of another size or number of bits");
        }
        image.copyRowsTo(rows);
        own.clear();
        blank = image.blank();
        shared = image;
    }
}
