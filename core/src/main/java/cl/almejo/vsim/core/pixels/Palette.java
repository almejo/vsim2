package cl.almejo.vsim.core.pixels;

import java.util.Arrays;
import java.util.function.IntUnaryOperator;

/**
 * The colour of each number of an image of up to 8 bits (spec §3.2), as {@code 0xRRGGBB}. In the greens the 0 is the
 * lightest, as on the screens they come from; in every other one it is the darkest. Equal by its colours.
 */
public final class Palette {

    /** Of an image whose numbers are colours already ({@link PixelFormat#DIRECT_BITS}): it has no colours. */
    public static final Palette DIRECT = new Palette(new int[0]);

    private static final int[] FOUR_GREENS = {0x9BBC0F, 0x8BAC0F, 0x306230, 0x0F380F};
    /** The sixteen colours of the first PC colour screens, black first and white last. */
    private static final int[] SIXTEEN_COLORS = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xAA5500,
            0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};
    private static final int FULL = 0xFF;

    private final int[] colors;

    private Palette(int[] colors) {
        this.colors = colors;
    }

    /** From black to white in even steps; with 1 bit, black and white. */
    public static Palette greys(int bits) {
        return of(bits, number -> {
            int level = spread(number, (1 << bits) - 1);
            return rgb(level, level, level);
        });
    }

    /** With 1 or 2 bits: the lightest and the darkest green, or the four. */
    public static Palette greens(int bits) {
        int step = (FOUR_GREENS.length - 1) / ((1 << bits) - 1);
        return of(bits, number -> FOUR_GREENS[number * step]);
    }

    /** With 4 bits, sixteen colours; with 8, 256: 3 bits of red, 3 of green and 2 of blue. */
    public static Palette colors(int bits) {
        return of(bits, number -> bits == 8
                ? rgb(spread(number >>> 5, 7), spread(number >>> 2 & 7, 7), spread(number & 3, 3))
                : SIXTEEN_COLORS[number]);
    }

    /** With 1, 2 or 4 bits: the first colours of {@code text}, an {@link OwnPalette}. */
    public static Palette own(int bits, String text) {
        return of(bits, OwnPalette.colors(text)::get);
    }

    private static Palette of(int bits, IntUnaryOperator colorOf) {
        int[] colors = new int[1 << bits];
        Arrays.setAll(colors, colorOf);
        return new Palette(colors);
    }

    int size() {
        return colors.length;
    }

    /** The colour of {@code number}, as {@code 0xRRGGBB}. */
    public int color(int number) {
        return colors[number];
    }

    /** {@code level} of 0 to {@code most}, as one of 0 to 255. */
    static int spread(int level, int most) {
        return level * FULL / most;
    }

    static int rgb(int red, int green, int blue) {
        return red << 16 | green << 8 | blue;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Palette palette && Arrays.equals(colors, palette.colors);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(colors);
    }
}
