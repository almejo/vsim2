package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.ComponentType;
import cl.almejo.vsim.core.component.ComponentTypeRegistry;
import cl.almejo.vsim.core.component.VisibleState;
import cl.almejo.vsim.core.component.standard.StandardComponentTypes;
import cl.almejo.vsim.ui.UiTestSupport;
import cl.almejo.vsim.ui.theme.ReadableColors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;

import static cl.almejo.vsim.ui.paint.PainterSupport.UNIT;
import static org.assertj.core.api.Assertions.assertThat;

class ComponentIconTest {

    /** The parts too big to be recognised when their whole drawing is shrunk to an icon. */
    private static final List<String> BIG_PARTS = List.of(StandardComponentTypes.CPU_6502,
            StandardComponentTypes.RISCV_CORE,
            StandardComponentTypes.GAME_BOY_CORE,
            StandardComponentTypes.GAME_BOY_VIDEO, StandardComponentTypes.GAME_BOY_SYSTEM,
            StandardComponentTypes.GAME_BOY_SOUND, StandardComponentTypes.GAME_BOY_CARTRIDGE,
            StandardComponentTypes.GAME_PAD, StandardComponentTypes.DMG_CPU);
    private static final int PALETTE_SIZE = 24;
    private static final double ICON_PADDING = 3;
    /** WCAG's minimum contrast for a graphical object (1.4.11). */
    private static final double MINIMUM_CONTRAST = 3;
    /** The share of an icon that stands out in the light and dark schemes: its outline and its sign. */
    private static final double RECOGNISABLE_INK = 0.15;
    /** The same in any scheme: some («Pastel») have pale outlines on purpose, so only the sign counts. */
    private static final double READABLE_SIGN = 0.06;
    /** The same at the smallest size, where the sign's letters are only as solid as each system's font makes them. */
    private static final double READABLE_SMALL_SIGN = 0.03;
    private static final int SMALLEST_SIZE = 16;

    private final ComponentTypeRegistry registry = StandardComponentTypes.registry();
    private final PainterRegistry painters = PainterRegistry.standard();

    @ParameterizedTest
    @ValueSource(ints = {16, 24, 48})
    void aBigPartsIconHasPlentyOfInkThatStandsOutInEveryScheme(int size) {
        for (String schemeId : ColorSchemes.ids()) {
            ColorScheme scheme = ColorSchemes.byId(schemeId).orElseThrow();
            double enough = List.of(ColorSchemes.LIGHT, ColorSchemes.DARK).contains(scheme) ? RECOGNISABLE_INK
                    : readableSign(size);
            for (String part : BIG_PARTS) {
                assertThat(inkShare(image(part, scheme, size), scheme.componentFill()))
                        .as("%s at %d px in %s", part, size, schemeId).isGreaterThan(enough);
            }
        }
    }

    private static double readableSign(int size) {
        return size == SMALLEST_SIZE ? READABLE_SMALL_SIGN : READABLE_SIGN;
    }

    /** In a scheme with pale outlines only the sign has ink, so an icon that lost it does not pass for a good one. */
    @ParameterizedTest
    @ValueSource(ints = {16, 24, 48})
    void aChipWithoutItsSignIsNotReadableInAPaleScheme(int size) {
        ColorScheme pastel = ColorSchemes.byId("pastel").orElseThrow();
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.scale(size / IconDrawing.SIZE, size / IconDrawing.SIZE);
        ChipIcon.with((signGraphics, scheme) -> { }).paint(graphics, pastel);
        graphics.dispose();

        assertThat(inkShare(image, pastel.componentFill())).isLessThan(readableSign(size));
    }

    @ParameterizedTest
    @ValueSource(ints = {16, 24})
    void noTwoBigPartsHaveTheSameIcon(int size) {
        for (String part : BIG_PARTS) {
            for (String other : BIG_PARTS) {
                if (!part.equals(other)) {
                    assertThat(differentPixels(image(part, ColorScheme.LIGHT, size),
                            image(other, ColorScheme.LIGHT, size))).as("%s and %s", part, other)
                            .isGreaterThan(size * size / 10);
                }
            }
        }
    }

