package cl.almejo.vsim.ui.pixels;

import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.pixels.PixelFormat;
import cl.almejo.vsim.ui.i18n.Messages;

/**
 * What the palettes a pixel screen offers for its bits ({@link PixelScreenTypes#palettesFor}) are called there, and
 * which one follows a change of bits (spec §3.2): the same palette is «Negro y blanco» with 1 bit and «Grises» with
 * 2, 4 or 8. With 16 bits the number is the colour itself.
 */
public final class PixelScreenPalettes {

    private PixelScreenPalettes() {
    }

    /** What {@code palette} is called with {@code bits}: the name for those bits when there is one. */
    public static String name(String palette, int bits) {
        return Messages.find("choice.palette." + palette + "." + bits)
                .orElseGet(() -> Messages.choiceName(PixelScreenTypes.PALETTE, palette));
    }

    /**
     * The palette to use with {@code bits} when {@code palette} was the one: itself if it goes with them (any does with
     * 16 bits, where none counts), else the first offered.
     */
    public static String suiting(String palette, int bits) {
        if (bits == PixelFormat.DIRECT_BITS || PixelScreenTypes.palettesFor(bits).contains(palette)) {
            return palette;
        }
        return PixelScreenTypes.palettesFor(bits).getFirst();
    }
}
