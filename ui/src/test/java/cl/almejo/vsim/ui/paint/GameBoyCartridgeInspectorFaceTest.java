package cl.almejo.vsim.ui.paint;

import cl.almejo.vsim.core.component.VisibleState;
import org.junit.jupiter.api.Test;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import static org.assertj.core.api.Assertions.assertThat;

/** Propiedades draws the cartridge's label contents without the cartridge around them. */
class GameBoyCartridgeInspectorFaceTest {

    @Test
    void theLabelsContentsAreSmallerThanThePartAndPaintInsideTheirImage() {
        Dimension size = GameBoyCartridgeInspectorFace.size();
        BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();

        GameBoyCartridgeInspectorFace.paint(graphics, GameBoyCartridgeSamples.busy(), "juego.gb", ColorScheme.LIGHT);
        graphics.dispose();

        assertThat(size.width).isLessThan(28 * 8);
        assertThat(size.height).isLessThan(40 * 8);
        boolean painted = false;
        for (int y = 0; y < size.height && !painted; y++) {
            for (int x = 0; x < size.width; x++) {
                painted |= image.getRGB(x, y) >>> 24 != 0;
            }
        }
        assertThat(painted).isTrue();
        for (int x = 0; x < size.width; x++) {
            assertThat(image.getRGB(x, 0) >>> 24).as("nothing cut at the top").isZero();
            assertThat(image.getRGB(x, size.height - 1) >>> 24).as("nothing cut at the bottom").isZero();
        }
    }

    @Test
    void theSummaryNamesTheControllerTheBanksAndTheFile() {
        String summary = GameBoyCartridgeInspectorFace.summary(GameBoyCartridgeSamples.busy(), "juego.gb");

        assertThat(summary).contains("TESTROM", "MBC1+RAM", "banco 03", "RAM habilitada", "WR 0000 ← 0A", "juego.gb");
        assertThat(GameBoyCartridgeInspectorFace.summary(VisibleState.NONE, "")).contains("sin archivo");
    }
}
