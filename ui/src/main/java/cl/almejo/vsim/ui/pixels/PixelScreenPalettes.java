package cl.almejo.vsim.ui.pixels;

import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.pixels.PixelFormat;
import cl.almejo.vsim.ui.i18n.Messages;

import java.util.List;

/**
 * Which palettes a pixel screen offers for each number of bits and what each is called there (spec §3.2): the same
 * palette is «Negro y blanco» with 1 bit and «Grises» with 2, 4 or 8. With 16 bits the number is the colour itself.
 */
public final class PixelScreenPalettes {

    private PixelScreenPalettes() {
    }

    /** The palettes that go with {@code bits}, in the order the list shows them; the first is the one chosen for it. */
    public static List<String> offered(int bits) {
        return switch (bits) {
            case 1 -> List.of(PixelScreenTypes.PALETTE_GREYS, PixelScreenTypes.PALETTE_GREENS,
                    PixelScreenTypes.PALETTE_OWN);
            case 2 -> List.of(PixelScreenTypes.PALETTE_GREENS, PixelScreenTypes.PALETTE_GREYS,
                    PixelScreenTypes.PALETTE_OWN);
            case 4 -> List.of(PixelScreenTypes.PALETTE_COLORS, PixelScreenTypes.PALETTE_GREYS,
                    PixelScreenTypes.PALETTE_OWN);
            case 8 -> List.of(PixelScreenTypes.PALETTE_COLORS, PixelScreenTypes.PALETTE_GREYS);
            default -> List.of(PixelScreenTypes.PALETTE_GREYS);
        };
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
        if (bits == PixelFormat.DIRECT_BITS || offered(bits).contains(palette)) {
            return palette;
        }
        return offered(bits).getFirst();
    }
}
