package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState;
import org.junit.jupiter.api.Test;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Propiedades draws what the core and the system hold, the way it draws the video's: their panels only, without the
 * chip around them (no title, no room for the pins' names), so it reads as the chip's contents and not as a copy of
 * the part (the user, 2026-12-22).
 */
class GameBoyInspectorFacesTest {

    /** How close to the image's edges the panels start: a frame's half stroke and a little air, no more. */
    private static final int EDGE = 4;

    private static BufferedImage painted(Dimension size, Consumer<Graphics2D> painting) {
        BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        painting.accept(graphics);
        graphics.dispose();
        return image;
    }

    private static boolean paintedColumn(BufferedImage image, int x) {
        for (int y = 0; y < image.getHeight(); y++) {
            if (image.getRGB(x, y) >>> 24 != 0) {
                return true;
            }
        }
        return false;
    }

    private static boolean paintedRow(BufferedImage image, int y) {
        for (int x = 0; x < image.getWidth(); x++) {
            if (image.getRGB(x, y) >>> 24 != 0) {
                return true;
            }
        }
        return false;
    }

    /** The panels reach the four edges: nothing above them (a title) and no empty band beside them (pin room). */
    private static void assertPanelsFillTheImage(BufferedImage image) {
        int lastRow = image.getHeight() - 1;
        int lastColumn = image.getWidth() - 1;
        assertThat(IntStream.rangeClosed(1, EDGE).anyMatch(y -> paintedRow(image, y))).as("top").isTrue();
        assertThat(IntStream.rangeClosed(lastRow - EDGE, lastRow - 1).anyMatch(y -> paintedRow(image, y)))
                .as("bottom").isTrue();
        assertThat(IntStream.rangeClosed(1, EDGE).anyMatch(x -> paintedColumn(image, x))).as("left").isTrue();
        assertThat(IntStream.rangeClosed(lastColumn - EDGE, lastColumn - 1).anyMatch(x -> paintedColumn(image, x)))
                .as("right").isTrue();
        assertThat(paintedRow(image, 0) || paintedRow(image, lastRow)).as("nothing cut at the top or bottom")
                .isFalse();
        assertThat(paintedColumn(image, 0) || paintedColumn(image, lastColumn)).as("nothing cut at the sides")
                .isFalse();
    }

    @Test
    void theCoresPanelsFillTheInspectorFaceWithoutTitleOrPinRoom() {
        Dimension size = GameBoyCoreInspectorFace.size();

        BufferedImage image = painted(size, graphics ->
                GameBoyCoreInspectorFace.paint(graphics, VisibleState.NONE, ColorScheme.LIGHT));

        assertThat(size.width).isLessThan((int) GameBoyCoreFace.BODY_WIDTH);
        assertThat(size.height).isLessThan((int) GameBoyCoreFace.FULL_HEIGHT);
        assertPanelsFillTheImage(image);
    }

    @Test
    void theSystemsPanelsFillTheInspectorFaceWithoutTitleOrPinRoom() {
        Dimension size = GameBoySystemInspectorFace.size();

        BufferedImage image = painted(size, graphics ->
                GameBoySystemInspectorFace.paint(graphics, VisibleState.NONE, ColorScheme.LIGHT));

        assertThat(size.width).isLessThan((int) GameBoySystemFace.BODY_WIDTH);
        assertThat(size.height).isLessThan((int) GameBoySystemFace.BODY_HEIGHT);
        assertPanelsFillTheImage(image);
    }
}