    @Test
    void everyOtherPartsIconIsStillItsOwnPainter() {
        for (ComponentType type : registry.all()) {
            if (!BIG_PARTS.contains(type.id())) {
                assertThat(differentPixels(image(type.id(), ColorSchemes.DARK, PALETTE_SIZE),
                        shrunkPainter(type, ColorSchemes.DARK))).as(type.id()).isZero();
            }
        }
    }

    @Test
    void anIconGrowsWithTheInterfaceSizeAndStaysInsideItsSquare() throws Exception {
        ComponentIcon icon = icon(StandardComponentTypes.GAME_BOY_CORE, ColorScheme.LIGHT, PALETTE_SIZE);
        assertThat(icon.getIconWidth()).isEqualTo(PALETTE_SIZE);
        UiTestSupport.atDoubleUiScale(() -> {
            assertThat(icon.getIconWidth()).isEqualTo(2 * PALETTE_SIZE);
            assertThat(icon.getIconHeight()).isEqualTo(2 * PALETTE_SIZE);
            BufferedImage image = new BufferedImage(80, 80, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = image.createGraphics();
            icon.paintIcon(null, graphics, 10, 10);
            graphics.dispose();
            int right = 0;
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    if (image.getRGB(x, y) >>> 24 != 0) {
                        assertThat(x).isBetween(10, 57);
                        assertThat(y).isBetween(10, 57);
                        right = Math.max(right, x);
                    }
                }
            }
            assertThat(right).as("it fills the bigger square").isGreaterThan(50);
        });
    }

    @Test
    void theShrunkPainterGrowsWithTheInterfaceSizeAndIsDrawnWhereTheIconGoes() throws Exception {
        ComponentType type = registry.require(StandardComponentTypes.AND);
        int side = 2 * PALETTE_SIZE;
        UiTestSupport.atDoubleUiScale(() -> {
            BufferedImage drawn = new BufferedImage(side + 20, side + 20, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = drawn.createGraphics();
            icon(type.id(), ColorSchemes.DARK, PALETTE_SIZE).paintIcon(null, graphics, 10, 10);
            graphics.dispose();
            assertThat(differentPixels(drawn.getSubimage(10, 10, side, side),
                    shrunkPainter(type, ColorSchemes.DARK, side))).isZero();
        });
    }

    private ComponentIcon icon(String typeId, ColorScheme scheme, int size) {
        return new ComponentIcon(registry.require(typeId), painters.painterFor(typeId), scheme, size);
    }

    private BufferedImage image(String typeId, ColorScheme scheme, int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        icon(typeId, scheme, size).paintIcon(null, graphics, 0, 0);
        graphics.dispose();
        return image;
    }

    /** The whole part drawn by its canvas painter, shrunk to fit the palette's icon. */
    private BufferedImage shrunkPainter(ComponentType type, ColorScheme scheme) {
        return shrunkPainter(type, scheme, PALETTE_SIZE);
    }

    private BufferedImage shrunkPainter(ComponentType type, ColorScheme scheme, int side) {
        BufferedImage image = new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double width = type.size().width() * UNIT + 2 * ICON_PADDING;
        double height = type.size().height() * UNIT + 2 * ICON_PADDING;
        double scale = Math.min(side / width, side / height);
        graphics.clipRect(0, 0, side, side);
        graphics.translate((side - width * scale) / 2, (side - height * scale) / 2);
        graphics.scale(scale, scale);
        graphics.translate(ICON_PADDING, ICON_PADDING);
        painters.painterFor(type.id()).paint(graphics, type, type.resolveParameters(Map.of()), VisibleState.NONE,
                scheme);
        graphics.dispose();
        return image;
    }

    /** The share of the square covered by opaque pixels that stand out from {@code body}, the part's fill. */
    private static double inkShare(BufferedImage image, Color body) {
        int ink = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                Color pixel = new Color(image.getRGB(x, y), true);
                if (pixel.getAlpha() > 128 && ReadableColors.contrast(pixel, body) >= MINIMUM_CONTRAST) {
                    ink++;
                }
            }
        }
        return (double) ink / (image.getWidth() * image.getHeight());
    }

    private static int differentPixels(BufferedImage one, BufferedImage other) {
        int different = 0;
        for (int y = 0; y < one.getHeight(); y++) {
            for (int x = 0; x < one.getWidth(); x++) {
                if (one.getRGB(x, y) != other.getRGB(x, y)) {
                    different++;
                }
            }
        }
        return different;
    }
}
