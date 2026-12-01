package cl.almejo.vsim.core.machine;

import cl.almejo.vsim.core.component.standard.ConstantValue;

import java.util.Locale;
import java.util.OptionalLong;

/**
 * A bus value as the test table of «Modo prueba» reads and writes it: what a «Constante» or a bus input pin takes
 * ({@link ConstantValue#bitsOf(String, int)}: {@code 0x1F}, {@code 0b101}, {@code 0o17}, decimal, {@code _}
 * separators), plus {@code 1F h} for hex, and never a negative number (a test's bus is unsigned). Pure text, no
 * machine in it.
 */
public final class BusText {

    private static final int BITS_PER_HEX_DIGIT = 4;
    private static final int MAXIMUM_WIDTH = 62;
    private static final String HEX_SUFFIX = "h";
    private static final String HEX_PREFIX = "0x";

    private BusText() {
    }

    /**
     * The value {@code text} writes when it fits in {@code width} bits; empty for a text that is no number, a negative
     * one or one too big.
     */
    public static OptionalLong parse(String text, int width) {
        String typed = text.strip();
        if (typed.startsWith("-") || width < 1 || width > MAXIMUM_WIDTH) {
            return OptionalLong.empty();
        }
        String lower = typed.toLowerCase(Locale.ROOT);
        if (lower.endsWith(HEX_SUFFIX) && !lower.startsWith(HEX_PREFIX)) {
            typed = HEX_PREFIX + typed.substring(0, typed.length() - HEX_SUFFIX.length()).strip();
        }
        return ConstantValue.bitsOf(typed, width);
    }

    /** {@code value} as hex with the digits a bus of {@code width} bits needs: {@code 0x1F}. */
    public static String format(long value, int width) {
        int digits = (width + BITS_PER_HEX_DIGIT - 1) / BITS_PER_HEX_DIGIT;
        return "0x" + String.format(Locale.ROOT, "%0" + digits + "X", value);
    }
}
