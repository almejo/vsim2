package cl.almejo.vsim.ui.paint;

/** A colour as the text {@code #RRGGBB}, the way the user reads it and HTML takes it. */
public final class HexColor {

    private static final int RGB_MASK = 0xFFFFFF;

    private HexColor() {
    }

    /** {@code rgb} ({@code 0xRRGGBB}; any alpha above it is left out). */
    public static String of(int rgb) {
        return String.format("#%06X", rgb & RGB_MASK);
    }
}
