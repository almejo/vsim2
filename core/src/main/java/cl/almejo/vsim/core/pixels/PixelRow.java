package cl.almejo.vsim.core.pixels;

import java.util.Arrays;

/**
 * One row of an image: its numbers packed in {@code long}s and, once a pixel of it is unknown, a bit per pixel for
 * that. Written only by the {@link PixelRows} that made it and has not shared it yet; once shared, never again.
 */
final class PixelRow {

    private static final long[] NOTHING_UNKNOWN = {};
    /** Rough bytes of a row besides its numbers: the object, its two references and the array's header. */
    private static final long FIXED_BYTES = 48;

    private final long[] numbers;
    private long[] unknown;

    private PixelRow(long[] numbers, long[] unknown) {
        this.numbers = numbers;
        this.unknown = unknown;
    }

    /** A row of {@code width} pixels of {@code bits} bits, all 0. */
    static PixelRow blank(int width, int bits) {
        return new PixelRow(new long[(width * bits + Long.SIZE - 1) / Long.SIZE], NOTHING_UNKNOWN);
    }

    PixelRow copy() {
        return new PixelRow(numbers.clone(), unknown.length == 0 ? NOTHING_UNKNOWN : unknown.clone());
    }

    /** {@code bits} divides 64, so a number never crosses from one {@code long} to the next. */
    int number(int column, int bits) {
        int position = column * bits;
        return (int) (numbers[position / Long.SIZE] >>> position % Long.SIZE & (1L << bits) - 1);
    }

    boolean unknown(int column) {
        return (unknownWord(column / Long.SIZE) >>> column % Long.SIZE & 1L) != 0;
    }

    /** An unknown pixel keeps number 0. */
    void write(int column, int bits, int number, boolean isUnknown) {
        int position = column * bits;
        int shift = position % Long.SIZE;
        long others = numbers[position / Long.SIZE] & ~((1L << bits) - 1 << shift);
        numbers[position / Long.SIZE] = others | (isUnknown ? 0L : (long) number) << shift;
        if (isUnknown && unknown.length == 0) {
            int width = numbers.length * Long.SIZE / bits;
            unknown = new long[(width + Long.SIZE - 1) / Long.SIZE];
        }
        if (unknown.length > 0) {
            long mask = 1L << column % Long.SIZE;
            long word = unknown[column / Long.SIZE];
            unknown[column / Long.SIZE] = isUnknown ? word | mask : word & ~mask;
        }
    }

    long estimatedBytes() {
        return FIXED_BYTES + (long) (numbers.length + unknown.length) * Long.BYTES;
    }

    private long unknownWord(int index) {
        return unknown.length == 0 ? 0L : unknown[index];
    }

    private boolean sameUnknown(PixelRow other) {
        for (int index = 0; index < Math.max(unknown.length, other.unknown.length); index++) {
            if (unknownWord(index) != other.unknownWord(index)) {
                return false;
            }
        }
        return true;
    }

    /** Equal by its pixels: a row that had an unknown pixel and has none now equals one that never had. */
    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof PixelRow row && Arrays.equals(numbers, row.numbers)
                && sameUnknown(row);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(numbers);
    }
}
