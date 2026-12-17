package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.VisibleState.PixelScreenState;
import cl.almejo.vsim.core.component.standard.PixelScreenTypes;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.core.pixels.OutOfRange;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** What the pixel screen looks like at each zoom, theme and state. */
class PixelScreenPainterTest {

    private static final int WHITE = 0xFFFFFFFF;
    private static final int BLACK = 0xFF000000;
    /** The image's corner inside the part, in its pixels. */
    private static final int CORNER = 8;

    private final PixelScreenPainter painter = (PixelScreenPainter) PainterRegistry.standard()
            .painterFor(StandardComponentTypes.PIXEL_SCREEN);

    private BufferedImage painted(PixelScreens screen, VisibleState state, ColorScheme scheme, double zoom,
                                  PixelScreenRaster raster) {
        BufferedImage image = new BufferedImage((int) Math.ceil(screen.type().size().width() * 8 * zoom),
                (int) Math.ceil(screen.type().size().height() * 8 * zoom), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.scale(zoom, zoom);
        painter.paintLive(graphics, screen.type(), screen.parameters(), state, scheme, raster);
        graphics.dispose();
        return image;
    }

    private BufferedImage painted(PixelScreens screen, PixelScreenState state, ColorScheme scheme, double zoom) {
        return painted(screen, state, scheme, zoom, new PixelScreenRaster());
    }

    /** The colours of {@code side} × {@code side} device pixels from a pixel's corner. */
    private static Set<Integer> colours(BufferedImage image, int left, int top, int width, int height) {
        Set<Integer> found = new HashSet<>();
        for (int y = top; y < top + height; y++) {
            for (int x = left; x < left + width; x++) {
                found.add(image.getRGB(x, y));
            }
        }
        return found;
    }

    @ParameterizedTest
    @ValueSource(doubles = {1, 2, 4})
    void enlargedItsPixelsHaveSharpEdges(double zoom) {
        PixelScreens screen = PixelScreens.of(32, 32, 1, 4);
        for (int column = 0; column < 32; column += 2) {
            for (int row = 0; row < 32; row++) {
                screen.write(column, row, 1);
            }
        }
        BufferedImage image = painted(screen, screen.state(), ColorScheme.LIGHT, zoom);
        int side = (int) (2 * zoom);
        int corner = (int) (CORNER * zoom);
        for (int column = 4; column < 28; column++) {
            assertThat(colours(image, corner + column * side, corner + 4 * side, side, side)).as("column %d", column)
                    .containsExactly(column % 2 == 0 ? WHITE : BLACK);
        }
    }

    @Test
    void theColoursOfTheImageDoNotFollowTheTheme() {
        PixelScreens screen = PixelScreens.of(32, 32, 4, 2, PixelScreenTypes.PALETTE,
                PixelScreenTypes.PALETTE_COLORS).fillFrom(0);
        BufferedImage light = painted(screen, screen.state(), ColorScheme.LIGHT, 1);
        BufferedImage dark = painted(screen, screen.state(), ColorSchemes.DARK, 1);
        int inside = 120;
        assertThat(PainterTesting.differentPixels(light.getSubimage(CORNER + 2, CORNER + 2, inside, inside),
                dark.getSubimage(CORNER + 2, CORNER + 2, inside, inside))).isZero();
        assertThat(PainterTesting.differentPixels(light, dark)).as("its body does").isGreaterThan(100);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.25, 0.5, 0.75, 1, 2})
    void anUnknownPixelIsHatchedInTheColoursOfNowAtAnyZoom(double zoom) {
        PixelScreens screen = PixelScreens.of(160, 144, 2, 4).writeUnknown(40, 40);
        PixelScreenRaster raster = new PixelScreenRaster();
        for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorSchemes.DARK, ColorScheme.LIGHT)) {
            BufferedImage image = painted(screen, screen.state(0, 0, OutOfRange.NONE), scheme, zoom, raster);
            int middle = (int) ((CORNER + 40.5 * 2) * zoom);
            Set<Integer> found = colours(image, middle - 2, middle - 2, 4, 4);
            assertThat(found).as("both tones of the hatch at %s", zoom)
                    .contains(scheme.wireUnknown().getRGB(), scheme.background().getRGB());
        }
        assertThat(raster.convertedRows()).as("a theme change converts nothing").isEqualTo(144);
    }

    @Test
    void theCursorIsALineAsLongAsTheWriteOnlyWhenAskedFor() {
        PixelScreens screen = PixelScreens.of(64, 32, 1, 2, PixelScreenTypes.PIXELS_PER_WRITE, "8",
                PixelScreenTypes.SHOW_CURSOR, true);
        PixelScreens plain = PixelScreens.of(64, 32, 1, 2, PixelScreenTypes.PIXELS_PER_WRITE, "8");
        PixelScreenState state = screen.state(16, 10, OutOfRange.NONE);
        BufferedImage with = painted(screen, state, ColorScheme.LIGHT, 1);
        BufferedImage without = painted(plain, state, ColorScheme.LIGHT, 1);
        int left = with.getWidth();
        int right = 0;
        for (int x = 0; x < with.getWidth(); x++) {
            if (with.getRGB(x, CORNER + 11 * 4 - 1) != without.getRGB(x, CORNER + 11 * 4 - 1)) {
                left = Math.min(left, x);
                right = Math.max(right, x);
            }
        }
        assertThat(left).isBetween(CORNER + 16 * 4 - 2, CORNER + 16 * 4);
        assertThat(right).isBetween(CORNER + 24 * 4 - 1, CORNER + 24 * 4 + 1);
        assertThat(PainterTesting.differentPixels(painted(screen, screen.state(-1, -1, OutOfRange.NONE),
                ColorScheme.LIGHT, 1), painted(plain, plain.state(), ColorScheme.LIGHT, 1))).as("nowhere").isZero();
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.25, 0.5, 1, 2})
    void pointsOutsideLeaveAMarkThatStaysVisibleZoomedOut(double zoom) {
        PixelScreens screen = PixelScreens.of(160, 144, 2, 4, PixelScreenTypes.INPUT, PixelScreenTypes.COORDINATES);
        for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorSchemes.DARK)) {
            BufferedImage marked = painted(screen, screen.state(-1, -1, new OutOfRange(1, 200, 10)), scheme, zoom);
            BufferedImage clean = painted(screen, screen.state(), scheme, zoom);
            assertThat(PainterTesting.pixelsOf(marked, scheme.warning().getRGB())
                    - PainterTesting.pixelsOf(clean, scheme.warning().getRGB())).as("at %s", zoom).isGreaterThan(20);
        }
    }

    @Test
    void anImageOfAnotherSizeIsNotShown() {
        PixelScreens screen = PixelScreens.of(32, 32, 1, 2);
        PixelScreens older = PixelScreens.of(40, 32, 1, 2);
        for (int column = 0; column < 40; column++) {
            older.write(column, 16, 1);
        }
        BufferedImage image = painted(screen, older.state(), ColorScheme.LIGHT, 1);
        assertThat(colours(image, CORNER + 4, CORNER + 4, 120, 120)).containsExactly(BLACK);
    }

    @Test
    void inBlackAndWhiteNoColourGetsThrough() {
        PixelScreens screen = PixelScreens.of(32, 32, 8, 2, PixelScreenTypes.PALETTE,
                PixelScreenTypes.PALETTE_COLORS).fillFrom(0).writeUnknown(4, 4);
        BufferedImage image = new BufferedImage(160, 160, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        painter.paint(new MonochromeGraphics(graphics), screen.type(), screen.parameters(), screen.state(),
                MonochromeScheme.of(ColorScheme.LIGHT));
        graphics.dispose();
        Set<Integer> greys = colours(image, 0, 0, 160, 160);
        assertThat(greys).hasSizeGreaterThan(20).allSatisfy(rgb -> {
            Color color = new Color(rgb);
            assertThat(color.getRed()).isEqualTo(color.getGreen()).isEqualTo(color.getBlue());
        });
    }

    @ParameterizedTest
    @ValueSource(ints = {24, 32})
    void itsPaletteIconShowsAPictureMadeOfPixels(int size) {
        PixelScreens screen = PixelScreens.of(32, 32, 1, 2);
        for (ColorScheme scheme : List.of(ColorScheme.LIGHT, ColorSchemes.DARK)) {
            BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = image.createGraphics();
            new ComponentIcon(screen.type(), painter, scheme, size).paintIcon(null, graphics, 0, 0);
            graphics.dispose();
            int middle = size / 4;
            BufferedImage centre = image.getSubimage(middle, middle, size / 2, size / 2);
            assertThat(PainterTesting.pixelsOf(centre, BLACK)).isGreaterThan(size / 4);
            assertThat(PainterTesting.pixelsOf(centre, WHITE)).isGreaterThan(size / 4);
        }
    }

    @Test
    void twoViewsOfOneScreenShareItsPicture() {
        assertThat(painter.rasterOf(7)).isNotSameAs(painter.rasterOf(8));
        PixelScreenRaster first = painter.rasterOf(7);
        assertThat(painter.rasterOf(7)).isSameAs(first);
        PixelScreens screen = PixelScreens.of(32, 32, 1, 2);
        painted(screen, screen.state(), ColorScheme.LIGHT, 0.5, first);
        painted(screen, screen.state(), ColorScheme.LIGHT, 0.25, first);
        painted(screen, screen.state(), ColorScheme.LIGHT, 0.5, first);
        assertThat(first.convertedRows()).as("once, at any zoom").isEqualTo(32);
        assertThat(first.fittedRows()).as("once per size").isEqualTo(64 + 32);
    }
}
