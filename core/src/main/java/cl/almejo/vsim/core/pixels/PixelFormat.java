package cl.almejo.vsim.core.pixels;

import java.util.List;
import java.util.Objects;

/**
 * What the numbers of an image look like: how many bits each one has and the colour of each. Two formats are equal when
 * every number has the same colour in both. The colours are data of the circuit, not of the editor's scheme.
 */
public record PixelFormat(int bits, Palette palette) {

    /** The bits per pixel there are. */
    public static final List<Integer> BITS = List.of(1, 2, 4, 8, 16);
    /** With this many bits the number is the colour itself, 5-6-5, and there is no palette. */
    public static final int DIRECT_BITS = 16;

    public PixelFormat {
        Objects.requireNonNull(palette, "palette");
        if (!BITS.contains(bits)) {
            throw new IllegalArgumentException("bits per pixel must be one of " + BITS + ": " + bits);
        }
        if (bits != DIRECT_BITS && palette.size() != 1 << bits) {
            throw new IllegalArgumentException(bits + " bits need " + (1 << bits) + " colours: " + palette.size());
        }
    }

    /** The colour of {@code number} (0 to 2^bits − 1) as {@code 0xRRGGBB}, with no alpha. */
    public int colorOf(int number) {
        return bits == DIRECT_BITS ? direct(number) : palette.color(number);
    }

    /**
     * The bits of a number that count. An image published before a change to fewer bits has larger numbers for a
     * moment: without the rest of their bits they are numbers of this format.
     */
    public int numberMask() {
        return (1 << bits) - 1;
    }

    private static int direct(int number) {
        return Palette.rgb(Palette.spread(number >>> 11 & 0x1F, 0x1F), Palette.spread(number >>> 5 & 0x3F, 0x3F),
                Palette.spread(number & 0x1F, 0x1F));
    }
}
