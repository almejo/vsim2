package cl.almejo.vsim.core.pixels;

import java.util.Arrays;

/**
 * An image of a pixel screen at one instant, that never changes. It shares with the images before and after it the rows
 * nobody wrote in between, so one costs its list of rows and what was written: {@link #rowIdentity} tells which rows
 * are the same without looking at their pixels. Equal by its pixels.
 */
public final class PixelImage {

    /** Rough bytes of the image itself and of each row in its list. */
    private static final long FIXED_BYTES = 64;

    private final int width;
    private final int bits;
    private final PixelRow[] rows;
    /** The row of zeros every row nobody wrote is, the same in every image of one screen: it weighs nothing. */
    private final PixelRow blank;

    /** Takes ownership of {@code rows}, whose rows are never written again. */
    PixelImage(int width, int bits, PixelRow[] rows, PixelRow blank) {
        this.width = width;
        this.bits = bits;
        this.rows = rows;
        this.blank = blank;
    }

    public int width() {
        return width;
    }

    public int height() {
        return rows.length;
    }

    /** The number at column {@code x} of row {@code y}; 0 where it is {@linkplain #unknown unknown}. */
    public int number(int x, int y) {
        return rows[y].number(x, bits);
    }

    /** Whether the pixel was last written with a bit in Z or in conflict. */
    public boolean unknown(int x, int y) {
        return rows[y].unknown(x);
    }

    /**
     * An object that stands for the pixels of row {@code y}, to compare with {@code ==} (its {@code equals} looks at
     * every pixel): the same object in two images means the same pixels. Not the other way round: a row written and
     * written back is another object.
     */
    public Object rowIdentity(int y) {
        return rows[y];
    }

    /** Rough bytes of the image, every row somebody wrote counted. */
    public long estimatedBytes() {
        long bytes = listBytes();
        for (PixelRow row : rows) {
            bytes += bytesOf(row);
        }
        return bytes;
    }

    /** Rough bytes of the image that {@code other} does not share with it: its list of rows and the rows it lacks. */
    public long estimatedBytesNotSharedWith(PixelImage other) {
        if (other == this) {
            return 0;
        }
        if (other.rows.length != rows.length) {
            return estimatedBytes();
        }
        long bytes = listBytes();
        for (int y = 0; y < rows.length; y++) {
            bytes += rows[y] == other.rows[y] ? 0 : bytesOf(rows[y]);
        }
        return bytes;
    }

    private long listBytes() {
        return FIXED_BYTES + (long) rows.length * Long.BYTES;
    }

    private long bytesOf(PixelRow row) {
        return row == blank ? 0 : row.estimatedBytes();
    }

    int bits() {
        return bits;
    }

    void copyRowsTo(PixelRow[] target) {
        System.arraycopy(rows, 0, target, 0, rows.length);
    }

    PixelRow blank() {
        return blank;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof PixelImage image && width == image.width && bits == image.bits
                && Arrays.equals(rows, image.rows);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * width + bits) + Arrays.hashCode(rows);
    }
}
