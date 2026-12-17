package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.pixels.PixelFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.image.BufferedImage;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The picture of a pixel screen: each number in its colour, only the rows that changed converted again, and the one
 * fitted to the device averaged, never with a pixel left out, with a hole where a pixel is unknown.
 */
class PixelScreenRasterTest {

    private static final int OPAQUE = 0xFF000000;
    private static final int BLACK = OPAQUE;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int HOLE = 0;

    private final PixelScreenRaster raster = new PixelScreenRaster();

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 4, 8, 16})
    void eachNumberHasTheColourOfItsFormat(int bits) {
        PixelScreens screen = PixelScreens.of(16, 8, bits, 2);
        int last = (1 << bits) - 1;
        screen.write(0, 0, last).write(15, 7, last / 2).write(3, 4, last / 3);
        BufferedImage picture = raster.picture(screen.state(), screen.format());
        assertThat(picture.getRGB(0, 0)).isEqualTo(OPAQUE | screen.format().colorOf(last));
        assertThat(picture.getRGB(15, 7)).isEqualTo(OPAQUE | screen.format().colorOf(last / 2));
        assertThat(picture.getRGB(3, 4)).isEqualTo(OPAQUE | screen.format().colorOf(last / 3));
        assertThat(picture.getRGB(1, 1)).isEqualTo(OPAQUE | screen.format().colorOf(0));
    }

    @Test
    void twoWritesConvertOnlyTheirRows() {
        PixelScreens screen = PixelScreens.of(160, 144, 2, 4).fillFrom(0);
        raster.fitted(screen.state(), screen.format(), 320, 288);
        assertThat(raster.convertedRows()).isEqualTo(144);
        assertThat(raster.fittedRows()).isEqualTo(288);
        screen.write(3, 10, 3).write(9, 10, 0).write(150, 77, 2);
        BufferedImage fitted = raster.fitted(screen.state(), screen.format(), 320, 288);
        assertThat(raster.convertedRows()).isEqualTo(144 + 2);
        assertThat(raster.fittedRows()).as("two device rows each").isEqualTo(288 + 4);
        assertThat(fitted.getRGB(301, 155)).isEqualTo(OPAQUE | screen.format().colorOf(2));
        raster.fitted(screen.state(), screen.format(), 320, 288);
        assertThat(raster.convertedRows()).as("nothing new").isEqualTo(146);
        assertThat(raster.fittedRows()).isEqualTo(292);
    }

    @Test
    void anOlderImageComesBackRowByRow() {
        PixelScreens screen = PixelScreens.of(16, 16, 1, 2);
        var before = screen.state();
        var after = screen.write(5, 5, 1).state();
        raster.picture(after, screen.format());
        assertThat(raster.picture(before, screen.format()).getRGB(5, 5)).isEqualTo(BLACK);
        assertThat(raster.convertedRows()).isEqualTo(17);
    }

    @Test
    void anotherPaletteConvertsTheWholeImage() {
        PixelScreens screen = PixelScreens.of(16, 16, 2, 2).write(2, 2, 3);
        raster.fitted(screen.state(), screen.format(), 16, 16);
        PixelFormat greens = PixelScreens.of(16, 16, 2, 2, PixelScreenTypes.PALETTE, PixelScreenTypes.PALETTE_GREENS)
                .format();
        BufferedImage fitted = raster.fitted(screen.state(), greens, 16, 16);
        assertThat(fitted.getRGB(2, 2)).isEqualTo(OPAQUE | greens.colorOf(3));
        assertThat(fitted.getRGB(9, 9)).isEqualTo(OPAQUE | greens.colorOf(0));
    }

    @Test
    void anotherSizeStartsOver() {
        raster.picture(PixelScreens.of(16, 16, 1, 2).state(), PixelScreens.of(16, 16, 1, 2).format());
        PixelScreens wide = PixelScreens.of(40, 8, 1, 2).write(39, 7, 1);
        BufferedImage picture = raster.picture(wide.state(), wide.format());
        assertThat(picture.getWidth()).isEqualTo(40);
        assertThat(picture.getRGB(39, 7)).isEqualTo(WHITE);
    }

    @Test
    void reducedItIsAveragedAndNoPixelIsLeftOut() {
        PixelScreens screen = PixelScreens.of(16, 16, 1, 2);
        for (int row = 0; row < 16; row++) {
            for (int column = row % 2; column < 16; column += 2) {
                screen.write(column, row, 1);
            }
        }
        screen.write(8, 8, 0).write(9, 9, 0).write(8, 9, 0).write(9, 8, 0);
        BufferedImage half = raster.fitted(screen.state(), screen.format(), 8, 8);
        assertThat(half.getRGB(0, 0) & 0xFF).as("a checkerboard is grey").isBetween(126, 129);
        assertThat(half.getRGB(4, 4)).isEqualTo(BLACK);
    }

    @Test
    void enlargedByAWholeNumberEveryPixelIsASharpSquareOfTheSameSize() {
        PixelScreens screen = PixelScreens.of(8, 8, 1, 2).write(3, 2, 1);
        BufferedImage threefold = raster.fitted(screen.state(), screen.format(), 24, 24);
        for (int y = 0; y < 24; y++) {
            for (int x = 0; x < 24; x++) {
                boolean inside = x / 3 == 3 && y / 3 == 2;
                assertThat(threefold.getRGB(x, y)).as("%d, %d", x, y).isEqualTo(inside ? WHITE : BLACK);
            }
        }
    }

    @Test
    void enlargedByOneAndAHalfEveryPixelWeighsTheSame() {
        PixelScreens screen = PixelScreens.of(8, 8, 1, 2);
        for (int column = 0; column < 8; column++) {
            screen.write(column, column, 1);
        }
        BufferedImage fitted = raster.fitted(screen.state(), screen.format(), 12, 12);
        for (int pair = 0; pair < 4; pair++) {
            // pixels 2n and 2n+1 share device columns 3n, 3n+1 and 3n+2: whole, half and half, whole
            assertThat(fitted.getRGB(3 * pair, 3 * pair)).isEqualTo(WHITE);
            assertThat(fitted.getRGB(3 * pair + 2, 3 * pair + 2)).isEqualTo(WHITE);
            assertThat(fitted.getRGB(3 * pair + 1, 3 * pair) & 0xFF).isBetween(126, 129);
        }
    }

    @Test
    void anUnknownPixelIsAHoleLargeEnoughToShowAHatch() {
        PixelScreens screen = PixelScreens.of(160, 144, 2, 4).writeUnknown(80, 72);
        assertThat(raster.picture(screen.state(), screen.format()).getRGB(80, 72)).isEqualTo(HOLE);
        BufferedImage reduced = raster.fitted(screen.state(), screen.format(), 80, 72);
        assertThat(PainterTesting.pixelsOf(reduced, HOLE)).isEqualTo(16);
        screen.write(80, 72, 3);
        assertThat(PainterTesting.pixelsOf(raster.fitted(screen.state(), screen.format(), 80, 72), HOLE))
                .as("written again").isZero();
    }
}
