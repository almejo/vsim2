package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.geometry.Orientation;
import cl.almejo.vsim.core.geometry.Rotation;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import static org.assertj.core.api.Assertions.assertThat;

class PainterSupportTest {

    private static final int SIZE = 60;
    private static final double CENTER = 30;

    private static BufferedImage renderText(int quarterTurns) {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.BLACK);
        graphics.fillRect(0, 0, SIZE, SIZE);
        graphics.rotate(quarterTurns * Math.PI / 2, CENTER, CENTER);
        // an asymmetric glyph makes mirroring and rotation visible
        PainterSupport.centeredText(graphics, "F", CENTER, CENTER, 24f, Color.WHITE);
        graphics.dispose();
        return image;
    }

    private static void assertSameImage(BufferedImage actual, BufferedImage expected) {
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                assertThat(actual.getRGB(x, y)).as("pixel %d,%d", x, y).isEqualTo(expected.getRGB(x, y));
            }
        }
    }

    @Test
    void textReadsUprightInEveryRotation() {
        BufferedImage upright = renderText(0);
        for (int quarterTurns = 1; quarterTurns < 4; quarterTurns++) {
            assertSameImage(renderText(quarterTurns), upright);
        }
    }

    @Test
    void leftAlignedTextGrowsToTheRightOfItsAnchorOnScreenInEveryRotation() {
        for (int quarterTurns = 0; quarterTurns < 4; quarterTurns++) {
            BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = image.createGraphics();
            graphics.setColor(Color.BLACK);
            graphics.fillRect(0, 0, SIZE, SIZE);
            graphics.rotate(quarterTurns * Math.PI / 2, CENTER, CENTER);
            PainterSupport.uprightText(graphics, "FF", CENTER, CENTER, 16f, Color.WHITE, PainterSupport.ALIGN_LEFT);
            graphics.dispose();
            int written = 0;
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    if (image.getRGB(x, y) != Color.BLACK.getRGB()) {
                        written++;
                        assertThat(x).as("quarter turns %d, pixel %d,%d", quarterTurns, x, y)
                                .isGreaterThanOrEqualTo((int) CENTER - 1);
                    }
                }
            }
            assertThat(written).as("quarter turns %d", quarterTurns).isGreaterThan(10);
        }
    }

    /** {@code graphics} turned and mirrored as {@code orientation} about the image's centre. */
    private static void orient(Graphics2D graphics, Orientation orientation) {
        graphics.translate(CENTER, CENTER);
        graphics.transform(PartTransform.oriented(orientation, 0));
        graphics.translate(-CENTER, -CENTER);
    }

    private static BufferedImage renderText(Orientation orientation, String text, double alignment) {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.BLACK);
        graphics.fillRect(0, 0, SIZE, SIZE);
        orient(graphics, orientation);
        PainterSupport.uprightText(graphics, text, CENTER, CENTER, 16f, Color.WHITE, alignment);
        graphics.dispose();
        return image;
    }

    @Test
    void textReadsUprightInEveryOrientationMirrorIncluded() {
        BufferedImage upright = renderText(Orientation.UPRIGHT, "F", PainterSupport.ALIGN_CENTER);
        for (Orientation orientation : Orientation.all()) {
            assertSameImage(renderText(orientation, "F", PainterSupport.ALIGN_CENTER), upright);
        }
    }

    @Test
    void onAMirroredPartALeftAlignedTextGrowsToTheLeftOfItsAnchorLikeItsOwnXAxisDoesUpright() {
        for (Orientation orientation : Orientation.all()) {
            if (!orientation.mirrored()) {
                continue;
            }
            BufferedImage image = renderText(orientation, "FF", PainterSupport.ALIGN_LEFT);
            int written = 0;
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    if (image.getRGB(x, y) != Color.BLACK.getRGB()) {
                        written++;
                        assertThat(x).as("%s, pixel %d,%d", orientation, x, y).isLessThanOrEqualTo((int) CENTER + 1);
                    }
                }
            }
            assertThat(written).as("%s", orientation).isGreaterThan(10);
        }
    }

    @Test
    void alongLocalXSwapsOnlyUpsideDownBecauseTheHelpersSwapForTheMirror() {
        for (Orientation orientation : Orientation.all()) {
            Graphics2D graphics = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
            orient(graphics, orientation);
            double expected = orientation.rotation() == Rotation.R180 ? PainterSupport.ALIGN_RIGHT
                    : PainterSupport.ALIGN_LEFT;
            assertThat(PainterSupport.alongLocalX(graphics, PainterSupport.ALIGN_LEFT)).as("%s", orientation)
                    .isEqualTo(expected);
            assertThat(PainterSupport.screenOrientation(graphics)).isEqualTo(orientation);
            graphics.dispose();
        }
    }

    private static FontMetrics metrics() {
        Graphics2D graphics = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
        FontMetrics metrics = graphics.getFontMetrics(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        graphics.dispose();
        return metrics;
    }

    @Test
    void aTextThatFitsIsNotCut() {
        assertThat(PainterSupport.ellipsized("ALU", metrics(), 200)).isEqualTo("ALU");
    }

    @Test
    void aLongTextIsCutWithAnEllipsisToTheRoom() {
        FontMetrics metrics = metrics();

        String cut = PainterSupport.ellipsized("Búsqueda y decodificación de instrucciones", metrics, 80);

        assertThat(cut).startsWith("Bú").endsWith("…");
        assertThat(FallbackText.stringWidth(metrics, cut)).isLessThanOrEqualTo(80);
    }

    @Test
    void aCutNeverSplitsASurrogatePairWhateverTheRoom() {
        String emoji = "\uD83D\uDE00";
        FontMetrics metrics = metrics();

        for (int room = 1; room <= 120; room++) {
            String cut = PainterSupport.ellipsized(emoji.repeat(12), metrics, room);

            String withoutEllipsis = cut.substring(0, cut.length() - 1);
            assertThat(withoutEllipsis.replace(emoji, "")).as("room %d", room).isEmpty();
        }
    }

    @Test
    void whenNotEvenOneCharacterFitsOnlyTheEllipsisRemains() {
        assertThat(PainterSupport.ellipsized("Banco", metrics(), 1)).isEqualTo("…");
    }

    @Test
    void withAlphaKeepsTheColourAndSetsTheOpacity() {
        assertThat(PainterSupport.withAlpha(new Color(10, 20, 30), 99)).isEqualTo(new Color(10, 20, 30, 99));
    }
}
