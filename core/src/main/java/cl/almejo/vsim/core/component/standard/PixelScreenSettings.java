package cl.almejo.vsim.core.component.standard;

/**
 * What decides how a «Pantalla de píxeles» is written.
 *
 * @param pixelsPerWrite 1 «por coordenadas», whatever «Píxeles por escritura» keeps for when it goes back in order
 */
record PixelScreenSettings(int width, int height, int bits, int pixelsPerWrite, boolean byCoordinates) {

    /** Whether an image drawn with {@code other} is still good with these: the pixels per write do not matter. */
    boolean keepsTheImageOf(PixelScreenSettings other) {
        return width == other.width && height == other.height && bits == other.bits
                && byCoordinates == other.byCoordinates;
    }
}
