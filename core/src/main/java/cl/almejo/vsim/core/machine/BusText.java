package cl.almejo.vsim.core.machine;

import java.util.Locale;
import java.util.OptionalLong;

/**
 * A bus value as the test table of «Modo prueba» reads and writes it: {@code 0x1F} or {@code 1F h} for hex,
 * {@code 0b101} for binary, plain digits for decimal. Pure text, no machine in it.
 */
public final class BusText {

    private static final int BITS_PER_HEX_DIGIT = 4;
    private static final int HEX = 16;
    private static final int BINARY = 2;
    private static final int DECIMAL = 10;
    private static final int MAXIMUM_WIDTH = 62;

    private BusText() {
    }

    /**
     * The value {@code text} writes when it fits in {@code width} bits; empty for a text that is no number, a negative
     * one or one too big.
     */
    public static OptionalLong parse(String text, int width) {
        String typed = text.strip().toLowerCase(Locale.ROOT);
        int radix = DECIMAL;
        if (typed.startsWith("0x")) {
            radix = HEX;
            typed = typed.substring(2);
        } else if (typed.startsWith("0b")) {
            radix = BINARY;
            typed = typed.substring(2);
        } else if (typed.endsWith("h")) {
            radix = HEX;
            typed = typed.substring(0, typed.length() - 1).strip();
        }
        if (typed.isEmpty() || width < 1 || width > MAXIMUM_WIDTH || !digits(typed, radix)) {
            return OptionalLong.empty();
        }
        try {
            long value = Long.parseLong(typed, radix);
            return value < (1L << width) ? OptionalLong.of(value) : OptionalLong.empty();
        } catch (NumberFormatException tooBig) {
            return OptionalLong.empty();
        }
    }

    private static boolean digits(String typed, int radix) {
        return typed.chars().allMatch(character -> Character.digit(character, radix) >= 0);
    }

    /** {@code value} as hex with the digits a bus of {@code width} bits needs: {@code 0x1F}. */
    public static String format(long value, int width) {
        int digits = (width + BITS_PER_HEX_DIGIT - 1) / BITS_PER_HEX_DIGIT;
        return "0x" + String.format(Locale.ROOT, "%0" + digits + "X", value);
    }
}
