package cl.almejo.vsim.ui.pixels;

import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.ui.i18n.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/** The palettes a pixel screen offers for each number of bits, and what each is called there (spec §3.2). */
class PixelScreenPalettesTest {

    @AfterEach
    void restoreSpanish() {
        Messages.initialize(Messages.SPANISH);
    }

    @Test
    void eachNumberOfBitsOffersItsPalettesInTheSpecsOrderAndAlwaysTheOwnUpToFourBits() {
        assertThat(PixelScreenPalettes.offered(1)).containsExactly("greys", "greens", "own");
        assertThat(PixelScreenPalettes.offered(2)).containsExactly("greens", "greys", "own");
        assertThat(PixelScreenPalettes.offered(4)).containsExactly("colors", "greys", "own");
        assertThat(PixelScreenPalettes.offered(8)).containsExactly("colors", "greys");
        assertThat(PixelScreenPalettes.offered(16)).containsExactly("greys");
    }

    @Test
    void everyOfferedPaletteIsOneTheScreenAccepts() {
        for (int bits : List.of(1, 2, 4, 8)) {
            for (String palette : PixelScreenPalettes.offered(bits)) {
                assertThat(PixelScreenTypes.format(java.util.Map.of(PixelScreenTypes.BITS, String.valueOf(bits),
                        PixelScreenTypes.PALETTE, palette, PixelScreenTypes.OWN_PALETTE,
                        cl.almejo.vsim.core.pixels.OwnPalette.DEFAULT)).bits()).isEqualTo(bits);
            }
        }
    }

    @Test
    void theNamesFollowTheBitsInSpanish() {
        assertThat(PixelScreenPalettes.name("greys", 1)).isEqualTo("Negro y blanco");
        assertThat(PixelScreenPalettes.name("greens", 1)).isEqualTo("Verde");
        assertThat(PixelScreenPalettes.name("greens", 2)).isEqualTo("Verde clásico");
        assertThat(PixelScreenPalettes.name("greys", 2)).isEqualTo("Grises");
        assertThat(PixelScreenPalettes.name("colors", 4)).isEqualTo("16 colores");
        assertThat(PixelScreenPalettes.name("greys", 4)).isEqualTo("Grises");
        assertThat(PixelScreenPalettes.name("colors", 8)).isEqualTo("256 colores");
        assertThat(PixelScreenPalettes.name("greys", 8)).isEqualTo("Grises");
        assertThat(PixelScreenPalettes.name("own", 2)).isEqualTo("Paleta propia");
    }

    @Test
    void theNamesFollowTheBitsInEnglish() {
        Messages.initialize(Locale.ENGLISH);

        assertThat(PixelScreenPalettes.name("greys", 1)).isEqualTo("Black and white");
        assertThat(PixelScreenPalettes.name("greens", 1)).isEqualTo("Green");
        assertThat(PixelScreenPalettes.name("greens", 2)).isEqualTo("Classic green");
        assertThat(PixelScreenPalettes.name("greys", 8)).isEqualTo("Grays");
        assertThat(PixelScreenPalettes.name("colors", 4)).isEqualTo("16 colors");
        assertThat(PixelScreenPalettes.name("colors", 8)).isEqualTo("256 colors");
        assertThat(PixelScreenPalettes.name("own", 4)).isEqualTo("Own palette");
    }

    @Test
    void aPaletteThatStillSuitsIsKeptAndOtherwiseTheFirstOfferedIsTheOneChosen() {
        assertThat(PixelScreenPalettes.suiting("greys", 4)).isEqualTo("greys");
        assertThat(PixelScreenPalettes.suiting("own", 4)).isEqualTo("own");
        assertThat(PixelScreenPalettes.suiting("greens", 4)).isEqualTo("colors");
        assertThat(PixelScreenPalettes.suiting("colors", 2)).isEqualTo("greens");
        assertThat(PixelScreenPalettes.suiting("own", 8)).isEqualTo("colors");
        assertThat(PixelScreenPalettes.suiting("colors", 1)).isEqualTo("greys");
    }

    @Test
    void with16BitsTheNumberIsTheColourSoAnyPaletteIsLeftAlone() {
        assertThat(PixelScreenPalettes.suiting("own", 16)).isEqualTo("own");
        assertThat(PixelScreenPalettes.suiting("greens", 16)).isEqualTo("greens");
    }
}
