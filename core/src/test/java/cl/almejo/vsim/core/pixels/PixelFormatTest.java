package cl.almejo.vsim.core.pixels;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The colour of each number in every palette (spec §3.2). */
class PixelFormatTest {

    private static int brightness(int color) {
        return (color >> 16 & 0xFF) + (color >> 8 & 0xFF) + (color & 0xFF);
    }

    @Test
    void greysGoFromBlackToWhiteWithEveryNumberOfBits() {
        for (int bits : List.of(1, 2, 4, 8)) {
            PixelFormat format = new PixelFormat(bits, Palette.greys(bits));
            assertThat(format.colorOf(0)).isEqualTo(0x000000);
            assertThat(format.colorOf((1 << bits) - 1)).isEqualTo(0xFFFFFF);
        }
        assertThat(new PixelFormat(2, Palette.greys(2)).colorOf(1)).isEqualTo(0x555555);
    }

    @Test
    void inTheGreensZeroIsTheLightestAndInTheOthersTheDarkest() {
        for (int bits : List.of(1, 2)) {
            PixelFormat greens = new PixelFormat(bits, Palette.greens(bits));
            for (int number = 1; number < 1 << bits; number++) {
                assertThat(brightness(greens.colorOf(number))).isLessThan(brightness(greens.colorOf(number - 1)));
            }
        }
        for (PixelFormat format : List.of(new PixelFormat(4, Palette.colors(4)), new PixelFormat(8, Palette.colors(8)),
                new PixelFormat(16, Palette.DIRECT))) {
            assertThat(format.colorOf(0)).isZero();
            assertThat(format.colorOf((1 << format.bits()) - 1)).isEqualTo(0xFFFFFF);
        }
    }

    @Test
    void eightBitsAreThreeOfRedThreeOfGreenAndTwoOfBlue() {
        PixelFormat format = new PixelFormat(8, Palette.colors(8));
        assertThat(format.colorOf(0b111_000_00)).isEqualTo(0xFF0000);
        assertThat(format.colorOf(0b000_111_00)).isEqualTo(0x00FF00);
        assertThat(format.colorOf(0b000_000_11)).isEqualTo(0x0000FF);
        assertThat(format.colorOf(0b001_000_00)).isEqualTo(0x240000);
    }

    @Test
    void sixteenBitsAreFiveOfRedSixOfGreenAndFiveOfBlue() {
        PixelFormat format = new PixelFormat(16, Palette.DIRECT);
        assertThat(format.colorOf(0xF800)).isEqualTo(0xFF0000);
        assertThat(format.colorOf(0x07E0)).isEqualTo(0x00FF00);
        assertThat(format.colorOf(0x001F)).isEqualTo(0x0000FF);
    }

    @Test
    void anOwnPaletteGivesItsFirstColoursAndKeepsTheRest() {
        String text = OwnPalette.normalize("#102030, a0B0c0,#000001,#000002,#000003");

        PixelFormat four = new PixelFormat(2, Palette.own(2, text));
        PixelFormat two = new PixelFormat(1, Palette.own(1, text));

        assertThat(text).startsWith("#102030,#A0B0C0,#000001,#000002,#000003,");
        assertThat(OwnPalette.colors(text)).as("the colours nobody gave are the default's").hasSize(16)
                .endsWith(OwnPalette.colors(OwnPalette.DEFAULT).subList(5, 16).toArray(Integer[]::new));
        assertThat(four.colorOf(3)).isEqualTo(0x000002);
        assertThat(two.colorOf(0)).isEqualTo(0x102030);
        assertThat(two.colorOf(1)).isEqualTo(0xA0B0C0);
    }

    @Test
    void anOwnPaletteThatCannotBeReadIsRefused() {
        for (String text : List.of("", "red", "#12345", "#1234567", "#000000,,#FFFFFF", "#-12345",
                "#000000,".repeat(16) + "#000000")) {
            assertThatThrownBy(() -> OwnPalette.normalize(text)).as(text)
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("#RRGGBB");
        }
    }

    @Test
    void aPaletteNeedsAColourForEveryNumber() {
        assertThatThrownBy(() -> new PixelFormat(4, Palette.greys(2))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PixelFormat(3, Palette.greys(4))).isInstanceOf(IllegalArgumentException.class);
    }
}
